package com.nexo.tts.core.data

import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element

data class ExtractedChapter(
  val title: String,
  val text: String,
  val isNonContent: Boolean = false,
)

data class ParsedEpubBook(
  val title: String,
  val author: String,
  val coverBytes: ByteArray?,
  val chapters: List<ExtractedChapter>,
)

/**
 * Pure JVM-compatible EPUB 2 & EPUB 3 parser (D1):
 * - Extracts title, author (`dc:creator`), cover image bytes, and ordered chapters.
 * - Reads EPUB 3 `nav` XHTML TOC and EPUB 2 `toc.ncx` to map spine items to real chapter titles.
 * - Detects DRM encryption (`META-INF/encryption.xml`) and surfaces a clear error.
 * - Classifies front/back matter (cover, TOC, copyright, title page) so the user's auto-skip
 *   toggle can skip them cleanly while always falling back to full content if everything looks skipped.
 */
object EpubParser {
  private val RE_STRIP_HEAD_SCRIPT_STYLE = Regex(
    """<(head|script|style|nav)\b[^>]*>.*?</\1>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
  )
  private val RE_BLOCK_BREAKS = Regex(
    """</?(p|div|br|h[1-6]|li|tr|blockquote|section|article)\b[^>]*>""",
    RegexOption.IGNORE_CASE,
  )
  private val RE_FIRST_HEADING = Regex(
    """<h[1-3]\b[^>]*>(.*?)</h[1-3]>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
  )
  private val RE_HTML_TAGS = Regex("""<[^>]+>""")
  private val RE_NUMERIC_ENTITY = Regex("""&#(x?[0-9a-fA-F]+);""")
  private val NON_CONTENT_KEYWORDS = listOf(
    "table of contents",
    "contents",
    "mục lục",
    "muc luc",
    "cover",
    "bìa sách",
    "trang bìa",
    "title page",
    "titlepage",
    "copyright",
    "bản quyền",
    "ban quyen",
    "colophon",
    "imprint",
    "nav",
    "toc",
  )

  fun parse(
    epubFile: File,
    defaultTitle: String = "EPUB",
    skipNonContent: Boolean = true,
  ): ParsedEpubBook {
    ZipFile(epubFile).use { zip ->
      if (hasDrmEncryption(zip)) {
        throw IllegalStateException("Tệp EPUB này có mã hóa DRM nên không thể đọc trực tiếp.")
      }

      val opfPath = findOpfPath(zip)
      val opf = if (opfPath != null) parseOpf(zip, opfPath) else OpfMetadata()

      val tocTitles = HashMap<String, String>()
      opf.ncxPath?.let { parseNcxToc(zip, it, tocTitles) }
      opf.navPath?.let { parseNavToc(zip, it, tocTitles) }

      val orderedFiles = if (opf.spinePaths.isNotEmpty()) {
        opf.spinePaths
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

      val coverBytes = opf.coverImagePath?.let { path ->
        zip.getEntry(path)?.let { entry ->
          runCatching { zip.getInputStream(entry).use { it.readBytes() } }.getOrNull()
        }
      }

      val allChapters = ArrayList<ExtractedChapter>(orderedFiles.size)
      var chapterCounter = 1
      for (entryPath in orderedFiles) {
        val entry = zip.getEntry(entryPath) ?: continue
        val html = runCatching {
          zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: continue

        val plain = htmlToReadableText(html)
        if (plain.isBlank()) continue

        val normPath = normalizePath(entryPath)
        val rawTitle = tocTitles[normPath]
          ?: extractFirstHeading(html)
          ?: "Chương $chapterCounter"
        val cleanTitle = rawTitle.trim().ifBlank { "Chương $chapterCounter" }
        val nonContent = isLikelyNonContent(
          entryPath = normPath,
          chapterTitle = cleanTitle,
          isNavDoc = opf.navPath != null && normalizePath(opf.navPath) == normPath,
          textLength = plain.length,
        )
        allChapters += ExtractedChapter(
          title = cleanTitle,
          text = plain,
          isNonContent = nonContent,
        )
        chapterCounter++
      }

      val filtered = if (skipNonContent) {
        val contentOnly = allChapters.filterNot { it.isNonContent }
        if (contentOnly.isNotEmpty()) contentOnly else allChapters
      } else {
        allChapters
      }

      require(filtered.isNotEmpty()) { "Không tìm thấy nội dung văn bản trong tệp EPUB." }
      return ParsedEpubBook(
        title = opf.title.ifBlank { defaultTitle },
        author = opf.author,
        coverBytes = coverBytes,
        chapters = filtered,
      )
    }
  }

  private data class OpfMetadata(
    val title: String = "",
    val author: String = "",
    val spinePaths: List<String> = emptyList(),
    val navPath: String? = null,
    val ncxPath: String? = null,
    val coverImagePath: String? = null,
  )

  private fun hasDrmEncryption(zip: ZipFile): Boolean {
    val entry = zip.getEntry("META-INF/encryption.xml") ?: return false
    val xml = runCatching {
      zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull().orEmpty()
    // Font obfuscation (Adobe/IDPF) uses encryption.xml for fonts only; real DRM encrypts XHTML/content.
    val hasEncryptedData = xml.contains("EncryptedData", ignoreCase = true)
    val onlyFontObfuscation = xml.contains("idpf.org/2008/embedding", ignoreCase = true) ||
      xml.contains("ns.adobe.com/pdf/enc#RC", ignoreCase = true)
    return hasEncryptedData && !onlyFontObfuscation
  }

  private fun findOpfPath(zip: ZipFile): String? {
    val containerEntry = zip.getEntry("META-INF/container.xml") ?: return null
    val xml = zip.getInputStream(containerEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    val doc = parseXmlDocument(xml) ?: return null
    val nodes = doc.getElementsByTagName("*")
    for (i in 0 until nodes.length) {
      val el = nodes.item(i) as? Element ?: continue
      if (localTagName(el) == "rootfile") {
        val fullPath = el.getAttribute("full-path")
        if (!fullPath.isNullOrBlank()) return normalizePath(fullPath)
      }
    }
    return null
  }

  private fun parseOpf(zip: ZipFile, opfPath: String): OpfMetadata {
    val entry = zip.getEntry(opfPath) ?: return OpfMetadata()
    val xml = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    val doc = parseXmlDocument(xml) ?: return OpfMetadata()
    val baseDir = opfPath.substringBeforeLast('/', "")

    val manifestAll = HashMap<String, String>()
    val manifestHtml = HashMap<String, String>()
    val spineIds = ArrayList<String>()
    var bookTitle = ""
    var bookAuthor = ""
    var navPath: String? = null
    var ncxPath: String? = null
    var coverIdFromMeta: String? = null
    var coverImagePath: String? = null

    val nodes = doc.getElementsByTagName("*")
    for (i in 0 until nodes.length) {
      val el = nodes.item(i) as? Element ?: continue
      when (localTagName(el)) {
        "title" -> {
          val txt = el.textContent.orEmpty().trim()
          if (txt.isNotEmpty() && bookTitle.isBlank()) bookTitle = txt
        }
        "creator" -> {
          val txt = el.textContent.orEmpty().trim()
          if (txt.isNotEmpty() && bookAuthor.isBlank()) bookAuthor = txt
        }
        "meta" -> {
          val name = el.getAttribute("name")
          val content = el.getAttribute("content")
          if (name.equals("cover", ignoreCase = true) && !content.isNullOrBlank()) {
            coverIdFromMeta = content.trim()
          }
        }
        "item" -> {
          val id = el.getAttribute("id").orEmpty()
          val href = el.getAttribute("href").orEmpty()
          val mediaType = el.getAttribute("media-type").orEmpty().lowercase(Locale.ROOT)
          val props = el.getAttribute("properties").orEmpty().lowercase(Locale.ROOT)
          if (id.isNotBlank() && href.isNotBlank()) {
            val resolved = resolveRelativePath(baseDir, href)
            manifestAll[id] = resolved
            if (mediaType.contains("html") || href.endsWith(".xhtml", true) || href.endsWith(".html", true) || href.endsWith(".htm", true)) {
              manifestHtml[id] = resolved
            }
            if (props.split(Regex("""\s+""")).any { it == "nav" }) {
              navPath = resolved
            }
            if (mediaType.contains("dtbncx") || href.endsWith(".ncx", true)) {
              ncxPath = resolved
            }
            if (props.split(Regex("""\s+""")).any { it == "cover-image" } ||
              (mediaType.startsWith("image/") && id.contains("cover", ignoreCase = true) && coverImagePath == null)
            ) {
              coverImagePath = resolved
            }
          }
        }
        "spine" -> {
          val tocAttr = el.getAttribute("toc")
          if (!tocAttr.isNullOrBlank() && ncxPath == null) {
            ncxPath = manifestAll[tocAttr]
          }
        }
        "itemref" -> {
          val idref = el.getAttribute("idref")
          val linear = el.getAttribute("linear")
          if (!idref.isNullOrBlank() && !linear.equals("no", ignoreCase = true)) {
            spineIds.add(idref)
          }
        }
      }
    }

    if (coverImagePath == null && !coverIdFromMeta.isNullOrBlank()) {
      coverImagePath = manifestAll[coverIdFromMeta]
    }
    val ordered = spineIds.mapNotNull { manifestHtml[it] }
    return OpfMetadata(
      title = bookTitle,
      author = bookAuthor,
      spinePaths = ordered,
      navPath = navPath,
      ncxPath = ncxPath,
      coverImagePath = coverImagePath,
    )
  }

  private fun parseNcxToc(zip: ZipFile, ncxPath: String, out: MutableMap<String, String>) {
    val entry = zip.getEntry(ncxPath) ?: return
    val xml = runCatching {
      zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull() ?: return
    val doc = parseXmlDocument(xml) ?: return
    val baseDir = ncxPath.substringBeforeLast('/', "")

    val nodes = doc.getElementsByTagName("*")
    for (i in 0 until nodes.length) {
      val el = nodes.item(i) as? Element ?: continue
      if (localTagName(el) != "navpoint") continue
      var label = ""
      var src = ""
      val children = el.getElementsByTagName("*")
      for (j in 0 until children.length) {
        val child = children.item(j) as? Element ?: continue
        when (localTagName(child)) {
          "text" -> if (label.isBlank()) label = child.textContent.orEmpty().trim()
          "content" -> if (src.isBlank()) src = child.getAttribute("src").orEmpty().trim()
        }
        if (label.isNotBlank() && src.isNotBlank()) break
      }
      if (label.isNotBlank() && src.isNotBlank()) {
        val resolved = normalizePath(resolveRelativePath(baseDir, src))
        out.putIfAbsent(resolved, label)
      }
    }
  }

  private fun parseNavToc(zip: ZipFile, navPath: String, out: MutableMap<String, String>) {
    val entry = zip.getEntry(navPath) ?: return
    val html = runCatching {
      zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull() ?: return
    val baseDir = navPath.substringBeforeLast('/', "")

    // Match <a href="...">Title</a> inside the EPUB 3 nav document
    val linkRegex = Regex(
      """<a\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
      setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    for (match in linkRegex.findAll(html)) {
      val href = match.groupValues[1].trim()
      val label = stripHtmlInline(match.groupValues[2]).trim()
      if (href.isNotEmpty() && label.isNotEmpty()) {
        val resolved = normalizePath(resolveRelativePath(baseDir, href))
        out[resolved] = label
      }
    }
  }

  private fun extractFirstHeading(html: String): String? {
    val match = RE_FIRST_HEADING.find(html) ?: return null
    return stripHtmlInline(match.groupValues[1]).trim().takeIf { it.isNotBlank() && it.length <= 120 }
  }

  private fun isLikelyNonContent(
    entryPath: String,
    chapterTitle: String,
    isNavDoc: Boolean,
    textLength: Int,
  ): Boolean {
    if (isNavDoc) return true
    val fileBase = entryPath.substringAfterLast('/').substringBeforeLast('.').lowercase(Locale.ROOT)
    val titleLower = chapterTitle.lowercase(Locale.ROOT).trim()
    val matchesKeyword = NON_CONTENT_KEYWORDS.any { kw ->
      titleLower == kw || fileBase == kw || fileBase.startsWith("${kw}_") || fileBase.startsWith("${kw}-")
    }
    return matchesKeyword && textLength < 2_500
  }

  fun htmlToReadableText(rawHtml: String): String {
    val body = rawHtml
      .replace(RE_STRIP_HEAD_SCRIPT_STYLE, " ")
      .replace(RE_BLOCK_BREAKS, "\n")
    val stripped = stripHtmlInline(body)
    return stripped
      .replace('\u00A0', ' ')
      .replace(Regex("""[ \t]+"""), " ")
      .replace(Regex(""" *\n *"""), "\n")
      .replace(Regex("""\n{3,}"""), "\n\n")
      .trim()
  }

  private fun stripHtmlInline(raw: String): String {
    val withoutTags = RE_HTML_TAGS.replace(raw, "")
    return decodeHtmlEntities(withoutTags)
  }

  private fun decodeHtmlEntities(text: String): String {
    if ('&' !in text) return text
    var s = text
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&apos;", "'")
      .replace("&#39;", "'")
      .replace("&mdash;", "—")
      .replace("&ndash;", "–")
      .replace("&hellip;", "…")
      .replace("&ldquo;", "“")
      .replace("&rdquo;", "”")
      .replace("&lsquo;", "‘")
      .replace("&rsquo;", "’")
    s = RE_NUMERIC_ENTITY.replace(s) { m ->
      val raw = m.groupValues[1]
      val code = if (raw.startsWith("x", ignoreCase = true)) {
        raw.drop(1).toIntOrNull(16)
      } else {
        raw.toIntOrNull(10)
      }
      if (code != null && code in 1..0x10FFFF) {
        String(Character.toChars(code))
      } else {
        m.value
      }
    }
    return s
  }

  private fun resolveRelativePath(baseDir: String, href: String): String {
    val cleanHref = href.substringBefore('#').substringBefore('?')
    val combined = if (baseDir.isEmpty()) cleanHref else "$baseDir/$cleanHref"
    return normalizePath(combined)
  }

  private fun normalizePath(path: String): String {
    val parts = ArrayList<String>()
    for (seg in path.replace('\\', '/').split('/')) {
      when {
        seg.isEmpty() || seg == "." -> Unit
        seg == ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
        else -> parts.add(seg)
      }
    }
    return parts.joinToString("/")
  }

  private fun localTagName(el: Element): String {
    val local = el.localName ?: el.tagName
    return local.substringAfter(':').lowercase(Locale.ROOT)
  }

  private fun parseXmlDocument(xml: String): Document? = runCatching {
    val factory = DocumentBuilderFactory.newInstance().apply {
      isNamespaceAware = true
      runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
      runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
      runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }
    factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.trimStart('\uFEFF').toByteArray(Charsets.UTF_8)))
  }.getOrNull()
}
