package com.nexo.tts.core.data

import android.content.Context
import android.net.Uri
import com.nexo.tts.core.model.AudioExportFormat
import com.nexo.tts.core.model.AudioLibraryItem
import com.nexo.tts.core.nativetts.WavToM4aConverter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LibraryRepository(private val context: Context) {
  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
  }
  private val mutex = Mutex()
  private val audioDir = File(context.filesDir, "audio_library").apply { mkdirs() }
  private val indexFile = File(audioDir, "library_index.json")

  private val _items = MutableStateFlow<List<AudioLibraryItem>>(emptyList())
  val items: StateFlow<List<AudioLibraryItem>> = _items.asStateFlow()

  private var recentlyDeleted: List<Triple<AudioLibraryItem, ByteArray, ByteArray>> = emptyList()

  suspend fun reload() = withContext(Dispatchers.IO) {
    mutex.withLock {
      _items.value = readIndexLocked().filter { File(it.filePath).isFile }
    }
  }

  fun allocateOutputFile(id: String): File = File(audioDir, "nexo_$id.wav")

  fun allocateSrtFile(id: String): File = File(audioDir, "nexo_$id.srt")

  suspend fun addItem(item: AudioLibraryItem) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val updated = (listOf(item) + readIndexLocked().filterNot { it.id == item.id })
      writeIndexLocked(updated)
      _items.value = updated
    }
  }

  suspend fun renameItem(id: String, newTitle: String) = withContext(Dispatchers.IO) {
    val clean = newTitle.trim()
    if (clean.isEmpty()) return@withContext
    mutex.withLock {
      val updated = readIndexLocked().map { if (it.id == id) it.copy(title = clean) else it }
      writeIndexLocked(updated)
      _items.value = updated
    }
  }

  suspend fun deleteItems(ids: Set<String>) = withContext(Dispatchers.IO) {
    mutex.withLock {
      val current = readIndexLocked()
      val deletedBackup = mutableListOf<Triple<AudioLibraryItem, ByteArray, ByteArray>>()
      val remaining = mutableListOf<AudioLibraryItem>()
      for (item in current) {
        if (item.id in ids) {
          val f = File(item.filePath)
          val bytes = if (f.isFile) f.readBytes() else ByteArray(0)
          val srtFile = item.srtFilePath?.let(::File)
          val srtBytes = if (srtFile != null && srtFile.isFile) srtFile.readBytes() else ByteArray(0)
          deletedBackup += Triple(item, bytes, srtBytes)
          f.delete()
          srtFile?.delete()
        } else {
          remaining += item
        }
      }
      recentlyDeleted = deletedBackup
      writeIndexLocked(remaining)
      _items.value = remaining
    }
  }

  suspend fun undoLastDelete(): Boolean = withContext(Dispatchers.IO) {
    mutex.withLock {
      if (recentlyDeleted.isEmpty()) return@withContext false
      val restored = mutableListOf<AudioLibraryItem>()
      for ((item, bytes, srtBytes) in recentlyDeleted) {
        if (bytes.isNotEmpty()) {
          File(item.filePath).apply { parentFile?.mkdirs(); writeBytes(bytes) }
        }
        if (srtBytes.isNotEmpty() && !item.srtFilePath.isNullOrBlank()) {
          File(item.srtFilePath!!).apply { parentFile?.mkdirs(); writeBytes(srtBytes) }
        }
        restored += item
      }
      recentlyDeleted = emptyList()
      val updated = (restored + readIndexLocked()).distinctBy { it.id }
      writeIndexLocked(updated)
      _items.value = updated
      true
    }
  }

  suspend fun exportToUri(
    item: AudioLibraryItem,
    destUri: Uri,
    format: AudioExportFormat = AudioExportFormat.WAV,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      when (format) {
        AudioExportFormat.WAV -> {
          val src = File(item.filePath)
          check(src.isFile) { "Source audio file is missing." }
          context.contentResolver.openOutputStream(destUri)?.use { out ->
            src.inputStream().use { input -> input.copyTo(out) }
          } ?: error("Cannot write to selected destination.")
        }
        AudioExportFormat.M4A -> {
          val src = File(item.filePath)
          check(src.isFile) { "Source audio file is missing." }
          val tempM4a = File.createTempFile("nexo_export_", ".m4a", context.cacheDir)
          try {
            WavToM4aConverter.convert(src, tempM4a)
            context.contentResolver.openOutputStream(destUri)?.use { out ->
              tempM4a.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Cannot write to selected destination.")
          } finally {
            tempM4a.delete()
          }
        }
        AudioExportFormat.SRT -> {
          val srtPath = item.srtFilePath
          val srtFile = srtPath?.let(::File)
          check(srtFile != null && srtFile.isFile) { "Bản âm thanh này chưa có tệp phụ đề SRT." }
          context.contentResolver.openOutputStream(destUri)?.use { out ->
            srtFile.inputStream().use { input -> input.copyTo(out) }
          } ?: error("Cannot write to selected destination.")
        }
      }
      Unit
    }
  }

  private fun readIndexLocked(): List<AudioLibraryItem> {
    if (!indexFile.isFile) return emptyList()
    return runCatching {
      json.decodeFromString<List<AudioLibraryItem>>(indexFile.readText())
    }.getOrDefault(emptyList())
  }

  private fun writeIndexLocked(list: List<AudioLibraryItem>) {
    indexFile.writeText(json.encodeToString(list))
  }
}
