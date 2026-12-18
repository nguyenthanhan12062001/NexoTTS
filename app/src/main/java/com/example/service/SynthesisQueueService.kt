package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.NexoTtsApplication
import com.nexo.tts.core.model.SynthesisJob
import com.nexo.tts.core.model.SynthesisJobStatus
import com.nexo.tts.core.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground Service (dataSync) for background TTS synthesis queue (T1).
 * - Shows a single live progress notification with a Cancel action.
 * - Handles Android 15+ `onTimeout` cleanly by pausing remaining jobs and stopping self.
 * - Posts one clean summary notification when a batch completes.
 */
class SynthesisQueueService : Service() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var lastSummaryTimestamp = 0L

  override fun onCreate() {
    super.onCreate()
    val container = (application as NexoTtsApplication).container
    val queueManager = container.synthesisQueueManager

    scope.launch {
      queueManager.jobs.collectLatest { jobs ->
        val running = jobs.firstOrNull { it.status == SynthesisJobStatus.RUNNING }
        val queuedCount = jobs.count { it.status == SynthesisJobStatus.QUEUED }
        if (running != null || queuedCount > 0) {
          val notification = buildProgressNotification(running, queuedCount)
          val nm = getSystemService(NotificationManager::class.java)
          nm?.notify(PROGRESS_NOTIFICATION_ID, notification)
        } else {
          stopForegroundCompat()
          stopSelf()
        }
      }
    }

    scope.launch {
      queueManager.lastBatchSummary.collectLatest { summary ->
        if (summary != null && summary.timestampMs > lastSummaryTimestamp) {
          lastSummaryTimestamp = summary.timestampMs
          postSummaryNotification(summary.completedCount, summary.failedCount)
        }
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val container = (application as NexoTtsApplication).container
    if (intent?.action == ACTION_CANCEL_ALL) {
      scope.launch {
        container.synthesisQueueManager.cancelAllActive()
        stopForegroundCompat()
        stopSelf()
      }
      return START_NOT_STICKY
    }

    val jobs = container.synthesisQueueManager.jobs.value
    val running = jobs.firstOrNull { it.status == SynthesisJobStatus.RUNNING }
    val queuedCount = jobs.count { it.status == SynthesisJobStatus.QUEUED }
    val notification = buildProgressNotification(running, queuedCount)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        PROGRESS_NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      startForeground(PROGRESS_NOTIFICATION_ID, notification)
    }
    container.synthesisQueueManager.ensureWorkerRunning()
    return START_NOT_STICKY
  }

  override fun onTimeout(startId: Int, fgsType: Int) {
    val container = (application as NexoTtsApplication).container
    scope.launch {
      container.synthesisQueueManager.pauseActiveForTimeout(
        getString(R.string.queue_paused_timeout),
      )
      stopForegroundCompat()
      stopSelf()
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  private fun buildProgressNotification(running: SynthesisJob?, queuedCount: Int): Notification {
    val openIntent = PendingIntent.getActivity(
      this,
      2001,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val cancelIntent = PendingIntent.getService(
      this,
      2002,
      Intent(this, SynthesisQueueService::class.java).apply { action = ACTION_CANCEL_ALL },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val title = running?.title?.ifBlank { getString(R.string.queue_notification_title) }
      ?: getString(R.string.queue_notification_title)
    val contentText = when {
      running != null && running.progressTotal > 0 ->
        getString(
          R.string.queue_notification_progress,
          running.progressCompleted,
          running.progressTotal,
          queuedCount,
        )
      running != null -> getString(R.string.queue_notification_preparing, queuedCount)
      else -> getString(R.string.queue_notification_preparing, queuedCount)
    }

    val builder = NotificationCompat.Builder(this, NexoTtsApplication.QUEUE_NOTIFICATION_CHANNEL_ID)
      .setContentTitle(title)
      .setContentText(contentText)
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .addAction(0, getString(R.string.action_cancel), cancelIntent)

    if (running != null && running.progressTotal > 0) {
      builder.setProgress(running.progressTotal, running.progressCompleted.coerceAtMost(running.progressTotal), false)
    } else {
      builder.setProgress(0, 0, true)
    }

    return builder.build()
  }

  private fun postSummaryNotification(doneCount: Int, failedCount: Int) {
    val openIntent = PendingIntent.getActivity(
      this,
      2003,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val body = if (failedCount > 0) {
      getString(R.string.queue_summary_with_failures, doneCount, failedCount)
    } else {
      getString(R.string.queue_summary_success, doneCount)
    }
    val notif = NotificationCompat.Builder(this, NexoTtsApplication.COMPLETION_NOTIFICATION_CHANNEL_ID)
      .setContentTitle(getString(R.string.queue_summary_title))
      .setContentText(body)
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setAutoCancel(true)
      .setContentIntent(openIntent)
      .build()
    runCatching {
      getSystemService(NotificationManager::class.java)?.notify(SUMMARY_NOTIFICATION_ID, notif)
    }
  }

  private fun stopForegroundCompat() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      stopForeground(STOP_FOREGROUND_REMOVE)
    } else {
      @Suppress("DEPRECATION")
      stopForeground(true)
    }
  }

  companion object {
    private const val PROGRESS_NOTIFICATION_ID = 4201
    private const val SUMMARY_NOTIFICATION_ID = 4202
    private const val ACTION_CANCEL_ALL = "com.nexo.tts.action.CANCEL_SYNTHESIS_QUEUE"

    fun syncService(context: Context, active: Boolean) {
      val intent = Intent(context, SynthesisQueueService::class.java)
      if (active) {
        runCatching { ContextCompat.startForegroundService(context, intent) }
      } else {
        runCatching { context.stopService(intent) }
      }
    }
  }
}
