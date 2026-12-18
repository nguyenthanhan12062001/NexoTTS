package com.nexo.tts.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentReaderModelsTest {

  @Test
  fun sentenceTimingEstimator_coversSentencesMonotonically() {
    val text = "Câu một ngắn. Câu hai dài hơn một chút để kiểm tra trọng số! Câu ba kết thúc."
    val ranges = SentenceTimingEstimator.estimate(text, totalDurationMs = 9_000L)
    assertEquals(3, ranges.size)
    assertEquals(0L, ranges.first().startMs)
    assertEquals(9_000L, ranges.last().endMs)
    for (i in 1 until ranges.size) {
      assertEquals(ranges[i - 1].endMs, ranges[i].startMs)
      assertTrue(ranges[i].startChar > ranges[i - 1].startChar)
    }
    val mid = SentenceTimingEstimator.activeRangeAt(ranges, 4_500L)
    assertNotNull(mid)
    assertTrue(text.substring(mid!!.startChar, mid.endChar).contains("Câu hai"))
  }

  @Test
  fun readingTimeEstimator_scalesWithSpeed() {
    val chunks = listOf("A".repeat(155), "B".repeat(155))
    val normal = ReadingTimeEstimator.estimateRemainingMs(chunks, fromChunkIndex = 0, speed = 1.0f)
    val fast = ReadingTimeEstimator.estimateRemainingMs(chunks, fromChunkIndex = 0, speed = 2.0f)
    assertTrue(normal > fast)
    assertEquals(0L, ReadingTimeEstimator.estimateRemainingMs(chunks, fromChunkIndex = 2, speed = 1.0f))
  }

  @Test
  fun batchTextSplitter_splitsLongTextOnParagraphAndSentenceBoundaries() {
    val p1 = "Đoạn một có nội dung vừa đủ dài. ".repeat(40)
    val p2 = "Đoạn hai có nội dung khác biệt. ".repeat(40)
    val p3 = "Đoạn ba kết thúc tài liệu."
    val full = "$p1\n\n$p2\n\n$p3"
    val parts = BatchTextSplitter.split(full, maxCharsPerBatch = 1_500)
    assertTrue(parts.size >= 2)
    assertTrue(parts.all { it.length <= 1_500 })
    assertTrue(parts.last().contains("Đoạn ba kết thúc tài liệu."))
  }

  @Test
  fun legacyDocumentSessionJson_decodesWithSafeDefaults() {
    val legacyJson = """
      {
        "id": "doc_old",
        "title": "Old Book",
        "sourceType": "TXT",
        "chunks": ["Hello world", "Second chunk"],
        "currentChunkIndex": 1,
        "updatedAtEpochMs": 1700000000000
      }
    """.trimIndent()
    val parser = Json { ignoreUnknownKeys = true }
    val session = parser.decodeFromString<DocumentSession>(legacyJson)
    assertEquals("doc_old", session.id)
    assertEquals("", session.author)
    assertNull(session.coverPath)
    assertNull(session.voiceId)
    assertNull(session.speechPresetId)
    assertTrue(session.chapters.isEmpty())
    assertEquals(1700000000000L, session.effectiveLastOpenedMs)
  }

  @Test
  fun chapterForChunk_mapsIndexToContainingChapter() {
    val chapters = listOf(
      DocumentChapter(0, "Chương 1", startChunkIndex = 0, chunkCount = 3),
      DocumentChapter(1, "Chương 2", startChunkIndex = 3, chunkCount = 2),
    )
    val session = DocumentSession(
      id = "b1",
      title = "Book",
      sourceType = DocumentSourceType.EPUB,
      chunks = List(5) { "Chunk $it" },
      chapters = chapters,
    )
    assertEquals("Chương 1", session.chapterForChunk(2)?.title)
    assertEquals("Chương 2", session.chapterForChunk(3)?.title)
    assertEquals("Chương 2", session.chapterForChunk(4)?.title)
  }
}
