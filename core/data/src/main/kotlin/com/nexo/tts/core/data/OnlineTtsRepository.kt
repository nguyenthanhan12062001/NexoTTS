package com.nexo.tts.core.data

import android.util.Base64
import com.nexo.tts.core.model.OnlineProviderConfig
import com.nexo.tts.core.model.OnlineProviderType
import com.nexo.tts.core.model.VoiceProfile
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class OnlineTtsRepository {
  private val client = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(45, TimeUnit.SECONDS)
    .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
  private val json = Json { ignoreUnknownKeys = true }

  suspend fun testConnection(config: OnlineProviderConfig): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      require(config.apiKey.isNotBlank()) { "API key is empty." }
      when (config.provider) {
        OnlineProviderType.OPENAI -> {
          val req = Request.Builder()
            .url("https://api.openai.com/v1/models")
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .get()
            .build()
          client.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "OpenAI connection failed (HTTP ${resp.code})." }
            "Connected to OpenAI TTS"
          }
        }
        OnlineProviderType.GOOGLE_CLOUD -> {
          val req = Request.Builder()
            .url("https://texttospeech.googleapis.com/v1/voices?key=${config.apiKey.trim()}")
            .get()
            .build()
          client.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "Google Cloud TTS failed (HTTP ${resp.code})." }
            "Connected to Google Cloud TTS"
          }
        }
      }
    }
  }

  suspend fun synthesizeToAudioFile(
    text: String,
    voice: VoiceProfile,
    speed: Float,
    config: OnlineProviderConfig,
    outputFile: File,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      require(config.apiKey.isNotBlank()) { "Please configure an API key in Online Service settings." }
      outputFile.parentFile?.mkdirs()

      when (config.provider) {
        OnlineProviderType.OPENAI -> {
          val voiceName = when {
            voice.id.contains("onyx") -> "onyx"
            else -> "nova"
          }
          val payload = buildJsonObject {
            put("model", config.modelName.ifBlank { "tts-1" })
            put("input", text)
            put("voice", voiceName)
            put("speed", speed.coerceIn(0.25f, 4.0f))
            put("response_format", "wav")
          }.toString()

          val req = Request.Builder()
            .url("https://api.openai.com/v1/audio/speech")
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

          client.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "OpenAI synthesis error (HTTP ${resp.code})." }
            val body = checkNotNull(resp.body)
            outputFile.outputStream().use { out -> body.byteStream().copyTo(out) }
          }
        }

        OnlineProviderType.GOOGLE_CLOUD -> {
          val payload = buildJsonObject {
            put("input", buildJsonObject { put("text", text) })
            put("voice", buildJsonObject {
              put("languageCode", if (voice.languageCode == "vi") "vi-VN" else "en-US")
              put("name", config.modelName.ifBlank { "vi-VN-Wavenet-A" })
            })
            put("audioConfig", buildJsonObject {
              put("audioEncoding", "LINEAR16")
              put("speakingRate", speed.coerceIn(0.25f, 4.0f))
            })
          }.toString()

          val req = Request.Builder()
            .url("https://texttospeech.googleapis.com/v1/text:synthesize?key=${config.apiKey.trim()}")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

          client.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "Google Cloud TTS error (HTTP ${resp.code})." }
            val raw = resp.body?.string().orEmpty()
            val obj = json.parseToJsonElement(raw).jsonObject
            val audioContent = obj["audioContent"]?.jsonPrimitive?.content
              ?: error("Missing audioContent in Google Cloud response.")
            val decoded = Base64.decode(audioContent, Base64.DEFAULT)
            outputFile.writeBytes(decoded)
          }
        }
      }
      outputFile
    }
  }
}
