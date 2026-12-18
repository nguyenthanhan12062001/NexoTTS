package com.nexo.tts.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexo.tts.core.data.ModelCatalog
import com.nexo.tts.core.data.ModelRepository
import com.nexo.tts.core.data.OnlineTtsRepository
import com.nexo.tts.core.data.SettingsRepository
import com.nexo.tts.core.data.UpdateRepository
import com.nexo.tts.core.data.UserSettings
import com.nexo.tts.core.model.AccelerationBackend
import com.nexo.tts.core.model.AppLanguage
import com.nexo.tts.core.model.AppThemeMode
import com.nexo.tts.core.model.AppVersionInfo
import com.nexo.tts.core.model.HardwareCapabilities
import com.nexo.tts.core.model.OnlineProviderConfig
import com.nexo.tts.core.model.OnlineProviderType
import com.nexo.tts.core.model.PronunciationDictionaryCodec
import com.nexo.tts.core.model.PronunciationRule
import com.nexo.tts.core.model.PronunciationRuleApplier
import com.nexo.tts.core.model.ReleaseChannel
import com.nexo.tts.core.model.UpdateCheckResult
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.NativeInferenceExecutor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.nexo.tts.core.model.ModelInstallStatus
import kotlinx.coroutines.flow.flowOf

data class SettingsUiState(
  val settings: UserSettings = UserSettings(),
  val hardware: HardwareCapabilities = HardwareCapabilities(),
  val appVersion: AppVersionInfo = AppVersionInfo("1.0.0", 1, ReleaseChannel.STABLE, 1, ""),
  val updateResult: UpdateCheckResult = UpdateCheckResult.Idle,
  val testingProvider: OnlineProviderType? = null,
  val installedOfflineModelCount: Int = 0,
)

class SettingsViewModel(
  private val settingsRepository: SettingsRepository,
  private val onlineTtsRepository: OnlineTtsRepository,
  private val updateRepository: UpdateRepository,
  private val inferenceExecutor: NativeInferenceExecutor,
  private val appVersionInfo: AppVersionInfo,
  private val onPreviewCompletionSound: () -> Unit = {},
  private val modelRepository: ModelRepository? = null,
  private val audioPlayer: AudioStreamPlayer? = null,
  private val cacheDir: File? = null,
) : ViewModel() {

  private val hardwareFlow = MutableStateFlow(HardwareCapabilities())
  private val updateFlow = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
  private val testingFlow = MutableStateFlow<OnlineProviderType?>(null)

  init {
    viewModelScope.launch {
      hardwareFlow.value = inferenceExecutor.probeHardware()
    }
  }

  private val modelsFlow = modelRepository?.observeModels() ?: flowOf(emptyList())

  val uiState: StateFlow<SettingsUiState> = combine(
    settingsRepository.settings,
    hardwareFlow,
    updateFlow,
    testingFlow,
    modelsFlow,
  ) { settings, hw, update, testing, models ->
    SettingsUiState(
      settings = settings,
      hardware = hw,
      appVersion = appVersionInfo,
      updateResult = update,
      testingProvider = testing,
      installedOfflineModelCount = models.count { it.status == ModelInstallStatus.INSTALLED },
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(appVersion = appVersionInfo))

  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch { settingsRepository.setThemeMode(mode) }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { settingsRepository.setLanguage(language) }
  }

  fun setAccelerationBackend(backend: AccelerationBackend) {
    viewModelScope.launch { settingsRepository.setAccelerationBackend(backend) }
  }

  fun setAutoPlay(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setAutoPlay(enabled) }
  }

  fun setCompletionSoundEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setCompletionSoundEnabled(enabled) }
  }

  fun previewCompletionSound() {
    onPreviewCompletionSound()
  }

  fun setAutoSaveDraft(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setAutoSaveDraft(enabled) }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setHapticsEnabled(enabled) }
  }

  fun setSkipNonContentEpub(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setSkipNonContentEpub(enabled) }
  }

  fun setHighlightTagsInEditor(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setHighlightTagsInEditor(enabled) }
  }

  fun setReaderSentenceHighlight(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setReaderSentenceHighlight(enabled) }
  }

  fun setQueueOnlyWhileCharging(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setQueueOnlyWhileCharging(enabled) }
  }

  fun setUpdateChannel(channel: ReleaseChannel) {
    viewModelScope.launch { settingsRepository.setUpdateChannel(channel) }
  }

  fun setGithubRepoUrl(url: String) {
    viewModelScope.launch { settingsRepository.setGithubRepoUrl(url) }
  }

  fun checkForUpdates() {
    val currentSettings = uiState.value.settings
    viewModelScope.launch {
      updateFlow.value = UpdateCheckResult.Checking
      updateFlow.value = updateRepository.checkForUpdates(
        current = appVersionInfo,
        channel = currentSettings.updateChannel,
        repoUrl = currentSettings.githubRepoUrl,
      )
    }
  }

  fun dismissUpdateResult() {
    updateFlow.value = UpdateCheckResult.Idle
  }

  fun saveAndTestOnlineConfig(config: OnlineProviderConfig) {
    viewModelScope.launch {
      testingFlow.value = config.provider
      val result = onlineTtsRepository.testConnection(config)
      val updated = config.copy(
        verified = result.isSuccess,
        lastError = result.exceptionOrNull()?.message,
      )
      settingsRepository.saveOnlineProviderConfig(updated)
      testingFlow.value = null
    }
  }

  fun upsertPronunciationRule(rule: PronunciationRule) {
    viewModelScope.launch { settingsRepository.upsertPronunciationRule(rule) }
  }

  fun togglePronunciationRule(ruleId: String) {
    viewModelScope.launch { settingsRepository.togglePronunciationRule(ruleId) }
  }

  fun deletePronunciationRule(ruleId: String) {
    viewModelScope.launch { settingsRepository.deletePronunciationRule(ruleId) }
  }

  fun addStarterPronunciationRules(onAdded: (Int) -> Unit) {
    viewModelScope.launch {
      val added = settingsRepository.addStarterPronunciationRules(PronunciationRuleApplier.starterPresets)
      onAdded(added)
    }
  }

  fun exportPronunciationRules(context: Context, destUri: Uri, onDone: (Result<Int>) -> Unit) {
    val rules = uiState.value.settings.pronunciationRules
    viewModelScope.launch {
      val res = withContext(Dispatchers.IO) {
        runCatching {
          val content = PronunciationDictionaryCodec.exportJson(rules)
          context.contentResolver.openOutputStream(destUri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
          } ?: error("Không thể ghi tệp từ điển.")
          rules.size
        }
      }
      onDone(res)
    }
  }

  fun importPronunciationRules(context: Context, srcUri: Uri, onDone: (Result<Int>) -> Unit) {
    viewModelScope.launch {
      val res = withContext(Dispatchers.IO) {
        runCatching {
          val raw = context.contentResolver.openInputStream(srcUri)?.use { input ->
            input.readBytes().toString(Charsets.UTF_8)
          } ?: error("Không thể đọc tệp từ điển.")
          val parsed = PronunciationDictionaryCodec.importRules(raw)
          if (parsed.isEmpty()) return@runCatching 0
          settingsRepository.addStarterPronunciationRules(parsed)
        }
      }
      onDone(res)
    }
  }

  fun previewPronunciationRule(text: String, onError: (String) -> Unit) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    val repo = modelRepository ?: return
    val player = audioPlayer ?: return
    val dir = cacheDir ?: return
    val currentSettings = uiState.value.settings
    viewModelScope.launch {
      runCatching {
        val allOffline = (ModelCatalog.allVoices() + repo.listClonedVoices()).filter { !it.isOnline }
        val voice = allOffline.firstOrNull { it.id == currentSettings.selectedVoiceId && repo.isModelInstalled(it.modelId) }
          ?: allOffline.firstOrNull { repo.isModelInstalled(it.modelId) }
          ?: error("Chưa có mô hình giọng offline nào được tải để nghe thử.")
        val modelSpec = ModelCatalog.findModel(voice.modelId)?.takeIf { it.isAvailable }
          ?: error("Mô hình giọng offline chưa sẵn sàng.")
        repo.ensureEngineDependencies(voice.modelId)
        val paths = repo.resolvePaths(voice.modelId) ?: error("Thiếu tệp mô hình.")
        val params = currentSettings.synthesisParams.copy(
          speakerId = voice.speakerId.coerceIn(0, modelSpec.maxSpeakerId),
          voicePresetKey = voice.presetKey ?: currentSettings.synthesisParams.voicePresetKey,
        )
        val outFile = File(dir, "dict_preview_${System.currentTimeMillis()}.wav")
        val output = inferenceExecutor.synthesizeToWav(
          text = clean,
          model = modelSpec,
          paths = paths,
          params = params,
          backendPreference = currentSettings.accelerationBackend,
          outputWavFile = outFile,
          streamToSpeaker = false,
          pronunciationRules = emptyList(),
        )
        player.playFile(output.wavFile.absolutePath, clean, voice.name)
      }.onFailure { err ->
        onError(err.message ?: "Không thể nghe thử quy tắc.")
      }
    }
  }
}
