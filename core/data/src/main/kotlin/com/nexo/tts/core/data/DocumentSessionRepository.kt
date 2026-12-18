package com.nexo.tts.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.nexo.tts.core.model.DocumentChapter
import com.nexo.tts.core.model.DocumentLibraryStore
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.DocumentSourceType
import com.nexo.tts.core.model.TextChunker
import java.io.File
import java.io.FileOutputStream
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
  private val coversDir = File(context.filesDir, "book_covers").apply { mkdirs() }

  private val initialStore = loadInitialStore()
  private val _documents = MutableStateFlow(initialStore.documents)
  val documents: StateFlow<List<DocumentSession>> = _documents.asStateFlow()

  private val _session = MutableStateFlow(resolveActive(initialStore))
  val session: StateFlow<DocumentSession?> = _session.asStateFlow()

  private var lastDeletedBackup: Pair<DocumentSession, ByteArray?>? = null

  private fun loadInitialStore(): DocumentLibraryStore {
    if (libraryFile.isFile) {
      val parsed = runCatching {
        json.decodeFromString<DocumentLibraryStore>(libraryFile.readText())
      }.getOrNull()
      if (parsed != null) {
        val valid = parsed.documents.filter { it.chunks.isNotEmpty() }
          .sortedByDescending { it.effectiveLastOpenedMs }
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
    author: String = "",
    coverBytes: ByteArray? = null,
    extractedChapters: List<ExtractedChapter> = emptyList(),
  ): DocumentSession = withContext(Dispatchers.IO) {
    val (chunks, chapters) = buildChunksAndChapters(rawText, extractedChapters)
    require(chunks.isNotEmpty()) { "Tài liệu không có đoạn văn bản nào đọc được." }

    val id = UUID.randomUUID().toString().take(8)
    val coverPath = coverBytes?.let { saveDownscaledCover(id, it) }
    val now = System.currentTimeMillis()

    val newSession = DocumentSession(
      id = id,
      title = title.trim().ifBlank { "Tài liệu" },
      sourceType = sourceType,
      chunks = chunks,
      currentChunkIndex = 0,
      updatedAtEpochMs = now,
      bookmarks = emptyList(),
      author = author.trim(),
      coverPath = coverPath,
      chapters = chapters,
      lastOpenedAtEpochMs = now,
      isFinished = false,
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
      val now = System.currentTimeMillis()
      val bumped = target.copy(updatedAtEpochMs = now, lastOpenedAtEpochMs = now)
      val updatedList = listOf(bumped) + _documents.value.filterNot { it.id == id }
      persistLocked(DocumentLibraryStore(activeDocumentId = bumped.id, documents = updatedList))
    }
  }

  suspend fun renameDocument(id: String, newTitle: String) = withContext(Dispatchers.IO) {
    val clean = newTitle.trim()
    if (clean.isEmpty()) return@withContext
    mutex.withLock {
      val updatedList = _documents.value.map { doc ->
        if (doc.id == id) doc.copy(title = clean, updatedAtEpochMs = System.currentTimeMillis()) else doc
      }
      persistLocked(DocumentLibraryStore(activeDocumentId = _session.value?.id, documents = updatedList))
    }
  }

  suspend fun setDocumentFinished(id: String, finished: Boolean) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val updatedList = _documents.value.map { doc ->
        if (doc.id == id) doc.copy(isFinished = finished, updatedAtEpochMs = System.currentTimeMillis()) else doc
      }
      persistLocked(DocumentLibraryStore(activeDocumentId = _session.value?.id, documents = updatedList))
    }
  }

  suspend fun updateDocumentVoiceAndPreset(
    id: String,
    voiceId: String?,
    speechPresetId: String?,
  ) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val updatedList = _documents.value.map { doc ->
        if (doc.id == id) {
          doc.copy(
            voiceId = voiceId,
            speechPresetId = speechPresetId,
            updatedAtEpochMs = System.currentTimeMillis(),
          )
        } else {
          doc
        }
      }
      persistLocked(DocumentLibraryStore(activeDocumentId = _session.value?.id, documents = updatedList))
    }
  }

  suspend fun deleteDocument(id: String) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val target = _documents.value.firstOrNull { it.id == id }
      if (target != null) {
        val coverFile = target.coverPath?.let(::File)
        val coverBackup = if (coverFile != null && coverFile.isFile) runCatching { coverFile.readBytes() }.getOrNull() else null
        lastDeletedBackup = target to coverBackup
        coverFile?.delete()
      }
      val remaining = _documents.value.filterNot { it.id == id }
      val nextActive = if (_session.value?.id == id) remaining.firstOrNull()?.id else _session.value?.id
      persistLocked(DocumentLibraryStore(activeDocumentId = nextActive, documents = remaining))
    }
  }

  suspend fun undoLastDelete(): Boolean = withContext(Dispatchers.IO) {
    mutex.withLock {
      val (restoredDoc, coverBytes) = lastDeletedBackup ?: return@withLock false
      lastDeletedBackup = null
      if (coverBytes != null && !restoredDoc.coverPath.isNullOrBlank()) {
        runCatching {
          File(restoredDoc.coverPath!!).apply {
            parentFile?.mkdirs()
            writeBytes(coverBytes)
          }
        }
      }
      val updatedList = (listOf(restoredDoc) + _documents.value.filterNot { it.id == restoredDoc.id })
        .take(MAX_SAVED_DOCUMENTS)
      persistLocked(DocumentLibraryStore(activeDocumentId = restoredDoc.id, documents = updatedList))
      true
    }
  }

  suspend fun updateChunkIndex(index: Int, documentId: String? = null) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val target = if (documentId != null) {
        _documents.value.firstOrNull { it.id == documentId }
      } else {
        _session.value
      } ?: return@withLock
      if (target.chunks.isEmpty()) return@withLock
      val clamped = index.coerceIn(0, target.chunks.lastIndex)
      val now = System.currentTimeMillis()
      val updated = target.copy(
        currentChunkIndex = clamped,
        updatedAtEpochMs = now,
        lastOpenedAtEpochMs = now,
        isFinished = if (clamped < target.chunks.lastIndex) false else target.isFinished,
      )
      val updatedList = _documents.value.map { if (it.id == updated.id) updated else it }
      persistLocked(DocumentLibraryStore(activeDocumentId = _session.value?.id ?: updated.id, documents = updatedList))
    }
  }

  suspend fun toggleBookmark(chunkIndex: Int, documentId: String? = null): Boolean = withContext(Dispatchers.IO) {
    mutex.withLock {
      val current = if (documentId != null) {
        _documents.value.firstOrNull { it.id == documentId }
      } else {
        _session.value
      } ?: return@withLock false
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
      persistLocked(DocumentLibraryStore(activeDocumentId = _session.value?.id ?: updated.id, documents = updatedList))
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

  private fun saveDownscaledCover(docId: String, rawBytes: ByteArray): String? {
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
      val maxDim = 420
      var sampleSize = 1
      while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
        sampleSize *= 2
      }
      val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
      val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null
      val outFile = File(coversDir, "cover_$docId.jpg")
      FileOutputStream(outFile).use { fos ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
      }
      bmp.recycle()
      outFile.absolutePath
    }.getOrNull()
  }

  companion object {
    private const val MAX_SAVED_DOCUMENTS = 40

    /**
     * Builds reader chunks strictly respecting chapter boundaries so a chunk never crosses two chapters (D1).
     */
    fun buildChunksAndChapters(
      rawText: String,
      extractedChapters: List<ExtractedChapter>,
    ): Pair<List<String>, List<DocumentChapter>> {
      if (extractedChapters.isNotEmpty()) {
        val allChunks = mutableListOf<String>()
        val chapters = mutableListOf<DocumentChapter>()
        var chIdx = 0
        for (ch in extractedChapters) {
          val chChunks = buildReaderChunks(ch.text)
          if (chChunks.isEmpty()) continue
          chapters += DocumentChapter(
            index = chIdx++,
            title = ch.title.trim().ifBlank { "Chương ${chIdx}" },
            startChunkIndex = allChunks.size,
            chunkCount = chChunks.size,
          )
          allChunks.addAll(chChunks)
        }
        if (allChunks.isNotEmpty()) {
          return allChunks to chapters
        }
      }
      val flat = buildReaderChunks(rawText)
      return flat to emptyList()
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
  }
}
