package com.nexo.tts.feature.studio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexo.tts.core.data.LibraryRepository
import com.nexo.tts.core.data.ModelCatalog
import com.nexo.tts.core.data.ModelInstallState
import com.nexo.tts.core.data.ModelRepository
import com.nexo.tts.core.data.OnlineTtsRepository
import com.nexo.tts.core.data.SettingsRepository
import com.nexo.tts.core.data.UserSettings
import com.nexo.tts.core.model.AudioLibraryItem
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.OnlineProviderType
import com.nexo.tts.core.model.SynthesisState
import com.nexo.tts.core.model.TokenEstimate
import com.nexo.tts.core.model.TokenEstimator
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.model.VoiceProfile
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.NativeInferenceExecutor
import com.nexo.tts.core.nativetts.PlaybackUiState
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StudioUiState(
  val text: String = "",
  val tokenEstimate: TokenEstimate = TokenEstimator.estimate("", EngineType.PIPER),
  val isOnlineMode: Boolean = false,
  val selectedVoice: VoiceProfile = ModelCatalog.allVoices().first(),
  val params: TtsSynthesisParams = TtsSynthesisParams(),
  val synthesisState: SynthesisState = SynthesisState.Ready,
  val playback: PlaybackUiState = PlaybackUiState(),
  val availableVoices: List<VoiceProfile> = ModelCatalog.allVoices(),
  val clonedVoices: List<VoiceProfile> = emptyList(),
  val maxSpeakerId: Int = 0,
  val modelStates: Map<String, ModelInstallState> = emptyMap(),
  val favoriteVoiceIds: Set<String> = emptySet(),
  val cloningSamples: List<File> = emptyList(),
  val isEnrollingVoice: Boolean = false,
  val lastGeneratedSavedToLibrary: Boolean = true,
  val snackbarMessage: String? = null,
)

class StudioViewModel(
  private val settingsRepository: SettingsRepository,
  private val modelRepository: ModelRepository,
  private val libraryRepository: LibraryRepository,
  private val onlineTtsRepository: OnlineTtsRepository,
  private val inferenceExecutor: NativeInferenceExecutor,
  private val audioPlayer: AudioStreamPlayer,
  private val cacheDir: File,
) : ViewModel() {

  private val textFlow = MutableStateFlow("")
  private val synthesisFlow = MutableStateFlow<SynthesisState>(SynthesisState.Ready)
  private val savedFlagFlow = MutableStateFlow(true)
  private val cloningSamplesFlow = MutableStateFlow(modelRepository.listVoiceCloningSamples())
  private val clonedVoicesFlow = MutableStateFlow(modelRepository.listClonedVoices())
  private val isEnrollingVoiceFlow = MutableStateFlow(false)
  private val snackbarFlow = MutableStateFlow<String?>(null)
  private var draftLoaded = false
  private var activeJob: Job? = null
  private var latestSettings = UserSettings()

  private val primaryStateFlow = combine(
    textFlow,
    settingsRepository.settings,
    modelRepository.observeModels(),
    synthesisFlow,
    audioPlayer.state,
  ) { text, settings, models, synth, playback ->
    PrimaryFlows(text, settings, models, synth, playback)
  }

  private val cloningUiFlow = combine(
    clonedVoicesFlow,
    cloningSamplesFlow,
    isEnrollingVoiceFlow,
    savedFlagFlow,
    snackbarFlow,
  ) { clonedVoices, samples, enrolling, savedFlag, snackbar ->
    CloningFlows(clonedVoices, samples, enrolling, savedFlag, snackbar)
  }

  val uiState: StateFlow<StudioUiState> = combine(primaryStateFlow, cloningUiFlow) { primary, clone ->
    val settings = primary.settings
    latestSettings = settings
    if (!draftLoaded && settings.autoSaveDraft && settings.draftText.isNotBlank() && primary.text.isEmpty()) {
      draftLoaded = true
      textFlow.value = settings.draftText
    } else {
      draftLoaded = true
    }

    val clonedMapped = clone.clonedVoices.map { it.copy(isFavorite = it.id in settings.favoriteVoiceIds) }
    val catalogMapped = ModelCatalog.allVoices().map { it.copy(isFavorite = it.id in settings.favoriteVoiceIds) }
    val voices = clonedMapped + catalogMapped
    val pool = voices.filter { it.isOnline == settings.isOnlineMode }
    val selected = pool.firstOrNull { it.id == settings.selectedVoiceId }
      ?: pool.firstOrNull()
      ?: voices.first()

    val effectiveText = textFlow.value
    val activeMaxSpeakerId = if (selected.isOnline) {
      0
    } else {
      ModelCatalog.findModel(selected.modelId)?.maxSpeakerId ?: 0
    }
    StudioUiState(
      text = effectiveText,
      tokenEstimate = TokenEstimator.estimate(effectiveText, selected.engine, selected.languageCode),
      isOnlineMode = settings.isOnlineMode,
      selectedVoice = selected,
      params = settings.synthesisParams,
      synthesisState = primary.synth,
      playback = primary.playback,
      availableVoices = voices,
      clonedVoices = clonedMapped,
      maxSpeakerId = activeMaxSpeakerId,
      modelStates = primary.models.associateBy { it.spec.id },
      favoriteVoiceIds = settings.favoriteVoiceIds,
      cloningSamples = clone.samples,
      isEnrollingVoice = clone.enrolling,
      lastGeneratedSavedToLibrary = clone.savedFlag,
      snackbarMessage = clone.snackbar,
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudioUiState())

  fun onTextChanged(newText: String) {
    val clipped = newText.take(20_000)
    textFlow.value = clipped
    if (latestSettings.autoSaveDraft) {
      viewModelScope.launch(Dispatchers.IO) { settingsRepository.saveDraft(clipped) }
    }
  }

  fun onSelectOnlineMode(online: Boolean) {
    viewModelScope.launch { settingsRepository.setOnlineMode(online) }
  }

  fun onSelectVoice(voice: VoiceProfile) {
    viewModelScope.launch {
      settingsRepository.setSelectedVoice(voice.id)
      settingsRepository.setSynthesisParams(
        latestSettings.synthesisParams.copy(
          speakerId = voice.speakerId,
          voicePresetKey = voice.presetKey,
        ),
      )
    }
  }

  fun onToggleFavorite(voiceId: String) {
    viewModelScope.launch { settingsRepository.toggleFavoriteVoice(voiceId) }
  }

  fun onUpdateParams(params: TtsSynthesisParams) {
    viewModelScope.launch { settingsRepository.setSynthesisParams(params) }
  }

  fun refreshCloningSamples() {
    cloningSamplesFlow.value = modelRepository.listVoiceCloningSamples()
    clonedVoicesFlow.value = modelRepository.listClonedVoices()
  }

  fun enrollClonedVoice(
    voiceName: String,
    gender: String,
    audioUri: Uri,
    denoise: Boolean,
    successTemplate: String,
    missingModelMessage: String,
  ) {
    val cleanName = voiceName.trim()
    if (cleanName.isEmpty()) return
    val paths = modelRepository.resolvePaths("vieneu-v3-nano")
    if (paths == null || !modelRepository.isModelInstalled("vieneu-v3-nano")) {
      snackbarFlow.value = missingModelMessage
      return
    }
    viewModelScope.launch {
      isEnrollingVoiceFlow.value = true
      try {
        val record = inferenceExecutor.enrollVieNeuVoice(
          modelDir = paths.modelDir,
          audioUri = audioUri,
          voiceName = cleanName,
          gender = gender,
          denoise = denoise,
          cloningDir = modelRepository.voiceCloningRefDir(),
        )
        val refreshed = modelRepository.listClonedVoices()
        clonedVoicesFlow.value = refreshed
        val newVoiceId = "clone_${record.id}"
        settingsRepository.setOnlineMode(false)
        settingsRepository.setSelectedVoice(newVoiceId)
        settingsRepository.setSynthesisParams(
          latestSettings.synthesisParams.copy(
            speakerId = 0,
            voicePresetKey = "clone:${record.id}",
          ),
        )
        snackbarFlow.value = String.format(successTemplate, record.name)
      } catch (t: Throwable) {
        if (t is kotlinx.coroutines.CancellationException) throw t
        snackbarFlow.value = t.message ?: "Voice cloning failed."
      } finally {
        isEnrollingVoiceFlow.value = false
      }
    }
  }

  fun deleteClonedVoice(voice: VoiceProfile) {
    viewModelScope.launch {
      modelRepository.deleteClonedVoice(voice.id)
      val refreshed = modelRepository.listClonedVoices()
      clonedVoicesFlow.value = refreshed
      if (latestSettings.selectedVoiceId == voice.id) {
        val fallback = ModelCatalog.allVoices().firstOrNull { it.modelId == "vieneu-v3-nano" }
          ?: ModelCatalog.allVoices().first()
        onSelectVoice(fallback)
      }
    }
  }

  fun generateSpeech(sampleTextOverride: String? = null) {
    val state = uiState.value
    val inputText = (sampleTextOverride ?: state.text).trim()
    if (inputText.isEmpty()) return

    activeJob?.cancel()
    activeJob = viewModelScope.launch {
      synthesisFlow.value = SynthesisState.Preparing
      audioPlayer.stop()
      val startMs = System.currentTimeMillis()
      val outFile = File(cacheDir, "studio_preview_${System.currentTimeMillis()}.wav")

      try {
        if (state.selectedVoice.isOnline) {
          val provider = if (state.selectedVoice.id.contains("gcloud")) {
            OnlineProviderType.GOOGLE_CLOUD
          } else {
            OnlineProviderType.OPENAI
          }
          val cfg = latestSettings.onlineConfigs[provider]
          if (cfg == null || cfg.apiKey.isBlank()) {
            synthesisFlow.value = SynthesisState.Failed(
              message = "Missing API key for ${provider.displayName}.",
              recoverableAction = "configure_online",
            )
            return@launch
          }
          synthesisFlow.value = SynthesisState.Processing(0, 1, provider.displayName)
          onlineTtsRepository.synthesizeToAudioFile(
            text = inputText,
            voice = state.selectedVoice,
            speed = state.params.speed,
            config = cfg,
            outputFile = outFile,
          ).getOrThrow()
          synthesisFlow.value = SynthesisState.Finalizing
          savedFlagFlow.value = sampleTextOverride != null
          val elapsed = System.currentTimeMillis() - startMs
          val tokens = TokenEstimator.estimate(inputText, EngineType.ONLINE).estimatedTokens
          synthesisFlow.value = SynthesisState.Success(
            outputPath = outFile.absolutePath,
            durationMs = 0L,
            tokensProcessed = tokens,
            elapsedMs = elapsed,
            backendUsed = provider.displayName,
          )
          if (latestSettings.autoPlayAfterGenerate || sampleTextOverride != null) {
            audioPlayer.playFile(outFile.absolutePath, state.selectedVoice.name, provider.displayName)
          }
        } else {
          val modelSpec = ModelCatalog.findModel(state.selectedVoice.modelId)?.takeIf { it.isAvailable }
          if (modelSpec == null) {
            synthesisFlow.value = SynthesisState.Failed(
              message = "Offline model '${state.selectedVoice.modelId}' is not installed.",
              recoverableAction = "open_models",
            )
            return@launch
          }

          modelRepository.ensureEngineDependencies(state.selectedVoice.modelId)
          val paths = modelRepository.resolvePaths(state.selectedVoice.modelId)
          if (paths == null) {
            synthesisFlow.value = SynthesisState.Failed(
              message = "Offline model '${state.selectedVoice.modelId}' is not installed.",
              recoverableAction = "open_models",
            )
            return@launch
          }

          val clampedParams = state.params.copy(
            speakerId = state.params.speakerId.coerceIn(0, modelSpec.maxSpeakerId),
            voicePresetKey = state.selectedVoice.presetKey ?: state.params.voicePresetKey,
          )
          val output = inferenceExecutor.synthesizeToWav(
            text = inputText,
            model = modelSpec,
            paths = paths,
            params = clampedParams,
            backendPreference = latestSettings.accelerationBackend,
            outputWavFile = outFile,
            streamToSpeaker = false,
            onProgress = { prog ->
              synthesisFlow.value = SynthesisState.Processing(prog.completedChunks, prog.totalChunks, prog.activeBackend)
            },
          )
          synthesisFlow.value = SynthesisState.Finalizing
          savedFlagFlow.value = sampleTextOverride != null
          val elapsed = System.currentTimeMillis() - startMs
          synthesisFlow.value = SynthesisState.Success(
            outputPath = output.wavFile.absolutePath,
            durationMs = output.durationMs,
            tokensProcessed = output.tokensProcessed,
            elapsedMs = elapsed,
            backendUsed = output.backendUsed,
          )
          if (latestSettings.autoPlayAfterGenerate || sampleTextOverride != null) {
            audioPlayer.playFile(output.wavFile.absolutePath, state.selectedVoice.name, output.backendUsed)
          }
        }
      } catch (_: InterruptedException) {
        synthesisFlow.value = SynthesisState.Cancelled
      } catch (t: Throwable) {
        if (t is kotlinx.coroutines.CancellationException) throw t
        synthesisFlow.value = SynthesisState.Failed(t.message ?: "Synthesis failed.")
      }
    }
  }

  fun cancelSynthesis() {
    inferenceExecutor.cancelCurrent()
    activeJob?.cancel()
    synthesisFlow.value = SynthesisState.Cancelled
  }

  fun togglePlayPause() = audioPlayer.togglePlayPause()

  fun seekTo(ms: Long) = audioPlayer.seekTo(ms)

  fun saveLatestToLibrary(savedNotice: String) {
    val result = uiState.value.synthesisState as? SynthesisState.Success ?: return
    val voice = uiState.value.selectedVoice
    val rawTitle = uiState.value.text.trim().lineSequence().firstOrNull().orEmpty().take(42)
      .ifBlank { voice.name }

    viewModelScope.launch(Dispatchers.IO) {
      val id = UUID.randomUUID().toString().take(8)
      val dest = libraryRepository.allocateOutputFile(id)
      val src = File(result.outputPath)
      if (!src.isFile) return@launch
      src.copyTo(dest, overwrite = true)

      val item = AudioLibraryItem(
        id = id,
        title = rawTitle,
        filePath = dest.absolutePath,
        durationMs = uiState.value.playback.durationMs.takeIf { it > 0 } ?: result.durationMs,
        sizeBytes = dest.length(),
        createdAtEpochMs = System.currentTimeMillis(),
        voiceName = voice.name,
        languageLabel = voice.languageLabel,
        isOnline = voice.isOnline,
        engine = voice.engine,
        tokensUsed = result.tokensProcessed,
      )
      libraryRepository.addItem(item)
      savedFlagFlow.value = true
      snackbarFlow.value = savedNotice
    }
  }

  fun clearSnackbar() {
    snackbarFlow.value = null
  }
}

private data class PrimaryFlows(
  val text: String,
  val settings: UserSettings,
  val models: List<ModelInstallState>,
  val synth: SynthesisState,
  val playback: PlaybackUiState,
)

private data class CloningFlows(
  val clonedVoices: List<VoiceProfile>,
  val samples: List<File>,
  val enrolling: Boolean,
  val savedFlag: Boolean,
  val snackbar: String?,
)
