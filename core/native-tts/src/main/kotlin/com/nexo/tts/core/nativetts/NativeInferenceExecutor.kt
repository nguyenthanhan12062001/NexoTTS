package com.nexo.tts.core.nativetts

import android.content.Context
import android.net.Uri
import com.nexo.tts.core.model.AccelerationBackend
import com.nexo.tts.core.model.ClonedVoiceTuning
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.HardwareCapabilities
import com.nexo.tts.core.model.LocalAccelerationPolicy
import com.nexo.tts.core.model.PronunciationRule
import com.nexo.tts.core.model.PronunciationRuleApplier
import com.nexo.tts.core.model.TextChunker
import com.nexo.tts.core.model.TtsModelSpec
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.model.VieNeuDialect
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

data class ResolvedModelPaths(
  val modelDir: File,
  val modelFile: File,
  val tokensFile: File?,
  val lexiconFile: File?,
  val voicesFile: File?,
  val espeakDataDir: File?,
  val codecFile: File?,
  val lexiconSpec: String? = lexiconFile?.absolutePath,
)

data class SynthesisProgress(
  val completedChunks: Int,
  val totalChunks: Int,
  val activeBackend: String,
)

data class NativeSynthesisOutput(
  val wavFile: File,
  val durationMs: Long,
  val sampleRateHz: Int,
  val tokensProcessed: Int,
  val backendUsed: String,
)

class NativeInferenceExecutor(private val context: Context) {
  private val inferenceDispatcher = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "nexo-native-inference").apply { priority = Thread.NORM_PRIORITY + 1 }
  }.asCoroutineDispatcher()

  @Volatile
  private var cachedHardware: HardwareCapabilities? = null

  @Volatile
  private var cachedNanoEngine: VieNeuNanoEngine? = null
  private var cachedNanoDir: String? = null
  @Volatile
  private var cachedTurboEngine: VieNeuTurboOnnxEngine? = null
  private var cachedTurboDir: String? = null
  private var cachedPhonemizer: SeaG2pPhonemizer? = null
  private var cachedDictPath: String? = null

  suspend fun probeHardware(): HardwareCapabilities = withContext(inferenceDispatcher) {
    NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
  }

  fun cancelCurrent() {
    NativeTtsBridge.nativeCancel()
    cachedNanoEngine?.cancel()
    cachedTurboEngine?.cancel()
  }

  suspend fun release() = withContext(inferenceDispatcher) {
    releaseNanoLocked()
    releaseTurboLocked()
    NativeTtsBridge.nativeReleaseModel()
  }

  private fun releaseNanoLocked() {
    runCatching { cachedNanoEngine?.release() }
    cachedNanoEngine = null
    cachedNanoDir = null
  }

  private fun releaseTurboLocked() {
    runCatching { cachedTurboEngine?.release() }
    cachedTurboEngine = null
    cachedTurboDir = null
  }

  private fun getOrInitNanoLocked(modelDir: File, threads: Int): Pair<VieNeuNanoEngine, SeaG2pPhonemizer> {
    if (NativeTtsBridge.isLibraryLoaded) {
      NativeTtsBridge.nativeReleaseModel()
    }
    releaseTurboLocked()
    val dirPath = modelDir.absolutePath
    val engine = if (cachedNanoEngine != null && cachedNanoDir == dirPath) {
      cachedNanoEngine!!
    } else {
      releaseNanoLocked()
      VieNeuNanoEngine(modelDir = modelDir, numThreads = threads).also {
        cachedNanoEngine = it
        cachedNanoDir = dirPath
      }
    }
    val phonemizer = getOrInitPhonemizerLocked(modelDir)
    engine.resetCancel()
    return engine to phonemizer
  }

  private fun getOrInitTurboLocked(modelDir: File, threads: Int): Pair<VieNeuTurboOnnxEngine, SeaG2pPhonemizer> {
    if (NativeTtsBridge.isLibraryLoaded) {
      NativeTtsBridge.nativeReleaseModel()
    }
    releaseNanoLocked()
    val dirPath = modelDir.absolutePath
    val engine = if (cachedTurboEngine != null && cachedTurboDir == dirPath) {
      cachedTurboEngine!!
    } else {
      releaseTurboLocked()
      VieNeuTurboOnnxEngine(modelDir = modelDir, numThreads = threads).also {
        cachedTurboEngine = it
        cachedTurboDir = dirPath
      }
    }
    val phonemizer = getOrInitPhonemizerLocked(modelDir)
    engine.resetCancel()
    return engine to phonemizer
  }

  private fun getOrInitPhonemizerLocked(modelDir: File): SeaG2pPhonemizer {
    val dictFile = File(modelDir, "sea_g2p.bin")
    require(dictFile.isFile && dictFile.length() > 32L) {
      "Thiếu tệp từ điển sea_g2p.bin trong thư mục mô hình."
    }
    return if (cachedPhonemizer != null && cachedDictPath == dictFile.absolutePath) {
      cachedPhonemizer!!
    } else {
      SeaG2pPhonemizer.load(dictFile).also {
        cachedPhonemizer = it
        cachedDictPath = dictFile.absolutePath
      }
    }
  }

  private fun resolveVieNeuVoiceLocked(
    nano: VieNeuNanoEngine,
    params: TtsSynthesisParams,
    modelDir: File,
  ): VieNeuVoiceData {
    val cloningDir = File(context.filesDir, "voice_cloning_refs")
    val presetKey = params.voicePresetKey
    if (!presetKey.isNullOrBlank() && presetKey.startsWith("clone:")) {
      return VieNeuVoiceStore.loadClonedVoice(cloningDir, presetKey)
        ?: error("Không tìm thấy giọng nhân bản đã lưu ($presetKey).")
    }

    val refPath = params.referenceAudioPath
    if (!refPath.isNullOrBlank()) {
      val refFile = File(refPath)
      if (refFile.isFile) {
        if (refFile.name.endsWith(VieNeuVoiceStore.CLONE_FILE_SUFFIX)) {
          return VieNeuVoiceStore.loadClonedVoice(refFile.parentFile ?: modelDir, refFile.absolutePath)
            ?: error("Tệp giọng nhân bản không hợp lệ.")
        }
        val decoded = AudioSampleDecoder.decodeAndPreclean(refFile)
        val (spk, style) = nano.prepareReference(decoded, denoise = false)
        return VieNeuVoiceData(
          name = refFile.nameWithoutExtension,
          gender = "Đa dạng",
          description = "Voice Cloning",
          speakerEmb = spk,
          styleTokens = style,
          dialect = params.vieNeuDialect,
        )
      }
    }

    return nano.resolvePresetVoice(presetKey, params.speakerId)
  }

  private fun resolveTurboVoiceLocked(
    turbo: VieNeuTurboOnnxEngine,
    params: TtsSynthesisParams,
    modelDir: File,
  ): VieNeuTurboVoiceData {
    val cloningDir = File(context.filesDir, "voice_cloning_refs")
    val presetKey = params.voicePresetKey
    if (!presetKey.isNullOrBlank() && (presetKey.startsWith("clone_turbo:") || presetKey.startsWith("clone:"))) {
      return VieNeuVoiceStore.loadClonedTurboVoice(cloningDir, presetKey)
        ?: error("Không tìm thấy giọng nhân bản Turbo đã lưu ($presetKey).")
    }

    val refPath = params.referenceAudioPath
    if (!refPath.isNullOrBlank()) {
      val refFile = File(refPath)
      if (refFile.isFile) {
        if (refFile.name.endsWith(VieNeuVoiceStore.TURBO_CLONE_FILE_SUFFIX)) {
          return VieNeuVoiceStore.loadClonedTurboVoice(refFile.parentFile ?: modelDir, refFile.absolutePath)
            ?: error("Tệp giọng nhân bản Turbo không hợp lệ.")
        }
        val decoded = AudioSampleDecoder.decodeAndPreclean(refFile, maxSeconds = 12f)
        val (spk, codes) = turbo.prepareReference(decoded, denoise = false)
        return VieNeuTurboVoiceData(
          name = refFile.nameWithoutExtension,
          gender = "Đa dạng",
          description = "Turbo 48kHz · Voice Cloning",
          speakerEmb = spk,
          codes = codes,
          dialect = params.vieNeuDialect,
        )
      }
    }

    return turbo.resolvePresetVoice(presetKey, params.speakerId)
  }

  suspend fun enrollVieNeuVoice(
    modelDir: File,
    audioUri: Uri,
    voiceName: String,
    gender: String,
    denoise: Boolean,
    cloningDir: File,
    dialect: VieNeuDialect = VieNeuDialect.AUTO,
    tuning: ClonedVoiceTuning? = null,
    trimStartSec: Float = 0f,
    trimEndSec: Float = 0f,
  ): ClonedVoiceRecord = withContext(inferenceDispatcher) {
    val hw = cachedHardware ?: NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
    val decoded = AudioSampleDecoder.decodeAndPreclean(
      context = context,
      uri = audioUri,
      trimStartSec = trimStartSec,
      trimEndSec = trimEndSec,
    )
    val (nano, _) = getOrInitNanoLocked(modelDir, hw.recommendedThreads)
    val (spk, style) = nano.prepareReference(decoded, denoise = denoise)
    VieNeuVoiceStore.saveClonedVoice(
      cloningDir = cloningDir,
      name = voiceName,
      gender = gender,
      speakerEmb = spk,
      styleTokens = style,
      description = if (denoise) "Voice Cloning · Denoise" else "Voice Cloning · Offline",
      dialect = dialect,
      tuning = tuning,
    )
  }

  suspend fun enrollVieNeuTurboVoice(
    modelDir: File,
    audioUri: Uri,
    voiceName: String,
    gender: String,
    denoise: Boolean,
    cloningDir: File,
    refText: String = "",
    dialect: VieNeuDialect = VieNeuDialect.AUTO,
    tuning: ClonedVoiceTuning? = null,
    trimStartSec: Float = 0f,
    trimEndSec: Float = 0f,
  ): ClonedTurboVoiceRecord = withContext(inferenceDispatcher) {
    val hw = cachedHardware ?: NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
    val decoded = AudioSampleDecoder.decodeAndPreclean(
      context = context,
      uri = audioUri,
      maxSeconds = 12f,
      trimStartSec = trimStartSec,
      trimEndSec = trimEndSec,
    )
    val (turbo, _) = getOrInitTurboLocked(modelDir, hw.recommendedThreads)
    val (spk, codes) = turbo.prepareReference(decoded, denoise = denoise, useRefCodes = true)
    VieNeuVoiceStore.saveClonedTurboVoice(
      cloningDir = cloningDir,
      name = voiceName,
      gender = gender,
      speakerEmb = spk,
      codes = codes.orEmpty(),
      description = if (denoise) "Turbo 48kHz · Cloning + Denoise" else "Turbo 48kHz · Voice Cloning",
      refText = refText,
      dialect = dialect,
      tuning = tuning,
    )
  }

  suspend fun synthesizeToWav(
    text: String,
    model: TtsModelSpec,
    paths: ResolvedModelPaths,
    params: TtsSynthesisParams,
    backendPreference: AccelerationBackend,
    outputWavFile: File,
    streamToSpeaker: Boolean,
    audioPlayer: AudioStreamPlayer? = null,
    pronunciationRules: List<PronunciationRule> = emptyList(),
    onProgress: (SynthesisProgress) -> Unit = {},
  ): NativeSynthesisOutput = withContext(inferenceDispatcher) {
    val hw = cachedHardware ?: NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
    val effectiveText = PronunciationRuleApplier.apply(text, pronunciationRules)

    if (model.engine == EngineType.VIENEU_NANO) {
      return@withContext synthesizeVieNeuToWavLocked(
        text = effectiveText,
        model = model,
        paths = paths,
        params = params,
        hw = hw,
        outputWavFile = outputWavFile,
        streamToSpeaker = streamToSpeaker,
        audioPlayer = audioPlayer,
        onProgress = onProgress,
      )
    }

    if (model.engine == EngineType.VIENEU_TURBO_ONNX) {
      return@withContext synthesizeTurboOnnxToWavLocked(
        text = effectiveText,
        paths = paths,
        params = params,
        hw = hw,
        outputWavFile = outputWavFile,
        streamToSpeaker = streamToSpeaker,
        audioPlayer = audioPlayer,
        onProgress = onProgress,
      )
    }

    if (!NativeTtsBridge.isLibraryLoaded) {
      throw IllegalStateException("Native C++ library (libnexo_tts.so) is not loaded on this device.")
    }
    releaseNanoLocked()
    releaseTurboLocked()

    val isTurbo = model.engine == EngineType.VIENEU_TURBO
    val rawRefPath = params.referenceAudioPath?.trim().orEmpty()
    if (isTurbo && rawRefPath.isNotEmpty() && !rawRefPath.endsWith(".json", ignoreCase = true)) {
      throw IllegalStateException(
        "VieNeu GGUF chỉ hỗ trợ nhân bản giọng qua tệp .json (ref_codes + ref_text). Hãy chọn VieNeu Nano hoặc Turbo ONNX để nhân bản từ WAV/MP3.",
      )
    }

    val turboPhonemizer: SeaG2pPhonemizer? = if (isTurbo) {
      val codec = paths.codecFile
      if (codec == null || !codec.isFile || codec.length() < 4096L) {
        throw IllegalStateException("Missing MOSS Audio Tokenizer Nano 48kHz codec ONNX file for ${model.name}.")
      }
      val dictFile = File(paths.modelDir, "sea_g2p.bin")
      if (dictFile.isFile && dictFile.length() > 32L) {
        if (cachedPhonemizer != null && cachedDictPath == dictFile.absolutePath) {
          cachedPhonemizer
        } else {
          SeaG2pPhonemizer.load(dictFile).also {
            cachedPhonemizer = it
            cachedDictPath = dictFile.absolutePath
          }
        }
      } else {
        null
      }
    } else {
      null
    }

    val turboPlan = if (isTurbo) {
      VieNeuChunker.normalizeToChunksWithGaps(effectiveText, maxChars = 160)
    } else {
      null
    }
    val turboGaps = ArrayList<VieNeuGapType?>()
    val chunks = if (turboPlan != null) {
      turboPlan.chunks.mapIndexedNotNull { idx, rawChunk ->
        val prepared = turboPhonemizer?.phonemizeChunk(rawChunk, params.vieNeuDialect)
          ?: SeaViNormalizer.normalize(rawChunk)
        prepared.trim().takeIf { it.isNotEmpty() }?.let {
          turboGaps.add(turboPlan.gaps.getOrNull(idx))
          com.nexo.tts.core.model.TextChunk(
            index = idx,
            text = it,
            estimatedTokens = TextChunker.estimateTextTokens(rawChunk),
          )
        }
      }
    } else {
      TextChunker.splitIntoChunks(effectiveText, languageCode = model.languageCode)
    }
    if (chunks.isEmpty()) {
      throw IllegalArgumentException("Input text has no readable content.")
    }

    if (model.engine == EngineType.PIPER || model.engine == EngineType.KOKORO) {
      val tokens = paths.tokensFile
      if (tokens == null || !tokens.isFile || tokens.length() <= 0L) {
        throw IllegalStateException("Missing valid tokens.txt for ${model.name}. Please re-download or import tokens.txt.")
      }
      if (paths.espeakDataDir == null && paths.lexiconFile == null) {
        throw IllegalStateException("Missing espeak-ng-data for ${model.name}. Check your internet connection and try again.")
      }
    }

    NativeTtsBridge.nativeBeginSession()

    val wantGpu = isTurbo && LocalAccelerationPolicy.useGpu(backendPreference, hw, model.engine)
    var activeGpu = wantGpu
    var audioEmitted = false

    fun initNative(useGpu: Boolean): Boolean {
      return NativeTtsBridge.nativeInitModel(
        engineKind = NativeTtsBridge.engineOrdinal(model.engine),
        modelDir = paths.modelDir.absolutePath,
        modelFile = paths.modelFile.absolutePath,
        tokensFile = paths.tokensFile?.absolutePath.orEmpty(),
        lexiconFile = paths.lexiconSpec ?: paths.lexiconFile?.absolutePath.orEmpty(),
        voicesFile = paths.voicesFile?.absolutePath.orEmpty(),
        espeakDataDir = paths.espeakDataDir?.absolutePath.orEmpty(),
        codecFile = paths.codecFile?.absolutePath.orEmpty(),
        numThreads = hw.recommendedThreads,
        useGpu = useGpu,
        noiseScale = params.noiseScale,
        noiseScaleW = params.noiseScaleW,
      )
    }

    if (!initNative(activeGpu)) {
      val initError = NativeTtsBridge.nativeLastError()
      if (LocalAccelerationPolicy.retryOnCpu(activeGpu, audioChunkEmitted = false, cancelled = false)) {
        activeGpu = false
        if (!initNative(false)) {
          throw IllegalStateException(NativeTtsBridge.nativeLastError().ifBlank { initError })
        }
      } else {
        throw IllegalStateException(initError.ifBlank { "Unable to initialize offline TTS engine." })
      }
    }

    fun resolveBackendLabel(): String {
      val nativeReported = NativeTtsBridge.nativeActiveBackendName().takeIf { it.isNotBlank() }
      if (isTurbo && nativeReported != null) {
        return nativeReported
      }
      return when {
        isTurbo && activeGpu -> "Vulkan GPU + MOSS 48kHz"
        isTurbo -> "CPU (${hw.recommendedThreads}T) + MOSS 48kHz"
        else -> "CPU (${hw.recommendedThreads} threads)"
      }
    }

    var backendLabel = resolveBackendLabel()
    val pauseScale = if (params.pauseMs <= 0) 0f else (params.pauseMs / 220f).coerceIn(0.35f, 2.5f)
    val wavWriter = WavFileWriter(outputWavFile)
    var detectedSampleRate = model.sampleRateHz
    var totalSamples = 0L
    var totalTokens = 0
    var cancelled = false
    var prevTurboPcm: FloatArray? = null

    try {
      for ((idx, chunk) in chunks.withIndex()) {
        onProgress(SynthesisProgress(idx, chunks.size, backendLabel))
        val gapBeforeThisChunkSec = if (isTurbo && idx > 0 && pauseScale > 0f) {
          (turboGaps.getOrNull(idx - 1)?.silenceSec ?: 0.50f) * pauseScale
        } else {
          0f
        }
        var gapEmittedForChunk = false

        val sink = object : NativeAudioSink {
          override fun onPcmChunk(samples: FloatArray, sampleRate: Int): Boolean {
            detectedSampleRate = sampleRate
            audioEmitted = true
            val speedAdjusted = if (isTurbo && abs(params.speed - 1.0f) >= 0.02f) {
              VieNeuAudioDsp.timeStretch(samples, sampleRate, params.speed)
            } else {
              samples
            }
            val scaled = if (params.volume == 1.0f) speedAdjusted else FloatArray(speedAdjusted.size) { i ->
              (speedAdjusted[i] * params.volume).coerceIn(-1f, 1f)
            }
            if (isTurbo && !gapEmittedForChunk && prevTurboPcm != null && gapBeforeThisChunkSec > 0f) {
              gapEmittedForChunk = true
              val padCount = VieNeuAudioDsp.pausePadSamples(prevTurboPcm!!, scaled, sampleRate, gapBeforeThisChunkSec)
              if (padCount > 0) {
                val silence = FloatArray(padCount)
                wavWriter.appendFloatSamples(silence, sampleRate)
                totalSamples += padCount
                if (streamToSpeaker && audioPlayer != null) {
                  audioPlayer.writeStreamingPcm(silence, sampleRate)
                }
              }
            }
            wavWriter.appendFloatSamples(scaled, sampleRate)
            totalSamples += scaled.size
            if (isTurbo) {
              prevTurboPcm = scaled
            }
            if (streamToSpeaker && audioPlayer != null) {
              audioPlayer.writeStreamingPcm(scaled, sampleRate)
            }
            return true
          }
        }

        var rc = NativeTtsBridge.nativeSynthesizeChunk(
          text = chunk.text,
          speed = params.speed,
          noiseScale = params.noiseScale,
          speakerId = params.speakerId,
          referenceAudioPath = params.referenceAudioPath.orEmpty(),
          sink = sink,
        )

        if (rc < 0 && LocalAccelerationPolicy.retryOnCpu(activeGpu, audioEmitted, cancelled = false)) {
          activeGpu = false
          if (initNative(false)) {
            backendLabel = resolveBackendLabel()
            rc = NativeTtsBridge.nativeSynthesizeChunk(
              text = chunk.text,
              speed = params.speed,
              noiseScale = params.noiseScale,
              speakerId = params.speakerId,
              referenceAudioPath = params.referenceAudioPath.orEmpty(),
              sink = sink,
            )
          }
        }

        if (rc == 1) {
          cancelled = true
          throw InterruptedException("Synthesis cancelled by user.")
        }
        if (rc != 0) {
          throw IllegalStateException(NativeTtsBridge.nativeLastError().ifBlank { "Offline TTS synthesis failed." })
        }

        totalTokens += chunk.estimatedTokens

        if (!isTurbo && idx < chunks.lastIndex && params.pauseMs > 0) {
          val silenceSamples = ((detectedSampleRate * params.pauseMs) / 1000.0).roundToInt()
          if (silenceSamples > 0) {
            val silence = FloatArray(silenceSamples)
            wavWriter.appendFloatSamples(silence, detectedSampleRate)
            totalSamples += silenceSamples
            if (streamToSpeaker && audioPlayer != null) {
              audioPlayer.writeStreamingPcm(silence, detectedSampleRate)
            }
          }
        }
        onProgress(SynthesisProgress(idx + 1, chunks.size, backendLabel))
      }

      wavWriter.finish(detectedSampleRate)
      if (streamToSpeaker) {
        audioPlayer?.finishStreaming()
      }
      val durationMs = if (detectedSampleRate > 0) (totalSamples * 1000L) / detectedSampleRate else 0L
      NativeSynthesisOutput(
        wavFile = outputWavFile,
        durationMs = durationMs,
        sampleRateHz = detectedSampleRate,
        tokensProcessed = totalTokens,
        backendUsed = resolveBackendLabel(),
      )
    } catch (t: Throwable) {
      wavWriter.abortAndDelete()
      if (streamToSpeaker) {
        audioPlayer?.releaseStreamTrack()
      }
      if (cancelled) throw InterruptedException("Cancelled")
      throw t
    }
  }

  private fun synthesizeVieNeuToWavLocked(
    text: String,
    model: TtsModelSpec,
    paths: ResolvedModelPaths,
    params: TtsSynthesisParams,
    hw: HardwareCapabilities,
    outputWavFile: File,
    streamToSpeaker: Boolean,
    audioPlayer: AudioStreamPlayer?,
    onProgress: (SynthesisProgress) -> Unit,
  ): NativeSynthesisOutput {
    val plan = VieNeuChunker.normalizeToChunksWithGaps(text, maxChars = 140)
    if (plan.chunks.isEmpty()) {
      throw IllegalArgumentException("Input text has no readable content.")
    }

    val (nano, phonemizer) = getOrInitNanoLocked(paths.modelDir, hw.recommendedThreads)
    val voice = resolveVieNeuVoiceLocked(nano, params, paths.modelDir)
    val effectiveDialect = if (params.vieNeuDialect != VieNeuDialect.AUTO) {
      params.vieNeuDialect
    } else {
      voice.dialect
    }
    val sampleRate = nano.sampleRate
    val backendLabel = "ONNX CPU (${hw.recommendedThreads}T · ${params.steps} steps)"
    val pauseScale = if (params.pauseMs <= 0) 0f else (params.pauseMs / 220f).coerceIn(0.35f, 2.5f)

    val wavWriter = WavFileWriter(outputWavFile)
    var totalSamples = 0L
    var totalTokens = 0
    var prevChunkWav: FloatArray? = null

    try {
      for ((idx, chunkText) in plan.chunks.withIndex()) {
        onProgress(SynthesisProgress(idx, plan.chunks.size, backendLabel))
        val phones = phonemizer.phonemizeChunk(chunkText, effectiveDialect)
        if (phones.isBlank()) {
          onProgress(SynthesisProgress(idx + 1, plan.chunks.size, backendLabel))
          continue
        }
        val rawWav = nano.infer(
          phones = phones,
          voice = voice,
          steps = params.steps,
          cfg = params.cfg,
          sway = params.sway,
          speed = params.speed,
          seed = params.seed + idx,
        )
        if (rawWav.isEmpty()) {
          onProgress(SynthesisProgress(idx + 1, plan.chunks.size, backendLabel))
          continue
        }

        val scaled = if (params.volume == 1.0f) {
          rawWav
        } else {
          FloatArray(rawWav.size) { i -> (rawWav[i] * params.volume).coerceIn(-1f, 1f) }
        }

        val prev = prevChunkWav
        if (prev != null && idx - 1 in plan.gaps.indices && pauseScale > 0f) {
          val basePauseSec = plan.gaps[idx - 1].silenceSec * pauseScale
          val padCount = VieNeuAudioDsp.pausePadSamples(prev, scaled, sampleRate, basePauseSec)
          if (padCount > 0) {
            val silence = FloatArray(padCount)
            wavWriter.appendFloatSamples(silence, sampleRate)
            totalSamples += padCount
            if (streamToSpeaker && audioPlayer != null) {
              audioPlayer.writeStreamingPcm(silence, sampleRate)
            }
          }
        }

        wavWriter.appendFloatSamples(scaled, sampleRate)
        totalSamples += scaled.size
        if (streamToSpeaker && audioPlayer != null) {
          audioPlayer.writeStreamingPcm(scaled, sampleRate)
        }
        prevChunkWav = scaled
        totalTokens += TextChunker.estimateTextTokens(chunkText)
        onProgress(SynthesisProgress(idx + 1, plan.chunks.size, backendLabel))
      }

      wavWriter.finish(sampleRate)
      if (streamToSpeaker) {
        audioPlayer?.finishStreaming()
      }
      val durationMs = if (sampleRate > 0) (totalSamples * 1000L) / sampleRate else 0L
      return NativeSynthesisOutput(
        wavFile = outputWavFile,
        durationMs = durationMs,
        sampleRateHz = sampleRate,
        tokensProcessed = totalTokens,
        backendUsed = backendLabel,
      )
    } catch (t: Throwable) {
      wavWriter.abortAndDelete()
      if (streamToSpeaker) {
        audioPlayer?.releaseStreamTrack()
      }
      throw t
    }
  }

  /**
   * Streams 24 kHz float PCM chunks for Android's [android.speech.tts.TextToSpeechService].
   */
  suspend fun synthesizeVieNeuForSystemService(
    text: String,
    paths: ResolvedModelPaths,
    params: TtsSynthesisParams,
    pronunciationRules: List<PronunciationRule> = emptyList(),
    onChunk: (samples: FloatArray, sampleRate: Int) -> Boolean,
  ) = withContext(inferenceDispatcher) {
    val hw = cachedHardware ?: NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
    val effectiveText = PronunciationRuleApplier.apply(text, pronunciationRules)
    val plan = VieNeuChunker.normalizeToChunksWithGaps(effectiveText, maxChars = 140)
    if (plan.chunks.isEmpty()) return@withContext

    val (nano, phonemizer) = getOrInitNanoLocked(paths.modelDir, hw.recommendedThreads)
    val voice = resolveVieNeuVoiceLocked(nano, params, paths.modelDir)
    val effectiveDialect = if (params.vieNeuDialect != VieNeuDialect.AUTO) {
      params.vieNeuDialect
    } else {
      voice.dialect
    }
    val sampleRate = nano.sampleRate
    val pauseScale = if (params.pauseMs <= 0) 0f else (params.pauseMs / 220f).coerceIn(0.35f, 2.5f)
    var prevChunkWav: FloatArray? = null

    for ((idx, chunkText) in plan.chunks.withIndex()) {
      val phones = phonemizer.phonemizeChunk(chunkText, effectiveDialect)
      if (phones.isBlank()) continue
      val rawWav = nano.infer(
        phones = phones,
        voice = voice,
        steps = params.steps,
        cfg = params.cfg,
        sway = params.sway,
        speed = params.speed,
        seed = params.seed + idx,
      )
      if (rawWav.isEmpty()) continue
      val prev = prevChunkWav
      if (prev != null && idx - 1 in plan.gaps.indices && pauseScale > 0f) {
        val pad = VieNeuAudioDsp.pausePadSamples(prev, rawWav, sampleRate, plan.gaps[idx - 1].silenceSec * pauseScale)
        if (pad > 0) {
          if (!onChunk(FloatArray(pad), sampleRate)) break
        }
      }
      prevChunkWav = rawWav
      if (!onChunk(rawWav, sampleRate)) break
    }
  }

  private fun synthesizeTurboOnnxToWavLocked(
    text: String,
    paths: ResolvedModelPaths,
    params: TtsSynthesisParams,
    hw: HardwareCapabilities,
    outputWavFile: File,
    streamToSpeaker: Boolean,
    audioPlayer: AudioStreamPlayer?,
    onProgress: (SynthesisProgress) -> Unit,
  ): NativeSynthesisOutput {
    val plan = VieNeuChunker.normalizeToChunksWithGaps(text, maxChars = 256)
    if (plan.chunks.isEmpty()) {
      throw IllegalArgumentException("Input text has no readable content.")
    }

    val (turbo, phonemizer) = getOrInitTurboLocked(paths.modelDir, hw.recommendedThreads)
    val voice = resolveTurboVoiceLocked(turbo, params, paths.modelDir)
    val effectiveDialect = if (params.vieNeuDialect != VieNeuDialect.AUTO) {
      params.vieNeuDialect
    } else {
      voice.dialect
    }
    val temperature = noiseScaleToTurboTemperature(params.noiseScale)
    val sampleRate = turbo.sampleRate
    val backendLabel = "ONNX FP32 CPU (${hw.recommendedThreads}T) · MOSS 48kHz"
    val pauseScale = if (params.pauseMs <= 0) 0f else (params.pauseMs / 220f).coerceIn(0.35f, 2.5f)

    val wavWriter = WavFileWriter(outputWavFile)
    var totalSamples = 0L
    var totalTokens = 0
    var prevChunkWav: FloatArray? = null

    try {
      for ((idx, chunkText) in plan.chunks.withIndex()) {
        onProgress(SynthesisProgress(idx, plan.chunks.size, backendLabel))
        val phones = phonemizer.phonemizeChunk(chunkText, effectiveDialect)
        if (phones.isBlank()) {
          onProgress(SynthesisProgress(idx + 1, plan.chunks.size, backendLabel))
          continue
        }
        val rawWav = turbo.infer(
          phonemes = phones,
          voice = voice,
          useRefCodes = params.turboUseRefCodes,
          temperature = temperature,
          topK = params.turboTopK.coerceIn(1, 100),
          topP = params.turboTopP.coerceIn(0.5f, 1.0f),
          repetitionPenalty = params.turboRepetitionPenalty.coerceIn(1.0f, 1.6f),
          speed = params.speed,
          seed = params.seed + idx,
        )
        if (rawWav.isEmpty()) {
          onProgress(SynthesisProgress(idx + 1, plan.chunks.size, backendLabel))
          continue
        }

        val scaled = if (params.volume == 1.0f) {
          rawWav
        } else {
          FloatArray(rawWav.size) { i -> (rawWav[i] * params.volume).coerceIn(-1f, 1f) }
        }

        val prev = prevChunkWav
        if (prev != null && idx - 1 in plan.gaps.indices && pauseScale > 0f) {
          val basePauseSec = plan.gaps[idx - 1].silenceSec * pauseScale
          val padCount = VieNeuAudioDsp.pausePadSamples(prev, scaled, sampleRate, basePauseSec)
          if (padCount > 0) {
            val silence = FloatArray(padCount)
            wavWriter.appendFloatSamples(silence, sampleRate)
            totalSamples += padCount
            if (streamToSpeaker && audioPlayer != null) {
              audioPlayer.writeStreamingPcm(silence, sampleRate)
            }
          }
        }

        wavWriter.appendFloatSamples(scaled, sampleRate)
        totalSamples += scaled.size
        if (streamToSpeaker && audioPlayer != null) {
          audioPlayer.writeStreamingPcm(scaled, sampleRate)
        }
        prevChunkWav = scaled
        totalTokens += TextChunker.estimateTextTokens(chunkText)
        onProgress(SynthesisProgress(idx + 1, plan.chunks.size, backendLabel))
      }

      wavWriter.finish(sampleRate)
      if (streamToSpeaker) {
        audioPlayer?.finishStreaming()
      }
      val durationMs = if (sampleRate > 0) (totalSamples * 1000L) / sampleRate else 0L
      return NativeSynthesisOutput(
        wavFile = outputWavFile,
        durationMs = durationMs,
        sampleRateHz = sampleRate,
        tokensProcessed = totalTokens,
        backendUsed = backendLabel,
      )
    } catch (t: Throwable) {
      wavWriter.abortAndDelete()
      if (streamToSpeaker) {
        audioPlayer?.releaseStreamTrack()
      }
      throw t
    }
  }

  /**
   * Streams 48 kHz float PCM chunks for Android's [android.speech.tts.TextToSpeechService]
   * using the VieNeu v3 Turbo FP32 ONNX + MOSS engine.
   */
  suspend fun synthesizeTurboOnnxForSystemService(
    text: String,
    paths: ResolvedModelPaths,
    params: TtsSynthesisParams,
    pronunciationRules: List<PronunciationRule> = emptyList(),
    onChunk: (samples: FloatArray, sampleRate: Int) -> Boolean,
  ) = withContext(inferenceDispatcher) {
    val hw = cachedHardware ?: NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
    val effectiveText = PronunciationRuleApplier.apply(text, pronunciationRules)
    val plan = VieNeuChunker.normalizeToChunksWithGaps(effectiveText, maxChars = 256)
    if (plan.chunks.isEmpty()) return@withContext

    val (turbo, phonemizer) = getOrInitTurboLocked(paths.modelDir, hw.recommendedThreads)
    val voice = resolveTurboVoiceLocked(turbo, params, paths.modelDir)
    val effectiveDialect = if (params.vieNeuDialect != VieNeuDialect.AUTO) {
      params.vieNeuDialect
    } else {
      voice.dialect
    }
    val temperature = noiseScaleToTurboTemperature(params.noiseScale)
    val sampleRate = turbo.sampleRate
    val pauseScale = if (params.pauseMs <= 0) 0f else (params.pauseMs / 220f).coerceIn(0.35f, 2.5f)
    var prevChunkWav: FloatArray? = null

    for ((idx, chunkText) in plan.chunks.withIndex()) {
      val phones = phonemizer.phonemizeChunk(chunkText, effectiveDialect)
      if (phones.isBlank()) continue
      val rawWav = turbo.infer(
        phonemes = phones,
        voice = voice,
        useRefCodes = params.turboUseRefCodes,
        temperature = temperature,
        topK = params.turboTopK.coerceIn(1, 100),
        topP = params.turboTopP.coerceIn(0.5f, 1.0f),
        repetitionPenalty = params.turboRepetitionPenalty.coerceIn(1.0f, 1.6f),
        speed = params.speed,
        seed = params.seed + idx,
      )
      if (rawWav.isEmpty()) continue
      val prev = prevChunkWav
      if (prev != null && idx - 1 in plan.gaps.indices && pauseScale > 0f) {
        val pad = VieNeuAudioDsp.pausePadSamples(prev, rawWav, sampleRate, plan.gaps[idx - 1].silenceSec * pauseScale)
        if (pad > 0) {
          if (!onChunk(FloatArray(pad), sampleRate)) break
        }
      }
      prevChunkWav = rawWav
      if (!onChunk(rawWav, sampleRate)) break
    }
  }

  private fun noiseScaleToTurboTemperature(noiseScale: Float): Float {
    val clamped = noiseScale.coerceIn(0.1f, 1.0f)
    return if (clamped <= 0.667f) {
      0.45f + ((clamped - 0.1f) / (0.667f - 0.1f)) * (VieNeuTurboOnnxEngine.DEFAULT_TEMPERATURE - 0.45f)
    } else {
      VieNeuTurboOnnxEngine.DEFAULT_TEMPERATURE +
        ((clamped - 0.667f) / (1.0f - 0.667f)) * (1.00f - VieNeuTurboOnnxEngine.DEFAULT_TEMPERATURE)
    }
  }
}
