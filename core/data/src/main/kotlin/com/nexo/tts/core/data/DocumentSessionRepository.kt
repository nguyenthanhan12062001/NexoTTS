package com.nexo.tts.core.data

import android.content.Context
import com.nexo.tts.core.model.DocumentLibraryStore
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
  private val legacySessionFile = File(context.filesDir, "reader_session.json")
  private val libraryFile = File(context.filesDir, "reader_library.json")

  private val initialStore = loadInitialStore()
  private val _documents = MutableStateFlow(initialStore.documents)
  val documents: StateFlow<List<DocumentSession>> = _documents.asStateFlow()

  private val _session = MutableStateFlow(resolveActive(initialStore))
  val session: StateFlow<DocumentSession?> = _session.asStateFlow()

  private fun loadInitialStore(): DocumentLibraryStore {
    if (libraryFile.isFile) {
      val parsed = runCatching {
        json.decodeFromString<DocumentLibraryStore>(libraryFile.readText())
      }.getOrNull()
      if (parsed != null) {
        val valid = parsed.documents.filter { it.chunks.isNotEmpty() }
          .sortedByDescending { it.updatedAtEpochMs }
        return DocumentLibraryStore(
          activeDocumentId = parsed.activeDocumentId?.takeIf { id -> valid.any { it.id == id } }
            ?: valid.firstOrNull()?.id,
          documents = valid,
        )
      }
    }
    if (legacySessionFile.isFile) {
      val legacy = runCatching {
        json.decodeFromString<DocumentSession>(legacySessionFile.readText())
      }.getOrNull()?.takeIf { it.chunks.isNotEmpty() }
      if (legacy != null) {
        return DocumentLibraryStore(activeDocumentId = legacy.id, documents = listOf(legacy))
      }
    }
    return DocumentLibraryStore()
  }

  private fun resolveActive(store: DocumentLibraryStore): DocumentSession? {
    val activeId = store.activeDocumentId ?: return store.documents.firstOrNull()
    return store.documents.firstOrNull { it.id == activeId } ?: store.documents.firstOrNull()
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
      bookmarks = emptyList(),
    )
    mutex.withLock {
      val updatedList = (listOf(newSession) + _documents.value.filterNot { it.id == newSession.id })
        .take(MAX_SAVED_DOCUMENTS)
      persistLocked(DocumentLibraryStore(activeDocumentId = newSession.id, documents = updatedList))
    }
    newSession
  }

  suspend fun selectDocument(id: String) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val target = _documents.value.firstOrNull { it.id == id } ?: return@withLock
      val bumped = target.copy(updatedAtEpochMs = System.currentTimeMillis())
      val updatedList = listOf(bumped) + _documents.value.filterNot { it.id == id }
      persistLocked(DocumentLibraryStore(activeDocumentId = bumped.id, documents = updatedList))
    }
  }

  suspend fun deleteDocument(id: String) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val remaining = _documents.value.filterNot { it.id == id }
      val nextActive = if (_session.value?.id == id) remaining.firstOrNull()?.id else _session.value?.id
      persistLocked(DocumentLibraryStore(activeDocumentId = nextActive, documents = remaining))
    }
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
      val updatedList = _documents.value.map { if (it.id == updated.id) updated else it }
      persistLocked(DocumentLibraryStore(activeDocumentId = updated.id, documents = updatedList))
    }
  }

  suspend fun toggleBookmark(chunkIndex: Int): Boolean = withContext(Dispatchers.IO) {
    mutex.withLock {
      val current = _session.value ?: return@withLock false
      if (current.chunks.isEmpty()) return@withLock false
      val clamped = chunkIndex.coerceIn(0, current.chunks.lastIndex)
      val exists = clamped in current.bookmarks
      val nextBookmarks = if (exists) {
        current.bookmarks - clamped
      } else {
        (current.bookmarks + clamped).distinct().sorted()
      }
      val updated = current.copy(
        bookmarks = nextBookmarks,
        updatedAtEpochMs = System.currentTimeMillis(),
      )
      val updatedList = _documents.value.map { if (it.id == updated.id) updated else it }
      persistLocked(DocumentLibraryStore(activeDocumentId = updated.id, documents = updatedList))
      !exists
    }
  }

  suspend fun clearSession() = withContext(Dispatchers.IO) {
    val activeId = _session.value?.id ?: return@withContext
    deleteDocument(activeId)
  }

  private fun persistLocked(store: DocumentLibraryStore) {
    val temp = File(libraryFile.parentFile, "${libraryFile.name}.tmp")
    temp.writeText(json.encodeToString(store))
    if (!temp.renameTo(libraryFile)) {
      libraryFile.writeText(temp.readText())
      temp.delete()
    }
    _documents.value = store.documents
    _session.value = resolveActive(store)
  }

  private fun buildReaderChunks(rawText: String): List<String> {
    val cleaned = TextChunker.cleanForSpeech(rawText)
    if (cleaned.isEmpty()) return emptyList()
    return TextChunker.splitIntoChunks(
      rawText = cleaned,
      maxCharsPerChunk = 280,
      languageCode = "raw",
    ).map { it.text }.filter { it.isNotBlank() }
  }

  companion object {
    private const val MAX_SAVED_DOCUMENTS = 20
  }
}
