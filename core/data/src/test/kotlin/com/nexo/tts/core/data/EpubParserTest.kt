package com.nexo.tts.core.data

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpubParserTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun createZip(name: String, entries: Map<String, ByteArray>): File {
    val file = tempFolder.newFile(name)
    ZipOutputStream(FileOutputStream(file)).use { zos ->
      for ((entryName, bytes) in entries) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(bytes)
        zos.closeEntry()
      }
    }
    return file
  }

  @Test
  fun parseEpub3_extractsMetadataCoverNavTitlesAndSkipsFrontMatter() {
    val coverData = byteArrayOf(1, 2, 3, 4, 5, 6)
    val epub = createZip(
      "sample_v3.epub",
      mapOf(
        "META-INF/container.xml" to """
          <?xml version="1.0"?>
          <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
            <rootfiles>
              <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
            </rootfiles>
          </container>
        """.trimIndent().toByteArray(),
        "OEBPS/content.opf" to """
          <?xml version="1.0" encoding="UTF-8"?>
          <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
            <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
              <dc:title>Hành Trình Offline</dc:title>
              <dc:creator>Nguyễn Minh</dc:creator>
            </metadata>
            <manifest>
              <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
              <item id="cover-img" href="images/cover.png" media-type="image/png" properties="cover-image"/>
              <item id="copyright" href="copyright.xhtml" media-type="application/xhtml+xml"/>
              <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
              <item id="ch2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
            </manifest>
            <spine>
              <itemref idref="copyright"/>
              <itemref idref="ch1"/>
              <itemref idref="ch2"/>
            </spine>
          </package>
        """.trimIndent().toByteArray(),
        "OEBPS/nav.xhtml" to """
          <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
            <body>
              <nav epub:type="toc">
                <ol>
                  <li><a href="copyright.xhtml">Bản quyền</a></li>
                  <li><a href="ch1.xhtml">Chương 1: Khởi đầu</a></li>
                  <li><a href="ch2.xhtml">Chương 2: Tiếp nối</a></li>
                </ol>
              </nav>
            </body>
          </html>
        """.trimIndent().toByteArray(),
        "OEBPS/images/cover.png" to coverData,
        "OEBPS/copyright.xhtml" to "<html><body><h1>Bản quyền</h1><p>Copyright 2026 All rights reserved.</p></body></html>".toByteArray(),
        "OEBPS/ch1.xhtml" to "<html><body><p>Nội dung chương một rất đầy đủ và rõ ràng để đọc thành tiếng.</p></body></html>".toByteArray(),
        "OEBPS/ch2.xhtml" to "<html><body><p>Nội dung chương hai tiếp tục câu chuyện một cách mượt mà.</p></body></html>".toByteArray(),
      ),
    )

    val skipped = EpubParser.parse(epub, skipNonContent = true)
    assertEquals("Hành Trình Offline", skipped.title)
    assertEquals("Nguyễn Minh", skipped.author)
    assertArrayEquals(coverData, skipped.coverBytes)
    assertEquals(2, skipped.chapters.size)
    assertEquals("Chương 1: Khởi đầu", skipped.chapters[0].title)
    assertEquals("Chương 2: Tiếp nối", skipped.chapters[1].title)

    val kept = EpubParser.parse(epub, skipNonContent = false)
    assertEquals(3, kept.chapters.size)
  }

  @Test
  fun parseEpub2_readsNcxChapterTitles() {
    val epub = createZip(
      "sample_v2.epub",
      mapOf(
        "META-INF/container.xml" to """
          <container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>
        """.trimIndent().toByteArray(),
        "content.opf" to """
          <package version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/">
            <metadata><dc:title>Classic Novel</dc:title><dc:creator>Author A</dc:creator></metadata>
            <manifest>
              <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
              <item id="p1" href="part1.html" media-type="application/xhtml+xml"/>
            </manifest>
            <spine toc="ncx"><itemref idref="p1"/></spine>
          </package>
        """.trimIndent().toByteArray(),
        "toc.ncx" to """
          <ncx>
            <navMap>
              <navPoint id="n1">
                <navLabel><text>Chapter One</text></navLabel>
                <content src="part1.html#top"/>
              </navPoint>
            </navMap>
          </ncx>
        """.trimIndent().toByteArray(),
        "part1.html" to "<html><body><p>It was a bright cold day in April &amp; the clocks were striking thirteen.</p></body></html>".toByteArray(),
      ),
    )

    val book = EpubParser.parse(epub, skipNonContent = true)
    assertEquals("Classic Novel", book.title)
    assertEquals(1, book.chapters.size)
    assertEquals("Chapter One", book.chapters[0].title)
    assertTrue(book.chapters[0].text.contains("April & the clocks"))
  }

  @Test(expected = IllegalStateException::class)
  fun parseEpub_rejectsDrmProtectedBooks() {
    val drmEpub = createZip(
      "drm.epub",
      mapOf(
        "META-INF/encryption.xml" to """
          <encryption><EncryptedData><CipherData><CipherReference URI="OEBPS/ch1.xhtml"/></CipherData></EncryptedData></encryption>
        """.trimIndent().toByteArray(),
      ),
    )
    EpubParser.parse(drmEpub)
  }
}
