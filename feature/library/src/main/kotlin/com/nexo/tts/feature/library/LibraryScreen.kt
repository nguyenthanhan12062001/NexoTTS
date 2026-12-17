package com.nexo.tts.feature.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.model.AudioExportFormat
import com.nexo.tts.core.model.AudioLibraryItem
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.MiniAudioPlayerBar
import com.nexo.tts.core.ui.components.formatDurationMs
import com.nexo.tts.core.ui.components.formatFileSize
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  onGoToStudio: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var showSearch by remember { mutableStateOf(false) }
  var showSortMenu by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<AudioLibraryItem?>(null) }
  var renameText by remember { mutableStateOf("") }
  var deleteConfirmIds by remember { mutableStateOf<Set<String>?>(null) }
  var exportTarget by remember { mutableStateOf<AudioLibraryItem?>(null) }
  var formatDialogTarget by remember { mutableStateOf<AudioLibraryItem?>(null) }
  var pendingExportFormat by remember { mutableStateOf(AudioExportFormat.WAV) }

  val exportedMsg = stringResource(R.string.library_exported)
  val exportFailedFmt = stringResource(R.string.library_export_failed)

  val handleExportUri: (android.net.Uri?) -> Unit = { uri ->
    val target = exportTarget
    val fmt = pendingExportFormat
    if (uri != null && target != null) {
      viewModel.exportItem(target, uri, fmt) { result ->
        scope.launch {
          val msg = if (result.isSuccess) {
            exportedMsg
          } else {
            String.format(exportFailedFmt, result.exceptionOrNull()?.message ?: "Error")
          }
          snackbarHostState.showSnackbar(msg)
        }
      }
    }
    exportTarget = null
  }

  val wavExportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument(AudioExportFormat.WAV.mimeType),
    onResult = handleExportUri,
  )
  val m4aExportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument(AudioExportFormat.M4A.mimeType),
    onResult = handleExportUri,
  )

  val deletedFmt = stringResource(R.string.library_deleted_snackbar)
  val undoLabel = stringResource(R.string.action_undo)

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Top bar or multi-select bar
      if (state.selectedIds.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = viewModel::clearSelection) {
              Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
            }
            Text(
              text = stringResource(R.string.library_selected_count, state.selectedIds.size),
              style = MaterialTheme.typography.titleSmall,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { deleteConfirmIds = state.selectedIds }) {
              Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
            }
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(stringResource(R.string.title_library), style = MaterialTheme.typography.headlineSmall)
          Row {
            IconButton(onClick = { showSearch = !showSearch }, modifier = Modifier.testTag("library_search_button")) {
              Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.library_search_hint))
            }
            Box {
              IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("library_sort_button")) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null)
              }
              DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.library_sort_newest)) },
                  onClick = { viewModel.onSortChanged(LibrarySort.NEWEST); showSortMenu = false },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.library_sort_name)) },
                  onClick = { viewModel.onSortChanged(LibrarySort.NAME); showSortMenu = false },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.library_sort_duration)) },
                  onClick = { viewModel.onSortChanged(LibrarySort.DURATION); showSortMenu = false },
                )
              }
            }
          }
        }
      }

      if (showSearch) {
        OutlinedTextField(
          value = state.searchQuery,
          onValueChange = viewModel::onSearchChanged,
          placeholder = { Text(stringResource(R.string.library_search_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("library_search_input"),
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = state.filter == LibraryFilter.ALL,
          onClick = { viewModel.onFilterChanged(LibraryFilter.ALL) },
          label = { Text(stringResource(R.string.picker_filter_all)) },
        )
        FilterChip(
          selected = state.filter == LibraryFilter.OFFLINE,
          onClick = { viewModel.onFilterChanged(LibraryFilter.OFFLINE) },
          label = { Text(stringResource(R.string.mode_offline)) },
        )
        FilterChip(
          selected = state.filter == LibraryFilter.ONLINE,
          onClick = { viewModel.onFilterChanged(LibraryFilter.ONLINE) },
          label = { Text(stringResource(R.string.mode_online)) },
        )
      }

      if (state.isExporting) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.library_exporting_m4a), style = MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }
        }
      }

      if (state.items.isEmpty()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(24.dp),
          ) {
            Icon(
              Icons.Outlined.AudioFile,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(48.dp),
            )
            Text(stringResource(R.string.library_empty_title), style = MaterialTheme.typography.titleMedium)
            Text(
              stringResource(R.string.library_empty_body),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onGoToStudio, modifier = Modifier.testTag("library_go_studio_button")) {
              Text(stringResource(R.string.library_go_studio))
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(state.items, key = { it.id }) { item ->
            val isCurrent = state.playback.currentFilePath == item.filePath
            val isPlaying = isCurrent && state.playback.isPlaying
            val isSelected = item.id in state.selectedIds
            var menuOpen by remember { mutableStateOf(false) }

            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                  onClick = {
                    if (state.selectedIds.isNotEmpty()) viewModel.toggleSelection(item.id)
                    else viewModel.playItem(item)
                  },
                  onLongClick = { viewModel.toggleSelection(item.id) },
                ),
              shape = RoundedCornerShape(14.dp),
              color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (state.selectedIds.isNotEmpty()) {
                  Checkbox(
                    checked = isSelected,
                    onCheckedChange = { viewModel.toggleSelection(item.id) },
                  )
                } else {
                  IconButton(onClick = { viewModel.playItem(item) }) {
                    Icon(
                      imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                      contentDescription = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  val dateStr = remember(item.createdAtEpochMs) {
                    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(item.createdAtEpochMs))
                  }
                  val mode = stringResource(if (item.isOnline) R.string.mode_online else R.string.mode_offline)
                  Text(
                    text = "${formatDurationMs(item.durationMs)} · $dateStr · ${item.voiceName} · $mode · ${formatFileSize(item.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                  )
                }
                Box {
                  IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = null)
                  }
                  DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.action_rename)) },
                      onClick = { menuOpen = false; renameTarget = item; renameText = item.title },
                    )
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.action_export)) },
                      onClick = {
                        menuOpen = false
                        formatDialogTarget = item
                      },
                    )
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.action_share)) },
                      onClick = {
                        menuOpen = false
                        val f = File(item.filePath)
                        if (f.isFile) {
                          val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                          val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "audio/wav"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                          }
                          runCatching {
                            context.startActivity(Intent.createChooser(intent, item.title))
                          }
                        }
                      },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                      onClick = { menuOpen = false; deleteConfirmIds = setOf(item.id) },
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (state.playback.currentFilePath != null) {
        MiniAudioPlayerBar(
          playback = state.playback,
          onTogglePlayPause = viewModel::togglePlayPause,
          onSeekTo = viewModel::seekTo,
        )
      }
    }
  }

  renameTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text(stringResource(R.string.library_rename_title)) },
      text = {
        OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true)
      },
      confirmButton = {
        Button(onClick = {
          viewModel.renameItem(target.id, renameText)
          renameTarget = null
        }) { Text(stringResource(R.string.action_save)) }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.action_cancel)) }
      },
    )
  }

  deleteConfirmIds?.let { ids ->
    AlertDialog(
      onDismissRequest = { deleteConfirmIds = null },
      title = { Text(stringResource(R.string.library_delete_confirm_title)) },
      text = { Text(stringResource(R.string.library_delete_confirm_body, ids.size)) },
      confirmButton = {
        Button(onClick = {
          val count = ids.size
          viewModel.deleteSelectedOrIds(ids)
          deleteConfirmIds = null
          scope.launch {
            val res = snackbarHostState.showSnackbar(
              message = String.format(deletedFmt, count),
              actionLabel = undoLabel,
              duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
              viewModel.undoDelete()
            }
          }
        }) { Text(stringResource(R.string.action_delete)) }
      },
      dismissButton = {
        TextButton(onClick = { deleteConfirmIds = null }) { Text(stringResource(R.string.action_cancel)) }
      },
    )
  }

  formatDialogTarget?.let { item ->
    AlertDialog(
      onDismissRequest = { formatDialogTarget = null },
      title = { Text(stringResource(R.string.export_format_title)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val safeTitle = item.title.replace(Regex("""[^\p{L}\p{N}._-]+"""), "_").trim('_').ifBlank { "nexo_audio" }
          ExportFormatOptionCard(
            title = stringResource(R.string.export_format_wav),
            subtitle = stringResource(R.string.export_format_wav_desc),
            onClick = {
              formatDialogTarget = null
              pendingExportFormat = AudioExportFormat.WAV
              exportTarget = item
              wavExportLauncher.launch("$safeTitle.wav")
            },
            modifier = Modifier.testTag("export_format_wav"),
          )
          ExportFormatOptionCard(
            title = stringResource(R.string.export_format_m4a),
            subtitle = stringResource(R.string.export_format_m4a_desc),
            onClick = {
              formatDialogTarget = null
              pendingExportFormat = AudioExportFormat.M4A
              exportTarget = item
              m4aExportLauncher.launch("$safeTitle.m4a")
            },
            modifier = Modifier.testTag("export_format_m4a"),
          )
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { formatDialogTarget = null }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@Composable
private fun ExportFormatOptionCard(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
