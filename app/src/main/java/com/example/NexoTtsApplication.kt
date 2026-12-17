package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.work.Configuration
import com.nexo.tts.core.data.DocumentSessionRepository
import com.nexo.tts.core.data.DocumentTextExtractor
import com.nexo.tts.core.data.LibraryRepository
import com.nexo.tts.core.data.ModelRepository
import com.nexo.tts.core.data.OnlineTtsRepository
import com.nexo.tts.core.data.SettingsRepository
import com.nexo.tts.core.data.UpdateRepository
import com.nexo.tts.core.model.AppVersionInfo
import com.nexo.tts.core.model.ReleaseChannel
import com.example.service.SynthesisCompletionNotifier
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.NativeInferenceExecutor
import java.io.File

class AppContainer(context: Context) {
  private val appContext = context.applicationContext
  val cacheDir: File = appContext.cacheDir

  val appVersionInfo: AppVersionInfo = AppVersionInfo(
    versionName = BuildConfig.VERSION_NAME,
    versionCode = BuildConfig.VERSION_CODE,
    channel = if (BuildConfig.APP_CHANNEL.equals("beta", ignoreCase = true)) {
      ReleaseChannel.BETA
    } else {
      ReleaseChannel.STABLE
    },
    minimumSupportedVersionCode = BuildConfig.MIN_SUPPORTED_VERSION_CODE,
    repositoryUrl = BuildConfig.GITHUB_REPO_URL,
  )

  val settingsRepository = SettingsRepository(
    context = appContext,
    defaultRepoUrl = appVersionInfo.repositoryUrl,
    defaultChannel = appVersionInfo.channel,
  )
  val modelRepository = ModelRepository(appContext)
  val libraryRepository = LibraryRepository(appContext)
  val documentTextExtractor = DocumentTextExtractor(appContext)
  val documentSessionRepository = DocumentSessionRepository(appContext)
  val onlineTtsRepository = OnlineTtsRepository()
  val updateRepository = UpdateRepository()
  val inferenceExecutor = NativeInferenceExecutor(appContext)
  val audioPlayer = AudioStreamPlayer()
  val completionNotifier = SynthesisCompletionNotifier(appContext, audioPlayer)
}

class NexoTtsApplication : Application(), Configuration.Provider {
  val container: AppContainer by lazy { AppContainer(this) }

  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().build()

  override fun onCreate() {
    super.onCreate()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java)
      val playbackChannel = NotificationChannel(
        NOTIFICATION_CHANNEL_ID,
        getString(com.nexo.tts.core.ui.R.string.fgs_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      )
      val completionChannel = NotificationChannel(
        COMPLETION_NOTIFICATION_CHANNEL_ID,
        getString(com.nexo.tts.core.ui.R.string.completion_channel_name),
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        setSound(null, null)
        enableVibration(false)
      }
      manager?.createNotificationChannel(playbackChannel)
      manager?.createNotificationChannel(completionChannel)
    }
  }

  companion object {
    const val NOTIFICATION_CHANNEL_ID = "nexotts_playback_channel"
    const val COMPLETION_NOTIFICATION_CHANNEL_ID = "nexotts_completion_channel"
  }
}
