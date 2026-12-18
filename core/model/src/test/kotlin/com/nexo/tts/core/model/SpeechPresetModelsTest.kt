package com.nexo.tts.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechPresetModelsTest {

  @Test
  fun builtIns_containStorytellingNewsAndStudy() {
    val defaults = SpeechPresetDefaults.builtIns()
    assertEquals(3, defaults.size)
    assertTrue(defaults.all { it.isBuiltIn && !it.isHidden })
  }

  @Test
  fun decodePresets_handlesMalformedJsonAndMergesMissingBuiltIns() {
    assertEquals(3, SpeechPresetDefaults.decodePresets("{bad json").size)
    assertEquals(3, SpeechPresetDefaults.decodePresets("").size)

    val customOnly = SpeechPresetDefaults.encodePresets(
      listOf(
        SpeechPreset(
          id = "custom_1",
          name = "Podcast",
          speed = 1.02f,
          volume = 1.0f,
          pauseMs = 280,
          noiseScale = 0.65f,
          voiceId = "piper_vi_female",
        ),
      ),
    )
    val decoded = SpeechPresetDefaults.decodePresets(customOnly)
    assertEquals(4, decoded.size)
    val podcast = decoded.first { it.id == "custom_1" }
    assertEquals("piper_vi_female", podcast.voiceId)
  }

  @Test
  fun restoreDefaults_resetsBuiltInsAndKeepsCustomPresets() {
    val hiddenBuiltIn = SpeechPresetDefaults.builtIns().first().copy(isHidden = true, speed = 1.5f)
    val custom = SpeechPreset(id = "c1", name = "My Voice", speed = 1.1f)
    val restored = SpeechPresetDefaults.restoreDefaults(listOf(hiddenBuiltIn, custom))
    assertEquals(4, restored.size)
    assertTrue(restored.filter { it.isBuiltIn }.none { it.isHidden })
    assertTrue(restored.any { it.id == "c1" })
  }

  @Test
  fun deduplicateName_appendsNumericSuffixOnCollision() {
    val existing = listOf(
      SpeechPreset(id = "1", name = "Podcast"),
      SpeechPreset(id = "2", name = "Podcast (2)"),
    )
    assertEquals("Podcast (3)", SpeechPresetDefaults.deduplicateName("Podcast", existing))
    assertEquals("Podcast", SpeechPresetDefaults.deduplicateName("Podcast", existing, excludeId = "1"))
  }

  @Test
  fun matchesParams_detectsVoiceAndParameterDrift() {
    val preset = SpeechPreset(
      id = "p1",
      name = "Study",
      speed = 0.86f,
      volume = 1.0f,
      pauseMs = 420,
      noiseScale = 0.56f,
      voiceId = "voice_a",
    )
    val exact = TtsSynthesisParams(speed = 0.86f, volume = 1.0f, pauseMs = 420, noiseScale = 0.56f)
    assertTrue(preset.matchesParams(exact, selectedVoiceId = "voice_a"))
    assertFalse(preset.matchesParams(exact, selectedVoiceId = "voice_b"))
    assertFalse(preset.matchesParams(exact.copy(speed = 1.2f), selectedVoiceId = "voice_a"))
  }
}
