package com.nexo.tts.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.model.AppLanguage
import com.nexo.tts.core.model.AppThemeMode
import com.nexo.tts.core.model.ReleaseChannel
import com.nexo.tts.core.model.UpdateCheckResult
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.LocalGpuSupportCard
import com.nexo.tts.core.ui.components.NexoSearchField
import com.nexo.tts.core.ui.components.NexoSettingGroupRow
import com.nexo.tts.core.ui.components.UpdateResultDialog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  onNavigateBack: () -> Unit = {},
  showBackButton: Boolean = false,
  onOpenModels: () -> Unit,
  onOpenOnlineConfig: () -> Unit,
  onOpenPronunciationDict: () -> Unit,
  onOpenAbout: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (showBackButton) {
    BackHandler(onBack = onNavigateBack)
  }

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var repoInput by remember(state.settings.githubRepoUrl) { mutableStateOf(state.settings.githubRepoUrl) }
  var searchQuery by rememberSaveable { mutableStateOf("") }

  var expandAppearance by rememberSaveable { mutableStateOf(false) }
  var expandAudio by rememberSaveable { mutableStateOf(false) }
  var expandReader by rememberSaveable { mutableStateOf(false) }
  var expandPerformance by rememberSaveable { mutableStateOf(false) }
  var expandEngines by rememberSaveable { mutableStateOf(false) }
  var expandUpdates by rememberSaveable { mutableStateOf(false) }

  val q = searchQuery.trim()
  val matches: (String) -> Boolean = { keywords ->
    q.isEmpty() || keywords.contains(q, ignoreCase = true)
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isWide = maxWidth >= 720.dp
      val horizontalPad = if (isWide) 20.dp else 16.dp

      Column(
        modifier = Modifier
          .widthIn(max = 860.dp)
          .fillMaxSize()
          .padding(horizontal = horizontalPad, vertical = 12.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (showBackButton) {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier.testTag("settings_back_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
          }
          Text(
            text = stringResource(R.string.title_settings),
            style = MaterialTheme.typography.headlineSmall,
          )
        }

        NexoSearchField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = stringResource(R.string.settings_search_hint),
          testTag = "settings_search_input",
        )

        Spacer(Modifier.height(2.dp))

        // 0. Prominent Voices & Offline Models entry (moved from bottom nav into top of Settings)
        val modelsEntryTitle = stringResource(R.string.settings_models_entry_title)
        if (matches("$modelsEntryTitle models voices piper kokoro vieneu clone giọng đọc mô hình tải về")) {
          NexoSettingGroupRow(
            icon = Icons.Filled.Storage,
            title = modelsEntryTitle,
            subtitle = stringResource(R.string.settings_models_entry_subtitle, state.installedOfflineModelCount),
            onClick = onOpenModels,
            modifier = Modifier.testTag("settings_models_top_entry"),
            trailing = if (state.installedOfflineModelCount == 0) {
              {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.errorContainer,
                ) {
                  Text(
                    text = stringResource(R.string.settings_models_missing_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            } else {
              null
            },
          )
        }

        // 1. Giao diện (Appearance)
        val appearanceTitle = stringResource(R.string.settings_section_appearance)
        val themeLabel = when (state.settings.themeMode) {
          AppThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
          AppThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
          AppThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
        }
        val langLabel = when (state.settings.language) {
          AppLanguage.SYSTEM -> stringResource(R.string.settings_lang_system)
          AppLanguage.VI -> stringResource(R.string.settings_lang_vi)
          AppLanguage.EN -> stringResource(R.string.settings_lang_en)
        }
        if (matches("$appearanceTitle theme dark light language ngôn ngữ chủ đề")) {
          val isOpen = expandAppearance || q.isNotEmpty()
          ExpandableSettingsGroup(
            icon = Icons.Filled.WbSunny,
            title = appearanceTitle,
            subtitle = "$themeLabel · $langLabel",
            expanded = isOpen,
            onToggle = { expandAppearance = !expandAppearance },
            testTag = "settings_group_appearance",
          ) {
            Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = state.settings.themeMode == AppThemeMode.LIGHT,
                onClick = { viewModel.setThemeMode(AppThemeMode.LIGHT) },
                label = { Text(stringResource(R.string.settings_theme_light)) },
              )
              FilterChip(
                selected = state.settings.themeMode == AppThemeMode.DARK,
                onClick = { viewModel.setThemeMode(AppThemeMode.DARK) },
                label = { Text(stringResource(R.string.settings_theme_dark)) },
              )
              FilterChip(
                selected = state.settings.themeMode == AppThemeMode.SYSTEM,
                onClick = { viewModel.setThemeMode(AppThemeMode.SYSTEM) },
                label = { Text(stringResource(R.string.settings_theme_system)) },
              )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = state.settings.language == AppLanguage.SYSTEM,
                onClick = { viewModel.setLanguage(AppLanguage.SYSTEM) },
                label = { Text(stringResource(R.string.settings_lang_system)) },
              )
              FilterChip(
                selected = state.settings.language == AppLanguage.VI,
                onClick = { viewModel.setLanguage(AppLanguage.VI) },
                label = { Text(stringResource(R.string.settings_lang_vi)) },
              )
              FilterChip(
                selected = state.settings.language == AppLanguage.EN,
                onClick = { viewModel.setLanguage(AppLanguage.EN) },
                label = { Text(stringResource(R.string.settings_lang_en)) },
              )
            }
          }
        }

        // 2. Âm thanh (Audio & Feedback)
        val audioTitle = stringResource(R.string.settings_section_audio)
        val audioSub = if (state.settings.autoPlayAfterGenerate && state.settings.completionSoundEnabled) {
          stringResource(R.string.settings_audio_summary_on)
        } else {
          stringResource(R.string.settings_audio_summary_custom)
        }
        if (matches("$audioTitle auto play sound completion chime haptics draft rung nháp âm báo")) {
          val isOpen = expandAudio || q.isNotEmpty()
          ExpandableSettingsGroup(
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            title = audioTitle,
            subtitle = audioSub,
            expanded = isOpen,
            onToggle = { expandAudio = !expandAudio },
            testTag = "settings_group_audio",
          ) {
            SettingsSwitchRow(
              title = stringResource(R.string.settings_auto_play),
              checked = state.settings.autoPlayAfterGenerate,
              onCheckedChange = viewModel::setAutoPlay,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { viewModel.setCompletionSoundEnabled(!state.settings.completionSoundEnabled) },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.settings_completion_sound),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = viewModel::previewCompletionSound,
                modifier = Modifier.testTag("settings_completion_sound_preview"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                  contentDescription = stringResource(R.string.cd_preview_completion_sound),
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
              Switch(
                checked = state.settings.completionSoundEnabled,
                onCheckedChange = viewModel::setCompletionSoundEnabled,
                modifier = Modifier.testTag("settings_completion_sound_switch"),
              )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSwitchRow(
              title = stringResource(R.string.settings_auto_draft),
              checked = state.settings.autoSaveDraft,
              onCheckedChange = viewModel::setAutoSaveDraft,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSwitchRow(
              title = stringResource(R.string.settings_haptics),
              checked = state.settings.hapticsEnabled,
              onCheckedChange = viewModel::setHapticsEnabled,
            )
          }
        }

        // 2b. Đọc sách & Soạn thảo (Reader, Quick Tags & Queue)
        val readerSectionTitle = stringResource(R.string.settings_reader_section)
        if (matches("$readerSectionTitle epub reader highlight sentence tag queue charging đọc sách soạn thảo thẻ hàng đợi")) {
          val isOpen = expandReader || q.isNotEmpty()
          ExpandableSettingsGroup(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            title = readerSectionTitle,
            subtitle = "EPUB · Highlight · Queue",
            expanded = isOpen,
            onToggle = { expandReader = !expandReader },
            testTag = "settings_group_reader",
          ) {
            SettingsSwitchDetailRow(
              title = stringResource(R.string.settings_skip_epub_title),
              subtitle = stringResource(R.string.settings_skip_epub_desc),
              checked = state.settings.skipNonContentEpub,
              onCheckedChange = viewModel::setSkipNonContentEpub,
              testTag = "settings_skip_epub_switch",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSwitchDetailRow(
              title = stringResource(R.string.settings_highlight_tags_title),
              subtitle = stringResource(R.string.settings_highlight_tags_desc),
              checked = state.settings.highlightTagsInEditor,
              onCheckedChange = viewModel::setHighlightTagsInEditor,
              testTag = "settings_highlight_tags_switch",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSwitchDetailRow(
              title = stringResource(R.string.settings_sentence_highlight_title),
              subtitle = stringResource(R.string.settings_sentence_highlight_desc),
              checked = state.settings.readerSentenceHighlight,
              onCheckedChange = viewModel::setReaderSentenceHighlight,
              testTag = "settings_sentence_highlight_switch",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSwitchDetailRow(
              title = stringResource(R.string.settings_queue_charging_title),
              subtitle = stringResource(R.string.settings_queue_charging_desc),
              checked = state.settings.queueOnlyWhileCharging,
              onCheckedChange = viewModel::setQueueOnlyWhileCharging,
              testTag = "settings_queue_charging_switch",
            )
          }
        }

        // 3. Hiệu suất (Performance & GPU)
        val perfTitle = stringResource(R.string.settings_group_performance)
        val perfSub = stringResource(
          R.string.settings_performance_summary,
          state.settings.accelerationBackend.name,
          state.hardware.bigCpuCores.coerceAtLeast(1),
        )
        if (matches("$perfTitle gpu cpu vulkan backend hardware hiệu suất phần cứng")) {
          val isOpen = expandPerformance || q.isNotEmpty()
          ExpandableSettingsGroup(
            icon = Icons.Filled.Memory,
            title = perfTitle,
            subtitle = perfSub,
            expanded = isOpen,
            onToggle = { expandPerformance = !expandPerformance },
            testTag = "settings_group_performance",
          ) {
            LocalGpuSupportCard(
              capabilities = state.hardware,
              selectedBackend = state.settings.accelerationBackend,
              onSelectBackend = viewModel::setAccelerationBackend,
            )
          }
        }

        // 4. AI Engines
        val enginesTitle = stringResource(R.string.settings_group_engines)
        if (matches("$enginesTitle models online providers piper kokoro vieneu system tts")) {
          val isOpen = expandEngines || q.isNotEmpty()
          ExpandableSettingsGroup(
            icon = Icons.Filled.Cloud,
            title = enginesTitle,
            subtitle = "Models · Online Providers · System TTS",
            expanded = isOpen,
            onToggle = { expandEngines = !expandEngines },
            testTag = "settings_group_engines",
          ) {
            SettingsSubRow(
              icon = Icons.Filled.Storage,
              title = stringResource(R.string.title_models),
              subtitle = "Piper · Kokoro · VieNeu-TTS v3",
              onClick = onOpenModels,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSubRow(
              icon = Icons.Filled.Cloud,
              title = stringResource(R.string.title_online_config),
              subtitle = "OpenAI TTS · Google Cloud TTS",
              onClick = onOpenOnlineConfig,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSubRow(
              icon = Icons.Filled.RecordVoiceOver,
              title = stringResource(R.string.settings_system_tts_title),
              subtitle = stringResource(R.string.settings_system_tts_subtitle),
              onClick = {
                runCatching {
                  context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                }
              },
            )
          }
        }

        // 5. Phát âm (Pronunciation Dictionary)
        val pronTitle = stringResource(R.string.settings_group_pronunciation)
        val enabledRules = state.settings.pronunciationRules.count { it.isEnabled }
        val pronSub = if (enabledRules == 0) {
          stringResource(R.string.settings_pronunciation_subtitle_empty)
        } else {
          stringResource(R.string.settings_pronunciation_subtitle_count, enabledRules)
        }
        if (matches("$pronTitle pronunciation dictionary presets từ điển phát âm")) {
          NexoSettingGroupRow(
            icon = Icons.Filled.Spellcheck,
            title = pronTitle,
            subtitle = pronSub,
            onClick = onOpenPronunciationDict,
            modifier = Modifier.testTag("settings_group_pronunciation"),
          )
        }

        // 6. Cập nhật (Updates)
        val updatesTitle = stringResource(R.string.settings_section_updates)
        val updatesSub = stringResource(
          R.string.settings_updates_summary,
          state.settings.updateChannel.name,
          state.appVersion.versionName,
        )
        if (matches("$updatesTitle channel github repository check updates cập nhật phiên bản")) {
          val isOpen = expandUpdates || q.isNotEmpty()
          ExpandableSettingsGroup(
            icon = Icons.Filled.SystemUpdate,
            title = updatesTitle,
            subtitle = updatesSub,
            expanded = isOpen,
            onToggle = { expandUpdates = !expandUpdates },
            testTag = "settings_group_updates",
          ) {
            Text(
              text = stringResource(R.string.settings_current_version, state.appVersion.versionName, state.appVersion.versionCode),
              style = MaterialTheme.typography.titleSmall,
            )
            Text(stringResource(R.string.settings_update_channel), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ReleaseChannel.entries.forEach { channel ->
                FilterChip(
                  selected = state.settings.updateChannel == channel,
                  onClick = { viewModel.setUpdateChannel(channel) },
                  label = { Text(channel.name) },
                )
              }
            }
            OutlinedTextField(
              value = repoInput,
              onValueChange = {
                repoInput = it
                viewModel.setGithubRepoUrl(it)
              },
              label = { Text(stringResource(R.string.settings_repo_url)) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_repo_url_input"),
            )
            Button(
              onClick = viewModel::checkForUpdates,
              enabled = state.updateResult !is UpdateCheckResult.Checking,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_check_updates_button"),
            ) {
              if (state.updateResult is UpdateCheckResult.Checking) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_checking_updates))
              } else {
                Text(stringResource(R.string.settings_check_updates))
              }
            }
          }
        }

        // 7. Giới thiệu (About -> Screen 10)
        val aboutTitle = stringResource(R.string.settings_section_about)
        if (matches("$aboutTitle about info version giới thiệu phiên bản nexotts nguyen thanh an")) {
          NexoSettingGroupRow(
            icon = Icons.Filled.Info,
            title = aboutTitle,
            subtitle = "${stringResource(R.string.settings_about_title)} · v${state.appVersion.versionName}",
            onClick = onOpenAbout,
            modifier = Modifier.testTag("settings_group_about"),
          )
        }

        Spacer(Modifier.height(12.dp))
      }
    }
  }

  UpdateResultDialog(
    result = state.updateResult,
    onDismiss = viewModel::dismissUpdateResult,
    onOpenReleaseUrl = { url ->
      viewModel.dismissUpdateResult()
      if (url.isNotBlank()) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
      }
    },
  )
}

@Composable
private fun ExpandableSettingsGroup(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  expanded: Boolean,
  onToggle: () -> Unit,
  testTag: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    NexoSettingGroupRow(
      icon = icon,
      title = title,
      subtitle = subtitle,
      onClick = onToggle,
      modifier = Modifier.testTag(testTag),
      trailing = {
        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
    )
    AnimatedVisibility(visible = expanded) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          content()
        }
      }
    }
  }
}

@Composable
private fun SettingsSubRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable { onCheckedChange(!checked) },
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun SettingsSwitchDetailRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}
