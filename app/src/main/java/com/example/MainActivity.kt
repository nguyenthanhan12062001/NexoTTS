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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.nexo.tts.core.ui.theme.NexoTtsTheme
import com.nexo.tts.feature.library.LibraryScreen
import com.nexo.tts.feature.library.LibraryViewModel
import com.nexo.tts.feature.models.ModelsScreen
import com.nexo.tts.feature.models.ModelsViewModel
import com.nexo.tts.feature.models.VoicePickerBottomSheet
import com.nexo.tts.feature.settings.OnlineConfigScreen
import com.nexo.tts.feature.settings.PronunciationDictionaryScreen
import com.nexo.tts.feature.settings.SettingsScreen
import com.nexo.tts.feature.settings.SettingsViewModel
import com.nexo.tts.feature.studio.StudioScreen
import com.nexo.tts.feature.studio.StudioViewModel
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

@Serializable data object RouteStudio
@Serializable data object RouteLibrary
@Serializable data object RouteModels
@Serializable data object RouteOnlineConfig
@Serializable data object RouteSettings
@Serializable data object RoutePronunciationDict

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
      }
    }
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
          NexoTtsAppRoot(container = container, settings = settings)
        }
      }
    }
  }
}

@Composable
private fun NexoTtsAppRoot(
  container: AppContainer,
  settings: UserSettings,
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

  var showVoicePicker by remember { mutableStateOf(false) }

  val isStudio = currentDest?.hasRoute<RouteStudio>() == true
  val isLibrary = currentDest?.hasRoute<RouteLibrary>() == true
  val showTopLevelNav = isStudio || isLibrary || currentDest == null

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (showTopLevelNav && !useRail) {
          NavigationBar {
            NavigationBarItem(
              selected = isStudio || currentDest == null,
              onClick = {
                navController.navigate(RouteStudio) {
                  popUpTo(RouteStudio) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              },
              icon = { Icon(if (isStudio) Icons.Filled.Home else Icons.Outlined.Home, contentDescription = null) },
              label = { Text(stringResource(R.string.nav_studio)) },
            )
            NavigationBarItem(
              selected = isLibrary,
              onClick = {
                navController.navigate(RouteLibrary) {
                  popUpTo(RouteStudio) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              },
              icon = { Icon(if (isLibrary) Icons.Filled.Folder else Icons.Outlined.Folder, contentDescription = null) },
              label = { Text(stringResource(R.string.nav_library)) },
            )
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (showTopLevelNav && useRail) {
          NavigationRail {
            NavigationRailItem(
              selected = isStudio || currentDest == null,
              onClick = {
                navController.navigate(RouteStudio) {
                  popUpTo(RouteStudio) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              },
              icon = { Icon(if (isStudio) Icons.Filled.Home else Icons.Outlined.Home, contentDescription = null) },
              label = { Text(stringResource(R.string.nav_studio)) },
            )
            NavigationRailItem(
              selected = isLibrary,
              onClick = {
                navController.navigate(RouteLibrary) {
                  popUpTo(RouteStudio) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              },
              icon = { Icon(if (isLibrary) Icons.Filled.Folder else Icons.Outlined.Folder, contentDescription = null) },
              label = { Text(stringResource(R.string.nav_library)) },
            )
          }
        }

        Box(
          modifier = Modifier.weight(1f).fillMaxSize(),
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
                hasUpdateBadge = settingsState.updateResult is UpdateCheckResult.UpdateAvailable,
                hapticsEnabled = settings.hapticsEnabled,
                onOpenSettings = { navController.navigate(RouteSettings) },
                onOpenVoicePicker = { showVoicePicker = true },
                onOpenModels = { navController.navigate(RouteModels) },
                onOpenOnlineConfig = { navController.navigate(RouteOnlineConfig) },
                onOpenPronunciationDict = { navController.navigate(RoutePronunciationDict) },
              )
            }
            composable<RouteLibrary> {
              LibraryScreen(
                viewModel = libraryVm,
                onGoToStudio = {
                  navController.navigate(RouteStudio) {
                    popUpTo(RouteStudio) { inclusive = true }
                  }
                },
              )
            }
            composable<RouteModels> {
              ModelsScreen(
                viewModel = modelsVm,
                onNavigateBack = {
                  studioVm.refreshCloningSamples()
                  navController.popBackStack()
                },
              )
            }
            composable<RouteOnlineConfig> {
              OnlineConfigScreen(
                viewModel = settingsVm,
                onNavigateBack = { navController.popBackStack() },
              )
            }
            composable<RouteSettings> {
              SettingsScreen(
                viewModel = settingsVm,
                onNavigateBack = { navController.popBackStack() },
                onOpenModels = { navController.navigate(RouteModels) },
                onOpenOnlineConfig = { navController.navigate(RouteOnlineConfig) },
                onOpenPronunciationDict = { navController.navigate(RoutePronunciationDict) },
              )
            }
            composable<RoutePronunciationDict> {
              PronunciationDictionaryScreen(
                viewModel = settingsVm,
                onNavigateBack = { navController.popBackStack() },
              )
            }
          }
        }
      }
    }
  }

  if (showVoicePicker) {
    val onlineReady = settings.onlineConfigs.values.any { it.apiKey.isNotBlank() }
    val previewVi = stringResource(R.string.studio_preview_sample_vi)
    val previewEn = stringResource(R.string.studio_preview_sample_en)

    VoicePickerBottomSheet(
      voices = studioState.availableVoices,
      selectedVoiceId = studioState.selectedVoice.id,
      modelStates = studioState.modelStates,
      onlineConfigured = onlineReady,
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
      onOpenModels = { navController.navigate(RouteModels) },
      onOpenOnlineConfig = { navController.navigate(RouteOnlineConfig) },
      onDismiss = { showVoicePicker = false },
      onDeleteClonedVoice = studioVm::deleteClonedVoice,
    )
  }
}
