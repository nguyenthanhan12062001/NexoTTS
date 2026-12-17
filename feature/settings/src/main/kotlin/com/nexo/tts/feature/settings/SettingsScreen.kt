package com.nexo.tts.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.nexo.tts.core.ui.components.UpdateResultDialog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  onNavigateBack: () -> Unit,
  onOpenModels: () -> Unit,
  onOpenOnlineConfig: () -> Unit,
  onOpenPronunciationDict: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var repoInput by remember(state.settings.githubRepoUrl) { mutableStateOf(state.settings.githubRepoUrl) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.title_settings)) },
        navigationIcon = {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("settings_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
        },
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val useTwoCols = maxWidth >= 720.dp

      val appearanceSection: @Composable () -> Unit = {
        SectionHeader(stringResource(R.string.settings_section_appearance))
        SettingsCard {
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

      val audioSection: @Composable () -> Unit = {
        SectionHeader(stringResource(R.string.settings_section_audio))
        SettingsCard {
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

      val hardwareAndEnginesSection: @Composable () -> Unit = {
        SectionHeader(stringResource(R.string.settings_section_hardware))
        LocalGpuSupportCard(
          capabilities = state.hardware,
          selectedBackend = state.settings.accelerationBackend,
          onSelectBackend = viewModel::setAccelerationBackend,
        )
        SettingsCard {
          SettingsRowItem(
            icon = Icons.Filled.Storage,
            title = stringResource(R.string.title_models),
            subtitle = "Piper · Kokoro · VieNeu-TTS v3",
            onClick = onOpenModels,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingsRowItem(
            icon = Icons.Filled.Cloud,
            title = stringResource(R.string.title_online_config),
            subtitle = "OpenAI TTS · Google Cloud TTS",
            onClick = onOpenOnlineConfig,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingsRowItem(
            icon = Icons.Filled.RecordVoiceOver,
            title = stringResource(R.string.settings_system_tts_title),
            subtitle = stringResource(R.string.settings_system_tts_subtitle),
            onClick = {
              runCatching {
                context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
              }
            },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          val enabledRules = state.settings.pronunciationRules.count { it.isEnabled }
          SettingsRowItem(
            icon = Icons.Filled.Spellcheck,
            title = stringResource(R.string.settings_pronunciation_title),
            subtitle = if (enabledRules == 0) {
              stringResource(R.string.settings_pronunciation_subtitle_empty)
            } else {
              stringResource(R.string.settings_pronunciation_subtitle_count, enabledRules)
            },
            onClick = onOpenPronunciationDict,
          )
        }
      }

      val updatesSection: @Composable () -> Unit = {
        SectionHeader(stringResource(R.string.settings_section_updates))
        SettingsCard {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = stringResource(R.string.settings_current_version, state.appVersion.versionName, state.appVersion.versionCode),
              style = MaterialTheme.typography.titleSmall,
            )
          }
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

      val aboutSection: @Composable () -> Unit = {
        SectionHeader(stringResource(R.string.settings_section_about))
        SettingsCard {
          Text(stringResource(R.string.settings_about_title), style = MaterialTheme.typography.titleSmall)
          Text(
            stringResource(R.string.settings_about_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (useTwoCols) {
        Row(
          modifier = Modifier
            .widthIn(max = 1120.dp)
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            appearanceSection()
            audioSection()
            aboutSection()
            Spacer(Modifier.height(12.dp))
          }
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            hardwareAndEnginesSection()
            updatesSection()
            Spacer(Modifier.height(12.dp))
          }
        }
      } else {
        Column(
          modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          appearanceSection()
          hardwareAndEnginesSection()
          audioSection()
          updatesSection()
          aboutSection()
          Spacer(Modifier.height(12.dp))
        }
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
private fun SectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
  )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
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

@Composable
private fun SettingsRowItem(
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
    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
