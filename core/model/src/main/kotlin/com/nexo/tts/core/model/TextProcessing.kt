package com.nexo.tts.core.model

import kotlin.math.ceil

object TextChunker {
  private val markdownPattern = Regex("""[*_#`~>\[\]]+""")
  private val multiSpacePattern = Regex("""\s+""")

  fun cleanForSpeech(rawText: String): String {
    return rawText
      .replace(markdownPattern, " ")
      .replace("\r\n", "\n")
      .replace(multiSpacePattern, " ")
      .trim()
  }

  fun splitIntoChunks(rawText: String, maxCharsPerChunk: Int = 220): List<TextChunk> {
    val cleaned = cleanForSpeech(rawText)
    if (cleaned.isEmpty()) return emptyList()

    val sentenceRegex = Regex("""(?<=[.!?…;\n])\s+""")
    val rawSentences = cleaned.split(sentenceRegex).map { it.trim() }.filter { it.isNotEmpty() }
    val result = mutableListOf<TextChunk>()
    var idx = 0

    for (sentence in rawSentences) {
      if (sentence.length <= maxCharsPerChunk) {
        result += TextChunk(idx++, sentence, estimateTextTokens(sentence))
      } else {
        // Split long sentence on commas or spaces without breaking words
        val clauses = sentence.split(Regex("""(?<=,)\s+"""))
        val buffer = StringBuilder()
        for (clause in clauses) {
          if (buffer.isNotEmpty() && buffer.length + clause.length + 1 > maxCharsPerChunk) {
            val part = buffer.toString().trim()
            if (part.isNotEmpty()) result += TextChunk(idx++, part, estimateTextTokens(part))
            buffer.clear()
          }
          if (clause.length > maxCharsPerChunk) {
            for (word in clause.split(' ')) {
              if (buffer.isNotEmpty() && buffer.length + word.length + 1 > maxCharsPerChunk) {
                val part = buffer.toString().trim()
                if (part.isNotEmpty()) result += TextChunk(idx++, part, estimateTextTokens(part))
                buffer.clear()
              }
              if (buffer.isNotEmpty()) buffer.append(' ')
              buffer.append(word)
            }
          } else {
            if (buffer.isNotEmpty()) buffer.append(' ')
            buffer.append(clause)
          }
        }
        val tail = buffer.toString().trim()
        if (tail.isNotEmpty()) result += TextChunk(idx++, tail, estimateTextTokens(tail))
      }
    }
    return result
  }

  fun estimateTextTokens(text: String): Int {
    if (text.isBlank()) return 0
    val words = text.trim().split(Regex("""\s+""")).size
    // Vietnamese/Latin phoneme + subword approximation (~1.35 tokens per word)
    return maxOf(1, ceil(words * 1.35).toInt())
  }
}

object TokenEstimator {
  fun estimate(rawText: String, engine: EngineType): TokenEstimate {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) {
      return TokenEstimate(0, 0, 0, 0, unitLabelFor(engine))
    }
    val words = trimmed.split(Regex("""\s+""")).size
    val chunks = TextChunker.splitIntoChunks(trimmed)
    val tokens = when (engine) {
      EngineType.PIPER, EngineType.KOKORO -> {
        // Phoneme-level unit approximation (~3.2 phoneme tokens per word or ~0.78 chars)
        maxOf(words, ceil(trimmed.length * 0.78).toInt())
      }
      EngineType.VIENEU_NANO -> maxOf(words, ceil(words * 1.4).toInt())
      EngineType.VIENEU_TURBO -> {
        // Autoregressive LLM text tokens + generated acoustic codec steps (~12 frames/word)
        maxOf(words, ceil(words * 1.45).toInt())
      }
      EngineType.ONLINE -> maxOf(1, ceil(trimmed.length / 4.0).toInt())
    }
    return TokenEstimate(
      characters = trimmed.length,
      words = words,
      estimatedTokens = tokens,
      chunkCount = chunks.size,
      billingUnitLabel = unitLabelFor(engine),
    )
  }

  private fun unitLabelFor(engine: EngineType): String = when (engine) {
    EngineType.PIPER, EngineType.KOKORO -> "phoneme tokens"
    EngineType.VIENEU_NANO, EngineType.VIENEU_TURBO -> "tokens"
    EngineType.ONLINE -> "API tokens"
  }
}
