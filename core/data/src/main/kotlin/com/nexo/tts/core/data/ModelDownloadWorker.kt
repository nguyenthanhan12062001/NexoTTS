package com.nexo.tts.core.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request

class ModelDownloadWorker(
  context: Context,
  params: WorkerParameters,
) : CoroutineWorker(context, params) {

  override suspend fun doWork(): Result {
    val modelId = inputData.getString(KEY_MODEL_ID) ?: return Result.failure()
    val spec = ModelCatalog.findModel(modelId)
      ?: return Result.failure(workDataOf(KEY_ERROR to "Unknown model id: $modelId"))

    // Ensure shared espeak-ng-data is provisioned for offline TTS engines (Piper / Kokoro)
    if (spec.engine == com.nexo.tts.core.model.EngineType.PIPER || spec.engine == com.nexo.tts.core.model.EngineType.KOKORO) {
      runCatching { ensureEspeakData(applicationContext) }
    }

    val modelDir = File(applicationContext.filesDir, "models/$modelId").apply { mkdirs() }
    val totalExpected = spec.files.sumOf { it.bytes.coerceAtLeast(1L) }
    var completedBeforeCurrent = 0L

    return try {
      for (artifact in spec.files) {
        val target = File(modelDir, artifact.relativePath)
        target.parentFile?.mkdirs()
        if (target.isFile && target.length() > 0L && (artifact.sha256.isBlank() || sha256(target) == artifact.sha256)) {
          completedBeforeCurrent += artifact.bytes
          continue
        }

        val part = File(modelDir, "${artifact.relativePath}.part")
        val request = Request.Builder()
          .url(artifact.downloadUrl)
          .header("User-Agent", "NexoTTS-Android-App")
          .build()

        client.newCall(request).execute().use { response ->
          check(response.isSuccessful) { "HTTP ${response.code} downloading ${artifact.relativePath}" }
          val body = checkNotNull(response.body) { "Empty body for ${artifact.relativePath}" }
          val contentType = response.header("Content-Type").orEmpty()
          if (contentType.contains("text/html", ignoreCase = true)) {
            error("Download URL for ${artifact.relativePath} returned HTML instead of binary (check Hugging Face LFS link).")
          }

          val contentLen = body.contentLength().takeIf { it > 0L } ?: artifact.bytes
          var downloadedFile = 0L
          var lastTick = 0L

          body.byteStream().use { input ->
            part.outputStream().use { output ->
              val buffer = ByteArray(64 * 1024)
              while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                downloadedFile += read
                val now = System.nanoTime()
                if (now - lastTick > 250_000_000L) {
                  setProgress(
                    workDataOf(
                      KEY_DOWNLOADED to (completedBeforeCurrent + downloadedFile),
                      KEY_TOTAL to totalExpected.coerceAtLeast(completedBeforeCurrent + contentLen),
                      KEY_PHASE to "downloading",
                    )
                  )
                  lastTick = now
                }
              }
              output.fd.sync()
            }
          }
        }

        setProgress(workDataOf(KEY_PHASE to "verifying"))
        currentCoroutineContext().ensureActive()
        if (artifact.sha256.isNotBlank()) {
          val digest = sha256(part)
          check(digest.equals(artifact.sha256, ignoreCase = true)) {
            part.delete()
            "Checksum mismatch for ${artifact.relativePath}"
          }
        }
        check(part.renameTo(target)) { "Failed to install ${artifact.relativePath}" }
        completedBeforeCurrent += artifact.bytes
      }

      File(modelDir, ".installed.ok").writeText("installed=${System.currentTimeMillis()}\n")
      Result.success()
    } catch (e: Exception) {
      if (e is kotlinx.coroutines.CancellationException) throw e
      Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Model download failed")))
    }
  }

  private fun ensureEspeakData(context: Context) {
    val espeakDir = File(context.filesDir, "espeak-ng-data")
    if (File(espeakDir, "phontab").isFile) return
    espeakDir.mkdirs()

    val zipUrl = "https://github.com/csukuangfj/espeak-ng-data/archive/refs/heads/master.zip"
    val zipFile = File(context.cacheDir, "espeak-ng-data-master.zip")
    try {
      val req = Request.Builder()
        .url(zipUrl)
        .header("User-Agent", "NexoTTS-Android-App")
        .build()
      client.newCall(req).execute().use { resp ->
        check(resp.isSuccessful) { "HTTP ${resp.code} downloading espeak-ng-data" }
        resp.body?.byteStream()?.use { input ->
          zipFile.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Empty body for espeak-ng-data")
      }

      ZipInputStream(zipFile.inputStream()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          val name = entry.name
          val parts = name.split('/')
          val espeakIndex = parts.indexOf("espeak-ng-data")
          val effectiveParts = if (espeakIndex >= 0 && espeakIndex < parts.size - 1) {
            parts.subList(espeakIndex + 1, parts.size)
          } else if (parts.size > 1) {
            parts.subList(1, parts.size)
          } else {
            emptyList()
          }
          val subPath = effectiveParts.joinToString("/")
          if (subPath.isNotBlank()) {
            val dest = File(espeakDir, subPath).canonicalFile
            val basePath = espeakDir.canonicalFile.absolutePath
            if (!dest.absolutePath.startsWith(basePath)) {
              throw SecurityException("Bad zip entry path: $subPath")
            }
            if (entry.isDirectory) {
              dest.mkdirs()
            } else {
              dest.parentFile?.mkdirs()
              dest.outputStream().use { out -> zis.copyTo(out) }
            }
          }
          entry = zis.nextEntry
        }
      }
      check(File(espeakDir, "phontab").isFile) { "espeak-ng-data extraction incomplete: missing phontab" }
      File(espeakDir, ".ok").writeText("ok=${System.currentTimeMillis()}\n")
    } finally {
      zipFile.delete()
    }
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buf = ByteArray(64 * 1024)
      while (true) {
        val n = input.read(buf)
        if (n < 0) break
        digest.update(buf, 0, n)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  companion object {
    const val KEY_MODEL_ID = "model_id"
    const val KEY_DOWNLOADED = "downloaded"
    const val KEY_TOTAL = "total"
    const val KEY_PHASE = "phase"
    const val KEY_ERROR = "error"

    private val client = OkHttpClient.Builder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }
}
