package com.example

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nexo.tts.core.data.UserSettings
import com.nexo.tts.core.model.AppLanguage
import com.nexo.tts.core.model.UpdateCheckResult
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.NexoBrandWaveformMark
import com.nexo.tts.core.ui.components.NexoMiniPlayer
import com.nexo.tts.core.ui.components.NowPlayingScreen
import com.nexo.tts.core.ui.theme.NexoTtsTheme
import com.nexo.tts.feature.library.LibraryScreen
import com.nexo.tts.feature.library.LibraryViewModel
import com.nexo.tts.feature.models.ModelsScreen
import com.nexo.tts.feature.models.ModelsViewModel
import com.nexo.tts.feature.models.VoicePickerScreen
import com.nexo.tts.feature.settings.AboutScreen
import com.nexo.tts.feature.settings.OnlineConfigScreen
import com.nexo.tts.feature.settings.PronunciationDictionaryScreen
import com.nexo.tts.feature.settings.SettingsScreen
import com.nexo.tts.feature.settings.SettingsViewModel
import android.net.Uri
import androidx.compose.runtime.LaunchedEffect
import com.nexo.tts.feature.studio.DialogueScriptScreen
import com.nexo.tts.feature.studio.DocumentReaderScreen
import com.nexo.tts.feature.studio.StudioScreen
import com.nexo.tts.feature.studio.StudioViewModel
import com.nexo.tts.feature.studio.VoiceCloningScreen
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

@Serializable data object RouteStudio
@Serializable data object RouteLibrary
@Serializable data object RouteModels
@Serializable data object RouteSettings
@Serializable data object RouteVoicePicker
@Serializable data object RouteDocumentReader
@Serializable data object RouteVoiceCloning
@Serializable data object RouteDialogueScript
@Serializable data object RouteNowPlaying
@Serializable data object RouteOnlineConfig
@Serializable data object RoutePronunciationDict
@Serializable data object RouteAbout

class MainActivity : ComponentActivity() {
  private val incomingIntentFlow = MutableStateFlow<Intent?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
      }
    }
    intent?.let { dispatchExternalIntent(it) }
    val container = (application as NexoTtsApplication).container

    setContent {
      val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = UserSettings())

      val locale = remember(settings.language) {
        when (settings.language) {
          AppLanguage.VI -> Locale.forLanguageTag("vi")
          AppLanguage.EN -> Locale.forLanguageTag("en")
          AppLanguage.SYSTEM -> {
            val sys = Locale.getDefault()
            if (sys.language == "vi") sys else Locale.forLanguageTag("en")
          }
        }
      }

      val baseContext = LocalContext.current
      val localizedConfigContext = remember(baseContext, locale) {
        val cfg = Configuration(baseContext.resources.configuration)
        cfg.setLocale(locale)
        baseContext.createConfigurationContext(cfg)
      }
      val localizedContext = remember(baseContext, localizedConfigContext) {
        object : ContextWrapper(baseContext) {
          override fun getResources(): Resources = localizedConfigContext.resources
          override fun getAssets(): AssetManager = localizedConfigContext.assets
          override fun createConfigurationContext(overrideConfiguration: Configuration): Context =
            baseContext.createConfigurationContext(overrideConfiguration)
        }
      }

      CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfigContext.resources.configuration,
        LocalActivityResultRegistryOwner provides this@MainActivity,
        LocalLifecycleOwner provides this@MainActivity,
      ) {
        NexoTtsTheme(themeMode = settings.themeMode) {
          NexoTtsAppRoot(
            container = container,
            settings = settings,
            incomingIntents = incomingIntentFlow,
            onIntentConsumed = { incomingIntentFlow.value = null },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    dispatchExternalIntent(intent)
  }

  private fun dispatchExternalIntent(intent: Intent) {
    if (intent.action == Intent.ACTION_PROCESS_TEXT || intent.action == Intent.ACTION_SEND) {
      incomingIntentFlow.value = Intent(intent)
    }
  }
}

@Composable
private fun NexoTtsAppRoot(
  container: AppContainer,
  settings: UserSettings,
  incomingIntents: StateFlow<Intent?>,
  onIntentConsumed: () -> Unit,
) {
  val navController = rememberNavController()
  val backStack by navController.currentBackStackEntryAsState()
  val currentDest = backStack?.destination

  val appContext = LocalContext.current.applicationContext
  val factory = remember(container, appContext) {
    object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(StudioViewModel::class.java) -> StudioViewModel(
          settingsRepository = container.settingsRepository,
          modelRepository = container.modelRepository,
          libraryRepository = container.libraryRepository,
          documentTextExtractor = container.documentTextExtractor,
          documentSessionRepository = container.documentSessionRepository,
          onlineTtsRepository = container.onlineTtsRepository,
          inferenceExecutor = container.inferenceExecutor,
          audioPlayer = container.audioPlayer,
          cacheDir = container.cacheDir,
          onReaderPlaybackActiveChanged = { active ->
            val svcIntent = Intent(appContext, com.example.service.NexoPlaybackService::class.java)
            if (active) {
              runCatching { androidx.core.content.ContextCompat.startForegroundService(appContext, svcIntent) }
            } else {
              runCatching { appContext.stopService(svcIntent) }
            }
          },
          onSpeechGenerationCompleted = { voiceName, durationMs ->
            val lang = runCatching { container.settingsRepository.settings.first().language }
              .getOrDefault(AppLanguage.SYSTEM)
            container.completionNotifier.notifySpeechCompleted(voiceName, durationMs, lang)
          },
          onVoiceClonedCompleted = { voiceName ->
            val lang = runCatching { container.settingsRepository.settings.first().language }
              .getOrDefault(AppLanguage.SYSTEM)
            container.completionNotifier.notifyVoiceClonedCompleted(voiceName, lang)
          },
        ) as T
        modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(
          repository = container.libraryRepository,
          audioPlayer = container.audioPlayer,
        ) as T
        modelClass.isAssignableFrom(ModelsViewModel::class.java) -> ModelsViewModel(
          modelRepository = container.modelRepository,
          settingsRepository = container.settingsRepository,
        ) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
          settingsRepository = container.settingsRepository,
          onlineTtsRepository = container.onlineTtsRepository,
          updateRepository = container.updateRepository,
          inferenceExecutor = container.inferenceExecutor,
          appVersionInfo = container.appVersionInfo,
          onPreviewCompletionSound = { container.completionNotifier.previewChime() },
          modelRepository = container.modelRepository,
          audioPlayer = container.audioPlayer,
          cacheDir = container.cacheDir,
        ) as T
        else -> error("Unknown ViewModel: ${modelClass.name}")
      }
    }
  }

  val studioVm: StudioViewModel = viewModel(factory = factory)
  val libraryVm: LibraryViewModel = viewModel(factory = factory)
  val modelsVm: ModelsViewModel = viewModel(factory = factory)
  val settingsVm: SettingsViewModel = viewModel(factory = factory)
  val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()
  val studioState by studioVm.uiState.collectAsStateWithLifecycle()
  val pendingIntent by incomingIntents.collectAsStateWithLifecycle()

  LaunchedEffect(pendingIntent) {
    val ext = pendingIntent ?: return@LaunchedEffect
    when (ext.action) {
      Intent.ACTION_PROCESS_TEXT -> {
        val selected = ext.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty().trim()
        if (selected.isNotEmpty()) {
          studioVm.handleSharedText(selected, autoSpeak = true)
          navController.navigate(RouteStudio) {
            launchSingleTop = true
          }
        }
      }
      Intent.ACTION_SEND -> {
        @Suppress("DEPRECATION")
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          ext.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
          ext.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val sharedText = ext.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (streamUri != null) {
          studioVm.importDocumentFromUri(streamUri)
          navController.navigate(RouteDocumentReader) {
            launchSingleTop = true
          }
        } else if (sharedText.isNotEmpty()) {
          studioVm.handleSharedText(sharedText, autoSpeak = false)
          navController.navigate(RouteStudio) {
            launchSingleTop = true
          }
        }
      }
    }
    onIntentConsumed()
  }

  val hasUpdateBadge = settingsState.updateResult is UpdateCheckResult.UpdateAvailable
  val isStudio = currentDest?.hasRoute<RouteStudio>() == true || currentDest == null
  val isLibrary = currentDest?.hasRoute<RouteLibrary>() == true
  val isModels = currentDest?.hasRoute<RouteModels>() == true
  val isSettings = currentDest?.hasRoute<RouteSettings>() == true
  val showTopLevelNav = isStudio || isLibrary || isModels || isSettings

  val navigateTopLevel: (Any) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(RouteStudio) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    val navItemColors = NavigationBarItemDefaults.colors(
      selectedIconColor = MaterialTheme.colorScheme.primary,
      selectedTextColor = MaterialTheme.colorScheme.primary,
      indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val railItemColors = NavigationRailItemDefaults.colors(
      selectedIconColor = MaterialTheme.colorScheme.primary,
      selectedTextColor = MaterialTheme.colorScheme.primary,
      indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Scaffold(
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      containerColor = MaterialTheme.colorScheme.background,
      bottomBar = {
        if (showTopLevelNav && !useRail) {
          Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(
              visible = studioState.playback.currentFilePath != null,
              enter = slideInVertically { it } + fadeIn(),
              exit = slideOutVertically { it } + fadeOut(),
            ) {
              NexoMiniPlayer(
                playback = studioState.playback,
                onTogglePlayPause = studioVm::togglePlayPause,
                onDismissPlayer = { container.audioPlayer.dismiss() },
                onOpenFullPlayer = { navController.navigate(RouteNowPlaying) },
                onPrevious = { container.audioPlayer.playPrevious() },
                onNext = { container.audioPlayer.playNext() },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 0.dp,
            ) {
              NavigationBarItem(
                selected = isStudio,
                onClick = { navigateTopLevel(RouteStudio) },
                colors = navItemColors,
                icon = {
                  Icon(
                    imageVector = if (isStudio) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq,
                    contentDescription = null,
                  )
                },
                label = { Text(stringResource(R.string.nav_studio), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("nav_tab_studio"),
              )
              NavigationBarItem(
                selected = isLibrary,
                onClick = { navigateTopLevel(RouteLibrary) },
                colors = navItemColors,
                icon = {
                  Icon(
                    imageVector = if (isLibrary) Icons.Filled.Folder else Icons.Outlined.Folder,
                    contentDescription = null,
                  )
                },
                label = { Text(stringResource(R.string.nav_library), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("nav_tab_library"),
              )
              NavigationBarItem(
                selected = isModels,
                onClick = { navigateTopLevel(RouteModels) },
                colors = navItemColors,
                icon = {
                  Icon(
                    imageVector = if (isModels) Icons.Filled.Widgets else Icons.Outlined.Widgets,
                    contentDescription = null,
                  )
                },
                label = { Text(stringResource(R.string.nav_models), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("nav_tab_models"),
              )
              NavigationBarItem(
                selected = isSettings,
                onClick = { navigateTopLevel(RouteSettings) },
                colors = navItemColors,
                icon = {
                  BadgedBox(badge = { if (hasUpdateBadge) Badge() }) {
                    Icon(
                      imageVector = if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                      contentDescription = null,
                    )
                  }
                },
                label = { Text(stringResource(R.string.nav_settings), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("nav_tab_settings"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (showTopLevelNav && useRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            header = {
              Spacer(Modifier.height(10.dp))
              NexoBrandWaveformMark(size = 28.dp)
            },
          ) {
            Spacer(Modifier.height(8.dp))
            NavigationRailItem(
              selected = isStudio,
              onClick = { navigateTopLevel(RouteStudio) },
              colors = railItemColors,
              icon = { Icon(if (isStudio) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq, contentDescription = null) },
              label = { Text(stringResource(R.string.nav_studio)) },
              modifier = Modifier.testTag("nav_rail_studio"),
            )
            NavigationRailItem(
              selected = isLibrary,
              onClick = { navigateTopLevel(RouteLibrary) },
              colors = railItemColors,
              icon = { Icon(if (isLibrary) Icons.Filled.Folder else Icons.Outlined.Folder, contentDescription = null) },
              label = { Text(stringResource(R.string.nav_library)) },
              modifier = Modifier.testTag("nav_rail_library"),
            )
            NavigationRailItem(
              selected = isModels,
              onClick = { navigateTopLevel(RouteModels) },
              colors = railItemColors,
              icon = { Icon(if (isModels) Icons.Filled.Widgets else Icons.Outlined.Widgets, contentDescription = null) },
              label = { Text(stringResource(R.string.nav_models)) },
              modifier = Modifier.testTag("nav_rail_models"),
            )
            NavigationRailItem(
              selected = isSettings,
              onClick = { navigateTopLevel(RouteSettings) },
              colors = railItemColors,
              icon = {
                BadgedBox(badge = { if (hasUpdateBadge) Badge() }) {
                  Icon(if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings, contentDescription = null)
                }
              },
              label = { Text(stringResource(R.string.nav_settings)) },
              modifier = Modifier.testTag("nav_rail_settings"),
            )
          }
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxSize(),
        ) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
          ) {
            NavHost(
              navController = navController,
              startDestination = RouteStudio,
              modifier = Modifier.fillMaxSize(),
            ) {
              composable<RouteStudio> {
                StudioScreen(
                  viewModel = studioVm,
                  hasUpdateBadge = hasUpdateBadge,
                  hapticsEnabled = settings.hapticsEnabled,
                  onOpenSettings = { navigateTopLevel(RouteSettings) },
                  onOpenVoicePicker = { navController.navigate(RouteVoicePicker) },
                  onOpenModels = { navigateTopLevel(RouteModels) },
                  onOpenOnlineConfig = { navController.navigate(RouteOnlineConfig) },
                  onOpenPronunciationDict = { navController.navigate(RoutePronunciationDict) },
                  onOpenDocumentReader = { navController.navigate(RouteDocumentReader) },
                  onOpenVoiceCloning = { navController.navigate(RouteVoiceCloning) },
                  onOpenDialogueScript = { navController.navigate(RouteDialogueScript) },
                  onOpenNowPlaying = { navController.navigate(RouteNowPlaying) },
                )
              }
              composable<RouteLibrary> {
                LibraryScreen(
                  viewModel = libraryVm,
                  onGoToStudio = { navigateTopLevel(RouteStudio) },
                  onOpenFullPlayer = { navController.navigate(RouteNowPlaying) },
                )
              }
              composable<RouteModels> {
                ModelsScreen(
                  viewModel = modelsVm,
                  showBackButton = false,
                  onNavigateBack = {
                    studioVm.refreshCloningSamples()
                    navController.popBackStack()
                  },
                )
              }
              composable<RouteSettings> {
                SettingsScreen(
                  viewModel = settingsVm,
                  showBackButton = false,
                  onNavigateBack = { navController.popBackStack() },
                  onOpenModels = { navigateTopLevel(RouteModels) },
                  onOpenOnlineConfig = { navController.navigate(RouteOnlineConfig) },
                  onOpenPronunciationDict = { navController.navigate(RoutePronunciationDict) },
                  onOpenAbout = { navController.navigate(RouteAbout) },
                )
              }
              composable<RouteVoicePicker> {
                val onlineReady = settings.onlineConfigs.values.any { it.apiKey.isNotBlank() }
                val previewVi = stringResource(R.string.studio_preview_sample_vi)
                val previewEn = stringResource(R.string.studio_preview_sample_en)
                VoicePickerScreen(
                  voices = studioState.availableVoices,
                  selectedVoiceId = studioState.selectedVoice.id,
                  modelStates = studioState.modelStates,
                  onlineConfigured = onlineReady,
                  synthesisState = studioState.synthesisState,
                  playback = studioState.playback,
                  onSelectVoice = { voice ->
                    studioVm.onSelectOnlineMode(voice.isOnline)
                    studioVm.onSelectVoice(voice)
                  },
                  onToggleFavorite = studioVm::onToggleFavorite,
                  onPreviewVoice = { voice ->
                    studioVm.onSelectOnlineMode(voice.isOnline)
                    studioVm.onSelectVoice(voice)
                    studioVm.generateSpeech(if (voice.languageCode == "vi") previewVi else previewEn)
                  },
                  onTogglePreviewPlayPause = studioVm::togglePlayPause,
                  onOpenModels = { navigateTopLevel(RouteModels) },
                  onOpenOnlineConfig = { navController.navigate(RouteOnlineConfig) },
                  onDeleteClonedVoice = studioVm::deleteClonedVoice,
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<RouteDocumentReader> {
                DocumentReaderScreen(
                  viewModel = studioVm,
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<RouteVoiceCloning> {
                VoiceCloningScreen(
                  viewModel = studioVm,
                  onNavigateBack = {
                    studioVm.refreshCloningSamples()
                    navController.popBackStack()
                  },
                )
              }
              composable<RouteDialogueScript> {
                DialogueScriptScreen(
                  viewModel = studioVm,
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<RouteNowPlaying> {
                NowPlayingScreen(
                  playback = studioState.playback,
                  onTogglePlayPause = studioVm::togglePlayPause,
                  onSeekTo = studioVm::seekTo,
                  onDismissPlayer = { container.audioPlayer.dismiss() },
                  onNavigateBack = { navController.popBackStack() },
                  onPrevious = { container.audioPlayer.playPrevious() },
                  onNext = { container.audioPlayer.playNext() },
                  onChangeSpeed = { container.audioPlayer.setPlaybackSpeed(it) },
                )
              }
              composable<RouteOnlineConfig> {
                OnlineConfigScreen(
                  viewModel = settingsVm,
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<RoutePronunciationDict> {
                PronunciationDictionaryScreen(
                  viewModel = settingsVm,
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<RouteAbout> {
                AboutScreen(
                  appVersion = container.appVersionInfo,
                  onNavigateBack = { navController.popBackStack() },
                )
              }
            }
          }

          if (showTopLevelNav && useRail && studioState.playback.currentFilePath != null) {
            NexoMiniPlayer(
              playback = studioState.playback,
              onTogglePlayPause = studioVm::togglePlayPause,
              onDismissPlayer = { container.audioPlayer.dismiss() },
              onOpenFullPlayer = { navController.navigate(RouteNowPlaying) },
              onPrevious = { container.audioPlayer.playPrevious() },
              onNext = { container.audioPlayer.playNext() },
              modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            )
          }
        }
      }
    }
  }
}
