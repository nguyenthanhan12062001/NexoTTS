package com.nexo.tts.core.nativetts

import android.content.Context
import com.nexo.tts.core.model.AccelerationBackend
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.HardwareCapabilities
import com.nexo.tts.core.model.LocalAccelerationPolicy
import com.nexo.tts.core.model.TextChunker
import com.nexo.tts.core.model.TtsModelSpec
import com.nexo.tts.core.model.TtsSynthesisParams
import java.io.File
import java.util.concurrent.Executors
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

  suspend fun probeHardware(): HardwareCapabilities = withContext(inferenceDispatcher) {
    NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
  }

  fun cancelCurrent() {
    NativeTtsBridge.nativeCancel()
  }

  suspend fun release() = withContext(inferenceDispatcher) {
    NativeTtsBridge.nativeReleaseModel()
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
    onProgress: (SynthesisProgress) -> Unit = {},
  ): NativeSynthesisOutput = withContext(inferenceDispatcher) {
    if (!NativeTtsBridge.isLibraryLoaded) {
      throw IllegalStateException("Native C++ library (libnexo_tts.so) is not loaded on this device.")
    }
    val hw = cachedHardware ?: NativeTtsBridge.probeHardware(context).also { cachedHardware = it }
    val chunks = TextChunker.splitIntoChunks(text, languageCode = model.languageCode)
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

    val wantGpu = model.engine == EngineType.VIENEU_TURBO &&
      LocalAccelerationPolicy.useGpu(backendPreference, hw, model.engine)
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

    val backendLabel = when {
      model.engine == EngineType.VIENEU_TURBO && activeGpu -> "GPU (Vulkan)"
      else -> "CPU (${hw.recommendedThreads} threads)"
    }

    val wavWriter = WavFileWriter(outputWavFile)
    var detectedSampleRate = model.sampleRateHz
    var totalSamples = 0L
    var totalTokens = 0
    var cancelled = false

    try {
      for ((idx, chunk) in chunks.withIndex()) {
        onProgress(SynthesisProgress(idx, chunks.size, backendLabel))
        val sink = object : NativeAudioSink {
          override fun onPcmChunk(samples: FloatArray, sampleRate: Int): Boolean {
            detectedSampleRate = sampleRate
            audioEmitted = true
            val scaled = if (params.volume == 1.0f) samples else FloatArray(samples.size) { i ->
              (samples[i] * params.volume).coerceIn(-1f, 1f)
            }
            wavWriter.appendFloatSamples(scaled, sampleRate)
            totalSamples += scaled.size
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

        // Insert natural sentence pause silence between chunks
        if (idx < chunks.lastIndex && params.pauseMs > 0) {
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
      val durationMs = if (detectedSampleRate > 0) (totalSamples * 1000L) / detectedSampleRate else 0L
      NativeSynthesisOutput(
        wavFile = outputWavFile,
        durationMs = durationMs,
        sampleRateHz = detectedSampleRate,
        tokensProcessed = totalTokens,
        backendUsed = if (activeGpu) "GPU (Vulkan)" else "CPU (${hw.recommendedThreads} threads)",
      )
    } catch (t: Throwable) {
      wavWriter.abortAndDelete()
      if (cancelled) throw InterruptedException("Cancelled")
      throw t
    }
  }
}
