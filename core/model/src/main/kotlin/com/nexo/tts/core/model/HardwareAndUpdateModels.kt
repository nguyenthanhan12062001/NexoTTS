package com.nexo.tts.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AccelerationBackend {
  AUTO,
  CPU,
  GPU,
}

data class HardwareCapabilities(
  val is64Bit: Boolean = false,
  val primaryAbi: String = "",
  val totalCpuCores: Int = 1,
  val bigCpuCores: Int = 1,
  val recommendedThreads: Int = 2,
  val gpuDeviceName: String = "",
  val vulkanApiVersion: String = "",
  val gpuSupported: Boolean = false,
  val availableRamMb: Long = 0L,
)

object LocalAccelerationPolicy {
  fun useGpu(
    preference: AccelerationBackend,
    capabilities: HardwareCapabilities,
    engine: EngineType,
  ): Boolean {
    if (!capabilities.is64Bit || !capabilities.gpuSupported) return false
    return when (preference) {
      AccelerationBackend.CPU -> false
      AccelerationBackend.GPU -> true
      AccelerationBackend.AUTO -> engine == EngineType.VIENEU_TURBO
    }
  }

  fun retryOnCpu(gpuUsed: Boolean, audioChunkEmitted: Boolean, cancelled: Boolean): Boolean =
    gpuUsed && !audioChunkEmitted && !cancelled
}

@Serializable
enum class OnlineProviderType(val displayName: String) {
  OPENAI("OpenAI TTS"),
  GOOGLE_CLOUD("Google Cloud TTS"),
}

@Serializable
data class OnlineProviderConfig(
  val provider: OnlineProviderType,
  val apiKey: String = "",
  val modelName: String = "",
  val verified: Boolean = false,
  val lastError: String? = null,
)

@Serializable
enum class AppThemeMode {
  LIGHT,
  DARK,
  SYSTEM,
}

@Serializable
enum class AppLanguage(val tag: String?) {
  SYSTEM(null),
  VI("vi"),
  EN("en"),
}

@Serializable
enum class ReleaseChannel {
  STABLE,
  BETA,
}

@Serializable
data class AudioLibraryItem(
  val id: String,
  val title: String,
  val filePath: String,
  val durationMs: Long,
  val sizeBytes: Long,
  val createdAtEpochMs: Long,
  val voiceName: String,
  val languageLabel: String,
  val isOnline: Boolean,
  val engine: EngineType,
  val tokensUsed: Int = 0,
  val srtFilePath: String? = null,
)

data class AppVersionInfo(
  val versionName: String,
  val versionCode: Int,
  val channel: ReleaseChannel,
  val minimumSupportedVersionCode: Int,
  val repositoryUrl: String,
)

sealed interface UpdateCheckResult {
  data object Idle : UpdateCheckResult
  data object Checking : UpdateCheckResult
  data class UpToDate(val currentVersion: String) : UpdateCheckResult
  data class UpdateAvailable(
    val latestVersionName: String,
    val latestVersionCode: Int?,
    val channel: ReleaseChannel,
    val releaseNotes: String,
    val releaseUrl: String,
    val publishedAt: String,
    val mandatoryUpdate: Boolean = false,
  ) : UpdateCheckResult
  data class Error(val message: String) : UpdateCheckResult
}
