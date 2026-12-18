package com.nexo.tts.feature.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.model.TtsSynthesisParams
import com.nexo.tts.core.model.VieNeuDialect
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.VoiceParameterSliderRow
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VieNeuNanoControls(
  params: TtsSynthesisParams,
  onUpdateParams: (TtsSynthesisParams) -> Unit,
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
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("vieneu_steps_chip_$stepValue"),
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

    VieNeuDialectSelector(
      selected = params.vieNeuDialect,
      onSelect = { onUpdateParams(params.copy(vieNeuDialect = it)) },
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
  onUpdateParams: (TtsSynthesisParams) -> Unit,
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
  }
}
