package com.nexo.tts.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.theme.LocalNexoColors
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Clean Studio acoustic soundwave monitor.
 * Gently animates organic vertical pill bars when synthesis or playback is active,
 * and rests at a calm baseline when idle.
 */
@Composable
fun AcousticWaveCanvas(
  isActive: Boolean,
  modifier: Modifier = Modifier,
  amplitudes: List<Float>? = null,
  barCount: Int = 36,
  activeColor: Color = LocalNexoColors.current.waveActive,
  inactiveColor: Color = LocalNexoColors.current.waveInactive,
) {
  val cdWave = stringResource(R.string.cd_acoustic_wave)
  val phase = if (isActive) {
    val transition = rememberInfiniteTransition(label = "acoustic_wave")
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2.0 * PI).toFloat(),
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1500, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "acoustic_phase",
    ).value
  } else {
    0f
  }
  val activityScale by animateFloatAsState(
    targetValue = if (isActive) 1f else 0.28f,
    animationSpec = tween(durationMillis = 280),
    label = "acoustic_activity",
  )

  Canvas(
    modifier = modifier
      .semantics { contentDescription = cdWave },
  ) {
    val safeBars = barCount.coerceAtLeast(8)
    val step = size.width / safeBars
    val barWidth = (step * 0.52f).coerceIn(2.dp.toPx(), 6.dp.toPx())
    val minHeight = (size.height * 0.16f).coerceAtLeast(3.dp.toPx())
    val maxHeight = (size.height * 0.88f).coerceAtLeast(minHeight + 2f)
    val centerY = size.height * 0.5f

    for (i in 0 until safeBars) {
      val normX = i.toFloat() / (safeBars - 1).coerceAtLeast(1)
      val edgeWindow = sin(normX * PI).toFloat().coerceIn(0.22f, 1f)

      val baseAmp = if (!amplitudes.isNullOrEmpty()) {
        val sampleIdx = ((normX * (amplitudes.size - 1)).toInt()).coerceIn(0, amplitudes.lastIndex)
        amplitudes[sampleIdx].coerceIn(0.12f, 1f)
      } else {
        val waveA = 0.5f + 0.5f * sin(normX * 11.5f - phase)
        val waveB = 0.5f + 0.5f * cos(normX * 19.0f + phase * 1.4f)
        ((0.55f * waveA + 0.45f * waveB) * edgeWindow).coerceIn(0.14f, 1f)
      }

      val effectiveAmp = if (isActive && !amplitudes.isNullOrEmpty()) {
        val pulse = 0.78f + 0.22f * sin(normX * 10f - phase)
        (baseAmp * pulse).coerceIn(0.14f, 1f)
      } else {
        (0.18f + (baseAmp - 0.18f) * activityScale).coerceIn(0.14f, 1f)
      }

      val barH = minHeight + (maxHeight - minHeight) * effectiveAmp
      val x = i * step + (step - barWidth) * 0.5f
      val top = centerY - barH * 0.5f
      val barColor = if (isActive) {
        activeColor.copy(alpha = 0.55f + 0.45f * effectiveAmp)
      } else {
        inactiveColor
      }

      drawRoundRect(
        color = barColor,
        topLeft = Offset(x, top),
        size = Size(barWidth, barH),
        cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
      )
    }
  }
}

/**
 * Interactive acoustic waveform seekbar replacing flat sliders in the Studio/Library player.
 * Enforces >= 48.dp interactive touch target and extracts real WAV RMS envelope when available.
 */
@Composable
fun InteractiveWaveformSeekBar(
  progress: Float,
  onSeekFraction: (Float) -> Unit,
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
  filePathHint: String? = null,
  amplitudes: List<Float>? = null,
  barCount: Int = 44,
) {
  val cdSeek = stringResource(R.string.cd_waveform_seek)
  val primaryColor = MaterialTheme.colorScheme.primary
  val unplayedColor = LocalNexoColors.current.waveInactive

  var extractedPeaks by remember(filePathHint, barCount) {
    mutableStateOf<List<Float>?>(null)
  }

  LaunchedEffect(filePathHint, amplitudes, barCount) {
    extractedPeaks = if (!amplitudes.isNullOrEmpty()) {
      amplitudes
    } else if (!filePathHint.isNullOrBlank()) {
      extractWavPeaks(filePathHint, barCount) ?: deterministicSpeechEnvelope(filePathHint.hashCode(), barCount)
    } else {
      deterministicSpeechEnvelope(0x4E45584F, barCount)
    }
  }

  val peaks = extractedPeaks ?: remember(filePathHint, barCount) {
    deterministicSpeechEnvelope(filePathHint?.hashCode() ?: 0x4E45584F, barCount)
  }

  var isDragging by remember { mutableStateOf(false) }
  var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
  val displayProgress = if (isDragging) dragFraction else progress.coerceIn(0f, 1f)

  val playPhase = if (isPlaying) {
    val transition = rememberInfiniteTransition(label = "seek_wave")
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2.0 * PI).toFloat(),
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1200, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "seek_phase",
    ).value
  } else {
    0f
  }

  Canvas(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .testTag("waveform_seek_bar")
      .semantics { contentDescription = cdSeek }
      .pointerInput(barCount, onSeekFraction) {
        detectTapGestures { offset ->
          val w = size.width.toFloat().coerceAtLeast(1f)
          val fraction = (offset.x / w).coerceIn(0f, 1f)
          onSeekFraction(fraction)
        }
      }
      .pointerInput(barCount, onSeekFraction) {
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            isDragging = true
            val w = size.width.toFloat().coerceAtLeast(1f)
            dragFraction = (offset.x / w).coerceIn(0f, 1f)
          },
          onHorizontalDrag = { change, _ ->
            change.consume()
            val w = size.width.toFloat().coerceAtLeast(1f)
            dragFraction = (change.position.x / w).coerceIn(0f, 1f)
          },
          onDragEnd = {
            val committed = dragFraction.coerceIn(0f, 1f)
            isDragging = false
            onSeekFraction(committed)
          },
          onDragCancel = {
            isDragging = false
          },
        )
      },
  ) {
    val safeBars = peaks.size.coerceAtLeast(1)
    val step = size.width / safeBars
    val barWidth = (step * 0.54f).coerceIn(2.dp.toPx(), 5.5.dp.toPx())
    val verticalPadding = 8.dp.toPx()
    val usableHeight = (size.height - verticalPadding * 2f).coerceAtLeast(12.dp.toPx())
    val minHeight = 4.dp.toPx()
    val centerY = size.height * 0.5f
    val playheadX = displayProgress * size.width

    for (i in 0 until safeBars) {
      val barCenterFrac = (i + 0.5f) / safeBars
      val amp = peaks[i].coerceIn(0.14f, 1f)
      val played = barCenterFrac <= displayProgress
      val activePulse = if (isPlaying && played) {
        0.90f + 0.10f * sin(i * 0.65f - playPhase)
      } else {
        1f
      }
      val barH = (minHeight + (usableHeight - minHeight) * amp * activePulse).coerceIn(minHeight, usableHeight)
      val x = i * step + (step - barWidth) * 0.5f
      val top = centerY - barH * 0.5f

      drawRoundRect(
        color = if (played) primaryColor else unplayedColor,
        topLeft = Offset(x, top),
        size = Size(barWidth, barH),
        cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
      )
    }

    // Crisp studio playhead needle + thumb dot
    val clampedX = playheadX.coerceIn(3.dp.toPx(), (size.width - 3.dp.toPx()).coerceAtLeast(3.dp.toPx()))
    drawLine(
      color = primaryColor,
      start = Offset(clampedX, verticalPadding * 0.55f),
      end = Offset(clampedX, size.height - verticalPadding * 0.55f),
      strokeWidth = if (isDragging) 2.5.dp.toPx() else 1.8.dp.toPx(),
    )
    drawCircle(
      color = primaryColor,
      radius = if (isDragging) 5.5.dp.toPx() else 4.dp.toPx(),
      center = Offset(clampedX, centerY),
    )
  }
}

/**
 * Compact 3-bar equalizer pulse indicator for active audio rows & mini player header.
 */
@Composable
fun EqualizerPulseIcon(
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
  tint: Color = MaterialTheme.colorScheme.primary,
) {
  val phase = if (isPlaying) {
    val transition = rememberInfiniteTransition(label = "eq_pulse")
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2.0 * PI).toFloat(),
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 900, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "eq_phase",
    ).value
  } else {
    0f
  }

  Canvas(modifier = modifier.size(width = 18.dp, height = 16.dp)) {
    val barCount = 3
    val gap = 2.dp.toPx()
    val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())
    val phases = floatArrayOf(0f, 1.9f, 3.6f)
    for (i in 0 until barCount) {
      val norm = if (isPlaying) {
        0.35f + 0.65f * abs(sin(phase + phases[i]))
      } else {
        when (i) {
          0 -> 0.45f
          1 -> 0.80f
          else -> 0.55f
        }
      }
      val h = (size.height * norm).coerceAtLeast(3.dp.toPx())
      val x = i * (barW + gap)
      drawRoundRect(
        color = tint,
        topLeft = Offset(x, size.height - h),
        size = Size(barW, h),
        cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
      )
    }
  }
}

private suspend fun extractWavPeaks(filePath: String, targetBars: Int): List<Float>? = withContext(Dispatchers.IO) {
  runCatching {
    val file = File(filePath)
    if (!file.isFile || !file.extension.equals("wav", ignoreCase = true) || file.length() <= 44L) {
      return@withContext null
    }
    RandomAccessFile(file, "r").use { raf ->
      val header = ByteArray(12)
      raf.readFully(header)
      val riff = String(header, 0, 4, Charsets.US_ASCII)
      val wave = String(header, 8, 4, Charsets.US_ASCII)
      if (riff != "RIFF" || wave != "WAVE") return@withContext null

      var dataOffset = -1L
      var dataSize = 0L
      val chunkHeader = ByteArray(8)
      while (raf.filePointer + 8 <= raf.length()) {
        raf.readFully(chunkHeader)
        val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
        val chunkSize = ((chunkHeader[4].toInt() and 0xFF) or
          ((chunkHeader[5].toInt() and 0xFF) shl 8) or
          ((chunkHeader[6].toInt() and 0xFF) shl 16) or
          ((chunkHeader[7].toInt() and 0xFF) shl 24)).toLong() and 0xFFFFFFFFL
        if (chunkId == "data") {
          dataOffset = raf.filePointer
          dataSize = minOf(chunkSize, raf.length() - dataOffset)
          break
        }
        val next = raf.filePointer + chunkSize + (chunkSize and 1L)
        if (next <= raf.filePointer || next > raf.length()) break
        raf.seek(next)
      }

      if (dataOffset < 0L || dataSize < 4L) return@withContext null
      val totalSamples = (dataSize / 2L).toInt().coerceAtLeast(1)
      val samplesPerBar = max(1, totalSamples / targetBars)
      val stride = max(1, samplesPerBar / 32)
      val rawRms = FloatArray(targetBars)
      var globalPeak = 0.001f

      val buf = ByteArray(2)
      for (b in 0 until targetBars) {
        val startSample = (b.toLong() * totalSamples / targetBars).toInt()
        val endSample = (((b + 1).toLong() * totalSamples) / targetBars).toInt().coerceAtLeast(startSample + 1)
        var sumSq = 0.0
        var count = 0
        var s = startSample
        while (s < endSample) {
          val bytePos = dataOffset + s.toLong() * 2L
          if (bytePos + 2L > raf.length()) break
          raf.seek(bytePos)
          raf.readFully(buf)
          val sample = ((buf[1].toInt() shl 8) or (buf[0].toInt() and 0xFF)).toShort()
          val norm = sample / 32768.0
          sumSq += norm * norm
          count++
          s += stride
        }
        val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0.05f
        rawRms[b] = rms
        if (rms > globalPeak) globalPeak = rms
      }

      rawRms.map { (0.16f + 0.84f * (it / globalPeak)).coerceIn(0.16f, 1f) }
    }
  }.getOrNull()
}

private fun deterministicSpeechEnvelope(seed: Int, targetBars: Int): List<Float> {
  val base = (seed and 0xFFFF).toFloat() * 0.013f
  return List(targetBars) { idx ->
    val t = idx.toFloat() / (targetBars - 1).coerceAtLeast(1)
    val edge = sin(t * PI).toFloat().coerceIn(0.28f, 1f)
    val phraseMod = 0.55f + 0.45f * abs(sin(t * 9.5f + base))
    val syllableMod = 0.5f + 0.5f * abs(cos(t * 23f - base * 0.7f))
    (0.18f + 0.78f * edge * phraseMod * syllableMod).coerceIn(0.18f, 0.96f)
  }
}
