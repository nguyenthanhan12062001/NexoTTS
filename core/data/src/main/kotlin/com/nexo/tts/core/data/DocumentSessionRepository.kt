package com.nexo.tts.core.data

import android.content.Context
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.DocumentSourceType
import com.nexo.tts.core.model.TextChunker
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class DocumentSessionRepository(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true }
  private val mutex = Mutex()
  private val sessionFile = File(context.filesDir, "reader_session.json")

  private val _session = MutableStateFlow(loadInitialSession())
  val session: StateFlow<DocumentSession?> = _session.asStateFlow()

  private fun loadInitialSession(): DocumentSession? {
    if (!sessionFile.isFile) return null
    return runCatching {
      json.decodeFromString<DocumentSession>(sessionFile.readText())
    }.getOrNull()?.takeIf { it.chunks.isNotEmpty() }
  }

  suspend fun openDocument(
    title: String,
    sourceType: DocumentSourceType,
    rawText: String,
  ): DocumentSession = withContext(Dispatchers.IO) {
    val chunks = buildReaderChunks(rawText)
    require(chunks.isNotEmpty()) { "Tài liệu không có đoạn văn bản nào đọc được." }
    val newSession = DocumentSession(
      id = UUID.randomUUID().toString().take(8),
      title = title.trim().ifBlank { "Tài liệu" },
      sourceType = sourceType,
      chunks = chunks,
      currentChunkIndex = 0,
      updatedAtEpochMs = System.currentTimeMillis(),
    )
    mutex.withLock {
      writeLocked(newSession)
      _session.value = newSession
    }
    newSession
  }

  suspend fun updateChunkIndex(index: Int) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val current = _session.value ?: return@withLock
      if (current.chunks.isEmpty()) return@withLock
      val clamped = index.coerceIn(0, current.chunks.lastIndex)
      if (clamped == current.currentChunkIndex) return@withLock
      val updated = current.copy(
        currentChunkIndex = clamped,
        updatedAtEpochMs = System.currentTimeMillis(),
      )
      writeLocked(updated)
      _session.value = updated
    }
  }

  suspend fun clearSession() = withContext(Dispatchers.IO) {
    mutex.withLock {
      runCatching { sessionFile.delete() }
      _session.value = null
    }
  }

  private fun writeLocked(session: DocumentSession) {
    val temp = File(sessionFile.parentFile, "${sessionFile.name}.tmp")
    temp.writeText(json.encodeToString(session))
    if (!temp.renameTo(sessionFile)) {
      sessionFile.writeText(temp.readText())
      temp.delete()
    }
  }

  private fun buildReaderChunks(rawText: String): List<String> {
    // Keep reader segments cleanly split without normalizing away abbreviations prematurely
    // so custom pronunciation rules & VieNeu normalization apply fresh per chunk.
    val cleaned = TextChunker.cleanForSpeech(rawText)
    if (cleaned.isEmpty()) return emptyList()
    return TextChunker.splitIntoChunks(
      rawText = cleaned,
      maxCharsPerChunk = 280,
      languageCode = "raw",
    ).map { it.text }.filter { it.isNotBlank() }
  }
}
