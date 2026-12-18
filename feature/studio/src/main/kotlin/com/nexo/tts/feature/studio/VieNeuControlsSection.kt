package com.nexo.tts.feature.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.model.VieNeuDialect
import com.nexo.tts.core.model.VoiceProfile
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.VoiceParameterSliderRow
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VieNeuNanoControls(
  params: TtsSynthesisParams,
  clonedVoices: List<VoiceProfile>,
  selectedVoiceId: String,
  isEnrollingVoice: Boolean,
  onUpdateParams: (TtsSynthesisParams) -> Unit,
  onPickAudioForCloning: () -> Unit,
  onSelectClonedVoice: (VoiceProfile) -> Unit,
  onDeleteClonedVoice: (VoiceProfile) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.control_steps),
      style = MaterialTheme.typography.bodyMedium,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      val stepOptions = listOf(
        8 to R.string.control_steps_fast,
        16 to R.string.control_steps_balanced,
        24 to R.string.control_steps_high,
      )
      stepOptions.forEach { (stepValue, labelRes) ->
        FilterChip(
          selected = params.steps == stepValue,
          onClick = { onUpdateParams(params.copy(steps = stepValue)) },
          label = { Text(stringResource(labelRes)) },
          modifier = Modifier.testTag("vieneu_steps_chip_$stepValue"),
        )
      }
    }

    VoiceParameterSliderRow(
      label = stringResource(R.string.control_cfg),
      valueText = String.format(Locale.US, "%.1f", params.cfg),
      value = params.cfg,
      valueRange = 0.0f..5.0f,
      step = 0.5f,
      onValueChange = { onUpdateParams(params.copy(cfg = it)) },
    )

    VoiceParameterSliderRow(
      label = stringResource(R.string.control_sway),
      valueText = String.format(Locale.US, "%.2f", params.sway),
      value = params.sway,
      valueRange = -1.0f..1.0f,
      step = 0.25f,
      onValueChange = { onUpdateParams(params.copy(sway = it)) },
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    VoiceCloningPanel(
      clonedVoices = clonedVoices.filter { it.engine == com.nexo.tts.core.model.EngineType.VIENEU_NANO },
      selectedVoiceId = selectedVoiceId,
      isEnrollingVoice = isEnrollingVoice,
      onPickAudioForCloning = onPickAudioForCloning,
      onSelectClonedVoice = onSelectClonedVoice,
      onDeleteClonedVoice = onDeleteClonedVoice,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VieNeuDialectSelector(
  selected: VieNeuDialect,
  onSelect: (VieNeuDialect) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = stringResource(R.string.dialect_label),
      style = MaterialTheme.typography.bodyMedium,
    )
    val options = listOf(
      VieNeuDialect.AUTO to R.string.dialect_auto,
      VieNeuDialect.NORTH to R.string.dialect_north,
      VieNeuDialect.CENTRAL to R.string.dialect_central,
      VieNeuDialect.SOUTH to R.string.dialect_south,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      options.forEach { (dialect, labelRes) ->
        FilterChip(
          selected = selected == dialect,
          onClick = { onSelect(dialect) },
          label = { Text(stringResource(labelRes)) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("vieneu_dialect_${dialect.name.lowercase(Locale.ROOT)}"),
        )
      }
    }
  }
}

@Composable
internal fun VieNeuTurboOnnxControls(
  params: TtsSynthesisParams,
  clonedVoices: List<VoiceProfile>,
  selectedVoiceId: String,
  isEnrollingVoice: Boolean,
  onUpdateParams: (TtsSynthesisParams) -> Unit,
  onPickAudioForCloning: () -> Unit,
  onSelectClonedVoice: (VoiceProfile) -> Unit,
  onDeleteClonedVoice: (VoiceProfile) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = stringResource(R.string.turbo_onnx_info_label),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = stringResource(R.string.turbo_onnx_emotion_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    VieNeuDialectSelector(
      selected = params.vieNeuDialect,
      onSelect = { onUpdateParams(params.copy(vieNeuDialect = it)) },
    )

    VoiceParameterSliderRow(
      label = stringResource(R.string.control_noise_scale),
      valueText = String.format(Locale.US, "%.2f", params.noiseScale),
      value = params.noiseScale,
      valueRange = 0.1f..1.0f,
      step = 0.05f,
      onValueChange = { onUpdateParams(params.copy(noiseScale = it)) },
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    VoiceCloningPanel(
      clonedVoices = clonedVoices.filter { it.engine == com.nexo.tts.core.model.EngineType.VIENEU_TURBO_ONNX },
      selectedVoiceId = selectedVoiceId,
      isEnrollingVoice = isEnrollingVoice,
      onPickAudioForCloning = onPickAudioForCloning,
      onSelectClonedVoice = onSelectClonedVoice,
      onDeleteClonedVoice = onDeleteClonedVoice,
    )
  }
}

@Composable
private fun VoiceCloningPanel(
  clonedVoices: List<VoiceProfile>,
  selectedVoiceId: String,
  isEnrollingVoice: Boolean,
  onPickAudioForCloning: () -> Unit,
  onSelectClonedVoice: (VoiceProfile) -> Unit,
  onDeleteClonedVoice: (VoiceProfile) -> Unit,
) {
  Text(
    text = stringResource(R.string.control_voice_cloning),
    style = MaterialTheme.typography.titleSmall,
  )

  if (isEnrollingVoice) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      Text(
        text = stringResource(R.string.clone_enrolling_progress),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }

  OutlinedButton(
    onClick = onPickAudioForCloning,
    enabled = !isEnrollingVoice,
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .testTag("studio_enroll_clone_button"),
  ) {
    Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(R.string.control_pick_cloning_wav))
  }

  if (clonedVoices.isEmpty()) {
    Text(
      text = stringResource(R.string.clone_empty_list),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  } else {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      clonedVoices.forEach { voice ->
        val isSelected = voice.id == selectedVoiceId
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onSelectClonedVoice(voice) }
            .testTag("studio_cloned_voice_${voice.id}"),
          shape = RoundedCornerShape(12.dp),
          color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow
          },
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(voice.name, style = MaterialTheme.typography.bodyMedium)
              Text(
                text = "${voice.gender} · ${stringResource(R.string.clone_badge)}",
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
            IconButton(
              onClick = { onDeleteClonedVoice(voice) },
              modifier = Modifier.testTag("studio_delete_clone_${voice.id}"),
            ) {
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EnrollClonedVoiceDialog(
  initialName: String,
  onDismiss: () -> Unit,
  onConfirm: (voiceName: String, gender: String, denoise: Boolean) -> Unit,
) {
  var voiceName by remember(initialName) { mutableStateOf(initialName) }
  var gender by remember { mutableStateOf("Nữ") }
  var denoise by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.clone_dialog_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = voiceName,
          onValueChange = { voiceName = it },
          label = { Text(stringResource(R.string.clone_name_label)) },
          placeholder = { Text(stringResource(R.string.clone_name_hint)) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("clone_voice_name_input"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(R.string.clone_gender_label),
            style = MaterialTheme.typography.labelLarge,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = gender == "Nữ",
              onClick = { gender = "Nữ" },
              label = { Text(stringResource(R.string.picker_filter_female)) },
            )
            FilterChip(
              selected = gender == "Nam",
              onClick = { gender = "Nam" },
              label = { Text(stringResource(R.string.picker_filter_male)) },
            )
            FilterChip(
              selected = gender == "Đa dạng",
              onClick = { gender = "Đa dạng" },
              label = { Text(stringResource(R.string.clone_gender_neutral)) },
            )
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { denoise = !denoise },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.clone_denoise_label),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
          )
          Switch(
            checked = denoise,
            onCheckedChange = { denoise = it },
            modifier = Modifier.testTag("clone_denoise_switch"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(voiceName.trim(), gender, denoise) },
        enabled = voiceName.trim().isNotEmpty(),
        modifier = Modifier.testTag("clone_confirm_button"),
      ) {
        Text(stringResource(R.string.action_save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    },
  )
}
