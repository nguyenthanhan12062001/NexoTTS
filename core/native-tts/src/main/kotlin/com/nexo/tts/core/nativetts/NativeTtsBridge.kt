package com.nexo.tts.core.nativetts

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.HardwareCapabilities
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface NativeAudioSink {
  fun onPcmChunk(samples: FloatArray, sampleRate: Int): Boolean
}

@Serializable
private data class NativeProbePayload(
  val totalCores: Int = 1,
  val bigCores: Int = 1,
  val recommendedThreads: Int = 2,
  val gpuSupported: Boolean = false,
  val gpuName: String = "",
  val vulkanVersion: String = "",
)

object NativeTtsBridge {
  @Volatile
  var isLibraryLoaded: Boolean = false
    private set

  private val json = Json { ignoreUnknownKeys = true }

  init {
    isLibraryLoaded = runCatching {
      System.loadLibrary("nexo_tts")
      true
    }.getOrDefault(false)
  }

  fun probeHardware(context: Context): HardwareCapabilities {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val availableMb = memInfo.availMem / (1024L * 1024L)
    val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
    val is64Bit = Process.is64Bit()

    if (!isLibraryLoaded) {
      val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
      return HardwareCapabilities(
        is64Bit = is64Bit,
        primaryAbi = primaryAbi,
        totalCpuCores = cores,
        bigCpuCores = (cores / 2).coerceAtLeast(1),
        recommendedThreads = (cores / 2).coerceIn(1, 4),
        gpuSupported = false,
        gpuDeviceName = "",
        vulkanApiVersion = "",
        availableRamMb = availableMb,
      )
    }

    val payload = runCatching {
      json.decodeFromString<NativeProbePayload>(nativeProbeHardwareJson())
    }.getOrElse { NativeProbePayload() }

    return HardwareCapabilities(
      is64Bit = is64Bit,
      primaryAbi = primaryAbi,
      totalCpuCores = payload.totalCores,
      bigCpuCores = payload.bigCores,
      recommendedThreads = payload.recommendedThreads,
      gpuDeviceName = payload.gpuName,
      vulkanApiVersion = payload.vulkanVersion,
      gpuSupported = is64Bit && payload.gpuSupported,
      availableRamMb = availableMb,
    )
  }

  fun engineOrdinal(engine: EngineType): Int = when (engine) {
    EngineType.PIPER -> 0
    EngineType.KOKORO -> 1
    EngineType.VIENEU_NANO -> 2
    EngineType.VIENEU_TURBO -> 3
    EngineType.VIENEU_TURBO_ONNX -> -1
    EngineType.ONLINE -> -1
  }

  external fun nativeProbeHardwareJson(): String

  external fun nativeBeginSession()

  external fun nativeInitModel(
    engineKind: Int,
    modelDir: String,
    modelFile: String,
    tokensFile: String,
    lexiconFile: String,
    voicesFile: String,
    espeakDataDir: String,
    codecFile: String,
    numThreads: Int,
    useGpu: Boolean,
    noiseScale: Float = 0.667f,
    noiseScaleW: Float = 0.8f,
  ): Boolean

  external fun nativeSynthesizeChunk(
    text: String,
    speed: Float,
    noiseScale: Float,
    speakerId: Int,
    referenceAudioPath: String,
    sink: NativeAudioSink,
  ): Int

  external fun nativeCancel()
  external fun nativeReleaseModel()
  external fun nativeActiveBackendName(): String
  external fun nativeLastError(): String
}
