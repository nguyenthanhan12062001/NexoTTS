package com.nexo.tts.core.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Html
import com.nexo.tts.core.model.DocumentSourceType
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.StringReader
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class ExtractedDocument(
  val title: String,
  val sourceType: DocumentSourceType,
  val text: String,
)

class DocumentTextExtractor(private val context: Context) {
  private val pdfInit = AtomicBoolean(false)

  suspend fun extractFromUri(uri: Uri): Result<ExtractedDocument> = withContext(Dispatchers.IO) {
    runCatching {
      val fileName = queryDisplayName(uri)
      val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
      val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)

      val sourceType = when {
        ext == "epub" || mimeType.contains("epub") -> DocumentSourceType.EPUB
        ext == "pdf" || mimeType == "application/pdf" -> DocumentSourceType.PDF
        else -> DocumentSourceType.TXT
      }

      val baseTitle = fileName.substringBeforeLast('.').ifBlank { "Tài liệu" }

      when (sourceType) {
        DocumentSourceType.EPUB -> extractEpub(uri, baseTitle)
        DocumentSourceType.PDF -> extractPdf(uri, baseTitle)
        DocumentSourceType.TXT, DocumentSourceType.EDITOR -> extractPlainText(uri, baseTitle)
      }
    }
  }

  private fun queryDisplayName(uri: Uri): String {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
      }
    }.getOrNull().orEmpty()
  }

  private fun extractPlainText(uri: Uri, defaultTitle: String): ExtractedDocument {
    val raw = context.contentResolver.openInputStream(uri)?.use { input ->
      input.bufferedReader(Charsets.UTF_8).readText()
    } ?: error("Không thể đọc tệp văn bản.")
    val cleaned = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()
    require(cleaned.isNotEmpty()) { "Tệp văn bản không có nội dung." }
    return ExtractedDocument(title = defaultTitle, sourceType = DocumentSourceType.TXT, text = cleaned)
  }

  private fun extractPdf(uri: Uri, defaultTitle: String): ExtractedDocument {
    if (pdfInit.compareAndSet(false, true)) {
      PDFBoxResourceLoader.init(context.applicationContext)
    }
    val rawText: String
    val docTitle: String
    context.contentResolver.openInputStream(uri)?.use { input ->
      PDDocument.load(input).use { doc ->
        docTitle = doc.documentInformation?.title?.trim().orEmpty().ifBlank { defaultTitle }
        val stripper = PDFTextStripper().apply {
          sortByPosition = true
          lineSeparator = "\n"
          paragraphEnd = "\n\n"
        }
        rawText = stripper.getText(doc)
      }
    } ?: error("Không thể mở tệp PDF.")

    val healed = healPdfLineWraps(rawText)
    require(healed.isNotEmpty()) { "Không trích xuất được chữ từ tệp PDF (có thể là PDF dạng ảnh scan)." }
    return ExtractedDocument(title = docTitle, sourceType = DocumentSourceType.PDF, text = healed)
  }

  private fun extractEpub(uri: Uri, defaultTitle: String): ExtractedDocument {
    val tempFile = File.createTempFile("nexo_epub_", ".epub", context.cacheDir)
    return try {
      context.contentResolver.openInputStream(uri)?.use { input ->
        tempFile.outputStream().use { out -> input.copyTo(out) }
      } ?: error("Không thể mở tệp EPUB.")

      ZipFile(tempFile).use { zip ->
        val opfPath = findOpfPath(zip)
        val (bookTitle, spinePaths) = if (opfPath != null) {
          parseOpf(zip, opfPath)
        } else {
          "" to emptyList()
        }

        val orderedFiles = if (spinePaths.isNotEmpty()) {
          spinePaths
        } else {
          zip.entries().asSequence()
            .map { it.name }
            .filter {
              val lower = it.lowercase(Locale.ROOT)
              lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")
            }
            .sorted()
            .toList()
        }

        val chapters = ArrayList<String>(orderedFiles.size)
        for (entryPath in orderedFiles) {
          val entry = zip.getEntry(entryPath) ?: continue
          val html = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
          val plain = htmlToReadableText(html)
          if (plain.isNotBlank()) {
            chapters.add(plain)
          }
        }
        val combined = chapters.joinToString("\n\n").trim()
        require(combined.isNotEmpty()) { "Không tìm thấy nội dung văn bản trong tệp EPUB." }
        ExtractedDocument(
          title = bookTitle.ifBlank { defaultTitle },
          sourceType = DocumentSourceType.EPUB,
          text = combined,
        )
      }
    } finally {
      tempFile.delete()
    }
  }

  private fun findOpfPath(zip: ZipFile): String? {
    val containerEntry = zip.getEntry("META-INF/container.xml") ?: return null
    val xml = zip.getInputStream(containerEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
    parser.setInput(StringReader(xml))
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && parser.name == "rootfile") {
        val fullPath = parser.getAttributeValue(null, "full-path")
        if (!fullPath.isNullOrBlank()) return fullPath
      }
      event = parser.next()
    }
    return null
  }

  private fun parseOpf(zip: ZipFile, opfPath: String): Pair<String, List<String>> {
    val entry = zip.getEntry(opfPath) ?: return "" to emptyList()
    val xml = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    val baseDir = opfPath.substringBeforeLast('/', "")
    val manifest = HashMap<String, String>()
    val spineIds = ArrayList<String>()
    var bookTitle = ""

    val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
    parser.setInput(StringReader(xml))
    var event = parser.eventType
    var insideTitle = false
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (parser.name.lowercase(Locale.ROOT)) {
            "title" -> insideTitle = true
            "item" -> {
              val id = parser.getAttributeValue(null, "id")
              val href = parser.getAttributeValue(null, "href")
              val mediaType = parser.getAttributeValue(null, "media-type").orEmpty()
              if (!id.isNullOrBlank() && !href.isNullOrBlank() &&
                (mediaType.contains("html") || href.endsWith(".xhtml", true) || href.endsWith(".html", true))
              ) {
                manifest[id] = resolveRelativePath(baseDir, href)
              }
            }
            "itemref" -> {
              val idref = parser.getAttributeValue(null, "idref")
              val linear = parser.getAttributeValue(null, "linear")
              if (!idref.isNullOrBlank() && !linear.equals("no", ignoreCase = true)) {
                spineIds.add(idref)
              }
            }
          }
        }
        XmlPullParser.TEXT -> {
          if (insideTitle && bookTitle.isBlank()) {
            bookTitle = parser.text.orEmpty().trim()
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.name.equals("title", ignoreCase = true)) {
            insideTitle = false
          }
        }
      }
      event = parser.next()
    }
    val ordered = spineIds.mapNotNull { manifest[it] }
    return bookTitle to ordered
  }

  private fun resolveRelativePath(baseDir: String, href: String): String {
    val cleanHref = href.substringBefore('#')
    if (baseDir.isEmpty()) return cleanHref
    val combined = "$baseDir/$cleanHref"
    val parts = ArrayList<String>()
    for (seg in combined.split('/')) {
      when {
        seg.isEmpty() || seg == "." -> Unit
        seg == ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
        else -> parts.add(seg)
      }
    }
    return parts.joinToString("/")
  }

  private fun htmlToReadableText(rawHtml: String): String {
    var body = rawHtml
      .replace(RE_STRIP_HEAD_SCRIPT_STYLE, " ")
      .replace(RE_BLOCK_BREAKS, "\n")
    @Suppress("DEPRECATION")
    val decoded = Html.fromHtml(body, Html.FROM_HTML_MODE_LEGACY).toString()
    return decoded
      .replace('\u00A0', ' ')
      .replace(Regex("""[ \t]+"""), " ")
      .replace(Regex(""" *\n *"""), "\n")
      .replace(Regex("""\n{3,}"""), "\n\n")
      .trim()
  }

  private fun healPdfLineWraps(raw: String): String {
    val lines = raw.replace("\r\n", "\n").replace('\r', '\n').lines()
    val sb = StringBuilder(raw.length)
    for (line in lines) {
      val trimmed = line.trim()
      if (trimmed.isEmpty()) {
        if (sb.isNotEmpty() && !sb.endsWith("\n\n")) {
          sb.append("\n\n")
        }
        continue
      }
      if (sb.isEmpty() || sb.endsWith("\n")) {
        sb.append(trimmed)
      } else {
        val lastChar = sb[sb.length - 1]
        if (lastChar in SENTENCE_END_OR_COLON) {
          sb.append('\n').append(trimmed)
        } else {
          sb.append(' ').append(trimmed)
        }
      }
    }
    return sb.toString().replace(Regex("""\n{3,}"""), "\n\n").trim()
  }

  companion object {
    private val RE_STRIP_HEAD_SCRIPT_STYLE = Regex(
      """<(head|script|style|nav)\b[^>]*>.*?</\1>""",
      setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val RE_BLOCK_BREAKS = Regex(
      """</?(p|div|br|h[1-6]|li|tr|blockquote|section|article)\b[^>]*>""",
      RegexOption.IGNORE_CASE,
    )
    private val SENTENCE_END_OR_COLON = setOf('.', '!', '?', '…', ':', '”', '"')
  }
}
