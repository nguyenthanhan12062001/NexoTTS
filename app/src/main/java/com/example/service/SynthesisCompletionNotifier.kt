package com.example.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.NexoTtsApplication
import com.nexo.tts.core.model.AppLanguage
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.ui.R
import java.util.Locale

class SynthesisCompletionNotifier(
  context: Context,
  private val audioPlayer: AudioStreamPlayer,
) {
  private val appContext = context.applicationContext

  fun previewChime() {
    audioPlayer.playChimeAsync(appContext, R.raw.nexo_completion_chime)
  }

  suspend fun notifySpeechCompleted(
    voiceName: String,
    durationMs: Long,
    language: AppLanguage,
  ) {
    val resContext = localizedContext(language)
    val body = if (durationMs > 0L) {
      resContext.getString(
        R.string.completion_notification_body_duration,
        voiceName,
        formatDuration(durationMs),
      )
    } else {
      resContext.getString(R.string.completion_notification_body_ready, voiceName)
    }
    postSystemNotification(
      notificationId = SPEECH_NOTIFICATION_ID,
      title = resContext.getString(R.string.completion_notification_title),
      body = body,
    )
    audioPlayer.playChimeAndWait(appContext, R.raw.nexo_completion_chime)
  }

  suspend fun notifyVoiceClonedCompleted(
    voiceName: String,
    language: AppLanguage,
  ) {
    val resContext = localizedContext(language)
    postSystemNotification(
      notificationId = CLONE_NOTIFICATION_ID,
      title = resContext.getString(R.string.completion_clone_notification_title),
      body = resContext.getString(R.string.completion_clone_notification_body, voiceName),
    )
    audioPlayer.playChimeAndWait(appContext, R.raw.nexo_completion_chime)
  }

  private fun postSystemNotification(
    notificationId: Int,
    title: String,
    body: String,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    val launchIntent = Intent(appContext, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentIntent = PendingIntent.getActivity(
      appContext,
      notificationId,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(
      appContext,
      NexoTtsApplication.COMPLETION_NOTIFICATION_CHANNEL_ID,
    )
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setContentTitle(title)
      .setContentText(body)
      .setContentIntent(contentIntent)
      .setAutoCancel(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_STATUS)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .build()

    runCatching {
      NotificationManagerCompat.from(appContext).notify(notificationId, notification)
    }
  }

  private fun localizedContext(language: AppLanguage): Context {
    val locale = when (language) {
      AppLanguage.VI -> Locale.forLanguageTag("vi")
      AppLanguage.EN -> Locale.forLanguageTag("en")
      AppLanguage.SYSTEM -> {
        val sys = Locale.getDefault()
        if (sys.language == "vi") sys else Locale.forLanguageTag("en")
      }
    }
    val cfg = Configuration(appContext.resources.configuration)
    cfg.setLocale(locale)
    return appContext.createConfigurationContext(cfg)
  }

  private fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
  }

  companion object {
    private const val SPEECH_NOTIFICATION_ID = 4103
    private const val CLONE_NOTIFICATION_ID = 4104
  }
}
