package com.nexo.tts.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nexo.tts.core.model.AccelerationBackend
import com.nexo.tts.core.model.AppLanguage
import com.nexo.tts.core.model.AppThemeMode
import com.nexo.tts.core.model.OnlineProviderConfig
import com.nexo.tts.core.model.OnlineProviderType
import com.nexo.tts.core.model.PronunciationRule
import com.nexo.tts.core.model.ReleaseChannel
import com.nexo.tts.core.model.SpeechPreset
import com.nexo.tts.core.model.SpeechPresetDefaults
import com.nexo.tts.core.model.TtsSynthesisParams
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.nexoDataStore by preferencesDataStore(name = "nexotts_settings")

data class UserSettings(
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  val language: AppLanguage = AppLanguage.SYSTEM,
  val accelerationBackend: AccelerationBackend = AccelerationBackend.AUTO,
  val autoPlayAfterGenerate: Boolean = true,
  val completionSoundEnabled: Boolean = true,
  val autoSaveDraft: Boolean = true,
  val hapticsEnabled: Boolean = true,
  val isOnlineMode: Boolean = false,
  val selectedVoiceId: String = "piper_vi_female",
  val synthesisParams: TtsSynthesisParams = TtsSynthesisParams(),
  val favoriteVoiceIds: Set<String> = emptySet(),
  val draftText: String = "",
  val updateChannel: ReleaseChannel = ReleaseChannel.STABLE,
  val githubRepoUrl: String = "",
  val outputDirectoryName: String = "NexoTTS/Audio",
  val onlineConfigs: Map<OnlineProviderType, OnlineProviderConfig> = emptyMap(),
  val pronunciationRules: List<PronunciationRule> = emptyList(),
  val onboardingCompleted: Boolean = false,
  val skipNonContentEpub: Boolean = true,
  val readerFullTextMode: Boolean = true,
  val readerSentenceHighlight: Boolean = true,
  val highlightTagsInEditor: Boolean = true,
  val queueOnlyWhileCharging: Boolean = false,
  val speechPresets: List<SpeechPreset> = SpeechPresetDefaults.builtIns(),
  val activeSpeechPresetId: String? = null,
)

class SettingsRepository(
  private val context: Context,
  defaultRepoUrl: String,
  defaultChannel: ReleaseChannel,
) {
  private val json = Json { ignoreUnknownKeys = true }

  private object Keys {
    val THEME = stringPreferencesKey("theme_mode")
    val LANGUAGE = stringPreferencesKey("app_language")
    val BACKEND = stringPreferencesKey("acceleration_backend")
    val AUTO_PLAY = booleanPreferencesKey("auto_play")
    val COMPLETION_SOUND = booleanPreferencesKey("completion_sound_enabled")
    val AUTO_SAVE_DRAFT = booleanPreferencesKey("auto_save_draft")
    val HAPTICS = booleanPreferencesKey("haptics_enabled")
    val ONLINE_MODE = booleanPreferencesKey("online_mode")
    val VOICE_ID = stringPreferencesKey("selected_voice_id")
    val PARAMS = stringPreferencesKey("synthesis_params_json")
    val FAVORITES = stringSetPreferencesKey("favorite_voices")
    val DRAFT_TEXT = stringPreferencesKey("draft_text")
    val UPDATE_CHANNEL = stringPreferencesKey("update_channel")
    val REPO_URL = stringPreferencesKey("github_repo_url")
    val OUTPUT_DIR = stringPreferencesKey("output_dir")
    val ONLINE_CONFIGS = stringPreferencesKey("online_configs_json")
    val PRONUNCIATION_RULES = stringPreferencesKey("pronunciation_rules_json")
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val SKIP_NON_CONTENT_EPUB = booleanPreferencesKey("skip_non_content_epub")
    val READER_FULL_TEXT_MODE = booleanPreferencesKey("reader_full_text_mode")
    val READER_SENTENCE_HIGHLIGHT = booleanPreferencesKey("reader_sentence_highlight")
    val HIGHLIGHT_TAGS_IN_EDITOR = booleanPreferencesKey("highlight_tags_in_editor")
    val QUEUE_ONLY_WHILE_CHARGING = booleanPreferencesKey("queue_only_while_charging")
    val SPEECH_PRESETS = stringPreferencesKey("speech_presets_json")
    val ACTIVE_SPEECH_PRESET_ID = stringPreferencesKey("active_speech_preset_id")
  }

  val settings: Flow<UserSettings> = context.nexoDataStore.data.map { prefs ->
    val params = prefs[Keys.PARAMS]?.let {
      runCatching { json.decodeFromString<TtsSynthesisParams>(it) }.getOrNull()
    } ?: TtsSynthesisParams()

    val onlineMap = prefs[Keys.ONLINE_CONFIGS]?.let {
      runCatching { json.decodeFromString<Map<OnlineProviderType, OnlineProviderConfig>>(it) }.getOrNull()
    } ?: mapOf(
      OnlineProviderType.OPENAI to OnlineProviderConfig(OnlineProviderType.OPENAI, modelName = "tts-1"),
      OnlineProviderType.GOOGLE_CLOUD to OnlineProviderConfig(OnlineProviderType.GOOGLE_CLOUD, modelName = "vi-VN-Wavenet-A"),
    )

    val rules = prefs[Keys.PRONUNCIATION_RULES]?.let {
      runCatching { json.decodeFromString<List<PronunciationRule>>(it) }.getOrNull()
    } ?: emptyList()

    val presets = SpeechPresetDefaults.decodePresets(prefs[Keys.SPEECH_PRESETS])

    UserSettings(
      themeMode = prefs[Keys.THEME]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.SYSTEM,
      language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM,
      accelerationBackend = prefs[Keys.BACKEND]?.let { runCatching { AccelerationBackend.valueOf(it) }.getOrNull() } ?: AccelerationBackend.AUTO,
      autoPlayAfterGenerate = prefs[Keys.AUTO_PLAY] ?: true,
      completionSoundEnabled = prefs[Keys.COMPLETION_SOUND] ?: true,
      autoSaveDraft = prefs[Keys.AUTO_SAVE_DRAFT] ?: true,
      hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
      isOnlineMode = prefs[Keys.ONLINE_MODE] ?: false,
      selectedVoiceId = prefs[Keys.VOICE_ID] ?: "piper_vi_female",
      synthesisParams = params,
      favoriteVoiceIds = prefs[Keys.FAVORITES] ?: emptySet(),
      draftText = prefs[Keys.DRAFT_TEXT] ?: "",
      updateChannel = prefs[Keys.UPDATE_CHANNEL]?.let { runCatching { ReleaseChannel.valueOf(it) }.getOrNull() } ?: defaultChannel,
      githubRepoUrl = prefs[Keys.REPO_URL]?.takeIf { it.isNotBlank() } ?: defaultRepoUrl,
      outputDirectoryName = prefs[Keys.OUTPUT_DIR] ?: "NexoTTS/Audio",
      onlineConfigs = onlineMap,
      pronunciationRules = rules,
      onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
      skipNonContentEpub = prefs[Keys.SKIP_NON_CONTENT_EPUB] ?: true,
      readerFullTextMode = prefs[Keys.READER_FULL_TEXT_MODE] ?: true,
      readerSentenceHighlight = prefs[Keys.READER_SENTENCE_HIGHLIGHT] ?: true,
      highlightTagsInEditor = prefs[Keys.HIGHLIGHT_TAGS_IN_EDITOR] ?: true,
      queueOnlyWhileCharging = prefs[Keys.QUEUE_ONLY_WHILE_CHARGING] ?: false,
      speechPresets = presets,
      activeSpeechPresetId = prefs[Keys.ACTIVE_SPEECH_PRESET_ID]?.takeIf { it.isNotBlank() },
    )
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    context.nexoDataStore.edit { it[Keys.THEME] = mode.name }
  }

  suspend fun setLanguage(language: AppLanguage) {
    context.nexoDataStore.edit { it[Keys.LANGUAGE] = language.name }
  }

  suspend fun setAccelerationBackend(backend: AccelerationBackend) {
    context.nexoDataStore.edit { it[Keys.BACKEND] = backend.name }
  }

  suspend fun setAutoPlay(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.AUTO_PLAY] = enabled }
  }

  suspend fun setCompletionSoundEnabled(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.COMPLETION_SOUND] = enabled }
  }

  suspend fun setAutoSaveDraft(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.AUTO_SAVE_DRAFT] = enabled }
  }

  suspend fun setHapticsEnabled(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.HAPTICS] = enabled }
  }

  suspend fun setOnlineMode(online: Boolean) {
    context.nexoDataStore.edit { it[Keys.ONLINE_MODE] = online }
  }

  suspend fun setSelectedVoice(voiceId: String) {
    context.nexoDataStore.edit { it[Keys.VOICE_ID] = voiceId }
  }

  suspend fun setSynthesisParams(params: TtsSynthesisParams) {
    context.nexoDataStore.edit { it[Keys.PARAMS] = json.encodeToString(params) }
  }

  suspend fun toggleFavoriteVoice(voiceId: String) {
    context.nexoDataStore.edit { prefs ->
      val current = prefs[Keys.FAVORITES] ?: emptySet()
      prefs[Keys.FAVORITES] = if (voiceId in current) current - voiceId else current + voiceId
    }
  }

  suspend fun saveDraft(text: String) {
    context.nexoDataStore.edit { it[Keys.DRAFT_TEXT] = text }
  }

  suspend fun setUpdateChannel(channel: ReleaseChannel) {
    context.nexoDataStore.edit { it[Keys.UPDATE_CHANNEL] = channel.name }
  }

  suspend fun setGithubRepoUrl(url: String) {
    context.nexoDataStore.edit { it[Keys.REPO_URL] = url.trim() }
  }

  suspend fun setOnboardingCompleted(completed: Boolean) {
    context.nexoDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
  }

  suspend fun setSkipNonContentEpub(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.SKIP_NON_CONTENT_EPUB] = enabled }
  }

  suspend fun setReaderFullTextMode(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.READER_FULL_TEXT_MODE] = enabled }
  }

  suspend fun setReaderSentenceHighlight(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.READER_SENTENCE_HIGHLIGHT] = enabled }
  }

  suspend fun setHighlightTagsInEditor(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.HIGHLIGHT_TAGS_IN_EDITOR] = enabled }
  }

  suspend fun setQueueOnlyWhileCharging(enabled: Boolean) {
    context.nexoDataStore.edit { it[Keys.QUEUE_ONLY_WHILE_CHARGING] = enabled }
  }

  suspend fun saveSpeechPresets(presets: List<SpeechPreset>, activePresetId: String? = null) {
    context.nexoDataStore.edit { prefs ->
      prefs[Keys.SPEECH_PRESETS] = SpeechPresetDefaults.encodePresets(presets)
      if (activePresetId != null) {
        prefs[Keys.ACTIVE_SPEECH_PRESET_ID] = activePresetId
      }
    }
  }

  suspend fun setActiveSpeechPresetId(presetId: String?) {
    context.nexoDataStore.edit { prefs ->
      if (presetId.isNullOrBlank()) {
        prefs.remove(Keys.ACTIVE_SPEECH_PRESET_ID)
      } else {
        prefs[Keys.ACTIVE_SPEECH_PRESET_ID] = presetId
      }
    }
  }

  suspend fun restoreDefaultSpeechPresets() {
    context.nexoDataStore.edit { prefs ->
      val current = SpeechPresetDefaults.decodePresets(prefs[Keys.SPEECH_PRESETS])
      val restored = SpeechPresetDefaults.restoreDefaults(current)
      prefs[Keys.SPEECH_PRESETS] = SpeechPresetDefaults.encodePresets(restored)
    }
  }

  suspend fun saveOnlineProviderConfig(config: OnlineProviderConfig) {
    context.nexoDataStore.edit { prefs ->
      val current = prefs[Keys.ONLINE_CONFIGS]?.let {
        runCatching { json.decodeFromString<Map<OnlineProviderType, OnlineProviderConfig>>(it) }.getOrNull()
      }?.toMutableMap() ?: mutableMapOf()
      current[config.provider] = config
      prefs[Keys.ONLINE_CONFIGS] = json.encodeToString(current)
    }
  }

  suspend fun upsertPronunciationRule(rule: PronunciationRule) {
    context.nexoDataStore.edit { prefs ->
      val current = decodeRules(prefs[Keys.PRONUNCIATION_RULES]).toMutableList()
      val idx = current.indexOfFirst { it.id == rule.id }
      if (idx >= 0) current[idx] = rule else current.add(0, rule)
      prefs[Keys.PRONUNCIATION_RULES] = json.encodeToString(current)
    }
  }

  suspend fun togglePronunciationRule(ruleId: String) {
    context.nexoDataStore.edit { prefs ->
      val updated = decodeRules(prefs[Keys.PRONUNCIATION_RULES]).map {
        if (it.id == ruleId) it.copy(isEnabled = !it.isEnabled) else it
      }
      prefs[Keys.PRONUNCIATION_RULES] = json.encodeToString(updated)
    }
  }

  suspend fun deletePronunciationRule(ruleId: String) {
    context.nexoDataStore.edit { prefs ->
      val updated = decodeRules(prefs[Keys.PRONUNCIATION_RULES]).filterNot { it.id == ruleId }
      prefs[Keys.PRONUNCIATION_RULES] = json.encodeToString(updated)
    }
  }

  suspend fun addStarterPronunciationRules(presets: List<PronunciationRule>): Int {
    var addedCount = 0
    context.nexoDataStore.edit { prefs ->
      val current = decodeRules(prefs[Keys.PRONUNCIATION_RULES]).toMutableList()
      val existingKeys = current.map { it.source.trim().lowercase() }.toMutableSet()
      for (preset in presets) {
        val key = preset.source.trim().lowercase()
        if (key.isNotEmpty() && existingKeys.add(key)) {
          current.add(preset)
          addedCount++
        }
      }
      prefs[Keys.PRONUNCIATION_RULES] = json.encodeToString(current)
    }
    return addedCount
  }

  private fun decodeRules(raw: String?): List<PronunciationRule> =
    raw?.let { runCatching { json.decodeFromString<List<PronunciationRule>>(it) }.getOrNull() } ?: emptyList()
}
