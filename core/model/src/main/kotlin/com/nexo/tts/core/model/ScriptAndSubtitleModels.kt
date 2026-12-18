package com.nexo.tts.core.model

import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SubtitleCue(
  val index: Int,
  val startMs: Long,
  val endMs: Long,
  val text: String,
)

object SrtFormatter {
  fun format(cues: List<SubtitleCue>): String {
    if (cues.isEmpty()) return ""
    val sb = StringBuilder()
    var seq = 1
    for (cue in cues) {
      val clean = cue.text.replace(Regex("""\s+"""), " ").trim()
      if (clean.isEmpty()) continue
      val start = cue.startMs.coerceAtLeast(0L)
      val end = cue.endMs.coerceAtLeast(start + 80L)
      sb.append(seq++).append('\n')
      sb.append(formatTimestamp(start)).append(" --> ").append(formatTimestamp(end)).append('\n')
      sb.append(clean).append("\n\n")
    }
    return sb.toString()
  }

  fun formatTimestamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val minutes = (safe % 3_600_000L) / 60_000L
    val seconds = (safe % 60_000L) / 1_000L
    val millis = safe % 1_000L
    return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
  }
}

data class PauseSegment(
  val text: String,
  val pauseAfterMs: Int = 0,
)

/**
 * Parses explicit user pause directives such as:
 *   `[pause=0.5s]`, `[pause=500ms]`, `[pause 1s]`, `[nghỉ 0.8s]`, `[nghỉ=1.5s]`, `[ngắt 500ms]`
 * into ordered speech segments with exact silence durations (clamped to 50..10000 ms).
 */
object SpeechPauseParser {
  private val rePauseTag = Regex(
    """\[\s*(?:pause|break|nghỉ|nghi|ngắt|ngat)\s*(?:=|\s)\s*(\d+(?:[.,]\d+)?)\s*(ms|s|giây|giay)?\s*]""",
    setOf(RegexOption.IGNORE_CASE),
  )

  fun containsPauseTag(text: String): Boolean = rePauseTag.containsMatchIn(text)

  fun stripPauseTags(text: String): String =
    rePauseTag.replace(text, " ").replace(Regex("""\s+"""), " ").trim()

  fun parse(text: String): List<PauseSegment> {
    if (text.isBlank()) return emptyList()
    val matches = rePauseTag.findAll(text).toList()
    if (matches.isEmpty()) {
      return listOf(PauseSegment(text = text.trim(), pauseAfterMs = 0))
    }

    val segments = mutableListOf<PauseSegment>()
    var cursor = 0
    for (match in matches) {
      val before = text.substring(cursor, match.range.first).trim()
      val rawNum = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
      val unit = match.groupValues[2].lowercase(Locale.ROOT)
      val rawMs = when (unit) {
        "ms" -> rawNum.toInt()
        else -> (rawNum * 1000.0).toInt()
      }
      val pauseMs = rawMs.coerceIn(50, 10_000)

      if (before.isNotEmpty()) {
        segments += PauseSegment(text = before, pauseAfterMs = pauseMs)
      } else if (segments.isNotEmpty()) {
        val prev = segments.removeAt(segments.lastIndex)
        segments += prev.copy(pauseAfterMs = (prev.pauseAfterMs + pauseMs).coerceAtMost(10_000))
      } else {
        segments += PauseSegment(text = "", pauseAfterMs = pauseMs)
      }
      cursor = match.range.last + 1
    }

    val tail = text.substring(cursor).trim()
    if (tail.isNotEmpty()) {
      segments += PauseSegment(text = tail, pauseAfterMs = 0)
    }
    return segments
  }
}

data class DialogueLine(
  val lineNumber: Int,
  val speakerLabel: String,
  val text: String,
)

/**
 * Parses multi-speaker dialogue scripts written in either format:
 *   `[Minh Quân]: Xin chào mọi người!`
 *   `Lan Anh: Hôm nay thời tiết rất đẹp.`
 * Continuation lines without a speaker prefix inherit the previous speaker (or default narrator).
 */
object DialogueScriptParser {
  private val reBracketSpeaker = Regex("""^\s*\[([^\[\]:\r\n]{1,40})]\s*[:：]\s*(.*)$""")
  private val rePlainSpeaker = Regex("""^\s*([\p{L}][\p{L}\p{N}\s._-]{0,28})\s*[:：]\s+(.+)$""")
  private val ignoredPrefixes = setOf("http", "https", "ftp", "mailto", "tel", "file")

  fun parse(script: String, defaultSpeaker: String = "Người dẫn chuyện"): List<DialogueLine> {
    if (script.isBlank()) return emptyList()
    val result = mutableListOf<DialogueLine>()
    var currentSpeaker = defaultSpeaker
    val rawLines = script.lines()

    for ((idx, raw) in rawLines.withIndex()) {
      val trimmed = raw.trim()
      if (trimmed.isEmpty()) continue

      val bracketMatch = reBracketSpeaker.matchEntire(trimmed)
      if (bracketMatch != null) {
        val speaker = bracketMatch.groupValues[1].trim()
        val speech = bracketMatch.groupValues[2].trim()
        if (speaker.isNotEmpty()) currentSpeaker = speaker
        if (speech.isNotEmpty()) {
          result += DialogueLine(lineNumber = idx + 1, speakerLabel = currentSpeaker, text = speech)
        }
        continue
      }

      val plainMatch = rePlainSpeaker.matchEntire(trimmed)
      if (plainMatch != null) {
        val candidate = plainMatch.groupValues[1].trim()
        val speech = plainMatch.groupValues[2].trim()
        val wordCount = candidate.split(Regex("""\s+""")).size
        if (
          candidate.lowercase(Locale.ROOT) !in ignoredPrefixes &&
          wordCount <= 4 &&
          speech.isNotEmpty()
        ) {
          currentSpeaker = candidate
          result += DialogueLine(lineNumber = idx + 1, speakerLabel = currentSpeaker, text = speech)
          continue
        }
      }

      // Continuation line for the active speaker
      result += DialogueLine(lineNumber = idx + 1, speakerLabel = currentSpeaker, text = trimmed)
    }
    return result
  }

  fun extractSpeakers(script: String, defaultSpeaker: String = "Người dẫn chuyện"): List<String> =
    parse(script, defaultSpeaker).map { it.speakerLabel }.distinct()
}

object PronunciationDictionaryCodec {
  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
  }

  fun exportJson(rules: List<PronunciationRule>): String = json.encodeToString(rules)

  /**
   * Imports rules from either NexoTTS JSON array or simple CSV/TSV lines (`source,replacement`).
   */
  fun importRules(raw: String): List<PronunciationRule> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()

    if (trimmed.startsWith("[")) {
      val parsed = runCatching {
        json.decodeFromString<List<PronunciationRule>>(trimmed)
      }.getOrNull()
      if (parsed != null) {
        return parsed.mapNotNull { rule ->
          val src = rule.source.trim()
          val rep = rule.replacement.trim()
          if (src.isEmpty() || rep.isEmpty()) null
          else rule.copy(
            id = rule.id.ifBlank { "imp_${UUID.randomUUID().toString().take(8)}" },
            source = src,
            replacement = rep,
          )
        }
      }
    }

    val out = mutableListOf<PronunciationRule>()
    for ((idx, line) in trimmed.lines().withIndex()) {
      val clean = line.trim()
      if (clean.isEmpty() || clean.startsWith("#")) continue
      val sep = when {
        '\t' in clean -> '\t'
        ',' in clean -> ','
        ';' in clean -> ';'
        else -> continue
      }
      val parts = parseDelimitedRow(clean, sep)
      if (parts.size < 2) continue
      val src = parts[0].trim()
      val rep = parts[1].trim()
      if (idx == 0 && src.equals("source", ignoreCase = true) && rep.equals("replacement", ignoreCase = true)) {
        continue
      }
      if (src.isEmpty() || rep.isEmpty()) continue
      val wholeWord = parts.getOrNull(2)?.trim()?.lowercase(Locale.ROOT)?.let { it != "false" && it != "0" } ?: true
      val caseSensitive = parts.getOrNull(3)?.trim()?.lowercase(Locale.ROOT)?.let { it == "true" || it == "1" } ?: false
      out += PronunciationRule(
        id = "imp_${UUID.randomUUID().toString().take(8)}",
        source = src,
        replacement = rep,
        isEnabled = true,
        matchWholeWord = wholeWord,
        caseSensitive = caseSensitive,
      )
    }
    return out
  }

  private fun parseDelimitedRow(line: String, sep: Char): List<String> {
    val cols = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      when {
        ch == '"' -> {
          if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
            cur.append('"')
            i++
          } else {
            inQuotes = !inQuotes
          }
        }
        ch == sep && !inQuotes -> {
          cols += cur.toString()
          cur.clear()
        }
        else -> cur.append(ch)
      }
      i++
    }
    cols += cur.toString()
    return cols
  }
}
