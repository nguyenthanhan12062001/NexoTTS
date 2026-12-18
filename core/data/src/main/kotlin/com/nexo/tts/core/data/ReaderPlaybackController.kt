package com.nexo.tts.core.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.SleepTimerState
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.model.VoiceProfile
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.NativeInferenceExecutor
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ReaderPlaybackState(
  val activeDocumentId: String? = null,
  val activeTitle: String = "",
  val activeChapterTitle: String = "",
  val activeChunkIndex: Int = 0,
  val totalChunks: Int = 0,
  val isReading: Boolean = false,
  val isPaused: Boolean = false,
  val isBufferingChunk: Boolean = false,
  val sleepTimer: SleepTimerState = SleepTimerState(),
  val effectiveSpeed: Float = 1.0f,
  val errorMessage: String? = null,
  val statusMessage: String? = null,
) {
  val isSessionActive: Boolean
    get() = isReading || isPaused
}

/**
 * Application-scoped continuous Document Reader playback controller (D3/D4/D5):
 * - Survives tab navigation and screen lock outside any ViewModel.
 * - Gapless chunk prefetching with per-book voice + speech preset resolution (D5).
 * - AudioFocus handling with auto-resume after transient interruptions & becoming-noisy pause.
 * - Partial WakeLock during off-screen synthesis + thermal/low-battery cooldown guard.
 * - Sleep timer with fixed durations + "End of current chunk" + 8-second smooth volume fade-out.
 */
class ReaderPlaybackController(
  private val context: Context,
  private val documentSessionRepository: DocumentSessionRepository,
  private val settingsRepository: SettingsRepository,
  private val modelRepository: ModelRepository,
  private val onlineTtsRepository: OnlineTtsRepository,
  private val inferenceExecutor: NativeInferenceExecutor,
  private val audioPlayer: AudioStreamPlayer,
  private val cacheDir: File,
  private val onServiceStateChanged: (shouldRunForeground: Boolean) -> Unit = {},
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

  private val _state = MutableStateFlow(ReaderPlaybackState())
  val state: StateFlow<ReaderPlaybackState> = _state.asStateFlow()

  private var playbackLoopJob: Job? = null
  private var sleepTimerJob: Job? = null
  private var currentPrefetchJob: Deferred<File?>? = null
  private var prefetchedChunkKey: String? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var noisyReceiverRegistered = false
  private var audioFocusRequest: AudioFocusRequest? = null

  @Volatile
  private var pausedByTransientFocusLoss = false

  @Volatile
  private var userPaused = false

  private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
    when (focusChange) {
      AudioManager.AUDIOFOCUS_LOSS -> {
        pausedByTransientFocusLoss = false
        pauseInternal(fromFocusLoss = true)
      }
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
        if (_state.value.isReading && !_state.value.isPaused) {
          pausedByTransientFocusLoss = true
          pauseInternal(fromFocusLoss = true)
        }
      }
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
        if (_state.value.isReading && !_state.value.isPaused) {
          audioPlayer.setVolume(0.25f)
        }
      }
      AudioManager.AUDIOFOCUS_GAIN -> {
        audioPlayer.setVolume(1.0f)
        if (pausedByTransientFocusLoss && _state.value.isPaused) {
          pausedByTransientFocusLoss = false
          resume()
        }
      }
    }
  }

  private val becomingNoisyReceiver = object : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
      if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
        pausedByTransientFocusLoss = false
        if (_state.value.isReading && !_state.value.isPaused) {
          pause()
        }
      }
    }
  }

  fun startReading(documentId: String? = null, fromChunkIndex: Int? = null) {
    val session = resolveSession(documentId) ?: return
    if (session.chunks.isEmpty()) return

    val targetIndex = (fromChunkIndex ?: session.clampedChunkIndex).coerceIn(0, session.chunks.lastIndex)
    stopLoopOnly()
    userPaused = false
    pausedByTransientFocusLoss = false
    audioPlayer.setVolume(1.0f)

    if (!requestAudioFocus()) {
      _state.update {
        it.copy(errorMessage = "Không thể chiếm quyền phát âm thanh lúc này.")
      }
      return
    }
    registerNoisyReceiver()
    acquireWakeLock()

    val chapterTitle = session.chapterForChunk(targetIndex)?.title.orEmpty()
    _state.update {
      it.copy(
        activeDocumentId = session.id,
        activeTitle = session.title,
        activeChapterTitle = chapterTitle,
        activeChunkIndex = targetIndex,
        totalChunks = session.chunks.size,
        isReading = true,
        isPaused = false,
        isBufferingChunk = true,
        errorMessage = null,
        statusMessage = null,
      )
    }
    onServiceStateChanged(true)

    playbackLoopJob = scope.launch {
      try {
        runReadingLoop(session.id, targetIndex)
      } catch (_: CancellationException) {
        // Expected on stop/jump.
      } catch (t: Throwable) {
        _state.update {
          it.copy(
            isReading = false,
            isPaused = false,
            isBufferingChunk = false,
            errorMessage = t.message ?: "Lỗi phát đọc tài liệu.",
          )
        }
        onServiceStateChanged(false)
      } finally {
        cancelPrefetch()
        releaseWakeLock()
        if (!_state.value.isSessionActive) {
          unregisterNoisyReceiver()
          abandonAudioFocus()
        }
      }
    }
  }

  fun pause() {
    pausedByTransientFocusLoss = false
    pauseInternal(fromFocusLoss = false)
  }

  private fun pauseInternal(fromFocusLoss: Boolean) {
    if (!_state.value.isReading && !_state.value.isPaused) return
    userPaused = true
    audioPlayer.pause()
    _state.update {
      it.copy(
        isReading = false,
        isPaused = true,
        isBufferingChunk = false,
      )
    }
    if (!fromFocusLoss) {
      abandonAudioFocus()
    }
  }

  fun resume() {
    val snap = _state.value
    val docId = snap.activeDocumentId ?: documentSessionRepository.session.value?.id ?: return
    if (snap.isReading && !snap.isPaused) return

    if (!requestAudioFocus()) return
    registerNoisyReceiver()
    audioPlayer.setVolume(1.0f)
    userPaused = false
    pausedByTransientFocusLoss = false

    val loopActive = playbackLoopJob?.isActive == true
    if (loopActive) {
      _state.update {
        it.copy(
          isReading = true,
          isPaused = false,
          errorMessage = null,
        )
      }
      audioPlayer.resume()
      onServiceStateChanged(true)
    } else {
      startReading(docId, snap.activeChunkIndex)
    }
  }

  fun togglePlayPause() {
    val snap = _state.value
    when {
      snap.isReading && !snap.isPaused -> pause()
      snap.isPaused -> resume()
      else -> startReading(snap.activeDocumentId)
    }
  }

  fun stop() {
    userPaused = false
    pausedByTransientFocusLoss = false
    stopLoopOnly()
    cancelSleepTimer()
    audioPlayer.setVolume(1.0f)
    audioPlayer.stop()
    unregisterNoisyReceiver()
    abandonAudioFocus()
    releaseWakeLock()
    _state.update {
      it.copy(
        isReading = false,
        isPaused = false,
        isBufferingChunk = false,
        statusMessage = null,
      )
    }
    onServiceStateChanged(false)
  }

  fun jumpToChunk(chunkIndex: Int, autoPlay: Boolean? = null) {
    val docId = _state.value.activeDocumentId ?: documentSessionRepository.session.value?.id ?: return
    val session = resolveSession(docId) ?: return
    if (session.chunks.isEmpty()) return
    val clamped = chunkIndex.coerceIn(0, session.chunks.lastIndex)

    scope.launch {
      documentSessionRepository.updateChunkIndex(clamped, docId)
    }
    _state.update {
      it.copy(
        activeDocumentId = docId,
        activeTitle = session.title,
        activeChapterTitle = session.chapterForChunk(clamped)?.title.orEmpty(),
        activeChunkIndex = clamped,
        totalChunks = session.chunks.size,
      )
    }

    val shouldPlay = autoPlay ?: _state.value.isReading
    if (shouldPlay) {
      startReading(docId, clamped)
    } else if (_state.value.isPaused) {
      stopLoopOnly()
      audioPlayer.stop()
    }
  }

  fun nextChunk() {
    val docId = _state.value.activeDocumentId ?: documentSessionRepository.session.value?.id ?: return
    val session = resolveSession(docId) ?: return
    val next = (_state.value.activeChunkIndex + 1).coerceAtMost(session.chunks.lastIndex)
    if (next != _state.value.activeChunkIndex) {
      jumpToChunk(next)
    }
  }

  fun previousChunk() {
    val docId = _state.value.activeDocumentId ?: documentSessionRepository.session.value?.id ?: return
    val session = resolveSession(docId) ?: return
    val prev = (_state.value.activeChunkIndex - 1).coerceAtLeast(0)
    if (prev != _state.value.activeChunkIndex) {
      jumpToChunk(prev)
    }
  }

  /**
   * Called when user changes per-book voice or speech preset (D5).
   * Invalidates any prefetched chunk so the new voice/preset applies from the next chunk cleanly.
   */
  fun onBookVoiceOrPresetChanged(documentId: String) {
    if (_state.value.activeDocumentId == documentId) {
      cancelPrefetch()
    }
  }

  fun setSleepTimerMinutes(minutes: Int) {
    sleepTimerJob?.cancel()
    if (minutes <= 0) {
      _state.update { it.copy(sleepTimer = SleepTimerState()) }
      return
    }
    val totalSec = minutes.coerceAtMost(180) * 60
    _state.update {
      it.copy(
        sleepTimer = SleepTimerState(
          selectedMinutes = minutes,
          remainingSeconds = totalSec,
          stopAtEndOfChunk = false,
        ),
      )
    }
    sleepTimerJob = scope.launch {
      var remaining = totalSec
      while (remaining > 0 && isActive) {
        delay(1_000L)
        remaining--
        _state.update {
          it.copy(
            sleepTimer = it.sleepTimer.copy(remainingSeconds = remaining),
          )
        }
        // Smooth 8-second fade-out before pausing (D3).
        if (remaining in 1..FADE_OUT_SECONDS && _state.value.isReading) {
          val fraction = (remaining.toFloat() / FADE_OUT_SECONDS.toFloat()).coerceIn(0.08f, 1f)
          audioPlayer.setVolume(fraction)
        }
      }
      if (isActive && _state.value.sleepTimer.remainingSeconds == 0 && !_state.value.sleepTimer.stopAtEndOfChunk) {
        pause()
        audioPlayer.setVolume(1.0f)
        _state.update {
          it.copy(
            sleepTimer = SleepTimerState(),
            statusMessage = "Hẹn giờ ngủ đã kết thúc — đã tạm dừng đọc.",
          )
        }
      }
    }
  }

  fun setSleepTimerEndOfChunk() {
    sleepTimerJob?.cancel()
    audioPlayer.setVolume(1.0f)
    _state.update {
      it.copy(
        sleepTimer = SleepTimerState(
          selectedMinutes = 0,
          remainingSeconds = 0,
          stopAtEndOfChunk = true,
        ),
      )
    }
  }

  fun cancelSleepTimer() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    audioPlayer.setVolume(1.0f)
    _state.update { it.copy(sleepTimer = SleepTimerState()) }
  }

  fun clearTransientMessages() {
    _state.update { it.copy(errorMessage = null, statusMessage = null) }
  }

  private suspend fun runReadingLoop(documentId: String, startIndex: Int) {
    var index = startIndex
    var currentFile: File? = null

    while (scope.isActive) {
      // Wait cleanly while paused by user or transient focus loss.
      while (userPaused && scope.isActive) {
        delay(120L)
      }
      if (!scope.isActive) break

      val session = resolveSession(documentId) ?: break
      if (index !in session.chunks.indices) {
        documentSessionRepository.setDocumentFinished(documentId, true)
        _state.update {
          it.copy(
            isReading = false,
            isPaused = false,
            isBufferingChunk = false,
            statusMessage = "Đã đọc hết tài liệu.",
          )
        }
        onServiceStateChanged(false)
        break
      }

      documentSessionRepository.updateChunkIndex(index, documentId)
      val settings = settingsRepository.settings.first()
      val (voice, params) = resolveVoiceAndParams(session, settings)
      val chapterTitle = session.chapterForChunk(index)?.title.orEmpty()

      _state.update {
        it.copy(
          activeDocumentId = session.id,
          activeTitle = session.title,
          activeChapterTitle = chapterTitle,
          activeChunkIndex = index,
          totalChunks = session.chunks.size,
          effectiveSpeed = params.speed,
          isBufferingChunk = currentFile == null,
        )
      }

      val audioFile = currentFile ?: synthesizeChunkFile(
        text = session.chunks[index],
        voice = voice,
        params = params,
        settings = settings,
        chunkIndex = index,
      )
      currentFile = null

      if (audioFile == null || !audioFile.isFile) {
        throw IllegalStateException("Không tạo được âm thanh cho đoạn ${index + 1}.")
      }

      // Check thermal / low battery before prefetching next chunk.
      val cooldownMs = computeThermalCooldownMs()
      if (cooldownMs > 0L) {
        delay(cooldownMs)
      }

      // Launch gapless prefetch for the next chunk while current chunk plays.
      val nextIndex = index + 1
      val shouldStopAfterThis = _state.value.sleepTimer.stopAtEndOfChunk
      if (!shouldStopAfterThis && nextIndex in session.chunks.indices) {
        val nextKey = "${session.id}:$nextIndex:${session.voiceId}:${session.speechPresetId}"
        prefetchedChunkKey = nextKey
        currentPrefetchJob = scope.async {
          runCatching {
            val latestSession = resolveSession(documentId) ?: return@runCatching null
            val latestSettings = settingsRepository.settings.first()
            val (nextVoice, nextParams) = resolveVoiceAndParams(latestSession, latestSettings)
            synthesizeChunkFile(
              text = latestSession.chunks[nextIndex],
              voice = nextVoice,
              params = nextParams,
              settings = latestSettings,
              chunkIndex = nextIndex,
            )
          }.getOrNull()
        }
      } else {
        cancelPrefetch()
      }

      _state.update { it.copy(isBufferingChunk = false) }

      // Wait if user paused while buffering.
      while (userPaused && scope.isActive) {
        delay(120L)
      }

      val subtitle = if (chapterTitle.isNotBlank()) {
        "$chapterTitle · Đoạn ${index + 1}/${session.chunks.size}"
      } else {
        "Đoạn ${index + 1}/${session.chunks.size}"
      }

      val completed = audioPlayer.playFileAndWait(
        filePath = audioFile.absolutePath,
        title = session.title,
        subtitle = subtitle,
      )
      runCatching { audioFile.delete() }

      if (!completed) {
        // Playback stopped/interrupted externally; break loop cleanly.
        break
      }

      // If "Stop at end of current chunk" sleep timer was active, stop right here!
      if (_state.value.sleepTimer.stopAtEndOfChunk) {
        val nextSaved = (index + 1).coerceAtMost(session.chunks.lastIndex)
        documentSessionRepository.updateChunkIndex(nextSaved, documentId)
        cancelPrefetch()
        _state.update {
          it.copy(
            activeChunkIndex = nextSaved,
            isReading = false,
            isPaused = true,
            isBufferingChunk = false,
            sleepTimer = SleepTimerState(),
            statusMessage = "Đã dừng sau khi đọc xong đoạn hiện tại.",
          )
        }
        userPaused = true
        break
      }

      // Consume prefetched file if its key still matches the current voice/preset.
      val expectedNextKey = "${session.id}:$nextIndex:${session.voiceId}:${session.speechPresetId}"
      val prefetched = if (prefetchedChunkKey == expectedNextKey) {
        currentPrefetchJob?.await()
      } else {
        cancelPrefetch()
        null
      }
      currentPrefetchJob = null
      prefetchedChunkKey = null
      currentFile = prefetched
      index++
    }
  }

  private suspend fun synthesizeChunkFile(
    text: String,
    voice: VoiceProfile,
    params: TtsSynthesisParams,
    settings: UserSettings,
    chunkIndex: Int,
  ): File {
    val outFile = File(cacheDir, "reader_chunk_${chunkIndex}_${System.nanoTime()}.wav")
    if (voice.isOnline) {
      val providerType = if (voice.id.contains("gcloud")) {
        com.nexo.tts.core.model.OnlineProviderType.GOOGLE_CLOUD
      } else {
        com.nexo.tts.core.model.OnlineProviderType.OPENAI
      }
      val cfg = settings.onlineConfigs[providerType]
        ?: error("Chưa cấu hình khóa API cho dịch vụ online.")
      return onlineTtsRepository.synthesizeToAudioFile(
        text = text,
        voice = voice,
        speed = params.speed,
        config = cfg,
        outputFile = outFile,
      ).getOrThrow()
    }

    val model = ModelCatalog.findModel(voice.modelId)
      ?: error("Không tìm thấy mô hình cho giọng ${voice.name}.")
    val paths = modelRepository.resolvePaths(model.id)
      ?: error("Giọng ${voice.name} chưa được tải xuống. Hãy vào Cài đặt -> Giọng đọc & Model để tải.")

    val effectiveParams = params.copy(
      speakerId = voice.speakerId.coerceIn(0, model.maxSpeakerId),
      voicePresetKey = voice.presetKey ?: params.voicePresetKey,
      vieNeuDialect = voice.dialect ?: params.vieNeuDialect,
    )

    inferenceExecutor.synthesizeToWav(
      text = text,
      model = model,
      paths = paths,
      params = effectiveParams,
      backendPreference = settings.accelerationBackend,
      outputWavFile = outFile,
      streamToSpeaker = false,
      audioPlayer = null,
      pronunciationRules = settings.pronunciationRules,
    )
    return outFile
  }

  private fun resolveVoiceAndParams(
    session: DocumentSession,
    settings: UserSettings,
  ): Pair<VoiceProfile, TtsSynthesisParams> {
    val allVoices = ModelCatalog.allVoices() + modelRepository.listClonedVoices()
    val preset = session.speechPresetId?.let { pid ->
      settings.speechPresets.firstOrNull { it.id == pid && !it.isHidden }
    }
    val preferredVoiceId = session.voiceId ?: preset?.voiceId ?: settings.selectedVoiceId
    val chosenVoice = allVoices.firstOrNull { it.id == preferredVoiceId }
      ?: allVoices.firstOrNull { !it.isOnline && modelRepository.isModelInstalled(it.modelId) }
      ?: allVoices.first()

    val baseParams = settings.synthesisParams
    val effectiveParams = if (preset != null) {
      preset.applyTo(baseParams, chosenVoice.engine)
    } else {
      baseParams
    }
    return chosenVoice to effectiveParams
  }

  private fun resolveSession(documentId: String?): DocumentSession? {
    val docs = documentSessionRepository.documents.value
    if (documentId != null) {
      docs.firstOrNull { it.id == documentId }?.let { return it }
    }
    return documentSessionRepository.session.value ?: docs.firstOrNull()
  }

  private fun stopLoopOnly() {
    playbackLoopJob?.cancel()
    playbackLoopJob = null
    cancelPrefetch()
    inferenceExecutor.cancelCurrent()
  }

  private fun cancelPrefetch() {
    currentPrefetchJob?.cancel()
    currentPrefetchJob = null
    prefetchedChunkKey = null
  }

  private fun requestAudioFocus(): Boolean {
    val am = audioManager ?: return true
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build(),
        )
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener(audioFocusListener)
        .build()
      audioFocusRequest = req
      am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } else {
      @Suppress("DEPRECATION")
      am.requestAudioFocus(
        audioFocusListener,
        AudioManager.STREAM_MUSIC,
        AudioManager.AUDIOFOCUS_GAIN,
      ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
  }

  private fun abandonAudioFocus() {
    val am = audioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
      audioFocusRequest = null
    } else {
      @Suppress("DEPRECATION")
      am.abandonAudioFocus(audioFocusListener)
    }
  }

  private fun registerNoisyReceiver() {
    if (noisyReceiverRegistered) return
    runCatching {
      ContextCompat.registerReceiver(
        context,
        becomingNoisyReceiver,
        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      noisyReceiverRegistered = true
    }
  }

  private fun unregisterNoisyReceiver() {
    if (!noisyReceiverRegistered) return
    runCatching { context.unregisterReceiver(becomingNoisyReceiver) }
    noisyReceiverRegistered = false
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    runCatching {
      wakeLock = powerManager?.newWakeLock(
        PowerManager.PARTIAL_WAKE_LOCK,
        "NexoTTS:ReaderPlayback",
      )?.apply {
        setReferenceCounted(false)
        acquire(MAX_WAKELOCK_MS)
      }
    }
  }

  private fun releaseWakeLock() {
    runCatching {
      if (wakeLock?.isHeld == true) wakeLock?.release()
    }
    wakeLock = null
  }

  private fun computeThermalCooldownMs(): Long {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val thermal = runCatching { powerManager?.currentThermalStatus ?: 0 }.getOrDefault(0)
      if (thermal >= PowerManager.THERMAL_STATUS_SEVERE) return 800L
      if (thermal >= PowerManager.THERMAL_STATUS_MODERATE) return 250L
    }
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
    if (pct in 1..10) return 300L
    return 0L
  }

  companion object {
    private const val FADE_OUT_SECONDS = 8
    private const val MAX_WAKELOCK_MS = 15L * 60L * 1000L
  }
}
