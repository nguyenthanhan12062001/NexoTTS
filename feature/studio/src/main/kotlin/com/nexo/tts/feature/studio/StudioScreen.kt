package com.nexo.tts.feature.studio

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.data.AudioShareHelper
import com.nexo.tts.core.data.PreparedSharePayload
import com.nexo.tts.core.data.ShareAudioFormat
import com.nexo.tts.core.model.BatchTextSplitter
import com.nexo.tts.core.model.CloneTuningPreset
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.QuickTagSpec
import com.nexo.tts.core.model.SynthesisState
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.AcousticWaveCanvas
import com.nexo.tts.core.ui.components.MiniAudioPlayerBar
import com.nexo.tts.core.ui.components.NexoBrandWaveformMark
import com.nexo.tts.core.ui.components.NexoVoiceAvatar
import com.nexo.tts.core.ui.components.NexoWordmark
import com.nexo.tts.core.ui.components.OfflineOnlineSegmentedSwitch
import com.nexo.tts.core.ui.components.VoiceParameterSliderRow
import com.nexo.tts.core.ui.theme.LocalNexoColors
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
  viewModel: StudioViewModel,
  hasUpdateBadge: Boolean,
  hapticsEnabled: Boolean,
  onOpenSettings: () -> Unit,
  onOpenVoicePicker: () -> Unit,
  onOpenModels: () -> Unit,
  onOpenOnlineConfig: () -> Unit,
  onOpenPronunciationDict: () -> Unit,
  onOpenDocumentReader: () -> Unit = {},
  onOpenVoiceCloning: () -> Unit = {},
  onOpenDialogueScript: () -> Unit = {},
  onOpenNowPlaying: () -> Unit = {},
  onRequestNotificationPermission: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val clipboard = LocalClipboardManager.current
  val focusManager = LocalFocusManager.current
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()

  var controlsExpanded by rememberSaveable { mutableStateOf(false) }
  var editorExpandedFullscreen by rememberSaveable { mutableStateOf(false) }
  var showClearConfirm by remember { mutableStateOf(false) }
  var showReplaceConfirm by remember { mutableStateOf(false) }
  var showQueueSheet by remember { mutableStateOf(false) }
  var pendingBatchSplitParts by remember { mutableStateOf<Int?>(null) }

  // T2 Share state
  var shareTargetWavPath by remember { mutableStateOf<String?>(null) }
  var isPreparingShare by remember { mutableStateOf(false) }
  var pendingLargeShare by remember { mutableStateOf<Pair<PreparedSharePayload, ShareAudioFormat>?>(null) }

  // Cursor-aware TextFieldValue + 1-level undo stack synced with ViewModel text
  var textFieldValue by remember {
    mutableStateOf(TextFieldValue(text = state.text, selection = TextRange(state.text.length)))
  }
  var undoSnapshot by remember { mutableStateOf<TextFieldValue?>(null) }
  LaunchedEffect(state.text) {
    if (textFieldValue.text != state.text) {
      textFieldValue = TextFieldValue(text = state.text, selection = TextRange(state.text.length))
    }
  }
  val updateEditorValue: (TextFieldValue) -> Unit = { next ->
    val clippedText = next.text.take(20_000)
    val clampedSel = TextRange(
      next.selection.start.coerceIn(0, clippedText.length),
      next.selection.end.coerceIn(0, clippedText.length),
    )
    textFieldValue = next.copy(text = clippedText, selection = clampedSel)
    if (clippedText != state.text) {
      viewModel.onTextChanged(clippedText)
    }
  }
  val insertQuickTag: (QuickTagSpec) -> Unit = { spec ->
    undoSnapshot = textFieldValue
    val updated = applyQuickTagToTextFieldValue(textFieldValue, spec)
    updateEditorValue(updated)
  }
  val undoEditorEdit: () -> Unit = {
    undoSnapshot?.let { prev ->
      undoSnapshot = null
      updateEditorValue(prev)
    }
  }

  val presetSavedTemplate = stringResource(R.string.preset_saved_notice)
  val presetUpdatedTemplate = stringResource(R.string.preset_updated_notice)
  val queueEnqueuedNotice = stringResource(R.string.queue_enqueued_notice)
  val shareFallbackWavNotice = stringResource(R.string.share_fallback_wav)
  val activeQueueCount = state.queueJobs.count { it.isActive }

  val requestEnqueueCurrent: () -> Unit = {
    val raw = state.text.trim()
    if (raw.isNotEmpty()) {
      onRequestNotificationPermission()
      val splitParts = BatchTextSplitter.split(raw)
      if (splitParts.size > 1) {
        pendingBatchSplitParts = splitParts.size
      } else {
        viewModel.enqueueCurrentText(splitBatches = false, enqueuedNotice = queueEnqueuedNotice)
      }
    }
  }

  val txtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      viewModel.importDocumentFromUri(uri)
    }
  }
  val ggufRefImportedTemplate = stringResource(R.string.control_gguf_ref_imported)
  val ggufJsonPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      viewModel.importGgufReferenceJson(uri, ggufRefImportedTemplate)
    }
  }
  val openGgufJsonPicker: () -> Unit = {
    ggufJsonPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
  }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearSnackbar()
    }
  }

  val openDocPicker: () -> Unit = {
    txtPicker.launch(
      arrayOf(
        "text/plain",
        "text/markdown",
        "application/epub+zip",
        "application/pdf",
        "text/*",
        "application/octet-stream",
      ),
    )
  }

  val onClearClick: () -> Unit = {
    if (state.text.isNotBlank()) {
      if (!state.lastGeneratedSavedToLibrary || state.synthesisState == SynthesisState.Ready) {
        showClearConfirm = true
      } else {
        viewModel.onTextChanged("")
      }
    }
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
        .padding(innerPadding)
        .imePadding(),
    ) {
      val isTwoPane = maxWidth >= 720.dp
      val isCompactHeight = maxHeight < 480.dp
      val preferredPhoneEditorHeight = (maxHeight * 0.42f).coerceIn(170.dp, 340.dp)

      if (isTwoPane) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          StudioHeaderBar(
            isOnline = state.isOnlineMode,
            hasUpdateBadge = hasUpdateBadge,
            clonedCount = state.clonedVoices.size,
            activeQueueCount = activeQueueCount,
            onOpenQueue = { showQueueSheet = true },
            onOpenVoiceCloning = onOpenVoiceCloning,
            onOpenDialogueScript = onOpenDialogueScript,
            onToggleOnlineMode = { viewModel.onSelectOnlineMode(!state.isOnlineMode) },
            onOpenSettings = onOpenSettings,
          )

          Row(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
          ) {
            val leftModifier = Modifier
              .weight(0.58f)
              .fillMaxHeight()
              .let { if (isCompactHeight) it.verticalScroll(rememberScrollState()) else it }

            Column(
              modifier = leftModifier,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              StudioDocumentBanner(
                state = state,
                onOpenDocumentReader = onOpenDocumentReader,
              )
              StudioEditorCard(
                state = state,
                textFieldValue = textFieldValue,
                canUndo = undoSnapshot != null,
                onTextFieldValueChange = updateEditorValue,
                onInsertQuickTag = insertQuickTag,
                onUndoEdit = undoEditorEdit,
                viewModel = viewModel,
                clipboard = clipboard,
                onOpenDocPicker = openDocPicker,
                onOpenDocumentReader = onOpenDocumentReader,
                onClearClick = onClearClick,
                onExpandFullscreen = { editorExpandedFullscreen = true },
                expandToFill = !isCompactHeight,
                preferredHeight = preferredPhoneEditorHeight,
                modifier = if (isCompactHeight) {
                  Modifier.fillMaxWidth()
                } else {
                  Modifier.weight(1f).fillMaxWidth()
                },
              )
              StudioSynthesisActionSection(
                state = state,
                viewModel = viewModel,
                selectionStart = textFieldValue.selection.start,
                selectionEnd = textFieldValue.selection.end,
                focusManager = focusManager,
                hapticsEnabled = hapticsEnabled,
                haptic = haptic,
                onRequestReplaceConfirm = { showReplaceConfirm = true },
                onRequestEnqueue = requestEnqueueCurrent,
              )
            }

            Column(
              modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              OfflineOnlineSegmentedSwitch(
                isOnline = state.isOnlineMode,
                onSelectOnline = viewModel::onSelectOnlineMode,
              )
              StudioVoiceSummaryRow(
                state = state,
                onOpenVoicePicker = onOpenVoicePicker,
                onToggleFavorite = { viewModel.onToggleFavorite(state.selectedVoice.id) },
                onPreviewVoice = { previewText -> viewModel.generateSpeech(previewText) },
              )
              SpeechPresetBar(
                presets = state.speechPresets,
                activePresetId = state.activeSpeechPresetId,
                isActivePresetModified = state.isActivePresetModified,
                hasHiddenBuiltIns = state.hasHiddenBuiltInPresets,
                currentVoiceName = state.selectedVoice.name,
                onSelectPreset = viewModel::applySpeechPreset,
                onSaveNewPreset = { name, attach ->
                  viewModel.saveNewSpeechPreset(name, attach, presetSavedTemplate)
                },
                onUpdateActivePreset = { viewModel.updateActiveSpeechPreset(presetUpdatedTemplate) },
                onRenamePreset = viewModel::renameSpeechPreset,
                onDeleteOrHidePreset = viewModel::deleteOrHideSpeechPreset,
                onRestoreDefaults = viewModel::restoreDefaultSpeechPresets,
              )
              StudioVoiceControlsCard(
                state = state,
                viewModel = viewModel,
                controlsExpanded = controlsExpanded,
                onToggleExpanded = { controlsExpanded = !controlsExpanded },
                onOpenPronunciationDict = onOpenPronunciationDict,
                onOpenVoiceCloning = onOpenVoiceCloning,
                onPickGgufReferenceJson = openGgufJsonPicker,
              )
              StudioAcousticConsolePanel(
                state = state,
                viewModel = viewModel,
                context = context,
                alwaysShowMonitor = true,
                onOpenModels = onOpenModels,
                onOpenOnlineConfig = onOpenOnlineConfig,
                onOpenNowPlaying = onOpenNowPlaying,
                onRequestShare = { wavPath -> shareTargetWavPath = wavPath },
              )
            }
          }
        }
      } else {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(
            modifier = Modifier
              .widthIn(max = 680.dp)
              .fillMaxSize()
              .padding(horizontal = 16.dp, vertical = 10.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            StudioHeaderBar(
              isOnline = state.isOnlineMode,
              hasUpdateBadge = hasUpdateBadge,
              clonedCount = state.clonedVoices.size,
              activeQueueCount = activeQueueCount,
              onOpenQueue = { showQueueSheet = true },
              onOpenVoiceCloning = onOpenVoiceCloning,
              onOpenDialogueScript = onOpenDialogueScript,
              onToggleOnlineMode = { viewModel.onSelectOnlineMode(!state.isOnlineMode) },
              onOpenSettings = onOpenSettings,
            )

            StudioEditorCard(
              state = state,
              textFieldValue = textFieldValue,
              canUndo = undoSnapshot != null,
              onTextFieldValueChange = updateEditorValue,
              onInsertQuickTag = insertQuickTag,
              onUndoEdit = undoEditorEdit,
              viewModel = viewModel,
              clipboard = clipboard,
              onOpenDocPicker = openDocPicker,
              onOpenDocumentReader = onOpenDocumentReader,
              onClearClick = onClearClick,
              onExpandFullscreen = { editorExpandedFullscreen = true },
              expandToFill = false,
              preferredHeight = preferredPhoneEditorHeight,
            )

            StudioDocumentBanner(
              state = state,
              onOpenDocumentReader = onOpenDocumentReader,
            )

            StudioVoiceSummaryRow(
              state = state,
              onOpenVoicePicker = onOpenVoicePicker,
              onToggleFavorite = { viewModel.onToggleFavorite(state.selectedVoice.id) },
              onPreviewVoice = { previewText -> viewModel.generateSpeech(previewText) },
            )

            SpeechPresetBar(
              presets = state.speechPresets,
              activePresetId = state.activeSpeechPresetId,
              isActivePresetModified = state.isActivePresetModified,
              hasHiddenBuiltIns = state.hasHiddenBuiltInPresets,
              currentVoiceName = state.selectedVoice.name,
              onSelectPreset = viewModel::applySpeechPreset,
              onSaveNewPreset = { name, attach ->
                viewModel.saveNewSpeechPreset(name, attach, presetSavedTemplate)
              },
              onUpdateActivePreset = { viewModel.updateActiveSpeechPreset(presetUpdatedTemplate) },
              onRenamePreset = viewModel::renameSpeechPreset,
              onDeleteOrHidePreset = viewModel::deleteOrHideSpeechPreset,
              onRestoreDefaults = viewModel::restoreDefaultSpeechPresets,
            )

            StudioVoiceControlsCard(
              state = state,
              viewModel = viewModel,
              controlsExpanded = controlsExpanded,
              onToggleExpanded = { controlsExpanded = !controlsExpanded },
              onOpenPronunciationDict = onOpenPronunciationDict,
              onOpenVoiceCloning = onOpenVoiceCloning,
              onPickGgufReferenceJson = openGgufJsonPicker,
            )

            StudioSynthesisActionSection(
              state = state,
              viewModel = viewModel,
              selectionStart = textFieldValue.selection.start,
              selectionEnd = textFieldValue.selection.end,
              focusManager = focusManager,
              hapticsEnabled = hapticsEnabled,
              haptic = haptic,
              onRequestReplaceConfirm = { showReplaceConfirm = true },
              onRequestEnqueue = requestEnqueueCurrent,
            )

            StudioAcousticConsolePanel(
              state = state,
              viewModel = viewModel,
              context = context,
              alwaysShowMonitor = false,
              onOpenModels = onOpenModels,
              onOpenOnlineConfig = onOpenOnlineConfig,
              onOpenNowPlaying = onOpenNowPlaying,
              onRequestShare = { wavPath -> shareTargetWavPath = wavPath },
            )

            Spacer(Modifier.height(4.dp))
          }
        }
      }
    }
  }

  if (editorExpandedFullscreen) {
    FullscreenTextEditorDialog(
      textFieldValue = textFieldValue,
      onValueChange = updateEditorValue,
      engine = state.selectedVoice.engine,
      isOnline = state.selectedVoice.isOnline,
      highlightTags = state.highlightTagsInEditor,
      canUndo = undoSnapshot != null,
      onInsertQuickTag = insertQuickTag,
      onUndoEdit = undoEditorEdit,
      statsText = "${state.tokenEstimate.characters} · ~${state.tokenEstimate.estimatedTokens} ${state.tokenEstimate.billingUnitLabel} · ${state.tokenEstimate.chunkCount}",
      onPaste = {
        val clip = clipboard.getText()?.text
        if (!clip.isNullOrBlank()) {
          val next = if (state.text.isBlank()) clip else "${state.text}\n$clip"
          updateEditorValue(TextFieldValue(next, TextRange(next.length)))
        }
      },
      onDismiss = { editorExpandedFullscreen = false },
    )
  }

  if (showQueueSheet) {
    SynthesisQueueBottomSheet(
      jobs = state.queueJobs,
      onlyWhileCharging = state.queueOnlyWhileCharging,
      onToggleOnlyWhileCharging = viewModel::setQueueOnlyWhileCharging,
      onResumeAll = {
        onRequestNotificationPermission()
        viewModel.resumeAllPausedQueueJobs()
      },
      onRetryOrResumeJob = { id ->
        onRequestNotificationPermission()
        viewModel.retryOrResumeQueueJob(id)
      },
      onCancelJob = viewModel::cancelQueueJob,
      onClearCompleted = viewModel::clearCompletedQueueJobs,
      onDismiss = { showQueueSheet = false },
    )
  }

  pendingBatchSplitParts?.let { parts ->
    BatchSplitConfirmDialog(
      charCount = state.text.trim().length,
      partCount = parts,
      onSplitConfirm = {
        pendingBatchSplitParts = null
        viewModel.enqueueCurrentText(splitBatches = true, enqueuedNotice = queueEnqueuedNotice)
      },
      onKeepSingle = {
        pendingBatchSplitParts = null
        viewModel.enqueueCurrentText(splitBatches = false, enqueuedNotice = queueEnqueuedNotice)
      },
      onDismiss = { pendingBatchSplitParts = null },
    )
  }

  shareTargetWavPath?.let { wavPath ->
    QuickShareOptionsSheet(
      hasSrt = state.hasLastSubtitles,
      isPreparing = isPreparingShare,
      onConfirmShare = { format, includeSrt ->
        coroutineScope.launch {
          isPreparingShare = true
          val srtFile = if (includeSrt) viewModel.exportTempSrtFile() else null
          val res = AudioShareHelper.prepareSingle(
            context = context,
            sourceWavFile = File(wavPath),
            preferredFormat = format,
            srtFile = srtFile,
          )
          isPreparingShare = false
          res.onSuccess { payload ->
            if (payload.fellBackToWav) {
              viewModel.showSnackbarMessage(shareFallbackWavNotice)
            }
            if (payload.exceedsSizeWarning) {
              shareTargetWavPath = null
              pendingLargeShare = payload to format
            } else {
              shareTargetWavPath = null
              AudioShareHelper.launchShareChooser(context, payload, state.selectedVoice.name)
            }
          }.onFailure { err ->
            shareTargetWavPath = null
            viewModel.showSnackbarMessage(err.message ?: "Chia sẻ thất bại.")
          }
        }
      },
      onDismiss = { if (!isPreparingShare) shareTargetWavPath = null },
    )
  }

  pendingLargeShare?.let { (payload, originalFormat) ->
    LargeShareWarningDialog(
      sizeMb = payload.totalBytes / (1024.0 * 1024.0),
      canSwitchToM4a = originalFormat == ShareAudioFormat.WAV && !payload.fellBackToWav,
      onSwitchToM4a = {
        val currentResult = state.synthesisState as? SynthesisState.Success
        pendingLargeShare = null
        if (currentResult != null) {
          coroutineScope.launch {
            val res = AudioShareHelper.prepareSingle(
              context = context,
              sourceWavFile = File(currentResult.outputPath),
              preferredFormat = ShareAudioFormat.M4A,
            )
            res.onSuccess { converted ->
              AudioShareHelper.launchShareChooser(context, converted, state.selectedVoice.name)
            }
          }
        }
      },
      onShareAnyway = {
        pendingLargeShare = null
        AudioShareHelper.launchShareChooser(context, payload, state.selectedVoice.name)
      },
      onDismiss = { pendingLargeShare = null },
    )
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text(stringResource(R.string.studio_clear_confirm_title)) },
      text = { Text(stringResource(R.string.studio_clear_confirm_body)) },
      confirmButton = {
        Button(onClick = {
          showClearConfirm = false
          viewModel.onTextChanged("")
        }) { Text(stringResource(R.string.action_delete)) }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
      },
    )
  }

  if (showReplaceConfirm) {
    AlertDialog(
      onDismissRequest = { showReplaceConfirm = false },
      title = { Text(stringResource(R.string.studio_replace_confirm_title)) },
      text = { Text(stringResource(R.string.studio_replace_confirm_body)) },
      confirmButton = {
        Button(onClick = {
          showReplaceConfirm = false
          viewModel.generateSpeech()
        }) { Text(stringResource(R.string.action_ok)) }
      },
      dismissButton = {
        TextButton(onClick = { showReplaceConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
      },
    )
  }
}

@Composable
private fun StudioHeaderBar(
  isOnline: Boolean,
  hasUpdateBadge: Boolean,
  clonedCount: Int,
  activeQueueCount: Int,
  onOpenQueue: () -> Unit,
  onOpenVoiceCloning: () -> Unit,
  onOpenDialogueScript: () -> Unit,
  onToggleOnlineMode: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val nexoColors = LocalNexoColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      NexoBrandWaveformMark(size = 24.dp)
      NexoWordmark()
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      IconButton(
        onClick = onOpenQueue,
        modifier = Modifier.testTag("studio_header_queue_button"),
      ) {
        BadgedBox(
          badge = {
            if (activeQueueCount > 0) {
              Badge { Text(activeQueueCount.toString()) }
            }
          },
        ) {
          Icon(
            imageVector = Icons.Rounded.QueueMusic,
            contentDescription = stringResource(R.string.queue_title),
            tint = if (activeQueueCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      IconButton(
        onClick = onOpenDialogueScript,
        modifier = Modifier.testTag("studio_header_dialogue_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Forum,
          contentDescription = stringResource(R.string.title_dialogue_script),
          tint = MaterialTheme.colorScheme.primary,
        )
      }
      Surface(
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .heightIn(min = 38.dp)
          .clip(RoundedCornerShape(20.dp))
          .clickable(onClick = onOpenVoiceCloning)
          .testTag("studio_header_clone_button"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.RecordVoiceOver,
            contentDescription = stringResource(R.string.title_voice_cloning),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = if (clonedCount > 0) {
              "${stringResource(R.string.studio_clone_pill)} ($clonedCount)"
            } else {
              stringResource(R.string.studio_clone_pill)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
          )
        }
      }
      Surface(
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .heightIn(min = 38.dp)
          .clip(RoundedCornerShape(20.dp))
          .clickable(onClick = onToggleOnlineMode)
          .testTag("studio_mode_pill"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
          1.dp,
          if (isOnline) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else nexoColors.success.copy(alpha = 0.4f),
        ),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (isOnline) {
            Icon(
              imageVector = Icons.Filled.Cloud,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(15.dp),
            )
          } else {
            Surface(
              shape = CircleShape,
              color = nexoColors.success,
              modifier = Modifier.size(8.dp),
            ) {}
          }
          Text(
            text = if (isOnline) {
              "${stringResource(R.string.mode_online)} · ${stringResource(R.string.badge_beta)}"
            } else {
              stringResource(R.string.mode_offline)
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (isOnline) MaterialTheme.colorScheme.primary else nexoColors.success,
            maxLines = 1,
          )
        }
      }
      IconButton(
        onClick = onOpenSettings,
        modifier = Modifier.testTag("studio_settings_button"),
      ) {
        BadgedBox(badge = { if (hasUpdateBadge) Badge() }) {
          Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = stringResource(R.string.cd_settings),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun StudioDocumentBanner(
  state: StudioUiState,
  onOpenDocumentReader: () -> Unit,
) {
  if (state.isExtractingDocument) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.reader_importing), style = MaterialTheme.typography.labelLarge)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    }
  }

  state.documentSession?.let { session ->
    val idx = session.clampedChunkIndex
    val total = session.totalChunks.coerceAtLeast(1)
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpenDocumentReader)
        .testTag("studio_document_banner"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.MenuBook,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${session.sourceType.label} · ${session.title}",
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(
              R.string.reader_progress_format,
              idx + 1,
              total,
              (session.progressFraction * 100f).roundToInt(),
            ),
            style = NexoMonoTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Icon(
          imageVector = Icons.Filled.ChevronRight,
          contentDescription = stringResource(R.string.reader_open_full),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun StudioEditorCard(
  state: StudioUiState,
  textFieldValue: TextFieldValue,
  canUndo: Boolean,
  onTextFieldValueChange: (TextFieldValue) -> Unit,
  onInsertQuickTag: (QuickTagSpec) -> Unit,
  onUndoEdit: () -> Unit,
  viewModel: StudioViewModel,
  clipboard: ClipboardManager,
  onOpenDocPicker: () -> Unit,
  onOpenDocumentReader: () -> Unit,
  onClearClick: () -> Unit,
  onExpandFullscreen: () -> Unit,
  expandToFill: Boolean,
  preferredHeight: Dp,
  modifier: Modifier = Modifier,
) {
  val tagVisualTransformation = rememberSpeechTagVisualTransformation(state.highlightTagsInEditor)

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = if (expandToFill) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
      Box(
        modifier = if (expandToFill) {
          Modifier.weight(1f).fillMaxWidth()
        } else {
          Modifier.fillMaxWidth().heightIn(min = preferredHeight, max = (preferredHeight + 80.dp))
        },
      ) {
        OutlinedTextField(
          value = textFieldValue,
          onValueChange = onTextFieldValueChange,
          visualTransformation = tagVisualTransformation,
          textStyle = MaterialTheme.typography.bodyLarge,
          placeholder = {
            Text(
              text = stringResource(R.string.studio_input_hint),
              style = MaterialTheme.typography.bodyLarge,
              color = LocalNexoColors.current.mutedText,
            )
          },
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
          ),
          modifier = Modifier
            .fillMaxSize()
            .padding(end = 40.dp)
            .testTag("studio_text_input"),
        )
        IconButton(
          onClick = onExpandFullscreen,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(4.dp)
            .testTag("studio_expand_editor_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.OpenInFull,
            contentDescription = stringResource(R.string.studio_expand_editor),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      if (!state.selectedVoice.isOnline) {
        StudioQuickTagsBar(
          engine = state.selectedVoice.engine,
          canUndo = canUndo,
          onInsertTag = onInsertQuickTag,
          onUndo = onUndoEdit,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(
            R.string.studio_stats_format,
            state.tokenEstimate.characters,
            state.tokenEstimate.estimatedTokens,
            state.tokenEstimate.billingUnitLabel,
            state.tokenEstimate.chunkCount,
          ),
          style = NexoMonoTextStyle,
          color = LocalNexoColors.current.mutedText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .weight(1f, fill = false)
            .testTag("studio_token_estimate"),
        )
        Spacer(Modifier.width(8.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (state.text.isNotBlank()) {
            IconButton(
              onClick = onClearClick,
              modifier = Modifier.testTag("studio_clear_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.cd_clear_text),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          val readerDefaultTitle = stringResource(R.string.title_document_reader)
          EditorActionPill(
            icon = Icons.Outlined.ContentPaste,
            label = stringResource(R.string.studio_paste_label),
            onClick = {
              val clip = clipboard.getText()?.text
              if (!clip.isNullOrBlank()) {
                val next = if (state.text.isBlank()) clip else "${state.text}\n$clip"
                onTextFieldValueChange(TextFieldValue(next, TextRange(next.length)))
              }
            },
            modifier = Modifier.testTag("studio_paste_button"),
          )
          EditorActionPill(
            icon = Icons.Outlined.FolderOpen,
            label = stringResource(R.string.studio_import_document),
            onClick = onOpenDocPicker,
            modifier = Modifier.testTag("studio_open_txt_button"),
          )
          IconButton(
            onClick = {
              if (state.text.isNotBlank()) {
                viewModel.loadCurrentTextAsDocument(readerDefaultTitle)
              }
              onOpenDocumentReader()
            },
            modifier = Modifier.testTag("studio_load_reader_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.MenuBook,
              contentDescription = stringResource(R.string.studio_open_reader),
              tint = if (state.documentSession != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EditorActionPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .heightIn(min = 40.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun StudioVoiceSummaryRow(
  state: StudioUiState,
  onOpenVoicePicker: () -> Unit,
  onToggleFavorite: () -> Unit,
  onPreviewVoice: (String) -> Unit,
) {
  val previewVi = stringResource(R.string.studio_preview_sample_vi)
  val previewEn = stringResource(R.string.studio_preview_sample_en)
  val voice = state.selectedVoice

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 68.dp)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onOpenVoicePicker)
      .testTag("studio_voice_row"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      NexoVoiceAvatar(
        name = voice.name,
        isOnline = voice.isOnline,
        isCloned = voice.isCloned,
        size = 44.dp,
      )
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = voice.name,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val speakerSuffix = if (!voice.isOnline && state.maxSpeakerId > 0) {
          " · #${state.params.speakerId.coerceIn(0, state.maxSpeakerId)}"
        } else {
          ""
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "${voice.languageLabel} · ${voice.styleTag}$speakerSuffix",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      }
      IconButton(
        onClick = onToggleFavorite,
        modifier = Modifier.testTag("studio_voice_favorite_button"),
      ) {
        Icon(
          imageVector = if (voice.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
          contentDescription = stringResource(R.string.cd_favorite),
          tint = if (voice.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .size(40.dp)
          .clip(CircleShape)
          .clickable {
            val sample = if (voice.languageCode == "vi") previewVi else previewEn
            onPreviewVoice(sample)
          }
          .testTag("studio_voice_preview_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = stringResource(R.string.studio_preview_voice),
            modifier = Modifier.size(22.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun StudioVoiceControlsCard(
  state: StudioUiState,
  viewModel: StudioViewModel,
  controlsExpanded: Boolean,
  onToggleExpanded: () -> Unit,
  onOpenPronunciationDict: () -> Unit,
  onOpenVoiceCloning: () -> Unit,
  onPickGgufReferenceJson: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .clickable(onClick = onToggleExpanded)
          .padding(horizontal = 14.dp, vertical = 10.dp)
          .testTag("studio_controls_toggle"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Speed,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.studio_voice_controls),
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = String.format(Locale.US, "%.1fx", state.params.speed),
          style = NexoMonoTextStyle,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(6.dp))
        Icon(
          imageVector = if (controlsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedVisibility(visible = controlsExpanded) {
        val previewVi = stringResource(R.string.studio_preview_sample_vi)
        val previewEn = stringResource(R.string.studio_preview_sample_en)
        Column(
          modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          VoiceParameterSliderRow(
            label = stringResource(R.string.control_speed),
            valueText = String.format(Locale.US, "%.2fx", state.params.speed),
            value = state.params.speed,
            valueRange = 0.5f..2.0f,
            step = 0.1f,
            onValueChange = { viewModel.onUpdateParams(state.params.copy(speed = it)) },
          )
          VoiceParameterSliderRow(
            label = stringResource(R.string.control_volume),
            valueText = "${(state.params.volume * 100).toInt()}%",
            value = state.params.volume,
            valueRange = 0.2f..1.5f,
            step = 0.1f,
            onValueChange = { viewModel.onUpdateParams(state.params.copy(volume = it)) },
          )
          VoiceParameterSliderRow(
            label = stringResource(R.string.control_pause),
            valueText = "${state.params.pauseMs} ms",
            value = state.params.pauseMs.toFloat(),
            valueRange = 0f..800f,
            step = 50f,
            onValueChange = { viewModel.onUpdateParams(state.params.copy(pauseMs = it.toInt())) },
          )

          if (!state.selectedVoice.isOnline && state.maxSpeakerId > 0) {
            val clampedSpeaker = state.params.speakerId.coerceIn(0, state.maxSpeakerId)
            VoiceParameterSliderRow(
              label = stringResource(R.string.control_speaker_id),
              valueText = "#$clampedSpeaker / ${state.maxSpeakerId}",
              value = clampedSpeaker.toFloat(),
              valueRange = 0f..state.maxSpeakerId.toFloat(),
              step = 1f,
              onValueChange = { next ->
                viewModel.onUpdateParams(
                  state.params.copy(speakerId = next.roundToInt().coerceIn(0, state.maxSpeakerId)),
                )
              },
            )
          }

          if (!state.selectedVoice.isOnline) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable {
                  viewModel.onUpdateParams(
                    state.params.copy(streamWhileGenerating = !state.params.streamWhileGenerating),
                  )
                }
                .padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(
                modifier = Modifier
                  .weight(1f)
                  .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = stringResource(R.string.control_stream_while_generating),
                  style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                  text = stringResource(R.string.control_stream_while_generating_hint),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = state.params.streamWhileGenerating,
                onCheckedChange = { enabled ->
                  viewModel.onUpdateParams(state.params.copy(streamWhileGenerating = enabled))
                },
                modifier = Modifier.testTag("studio_stream_while_generating_switch"),
              )
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable {
                  viewModel.onUpdateParams(
                    state.params.copy(normalizeLoudness = !state.params.normalizeLoudness),
                  )
                }
                .padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(
                modifier = Modifier
                  .weight(1f)
                  .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = stringResource(R.string.control_normalize_loudness),
                  style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                  text = stringResource(R.string.control_normalize_loudness_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = state.params.normalizeLoudness,
                onCheckedChange = { enabled ->
                  viewModel.onUpdateParams(state.params.copy(normalizeLoudness = enabled))
                },
                modifier = Modifier.testTag("studio_normalize_loudness_switch"),
              )
            }
          }

          if (state.selectedVoice.engine == EngineType.PIPER) {
            VoiceParameterSliderRow(
              label = stringResource(R.string.control_noise_scale),
              valueText = String.format(Locale.US, "%.2f", state.params.noiseScale),
              value = state.params.noiseScale,
              valueRange = 0.1f..1.0f,
              step = 0.05f,
              onValueChange = { viewModel.onUpdateParams(state.params.copy(noiseScale = it)) },
            )
            VoiceParameterSliderRow(
              label = stringResource(R.string.control_noise_scale_w),
              valueText = String.format(Locale.US, "%.2f", state.params.noiseScaleW),
              value = state.params.noiseScaleW,
              valueRange = 0.1f..1.2f,
              step = 0.05f,
              onValueChange = { viewModel.onUpdateParams(state.params.copy(noiseScaleW = it)) },
            )
          }

          if (state.selectedVoice.isCloned) {
            val activePreset = state.selectedVoice.cloneTuning?.preset ?: CloneTuningPreset.ORIGINAL_PROSODY
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onOpenVoiceCloning)
                .testTag("studio_active_clone_tuning_banner"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.RecordVoiceOver,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(
                      R.string.studio_clone_active_tuning,
                      stringResource(clonePresetLabelRes(activePreset)),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = stringResource(R.string.studio_clone_manage_cta),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  imageVector = Icons.Filled.ChevronRight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }

          when (state.selectedVoice.engine) {
            EngineType.VIENEU_NANO -> {
              VieNeuNanoControls(
                params = state.params,
                onUpdateParams = viewModel::onUpdateParams,
              )
            }
            EngineType.VIENEU_TURBO_ONNX -> {
              VieNeuTurboOnnxControls(
                params = state.params,
                onUpdateParams = viewModel::onUpdateParams,
              )
            }
            EngineType.VIENEU_TURBO -> {
              VieNeuGgufControls(
                params = state.params,
                onUpdateParams = viewModel::onUpdateParams,
                onPickGgufReferenceJson = onPickGgufReferenceJson,
                onClearGgufReferenceJson = viewModel::clearGgufReferenceJson,
              )
            }
            else -> Unit
          }

          if (!state.selectedVoice.isCloned) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onOpenVoiceCloning)
                .padding(vertical = 4.dp)
                .testTag("studio_open_cloning_row"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.RecordVoiceOver,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.title_voice_cloning), style = MaterialTheme.typography.titleSmall)
                Text(
                  text = stringResource(R.string.studio_clone_manage_cta),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable(onClick = onOpenPronunciationDict)
              .padding(vertical = 4.dp)
              .testTag("studio_pronunciation_dict_row"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              Icons.Filled.Spellcheck,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.settings_pronunciation_title), style = MaterialTheme.typography.titleSmall)
              Text(
                text = if (state.activePronunciationRulesCount == 0) {
                  stringResource(R.string.settings_pronunciation_subtitle_empty)
                } else {
                  stringResource(R.string.settings_pronunciation_subtitle_count, state.activePronunciationRulesCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                val sample = if (state.selectedVoice.languageCode == "vi") previewVi else previewEn
                viewModel.generateSpeech(sample)
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Text(stringResource(R.string.studio_preview_voice))
            }
            TextButton(
              onClick = {
                val savedTuning = state.selectedVoice.cloneTuning
                viewModel.onUpdateParams(
                  if (savedTuning != null) {
                    TtsSynthesisParams(
                      speed = savedTuning.speed,
                      steps = savedTuning.steps,
                      cfg = savedTuning.cfg,
                      sway = savedTuning.sway,
                      noiseScale = savedTuning.noiseScale,
                      speakerId = state.selectedVoice.speakerId,
                      voicePresetKey = state.selectedVoice.presetKey,
                      vieNeuDialect = savedTuning.dialect,
                      seed = savedTuning.seed,
                      turboTopK = savedTuning.topK,
                      turboTopP = savedTuning.topP,
                      turboRepetitionPenalty = savedTuning.repetitionPenalty,
                      turboUseRefCodes = savedTuning.useRefCodes,
                    )
                  } else {
                    TtsSynthesisParams(
                      speakerId = state.selectedVoice.speakerId,
                      voicePresetKey = state.selectedVoice.presetKey,
                      vieNeuDialect = state.selectedVoice.dialect,
                    )
                  },
                )
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text(stringResource(R.string.action_reset))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudioAcousticConsolePanel(
  state: StudioUiState,
  viewModel: StudioViewModel,
  context: Context,
  alwaysShowMonitor: Boolean,
  onOpenModels: () -> Unit,
  onOpenOnlineConfig: () -> Unit,
  onOpenNowPlaying: () -> Unit,
  onRequestShare: (String) -> Unit,
) {
  val isBusy = state.synthesisState is SynthesisState.Preparing ||
    state.synthesisState is SynthesisState.Processing ||
    state.synthesisState is SynthesisState.Finalizing

  when (val s = state.synthesisState) {
    is SynthesisState.Failed -> {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(s.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
          }
          when (s.recoverableAction) {
            "open_models" -> TextButton(onClick = onOpenModels) {
              Text(stringResource(R.string.action_open_models))
            }
            "configure_online" -> TextButton(onClick = onOpenOnlineConfig) {
              Text(stringResource(R.string.action_configure_online))
            }
          }
        }
      }
    }

    is SynthesisState.Success -> {
      val savedLabel = stringResource(R.string.studio_saved_to_library)
      val srtExportedNotice = stringResource(R.string.studio_srt_exported)
      val srtExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-subrip"),
      ) { uri ->
        if (uri != null) {
          viewModel.exportLatestSrtToUri(context, uri, srtExportedNotice)
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MiniAudioPlayerBar(
          playback = state.playback,
          onTogglePlayPause = viewModel::togglePlayPause,
          onSeekTo = viewModel::seekTo,
          onSaveToLibrary = { viewModel.saveLatestToLibrary(savedLabel) },
          onShare = { onRequestShare(s.outputPath) },
          onOpenFullPlayer = onOpenNowPlaying,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.studio_result_meta, s.backendUsed, s.tokensProcessed, "${s.elapsedMs} ms"),
            style = NexoMonoTextStyle,
            color = LocalNexoColors.current.mutedText,
            modifier = Modifier.weight(1f),
          )
          if (state.hasLastSubtitles) {
            TextButton(
              onClick = { srtExporter.launch("nexotts_subtitles.srt") },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("studio_export_srt_button"),
            ) {
              Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(stringResource(R.string.action_export_srt))
            }
          }
        }
      }
    }

    else -> {
      if (alwaysShowMonitor || isBusy) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.studio_console_monitor),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.studio_console_idle, state.selectedVoice.engine.name),
                style = NexoMonoTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            AcousticWaveCanvas(
              isActive = isBusy || state.playback.isPlaying,
              barCount = 34,
              modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StudioSynthesisActionSection(
  state: StudioUiState,
  viewModel: StudioViewModel,
  selectionStart: Int,
  selectionEnd: Int,
  focusManager: FocusManager,
  hapticsEnabled: Boolean,
  haptic: HapticFeedback,
  onRequestReplaceConfirm: () -> Unit,
  onRequestEnqueue: () -> Unit,
) {
  val isBusy = state.synthesisState is SynthesisState.Preparing ||
    state.synthesisState is SynthesisState.Processing ||
    state.synthesisState is SynthesisState.Finalizing

  if (isBusy) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.primary,
            )
            val msg = when (val st = state.synthesisState) {
              is SynthesisState.Processing -> stringResource(
                R.string.studio_generating_progress,
                st.completedChunks,
                st.totalChunks,
                st.activeBackend,
              )
              SynthesisState.Finalizing -> stringResource(R.string.studio_finalizing)
              else -> stringResource(R.string.studio_preparing)
            }
            Text(
              text = msg,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          IconButton(
            onClick = viewModel::cancelSynthesis,
            modifier = Modifier.testTag("studio_cancel_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
          }
        }
        val progress = (state.synthesisState as? SynthesisState.Processing)?.progress
        if (progress != null) {
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  } else {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (state.quickPreviewReady && !state.isQuickPreviewing && state.text.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.studio_preview_ready),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(
              onClick = {
                focusManager.clearFocus()
                viewModel.generateSpeech()
              },
              modifier = Modifier.testTag("studio_preview_generate_full_button"),
            ) {
              Text(stringResource(R.string.studio_preview_generate_full))
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // S2: Quick Preview button
        FilledTonalButton(
          onClick = {
            focusManager.clearFocus()
            if (state.isQuickPreviewing) {
              viewModel.cancelQuickPreview()
            } else {
              viewModel.quickPreviewCurrentText(selectionStart, selectionEnd)
            }
          },
          enabled = state.text.isNotBlank() || state.isQuickPreviewing,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .height(54.dp)
            .testTag("studio_quick_preview_button"),
        ) {
          if (state.isQuickPreviewing) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_cancel), maxLines = 1)
          } else {
            Icon(Icons.Rounded.Hearing, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.studio_quick_preview), maxLines = 1)
          }
        }

        // Primary Generate CTA
        Button(
          onClick = {
            focusManager.clearFocus()
            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!state.lastGeneratedSavedToLibrary && state.synthesisState is SynthesisState.Success) {
              onRequestReplaceConfirm()
            } else {
              viewModel.generateSpeech()
            }
          },
          enabled = state.text.isNotBlank(),
          shape = RoundedCornerShape(16.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("studio_generate_button"),
        ) {
          Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.studio_generate),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
          )
        }

        // T1: Add to background synthesis queue
        FilledTonalIconButton(
          onClick = {
            focusManager.clearFocus()
            onRequestEnqueue()
          },
          enabled = state.text.isNotBlank(),
          modifier = Modifier
            .size(54.dp)
            .testTag("studio_enqueue_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.QueueMusic,
            contentDescription = stringResource(R.string.queue_add_cta),
          )
        }
      }
    }
  }
}

@Composable
private fun FullscreenTextEditorDialog(
  textFieldValue: TextFieldValue,
  onValueChange: (TextFieldValue) -> Unit,
  engine: EngineType,
  isOnline: Boolean,
  highlightTags: Boolean,
  canUndo: Boolean,
  onInsertQuickTag: (QuickTagSpec) -> Unit,
  onUndoEdit: () -> Unit,
  statsText: String,
  onPaste: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tagVisualTransformation = rememberSpeechTagVisualTransformation(highlightTags)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .imePadding()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.title_studio),
            style = MaterialTheme.typography.titleLarge,
          )
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            EditorActionPill(
              icon = Icons.Outlined.ContentPaste,
              label = stringResource(R.string.studio_paste_label),
              onClick = onPaste,
            )
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.testTag("studio_collapse_editor_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.CloseFullscreen,
                contentDescription = stringResource(R.string.studio_collapse_editor),
              )
            }
          }
        }
        Surface(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
              value = textFieldValue,
              onValueChange = onValueChange,
              visualTransformation = tagVisualTransformation,
              textStyle = MaterialTheme.typography.bodyLarge,
              placeholder = {
                Text(
                  text = stringResource(R.string.studio_input_hint),
                  color = LocalNexoColors.current.mutedText,
                )
              },
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
              ),
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("studio_fullscreen_text_input"),
            )
            if (!isOnline) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              StudioQuickTagsBar(
                engine = engine,
                canUndo = canUndo,
                onInsertTag = onInsertQuickTag,
                onUndo = onUndoEdit,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = statsText,
            style = NexoMonoTextStyle,
            color = LocalNexoColors.current.mutedText,
          )
          Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_ok))
          }
        }
      }
    }
  }
}
