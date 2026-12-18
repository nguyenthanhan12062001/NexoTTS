package com.nexo.tts.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class SynthesisJobStatus {
  QUEUED,
  RUNNING,
  PAUSED,
  DONE,
  FAILED,
  CANCELED,
}

@Serializable
data class SynthesisJob(
  val id: String,
  val title: String,
  val text: String,
  val voiceId: String,
  val voiceName: String,
  val modelId: String,
  val engine: EngineType,
  val languageLabel: String,
  val isOnline: Boolean = false,
  val params: TtsSynthesisParams = TtsSynthesisParams(),
  val presetName: String? = null,
  val status: SynthesisJobStatus = SynthesisJobStatus.QUEUED,
  val progressCompleted: Int = 0,
  val progressTotal: Int = 0,
  val outputLibraryItemId: String? = null,
  val errorMessage: String? = null,
  val createdAtEpochMs: Long = 0L,
  val updatedAtEpochMs: Long = 0L,
) {
  val isTerminal: Boolean
    get() = status == SynthesisJobStatus.DONE ||
      status == SynthesisJobStatus.FAILED ||
      status == SynthesisJobStatus.CANCELED

  val isActive: Boolean
    get() = status == SynthesisJobStatus.QUEUED || status == SynthesisJobStatus.RUNNING
}

/**
 * Splits long pasted texts into clean batches on paragraph/sentence boundaries for T1 queue jobs.
 */
object BatchTextSplitter {
  fun split(rawText: String, maxCharsPerBatch: Int = 4_000): List<String> {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.length <= maxCharsPerBatch) return listOf(trimmed)

    val paragraphs = trimmed.replace("\r\n", "\n").split(Regex("""\n{2,}"""))
      .map { it.trim() }
      .filter { it.isNotEmpty() }

    val batches = mutableListOf<String>()
    val current = StringBuilder()

    fun flush() {
      val s = current.toString().trim()
      if (s.isNotEmpty()) batches += s
      current.clear()
    }

    for (para in paragraphs) {
      if (para.length > maxCharsPerBatch) {
        flush()
        val sentences = para.split(Regex("""(?<=[.!?…])\s+"""))
        for (sent in sentences) {
          if (current.isNotEmpty() && current.length + 1 + sent.length > maxCharsPerBatch) {
            flush()
          }
          if (sent.length > maxCharsPerBatch) {
            var idx = 0
            while (idx < sent.length) {
              val end = (idx + maxCharsPerBatch).coerceAtMost(sent.length)
              batches += sent.substring(idx, end).trim()
              idx = end
            }
          } else {
            if (current.isNotEmpty()) current.append(' ')
            current.append(sent)
          }
        }
        flush()
      } else {
        if (current.isNotEmpty() && current.length + 2 + para.length > maxCharsPerBatch) {
          flush()
        }
        if (current.isNotEmpty()) current.append("\n\n")
        current.append(para)
      }
    }
    flush()
    return batches
  }
}
