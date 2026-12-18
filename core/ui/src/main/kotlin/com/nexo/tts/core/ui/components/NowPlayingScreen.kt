package com.nexo.tts.core.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.nativetts.PlaybackUiState
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun NowPlayingScreen(
  playback: PlaybackUiState,
  onTogglePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onDismissPlayer: () -> Unit,
  onNavigateBack: () -> Unit,
  onPrevious: (() -> Unit)? = null,
  onNext: (() -> Unit)? = null,
  onChangeSpeed: ((Float) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 620.dp)
          .fillMaxSize()
          .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("now_playing_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
          Text(
            text = if (playback.queueSize > 1) {
              "${stringResource(R.string.title_now_playing)} · ${stringResource(R.string.library_queue_badge, playback.queueIndex + 1, playback.queueSize)}"
            } else {
              stringResource(R.string.title_now_playing)
            },
            style = MaterialTheme.typography.titleMedium,
          )
          IconButton(
            onClick = {
              onDismissPlayer()
              onNavigateBack()
            },
            modifier = Modifier.testTag("now_playing_close_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_close_player))
          }
        }

        if (playback.currentFilePath == null) {
          Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            NexoEmptyState(
              icon = Icons.Filled.GraphicEq,
              title = stringResource(R.string.title_now_playing),
              body = stringResource(R.string.library_empty_body),
              action = {
                androidx.compose.material3.OutlinedButton(onClick = onNavigateBack) {
                  Text(stringResource(R.string.cd_back))
                }
              },
            )
          }
        } else {
          Spacer(Modifier.weight(0.5f))

          Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              NexoVoiceAvatar(
                name = playback.title.ifBlank { "NexoTTS" },
                isOnline = false,
                size = 88.dp,
              )
              Text(
                text = playback.title.ifBlank { stringResource(R.string.studio_result_ready) },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (playback.subtitle.isNotBlank()) {
                Text(
                  text = playback.subtitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          Spacer(Modifier.height(28.dp))

          val fraction = if (playback.durationMs > 0L) {
            (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
          } else {
            0f
          }

          InteractiveWaveformSeekBar(
            progress = fraction,
            onSeekFraction = { frac ->
              if (playback.durationMs > 0L) {
                onSeekTo((playback.durationMs * frac).roundToLong())
              }
            },
            isPlaying = playback.isPlaying,
            filePathHint = playback.currentFilePath,
            barCount = 48,
            modifier = Modifier
              .fillMaxWidth()
              .height(92.dp),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = formatDurationMs(playback.positionMs),
              style = NexoMonoTextStyle,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = formatDurationMs(playback.durationMs),
              style = NexoMonoTextStyle,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Spacer(Modifier.height(24.dp))

          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (playback.queueSize > 1 && onPrevious != null) {
              IconButton(
                onClick = onPrevious,
                enabled = playback.hasPrevious,
                modifier = Modifier.testTag("now_playing_prev"),
              ) {
                Icon(
                  imageVector = Icons.Filled.SkipPrevious,
                  contentDescription = stringResource(R.string.cd_previous_track),
                  modifier = Modifier.size(30.dp),
                )
              }
            }

            IconButton(
              onClick = { onSeekTo((playback.positionMs - 10_000L).coerceAtLeast(0L)) },
              enabled = playback.durationMs > 0L,
              modifier = Modifier.testTag("now_playing_rewind"),
            ) {
              Icon(
                imageVector = Icons.Filled.Replay10,
                contentDescription = stringResource(R.string.cd_rewind_10s),
                modifier = Modifier.size(30.dp),
              )
            }

            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(72.dp)
                .clip(CircleShape)
                .clickable(onClick = onTogglePlayPause)
                .testTag("now_playing_play_pause"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = stringResource(if (playback.isPlaying) R.string.action_pause else R.string.action_play),
                  modifier = Modifier.size(36.dp),
                )
              }
            }

            IconButton(
              onClick = {
                val maxPos = playback.durationMs.coerceAtLeast(0L)
                onSeekTo((playback.positionMs + 10_000L).coerceAtMost(maxPos))
              },
              enabled = playback.durationMs > 0L,
              modifier = Modifier.testTag("now_playing_forward"),
            ) {
              Icon(
                imageVector = Icons.Filled.Forward10,
                contentDescription = stringResource(R.string.cd_forward_10s),
                modifier = Modifier.size(30.dp),
              )
            }

            if (playback.queueSize > 1 && onNext != null) {
              IconButton(
                onClick = onNext,
                enabled = playback.hasNext,
                modifier = Modifier.testTag("now_playing_next"),
              ) {
                Icon(
                  imageVector = Icons.Filled.SkipNext,
                  contentDescription = stringResource(R.string.cd_next_track),
                  modifier = Modifier.size(30.dp),
                )
              }
            }
          }

          if (onChangeSpeed != null) {
            Spacer(Modifier.height(16.dp))
            val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable {
                  val nextIdx = speeds.indexOfFirst { it > playback.playbackSpeed + 0.05f }
                  onChangeSpeed(if (nextIdx >= 0) speeds[nextIdx] else speeds.first())
                }
                .testTag("now_playing_speed_button"),
            ) {
              Text(
                text = String.format(Locale.US, "%.2gx", playback.playbackSpeed),
                style = NexoMonoTextStyle,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              )
            }
          }

          Spacer(Modifier.weight(1f))
        }
      }
    }
  }
}
