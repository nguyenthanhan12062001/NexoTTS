package com.nexo.tts.core.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.model.AccelerationBackend
import com.nexo.tts.core.model.HardwareCapabilities
import com.nexo.tts.core.model.UpdateCheckResult
import com.nexo.tts.core.nativetts.PlaybackUiState
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun OfflineOnlineSegmentedSwitch(
  isOnline: Boolean,
  onSelectOnline: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      ModePillButton(
        selected = !isOnline,
        label = stringResource(R.string.mode_offline),
        icon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp)) },
        onClick = { onSelectOnline(false) },
        modifier = Modifier.weight(1f).testTag("mode_offline_button"),
      )
      ModePillButton(
        selected = isOnline,
        label = stringResource(R.string.mode_online),
        icon = { Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(18.dp)) },
        onClick = { onSelectOnline(true) },
        modifier = Modifier.weight(1f).testTag("mode_online_button"),
      )
    }
  }
}

@Composable
private fun ModePillButton(
  selected: Boolean,
  label: String,
  icon: @Composable () -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .heightIn(min = 48.dp)
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(20.dp),
    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      icon()
      Spacer(Modifier.width(8.dp))
      Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Composable
fun VoiceParameterSliderRow(
  label: String,
  valueText: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  step: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, style = MaterialTheme.typography.bodyMedium)
      Text(
        text = valueText,
        style = NexoMonoTextStyle,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { onValueChange((value - step).coerceIn(valueRange.start, valueRange.endInclusive)) },
      ) {
        Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.cd_decrease_value), modifier = Modifier.size(20.dp))
      }
      Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = { onValueChange((value + step).coerceIn(valueRange.start, valueRange.endInclusive)) },
      ) {
        Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.cd_increase_value), modifier = Modifier.size(20.dp))
      }
    }
  }
}

@Composable
fun MiniAudioPlayerBar(
  playback: PlaybackUiState,
  onTogglePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSaveToLibrary: (() -> Unit)? = null,
  onShare: (() -> Unit)? = null,
  onOpenFullPlayer: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(14.dp).animateContentSize(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .let { if (onOpenFullPlayer != null) it.clickable(onClick = onOpenFullPlayer) else it },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onTogglePlayPause,
          modifier = Modifier.testTag("player_play_pause_button"),
        ) {
          Icon(
            imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = stringResource(if (playback.isPlaying) R.string.action_pause else R.string.action_play),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (playback.currentFilePath != null) {
              EqualizerPulseIcon(isPlaying = playback.isPlaying)
            }
            Text(
              text = playback.title.ifBlank { stringResource(R.string.studio_result_ready) },
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
          }
          if (playback.subtitle.isNotBlank()) {
            Text(
              text = playback.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (onSaveToLibrary != null) {
          IconButton(onClick = onSaveToLibrary, modifier = Modifier.testTag("player_save_button")) {
            Icon(Icons.Outlined.Save, contentDescription = stringResource(R.string.action_save))
          }
        }
        if (onShare != null) {
          IconButton(onClick = onShare, modifier = Modifier.testTag("player_share_button")) {
            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
          }
        }
      }
      if (playback.durationMs > 0L) {
        InteractiveWaveformSeekBar(
          progress = playback.progress,
          onSeekFraction = { fraction -> onSeekTo((fraction.toDouble() * playback.durationMs).roundToLong()) },
          isPlaying = playback.isPlaying,
          filePathHint = playback.currentFilePath,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = formatDurationMs(playback.positionMs),
            style = NexoMonoTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = formatDurationMs(playback.durationMs),
            style = NexoMonoTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    }
  }
}

@Composable
fun LocalGpuSupportCard(
  capabilities: HardwareCapabilities,
  selectedBackend: AccelerationBackend,
  onSelectBackend: (AccelerationBackend) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp).animateContentSize(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.hardware_card_title), style = MaterialTheme.typography.titleSmall)
      }

      val gpuText = if (capabilities.gpuSupported && capabilities.gpuDeviceName.isNotBlank()) {
        val ver = capabilities.vulkanApiVersion.takeIf { it.isNotBlank() }?.let { " · Vulkan $it" }.orEmpty()
        "${capabilities.gpuDeviceName}$ver"
      } else {
        stringResource(R.string.hardware_gpu_unavailable)
      }

      Text(
        text = stringResource(
          R.string.hardware_cpu_summary,
          capabilities.bigCpuCores,
          capabilities.recommendedThreads,
          capabilities.primaryAbi.ifBlank { "arm64" },
          capabilities.availableRamMb,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = stringResource(R.string.hardware_gpu_summary, gpuText),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccelerationBackend.entries.forEach { option ->
          val enabled = option != AccelerationBackend.GPU || capabilities.gpuSupported
          FilterChip(
            selected = selectedBackend == option,
            enabled = enabled,
            onClick = { onSelectBackend(option) },
            label = { Text(option.name) },
          )
        }
      }

      Text(
        text = stringResource(R.string.hardware_fallback_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun UpdateResultDialog(
  result: UpdateCheckResult,
  onDismiss: () -> Unit,
  onOpenReleaseUrl: (String) -> Unit,
) {
  when (result) {
    is UpdateCheckResult.UpdateAvailable -> {
      AlertDialog(
        onDismissRequest = onDismiss,
        title = {
          Text(stringResource(R.string.update_available_title, result.latestVersionName))
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (result.mandatoryUpdate) {
              Text(
                text = stringResource(R.string.update_mandatory_notice),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
              )
            }
            Text(
              text = "${result.channel.name} · ${result.publishedAt}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(result.releaseNotes, style = MaterialTheme.typography.bodyMedium)
          }
        },
        confirmButton = {
          Button(onClick = { onOpenReleaseUrl(result.releaseUrl) }) {
            Text(stringResource(R.string.update_open_release))
          }
        },
        dismissButton = {
          TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.action_close))
          }
        },
      )
    }
    is UpdateCheckResult.UpToDate -> {
      AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_up_to_date_title)) },
        text = { Text(stringResource(R.string.update_up_to_date_body, result.currentVersion)) },
        confirmButton = {
          OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        },
      )
    }
    is UpdateCheckResult.Error -> {
      AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_error_title)) },
        text = { Text(result.message) },
        confirmButton = {
          OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        },
      )
    }
    else -> Unit
  }
}

fun formatDurationMs(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val min = totalSec / 60L
  val sec = totalSec % 60L
  return String.format(Locale.US, "%02d:%02d", min, sec)
}

fun formatFileSize(bytes: Long): String {
  return when {
    bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
  }
}
