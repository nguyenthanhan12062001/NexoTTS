package com.nexo.tts.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.nexo.tts.core.model.DocumentSourceType
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class ExtractedDocument(
  val title: String,
  val sourceType: DocumentSourceType,
  val text: String,
  val author: String = "",
  val coverBytes: ByteArray? = null,
  val chapters: List<ExtractedChapter> = emptyList(),
  val usedOcr: Boolean = false,
)

class DocumentTextExtractor(private val context: Context) {
  private val pdfInit = AtomicBoolean(false)

  suspend fun extractFromUri(
    uri: Uri,
    skipNonContentEpub: Boolean = true,
    onOcrProgress: ((completedPages: Int, totalPages: Int) -> Unit)? = null,
  ): Result<ExtractedDocument> = withContext(Dispatchers.IO) {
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
        DocumentSourceType.EPUB -> extractEpub(uri, baseTitle, skipNonContentEpub)
        DocumentSourceType.PDF -> extractPdf(uri, baseTitle, onOcrProgress)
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

  private suspend fun extractPdf(
    uri: Uri,
    defaultTitle: String,
    onOcrProgress: ((Int, Int) -> Unit)?,
  ): ExtractedDocument {
    if (pdfInit.compareAndSet(false, true)) {
      PDFBoxResourceLoader.init(context.applicationContext)
    }
    var rawText = ""
    var docTitle = defaultTitle
    var docAuthor = ""
    val chapters = mutableListOf<ExtractedChapter>()

    context.contentResolver.openInputStream(uri)?.use { input ->
      PDDocument.load(input).use { doc ->
        docTitle = doc.documentInformation?.title?.trim().orEmpty().ifBlank { defaultTitle }
        docAuthor = doc.documentInformation?.author?.trim().orEmpty()
        val pageCount = doc.numberOfPages

        // Try splitting by PDF outline (bookmarks/TOC) if available
        val outlineChapters = extractPdfOutlineSections(doc, pageCount)
        if (outlineChapters.isNotEmpty()) {
          chapters.addAll(outlineChapters)
          rawText = outlineChapters.joinToString("\n\n") { it.text }
        } else {
          val stripper = PDFTextStripper().apply {
            sortByPosition = true
            lineSeparator = "\n"
            paragraphEnd = "\n\n"
          }
          rawText = stripper.getText(doc)
        }
      }
    } ?: error("Không thể mở tệp PDF.")

    val healed = healPdfLineWraps(rawText)
    if (healed.length >= 24) {
      return ExtractedDocument(
        title = docTitle,
        author = docAuthor,
        sourceType = DocumentSourceType.PDF,
        text = healed,
        chapters = chapters,
        usedOcr = false,
      )
    }

    // D6: Scanned PDF fallback using offline ML Kit Text Recognition + Android PdfRenderer
    val ocrChapters = extractScannedPdfWithOcr(uri, onOcrProgress)
    val combinedOcr = ocrChapters.joinToString("\n\n") { it.text }.trim()
    require(combinedOcr.isNotEmpty()) {
      "Không trích xuất được chữ từ tệp PDF (kể cả sau khi nhận diện OCR offline)."
    }
    return ExtractedDocument(
      title = docTitle,
      author = docAuthor,
      sourceType = DocumentSourceType.PDF,
      text = combinedOcr,
      chapters = ocrChapters,
      usedOcr = true,
    )
  }

  private fun extractPdfOutlineSections(doc: PDDocument, pageCount: Int): List<ExtractedChapter> {
    val root = doc.documentCatalog?.documentOutline ?: return emptyList()
    val entries = mutableListOf<Pair<String, Int>>()
    var cur: PDOutlineItem? = root.firstChild
    while (cur != null) {
      val title = cur.title?.trim().orEmpty()
      val destPage = runCatching { cur.findDestinationPage(doc) }.getOrNull()
      val pageIdx = if (destPage != null) doc.pages.indexOf(destPage) else -1
      if (title.isNotEmpty() && pageIdx in 0 until pageCount) {
        entries += title to pageIdx
      }
      cur = cur.nextSibling
    }
    if (entries.size < 2) return emptyList()
    val sorted = entries.sortedBy { it.second }.distinctBy { it.second }
    val out = mutableListOf<ExtractedChapter>()
    for (i in sorted.indices) {
      val (title, startPage0) = sorted[i]
      val endPage0 = if (i + 1 < sorted.size) (sorted[i + 1].second - 1).coerceAtLeast(startPage0) else pageCount - 1
      val stripper = PDFTextStripper().apply {
        sortByPosition = true
        lineSeparator = "\n"
        paragraphEnd = "\n\n"
        startPage = startPage0 + 1
        endPage = endPage0 + 1
      }
      val part = healPdfLineWraps(runCatching { stripper.getText(doc) }.getOrDefault(""))
      if (part.isNotBlank()) {
        out += ExtractedChapter(title = title, text = part)
      }
    }
    return out
  }

  private suspend fun extractScannedPdfWithOcr(
    uri: Uri,
    onProgress: ((Int, Int) -> Unit)?,
  ): List<ExtractedChapter> {
    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
      ?: error("Không thể mở tệp PDF để chạy OCR.")
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val pages = mutableListOf<ExtractedChapter>()
    try {
      pfd.use { fd ->
        PdfRenderer(fd).use { renderer ->
          val total = renderer.pageCount.coerceAtMost(MAX_OCR_PAGES)
          for (i in 0 until total) {
            onProgress?.invoke(i, total)
            renderer.openPage(i).use { page ->
              val scale = 2.0f
              val width = (page.width * scale).toInt().coerceIn(480, 2000)
              val height = (page.height * scale).toInt().coerceIn(480, 2600)
              val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
              try {
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val recognized = recognizeBitmapText(recognizer, bmp)
                val healed = healPdfLineWraps(recognized)
                if (healed.isNotBlank()) {
                  pages += ExtractedChapter(title = "Trang ${i + 1}", text = healed)
                }
              } finally {
                bmp.recycle()
              }
            }
            onProgress?.invoke(i + 1, total)
          }
        }
      }
    } finally {
      runCatching { recognizer.close() }
    }
    return pages
  }

  private suspend fun recognizeBitmapText(
    recognizer: com.google.mlkit.vision.text.TextRecognizer,
    bitmap: Bitmap,
  ): String = suspendCancellableCoroutine { cont ->
    val image = InputImage.fromBitmap(bitmap, 0)
    recognizer.process(image)
      .addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result.text.orEmpty())
      }
      .addOnFailureListener { err ->
        if (cont.isActive) cont.resumeWithException(err)
      }
  }

  private fun extractEpub(
    uri: Uri,
    defaultTitle: String,
    skipNonContent: Boolean,
  ): ExtractedDocument {
    val tempFile = File.createTempFile("nexo_epub_", ".epub", context.cacheDir)
    return try {
      context.contentResolver.openInputStream(uri)?.use { input ->
        tempFile.outputStream().use { out -> input.copyTo(out) }
      } ?: error("Không thể mở tệp EPUB.")

      val parsed = EpubParser.parse(
        epubFile = tempFile,
        defaultTitle = defaultTitle,
        skipNonContent = skipNonContent,
      )
      val combined = parsed.chapters.joinToString("\n\n") { it.text }.trim()
      ExtractedDocument(
        title = parsed.title,
        author = parsed.author,
        coverBytes = parsed.coverBytes,
        sourceType = DocumentSourceType.EPUB,
        text = combined,
        chapters = parsed.chapters,
      )
    } finally {
      tempFile.delete()
    }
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
    private const val MAX_OCR_PAGES = 60
    private val SENTENCE_END_OR_COLON = setOf('.', '!', '?', '…', ':', '”', '"')
  }
}
