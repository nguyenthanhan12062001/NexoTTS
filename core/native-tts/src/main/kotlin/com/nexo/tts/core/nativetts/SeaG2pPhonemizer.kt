package com.nexo.tts.core.nativetts

import java.io.File
import java.text.Normalizer

/**
 * G2P phonemizer backed by `sea_g2p.bin` (`SeapPhonemeDict`) + Unicode/translit sanitization
 * and clean Vietnamese/English OOV fallback matching VieNeu-TTS v3 Nano phoneme vocabulary.
 */
class SeaG2pPhonemizer(
  private val dict: SeapPhonemeDict,
) {
  companion object {
    fun load(dictFile: File): SeaG2pPhonemizer = SeaG2pPhonemizer(SeapPhonemeDict.load(dictFile))

    private val reEmotionTag = Regex("""<\|emotion_\d+\|>""")
    private val reEnSpan = Regex("""<en>(.*?)</en>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val reAttachPunct = setOf('.', ',', '!', '?', ';', ':')
    private val reWordOrPunct = Regex("""<\|emotion_\d+\|>|[\p{L}\p{N}]+(?:['’-][\p{L}\p{N}]+)*|[.,!?;:\-–—]+""")

    private val viLetterSet: Set<Char> = (
      "aàảãáạăằẳẵắặâầẩẫấậbcdđeèẻẽéẹêềểễếệfghiìỉĩíịjklmnoòỏõóọôồổỗốộơờởỡớợpqrstuùủũúụưừửữứựvwxyỳỷỹýỵz" +
        "AÀẢÃÁẠĂẰẲẴẮẶÂẦẨẪẤẬBCDĐEÈẺẼÉẸÊỀỂỄẾỆFGHIÌỈĨÍỊJKLMNOÒỎÕÓỌÔỒỔỖỐỘƠỜỞỠỚỢPQRSTUÙỦŨÚỤƯỪỬỮỨỰVWXYỲỶỸÝỴZ"
      ).toSet()

    private val irreducibleLatinFold: Map<Char, String> = mapOf(
      'ß' to "ss", 'ẞ' to "SS",
      'ø' to "o", 'Ø' to "O", 'ǿ' to "o", 'Ǿ' to "O",
      'æ' to "ae", 'Æ' to "AE",
      'œ' to "oe", 'Œ' to "OE",
      'ł' to "l", 'Ł' to "L",
      'þ' to "th", 'Þ' to "TH",
      'ð' to "d", 'Ð' to "D",
      'ħ' to "h", 'Ħ' to "H",
      'ŧ' to "t", 'Ŧ' to "T",
      'ı' to "i", 'ĸ' to "k",
      'ŋ' to "ng", 'Ŋ' to "NG",
      'ĳ' to "ij", 'Ĳ' to "IJ",
      'ŀ' to "l", 'Ŀ' to "L",
      'ŉ' to "n", 'ſ' to "s",
    )

    private val asciiSpellOutVi: Map<Char, String> = mapOf(
      'a' to "a", 'b' to "bê", 'c' to "xê", 'd' to "đê", 'e' to "e",
      'f' to "ép", 'g' to "gờ", 'h' to "hát", 'i' to "i", 'j' to "gi",
      'k' to "ca", 'l' to "lờ", 'm' to "mờ", 'n' to "nờ", 'o' to "o",
      'p' to "pê", 'q' to "quy", 'r' to "rờ", 's' to "ét", 't' to "tê",
      'u' to "u", 'v' to "vê", 'w' to "vê đúp", 'x' to "ích", 'y' to "i", 'z' to "dét",
    )
  }

  /**
   * Phonemizes a pre-normalized chunk (which may include `<|emotion_k|>` and `<en>...</en>`).
   */
  fun phonemizeChunk(chunkText: String): String {
    val prepared = foldForeignLetters(sanitizeUnicode(chunkText))
    if (prepared.isBlank()) return ""

    // Detect if chunk looks predominantly English (for `common` disambiguation)
    val asciiWords = Regex("""\b[a-z]{2,}\b""").findAll(prepared).map { it.value }.toList()
    val hasViDiacritics = prepared.any { it !in '\u0000'..'\u007F' && it.isLetter() }
    val enCount = asciiWords.count { dict.hasEnglish(it) }
    val enContext = !hasViDiacritics && enCount >= 2

    val sb = StringBuilder()
    var lastIdx = 0
    for (enMatch in reEnSpan.findAll(prepared)) {
      if (enMatch.range.first > lastIdx) {
        appendSpanPhonemes(sb, prepared.substring(lastIdx, enMatch.range.first), forceEn = enContext)
      }
      appendSpanPhonemes(sb, enMatch.groupValues[1], forceEn = true)
      lastIdx = enMatch.range.last + 1
    }
    if (lastIdx < prepared.length) {
      appendSpanPhonemes(sb, prepared.substring(lastIdx), forceEn = enContext)
    }
    return sb.toString().trim()
  }

  private fun appendSpanPhonemes(sb: StringBuilder, text: String, forceEn: Boolean) {
    for (m in reWordOrPunct.findAll(text)) {
      val tok = m.value
      if (reEmotionTag.matches(tok)) {
        appendPhonemeToken(sb, tok, attachLeft = false)
        continue
      }

      val mappedPunct = normalizePunctToken(tok)
      if (mappedPunct != null) {
        if (mappedPunct.isNotEmpty()) {
          appendPhonemeToken(sb, mappedPunct, attachLeft = mappedPunct[0] in reAttachPunct)
        }
        continue
      }

      val lower = Normalizer.normalize(tok.lowercase(), Normalizer.Form.NFC)
      val ph = lookupToken(lower, preferEnglish = forceEn)
      if (ph.isNotEmpty()) {
        appendPhonemeToken(sb, ph, attachLeft = false)
      }
    }
  }

  private fun lookupToken(wordLower: String, preferEnglish: Boolean): String {
    dict.lookupCommon(wordLower)?.let { (vi, en) ->
      return (if (preferEnglish && en.isNotBlank()) en else vi).removePrefix("<en>").trim()
    }
    dict.lookupMerged(wordLower)?.let { raw ->
      return raw.removePrefix("<en>").trim()
    }

    // Handle hyphen/apostrophe compounds (e.g. "text-to-speech", "don't")
    if (wordLower.contains('-') || wordLower.contains('’') || wordLower.contains('\'')) {
      val normalizedApos = wordLower.replace('’', '\'')
      if (normalizedApos != wordLower) {
        dict.lookupCommon(normalizedApos)?.let { (vi, en) ->
          return (if (preferEnglish && en.isNotBlank()) en else vi).removePrefix("<en>").trim()
        }
        dict.lookupMerged(normalizedApos)?.let { return it.removePrefix("<en>").trim() }
      }
      val subParts = normalizedApos.split('-', '\'').filter { it.isNotEmpty() }
      if (subParts.size > 1) {
        val joined = subParts.mapNotNull { part ->
          dict.lookupCommon(part)?.let { (vi, en) ->
            (if (preferEnglish && en.isNotBlank()) en else vi).removePrefix("<en>").trim()
          } ?: dict.lookupMerged(part)?.removePrefix("<en>")?.trim()
            ?: fallbackSingleToken(part, preferEnglish)
        }
        if (joined.isNotEmpty()) return joined.joinToString(" ")
      }
    }

    return fallbackSingleToken(wordLower, preferEnglish)
  }

  private fun fallbackSingleToken(wordLower: String, preferEnglish: Boolean): String {
    if (wordLower.all { it in 'a'..'z' } && !preferEnglish && wordLower.length <= 2) {
      val spelled = wordLower.mapNotNull { ch ->
        val viLetter = asciiSpellOutVi[ch] ?: return@mapNotNull null
        dict.lookupMerged(viLetter)?.removePrefix("<en>")?.trim() ?: viLetter
      }
      if (spelled.isNotEmpty()) return spelled.joinToString(" ")
    }
    return fallbackGraphemePhonemize(wordLower)
  }

  private fun fallbackGraphemePhonemize(word: String): String {
    val nfd = Normalizer.normalize(word, Normalizer.Form.NFD)
    val base = StringBuilder()
    var tone = "1"
    for (ch in nfd) {
      when (ch) {
        '\u0300' -> tone = "2" // huyền
        '\u0309' -> tone = "4" // hỏi
        '\u0303' -> tone = "5" // ngã
        '\u0301' -> tone = "3" // sắc (in VieNeu vocab mapped via 'ɜ' or plain)
        '\u0323' -> tone = "6" // nặng
        '\u0306', '\u0302', '\u031B' -> base.append(ch)
        else -> if (ch.code !in 0x0300..0x036F) base.append(ch)
      }
    }
    val recomposed = Normalizer.normalize(base.toString(), Normalizer.Form.NFC)
      .replace("đ", "d")
      .replace("ă", "a")
      .replace("â", "a")
      .replace("ê", "e")
      .replace("ô", "o")
      .replace("ơ", "ə")
      .replace("ư", "u")
    val cleaned = recomposed.filter { it in 'a'..'z' || it == 'ə' || it == 'd' }
    if (cleaned.isEmpty()) return ""
    val toneSymbol = if (tone == "3") "ɜ" else if (tone == "1") "" else tone
    return "ˈ$cleaned$toneSymbol"
  }

  private fun normalizePunctToken(tok: String): String? {
    if (tok.any { it.isLetterOrDigit() }) return null
    val first = tok.firstOrNull { it in ".!?…,:;-–—" } ?: return ""
    return when (first) {
      '!', '?' -> first.toString()
      '.', '…' -> "."
      ',', ';', ':' -> ","
      '-', '–', '—' -> ","
      else -> ""
    }
  }

  private fun appendPhonemeToken(sb: StringBuilder, token: String, attachLeft: Boolean) {
    if (token.isEmpty()) return
    if (sb.isEmpty()) {
      sb.append(token)
    } else if (attachLeft) {
      sb.append(token)
    } else {
      sb.append(' ').append(token)
    }
  }

  internal fun sanitizeUnicode(text: String): String {
    val out = StringBuilder(text.length)
    for (c in text) {
      when (c) {
        '\u2018', '\u2019' -> out.append('\'')
        '\u2010', '\u2011' -> out.append('-')
        '\u27E8' -> out.append('(')
        '\u27E9' -> out.append(')')
        '\u2103' -> out.append("°C")
        '\u2109' -> out.append("°F")
        '\u2024', '\u2025', '\u2026' -> out.append('.')
        '\u200B', '\u200C', '\u00AD' -> out.append(' ')
        '\u200D', '\u2060', '\uFEFF', '\u034F', '\u180E' -> Unit
        '\n', '\r', '\t' -> out.append(c)
        else -> {
          if (c.isWhitespace()) out.append(' ')
          else if (!c.isISOControl()) out.append(c)
        }
      }
    }
    return Normalizer.normalize(out.toString(), Normalizer.Form.NFC)
  }

  internal fun foldForeignLetters(text: String): String {
    val out = StringBuilder(text.length)
    for (c in text) {
      if (c.code < 128 || !c.isLetter() || c in viLetterSet) {
        out.append(c)
        continue
      }
      val irr = irreducibleLatinFold[c]
      if (irr != null) {
        out.append(irr)
        continue
      }
      val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        .filter { ch -> ch.code !in 0x0300..0x036F && ch.code !in 0x1AB0..0x1AFF && ch.code !in 0x1DC0..0x1DFF }
      if (decomposed.isNotEmpty() && decomposed.all { it in 'A'..'Z' || it in 'a'..'z' }) {
        out.append(decomposed)
      } else {
        out.append(c)
      }
    }
    return out.toString()
  }
}
