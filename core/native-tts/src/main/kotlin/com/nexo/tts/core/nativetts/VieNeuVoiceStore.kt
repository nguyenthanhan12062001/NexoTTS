package com.nexo.tts.core.nativetts

import java.io.File
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToLong

data class VieNeuVoiceData(
  val name: String,
  val gender: String,
  val description: String,
  val speakerEmb: FloatArray, // [192]
  val styleTokens: FloatArray, // [50 * 256]
)

@Serializable
data class ClonedVoiceRecord(
  val id: String,
  val name: String,
  val gender: String,
  val description: String = "",
  val createdAtEpochMs: Long = 0L,
  val speakerEmb: List<Float>,
  val styleTokens: List<Float>,
)

@Serializable
private data class VoicesJsonRoot(
  @SerialName("default_voice") val defaultVoice: String? = null,
  val presets: Map<String, VoicesJsonPreset> = emptyMap(),
)

@Serializable
private data class VoicesJsonPreset(
  val description: String = "",
  val gender: String = "",
  @SerialName("ref_seconds") val refSeconds: Float = 5.0f,
  @SerialName("speaker_emb") val speakerEmb: List<Float> = emptyList(),
  val style: List<List<Float>> = emptyList(),
)

object VieNeuVoiceStore {
  private val json = Json { ignoreUnknownKeys = true }
  const val SPEAKER_EMB_DIM = 192
  const val STYLE_LEN = 50
  const val STYLE_DIM = 256
  const val CLONE_FILE_SUFFIX = ".nexo_voice.json"

  fun loadPresets(voicesJsonFile: File): Pair<String?, Map<String, VieNeuVoiceData>> {
    if (!voicesJsonFile.isFile) return null to emptyMap()
    val parsed = json.decodeFromString<VoicesJsonRoot>(voicesJsonFile.readText(Charsets.UTF_8))
    val out = linkedMapOf<String, VieNeuVoiceData>()
    for ((name, p) in parsed.presets) {
      if (p.speakerEmb.size != SPEAKER_EMB_DIM || p.style.size != STYLE_LEN) continue
      val flatStyle = FloatArray(STYLE_LEN * STYLE_DIM)
      var ok = true
      for (r in 0 until STYLE_LEN) {
        val row = p.style[r]
        if (row.size != STYLE_DIM) {
          ok = false
          break
        }
        val base = r * STYLE_DIM
        for (c in 0 until STYLE_DIM) {
          flatStyle[base + c] = row[c]
        }
      }
      if (!ok) continue
      out[name] = VieNeuVoiceData(
        name = name,
        gender = p.gender,
        description = p.description,
        speakerEmb = p.speakerEmb.toFloatArray(),
        styleTokens = flatStyle,
      )
    }
    return parsed.defaultVoice to out
  }

  fun saveClonedVoice(
    cloningDir: File,
    name: String,
    gender: String,
    speakerEmb: FloatArray,
    styleTokens: FloatArray,
    description: String = "Voice Cloning · Offline",
  ): ClonedVoiceRecord {
    require(speakerEmb.size == SPEAKER_EMB_DIM) { "Expected 192 speaker embedding floats" }
    require(styleTokens.size == STYLE_LEN * STYLE_DIM) { "Expected 50x256 style tokens" }
    cloningDir.mkdirs()
    val id = UUID.randomUUID().toString().replace("-", "").take(10)
    val record = ClonedVoiceRecord(
      id = id,
      name = name.trim(),
      gender = gender.ifBlank { "Đa dạng" },
      description = description,
      createdAtEpochMs = System.currentTimeMillis(),
      speakerEmb = speakerEmb.map { ((it * 1_000_000.0).roundToLong() / 1_000_000.0).toFloat() },
      styleTokens = styleTokens.map { ((it * 100_000.0).roundToLong() / 100_000.0).toFloat() },
    )
    val file = File(cloningDir, "$id$CLONE_FILE_SUFFIX")
    file.writeText(json.encodeToString(record), Charsets.UTF_8)
    return record
  }

  fun listClonedVoices(cloningDir: File): List<ClonedVoiceRecord> {
    if (!cloningDir.isDirectory) return emptyList()
    return cloningDir.listFiles()
      ?.filter { it.isFile && it.name.endsWith(CLONE_FILE_SUFFIX) }
      ?.mapNotNull { file ->
        runCatching { json.decodeFromString<ClonedVoiceRecord>(file.readText(Charsets.UTF_8)) }.getOrNull()
      }
      ?.filter { it.speakerEmb.size == SPEAKER_EMB_DIM && it.styleTokens.size == STYLE_LEN * STYLE_DIM }
      ?.sortedByDescending { it.createdAtEpochMs }
      ?: emptyList()
  }

  fun loadClonedVoice(cloningDir: File, idOrPath: String): VieNeuVoiceData? {
    val file = if (idOrPath.endsWith(CLONE_FILE_SUFFIX) && File(idOrPath).isFile) {
      File(idOrPath)
    } else {
      val cleanId = idOrPath.removePrefix("clone:")
      File(cloningDir, "$cleanId$CLONE_FILE_SUFFIX")
    }
    if (!file.isFile) return null
    val rec = runCatching { json.decodeFromString<ClonedVoiceRecord>(file.readText(Charsets.UTF_8)) }.getOrNull()
      ?: return null
    if (rec.speakerEmb.size != SPEAKER_EMB_DIM || rec.styleTokens.size != STYLE_LEN * STYLE_DIM) return null
    return VieNeuVoiceData(
      name = rec.name,
      gender = rec.gender,
      description = rec.description,
      speakerEmb = rec.speakerEmb.toFloatArray(),
      styleTokens = rec.styleTokens.toFloatArray(),
    )
  }

  fun deleteClonedVoice(cloningDir: File, id: String): Boolean {
    val cleanId = id.removePrefix("clone:").removePrefix("clone_")
    return File(cloningDir, "$cleanId$CLONE_FILE_SUFFIX").delete()
  }
}
