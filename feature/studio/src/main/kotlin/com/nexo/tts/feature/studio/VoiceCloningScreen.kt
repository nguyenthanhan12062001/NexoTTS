package com.nexo.tts.feature.studio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.NexoFilterPill
import com.nexo.tts.core.ui.components.NexoVoiceAvatar
import com.nexo.tts.core.ui.components.formatDurationMs
import com.nexo.tts.core.ui.components.formatFileSize
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle

private data class SelectedAudioMeta(
  val uri: Uri,
  val displayName: String,
  val sizeBytes: Long?,
  val durationMs: Long?,
)

@Composable
fun VoiceCloningScreen(
  viewModel: StudioViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  var selectedAudio by remember { mutableStateOf<SelectedAudioMeta?>(null) }
  var voiceName by remember { mutableStateOf("") }
  var selectedGender by remember { mutableStateOf("Nữ") }
  var enableDenoise by remember { mutableStateOf(true) }

  val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      val meta = inspectAudioMeta(context, uri)
      selectedAudio = meta
      if (voiceName.isBlank()) {
        voiceName = meta.displayName.substringBeforeLast('.').take(28)
      }
    }
  }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearSnackbar()
    }
  }

  val enrolledTemplate = stringResource(R.string.clone_enrolled_notice)
  val missingModelNotice = stringResource(R.string.clone_missing_model_notice)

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
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 820.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("clone_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
          Text(
            text = stringResource(R.string.title_voice_cloning),
            style = MaterialTheme.typography.titleLarge,
          )
        }

        // Glowing acoustic hero section
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Box(
              modifier = Modifier
                .size(96.dp)
                .background(
                  brush = Brush.radialGradient(
                    colors = listOf(
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                      MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                      Color.Transparent,
                    ),
                  ),
                  shape = CircleShape,
                ),
              contentAlignment = Alignment.Center,
            ) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                modifier = Modifier.size(64.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                  )
                }
              }
            }

            Text(
              text = stringResource(R.string.clone_hero_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
            )
            Text(
              text = stringResource(R.string.clone_hero_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )

            Button(
              onClick = { audioPicker.launch(arrayOf("audio/*")) },
              enabled = !state.isEnrollingVoice,
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("clone_pick_file_cta"),
            ) {
              Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.clone_pick_file_cta),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        if (state.isEnrollingVoice) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = stringResource(R.string.clone_enrolling_progress),
                style = MaterialTheme.typography.bodyMedium,
              )
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
          }
        }

        // Selected file form
        selectedAudio?.let { meta ->
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.AudioFile,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.clone_selected_file_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = meta.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val infoParts = buildList {
                    meta.durationMs?.takeIf { it > 0L }?.let { add(formatDurationMs(it)) }
                    meta.sizeBytes?.takeIf { it > 0L }?.let { add(formatFileSize(it)) }
                  }
                  if (infoParts.isNotEmpty()) {
                    Text(
                      text = infoParts.joinToString(" · "),
                      style = NexoMonoTextStyle,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }

              OutlinedTextField(
                value = voiceName,
                onValueChange = { voiceName = it },
                label = { Text(stringResource(R.string.clone_name_label)) },
                placeholder = { Text(stringResource(R.string.clone_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("clone_name_input"),
              )

              Text(
                text = stringResource(R.string.clone_gender_label),
                style = MaterialTheme.typography.labelLarge,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexoFilterPill(
                  label = stringResource(R.string.picker_filter_female),
                  selected = selectedGender == "Nữ",
                  onClick = { selectedGender = "Nữ" },
                )
                NexoFilterPill(
                  label = stringResource(R.string.picker_filter_male),
                  selected = selectedGender == "Nam",
                  onClick = { selectedGender = "Nam" },
                )
                NexoFilterPill(
                  label = stringResource(R.string.clone_gender_neutral),
                  selected = selectedGender == "Trung tính",
                  onClick = { selectedGender = "Trung tính" },
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = stringResource(R.string.clone_denoise_label),
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.weight(1f),
                )
                Switch(
                  checked = enableDenoise,
                  onCheckedChange = { enableDenoise = it },
                )
              }

              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                  onClick = { selectedAudio = null },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text(stringResource(R.string.action_cancel))
                }
                Button(
                  onClick = {
                    viewModel.enrollClonedVoice(
                      voiceName = voiceName,
                      gender = selectedGender,
                      audioUri = meta.uri,
                      denoise = enableDenoise,
                      successTemplate = enrolledTemplate,
                      missingModelMessage = missingModelNotice,
                    )
                  },
                  enabled = voiceName.isNotBlank() && !state.isEnrollingVoice,
                  colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("clone_create_cta"),
                ) {
                  Text(stringResource(R.string.clone_create_cta))
                }
              }
            }
          }
        }

        // Saved cloned voices list
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
          text = stringResource(R.string.clone_saved_voices_title),
          style = MaterialTheme.typography.titleMedium,
        )

        if (state.clonedVoices.isEmpty()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = stringResource(R.string.clone_empty_list),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp),
            )
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.clonedVoices.forEach { voice ->
              val isSelected = voice.id == state.selectedVoice.id
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                  width = if (isSelected) 1.5.dp else 1.dp,
                  color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { viewModel.onSelectVoice(voice) },
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  NexoVoiceAvatar(
                    name = voice.name,
                    isOnline = false,
                    isCloned = true,
                    size = 42.dp,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = voice.name,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${voice.languageLabel} · ${voice.gender} · ${voice.styleTag}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Filled.CheckCircle,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                  IconButton(onClick = { viewModel.deleteClonedVoice(voice) }) {
                    Icon(
                      imageVector = Icons.Outlined.DeleteOutline,
                      contentDescription = stringResource(R.string.action_delete),
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
        }
        Spacer(Modifier.height(12.dp))
      }
    }
  }
}

private fun inspectAudioMeta(context: Context, uri: Uri): SelectedAudioMeta {
  var displayName = uri.lastPathSegment ?: "sample.wav"
  var sizeBytes: Long? = null
  runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (nameIdx >= 0) {
            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
          }
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
            sizeBytes = cursor.getLong(sizeIdx)
          }
        }
      }
  }
  val durationMs = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(context, uri)
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
    } finally {
      retriever.release()
    }
  }.getOrNull()

  return SelectedAudioMeta(
    uri = uri,
    displayName = displayName,
    sizeBytes = sizeBytes,
    durationMs = durationMs,
  )
}
