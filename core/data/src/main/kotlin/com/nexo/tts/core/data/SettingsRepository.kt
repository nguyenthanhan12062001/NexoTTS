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
import com.nexo.tts.core.model.ReleaseChannel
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

    UserSettings(
      themeMode = prefs[Keys.THEME]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.SYSTEM,
      language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM,
      accelerationBackend = prefs[Keys.BACKEND]?.let { runCatching { AccelerationBackend.valueOf(it) }.getOrNull() } ?: AccelerationBackend.AUTO,
      autoPlayAfterGenerate = prefs[Keys.AUTO_PLAY] ?: true,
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

  suspend fun saveOnlineProviderConfig(config: OnlineProviderConfig) {
    context.nexoDataStore.edit { prefs ->
      val current = prefs[Keys.ONLINE_CONFIGS]?.let {
        runCatching { json.decodeFromString<Map<OnlineProviderType, OnlineProviderConfig>>(it) }.getOrNull()
      }?.toMutableMap() ?: mutableMapOf()
      current[config.provider] = config
      prefs[Keys.ONLINE_CONFIGS] = json.encodeToString(current)
    }
  }
}
