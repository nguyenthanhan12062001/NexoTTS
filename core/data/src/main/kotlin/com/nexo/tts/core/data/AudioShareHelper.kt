package com.nexo.tts.core.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.nexo.tts.core.model.AudioExportFormat
import com.nexo.tts.core.nativetts.WavToM4aConverter
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ShareAudioFormat {
  M4A,
  WAV,
}

data class PreparedSharePayload(
  val files: List<File>,
  val mimeType: String,
  val totalBytes: Long,
  val usedFallbackWav: Boolean = false,
) {
  val fellBackToWav: Boolean
    get() = usedFallbackWav

  val exceedsWarningThreshold: Boolean
    get() = totalBytes > AudioShareHelper.DEFAULT_SIZE_WARNING_BYTES

  val exceedsSizeWarning: Boolean
    get() = exceedsWarningThreshold
}

/**
 * Unified sharing utility (T2):
 * - Defaults to M4A with on-demand cached transcoding and graceful WAV fallback.
 * - Resolves accurate MIME types from real file extensions (never hardcodes `audio/wav`).
 * - Supports single-item (`ACTION_SEND`) and multi-item (`ACTION_SEND_MULTIPLE`) sharing,
 *   with optional SRT subtitle attachment and 25 MB size warning detection.
 */
object AudioShareHelper {
  const val DEFAULT_SIZE_WARNING_BYTES: Long = 25L * 1024L * 1024L

  fun resolveMimeType(file: File): String = resolveMimeType(file.name)

  fun resolveMimeType(fileName: String): String {
    return when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
      "m4a", "mp4" -> "audio/mp4"
      "mp3" -> "audio/mpeg"
      "ogg", "oga" -> "audio/ogg"
      "wav" -> "audio/wav"
      "srt" -> "application/x-subrip"
      else -> "audio/*"
    }
  }

  fun resolveCommonMimeType(files: List<File>): String {
    if (files.isEmpty()) return "*/*"
    val mimes = files.map(::resolveMimeType).distinct()
    if (mimes.size == 1) return mimes.first()
    if (mimes.all { it.startsWith("audio/") }) return "audio/*"
    return "*/*"
  }

  suspend fun prepareSingle(
    context: Context,
    sourceWavFile: File,
    preferredFormat: ShareAudioFormat = ShareAudioFormat.M4A,
    srtFile: File? = null,
    displayTitle: String = sourceWavFile.nameWithoutExtension.ifBlank { "nexotts_audio" },
  ): Result<PreparedSharePayload> {
    val exportFmt = if (preferredFormat == ShareAudioFormat.WAV) AudioExportFormat.WAV else AudioExportFormat.M4A
    return prepareSingleShare(
      context = context,
      sourceAudioPath = sourceWavFile.absolutePath,
      format = exportFmt,
      srtFilePath = srtFile?.absolutePath,
      includeSrt = srtFile != null,
      displayTitle = displayTitle,
    )
  }

  suspend fun prepareMultiple(
    context: Context,
    sourceFiles: List<Pair<File, String>>,
    preferredFormat: ShareAudioFormat = ShareAudioFormat.M4A,
  ): Result<PreparedSharePayload> {
    val exportFmt = if (preferredFormat == ShareAudioFormat.WAV) AudioExportFormat.WAV else AudioExportFormat.M4A
    return prepareMultiShare(
      context = context,
      sourceItems = sourceFiles.map { (f, title) -> f.absolutePath to title },
      format = exportFmt,
    )
  }

  suspend fun prepareSingleShare(
    context: Context,
    sourceAudioPath: String,
    format: AudioExportFormat = AudioExportFormat.M4A,
    srtFilePath: String? = null,
    includeSrt: Boolean = false,
    displayTitle: String = "nexotts_audio",
  ): Result<PreparedSharePayload> = withContext(Dispatchers.IO) {
    runCatching {
      val src = File(sourceAudioPath)
      check(src.isFile) { "Source audio file is missing." }

      val (audioFile, fellBack) = resolveFormattedAudioFile(context, src, format, displayTitle)
      val files = mutableListOf(audioFile)
      if (includeSrt && !srtFilePath.isNullOrBlank()) {
        val srt = File(srtFilePath)
        if (srt.isFile) files += srt
      }
      PreparedSharePayload(
        files = files,
        mimeType = resolveCommonMimeType(files),
        totalBytes = files.sumOf { it.length() },
        usedFallbackWav = fellBack,
      )
    }
  }

  suspend fun prepareMultiShare(
    context: Context,
    sourceItems: List<Pair<String, String>>,
    format: AudioExportFormat = AudioExportFormat.M4A,
  ): Result<PreparedSharePayload> = withContext(Dispatchers.IO) {
    runCatching {
      val files = mutableListOf<File>()
      var anyFallback = false
      for ((path, title) in sourceItems) {
        val src = File(path)
        if (!src.isFile) continue
        val (readyFile, fellBack) = resolveFormattedAudioFile(context, src, format, title)
        if (fellBack) anyFallback = true
        files += readyFile
      }
      check(files.isNotEmpty()) { "No valid audio files selected." }
      PreparedSharePayload(
        files = files,
        mimeType = resolveCommonMimeType(files),
        totalBytes = files.sumOf { it.length() },
        usedFallbackWav = anyFallback,
      )
    }
  }

  fun launchShareChooser(
    context: Context,
    payload: PreparedSharePayload,
    chooserTitle: String,
  ): Boolean = launchShareIntent(context, payload, chooserTitle)

  fun launchShareIntent(
    context: Context,
    payload: PreparedSharePayload,
    chooserTitle: String,
  ): Boolean {
    if (payload.files.isEmpty()) return false
    val authority = "${context.packageName}.fileprovider"
    val uris = ArrayList<Uri>(payload.files.size)
    for (file in payload.files) {
      if (file.isFile) {
        uris += FileProvider.getUriForFile(context, authority, file)
      }
    }
    if (uris.isEmpty()) return false

    val intent = if (uris.size == 1) {
      Intent(Intent.ACTION_SEND).apply {
        type = payload.mimeType
        putExtra(Intent.EXTRA_STREAM, uris.first())
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    } else {
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = payload.mimeType
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }

    return runCatching {
      context.startActivity(Intent.createChooser(intent, chooserTitle))
      true
    }.getOrDefault(false)
  }

  private fun resolveFormattedAudioFile(
    context: Context,
    src: File,
    format: AudioExportFormat,
    displayTitle: String,
  ): Pair<File, Boolean> {
    val ext = src.extension.lowercase(Locale.ROOT)
    if (format == AudioExportFormat.WAV || ext == "m4a" || ext == "mp3") {
      return src to false
    }
    if (format == AudioExportFormat.M4A) {
      val shareDir = File(context.cacheDir, "share_m4a_cache").apply { mkdirs() }
      val safeBase = displayTitle
        .replace(Regex("""[^\p{L}\p{N}._-]+"""), "_")
        .trim('_')
        .take(40)
        .ifBlank { "nexotts_audio" }
      val cacheKey = "${src.name.hashCode()}_${src.length()}_${src.lastModified()}".replace('-', 'n')
      val cachedM4a = File(shareDir, "${safeBase}_$cacheKey.m4a")
      if (cachedM4a.isFile && cachedM4a.length() > 256L) {
        return cachedM4a to false
      }
      val converted = runCatching {
        WavToM4aConverter.convert(src, cachedM4a)
        cachedM4a
      }.getOrNull()
      if (converted != null && converted.isFile && converted.length() > 256L) {
        pruneShareCache(shareDir)
        return converted to false
      }
      runCatching { cachedM4a.delete() }
      return src to true
    }
    return src to false
  }

  private fun pruneShareCache(shareDir: File, maxFiles: Int = 24) {
    val files = shareDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
    if (files.size > maxFiles) {
      files.drop(maxFiles).forEach { runCatching { it.delete() } }
    }
  }
}
