package com.nexo.tts.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class DocumentSourceType(val label: String) {
  EPUB("EPUB"),
  PDF("PDF"),
  TXT("TXT"),
  EDITOR("Studio"),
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
) {
  val totalChunks: Int
    get() = chunks.size

  val clampedChunkIndex: Int
    get() = if (chunks.isEmpty()) 0 else currentChunkIndex.coerceIn(0, chunks.lastIndex)

  val progressFraction: Float
    get() = if (chunks.isEmpty()) 0f else ((clampedChunkIndex + 1).toFloat() / chunks.size).coerceIn(0f, 1f)
}

@Serializable
data class DocumentLibraryStore(
  val activeDocumentId: String? = null,
  val documents: List<DocumentSession> = emptyList(),
)

data class SleepTimerState(
  val selectedMinutes: Int = 0,
  val remainingSeconds: Int = 0,
) {
  val isActive: Boolean
    get() = remainingSeconds > 0
}

enum class AudioExportFormat(val extension: String, val mimeType: String) {
  WAV("wav", "audio/wav"),
  M4A("m4a", "audio/mp4"),
  SRT("srt", "application/x-subrip"),
}
