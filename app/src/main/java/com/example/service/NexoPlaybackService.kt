package com.example.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.NexoTtsApplication
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.nexo.tts.core.data.ReaderPlaybackController
import com.nexo.tts.core.data.ReaderPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Media3 MediaSessionService bridging ReaderPlaybackController to system MediaStyle notifications,
 * lockscreen transport controls, and Bluetooth headset buttons (D3).
 */
@OptIn(UnstableApi::class)
class NexoPlaybackService : MediaSessionService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var mediaSession: MediaSession? = null
  private var bridgePlayer: ReaderMediaBridgePlayer? = null

  override fun onCreate() {
    super.onCreate()
    val container = (application as NexoTtsApplication).container
    val controller = container.readerPlaybackController

    val player = ReaderMediaBridgePlayer(Looper.getMainLooper(), controller)
    bridgePlayer = player

    val launchIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val sessionActivity = PendingIntent.getActivity(
      this,
      1001,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    mediaSession = MediaSession.Builder(this, player)
      .setId("nexotts_reader_session")
      .setSessionActivity(sessionActivity)
      .build()

    serviceScope.launch {
      controller.state.collectLatest { st ->
        player.updateFromControllerState(st)
      }
    }
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onTaskRemoved(rootIntent: Intent?) {
    val controller = (application as NexoTtsApplication).container.readerPlaybackController
    if (!controller.state.value.isReading) {
      stopSelf()
    }
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    serviceScope.cancel()
    mediaSession?.run {
      player.release()
      release()
    }
    mediaSession = null
    bridgePlayer = null
    super.onDestroy()
  }

  companion object {
    fun syncService(context: Context, shouldRun: Boolean) {
      val intent = Intent(context, NexoPlaybackService::class.java)
      if (shouldRun) {
        runCatching { ContextCompat.startForegroundService(context, intent) }
      } else {
        runCatching { context.stopService(intent) }
      }
    }
  }
}

@OptIn(UnstableApi::class)
private class ReaderMediaBridgePlayer(
  looper: Looper,
  private val controller: ReaderPlaybackController,
) : SimpleBasePlayer(looper) {
  private val mainHandler = Handler(looper)
  private var latestState: ReaderPlaybackState = controller.state.value

  fun updateFromControllerState(state: ReaderPlaybackState) {
    latestState = state
    if (Looper.myLooper() == mainHandler.looper) {
      invalidateState()
    } else {
      mainHandler.post { invalidateState() }
    }
  }

  override fun getState(): State {
    val snap = latestState
    val commands = Player.Commands.Builder()
      .addAll(
        Player.COMMAND_PLAY_PAUSE,
        Player.COMMAND_STOP,
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
        Player.COMMAND_GET_METADATA,
      )
      .build()

    val playbackState = when {
      snap.isBufferingChunk -> Player.STATE_BUFFERING
      snap.isSessionActive -> Player.STATE_READY
      else -> Player.STATE_IDLE
    }

    val timerSuffix = when {
      snap.sleepTimer.stopAtEndOfChunk -> " · Dừng hết đoạn"
      snap.sleepTimer.remainingSeconds > 0 -> {
        val m = snap.sleepTimer.remainingSeconds / 60
        val s = snap.sleepTimer.remainingSeconds % 60
        " · ⏱ %02d:%02d".format(m, s)
      }
      else -> ""
    }

    val subtitle = buildString {
      if (snap.activeChapterTitle.isNotBlank()) {
        append(snap.activeChapterTitle)
        append(" · ")
      }
      if (snap.totalChunks > 0) {
        append("${snap.activeChunkIndex + 1}/${snap.totalChunks}")
      }
      append(timerSuffix)
    }

    val metadata = MediaMetadata.Builder()
      .setTitle(snap.activeTitle.ifBlank { "NexoTTS" })
      .setArtist(subtitle.ifBlank { "Đọc tài liệu" })
      .build()

    val itemData = MediaItemData.Builder("reader_${snap.activeDocumentId ?: "idle"}")
      .setMediaItem(
        MediaItem.Builder()
          .setMediaId("reader_${snap.activeDocumentId ?: "idle"}")
          .setMediaMetadata(metadata)
          .build(),
      )
      .setMediaMetadata(metadata)
      .build()

    return State.Builder()
      .setAvailableCommands(commands)
      .setPlayWhenReady(snap.isReading && !snap.isPaused, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
      .setPlaybackState(playbackState)
      .setPlaylist(listOf(itemData))
      .setCurrentMediaItemIndex(0)
      .build()
  }

  override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
    if (playWhenReady) {
      controller.resume()
    } else {
      controller.pause()
    }
    return Futures.immediateVoidFuture()
  }

  override fun handleSeek(
    mediaItemIndex: Int,
    positionMs: Long,
    seekCommand: Int,
  ): ListenableFuture<*> {
    when (seekCommand) {
      Player.COMMAND_SEEK_TO_NEXT,
      Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
      -> controller.nextChunk()
      Player.COMMAND_SEEK_TO_PREVIOUS,
      Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
      -> controller.previousChunk()
    }
    return Futures.immediateVoidFuture()
  }

  override fun handleStop(): ListenableFuture<*> {
    controller.stop()
    return Futures.immediateVoidFuture()
  }
}
