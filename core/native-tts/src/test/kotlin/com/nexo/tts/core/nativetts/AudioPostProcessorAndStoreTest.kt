package com.nexo.tts.core.nativetts

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioPostProcessorAndStoreTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun normalizeLoudness_boostsQuietSignalAndRespectsPeakCeiling() {
    val quiet = FloatArray(16000) { i ->
      (0.02f * sin(2.0 * PI * 440.0 * i / 16000.0)).toFloat()
    }
    val normalized = AudioPostProcessor.normalizeLoudness(quiet, targetRms = 0.14f, peakCeiling = 0.94f)
    var sumSq = 0.0
    var maxPeak = 0f
    for (s in normalized) {
      sumSq += (s * s).toDouble()
      val a = abs(s)
      if (a > maxPeak) maxPeak = a
    }
    val rms = sqrt(sumSq / normalized.size).toFloat()
    assertTrue("Expected RMS boosted near 0.14, got $rms", rms > 0.05f)
    assertTrue("Expected peak <= 0.95, got $maxPeak", maxPeak <= 0.95f)
  }

  @Test
  fun resampleLinear_scalesOutputLengthProportionally() {
    val src = FloatArray(24000) { i -> sin(2.0 * PI * 220.0 * i / 24000.0).toFloat() }
    val dst = AudioPostProcessor.resampleLinear(src, 24000, 48000)
    assertEquals(48000, dst.size)
  }

  @Test
  fun analyzeSampleQuality_gradesCleanSpeechGoodAndShortClippedPoor() {
    val sr = 16000
    // 5 seconds of clean 300Hz tone with 0.3s quiet margin at start/end
    val clean = FloatArray(sr * 5) { i ->
      if (i < sr / 4 || i > sr * 4 + sr * 3 / 4) {
        0.001f
      } else {
        (0.25f * sin(2.0 * PI * 300.0 * i / sr)).toFloat()
      }
    }
    val goodReport = AudioPostProcessor.analyzeSampleQuality(DecodedMonoAudio(clean, sr))
    assertEquals(SampleQualityGrade.GOOD, goodReport.grade)
    assertTrue(goodReport.estimatedSnrDb > 18f)

    // 0.8 second heavily clipped signal
    val bad = FloatArray((sr * 0.8f).toInt()) { i ->
      if (i % 2 == 0) 0.999f else -0.999f
    }
    val poorReport = AudioPostProcessor.analyzeSampleQuality(DecodedMonoAudio(bad, sr))
    assertEquals(SampleQualityGrade.POOR, poorReport.grade)
    assertTrue(poorReport.warnings.isNotEmpty())
  }

  @Test
  fun vieNeuVoiceStore_averagesEmbeddingsAndImportsJsonBackup() {
    val dir = tempFolder.newFolder("clones")
    val averaged = VieNeuVoiceStore.averageEmbeddings(
      listOf(
        floatArrayOf(1f, 0f, 0f),
        floatArrayOf(0f, 1f, 0f),
      ),
    )
    assertEquals(3, averaged.size)
    val norm = sqrt(averaged[0] * averaged[0] + averaged[1] * averaged[1] + averaged[2] * averaged[2])
    assertEquals(1.0f, norm, 0.001f)
    assertEquals(averaged[0], averaged[1], 0.001f)

    val saved = VieNeuVoiceStore.saveClonedVoice(
      cloningDir = dir,
      name = "Giọng Mẫu Test",
      gender = "Nữ",
      speakerEmb = FloatArray(VieNeuVoiceStore.SPEAKER_EMB_DIM) { 0.1f },
      styleTokens = FloatArray(VieNeuVoiceStore.STYLE_LEN * VieNeuVoiceStore.STYLE_DIM) { 0.01f },
    )
    val savedFile = VieNeuVoiceStore.findClonedVoiceFile(dir, saved.id)
    assertTrue("Expected saved JSON file to exist", savedFile != null && savedFile.isFile)
    val rawJson = savedFile!!.readText(Charsets.UTF_8)
    val importDir = tempFolder.newFolder("import_dest")
    val imported = VieNeuVoiceStore.importClonedVoiceJson(importDir, rawJson).getOrThrow()
    assertEquals("Giọng Mẫu Test", imported.first)
    assertEquals(false, imported.second)
    assertEquals(1, VieNeuVoiceStore.listClonedVoices(importDir).size)
  }
}
