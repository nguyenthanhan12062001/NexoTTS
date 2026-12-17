package com.nexo.tts.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreModelTest {

  @Test
  fun `token estimator scales monotonically and switches billing unit by engine`() {
    val empty = TokenEstimator.estimate("   ", EngineType.VIENEU_TURBO)
    assertEquals(0, empty.estimatedTokens)
    assertEquals(0, empty.chunkCount)

    val sample = "Xin chào NexoTTS. Đây là kiểm thử ước lượng token và phân đoạn câu dài."
    val piper = TokenEstimator.estimate(sample, EngineType.PIPER)
    val turbo = TokenEstimator.estimate(sample, EngineType.VIENEU_TURBO)
    val turboOnnx = TokenEstimator.estimate(sample, EngineType.VIENEU_TURBO_ONNX)
    val online = TokenEstimator.estimate(sample, EngineType.ONLINE)

    assertTrue(piper.estimatedTokens > 0)
    assertTrue(turbo.estimatedTokens > 0)
    assertEquals(turbo.estimatedTokens, turboOnnx.estimatedTokens)
    assertTrue(online.estimatedTokens > 0)
    assertEquals("phoneme tokens", piper.billingUnitLabel)
    assertEquals("tokens", turbo.billingUnitLabel)
    assertEquals("tokens", turboOnnx.billingUnitLabel)
    assertEquals("API tokens", online.billingUnitLabel)
    assertEquals(2, turbo.chunkCount)
  }

  @Test
  fun `text chunker strips markdown and splits overly long sentences cleanly`() {
    val raw = "**Xin chào** thế giới! " + List(60) { "từ" }.joinToString(" ")
    val chunks = TextChunker.splitIntoChunks(raw, maxCharsPerChunk = 120)

    assertTrue(chunks.size >= 2)
    assertFalse(chunks.first().text.contains("**"))
    assertTrue(chunks.all { it.text.length <= 120 })
    assertEquals((0 until chunks.size).toList(), chunks.map { it.index })
  }

  @Test
  fun `acceleration policy enables gpu only for 64-bit vulkan devices and supports cpu fallback`() {
    val snapdragon778G = HardwareCapabilities(
      is64Bit = true,
      primaryAbi = "arm64-v8a",
      totalCpuCores = 8,
      bigCpuCores = 4,
      recommendedThreads = 4,
      gpuDeviceName = "Adreno (TM) 642L",
      vulkanApiVersion = "1.1.128",
      gpuSupported = true,
      availableRamMb = 6144L,
    )
    val cpuOnlyDevice = snapdragon778G.copy(gpuSupported = false, gpuDeviceName = "")

    assertTrue(LocalAccelerationPolicy.useGpu(AccelerationBackend.AUTO, snapdragon778G, EngineType.VIENEU_TURBO))
    assertFalse(LocalAccelerationPolicy.useGpu(AccelerationBackend.AUTO, snapdragon778G, EngineType.VIENEU_TURBO_ONNX))
    assertFalse(LocalAccelerationPolicy.useGpu(AccelerationBackend.AUTO, snapdragon778G, EngineType.PIPER))
    assertTrue(LocalAccelerationPolicy.useGpu(AccelerationBackend.GPU, snapdragon778G, EngineType.PIPER))
    assertFalse(LocalAccelerationPolicy.useGpu(AccelerationBackend.CPU, snapdragon778G, EngineType.VIENEU_TURBO))
    assertFalse(LocalAccelerationPolicy.useGpu(AccelerationBackend.GPU, cpuOnlyDevice, EngineType.VIENEU_TURBO))

    assertTrue(LocalAccelerationPolicy.retryOnCpu(gpuUsed = true, audioChunkEmitted = false, cancelled = false))
    assertFalse(LocalAccelerationPolicy.retryOnCpu(gpuUsed = true, audioChunkEmitted = true, cancelled = false))
    assertFalse(LocalAccelerationPolicy.retryOnCpu(gpuUsed = true, audioChunkEmitted = false, cancelled = true))
  }

  @Test
  fun `text chunker preserves paragraph newlines and normalizes Vietnamese abbreviations and units`() {
    val raw = "Họp tại TP.HCM ngày 2/9/2026.\nĐi bộ 5km đạt 50% mục tiêu."
    val chunks = TextChunker.splitIntoChunks(raw, maxCharsPerChunk = 220, languageCode = "vi")

    assertEquals(2, chunks.size)
    assertTrue(chunks[0].text.contains("thành phố Hồ Chí Minh"))
    assertTrue(chunks[0].text.contains("ngày hai tháng chín năm hai nghìn không trăm hai mươi sáu"))
    assertTrue(chunks[1].text.contains("năm ki lô mét"))
    assertTrue(chunks[1].text.contains("năm mươi phần trăm"))
  }

  @Test
  fun `text chunker leaves English numbers unexpanded when language is en`() {
    val raw = "Meeting in St. Louis on 2026-09-02.\nRun 5km today."
    val chunks = TextChunker.splitIntoChunks(raw, maxCharsPerChunk = 220, languageCode = "en")

    assertEquals(2, chunks.size)
    assertTrue(chunks[0].text.contains("2026-09-02"))
    assertFalse(chunks[0].text.contains("nghìn"))
  }

  @Test
  fun `pronunciation rule applier matches whole words longest first and protects en and emotion tags`() {
    val rules = listOf(
      PronunciationRule(id = "1", source = "AI", replacement = "ây ai", isEnabled = true, matchWholeWord = true, caseSensitive = true),
      PronunciationRule(id = "2", source = "Open AI", replacement = "âu pần ây ai", isEnabled = true, matchWholeWord = true, caseSensitive = false),
      PronunciationRule(id = "3", source = "API", replacement = "ây pi ai", isEnabled = true, matchWholeWord = true, caseSensitive = false),
      PronunciationRule(id = "4", source = "disabled", replacement = "no", isEnabled = false),
    )

    val input = "Open AI có API mới, ai cũng dùng AI <|emotion_1|> <en>API AI</en> và disabled."
    val out = PronunciationRuleApplier.apply(input, rules)

    assertTrue(out.contains("âu pần ây ai có ây pi ai mới"))
    assertTrue(out.contains("ai cũng dùng ây ai"))
    assertTrue(out.contains("<|emotion_1|>"))
    assertTrue(out.contains("<en>API AI</en>"))
    assertTrue(out.contains("disabled."))
  }

  @Test
  fun `document session clamps index and reports progress accurately`() {
    val session = DocumentSession(
      id = "doc1",
      title = "Book",
      sourceType = DocumentSourceType.EPUB,
      chunks = listOf("Ch1", "Ch2", "Ch3", "Ch4"),
      currentChunkIndex = 10,
    )
    assertEquals(3, session.clampedChunkIndex)
    assertEquals(1.0f, session.progressFraction, 0.001f)
  }
}
