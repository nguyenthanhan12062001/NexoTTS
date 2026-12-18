package com.nexo.tts.feature.studio

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexo.tts.core.data.DocumentSessionRepository
import com.nexo.tts.core.data.DocumentTextExtractor
import com.nexo.tts.core.data.LibraryRepository
import com.nexo.tts.core.data.ModelCatalog
import com.nexo.tts.core.data.ModelInstallState
import com.nexo.tts.core.data.ModelRepository
import com.nexo.tts.core.data.OnlineTtsRepository
import com.nexo.tts.core.data.SettingsRepository
import com.nexo.tts.core.data.UserSettings
import com.nexo.tts.core.model.AudioLibraryItem
import com.nexo.tts.core.model.CloneTuningPreset
import com.nexo.tts.core.model.ClonedVoiceTuning
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.DocumentSourceType
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.OnlineProviderType
import com.nexo.tts.core.model.PronunciationRuleApplier
import com.nexo.tts.core.model.SleepTimerState
import com.nexo.tts.core.model.SynthesisState
import com.nexo.tts.core.model.TokenEstimate
import com.nexo.tts.core.model.TokenEstimator
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.model.VieNeuDialect
import com.nexo.tts.core.model.VoiceProfile
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.NativeInferenceExecutor
import com.nexo.tts.core.nativetts.PlaybackUiState
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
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
  val activePronunciationRulesCount: Int = 0,
  val documentSession: DocumentSession? = null,
  val isExtractingDocument: Boolean = false,
  val isReadingDocument: Boolean = false,
  val sleepTimer: SleepTimerState = SleepTimerState(),
)

class StudioViewModel(
  private val settingsRepository: SettingsRepository,
  private val modelRepository: ModelRepository,
  private val libraryRepository: LibraryRepository,
  private val documentTextExtractor: DocumentTextExtractor,
  private val documentSessionRepository: DocumentSessionRepository,
  private val onlineTtsRepository: OnlineTtsRepository,
  private val inferenceExecutor: NativeInferenceExecutor,
  private val audioPlayer: AudioStreamPlayer,
  private val cacheDir: File,
  private val onReaderPlaybackActiveChanged: (Boolean) -> Unit = {},
  private val onSpeechGenerationCompleted: suspend (voiceName: String, durationMs: Long) -> Unit = { _, _ -> },
  private val onVoiceClonedCompleted: suspend (voiceName: String) -> Unit = {},
) : ViewModel() {

  private val textFlow = MutableStateFlow("")
  private val synthesisFlow = MutableStateFlow<SynthesisState>(SynthesisState.Ready)
  private val savedFlagFlow = MutableStateFlow(true)
  private val cloningSamplesFlow = MutableStateFlow(modelRepository.listVoiceCloningSamples())
  private val clonedVoicesFlow = MutableStateFlow(modelRepository.listClonedVoices())
  private val isEnrollingVoiceFlow = MutableStateFlow(false)
  private val snackbarFlow = MutableStateFlow<String?>(null)
  private val isExtractingDocFlow = MutableStateFlow(false)
  private val isReadingDocFlow = MutableStateFlow(false)
  private val sleepTimerFlow = MutableStateFlow(SleepTimerState())

  private var draftLoaded = false
  private var activeJob: Job? = null
  private var readerJob: Job? = null
  private var sleepTimerJob: Job? = null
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

  private val readerUiFlow = combine(
    documentSessionRepository.session,
    isExtractingDocFlow,
    isReadingDocFlow,
    sleepTimerFlow,
  ) { session, extracting, reading, timer ->
    ReaderFlows(session, extracting, reading, timer)
  }

  val uiState: StateFlow<StudioUiState> = combine(primaryStateFlow, cloningUiFlow, readerUiFlow) { primary, clone, reader ->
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
      activePronunciationRulesCount = settings.pronunciationRules.count { it.isEnabled },
      documentSession = reader.session,
      isExtractingDocument = reader.extracting,
      isReadingDocument = reader.reading,
      sleepTimer = reader.timer,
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

  private fun applyTuningToParams(
    base: TtsSynthesisParams,
    voice: VoiceProfile,
    tuning: ClonedVoiceTuning,
  ): TtsSynthesisParams = base.copy(
    speakerId = voice.speakerId,
    voicePresetKey = voice.presetKey,
    speed = tuning.speed,
    steps = tuning.steps,
    cfg = tuning.cfg,
    sway = tuning.sway,
    noiseScale = tuning.noiseScale,
    vieNeuDialect = tuning.dialect,
    seed = tuning.seed,
    turboTopK = tuning.topK,
    turboTopP = tuning.topP,
    turboRepetitionPenalty = tuning.repetitionPenalty,
    turboUseRefCodes = tuning.useRefCodes,
  )

  fun onSelectVoice(voice: VoiceProfile) {
    viewModelScope.launch {
      if (voice.isCloned && latestSettings.isOnlineMode) {
        settingsRepository.setOnlineMode(false)
      }
      settingsRepository.setSelectedVoice(voice.id)
      val tuning = voice.cloneTuning
      val updatedParams = if (tuning != null) {
        applyTuningToParams(latestSettings.synthesisParams, voice, tuning)
      } else {
        latestSettings.synthesisParams.copy(
          speakerId = voice.speakerId,
          voicePresetKey = voice.presetKey,
          vieNeuDialect = voice.dialect,
        )
      }
      settingsRepository.setSynthesisParams(updatedParams)
    }
  }

  fun onToggleFavorite(voiceId: String) {
    viewModelScope.launch { settingsRepository.toggleFavoriteVoice(voiceId) }
  }

  fun onUpdateParams(params: TtsSynthesisParams) {
    viewModelScope.launch { settingsRepository.setSynthesisParams(params) }
  }

  fun updateClonedVoiceTuning(voice: VoiceProfile, tuning: ClonedVoiceTuning) {
    viewModelScope.launch {
      modelRepository.updateClonedVoiceTuning(voice.id, tuning)
      clonedVoicesFlow.value = modelRepository.listClonedVoices()
      if (latestSettings.selectedVoiceId == voice.id) {
        settingsRepository.setSynthesisParams(
          applyTuningToParams(latestSettings.synthesisParams, voice, tuning),
        )
      }
    }
  }

  fun previewClonedVoice(
    voice: VoiceProfile,
    sampleText: String,
    tuning: ClonedVoiceTuning,
  ) {
    val cleanSample = sampleText.trim()
    if (cleanSample.isEmpty()) return
    viewModelScope.launch {
      modelRepository.updateClonedVoiceTuning(voice.id, tuning)
      clonedVoicesFlow.value = modelRepository.listClonedVoices()
      val effectiveParams = applyTuningToParams(latestSettings.synthesisParams, voice, tuning)
      if (latestSettings.isOnlineMode) {
        settingsRepository.setOnlineMode(false)
      }
      settingsRepository.setSelectedVoice(voice.id)
      settingsRepository.setSynthesisParams(effectiveParams)
      generateSpeech(
        sampleTextOverride = cleanSample,
        voiceOverride = voice.copy(dialect = tuning.dialect, cloneTuning = tuning),
        paramsOverride = effectiveParams,
      )
    }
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
    targetModelId: String? = null,
    dialect: VieNeuDialect = VieNeuDialect.AUTO,
    refText: String = "",
    trimStartSec: Float = 0f,
    trimEndSec: Float = 0f,
  ) {
    val cleanName = voiceName.trim()
    if (cleanName.isEmpty()) return

    val selectedEngine = uiState.value.selectedVoice.engine
    val turboId = "vieneu-v3-turbo-onnx-fp32"
    val nanoId = "vieneu-v3-nano"
    val turboInstalled = modelRepository.isModelInstalled(turboId)
    val nanoInstalled = modelRepository.isModelInstalled(nanoId)

    val resolvedTargetId = when {
      targetModelId == nanoId || targetModelId == turboId -> targetModelId
      selectedEngine == EngineType.VIENEU_NANO && nanoInstalled -> nanoId
      nanoInstalled -> nanoId
      selectedEngine == EngineType.VIENEU_TURBO_ONNX && turboInstalled -> turboId
      turboInstalled -> turboId
      else -> nanoId
    }

    val paths = modelRepository.resolvePaths(resolvedTargetId)
    if (paths == null || !modelRepository.isModelInstalled(resolvedTargetId)) {
      snackbarFlow.value = missingModelMessage
      return
    }
    viewModelScope.launch {
      isEnrollingVoiceFlow.value = true
      try {
        val targetEngine = if (resolvedTargetId == turboId) {
          EngineType.VIENEU_TURBO_ONNX
        } else {
          EngineType.VIENEU_NANO
        }
        val initialTuning = ClonedVoiceTuning.forPreset(
          preset = CloneTuningPreset.ORIGINAL_PROSODY,
          engine = targetEngine,
          dialect = dialect,
        )
        val (newVoiceId, newPresetKey, savedName) = if (resolvedTargetId == turboId) {
          val record = inferenceExecutor.enrollVieNeuTurboVoice(
            modelDir = paths.modelDir,
            audioUri = audioUri,
            voiceName = cleanName,
            gender = gender,
            denoise = denoise,
            cloningDir = modelRepository.voiceCloningRefDir(),
            refText = refText.trim(),
            dialect = dialect,
            tuning = initialTuning,
            trimStartSec = trimStartSec,
            trimEndSec = trimEndSec,
          )
          Triple("clone_turbo_${record.id}", "clone_turbo:${record.id}", record.name)
        } else {
          val record = inferenceExecutor.enrollVieNeuVoice(
            modelDir = paths.modelDir,
            audioUri = audioUri,
            voiceName = cleanName,
            gender = gender,
            denoise = denoise,
            cloningDir = modelRepository.voiceCloningRefDir(),
            dialect = dialect,
            tuning = initialTuning,
            trimStartSec = trimStartSec,
            trimEndSec = trimEndSec,
          )
          Triple("clone_${record.id}", "clone:${record.id}", record.name)
        }
        val refreshed = modelRepository.listClonedVoices()
        clonedVoicesFlow.value = refreshed
        settingsRepository.setOnlineMode(false)
        settingsRepository.setSelectedVoice(newVoiceId)
        settingsRepository.setSynthesisParams(
          latestSettings.synthesisParams.copy(
            speakerId = 0,
            voicePresetKey = newPresetKey,
            speed = initialTuning.speed,
            steps = initialTuning.steps,
            cfg = initialTuning.cfg,
            sway = initialTuning.sway,
            noiseScale = initialTuning.noiseScale,
            vieNeuDialect = initialTuning.dialect,
            seed = initialTuning.seed,
            turboTopK = initialTuning.topK,
            turboTopP = initialTuning.topP,
            turboRepetitionPenalty = initialTuning.repetitionPenalty,
            turboUseRefCodes = initialTuning.useRefCodes,
          ),
        )
        snackbarFlow.value = String.format(successTemplate, savedName)
        if (latestSettings.completionSoundEnabled) {
          onVoiceClonedCompleted(savedName)
        }
      } catch (t: Throwable) {
        if (t is CancellationException) throw t
        snackbarFlow.value = t.message ?: "Voice cloning failed."
      } finally {
        isEnrollingVoiceFlow.value = false
      }
    }
  }

  fun renameClonedVoice(
    voice: VoiceProfile,
    newName: String,
    renamedTemplate: String,
  ) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val ok = modelRepository.renameClonedVoice(voice.id, clean)
      if (ok) {
        clonedVoicesFlow.value = modelRepository.listClonedVoices()
        snackbarFlow.value = String.format(renamedTemplate, clean)
      }
    }
  }

  fun importGgufReferenceJson(uri: Uri, importedTemplate: String) {
    viewModelScope.launch {
      modelRepository.importGgufReferenceJson(uri)
        .onSuccess { file ->
          settingsRepository.setSynthesisParams(
            latestSettings.synthesisParams.copy(referenceAudioPath = file.absolutePath),
          )
          snackbarFlow.value = String.format(importedTemplate, file.name)
        }
        .onFailure { err ->
          snackbarFlow.value = err.message ?: "Không thể nạp tệp JSON tham chiếu."
        }
    }
  }

  fun clearGgufReferenceJson() {
    viewModelScope.launch {
      settingsRepository.setSynthesisParams(
        latestSettings.synthesisParams.copy(referenceAudioPath = null),
      )
    }
  }

  fun allocateRecordingCacheFile(): File {
    val recDir = File(cacheDir, "clone_recordings").apply { mkdirs() }
    return File(recDir, "mic_sample_${System.currentTimeMillis()}.wav")
  }

  fun previewAudioSampleSegment(
    context: Context,
    uri: Uri,
    startSec: Float,
    endSec: Float,
    title: String,
  ) {
    audioPlayer.playUriSegment(
      context = context,
      uri = uri,
      startMs = (startSec * 1000f).toLong().coerceAtLeast(0L),
      endMs = (endSec * 1000f).toLong().coerceAtLeast(0L),
      title = title,
      subtitle = "Voice Sample",
    )
  }

  fun stopPlayback() {
    audioPlayer.stop()
  }

  fun showNotice(message: String) {
    snackbarFlow.value = message
  }

  fun deleteClonedVoice(voice: VoiceProfile) {
    viewModelScope.launch {
      modelRepository.deleteClonedVoice(voice.id)
      val refreshed = modelRepository.listClonedVoices()
      clonedVoicesFlow.value = refreshed
      if (latestSettings.selectedVoiceId == voice.id) {
        val fallback = ModelCatalog.allVoices().firstOrNull { it.modelId == voice.modelId }
          ?: ModelCatalog.allVoices().firstOrNull { it.modelId == "vieneu-v3-turbo-onnx-fp32" }
          ?: ModelCatalog.allVoices().firstOrNull { it.modelId == "vieneu-v3-nano" }
          ?: ModelCatalog.allVoices().first()
        onSelectVoice(fallback)
      }
    }
  }

  fun importDocumentFromUri(uri: Uri) {
    stopDocumentReading()
    viewModelScope.launch {
      isExtractingDocFlow.value = true
      try {
        val extracted = documentTextExtractor.extractFromUri(uri).getOrThrow()
        val session = documentSessionRepository.openDocument(
          title = extracted.title,
          sourceType = extracted.sourceType,
          rawText = extracted.text,
        )
        if (extracted.sourceType == DocumentSourceType.TXT && extracted.text.length <= 12_000) {
          onTextChanged(extracted.text)
        }
        snackbarFlow.value = "${extracted.sourceType.label}: ${session.title} (${session.totalChunks})"
      } catch (t: Throwable) {
        if (t is CancellationException) throw t
        snackbarFlow.value = t.message ?: "Không thể đọc tệp tài liệu."
      } finally {
        isExtractingDocFlow.value = false
      }
    }
  }

  fun loadCurrentTextAsDocument(defaultTitle: String) {
    val current = uiState.value.text.trim()
    if (current.isEmpty()) return
    stopDocumentReading()
    viewModelScope.launch {
      val firstLine = current.lineSequence().firstOrNull().orEmpty().take(42).ifBlank { defaultTitle }
      val session = documentSessionRepository.openDocument(
        title = firstLine,
        sourceType = DocumentSourceType.EDITOR,
        rawText = current,
      )
      snackbarFlow.value = "${session.title} (${session.totalChunks})"
    }
  }

  fun toggleDocumentReading(finishedMessage: String) {
    if (isReadingDocFlow.value) {
      stopDocumentReading()
      return
    }
    startDocumentReading(finishedMessage)
  }

  private fun startDocumentReading(finishedMessage: String) {
    val state = uiState.value
    val session = state.documentSession ?: return
    if (session.chunks.isEmpty()) return

    activeJob?.cancel()
    readerJob?.cancel()
    readerJob = viewModelScope.launch {
      isReadingDocFlow.value = true
      onReaderPlaybackActiveChanged(true)
      try {
        val voice = state.selectedVoice
        val rules = latestSettings.pronunciationRules
        var idx = session.clampedChunkIndex

        while (isActive && idx in session.chunks.indices) {
          documentSessionRepository.updateChunkIndex(idx)
          val chunkText = session.chunks[idx]
          val outFile = File(cacheDir, "reader_chunk_${idx % 2}.wav")

          if (voice.isOnline) {
            val provider = if (voice.id.contains("gcloud")) {
              OnlineProviderType.GOOGLE_CLOUD
            } else {
              OnlineProviderType.OPENAI
            }
            val cfg = latestSettings.onlineConfigs[provider]
            if (cfg == null || cfg.apiKey.isBlank()) {
              snackbarFlow.value = "Missing API key for ${provider.displayName}."
              break
            }
            val applied = PronunciationRuleApplier.apply(chunkText, rules)
            onlineTtsRepository.synthesizeToAudioFile(
              text = applied,
              voice = voice,
              speed = state.params.speed,
              config = cfg,
              outputFile = outFile,
            ).getOrThrow()
          } else {
            val modelSpec = ModelCatalog.findModel(voice.modelId)?.takeIf { it.isAvailable }
            if (modelSpec == null) {
              snackbarFlow.value = "Offline model '${voice.modelId}' is not installed."
              break
            }
            modelRepository.ensureEngineDependencies(voice.modelId)
            val paths = modelRepository.resolvePaths(voice.modelId)
            if (paths == null) {
              snackbarFlow.value = "Offline model '${voice.modelId}' is not installed."
              break
            }
            val clampedParams = state.params.copy(
              speakerId = state.params.speakerId.coerceIn(0, modelSpec.maxSpeakerId),
              voicePresetKey = voice.presetKey ?: state.params.voicePresetKey,
            )
            inferenceExecutor.synthesizeToWav(
              text = chunkText,
              model = modelSpec,
              paths = paths,
              params = clampedParams,
              backendPreference = latestSettings.accelerationBackend,
              outputWavFile = outFile,
              streamToSpeaker = false,
              pronunciationRules = rules,
            )
          }

          if (!isActive) break
          val completedNaturally = audioPlayer.playFileAndWait(
            filePath = outFile.absolutePath,
            title = "${session.title} (${idx + 1}/${session.totalChunks})",
            subtitle = voice.name,
          )
          if (!completedNaturally || !isActive) break

          if (idx < session.chunks.lastIndex) {
            idx++
            documentSessionRepository.updateChunkIndex(idx)
          } else {
            documentSessionRepository.updateChunkIndex(0)
            snackbarFlow.value = finishedMessage
            break
          }
        }
      } catch (t: Throwable) {
        if (t is CancellationException) throw t
        if (t !is InterruptedException) {
          snackbarFlow.value = t.message ?: "Document playback failed."
        }
      } finally {
        isReadingDocFlow.value = false
        onReaderPlaybackActiveChanged(false)
      }
    }
  }

  fun stopDocumentReading() {
    inferenceExecutor.cancelCurrent()
    readerJob?.cancel()
    readerJob = null
    audioPlayer.stop()
    isReadingDocFlow.value = false
    onReaderPlaybackActiveChanged(false)
  }

  fun stepDocumentChunk(delta: Int, finishedMessage: String) {
    val session = uiState.value.documentSession ?: return
    val nextIndex = (session.clampedChunkIndex + delta).coerceIn(0, session.chunks.lastIndex)
    val wasReading = isReadingDocFlow.value
    stopDocumentReading()
    viewModelScope.launch {
      documentSessionRepository.updateChunkIndex(nextIndex)
      if (wasReading) {
        startDocumentReading(finishedMessage)
      }
    }
  }

  fun closeDocumentSession() {
    stopDocumentReading()
    setSleepTimerMinutes(0, "")
    viewModelScope.launch { documentSessionRepository.clearSession() }
  }

  fun setSleepTimerMinutes(minutes: Int, expiredMessage: String) {
    sleepTimerJob?.cancel()
    if (minutes <= 0) {
      sleepTimerFlow.value = SleepTimerState(0, 0)
      return
    }
    var remaining = minutes * 60
    sleepTimerFlow.value = SleepTimerState(selectedMinutes = minutes, remainingSeconds = remaining)
    sleepTimerJob = viewModelScope.launch {
      while (isActive && remaining > 0) {
        delay(1_000L)
        remaining--
        sleepTimerFlow.value = SleepTimerState(selectedMinutes = minutes, remainingSeconds = remaining)
      }
      if (isActive && remaining <= 0) {
        sleepTimerFlow.value = SleepTimerState(0, 0)
        stopDocumentReading()
        cancelSynthesis()
        audioPlayer.stop()
        if (expiredMessage.isNotBlank()) {
          snackbarFlow.value = expiredMessage
        }
      }
    }
  }

  fun generateSpeech(
    sampleTextOverride: String? = null,
    voiceOverride: VoiceProfile? = null,
    paramsOverride: TtsSynthesisParams? = null,
  ) {
    val state = uiState.value
    val activeVoice = voiceOverride ?: state.selectedVoice
    val activeParams = paramsOverride ?: state.params
    val inputText = (sampleTextOverride ?: state.text).trim()
    if (inputText.isEmpty()) return

    stopDocumentReading()
    activeJob?.cancel()
    activeJob = viewModelScope.launch {
      synthesisFlow.value = SynthesisState.Preparing
      audioPlayer.stop()
      val startMs = System.currentTimeMillis()
      val outFile = File(cacheDir, "studio_preview_${System.currentTimeMillis()}.wav")
      val rules = latestSettings.pronunciationRules

      try {
        if (activeVoice.isOnline) {
          val provider = if (activeVoice.id.contains("gcloud")) {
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
          val effectiveOnlineText = PronunciationRuleApplier.apply(inputText, rules)
          onlineTtsRepository.synthesizeToAudioFile(
            text = effectiveOnlineText,
            voice = activeVoice,
            speed = activeParams.speed,
            config = cfg,
            outputFile = outFile,
          ).getOrThrow()
          synthesisFlow.value = SynthesisState.Finalizing
          savedFlagFlow.value = sampleTextOverride != null
          val elapsed = System.currentTimeMillis() - startMs
          val tokens = TokenEstimator.estimate(effectiveOnlineText, EngineType.ONLINE).estimatedTokens
          synthesisFlow.value = SynthesisState.Success(
            outputPath = outFile.absolutePath,
            durationMs = 0L,
            tokensProcessed = tokens,
            elapsedMs = elapsed,
            backendUsed = provider.displayName,
          )
          if (sampleTextOverride == null && latestSettings.completionSoundEnabled) {
            onSpeechGenerationCompleted(activeVoice.name, 0L)
            if (latestSettings.autoPlayAfterGenerate) {
              delay(120L)
            }
          }
          if (latestSettings.autoPlayAfterGenerate || sampleTextOverride != null) {
            audioPlayer.playFile(outFile.absolutePath, activeVoice.name, provider.displayName)
          }
        } else {
          val modelSpec = ModelCatalog.findModel(activeVoice.modelId)?.takeIf { it.isAvailable }
          if (modelSpec == null) {
            synthesisFlow.value = SynthesisState.Failed(
              message = "Offline model '${activeVoice.modelId}' is not installed.",
              recoverableAction = "open_models",
            )
            return@launch
          }

          modelRepository.ensureEngineDependencies(activeVoice.modelId)
          val paths = modelRepository.resolvePaths(activeVoice.modelId)
          if (paths == null) {
            synthesisFlow.value = SynthesisState.Failed(
              message = "Offline model '${activeVoice.modelId}' is not installed.",
              recoverableAction = "open_models",
            )
            return@launch
          }

          val clampedParams = activeParams.copy(
            speakerId = activeParams.speakerId.coerceIn(0, modelSpec.maxSpeakerId),
            voicePresetKey = activeVoice.presetKey ?: activeParams.voicePresetKey,
          )
          val shouldStream = clampedParams.streamWhileGenerating && sampleTextOverride == null
          val output = inferenceExecutor.synthesizeToWav(
            text = inputText,
            model = modelSpec,
            paths = paths,
            params = clampedParams,
            backendPreference = latestSettings.accelerationBackend,
            outputWavFile = outFile,
            streamToSpeaker = shouldStream,
            audioPlayer = if (shouldStream) audioPlayer else null,
            pronunciationRules = rules,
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
          if (sampleTextOverride == null && latestSettings.completionSoundEnabled) {
            onSpeechGenerationCompleted(activeVoice.name, output.durationMs)
            if (!shouldStream && latestSettings.autoPlayAfterGenerate) {
              delay(120L)
            }
          }
          if (!shouldStream && (latestSettings.autoPlayAfterGenerate || sampleTextOverride != null)) {
            audioPlayer.playFile(output.wavFile.absolutePath, activeVoice.name, output.backendUsed)
          }
        }
      } catch (_: InterruptedException) {
        synthesisFlow.value = SynthesisState.Cancelled
      } catch (t: Throwable) {
        if (t is CancellationException) throw t
        synthesisFlow.value = SynthesisState.Failed(t.message ?: "Synthesis failed.")
      }
    }
  }

  fun cancelSynthesis() {
    inferenceExecutor.cancelCurrent()
    activeJob?.cancel()
    audioPlayer.stop()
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

private data class ReaderFlows(
  val session: DocumentSession?,
  val extracting: Boolean,
  val reading: Boolean,
  val timer: SleepTimerState,
)
