package com.nexo.tts.core.model

import kotlin.math.max
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable

@Serializable
enum class DocumentSourceType(val label: String) {
  EPUB("EPUB"),
  PDF("PDF"),
  TXT("TXT"),
  EDITOR("Studio"),
}

@Serializable
data class DocumentChapter(
  val index: Int,
  val title: String,
  val startChunkIndex: Int,
  val chunkCount: Int,
) {
  val endChunkIndexExclusive: Int
    get() = startChunkIndex + chunkCount.coerceAtLeast(0)
}

@Serializable
data class DocumentSession(
  val id: String,
  val title: String,
  val sourceType: DocumentSourceType,
  val chunks: List<String>,
  val currentChunkIndex: Int = 0,
  val updatedAtEpochMs: Long = 0L,
  val bookmarks: List<Int> = emptyList(),
  val author: String = "",
  val coverPath: String? = null,
  val chapters: List<DocumentChapter> = emptyList(),
  val voiceId: String? = null,
  val speechPresetId: String? = null,
  val lastOpenedAtEpochMs: Long = 0L,
  val isFinished: Boolean = false,
) {
  val totalChunks: Int
    get() = chunks.size

  val clampedChunkIndex: Int
    get() = if (chunks.isEmpty()) 0 else currentChunkIndex.coerceIn(0, chunks.lastIndex)

  val progressFraction: Float
    get() = when {
      isFinished -> 1f
      chunks.isEmpty() -> 0f
      else -> ((clampedChunkIndex + 1).toFloat() / chunks.size).coerceIn(0f, 1f)
    }

  val effectiveLastOpenedMs: Long
    get() = max(lastOpenedAtEpochMs, updatedAtEpochMs)

  fun chapterForChunk(chunkIndex: Int): DocumentChapter? {
    if (chapters.isEmpty()) return null
    val clamped = chunkIndex.coerceIn(0, chunks.lastIndex.coerceAtLeast(0))
    return chapters.firstOrNull { ch ->
      clamped in ch.startChunkIndex until ch.endChunkIndexExclusive
    } ?: chapters.lastOrNull { it.startChunkIndex <= clamped }
  }
}

@Serializable
data class DocumentLibraryStore(
  val activeDocumentId: String? = null,
  val documents: List<DocumentSession> = emptyList(),
)

data class SleepTimerState(
  val selectedMinutes: Int = 0,
  val remainingSeconds: Int = 0,
  val stopAtEndOfChunk: Boolean = false,
) {
  val isActive: Boolean
    get() = remainingSeconds > 0 || stopAtEndOfChunk
}

enum class AudioExportFormat(val extension: String, val mimeType: String) {
  WAV("wav", "audio/wav"),
  M4A("m4a", "audio/mp4"),
  SRT("srt", "application/x-subrip"),
}

data class SentenceHighlightRange(
  val startChar: Int,
  val endChar: Int,
  val startMs: Long,
  val endMs: Long,
)

/**
 * Estimates sentence-level timing spans inside a chunk proportionally by non-whitespace character
 * weight so the Reader can highlight the active sentence smoothly as audio plays (D4-D).
 */
object SentenceTimingEstimator {
  private val sentenceBreakRegex = Regex("""(?<=[.!?…;:\n])\s+""")

  fun estimate(chunkText: String, totalDurationMs: Long): List<SentenceHighlightRange> {
    if (chunkText.isBlank() || totalDurationMs <= 0L) return emptyList()

    val rawRanges = mutableListOf<IntRange>()
    var cursor = 0
    for (match in sentenceBreakRegex.findAll(chunkText)) {
      val segStart = cursor
      val segEnd = match.range.first
      val trimmedRange = trimRange(chunkText, segStart, segEnd)
      if (trimmedRange != null) rawRanges += trimmedRange
      cursor = match.range.last + 1
    }
    if (cursor < chunkText.length) {
      val trimmedTail = trimRange(chunkText, cursor, chunkText.length)
      if (trimmedTail != null) rawRanges += trimmedTail
    }

    if (rawRanges.isEmpty()) {
      val full = trimRange(chunkText, 0, chunkText.length) ?: return emptyList()
      return listOf(SentenceHighlightRange(full.first, full.last + 1, 0L, totalDurationMs))
    }

    val weights = rawRanges.map { range ->
      val nonSpace = chunkText.substring(range.first, range.last + 1).count { !it.isWhitespace() }
      nonSpace.coerceAtLeast(1).toDouble()
    }
    val totalWeight = weights.sum().coerceAtLeast(1.0)

    val result = ArrayList<SentenceHighlightRange>(rawRanges.size)
    var accWeight = 0.0
    var prevEndMs = 0L
    for (i in rawRanges.indices) {
      val range = rawRanges[i]
      accWeight += weights[i]
      val endMs = if (i == rawRanges.lastIndex) {
        totalDurationMs
      } else {
        ((accWeight / totalWeight) * totalDurationMs).roundToLong().coerceIn(prevEndMs, totalDurationMs)
      }
      result += SentenceHighlightRange(
        startChar = range.first,
        endChar = range.last + 1,
        startMs = prevEndMs,
        endMs = endMs,
      )
      prevEndMs = endMs
    }
    return result
  }

  fun activeRangeAt(ranges: List<SentenceHighlightRange>, positionMs: Long): SentenceHighlightRange? {
    if (ranges.isEmpty()) return null
    val clamped = positionMs.coerceAtLeast(0L)
    return ranges.firstOrNull { clamped in it.startMs until it.endMs }
      ?: if (clamped >= ranges.last().startMs) ranges.last() else ranges.first()
  }

  private fun trimRange(text: String, start: Int, endExclusive: Int): IntRange? {
    var s = start.coerceIn(0, text.length)
    var e = endExclusive.coerceIn(s, text.length)
    while (s < e && text[s].isWhitespace()) s++
    while (e > s && text[e - 1].isWhitespace()) e--
    return if (e > s) s until e else null
  }
}

/**
 * Estimates remaining listening time in milliseconds from a chunk index at a given speech speed (D6).
 */
object ReadingTimeEstimator {
  // Average comfortable speech rate at 1.0x is ~15.5 characters/sec (~185 words/min in VI/EN).
  private const val BASE_CHARS_PER_SECOND = 15.5

  fun estimateRemainingMs(
    chunks: List<String>,
    fromChunkIndex: Int,
    speed: Float = 1.0f,
  ): Long {
    if (chunks.isEmpty() || fromChunkIndex >= chunks.size) return 0L
    val safeStart = fromChunkIndex.coerceIn(0, chunks.lastIndex)
    val safeSpeed = speed.coerceIn(0.5f, 2.5f).toDouble()
    var remainingChars = 0L
    var chunkCount = 0
    for (i in safeStart until chunks.size) {
      remainingChars += chunks[i].length
      chunkCount++
    }
    val speechSec = remainingChars / (BASE_CHARS_PER_SECOND * safeSpeed)
    val interChunkPauseSec = chunkCount * 0.25
    return ((speechSec + interChunkPauseSec) * 1000.0).roundToLong().coerceAtLeast(0L)
  }
}
