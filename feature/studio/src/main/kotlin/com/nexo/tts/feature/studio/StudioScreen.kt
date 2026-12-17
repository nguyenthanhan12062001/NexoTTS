package com.nexo.tts.feature.studio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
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
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.SynthesisState
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.AcousticWaveCanvas
import com.nexo.tts.core.ui.components.MiniAudioPlayerBar
import com.nexo.tts.core.ui.components.OfflineOnlineSegmentedSwitch
import com.nexo.tts.core.ui.components.VoiceParameterSliderRow
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val clipboard = LocalClipboardManager.current
  val focusManager = LocalFocusManager.current
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var controlsExpanded by rememberSaveable { mutableStateOf(false) }
  var showClearConfirm by remember { mutableStateOf(false) }
  var showReplaceConfirm by remember { mutableStateOf(false) }
  var pendingCloneUri by remember { mutableStateOf<Uri?>(null) }
  var pendingCloneInitialName by remember { mutableStateOf("") }

  val txtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) {
      viewModel.importDocumentFromUri(uri)
    }
  }

  val cloneAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) {
      scope.launch {
        val displayName = withContext(Dispatchers.IO) {
          runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
              if (c.moveToFirst()) c.getString(0) else null
            }
          }.getOrNull()
        }
        pendingCloneInitialName = displayName?.substringBeforeLast('.')?.take(28).orEmpty()
        pendingCloneUri = uri
      }
    }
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
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      val isTwoPane = maxWidth >= 720.dp
      val isCompactHeight = maxHeight < 440.dp

      if (isTwoPane) {
        // Adaptive 2-pane landscape / tablet Studio Console
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.title_studio),
              style = MaterialTheme.typography.headlineSmall,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              OfflineOnlineSegmentedSwitch(
                isOnline = state.isOnlineMode,
                onSelectOnline = viewModel::onSelectOnlineMode,
                modifier = Modifier.widthIn(max = 300.dp),
              )
              IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("studio_settings_button"),
              ) {
                BadgedBox(badge = { if (hasUpdateBadge) Badge() }) {
                  Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.cd_settings))
                }
              }
            }
          }

          Row(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
          ) {
            // Left Console Pane: Document Reader + Flexible Editor + Primary Synthesis Action
            val leftModifier = Modifier
              .weight(0.58f)
              .fillMaxHeight()
              .let { if (isCompactHeight) it.verticalScroll(rememberScrollState()) else it }

            Column(
              modifier = leftModifier,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              StudioDocumentBanner(state = state, viewModel = viewModel)
              StudioEditorCard(
                state = state,
                viewModel = viewModel,
                clipboard = clipboard,
                onOpenDocPicker = openDocPicker,
                onClearClick = onClearClick,
                expandToFill = !isCompactHeight,
                modifier = if (isCompactHeight) {
                  Modifier.fillMaxWidth()
                } else {
                  Modifier.weight(1f).fillMaxWidth()
                },
              )
              StudioSynthesisActionSection(
                state = state,
                viewModel = viewModel,
                focusManager = focusManager,
                hapticsEnabled = hapticsEnabled,
                haptic = haptic,
                onRequestReplaceConfirm = { showReplaceConfirm = true },
              )
            }

            // Right Console Pane: Voice Selector + Acoustic Monitor/Player + Tuning Controls
            Column(
              modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              StudioVoiceSelectorRow(state = state, onOpenVoicePicker = onOpenVoicePicker)
              StudioAcousticConsolePanel(
                state = state,
                viewModel = viewModel,
                context = context,
                alwaysShowMonitor = true,
                onOpenModels = onOpenModels,
                onOpenOnlineConfig = onOpenOnlineConfig,
              )
              StudioVoiceControlsCard(
                state = state,
                viewModel = viewModel,
                controlsExpanded = controlsExpanded,
                onToggleExpanded = { controlsExpanded = !controlsExpanded },
                onOpenPronunciationDict = onOpenPronunciationDict,
                onPickCloneAudio = { cloneAudioPicker.launch(arrayOf("audio/*")) },
              )
            }
          }
        }
      } else {
        // Portrait / Narrow Handheld Single-Column Layout
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(
            modifier = Modifier
              .widthIn(max = 680.dp)
              .fillMaxSize()
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.title_studio),
                style = MaterialTheme.typography.headlineSmall,
              )
              IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("studio_settings_button"),
              ) {
                BadgedBox(badge = { if (hasUpdateBadge) Badge() }) {
                  Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.cd_settings))
                }
              }
            }

            OfflineOnlineSegmentedSwitch(
              isOnline = state.isOnlineMode,
              onSelectOnline = viewModel::onSelectOnlineMode,
            )

            StudioDocumentBanner(state = state, viewModel = viewModel)

            StudioEditorCard(
              state = state,
              viewModel = viewModel,
              clipboard = clipboard,
              onOpenDocPicker = openDocPicker,
              onClearClick = onClearClick,
              expandToFill = false,
            )

            StudioVoiceSelectorRow(state = state, onOpenVoicePicker = onOpenVoicePicker)

            StudioVoiceControlsCard(
              state = state,
              viewModel = viewModel,
              controlsExpanded = controlsExpanded,
              onToggleExpanded = { controlsExpanded = !controlsExpanded },
              onOpenPronunciationDict = onOpenPronunciationDict,
              onPickCloneAudio = { cloneAudioPicker.launch(arrayOf("audio/*")) },
            )

            StudioAcousticConsolePanel(
              state = state,
              viewModel = viewModel,
              context = context,
              alwaysShowMonitor = false,
              onOpenModels = onOpenModels,
              onOpenOnlineConfig = onOpenOnlineConfig,
            )

            StudioSynthesisActionSection(
              state = state,
              viewModel = viewModel,
              focusManager = focusManager,
              hapticsEnabled = hapticsEnabled,
              haptic = haptic,
              onRequestReplaceConfirm = { showReplaceConfirm = true },
            )
          }
        }
      }
    }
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

  val enrollSuccessTemplate = stringResource(R.string.clone_enrolled_notice)
  val enrollMissingModelMessage = stringResource(R.string.clone_missing_model_notice)
  val cloneUri = pendingCloneUri
  if (cloneUri != null) {
    EnrollClonedVoiceDialog(
      initialName = pendingCloneInitialName,
      onDismiss = { pendingCloneUri = null },
      onConfirm = { name, gender, denoise ->
        pendingCloneUri = null
        viewModel.enrollClonedVoice(
          voiceName = name,
          gender = gender,
          audioUri = cloneUri,
          denoise = denoise,
          successTemplate = enrollSuccessTemplate,
          missingModelMessage = enrollMissingModelMessage,
        )
      },
    )
  }
}

@Composable
private fun StudioDocumentBanner(
  state: StudioUiState,
  viewModel: StudioViewModel,
) {
  if (state.isExtractingDocument) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.reader_importing), style = MaterialTheme.typography.labelLarge)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    }
  }

  val docFinishedMsg = stringResource(R.string.reader_finished_notice)
  val sleepExpiredMsg = stringResource(R.string.reader_sleep_expired)
  state.documentSession?.let { docSession ->
    DocumentReaderCard(
      session = docSession,
      isReading = state.isReadingDocument,
      sleepTimer = state.sleepTimer,
      onTogglePlayPause = { viewModel.toggleDocumentReading(docFinishedMsg) },
      onPrevChunk = { viewModel.stepDocumentChunk(-1, docFinishedMsg) },
      onNextChunk = { viewModel.stepDocumentChunk(1, docFinishedMsg) },
      onSelectSleepMinutes = { mins -> viewModel.setSleepTimerMinutes(mins, sleepExpiredMsg) },
      onCloseDocument = viewModel::closeDocumentSession,
    )
  }
}

@Composable
private fun StudioEditorCard(
  state: StudioUiState,
  viewModel: StudioViewModel,
  clipboard: ClipboardManager,
  onOpenDocPicker: () -> Unit,
  onClearClick: () -> Unit,
  expandToFill: Boolean,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = if (expandToFill) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = state.text,
        onValueChange = viewModel::onTextChanged,
        placeholder = {
          Text(
            text = stringResource(R.string.studio_input_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Color.Transparent,
          unfocusedBorderColor = Color.Transparent,
        ),
        modifier = if (expandToFill) {
          Modifier
            .weight(1f)
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .testTag("studio_text_input")
        } else {
          Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp, max = 280.dp)
            .testTag("studio_text_input")
        },
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.End,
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
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("studio_token_estimate"),
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row {
          IconButton(
            onClick = {
              val clip = clipboard.getText()?.text
              if (!clip.isNullOrBlank()) {
                viewModel.onTextChanged(
                  if (state.text.isBlank()) clip else "${state.text}\n$clip",
                )
              }
            },
            modifier = Modifier.testTag("studio_paste_button"),
          ) {
            Icon(Icons.Outlined.ContentPaste, contentDescription = stringResource(R.string.cd_paste))
          }
          IconButton(
            onClick = onOpenDocPicker,
            modifier = Modifier.testTag("studio_open_txt_button"),
          ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.reader_import_doc))
          }
          val readerDefaultTitle = stringResource(R.string.reader_card_title)
          IconButton(
            onClick = { viewModel.loadCurrentTextAsDocument(readerDefaultTitle) },
            enabled = state.text.isNotBlank(),
            modifier = Modifier.testTag("studio_load_reader_button"),
          ) {
            Icon(Icons.Outlined.MenuBook, contentDescription = stringResource(R.string.reader_load_from_editor))
          }
        }
        IconButton(
          onClick = onClearClick,
          modifier = Modifier.testTag("studio_clear_button"),
        ) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.cd_clear_text))
        }
      }
    }
  }
}

@Composable
private fun StudioVoiceSelectorRow(
  state: StudioUiState,
  onOpenVoicePicker: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clickable(onClick = onOpenVoicePicker)
      .testTag("studio_voice_row"),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Filled.GraphicEq,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(state.selectedVoice.name, style = MaterialTheme.typography.titleSmall)
        val modeLabel = stringResource(if (state.selectedVoice.isOnline) R.string.mode_online else R.string.mode_offline)
        val speakerSuffix = if (!state.selectedVoice.isOnline && state.maxSpeakerId > 0) {
          " · ID #${state.params.speakerId.coerceIn(0, state.maxSpeakerId)}"
        } else {
          ""
        }
        Text(
          text = "${state.selectedVoice.languageLabel} · $modeLabel$speakerSuffix",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
  onPickCloneAudio: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable(onClick = onToggleExpanded)
          .padding(horizontal = 14.dp, vertical = 12.dp)
          .testTag("studio_controls_toggle"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.studio_voice_controls), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Icon(
          imageVector = if (controlsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = null,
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

          if (state.selectedVoice.engine == EngineType.PIPER) {
            VoiceParameterSliderRow(
              label = stringResource(R.string.control_noise_scale),
              valueText = String.format(Locale.US, "%.2f", state.params.noiseScale),
              value = state.params.noiseScale,
              valueRange = 0.1f..1.0f,
              step = 0.05f,
              onValueChange = { viewModel.onUpdateParams(state.params.copy(noiseScale = it)) },
            )
          }

          when (state.selectedVoice.engine) {
            EngineType.VIENEU_NANO -> {
              VieNeuNanoControls(
                params = state.params,
                clonedVoices = state.clonedVoices,
                selectedVoiceId = state.selectedVoice.id,
                isEnrollingVoice = state.isEnrollingVoice,
                onUpdateParams = viewModel::onUpdateParams,
                onPickAudioForCloning = onPickCloneAudio,
                onSelectClonedVoice = viewModel::onSelectVoice,
                onDeleteClonedVoice = viewModel::deleteClonedVoice,
              )
            }
            EngineType.VIENEU_TURBO_ONNX -> {
              VieNeuTurboOnnxControls(
                clonedVoices = state.clonedVoices,
                selectedVoiceId = state.selectedVoice.id,
                isEnrollingVoice = state.isEnrollingVoice,
                onPickAudioForCloning = onPickCloneAudio,
                onSelectClonedVoice = viewModel::onSelectVoice,
                onDeleteClonedVoice = viewModel::deleteClonedVoice,
              )
            }
            else -> Unit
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
                viewModel.onUpdateParams(
                  TtsSynthesisParams(
                    speakerId = state.selectedVoice.speakerId,
                    voicePresetKey = state.selectedVoice.presetKey,
                  ),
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
) {
  val isBusy = state.synthesisState is SynthesisState.Preparing ||
    state.synthesisState is SynthesisState.Processing ||
    state.synthesisState is SynthesisState.Finalizing

  when (val s = state.synthesisState) {
    is SynthesisState.Failed -> {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(s.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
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
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MiniAudioPlayerBar(
          playback = state.playback,
          onTogglePlayPause = viewModel::togglePlayPause,
          onSeekTo = viewModel::seekTo,
          onSaveToLibrary = { viewModel.saveLatestToLibrary(savedLabel) },
          onShare = {
            val file = File(s.outputPath)
            if (file.isFile) {
              val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
              val share = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
              }
              runCatching {
                context.startActivity(Intent.createChooser(share, file.name))
              }
            }
          },
        )
        Text(
          text = stringResource(R.string.studio_result_meta, s.backendUsed, s.tokensProcessed, "${s.elapsedMs} ms"),
          style = NexoMonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
  focusManager: FocusManager,
  hapticsEnabled: Boolean,
  haptic: HapticFeedback,
  onRequestReplaceConfirm: () -> Unit,
) {
  val isBusy = state.synthesisState is SynthesisState.Preparing ||
    state.synthesisState is SynthesisState.Processing ||
    state.synthesisState is SynthesisState.Finalizing

  if (isBusy) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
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
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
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
            Text(msg, style = MaterialTheme.typography.labelLarge)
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
          LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
      }
    }
  } else {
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
      modifier = Modifier
        .fillMaxWidth()
        .height(52.dp)
        .testTag("studio_generate_button"),
    ) {
      Icon(Icons.Filled.PlayArrow, contentDescription = null)
      Spacer(Modifier.width(8.dp))
      Text(stringResource(R.string.studio_generate), style = MaterialTheme.typography.labelLarge)
    }
  }
}
