package com.nexo.tts.feature.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.data.AudioShareHelper
import com.nexo.tts.core.data.PreparedSharePayload
import com.nexo.tts.core.data.ShareAudioFormat
import com.nexo.tts.core.model.AudioExportFormat
import com.nexo.tts.core.model.AudioLibraryItem
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.AcousticWaveCanvas
import com.nexo.tts.core.ui.components.EqualizerPulseIcon
import com.nexo.tts.core.ui.components.MiniAudioPlayerBar
import com.nexo.tts.core.ui.components.NexoEmptyState
import com.nexo.tts.core.ui.components.NexoFilterPill
import com.nexo.tts.core.ui.components.NexoSearchField
import com.nexo.tts.core.ui.components.formatDurationMs
import com.nexo.tts.core.ui.components.formatFileSize
import com.nexo.tts.core.ui.theme.LocalNexoColors
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  onGoToStudio: () -> Unit,
  onOpenFullPlayer: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var showSearch by rememberSaveable { mutableStateOf(false) }
  var showSortMenu by remember { mutableStateOf(false) }
  var inspectedItemId by rememberSaveable { mutableStateOf<String?>(null) }
  var renameTarget by remember { mutableStateOf<AudioLibraryItem?>(null) }
  var renameText by remember { mutableStateOf("") }
  var deleteConfirmIds by remember { mutableStateOf<Set<String>?>(null) }
  var exportTarget by remember { mutableStateOf<AudioLibraryItem?>(null) }
  var formatDialogTarget by remember { mutableStateOf<AudioLibraryItem?>(null) }
  var pendingExportFormat by remember { mutableStateOf(AudioExportFormat.WAV) }

  // T2 Quick Share state (single or multi-select)
  var shareSingleTarget by remember { mutableStateOf<AudioLibraryItem?>(null) }
  var shareMultiTargets by remember { mutableStateOf<List<AudioLibraryItem>?>(null) }
  var isPreparingShare by remember { mutableStateOf(false) }
  var pendingLargeShare by remember { mutableStateOf<Triple<PreparedSharePayload, ShareAudioFormat, String>?>(null) }
  var pendingLargeShareSourceItems by remember { mutableStateOf<List<AudioLibraryItem>>(emptyList()) }

  val exportedMsg = stringResource(R.string.library_exported)
  val exportFailedFmt = stringResource(R.string.library_export_failed)
  val shareFallbackWavNotice = stringResource(R.string.share_fallback_wav)
  val shareSheetTitle = stringResource(R.string.share_sheet_title)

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
  val srtExportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument(AudioExportFormat.SRT.mimeType),
    onResult = handleExportUri,
  )

  val deletedFmt = stringResource(R.string.library_deleted_snackbar)
  val undoLabel = stringResource(R.string.action_undo)

  val shareItem: (AudioLibraryItem) -> Unit = { item ->
    shareSingleTarget = item
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(innerPadding),
    ) {
      val isTwoPane = maxWidth >= 720.dp
      val horizontalPad = if (isTwoPane) 20.dp else 16.dp

      val inspectedItem = remember(state.items, inspectedItemId, state.playback.currentFilePath) {
        state.items.firstOrNull { it.id == inspectedItemId }
          ?: state.items.firstOrNull { it.filePath == state.playback.currentFilePath }
          ?: state.items.firstOrNull()
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = horizontalPad, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (state.selectedIds.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(onClick = viewModel::clearSelection) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
              }
              Text(
                text = stringResource(R.string.library_selected_count, state.selectedIds.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = {
                  val selectedItems = state.items.filter { it.id in state.selectedIds }
                  if (selectedItems.size == 1) {
                    shareSingleTarget = selectedItems.first()
                  } else if (selectedItems.size > 1) {
                    shareMultiTargets = selectedItems
                  }
                },
                modifier = Modifier.testTag("library_multi_share_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Share,
                  contentDescription = stringResource(R.string.share_selected_cta, state.selectedIds.size),
                )
              }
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
            Column {
              Text(
                text = stringResource(R.string.title_library),
                style = MaterialTheme.typography.headlineSmall,
              )
              Text(
                text = stringResource(R.string.library_count_format, state.items.size),
                style = MaterialTheme.typography.bodySmall,
                color = LocalNexoColors.current.mutedText,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (state.items.isNotEmpty()) {
                TextButton(
                  onClick = { viewModel.playAll(0) },
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("library_play_all_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text(stringResource(R.string.library_play_all), maxLines = 1)
                }
              }
              IconButton(
                onClick = {
                  showSearch = !showSearch
                  if (!showSearch && state.searchQuery.isNotEmpty()) {
                    viewModel.onSearchChanged("")
                  }
                },
                modifier = Modifier.testTag("library_search_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Search,
                  contentDescription = stringResource(R.string.library_search_hint),
                  tint = if (showSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Box {
                IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("library_sort_button")) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = stringResource(R.string.library_sort_newest),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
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

        AnimatedVisibility(visible = showSearch) {
          NexoSearchField(
            value = state.searchQuery,
            onValueChange = viewModel::onSearchChanged,
            placeholder = stringResource(R.string.library_search_hint),
            testTag = "library_search_input",
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          NexoFilterPill(
            selected = state.filter == LibraryFilter.ALL,
            label = stringResource(R.string.picker_filter_all),
            onClick = { viewModel.onFilterChanged(LibraryFilter.ALL) },
          )
          NexoFilterPill(
            selected = state.filter == LibraryFilter.OFFLINE,
            label = stringResource(R.string.mode_offline),
            onClick = { viewModel.onFilterChanged(LibraryFilter.OFFLINE) },
          )
          NexoFilterPill(
            selected = state.filter == LibraryFilter.ONLINE,
            label = stringResource(R.string.mode_online),
            onClick = { viewModel.onFilterChanged(LibraryFilter.ONLINE) },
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
            NexoEmptyState(
              icon = Icons.Outlined.AudioFile,
              title = stringResource(R.string.library_empty_title),
              body = stringResource(R.string.library_empty_body),
              action = {
                Button(
                  onClick = onGoToStudio,
                  modifier = Modifier.heightIn(min = 48.dp).testTag("library_go_studio_button"),
                ) {
                  Text(stringResource(R.string.library_go_studio))
                }
              },
            )
          }
        } else if (isTwoPane) {
          Row(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
          ) {
            LazyColumn(
              modifier = Modifier
                .weight(0.56f)
                .fillMaxHeight(),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(state.items, key = { it.id }) { item ->
                val isCurrent = state.playback.currentFilePath == item.filePath
                val isPlaying = isCurrent && state.playback.isPlaying
                val isSelected = item.id in state.selectedIds
                val isInspected = inspectedItem?.id == item.id
                LibraryItemRow(
                  item = item,
                  isPlaying = isPlaying,
                  isCurrent = isCurrent,
                  isSelected = isSelected,
                  isInspected = isInspected,
                  inMultiSelect = state.selectedIds.isNotEmpty(),
                  onClick = {
                    if (state.selectedIds.isNotEmpty()) {
                      viewModel.toggleSelection(item.id)
                    } else {
                      inspectedItemId = item.id
                      viewModel.playItem(item)
                    }
                  },
                  onLongClick = { viewModel.toggleSelection(item.id) },
                  onPlayClick = {
                    inspectedItemId = item.id
                    viewModel.playItem(item)
                  },
                  onRenameClick = { renameTarget = item; renameText = item.title },
                  onExportClick = { formatDialogTarget = item },
                  onShareClick = { shareItem(item) },
                  onDeleteClick = { deleteConfirmIds = setOf(item.id) },
                )
              }
            }

            LibraryInspectorPane(
              item = inspectedItem,
              playback = state.playback,
              onPlayItem = { item ->
                inspectedItemId = item.id
                viewModel.playItem(item)
              },
              onTogglePlayPause = viewModel::togglePlayPause,
              onSeekTo = viewModel::seekTo,
              onOpenFullPlayer = onOpenFullPlayer,
              onExport = { formatDialogTarget = it },
              onShare = shareItem,
              onRename = { renameTarget = it; renameText = it.title },
              onDelete = { deleteConfirmIds = setOf(it.id) },
              modifier = Modifier
                .weight(0.44f)
                .fillMaxHeight(),
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(state.items, key = { it.id }) { item ->
              val isCurrent = state.playback.currentFilePath == item.filePath
              val isPlaying = isCurrent && state.playback.isPlaying
              val isSelected = item.id in state.selectedIds
              LibraryItemRow(
                item = item,
                isPlaying = isPlaying,
                isCurrent = isCurrent,
                isSelected = isSelected,
                isInspected = false,
                inMultiSelect = state.selectedIds.isNotEmpty(),
                onClick = {
                  if (state.selectedIds.isNotEmpty()) {
                    viewModel.toggleSelection(item.id)
                  } else {
                    viewModel.playItem(item)
                  }
                },
                onLongClick = { viewModel.toggleSelection(item.id) },
                onPlayClick = { viewModel.playItem(item) },
                onRenameClick = { renameTarget = item; renameText = item.title },
                onExportClick = { formatDialogTarget = item },
                onShareClick = { shareItem(item) },
                onDeleteClick = { deleteConfirmIds = setOf(item.id) },
              )
            }
          }
        }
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
          if (!item.srtFilePath.isNullOrBlank() && File(item.srtFilePath!!).isFile) {
            ExportFormatOptionCard(
              title = stringResource(R.string.action_export_srt),
              subtitle = "SubRip (.srt) · UTF-8",
              onClick = {
                formatDialogTarget = null
                pendingExportFormat = AudioExportFormat.SRT
                exportTarget = item
                srtExportLauncher.launch("$safeTitle.srt")
              },
              modifier = Modifier.testTag("export_format_srt"),
            )
          }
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

  // T2 Quick Share Sheet (single item)
  shareSingleTarget?.let { item ->
    val hasSrt = !item.srtFilePath.isNullOrBlank() && File(item.srtFilePath!!).isFile
    LibraryShareOptionsSheet(
      title = item.title,
      hasSrt = hasSrt,
      isPreparing = isPreparingShare,
      onConfirm = { format, includeSrt ->
        scope.launch {
          isPreparingShare = true
          val srtFile = if (includeSrt && hasSrt) File(item.srtFilePath!!) else null
          val res = AudioShareHelper.prepareSingle(
            context = context,
            sourceWavFile = File(item.filePath),
            preferredFormat = format,
            srtFile = srtFile,
            displayTitle = item.title,
          )
          isPreparingShare = false
          res.onSuccess { payload ->
            if (payload.fellBackToWav) {
              snackbarHostState.showSnackbar(shareFallbackWavNotice)
            }
            if (payload.exceedsSizeWarning) {
              shareSingleTarget = null
              pendingLargeShareSourceItems = listOf(item)
              pendingLargeShare = Triple(payload, format, item.title)
            } else {
              shareSingleTarget = null
              AudioShareHelper.launchShareChooser(context, payload, item.title)
            }
          }.onFailure { err ->
            shareSingleTarget = null
            snackbarHostState.showSnackbar(err.message ?: "Chia sẻ thất bại.")
          }
        }
      },
      onDismiss = { if (!isPreparingShare) shareSingleTarget = null },
    )
  }

  // T2 Quick Share Sheet (multi-select ACTION_SEND_MULTIPLE)
  shareMultiTargets?.let { items ->
    LibraryShareOptionsSheet(
      title = stringResource(R.string.share_selected_cta, items.size),
      hasSrt = false,
      isPreparing = isPreparingShare,
      onConfirm = { format, _ ->
        scope.launch {
          isPreparingShare = true
          val res = AudioShareHelper.prepareMultiple(
            context = context,
            sourceFiles = items.map { File(it.filePath) to it.title },
            preferredFormat = format,
          )
          isPreparingShare = false
          res.onSuccess { payload ->
            if (payload.fellBackToWav) {
              snackbarHostState.showSnackbar(shareFallbackWavNotice)
            }
            if (payload.exceedsSizeWarning) {
              shareMultiTargets = null
              pendingLargeShareSourceItems = items
              pendingLargeShare = Triple(payload, format, shareSheetTitle)
            } else {
              shareMultiTargets = null
              viewModel.clearSelection()
              AudioShareHelper.launchShareChooser(context, payload, shareSheetTitle)
            }
          }.onFailure { err ->
            shareMultiTargets = null
            snackbarHostState.showSnackbar(err.message ?: "Chia sẻ thất bại.")
          }
        }
      },
      onDismiss = { if (!isPreparingShare) shareMultiTargets = null },
    )
  }

  pendingLargeShare?.let { (payload, originalFormat, chooserTitle) ->
    val canSwitchToM4a = originalFormat == ShareAudioFormat.WAV && !payload.fellBackToWav
    AlertDialog(
      onDismissRequest = { pendingLargeShare = null },
      title = { Text(stringResource(R.string.share_large_warning_title, payload.totalBytes / (1024.0 * 1024.0))) },
      text = { Text(stringResource(R.string.share_large_warning_body)) },
      confirmButton = {
        if (canSwitchToM4a) {
          Button(onClick = {
            val targets = pendingLargeShareSourceItems
            pendingLargeShare = null
            scope.launch {
              val res = if (targets.size == 1) {
                AudioShareHelper.prepareSingle(
                  context = context,
                  sourceWavFile = File(targets.first().filePath),
                  preferredFormat = ShareAudioFormat.M4A,
                  displayTitle = targets.first().title,
                )
              } else {
                AudioShareHelper.prepareMultiple(
                  context = context,
                  sourceFiles = targets.map { File(it.filePath) to it.title },
                  preferredFormat = ShareAudioFormat.M4A,
                )
              }
              res.onSuccess { converted ->
                viewModel.clearSelection()
                AudioShareHelper.launchShareChooser(context, converted, chooserTitle)
              }
            }
          }) {
            Text(stringResource(R.string.share_switch_m4a))
          }
        } else {
          Button(onClick = {
            pendingLargeShare = null
            viewModel.clearSelection()
            AudioShareHelper.launchShareChooser(context, payload, chooserTitle)
          }) {
            Text(stringResource(R.string.share_anyway))
          }
        }
      },
      dismissButton = {
        TextButton(onClick = {
          if (canSwitchToM4a) {
            pendingLargeShare = null
            viewModel.clearSelection()
            AudioShareHelper.launchShareChooser(context, payload, chooserTitle)
          } else {
            pendingLargeShare = null
          }
        }) {
          Text(stringResource(if (canSwitchToM4a) R.string.share_anyway else R.string.action_cancel))
        }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryShareOptionsSheet(
  title: String,
  hasSrt: Boolean,
  isPreparing: Boolean,
  onConfirm: (format: ShareAudioFormat, includeSrt: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedFormat by remember { mutableStateOf(ShareAudioFormat.M4A) }
  var includeSrt by remember { mutableStateOf(false) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.share_sheet_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = title,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable { selectedFormat = ShareAudioFormat.M4A },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RadioButton(
          selected = selectedFormat == ShareAudioFormat.M4A,
          onClick = { selectedFormat = ShareAudioFormat.M4A },
        )
        Text(stringResource(R.string.share_format_m4a), style = MaterialTheme.typography.bodyMedium)
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable { selectedFormat = ShareAudioFormat.WAV },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RadioButton(
          selected = selectedFormat == ShareAudioFormat.WAV,
          onClick = { selectedFormat = ShareAudioFormat.WAV },
        )
        Text(stringResource(R.string.share_format_wav), style = MaterialTheme.typography.bodyMedium)
      }
      if (hasSrt) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { includeSrt = !includeSrt },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = includeSrt, onCheckedChange = { includeSrt = it })
          Text(stringResource(R.string.share_include_srt), style = MaterialTheme.typography.bodyMedium)
        }
      }
      Button(
        onClick = { onConfirm(selectedFormat, includeSrt) },
        enabled = !isPreparing,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("library_share_confirm_button"),
      ) {
        if (isPreparing) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.share_preparing))
        } else {
          Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.action_share))
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryItemRow(
  item: AudioLibraryItem,
  isPlaying: Boolean,
  isCurrent: Boolean,
  isSelected: Boolean,
  isInspected: Boolean,
  inMultiSelect: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onPlayClick: () -> Unit,
  onRenameClick: () -> Unit,
  onExportClick: () -> Unit,
  onShareClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  var menuOpen by remember { mutableStateOf(false) }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      ),
    shape = RoundedCornerShape(16.dp),
    color = when {
      isSelected -> MaterialTheme.colorScheme.primaryContainer
      isInspected || isCurrent -> MaterialTheme.colorScheme.surfaceContainerHigh
      else -> MaterialTheme.colorScheme.surface
    },
    border = BorderStroke(
      width = if (isInspected || isCurrent) 1.5.dp else 1.dp,
      color = if (isInspected || isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
    ),
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (inMultiSelect) {
        Checkbox(
          checked = isSelected,
          onCheckedChange = { onLongClick() },
        )
      } else {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onPlayClick),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
              modifier = Modifier.size(24.dp),
            )
          }
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (isCurrent) {
            EqualizerPulseIcon(isPlaying = isPlaying)
          }
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
        }
        val mode = stringResource(if (item.isOnline) R.string.mode_online else R.string.mode_offline)
        Text(
          text = "${item.voiceName} · ${formatDurationMs(item.durationMs)} · $mode",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box {
        IconButton(onClick = { menuOpen = true }) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = item.title,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_rename)) },
            onClick = { menuOpen = false; onRenameClick() },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_export)) },
            onClick = { menuOpen = false; onExportClick() },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_share)) },
            onClick = { menuOpen = false; onShareClick() },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
            onClick = { menuOpen = false; onDeleteClick() },
          )
        }
      }
    }
  }
}

@Composable
private fun LibraryInspectorPane(
  item: AudioLibraryItem?,
  playback: com.nexo.tts.core.nativetts.PlaybackUiState,
  onPlayItem: (AudioLibraryItem) -> Unit,
  onTogglePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onOpenFullPlayer: () -> Unit,
  onExport: (AudioLibraryItem) -> Unit,
  onShare: (AudioLibraryItem) -> Unit,
  onRename: (AudioLibraryItem) -> Unit,
  onDelete: (AudioLibraryItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    if (item == null) {
      Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        NexoEmptyState(
          icon = Icons.Outlined.AudioFile,
          title = stringResource(R.string.library_inspector_empty_title),
          body = stringResource(R.string.library_inspector_empty_body),
        )
      }
    } else {
      val isCurrent = playback.currentFilePath == item.filePath
      val isPlaying = isCurrent && playback.isPlaying
      val dateStr = remember(item.createdAtEpochMs) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(item.createdAtEpochMs))
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(16.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (isCurrent) {
            Spacer(Modifier.width(8.dp))
            EqualizerPulseIcon(isPlaying = isPlaying)
          }
        }

        if (isCurrent) {
          MiniAudioPlayerBar(
            playback = playback,
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onOpenFullPlayer = onOpenFullPlayer,
          )
        } else {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              AcousticWaveCanvas(
                isActive = false,
                barCount = 32,
                modifier = Modifier.fillMaxWidth().height(42.dp),
              )
              Button(
                onClick = { onPlayItem(item) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_play))
              }
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val mode = stringResource(if (item.isOnline) R.string.mode_online else R.string.mode_offline)
            InspectorMetaRow(stringResource(R.string.library_inspector_voice), "${item.voiceName} · $mode")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InspectorMetaRow(stringResource(R.string.library_inspector_duration), formatDurationMs(item.durationMs), mono = true)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InspectorMetaRow(stringResource(R.string.library_inspector_size), formatFileSize(item.sizeBytes), mono = true)
            if (item.tokensUsed > 0) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              InspectorMetaRow(stringResource(R.string.library_inspector_tokens), item.tokensUsed.toString(), mono = true)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InspectorMetaRow(stringResource(R.string.library_inspector_created), dateStr, mono = true)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { onExport(item) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_export), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = { onShare(item) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_share), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TextButton(
            onClick = { onRename(item) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_rename))
          }
          TextButton(
            onClick = { onDelete(item) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}

@Composable
private fun InspectorMetaRow(
  label: String,
  value: String,
  mono: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = if (mono) NexoMonoTextStyle else MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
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
      .heightIn(min = 56.dp)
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
