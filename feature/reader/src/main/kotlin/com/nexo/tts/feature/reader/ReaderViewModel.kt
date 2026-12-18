package com.nexo.tts.feature.reader

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexo.tts.core.data.DocumentSessionRepository
import com.nexo.tts.core.data.DocumentTextExtractor
import com.nexo.tts.core.data.ModelCatalog
import com.nexo.tts.core.data.ModelRepository
import com.nexo.tts.core.data.ReaderPlaybackController
import com.nexo.tts.core.data.ReaderPlaybackState
import com.nexo.tts.core.data.SettingsRepository
import com.nexo.tts.core.data.SynthesisQueueManager
import com.nexo.tts.core.model.DocumentChapter
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.DocumentSourceType
import com.nexo.tts.core.model.ModelInstallStatus
import com.nexo.tts.core.model.SpeechPreset
import com.nexo.tts.core.model.SynthesisJob
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.model.VoiceProfile
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.PlaybackUiState
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BookshelfSortMode {
  RECENT,
  TITLE,
  PROGRESS,
}

data class ReaderImportProgress(
  val isImporting: Boolean = false,
  val ocrPage: Int = 0,
  val ocrTotalPages: Int = 0,
)

data class ReaderUiState(
  val documents: List<DocumentSession> = emptyList(),
  val activeDocument: DocumentSession? = null,
  val playback: ReaderPlaybackState = ReaderPlaybackState(),
  val audioPlayback: PlaybackUiState = PlaybackUiState(),
  val availableVoices: List<VoiceProfile> = emptyList(),
  val installedModelIds: Set<String> = emptySet(),
  val presets: List<SpeechPreset> = emptyList(),
  val defaultVoiceId: String = "piper_vi_female",
  val defaultSpeed: Float = 1.0f,
  val skipNonContentEpub: Boolean = true,
  val fullTextMode: Boolean = true,
  val sentenceHighlightEnabled: Boolean = true,
  val studioDraftText: String = "",
  val searchQuery: String = "",
  val sortMode: BookshelfSortMode = BookshelfSortMode.RECENT,
  val isGridView: Boolean = true,
  val importProgress: ReaderImportProgress = ReaderImportProgress(),
  val deletedBookTitleForUndo: String? = null,
  val snackbarMessage: String? = null,
)

private data class LocalReaderControls(
  val searchQuery: String = "",
  val sortMode: BookshelfSortMode = BookshelfSortMode.RECENT,
  val isGridView: Boolean = true,
  val importProgress: ReaderImportProgress = ReaderImportProgress(),
  val deletedBookTitleForUndo: String? = null,
  val snackbarMessage: String? = null,
)

class ReaderViewModel(
  private val documentSessionRepository: DocumentSessionRepository,
  private val documentTextExtractor: DocumentTextExtractor,
  private val readerPlaybackController: ReaderPlaybackController,
  private val settingsRepository: SettingsRepository,
  private val modelRepository: ModelRepository,
  private val synthesisQueueManager: SynthesisQueueManager,
  private val audioPlayer: AudioStreamPlayer,
) : ViewModel() {

  private val localControls = MutableStateFlow(LocalReaderControls())

  private val repoFlow = combine(
    documentSessionRepository.documents,
    documentSessionRepository.session,
    readerPlaybackController.state,
    audioPlayer.state,
  ) { docs, activeDoc, playback, audioState ->
    RepoBundle(docs, activeDoc, playback, audioState)
  }

  val uiState: StateFlow<ReaderUiState> = combine(
    repoFlow,
    settingsRepository.settings,
    modelRepository.observeModels(),
    localControls,
  ) { bundle, settings, modelStates, local ->
    val installedIds = modelStates
      .filter { it.status == ModelInstallStatus.INSTALLED }
      .map { it.spec.id }
      .toSet()

    val voices = (ModelCatalog.allVoices() + modelRepository.listClonedVoices())
      .filter { !it.isOnline || settings.isOnlineMode }
      .filter { it.isOnline || it.modelId in installedIds }

    val filteredDocs = bundle.documents
      .filter { doc ->
        val q = local.searchQuery.trim()
        q.isEmpty() || doc.title.contains(q, ignoreCase = true) || doc.author.contains(q, ignoreCase = true)
      }
      .let { list ->
        when (local.sortMode) {
          BookshelfSortMode.RECENT -> list.sortedByDescending { it.effectiveLastOpenedMs }
          BookshelfSortMode.TITLE -> list.sortedBy { it.title.lowercase() }
          BookshelfSortMode.PROGRESS -> list.sortedByDescending { it.progressFraction }
        }
      }

    ReaderUiState(
      documents = filteredDocs,
      activeDocument = bundle.activeDoc,
      playback = bundle.playback,
      audioPlayback = bundle.audioState,
      availableVoices = voices,
      installedModelIds = installedIds,
      presets = settings.speechPresets.filterNot { it.isHidden },
      defaultVoiceId = settings.selectedVoiceId,
      defaultSpeed = settings.synthesisParams.speed,
      skipNonContentEpub = settings.skipNonContentEpub,
      fullTextMode = settings.readerFullTextMode,
      sentenceHighlightEnabled = settings.readerSentenceHighlight,
      studioDraftText = settings.draftText,
      searchQuery = local.searchQuery,
      sortMode = local.sortMode,
      isGridView = local.isGridView,
      importProgress = local.importProgress,
      deletedBookTitleForUndo = local.deletedBookTitleForUndo,
      snackbarMessage = local.snackbarMessage ?: bundle.playback.errorMessage ?: bundle.playback.statusMessage,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = ReaderUiState(),
  )

  fun setSearchQuery(query: String) {
    localControls.update { it.copy(searchQuery = query) }
  }

  fun setSortMode(mode: BookshelfSortMode) {
    localControls.update { it.copy(sortMode = mode) }
  }

  fun toggleGridView() {
    localControls.update { it.copy(isGridView = !it.isGridView) }
  }

  fun setSkipNonContentEpub(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepository.setSkipNonContentEpub(enabled)
    }
  }

  fun setFullTextMode(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepository.setReaderFullTextMode(enabled)
    }
  }

  fun setSentenceHighlight(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepository.setReaderSentenceHighlight(enabled)
    }
  }

  fun importDocumentFromUri(uri: Uri, onOpened: () -> Unit = {}) {
    if (localControls.value.importProgress.isImporting) return
    viewModelScope.launch {
      localControls.update {
        it.copy(
          importProgress = ReaderImportProgress(isImporting = true),
          snackbarMessage = null,
        )
      }
      val skipNonContent = settingsRepository.settings.first().skipNonContentEpub
      val extracted = documentTextExtractor.extractFromUri(
        uri = uri,
        skipNonContentEpub = skipNonContent,
        onOcrProgress = { page, total ->
          localControls.update {
            it.copy(
              importProgress = ReaderImportProgress(
                isImporting = true,
                ocrPage = page,
                ocrTotalPages = total,
              ),
            )
          }
        },
      )
      extracted.onSuccess { doc ->
        runCatching {
          documentSessionRepository.openDocument(
            title = doc.title,
            sourceType = doc.sourceType,
            rawText = doc.text,
            author = doc.author,
            coverBytes = doc.coverBytes,
            extractedChapters = doc.chapters,
          )
        }.onSuccess {
          localControls.update {
            it.copy(importProgress = ReaderImportProgress(isImporting = false))
          }
          onOpened()
        }.onFailure { err ->
          localControls.update {
            it.copy(
              importProgress = ReaderImportProgress(isImporting = false),
              snackbarMessage = err.message ?: "Không thể lưu tài liệu.",
            )
          }
        }
      }.onFailure { err ->
        localControls.update {
          it.copy(
            importProgress = ReaderImportProgress(isImporting = false),
            snackbarMessage = err.message ?: "Không thể đọc tệp tài liệu.",
          )
        }
      }
    }
  }

  fun openFromStudioText(rawText: String, title: String = "Studio", onOpened: () -> Unit = {}) {
    val clean = rawText.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      runCatching {
        documentSessionRepository.openDocument(
          title = title.ifBlank { clean.lineSequence().firstOrNull()?.take(42) ?: "Studio" },
          sourceType = DocumentSourceType.EDITOR,
          rawText = clean,
        )
      }.onSuccess {
        onOpened()
      }.onFailure { err ->
        localControls.update { it.copy(snackbarMessage = err.message) }
      }
    }
  }

  fun openDocument(id: String) {
    viewModelScope.launch {
      documentSessionRepository.selectDocument(id)
    }
  }

  fun renameDocument(id: String, newTitle: String) {
    viewModelScope.launch {
      documentSessionRepository.renameDocument(id, newTitle)
    }
  }

  fun setDocumentFinished(id: String, finished: Boolean) {
    viewModelScope.launch {
      documentSessionRepository.setDocumentFinished(id, finished)
    }
  }

  fun deleteDocument(doc: DocumentSession) {
    viewModelScope.launch {
      if (readerPlaybackController.state.value.activeDocumentId == doc.id) {
        readerPlaybackController.stop()
      }
      documentSessionRepository.deleteDocument(doc.id)
      localControls.update {
        it.copy(deletedBookTitleForUndo = doc.title)
      }
    }
  }

  fun undoDeleteDocument() {
    viewModelScope.launch {
      documentSessionRepository.undoLastDelete()
      localControls.update { it.copy(deletedBookTitleForUndo = null) }
    }
  }

  fun clearDeletedUndoPrompt() {
    localControls.update { it.copy(deletedBookTitleForUndo = null) }
  }

  fun updateBookVoiceAndPreset(documentId: String, voiceId: String?, speechPresetId: String?) {
    viewModelScope.launch {
      documentSessionRepository.updateDocumentVoiceAndPreset(documentId, voiceId, speechPresetId)
      readerPlaybackController.onBookVoiceOrPresetChanged(documentId)
    }
  }

  fun togglePlayPause(documentId: String? = null) {
    val targetId = documentId ?: uiState.value.activeDocument?.id ?: return
    val pb = readerPlaybackController.state.value
    if (pb.activeDocumentId == targetId && pb.isSessionActive) {
      readerPlaybackController.togglePlayPause()
    } else {
      viewModelScope.launch {
        documentSessionRepository.selectDocument(targetId)
        readerPlaybackController.startReading(targetId)
      }
    }
  }

  fun startReadingFromChunk(chunkIndex: Int) {
    val docId = uiState.value.activeDocument?.id ?: return
    readerPlaybackController.startReading(docId, chunkIndex)
  }

  fun jumpToChunk(chunkIndex: Int) {
    val docId = uiState.value.activeDocument?.id ?: return
    val pb = readerPlaybackController.state.value
    if (pb.activeDocumentId == docId && pb.isReading) {
      readerPlaybackController.jumpToChunk(chunkIndex, autoPlay = true)
    } else {
      viewModelScope.launch {
        documentSessionRepository.updateChunkIndex(chunkIndex, docId)
      }
    }
  }

  fun nextChunk() = readerPlaybackController.nextChunk()

  fun previousChunk() = readerPlaybackController.previousChunk()

  fun stopReading() = readerPlaybackController.stop()

  fun setSleepTimerMinutes(minutes: Int) = readerPlaybackController.setSleepTimerMinutes(minutes)

  fun setSleepTimerEndOfChunk() = readerPlaybackController.setSleepTimerEndOfChunk()

  fun cancelSleepTimer() = readerPlaybackController.cancelSleepTimer()

  fun toggleBookmark(chunkIndex: Int) {
    val docId = uiState.value.activeDocument?.id ?: return
    viewModelScope.launch {
      documentSessionRepository.toggleBookmark(chunkIndex, docId)
    }
  }

  fun enqueueChapterPreSynthesis(session: DocumentSession, chapter: DocumentChapter, notice: String) {
    viewModelScope.launch {
      val slice = session.chunks.subList(
        chapter.startChunkIndex.coerceIn(0, session.chunks.size),
        chapter.endChunkIndexExclusive.coerceIn(0, session.chunks.size),
      )
      val chapterText = slice.joinToString("\n\n").trim()
      if (chapterText.isEmpty()) return@launch
      enqueueSessionTextJob(
        session = session,
        title = "${session.title} — ${chapter.title}",
        text = chapterText,
        notice = notice,
      )
    }
  }

  fun enqueueFullAudiobook(session: DocumentSession, notice: String) {
    viewModelScope.launch {
      val fullText = session.chunks.joinToString("\n\n").trim()
      if (fullText.isEmpty()) return@launch
      enqueueSessionTextJob(
        session = session,
        title = session.title,
        text = fullText,
        notice = notice,
      )
    }
  }

  private suspend fun enqueueSessionTextJob(
    session: DocumentSession,
    title: String,
    text: String,
    notice: String,
  ) {
    val settings = settingsRepository.settings.first()
    val allVoices = ModelCatalog.allVoices() + modelRepository.listClonedVoices()
    val preset = session.speechPresetId?.let { pid ->
      settings.speechPresets.firstOrNull { it.id == pid && !it.isHidden }
    }
    val preferredVoiceId = session.voiceId ?: preset?.voiceId ?: settings.selectedVoiceId
    val voice = allVoices.firstOrNull { it.id == preferredVoiceId }
      ?: allVoices.firstOrNull { !it.isOnline && modelRepository.isModelInstalled(it.modelId) }
    if (voice == null) {
      localControls.update { it.copy(snackbarMessage = "Chưa có giọng đọc offline nào được tải xuống.") }
      return
    }
    val base = settings.synthesisParams
    val effectiveParams: TtsSynthesisParams = (if (preset != null) {
      preset.applyTo(base, voice.engine)
    } else {
      base
    }).copy(
      speakerId = voice.speakerId,
      voicePresetKey = voice.presetKey ?: base.voicePresetKey,
      vieNeuDialect = voice.dialect ?: base.vieNeuDialect,
    )

    synthesisQueueManager.enqueue(
      SynthesisJob(
        id = UUID.randomUUID().toString().take(8),
        title = title,
        text = text,
        voiceId = voice.id,
        voiceName = voice.name,
        modelId = voice.modelId,
        engine = voice.engine,
        languageLabel = voice.languageLabel,
        isOnline = voice.isOnline,
        params = effectiveParams,
        presetName = preset?.name,
      ),
    )
    localControls.update { it.copy(snackbarMessage = notice) }
  }

  fun showSnackbar(message: String) {
    localControls.update { it.copy(snackbarMessage = message) }
  }

  fun clearSnackbar() {
    readerPlaybackController.clearTransientMessages()
    localControls.update { it.copy(snackbarMessage = null) }
  }

  private data class RepoBundle(
    val documents: List<DocumentSession>,
    val activeDoc: DocumentSession?,
    val playback: ReaderPlaybackState,
    val audioState: PlaybackUiState,
  )
}
