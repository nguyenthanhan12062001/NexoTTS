package com.nexo.tts.feature.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexo.tts.core.data.LibraryRepository
import com.nexo.tts.core.model.AudioExportFormat
import com.nexo.tts.core.model.AudioLibraryItem
import com.nexo.tts.core.nativetts.AudioStreamPlayer
import com.nexo.tts.core.nativetts.PlaybackTrack
import com.nexo.tts.core.nativetts.PlaybackUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter { ALL, OFFLINE, ONLINE }
enum class LibrarySort { NEWEST, NAME, DURATION }

data class LibraryUiState(
  val items: List<AudioLibraryItem> = emptyList(),
  val searchQuery: String = "",
  val filter: LibraryFilter = LibraryFilter.ALL,
  val sort: LibrarySort = LibrarySort.NEWEST,
  val selectedIds: Set<String> = emptySet(),
  val playback: PlaybackUiState = PlaybackUiState(),
  val totalBytes: Long = 0L,
  val isExporting: Boolean = false,
)

class LibraryViewModel(
  private val repository: LibraryRepository,
  private val audioPlayer: AudioStreamPlayer,
) : ViewModel() {

  private val searchFlow = MutableStateFlow("")
  private val filterFlow = MutableStateFlow(LibraryFilter.ALL)
  private val sortFlow = MutableStateFlow(LibrarySort.NEWEST)
  private val selectedFlow = MutableStateFlow<Set<String>>(emptySet())
  private val isExportingFlow = MutableStateFlow(false)

  init {
    viewModelScope.launch { repository.reload() }
  }

  val uiState: StateFlow<LibraryUiState> = combine(
    repository.items,
    searchFlow,
    filterFlow,
    sortFlow,
    selectedFlow,
    audioPlayer.state,
    isExportingFlow,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    val all = arr[0] as List<AudioLibraryItem>
    val query = arr[1] as String
    val filter = arr[2] as LibraryFilter
    val sort = arr[3] as LibrarySort
    @Suppress("UNCHECKED_CAST")
    val selected = arr[4] as Set<String>
    val playback = arr[5] as PlaybackUiState
    val isExporting = arr[6] as Boolean

    val filtered = all
      .filter { item ->
        when (filter) {
          LibraryFilter.ALL -> true
          LibraryFilter.OFFLINE -> !item.isOnline
          LibraryFilter.ONLINE -> item.isOnline
        }
      }
      .filter { item ->
        query.isBlank() ||
          item.title.contains(query, ignoreCase = true) ||
          item.voiceName.contains(query, ignoreCase = true)
      }
      .let { list ->
        when (sort) {
          LibrarySort.NEWEST -> list.sortedByDescending { it.createdAtEpochMs }
          LibrarySort.NAME -> list.sortedBy { it.title.lowercase() }
          LibrarySort.DURATION -> list.sortedByDescending { it.durationMs }
        }
      }

    LibraryUiState(
      items = filtered,
      searchQuery = query,
      filter = filter,
      sort = sort,
      selectedIds = selected,
      playback = playback,
      totalBytes = all.sumOf { it.sizeBytes },
      isExporting = isExporting,
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

  fun onSearchChanged(q: String) {
    searchFlow.value = q
  }

  fun onFilterChanged(f: LibraryFilter) {
    filterFlow.value = f
  }

  fun onSortChanged(s: LibrarySort) {
    sortFlow.value = s
  }

  fun toggleSelection(id: String) {
    val cur = selectedFlow.value
    selectedFlow.value = if (id in cur) cur - id else cur + id
  }

  fun clearSelection() {
    selectedFlow.value = emptySet()
  }

  fun playItem(item: AudioLibraryItem) {
    if (uiState.value.playback.currentFilePath == item.filePath) {
      audioPlayer.togglePlayPause()
    } else {
      val visible = uiState.value.items
      val idx = visible.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
      if (visible.size > 1) {
        val tracks = visible.map {
          PlaybackTrack(
            filePath = it.filePath,
            title = it.title,
            subtitle = "${it.voiceName} · ${it.languageLabel}",
          )
        }
        audioPlayer.playQueue(tracks, startIndex = idx)
      } else {
        audioPlayer.playFile(item.filePath, item.title, "${item.voiceName} · ${item.languageLabel}")
      }
    }
  }

  fun playAll(startIndex: Int = 0) {
    val visible = uiState.value.items
    if (visible.isEmpty()) return
    val tracks = visible.map {
      PlaybackTrack(
        filePath = it.filePath,
        title = it.title,
        subtitle = "${it.voiceName} · ${it.languageLabel}",
      )
    }
    audioPlayer.playQueue(tracks, startIndex = startIndex.coerceIn(0, tracks.lastIndex))
  }

  fun playNext() = audioPlayer.playNext()

  fun playPrevious() = audioPlayer.playPrevious()

  fun setPlaybackSpeed(speed: Float) = audioPlayer.setPlaybackSpeed(speed)

  fun togglePlayPause() = audioPlayer.togglePlayPause()

  fun seekTo(ms: Long) = audioPlayer.seekTo(ms)

  fun renameItem(id: String, newTitle: String) {
    viewModelScope.launch { repository.renameItem(id, newTitle) }
  }

  fun deleteSelectedOrIds(ids: Set<String>) {
    viewModelScope.launch {
      repository.deleteItems(ids)
      selectedFlow.value = emptySet()
    }
  }

  fun undoDelete() {
    viewModelScope.launch { repository.undoLastDelete() }
  }

  fun exportItem(
    item: AudioLibraryItem,
    destUri: Uri,
    format: AudioExportFormat = AudioExportFormat.WAV,
    onDone: (Result<Unit>) -> Unit,
  ) {
    viewModelScope.launch {
      isExportingFlow.value = true
      try {
        val result = repository.exportToUri(item, destUri, format)
        onDone(result)
      } finally {
        isExportingFlow.value = false
      }
    }
  }
}
