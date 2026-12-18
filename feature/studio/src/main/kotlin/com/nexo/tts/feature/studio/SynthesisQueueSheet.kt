package com.nexo.tts.feature.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.data.ShareAudioFormat
import com.nexo.tts.core.model.SynthesisJob
import com.nexo.tts.core.model.SynthesisJobStatus
import com.nexo.tts.core.ui.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SynthesisQueueBottomSheet(
  jobs: List<SynthesisJob>,
  onlyWhileCharging: Boolean,
  onToggleOnlyWhileCharging: (Boolean) -> Unit,
  onResumeAll: () -> Unit,
  onRetryOrResumeJob: (String) -> Unit,
  onCancelJob: (String) -> Unit,
  onClearCompleted: () -> Unit,
  onDismiss: () -> Unit,
) {
  val hasPaused = jobs.any { it.status == SynthesisJobStatus.PAUSED }
  val hasTerminal = jobs.any { it.isTerminal }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.queue_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (hasPaused) {
            TextButton(onClick = onResumeAll) {
              Text(stringResource(R.string.queue_resume_all))
            }
          }
          if (hasTerminal) {
            IconButton(onClick = onClearCompleted) {
              Icon(
                Icons.Rounded.DeleteSweep,
                contentDescription = stringResource(R.string.queue_clear_done),
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.queue_only_charging),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.weight(1f),
        )
        Switch(
          checked = onlyWhileCharging,
          onCheckedChange = onToggleOnlyWhileCharging,
        )
      }

      HorizontalDivider()

      if (jobs.isEmpty()) {
        Text(
          text = stringResource(R.string.queue_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 24.dp),
        )
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(340.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(jobs.reversed(), key = { it.id }) { job ->
            SynthesisQueueJobCard(
              job = job,
              onRetryOrResume = { onRetryOrResumeJob(job.id) },
              onCancel = { onCancelJob(job.id) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SynthesisQueueJobCard(
  job: SynthesisJob,
  onRetryOrResume: () -> Unit,
  onCancel: () -> Unit,
) {
  val statusLabel = when (job.status) {
    SynthesisJobStatus.QUEUED -> stringResource(R.string.queue_status_queued)
    SynthesisJobStatus.RUNNING -> stringResource(R.string.queue_status_running)
    SynthesisJobStatus.PAUSED -> stringResource(R.string.queue_status_paused)
    SynthesisJobStatus.DONE -> stringResource(R.string.queue_status_done)
    SynthesisJobStatus.FAILED -> stringResource(R.string.queue_status_failed)
    SynthesisJobStatus.CANCELED -> stringResource(R.string.queue_status_canceled)
  }

  val statusColor = when (job.status) {
    SynthesisJobStatus.RUNNING -> MaterialTheme.colorScheme.primary
    SynthesisJobStatus.DONE -> MaterialTheme.colorScheme.primary
    SynthesisJobStatus.FAILED -> MaterialTheme.colorScheme.error
    SynthesisJobStatus.PAUSED -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = job.title.ifBlank { job.text.take(40) },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${job.voiceName} · $statusLabel",
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
          )
        }

        when (job.status) {
          SynthesisJobStatus.QUEUED,
          SynthesisJobStatus.RUNNING,
          -> {
            IconButton(onClick = onCancel) {
              Icon(Icons.Rounded.Cancel, contentDescription = stringResource(R.string.action_cancel))
            }
          }
          SynthesisJobStatus.PAUSED -> {
            OutlinedButton(onClick = onRetryOrResume) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(stringResource(R.string.action_resume))
            }
          }
          SynthesisJobStatus.FAILED,
          SynthesisJobStatus.CANCELED,
          -> {
            OutlinedButton(onClick = onRetryOrResume) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(stringResource(R.string.queue_retry))
            }
          }
          SynthesisJobStatus.DONE -> {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(8.dp),
            )
          }
        }
      }

      if (job.status == SynthesisJobStatus.RUNNING) {
        if (job.progressTotal > 0) {
          LinearProgressIndicator(
            progress = { (job.progressCompleted.toFloat() / job.progressTotal).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
      }

      if (!job.errorMessage.isNullOrBlank()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (job.status == SynthesisJobStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = job.errorMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun BatchSplitConfirmDialog(
  charCount: Int,
  partCount: Int,
  onSplitConfirm: () -> Unit,
  onKeepSingle: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.queue_batch_split_title)) },
    text = {
      Text(stringResource(R.string.queue_batch_split_body, charCount, partCount))
    },
    confirmButton = {
      Button(onClick = onSplitConfirm) {
        Text(stringResource(R.string.queue_batch_split_confirm, partCount))
      }
    },
    dismissButton = {
      TextButton(onClick = onKeepSingle) {
        Text(stringResource(R.string.queue_batch_single))
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickShareOptionsSheet(
  hasSrt: Boolean,
  isPreparing: Boolean,
  onConfirmShare: (format: ShareAudioFormat, includeSrt: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedFormat by remember { mutableStateOf(ShareAudioFormat.M4A) }
  var includeSrt by remember { mutableStateOf(false) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.share_sheet_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RadioButton(
          selected = selectedFormat == ShareAudioFormat.M4A,
          onClick = { selectedFormat = ShareAudioFormat.M4A },
        )
        Text(
          text = stringResource(R.string.share_format_m4a),
          style = MaterialTheme.typography.bodyMedium,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RadioButton(
          selected = selectedFormat == ShareAudioFormat.WAV,
          onClick = { selectedFormat = ShareAudioFormat.WAV },
        )
        Text(
          text = stringResource(R.string.share_format_wav),
          style = MaterialTheme.typography.bodyMedium,
        )
      }

      if (hasSrt) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = includeSrt,
            onCheckedChange = { includeSrt = it },
          )
          Text(
            text = stringResource(R.string.share_include_srt),
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }

      Button(
        onClick = { onConfirmShare(selectedFormat, includeSrt) },
        enabled = !isPreparing,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("share_confirm_button"),
      ) {
        if (isPreparing) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.share_preparing))
        } else {
          Icon(Icons.Rounded.Share, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.action_share))
        }
      }
    }
  }
}

@Composable
fun LargeShareWarningDialog(
  sizeMb: Double,
  canSwitchToM4a: Boolean,
  onSwitchToM4a: () -> Unit,
  onShareAnyway: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.share_large_warning_title, sizeMb)) },
    text = { Text(stringResource(R.string.share_large_warning_body)) },
    confirmButton = {
      if (canSwitchToM4a) {
        Button(onClick = onSwitchToM4a) {
          Text(stringResource(R.string.share_switch_m4a))
        }
      } else {
        Button(onClick = onShareAnyway) {
          Text(stringResource(R.string.share_anyway))
        }
      }
    },
    dismissButton = {
      TextButton(onClick = if (canSwitchToM4a) onShareAnyway else onDismiss) {
        Text(stringResource(if (canSwitchToM4a) R.string.share_anyway else R.string.action_cancel))
      }
    },
  )
}
