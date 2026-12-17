package com.nexo.tts.feature.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.SleepTimerState
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.formatDurationMs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DocumentReaderCard(
  session: DocumentSession,
  isReading: Boolean,
  sleepTimer: SleepTimerState,
  onTogglePlayPause: () -> Unit,
  onPrevChunk: () -> Unit,
  onNextChunk: () -> Unit,
  onSelectSleepMinutes: (Int) -> Unit,
  onCloseDocument: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val idx = session.clampedChunkIndex
  val total = session.totalChunks.coerceAtLeast(1)
  val percent = (session.progressFraction * 100f).roundToInt()
  val previewSnippet = session.chunks.getOrNull(idx).orEmpty()

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.MenuBook,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${session.sourceType.label} · ${session.title}",
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(R.string.reader_progress_format, idx + 1, total, percent),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onCloseDocument,
          modifier = Modifier.testTag("reader_close_button"),
        ) {
          Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.reader_clear_doc))
        }
      }

      LinearProgressIndicator(
        progress = { session.progressFraction },
        modifier = Modifier.fillMaxWidth(),
      )

      if (previewSnippet.isNotBlank()) {
        Text(
          text = previewSnippet,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onPrevChunk,
          enabled = idx > 0,
          modifier = Modifier.testTag("reader_prev_button"),
        ) {
          Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(R.string.reader_prev_chunk))
        }
        Button(
          onClick = onTogglePlayPause,
          modifier = Modifier.weight(1f).testTag("reader_play_pause_button"),
        ) {
          Icon(
            imageVector = if (isReading) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = when {
              isReading -> stringResource(R.string.action_pause)
              idx > 0 -> stringResource(R.string.reader_play_resume)
              else -> stringResource(R.string.reader_play_start)
            },
          )
        }
        IconButton(
          onClick = onNextChunk,
          enabled = idx < session.chunks.lastIndex,
          modifier = Modifier.testTag("reader_next_button"),
        ) {
          Icon(Icons.Filled.SkipNext, contentDescription = stringResource(R.string.reader_next_chunk))
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(
            imageVector = Icons.Filled.Bedtime,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (sleepTimer.isActive) {
              stringResource(R.string.reader_sleep_remaining, formatDurationMs(sleepTimer.remainingSeconds * 1000L))
            } else {
              stringResource(R.string.reader_sleep_timer)
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (sleepTimer.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        listOf(0, 15, 30, 45, 60).forEach { minutes ->
          val selected = if (minutes == 0) !sleepTimer.isActive else (sleepTimer.isActive && sleepTimer.selectedMinutes == minutes)
          FilterChip(
            selected = selected,
            onClick = { onSelectSleepMinutes(minutes) },
            label = {
              Text(
                text = if (minutes == 0) {
                  stringResource(R.string.reader_sleep_off)
                } else {
                  stringResource(R.string.reader_sleep_minutes, minutes)
                },
              )
            },
            modifier = Modifier.testTag("reader_sleep_chip_$minutes"),
          )
        }
      }
    }
  }
}
