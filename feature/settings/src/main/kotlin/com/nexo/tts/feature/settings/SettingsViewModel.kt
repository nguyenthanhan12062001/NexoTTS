package com.nexo.tts.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.nexo.tts.core.model.PronunciationRule
import com.nexo.tts.core.model.PronunciationRuleApplier
import com.nexo.tts.core.model.ReleaseChannel
import com.nexo.tts.core.model.UpdateCheckResult
import com.nexo.tts.core.nativetts.NativeInferenceExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
  val settings: UserSettings = UserSettings(),
  val hardware: HardwareCapabilities = HardwareCapabilities(),
  val appVersion: AppVersionInfo = AppVersionInfo("1.0.0", 1, ReleaseChannel.STABLE, 1, ""),
  val updateResult: UpdateCheckResult = UpdateCheckResult.Idle,
  val testingProvider: OnlineProviderType? = null,
)

class SettingsViewModel(
  private val settingsRepository: SettingsRepository,
  private val onlineTtsRepository: OnlineTtsRepository,
  private val updateRepository: UpdateRepository,
  private val inferenceExecutor: NativeInferenceExecutor,
  private val appVersionInfo: AppVersionInfo,
  private val onPreviewCompletionSound: () -> Unit = {},
) : ViewModel() {

  private val hardwareFlow = MutableStateFlow(HardwareCapabilities())
  private val updateFlow = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
  private val testingFlow = MutableStateFlow<OnlineProviderType?>(null)

  init {
    viewModelScope.launch {
      hardwareFlow.value = inferenceExecutor.probeHardware()
    }
  }

  val uiState: StateFlow<SettingsUiState> = combine(
    settingsRepository.settings,
    hardwareFlow,
    updateFlow,
    testingFlow,
  ) { settings, hw, update, testing ->
    SettingsUiState(
      settings = settings,
      hardware = hw,
      appVersion = appVersionInfo,
      updateResult = update,
      testingProvider = testing,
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
}
