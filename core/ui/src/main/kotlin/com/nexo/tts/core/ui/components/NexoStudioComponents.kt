package com.nexo.tts.core.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.tts.core.nativetts.PlaybackUiState
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.theme.LocalNexoColors
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle
import com.nexo.tts.core.ui.theme.SpaceGroteskFontFamily

/**
 * Brand acoustic waveform mark matching NexoTTS v2.0 concept identity.
 */
@Composable
fun NexoBrandWaveformMark(
  modifier: Modifier = Modifier,
  size: Dp = 28.dp,
  tint: Color = MaterialTheme.colorScheme.primary,
) {
  Canvas(modifier = modifier.size(size)) {
    val heights = floatArrayOf(0.32f, 0.62f, 0.96f, 0.72f, 0.48f, 0.82f, 0.36f)
    val count = heights.size
    val step = this.size.width / count
    val barW = (step * 0.56f).coerceAtLeast(2.dp.toPx())
    val centerY = this.size.height * 0.5f

    for (i in 0 until count) {
      val barH = (this.size.height * heights[i]).coerceAtLeast(barW)
      val x = i * step + (step - barW) * 0.5f
      val top = centerY - barH * 0.5f
      val alpha = if (i == 2 || i == 5) 1f else 0.85f
      drawRoundRect(
        color = tint.copy(alpha = alpha),
        topLeft = Offset(x, top),
        size = Size(barW, barH),
        cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
      )
    }
  }
}

@Composable
fun NexoWordmark(
  fontSize: TextUnit = 20.sp,
  modifier: Modifier = Modifier,
) {
  val text = buildAnnotatedString {
    withStyle(
      SpanStyle(
        color = MaterialTheme.colorScheme.onBackground,
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
      ),
    ) {
      append("Nexo")
    }
    withStyle(
      SpanStyle(
        color = MaterialTheme.colorScheme.primary,
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
      ),
    ) {
      append("TTS")
    }
  }
  Text(
    text = text,
    fontSize = fontSize,
    modifier = modifier,
  )
}

@Composable
fun NexoSearchField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .let { if (testTag != null) it.testTag(testTag) else it },
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Search,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) {
          Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalNexoColors.current.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
          ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (value.isNotEmpty()) {
        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable { onValueChange("") },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = stringResource(R.string.cd_clear_text),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
fun NexoFilterPill(
  selected: Boolean,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .heightIn(min = 40.dp)
      .clip(RoundedCornerShape(20.dp))
      .clickable(role = Role.Tab, onClick = onClick),
    shape = RoundedCornerShape(20.dp),
    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Box(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun NexoVoiceAvatar(
  name: String,
  isOnline: Boolean = false,
  isCloned: Boolean = false,
  size: Dp = 44.dp,
  modifier: Modifier = Modifier,
) {
  val clean = name.replace("⭐", "").trim()
  val initials = clean.split(Regex("\\s+"))
    .filter { it.isNotBlank() }
    .take(2)
    .joinToString("") { it.first().uppercaseChar().toString() }
    .ifEmpty { "NX" }

  val primary = MaterialTheme.colorScheme.primary
  val amberLight = LocalNexoColors.current.amberLight
  val container = MaterialTheme.colorScheme.surfaceContainerHigh

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(
        brush = Brush.linearGradient(
          colors = if (isOnline) {
            listOf(primary.copy(alpha = 0.28f), container)
          } else if (isCloned) {
            listOf(amberLight.copy(alpha = 0.34f), primary.copy(alpha = 0.22f))
          } else {
            listOf(primary.copy(alpha = 0.24f), container)
          },
        ),
      ),
    contentAlignment = Alignment.Center,
  ) {
    if (isOnline) {
      Icon(
        imageVector = Icons.Filled.Cloud,
        contentDescription = null,
        tint = primary,
        modifier = Modifier.size(size * 0.45f),
      )
    } else {
      Text(
        text = initials,
        style = MaterialTheme.typography.titleSmall.copy(
          fontFamily = SpaceGroteskFontFamily,
          fontWeight = FontWeight.Bold,
        ),
        color = primary,
      )
    }
  }
}

/**
 * Compact docked Mini-Player shown above Bottom Navigation whenever audio is active.
 */
@Composable
fun NexoMiniPlayer(
  playback: PlaybackUiState,
  onTogglePlayPause: () -> Unit,
  onOpenFullPlayer: () -> Unit,
  onDismissPlayer: () -> Unit,
  onPrevious: (() -> Unit)? = null,
  onNext: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val openDesc = stringResource(R.string.cd_open_player)
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .testTag("shared_mini_player"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    tonalElevation = 4.dp,
  ) {
    Column(modifier = Modifier.animateContentSize()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 60.dp)
          .clickable(onClick = onOpenFullPlayer)
          .semantics { contentDescription = openDesc }
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        NexoVoiceAvatar(
          name = playback.title.ifBlank { "Nexo" },
          size = 40.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            EqualizerPulseIcon(isPlaying = playback.isPlaying)
            Text(
              text = playback.title.ifBlank { stringResource(R.string.studio_result_ready) },
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (playback.queueSize > 1) {
              Text(
                text = stringResource(R.string.library_queue_badge, playback.queueIndex + 1, playback.queueSize),
                style = NexoMonoTextStyle,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          val timeInfo = if (playback.durationMs > 0L) {
            "${formatDurationMs(playback.positionMs)} / ${formatDurationMs(playback.durationMs)}"
          } else {
            playback.subtitle
          }
          if (timeInfo.isNotBlank()) {
            Text(
              text = if (playback.subtitle.isNotBlank() && playback.durationMs > 0L) {
                "${playback.subtitle} · $timeInfo"
              } else {
                timeInfo
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (playback.queueSize > 1 && onPrevious != null) {
          IconButton(
            onClick = onPrevious,
            enabled = playback.hasPrevious,
            modifier = Modifier.testTag("mini_player_prev"),
          ) {
            Icon(
              imageVector = Icons.Filled.SkipPrevious,
              contentDescription = stringResource(R.string.cd_previous_track),
            )
          }
        }
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onTogglePlayPause)
            .testTag("mini_player_play_pause"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = stringResource(if (playback.isPlaying) R.string.action_pause else R.string.action_play),
              modifier = Modifier.size(22.dp),
            )
          }
        }
        if (playback.queueSize > 1 && onNext != null) {
          IconButton(
            onClick = onNext,
            enabled = playback.hasNext,
            modifier = Modifier.testTag("mini_player_next"),
          ) {
            Icon(
              imageVector = Icons.Filled.SkipNext,
              contentDescription = stringResource(R.string.cd_next_track),
            )
          }
        }
        IconButton(
          onClick = onDismissPlayer,
          modifier = Modifier.testTag("mini_player_close"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = stringResource(R.string.cd_close_player),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (playback.durationMs > 0L) {
        LinearProgressIndicator(
          progress = { playback.progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainer,
        )
      }
    }
  }
}

@Composable
fun NexoSettingGroupRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  trailing: (@Composable () -> Unit)? = null,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (trailing != null) {
        trailing()
      } else {
        Icon(
          imageVector = Icons.Filled.ChevronRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun NexoEmptyState(
  icon: ImageVector,
  title: String,
  body: String,
  modifier: Modifier = Modifier,
  action: (@Composable () -> Unit)? = null,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
      modifier = Modifier.size(64.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(32.dp),
        )
      }
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      textAlign = TextAlign.Center,
    )
    Text(
      text = body,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (action != null) {
      Spacer(Modifier.height(4.dp))
      action()
    }
  }
}
