package com.nexo.tts.core.nativetts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import androidx.annotation.RawRes
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class PlaybackTrack(
  val filePath: String,
  val title: String,
  val subtitle: String,
)

data class PlaybackUiState(
  val isPlaying: Boolean = false,
  val currentFilePath: String? = null,
  val title: String = "",
  val subtitle: String = "",
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val queueSize: Int = 0,
  val queueIndex: Int = -1,
  val playbackSpeed: Float = 1.0f,
) {
  val progress: Float
    get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

  val hasNext: Boolean
    get() = queueSize > 1 && queueIndex in 0 until (queueSize - 1)

  val hasPrevious: Boolean
    get() = queueSize > 1 && queueIndex > 0
}

class AudioStreamPlayer {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow(PlaybackUiState())
  val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

  private var mediaPlayer: MediaPlayer? = null
  private var chimePlayer: MediaPlayer? = null
  private var tickerJob: Job? = null
  private var streamTrack: AudioTrack? = null
  private var streamSampleRate = 0
  private var activeQueue: List<PlaybackTrack> = emptyList()
  private var activeQueueIndex: Int = -1
  private var currentPlaybackSpeed: Float = 1.0f
  @Volatile
  private var currentVolume: Float = 1.0f
  @Volatile
  private var activeWaiter: CancellableContinuation<Boolean>? = null

  @Synchronized
  fun writeStreamingPcm(samples: FloatArray, sampleRate: Int) {
    if (samples.isEmpty() || sampleRate <= 0) return
    if (streamTrack == null || streamSampleRate != sampleRate) {
      releaseStreamTrack()
      val minBuf = AudioTrack.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      ).coerceAtLeast(4096)
      streamTrack = AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(minBuf * 2)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
        .also { it.play() }
      streamSampleRate = sampleRate
    }
    val pcm16 = ShortArray(samples.size) { i ->
      (samples[i].coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort()
    }
    streamTrack?.write(pcm16, 0, pcm16.size, AudioTrack.WRITE_BLOCKING)
  }

  @Synchronized
  fun releaseStreamTrack() {
    runCatching {
      streamTrack?.stop()
      streamTrack?.release()
    }
    streamTrack = null
    streamSampleRate = 0
  }

  fun finishStreaming() {
    val trackToRelease = synchronized(this) {
      val t = streamTrack
      streamTrack = null
      streamSampleRate = 0
      t
    } ?: return
    scope.launch {
      runCatching {
        trackToRelease.stop()
        delay(180)
        trackToRelease.release()
      }
    }
  }

  fun playUriSegment(
    context: Context,
    uri: android.net.Uri,
    startMs: Long = 0L,
    endMs: Long = 0L,
    title: String,
    subtitle: String,
  ) {
    stop()
    scope.launch {
      val mp = MediaPlayer()
      runCatching {
        mp.setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        mp.setDataSource(context, uri)
        mp.prepare()
        val totalMs = mp.duration.toLong().coerceAtLeast(0L)
        val clampedStart = startMs.coerceIn(0L, totalMs)
        val clampedEnd = if (endMs > clampedStart) endMs.coerceAtMost(totalMs) else totalMs
        if (clampedStart > 0L) {
          mp.seekTo(clampedStart.toInt())
        }
        mp.setOnCompletionListener {
          _state.value = _state.value.copy(isPlaying = false, positionMs = _state.value.durationMs)
          tickerJob?.cancel()
        }
        mp.start()
        mediaPlayer = mp
        _state.value = PlaybackUiState(
          isPlaying = true,
          currentFilePath = uri.toString(),
          title = title,
          subtitle = subtitle,
          positionMs = clampedStart,
          durationMs = totalMs,
        )
        tickerJob?.cancel()
        tickerJob = scope.launch {
          while (isActive) {
            val activeMp = mediaPlayer
            if (activeMp != null && activeMp.isPlaying) {
              val pos = activeMp.currentPosition.toLong()
              _state.value = _state.value.copy(positionMs = pos)
              if (clampedEnd > clampedStart && pos >= clampedEnd) {
                runCatching {
                  activeMp.pause()
                  activeMp.seekTo(clampedStart.toInt())
                }
                _state.value = _state.value.copy(isPlaying = false, positionMs = clampedStart)
                break
              }
            }
            delay(80)
          }
        }
      }.onFailure {
        runCatching { mp.release() }
      }
    }
  }

  fun playFile(filePath: String, title: String, subtitle: String) {
    activeQueue = listOf(PlaybackTrack(filePath, title, subtitle))
    activeQueueIndex = 0
    playTrackAtCurrentQueueIndex()
  }

  fun playQueue(tracks: List<PlaybackTrack>, startIndex: Int = 0) {
    if (tracks.isEmpty()) return
    activeQueue = tracks
    activeQueueIndex = startIndex.coerceIn(0, tracks.lastIndex)
    playTrackAtCurrentQueueIndex()
  }

  fun playNext(): Boolean {
    if (activeQueueIndex + 1 !in activeQueue.indices) return false
    activeQueueIndex++
    playTrackAtCurrentQueueIndex()
    return true
  }

  fun playPrevious(): Boolean {
    if (activeQueueIndex - 1 !in activeQueue.indices) return false
    activeQueueIndex--
    playTrackAtCurrentQueueIndex()
    return true
  }

  fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.5f, 2.5f)
    currentPlaybackSpeed = clamped
    val mp = mediaPlayer
    if (mp != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
      runCatching {
        val wasPlaying = mp.isPlaying
        mp.playbackParams = mp.playbackParams.setSpeed(clamped)
        if (!wasPlaying && mp.isPlaying) {
          mp.pause()
        }
      }
    }
    _state.value = _state.value.copy(playbackSpeed = clamped)
  }

  fun setVolume(volume: Float) {
    val clamped = volume.coerceIn(0f, 1f)
    currentVolume = clamped
    runCatching {
      mediaPlayer?.setVolume(clamped, clamped)
    }
  }

  fun pause() {
    val mp = mediaPlayer ?: return
    if (mp.isPlaying) {
      runCatching { mp.pause() }
      tickerJob?.cancel()
      _state.value = _state.value.copy(isPlaying = false)
    }
  }

  fun resume() {
    val mp = mediaPlayer ?: return
    if (!mp.isPlaying) {
      runCatching {
        mp.setVolume(currentVolume, currentVolume)
        mp.start()
      }
      _state.value = _state.value.copy(isPlaying = true)
      startTicker()
    }
  }

  private fun playTrackAtCurrentQueueIndex() {
    val track = activeQueue.getOrNull(activeQueueIndex) ?: return
    val queueSnap = activeQueue
    val indexSnap = activeQueueIndex
    stopInternal(clearQueue = false)
    scope.launch {
      val file = File(track.filePath)
      if (!file.isFile) {
        if (indexSnap + 1 in queueSnap.indices) {
          activeQueueIndex = indexSnap + 1
          playTrackAtCurrentQueueIndex()
        }
        return@launch
      }
      val mp = MediaPlayer()
      runCatching {
        mp.setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        mp.setDataSource(track.filePath)
        mp.prepare()
        if (currentPlaybackSpeed != 1.0f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
          runCatching { mp.playbackParams = mp.playbackParams.setSpeed(currentPlaybackSpeed) }
        }
        mp.setOnCompletionListener {
          tickerJob?.cancel()
          if (activeQueueIndex + 1 in activeQueue.indices) {
            activeQueueIndex++
            playTrackAtCurrentQueueIndex()
          } else {
            _state.value = _state.value.copy(isPlaying = false, positionMs = _state.value.durationMs)
          }
        }
        mp.start()
        mediaPlayer = mp
        _state.value = PlaybackUiState(
          isPlaying = true,
          currentFilePath = track.filePath,
          title = track.title,
          subtitle = track.subtitle,
          positionMs = 0L,
          durationMs = mp.duration.toLong().coerceAtLeast(0L),
          queueSize = queueSnap.size,
          queueIndex = indexSnap,
          playbackSpeed = currentPlaybackSpeed,
        )
        startTicker()
      }.onFailure {
        runCatching { mp.release() }
      }
    }
  }

  suspend fun playFileAndWait(filePath: String, title: String, subtitle: String): Boolean {
    stop()
    val file = File(filePath)
    if (!file.isFile) return false
    return suspendCancellableCoroutine { cont ->
      val settled = AtomicBoolean(false)
      fun finish(completedNaturally: Boolean) {
        if (settled.compareAndSet(false, true)) {
          if (activeWaiter === cont) activeWaiter = null
          if (cont.isActive) cont.resume(completedNaturally)
        }
      }

      activeWaiter = cont
      cont.invokeOnCancellation {
        if (settled.compareAndSet(false, true)) {
          if (activeWaiter === cont) activeWaiter = null
        }
        stop()
      }

      val mp = MediaPlayer()
      runCatching {
        mp.setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        mp.setDataSource(filePath)
        mp.prepare()
        mp.setOnCompletionListener {
          _state.value = _state.value.copy(isPlaying = false, positionMs = _state.value.durationMs)
          tickerJob?.cancel()
          finish(true)
        }
        mp.setOnErrorListener { _, _, _ ->
          tickerJob?.cancel()
          finish(false)
          true
        }
        mp.setVolume(currentVolume, currentVolume)
        mp.start()
        mediaPlayer = mp
        _state.value = PlaybackUiState(
          isPlaying = true,
          currentFilePath = filePath,
          title = title,
          subtitle = subtitle,
          positionMs = 0L,
          durationMs = mp.duration.toLong().coerceAtLeast(0L),
        )
        startTicker()
      }.onFailure {
        runCatching { mp.release() }
        finish(false)
      }
    }
  }

  fun togglePlayPause() {
    val mp = mediaPlayer ?: return
    if (mp.isPlaying) {
      mp.pause()
      tickerJob?.cancel()
      _state.value = _state.value.copy(isPlaying = false)
    } else {
      mp.start()
      _state.value = _state.value.copy(isPlaying = true)
      startTicker()
    }
  }

  fun seekTo(positionMs: Long) {
    val mp = mediaPlayer ?: return
    val clamped = positionMs.coerceIn(0L, _state.value.durationMs)
    runCatching {
      mp.seekTo(clamped.toInt())
      _state.value = _state.value.copy(positionMs = clamped)
    }
  }

  fun playChimeAsync(context: Context, @RawRes rawResId: Int) {
    scope.launch {
      playChimeAndWait(context, rawResId)
    }
  }

  suspend fun playChimeAndWait(context: Context, @RawRes rawResId: Int): Boolean {
    stopChime()
    val result = withTimeoutOrNull(1_500L) {
      suspendCancellableCoroutine { cont ->
        val settled = AtomicBoolean(false)
        fun finish(played: Boolean, player: MediaPlayer?) {
          if (settled.compareAndSet(false, true)) {
            runCatching { player?.release() }
            if (chimePlayer === player) chimePlayer = null
            if (cont.isActive) cont.resume(played)
          }
        }

        val mp = MediaPlayer()
        cont.invokeOnCancellation {
          if (settled.compareAndSet(false, true)) {
            runCatching {
              mp.stop()
              mp.release()
            }
            if (chimePlayer === mp) chimePlayer = null
          }
        }

        runCatching {
          val afd = context.resources.openRawResourceFd(rawResId)
          if (afd == null) {
            finish(false, mp)
            return@suspendCancellableCoroutine
          }
          mp.setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build(),
          )
          afd.use { fd ->
            mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
          }
          mp.setOnCompletionListener { finish(true, mp) }
          mp.setOnErrorListener { _, _, _ ->
            finish(false, mp)
            true
          }
          mp.prepare()
          chimePlayer = mp
          mp.start()
        }.onFailure {
          finish(false, mp)
        }
      }
    }
    return result == true
  }

  @Synchronized
  fun stopChime() {
    runCatching {
      chimePlayer?.stop()
      chimePlayer?.release()
    }
    chimePlayer = null
  }

  fun stop() {
    stopInternal(clearQueue = true)
  }

  private fun stopInternal(clearQueue: Boolean) {
    tickerJob?.cancel()
    tickerJob = null
    activeWaiter?.let { waiter ->
      activeWaiter = null
      if (waiter.isActive) waiter.resume(false)
    }
    stopChime()
    runCatching {
      mediaPlayer?.stop()
      mediaPlayer?.release()
    }
    mediaPlayer = null
    releaseStreamTrack()
    if (clearQueue) {
      activeQueue = emptyList()
      activeQueueIndex = -1
    }
    _state.value = _state.value.copy(
      isPlaying = false,
      positionMs = 0L,
      queueSize = activeQueue.size,
      queueIndex = activeQueueIndex,
    )
  }

  fun dismiss() {
    stop()
    _state.value = PlaybackUiState(playbackSpeed = currentPlaybackSpeed)
  }

  private fun startTicker() {
    tickerJob?.cancel()
    tickerJob = scope.launch {
      while (isActive) {
        val mp = mediaPlayer
        if (mp != null && mp.isPlaying) {
          _state.value = _state.value.copy(positionMs = mp.currentPosition.toLong())
        }
        delay(200)
      }
    }
  }
}

class WavFileWriter(private val targetFile: File) {
  private var raf: RandomAccessFile? = null
  private var dataBytes = 0L

  private fun ensureHeader(sampleRate: Int) {
    if (raf != null) return
    targetFile.parentFile?.mkdirs()
    val f = RandomAccessFile(targetFile, "rw")
    f.setLength(0)
    f.write(ByteArray(44))
    raf = f
  }

  fun appendFloatSamples(samples: FloatArray, sampleRate: Int) {
    if (samples.isEmpty()) return
    ensureHeader(sampleRate)
    val bytes = ByteArray(samples.size * 2)
    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    for (s in samples) {
      val q = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort()
      bb.putShort(q)
    }
    raf?.write(bytes)
    dataBytes += bytes.size
  }

  fun finish(sampleRate: Int) {
    val f = raf ?: return
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    val byteRate = sampleRate * 2L
    header.put("RIFF".toByteArray(Charsets.US_ASCII))
    header.putInt((36L + dataBytes).toInt())
    header.put("WAVE".toByteArray(Charsets.US_ASCII))
    header.put("fmt ".toByteArray(Charsets.US_ASCII))
    header.putInt(16) // PCM chunk size
    header.putShort(1) // PCM format
    header.putShort(1) // Mono
    header.putInt(sampleRate)
    header.putInt(byteRate.toInt())
    header.putShort(2) // Block align
    header.putShort(16) // Bits per sample
    header.put("data".toByteArray(Charsets.US_ASCII))
    header.putInt(dataBytes.toInt())
    f.seek(0)
    f.write(header.array())
    f.close()
    raf = null
  }

  fun abortAndDelete() {
    runCatching { raf?.close() }
    raf = null
    runCatching { targetFile.delete() }
  }
}
