package com.nexo.tts.core.model

import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SpeechPreset(
  val id: String,
  val name: String,
  val builtInKey: String? = null,
  val isBuiltIn: Boolean = false,
  val isHidden: Boolean = false,
  val speed: Float = 1.0f,
  val volume: Float = 1.0f,
  val pauseMs: Int = 220,
  val noiseScale: Float = 0.667f,
  val voiceId: String? = null,
) {
  fun applyTo(params: TtsSynthesisParams, engine: EngineType): TtsSynthesisParams {
    val supportsNoise = engine != EngineType.ONLINE
    return params.copy(
      speed = speed.coerceIn(0.5f, 2.0f),
      volume = volume.coerceIn(0.2f, 2.0f),
      pauseMs = if (engine == EngineType.ONLINE) params.pauseMs else pauseMs.coerceIn(0, 1200),
      noiseScale = if (supportsNoise) noiseScale.coerceIn(0.1f, 1.2f) else params.noiseScale,
    )
  }

  fun matchesParams(params: TtsSynthesisParams, selectedVoiceId: String? = null): Boolean {
    val speedOk = abs(params.speed - speed) < 0.02f
    val volOk = abs(params.volume - volume) < 0.02f
    val pauseOk = abs(params.pauseMs - pauseMs) <= 10
    val noiseOk = abs(params.noiseScale - noiseScale) < 0.03f
    val voiceOk = voiceId == null || selectedVoiceId == null || voiceId == selectedVoiceId
    return speedOk && volOk && pauseOk && noiseOk && voiceOk
  }
}

object SpeechPresetDefaults {
  const val KEY_STORYTELLING = "storytelling"
  const val KEY_NEWS = "news"
  const val KEY_STUDY = "study"

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun builtIns(): List<SpeechPreset> = listOf(
    SpeechPreset(
      id = "preset_storytelling",
      name = "Storytelling",
      builtInKey = KEY_STORYTELLING,
      isBuiltIn = true,
      speed = 0.94f,
      volume = 1.0f,
      pauseMs = 340,
      noiseScale = 0.72f,
    ),
    SpeechPreset(
      id = "preset_news",
      name = "News",
      builtInKey = KEY_NEWS,
      isBuiltIn = true,
      speed = 1.08f,
      volume = 1.05f,
      pauseMs = 160,
      noiseScale = 0.52f,
    ),
    SpeechPreset(
      id = "preset_study",
      name = "Study",
      builtInKey = KEY_STUDY,
      isBuiltIn = true,
      speed = 0.86f,
      volume = 1.0f,
      pauseMs = 420,
      noiseScale = 0.56f,
    ),
  )

  fun decodePresets(rawJson: String?): List<SpeechPreset> {
    if (rawJson.isNullOrBlank()) return builtIns()
    val parsed = runCatching {
      json.decodeFromString<List<SpeechPreset>>(rawJson)
    }.getOrNull() ?: return builtIns()
    if (parsed.isEmpty()) return builtIns()

    val defaultsById = builtIns().associateBy { it.id }
    val seenIds = HashSet<String>()
    val merged = ArrayList<SpeechPreset>(parsed.size + defaultsById.size)
    for (p in parsed) {
      if (p.id.isNotBlank() && seenIds.add(p.id)) {
        merged += p
      }
    }
    for (def in builtIns()) {
      if (seenIds.add(def.id)) {
        merged += def
      }
    }
    return merged
  }

  fun encodePresets(presets: List<SpeechPreset>): String = json.encodeToString(presets)

  fun restoreDefaults(existing: List<SpeechPreset>): List<SpeechPreset> {
    val customOnly = existing.filterNot { it.isBuiltIn }
    return builtIns() + customOnly
  }

  fun deduplicateName(desiredName: String, existing: List<SpeechPreset>, excludeId: String? = null): String {
    val base = desiredName.trim().ifBlank { "Preset" }
    val existingNames = existing
      .filter { it.id != excludeId && !it.isHidden }
      .map { it.name.trim().lowercase() }
      .toSet()
    if (base.lowercase() !in existingNames) return base
    var suffix = 2
    while ("$base ($suffix)".lowercase() in existingNames) {
      suffix++
    }
    return "$base ($suffix)"
  }
}
