package com.nexo.tts.feature.studio

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.model.DialogueScriptParser
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.ModelInstallStatus
import com.nexo.tts.core.model.SynthesisState
import com.nexo.tts.core.model.VoiceProfile
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.NexoVoiceAvatar
import com.nexo.tts.core.ui.components.VoiceParameterSliderRow
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle

private const val DEFAULT_DIALOGUE_SAMPLE = """[MC Minh Quân]: Chào mừng các bạn quay trở lại với podcast NexoTTS!
[Khách mời Ái Hân]: Xin chào Minh Quân và quý vị thính giả. [nghỉ 0.5s] Hôm nay chúng ta sẽ cùng nói về công nghệ giọng nói AI chạy hoàn toàn offline.
[MC Minh Quân]: Nghe thật hấp dẫn! Bạn có thể chia sẻ điểm nổi bật nhất được không?"""

@Composable
fun DialogueScriptScreen(
  viewModel: StudioViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  val installedOfflineVoices = remember(state.availableVoices, state.modelStates) {
    state.availableVoices.filter { voice ->
      !voice.isOnline && state.modelStates[voice.modelId]?.status == ModelInstallStatus.INSTALLED
    }
  }

  var scriptTitle by rememberSaveable { mutableStateOf("") }
  var scriptText by rememberSaveable { mutableStateOf(DEFAULT_DIALOGUE_SAMPLE) }
  var scriptFieldValue by remember {
    mutableStateOf(TextFieldValue(scriptText, TextRange(scriptText.length)))
  }
  var lastUndoValue by remember { mutableStateOf<TextFieldValue?>(null) }
  var interTurnPauseMs by rememberSaveable { mutableIntStateOf(450) }
  var normalizeLoudness by rememberSaveable { mutableStateOf(true) }
  var pickingForSpeaker by remember { mutableStateOf<String?>(null) }

  val speakerVoiceAssignments = remember { mutableStateMapOf<String, VoiceProfile>() }
  val parsedLines = remember(scriptText) { DialogueScriptParser.parse(scriptText) }
  val speakers = remember(parsedLines) { parsedLines.map { it.speakerLabel }.distinct() }
  val primaryDialogueEngine = remember(speakerVoiceAssignments.values.toList(), installedOfflineVoices) {
    speakerVoiceAssignments.values.firstOrNull()?.engine
      ?: installedOfflineVoices.firstOrNull()?.engine
      ?: EngineType.PIPER
  }
  val tagVisualTransformation = rememberSpeechTagVisualTransformation(state.highlightTagsInEditor)

  // Auto-assign distinct installed offline voices to newly detected speakers
  LaunchedEffect(speakers, installedOfflineVoices) {
    if (installedOfflineVoices.isEmpty()) return@LaunchedEffect
    speakers.forEachIndexed { idx, speaker ->
      val current = speakerVoiceAssignments[speaker]
      if (current == null || installedOfflineVoices.none { it.id == current.id }) {
        speakerVoiceAssignments[speaker] = installedOfflineVoices[idx % installedOfflineVoices.size]
      }
    }
  }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearSnackbar()
    }
  }

  val isBusy = state.synthesisState is SynthesisState.Preparing ||
    state.synthesisState is SynthesisState.Processing ||
    state.synthesisState is SynthesisState.Finalizing
  val savedNotice = stringResource(R.string.dialogue_saved_notice)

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
        .navigationBarsPadding()
        .padding(innerPadding)
        .imePadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 840.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("dialogue_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
          Icon(
            imageVector = Icons.Filled.Forum,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.title_dialogue_script),
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = stringResource(R.string.dialogue_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Title field
        OutlinedTextField(
          value = scriptTitle,
          onValueChange = { scriptTitle = it.take(64) },
          label = { Text(stringResource(R.string.dialogue_title_label)) },
          placeholder = { Text(stringResource(R.string.dialogue_title_placeholder)) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("dialogue_title_input"),
        )

        // Script editor card
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.dialogue_editor_label),
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text = "${parsedLines.size} lượt · ${speakers.size} vai",
                style = NexoMonoTextStyle,
                color = MaterialTheme.colorScheme.primary,
              )
            }

            OutlinedTextField(
              value = scriptFieldValue,
              onValueChange = { next ->
                val clamped = if (next.text.length > 20_000) {
                  val t = next.text.take(20_000)
                  next.copy(text = t, selection = TextRange(next.selection.start.coerceAtMost(t.length), next.selection.end.coerceAtMost(t.length)))
                } else {
                  next
                }
                scriptFieldValue = clamped
                scriptText = clamped.text
              },
              visualTransformation = tagVisualTransformation,
              placeholder = { Text(stringResource(R.string.dialogue_editor_hint)) },
              minLines = 6,
              maxLines = 12,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("dialogue_script_input"),
            )

            // Speaker turn quick insert chips
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              val speakerChips = listOf(
                "[Vai A]: " to "\n[Vai A]: ",
                "[Vai B]: " to "\n[Vai B]: ",
              )
              speakerChips.forEach { (label, insert) ->
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.surfaceContainer,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.clickable {
                    lastUndoValue = scriptFieldValue
                    val nextText = (scriptFieldValue.text + insert).take(20_000)
                    scriptFieldValue = TextFieldValue(nextText, TextRange(nextText.length))
                    scriptText = nextText
                  },
                ) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }

            // Unified S1 Quick Tags Bar (cursor-aware insert + <en> wrap + bilingual directives + undo)
            StudioQuickTagsBar(
              engine = primaryDialogueEngine,
              canUndo = lastUndoValue != null,
              onInsertTag = { spec ->
                lastUndoValue = scriptFieldValue
                val updated = applyQuickTagToTextFieldValue(
                  current = scriptFieldValue,
                  tag = spec,
                  maxLength = 20_000,
                )
                scriptFieldValue = updated
                scriptText = updated.text
              },
              onUndo = {
                lastUndoValue?.let { prev ->
                  scriptFieldValue = prev
                  scriptText = prev.text
                  lastUndoValue = null
                }
              },
            )
          }
        }

        // Speaker cast assignment card
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = stringResource(R.string.dialogue_cast_header),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            if (installedOfflineVoices.isEmpty()) {
              Text(
                text = stringResource(R.string.dialogue_no_offline_voices),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            } else if (speakers.isEmpty()) {
              Text(
                text = stringResource(R.string.dialogue_no_speakers),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              speakers.forEachIndexed { idx, speaker ->
                val assigned = speakerVoiceAssignments[speaker] ?: installedOfflineVoices.first()
                if (idx > 0) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { pickingForSpeaker = speaker }
                    .padding(vertical = 6.dp)
                    .testTag("dialogue_cast_row_$idx"),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  NexoVoiceAvatar(
                    name = assigned.name,
                    isOnline = false,
                    isCloned = assigned.isCloned,
                    size = 38.dp,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = speaker,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${assigned.name} · ${assigned.languageLabel}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        // Mix settings card
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            VoiceParameterSliderRow(
              label = stringResource(R.string.dialogue_turn_pause),
              valueText = "${interTurnPauseMs} ms",
              value = interTurnPauseMs.toFloat(),
              valueRange = 0f..1500f,
              step = 50f,
              onValueChange = { interTurnPauseMs = (it.toInt() / 50) * 50 },
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.control_normalize_loudness),
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = stringResource(R.string.control_normalize_loudness_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = normalizeLoudness,
                onCheckedChange = { normalizeLoudness = it },
                modifier = Modifier.testTag("dialogue_normalize_switch"),
              )
            }
          }
        }

        // Progress card while generating
        if (isBusy) {
          val proc = state.synthesisState as? SynthesisState.Processing
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = proc?.let { "${it.activeBackend} (${it.completedChunks}/${it.totalChunks})" }
                  ?: stringResource(R.string.studio_preparing),
                style = MaterialTheme.typography.labelLarge,
              )
              if (proc?.progress != null) {
                LinearProgressIndicator(
                  progress = { proc.progress!! },
                  modifier = Modifier.fillMaxWidth(),
                )
              } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              }
            }
          }
        }

        // Primary action button
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (isBusy) {
            OutlinedButton(
              onClick = viewModel::cancelSynthesis,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("dialogue_cancel_button"),
            ) {
              Icon(Icons.Filled.Stop, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text(stringResource(R.string.action_cancel))
            }
          } else {
            Button(
              onClick = {
                viewModel.generateDialogueScript(
                  scriptTitle = scriptTitle,
                  scriptText = scriptText,
                  speakerVoices = speakerVoiceAssignments.toMap(),
                  interTurnPauseMs = interTurnPauseMs,
                  normalizeLoudness = normalizeLoudness,
                  savedNotice = savedNotice,
                )
              },
              enabled = parsedLines.isNotEmpty() && installedOfflineVoices.isNotEmpty(),
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("dialogue_generate_button"),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text(stringResource(R.string.dialogue_generate_cta))
            }
          }
        }

        Spacer(Modifier.height(16.dp))
      }
    }
  }

  pickingForSpeaker?.let { targetSpeaker ->
    AlertDialog(
      onDismissRequest = { pickingForSpeaker = null },
      title = { Text(stringResource(R.string.dialogue_pick_voice_title, targetSpeaker)) },
      text = {
        Box(modifier = Modifier.heightIn(max = 360.dp)) {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(installedOfflineVoices, key = { it.id }) { voice ->
              val isSelected = speakerVoiceAssignments[targetSpeaker]?.id == voice.id
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                  1.dp,
                  if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    speakerVoiceAssignments[targetSpeaker] = voice
                    pickingForSpeaker = null
                  },
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  NexoVoiceAvatar(
                    name = voice.name,
                    isOnline = false,
                    isCloned = voice.isCloned,
                    size = 34.dp,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = voice.name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${voice.languageLabel} · ${voice.styleTag}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { pickingForSpeaker = null }) {
          Text(stringResource(R.string.action_close))
        }
      },
    )
  }
}
