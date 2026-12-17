package com.nexo.tts.core.model

import java.text.Normalizer
import kotlinx.serialization.Serializable

@Serializable
data class PronunciationRule(
  val id: String,
  val source: String,
  val replacement: String,
  val isEnabled: Boolean = true,
  val matchWholeWord: Boolean = true,
  val caseSensitive: Boolean = false,
)

object PronunciationRuleApplier {
  private val reProtectedSpan = Regex(
    """(<en>.*?</en>|<\|emotion_\d+\|>)""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
  )
  private val reSpaces = Regex("""\s+""")

  val starterPresets: List<PronunciationRule> = listOf(
    PronunciationRule(id = "preset_api", source = "API", replacement = "ây pi ai", isEnabled = true, matchWholeWord = true, caseSensitive = false),
    PronunciationRule(id = "preset_ai", source = "AI", replacement = "ây ai", isEnabled = true, matchWholeWord = true, caseSensitive = true),
    PronunciationRule(id = "preset_pdf", source = "PDF", replacement = "pi đi ép", isEnabled = true, matchWholeWord = true, caseSensitive = false),
    PronunciationRule(id = "preset_tphcm", source = "TP.HCM", replacement = "thành phố Hồ Chí Minh", isEnabled = true, matchWholeWord = true, caseSensitive = false),
    PronunciationRule(id = "preset_vnd", source = "VNĐ", replacement = "Việt Nam đồng", isEnabled = true, matchWholeWord = true, caseSensitive = false),
    PronunciationRule(id = "preset_nexotts", source = "NexoTTS", replacement = "nếch xô ti ti ét", isEnabled = true, matchWholeWord = true, caseSensitive = false),
  )

  fun apply(text: String, rules: List<PronunciationRule>): String {
    if (text.isBlank() || rules.isEmpty()) return text
    val active = rules
      .filter { it.isEnabled && it.source.trim().isNotEmpty() }
      .sortedByDescending { it.source.trim().length }
    if (active.isEmpty()) return text

    val normalized = Normalizer.normalize(text, Normalizer.Form.NFC)
    val sb = StringBuilder(normalized.length)
    var lastIdx = 0
    for (m in reProtectedSpan.findAll(normalized)) {
      if (m.range.first > lastIdx) {
        sb.append(applyToPlainSpan(normalized.substring(lastIdx, m.range.first), active))
      }
      sb.append(m.value)
      lastIdx = m.range.last + 1
    }
    if (lastIdx < normalized.length) {
      sb.append(applyToPlainSpan(normalized.substring(lastIdx), active))
    }
    return sb.toString()
  }

  private fun applyToPlainSpan(span: String, rules: List<PronunciationRule>): String {
    if (span.isEmpty()) return span
    var out = span
    for (rule in rules) {
      val cleanSource = Normalizer.normalize(rule.source.trim(), Normalizer.Form.NFC)
      val cleanReplacement = Normalizer.normalize(rule.replacement.trim(), Normalizer.Form.NFC)
      if (cleanSource.isEmpty()) continue
      val regex = compileRuleRegex(
        source = cleanSource,
        matchWholeWord = rule.matchWholeWord,
        caseSensitive = rule.caseSensitive,
      )
      out = regex.replace(out) { cleanReplacement }
    }
    return out
  }

  private fun compileRuleRegex(
    source: String,
    matchWholeWord: Boolean,
    caseSensitive: Boolean,
  ): Regex {
    val parts = source.split(reSpaces).filter { it.isNotEmpty() }
    val corePattern = parts.joinToString("""\s+""") { Regex.escape(it) }
    val fullPattern = if (matchWholeWord) {
      val startsWord = isWordChar(source.first())
      val endsWord = isWordChar(source.last())
      val prefix = if (startsWord) """(?<![\p{L}\p{N}_])(?<![\p{L}]['’])""" else ""
      val suffix = if (endsWord) """(?![\p{L}\p{N}_])(?!['’][\p{L}\p{N}])""" else ""
      "$prefix$corePattern$suffix"
    } else {
      corePattern
    }
    val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
    return Regex(fullPattern, options)
  }

  private fun isWordChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'
}
