package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.work.Configuration
import com.example.service.NexoPlaybackService
import com.example.service.SynthesisCompletionNotifier
import com.example.service.SynthesisQueueService
import com.nexo.tts.core.data.DocumentSessionRepository
import com.nexo.tts.core.data.DocumentTextExtractor
import com.nexo.tts.core.data.LibraryRepository
import com.nexo.tts.core.data.ModelCatalog
import com.nexo.tts.core.data.ModelRepository
import com.nexo.tts.core.data.OnlineTtsRepository
import com.nexo.tts.core.data.QueueJobExecutionResult
import com.nexo.tts.core.data.ReaderPlaybackController
import com.nexo.tts.core.data.SettingsRepository
import com.nexo.tts.core.data.SynthesisJobRunner
import com.nexo.tts.core.data.SynthesisQueueManager
import com.nexo.tts.core.data.UpdateRepository
import com.nexo.tts.core.model.AppVersionInfo
import com.nexo.tts.core.model.AudioLibraryItem
import com.nexo.tts.core.model.OnlineProviderType
import com.nexo.tts.core.model.ReleaseChannel
import com.nexo.tts.core.model.SrtFormatter
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.NativeInferenceExecutor
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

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

  val readerPlaybackController = ReaderPlaybackController(
    context = appContext,
    documentSessionRepository = documentSessionRepository,
    settingsRepository = settingsRepository,
    modelRepository = modelRepository,
    onlineTtsRepository = onlineTtsRepository,
    inferenceExecutor = inferenceExecutor,
    audioPlayer = audioPlayer,
    cacheDir = cacheDir,
    onServiceStateChanged = { running ->
      NexoPlaybackService.syncService(appContext, running)
    },
  )

  val synthesisQueueManager = SynthesisQueueManager(
    storeFile = File(appContext.filesDir, "synthesis_queue.json"),
    runner = SynthesisJobRunner { job, onProgress ->
      val settings = settingsRepository.settings.first()
      val itemId = UUID.randomUUID().toString().take(8)
      val outWav = libraryRepository.allocateOutputFile(itemId)
      val cleanTitle = job.title.trim().ifBlank { job.text.trim().take(48) }

      if (job.isOnline) {
        val voice = ModelCatalog.allVoices().firstOrNull { it.id == job.voiceId }
          ?: error("Không tìm thấy giọng online.")
        val provider = if (voice.id.contains("gcloud")) OnlineProviderType.GOOGLE_CLOUD else OnlineProviderType.OPENAI
        val cfg = settings.onlineConfigs[provider] ?: error("Chưa cấu hình khóa API dịch vụ online.")
        onProgress(0, 1)
        onlineTtsRepository.synthesizeToAudioFile(
          text = job.text,
          voice = voice,
          speed = job.params.speed,
          config = cfg,
          outputFile = outWav,
        ).getOrThrow()
        onProgress(1, 1)
        val item = AudioLibraryItem(
          id = itemId,
          title = cleanTitle,
          filePath = outWav.absolutePath,
          durationMs = 0L,
          sizeBytes = outWav.length(),
          createdAtEpochMs = System.currentTimeMillis(),
          voiceName = job.voiceName,
          languageLabel = job.languageLabel,
          isOnline = true,
          engine = job.engine,
        )
        libraryRepository.addItem(item)
        QueueJobExecutionResult(libraryItemId = itemId, durationMs = 0L)
      } else {
        val model = ModelCatalog.findModel(job.modelId)
          ?: error("Không tìm thấy mô hình ${job.modelId}.")
        val paths = modelRepository.resolvePaths(model.id)
          ?: error("Mô hình ${model.name} chưa được tải xuống.")
        val output = inferenceExecutor.synthesizeToWav(
          text = job.text,
          model = model,
          paths = paths,
          params = job.params,
          backendPreference = settings.accelerationBackend,
          outputWavFile = outWav,
          streamToSpeaker = false,
          audioPlayer = null,
          pronunciationRules = settings.pronunciationRules,
          onProgress = { progress ->
            onProgress(progress.completedChunks, progress.totalChunks)
          },
        )
        val srtPath = if (output.subtitleCues.isNotEmpty()) {
          val srtFile = libraryRepository.allocateSrtFile(itemId)
          srtFile.writeText(SrtFormatter.format(output.subtitleCues), Charsets.UTF_8)
          srtFile.absolutePath
        } else {
          null
        }
        val item = AudioLibraryItem(
          id = itemId,
          title = cleanTitle,
          filePath = outWav.absolutePath,
          durationMs = output.durationMs,
          sizeBytes = outWav.length(),
          createdAtEpochMs = System.currentTimeMillis(),
          voiceName = job.voiceName,
          languageLabel = job.languageLabel,
          isOnline = false,
          engine = job.engine,
          tokensUsed = output.tokensProcessed,
          srtFilePath = srtPath,
        )
        libraryRepository.addItem(item)
        QueueJobExecutionResult(libraryItemId = itemId, durationMs = output.durationMs)
      }
    },
    isChargingCheck = {
      val statusIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
      val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
      status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    },
    shouldRequireCharging = {
      runBlocking { settingsRepository.settings.first().queueOnlyWhileCharging }
    },
    onCancelCurrentInference = { inferenceExecutor.cancelCurrent() },
    onQueueActiveChanged = { active ->
      SynthesisQueueService.syncService(appContext, active)
    },
  )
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
      val queueChannel = NotificationChannel(
        QUEUE_NOTIFICATION_CHANNEL_ID,
        getString(com.nexo.tts.core.ui.R.string.queue_channel_name),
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
      manager?.createNotificationChannel(queueChannel)
      manager?.createNotificationChannel(completionChannel)
    }
  }

  companion object {
    const val NOTIFICATION_CHANNEL_ID = "nexotts_playback_channel"
    const val QUEUE_NOTIFICATION_CHANNEL_ID = "nexotts_queue_channel"
    const val COMPLETION_NOTIFICATION_CHANNEL_ID = "nexotts_completion_channel"
  }
}
