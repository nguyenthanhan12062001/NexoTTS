package com.nexo.tts.feature.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.QuickTagSpec
import com.nexo.tts.core.model.SpeechTagEditor
import com.nexo.tts.core.model.SpeechTagProcessor
import com.nexo.tts.core.model.TagKind
import com.nexo.tts.core.ui.R
import kotlin.math.roundToInt

/**
 * Syntax-highlights speech tags (`[nghỉ 500ms]`, `[cười]`, `<en>...</en>`, `[chậm]`, `[digits]`)
 * directly inside Studio's OutlinedTextField without altering offsets (S1.5).
 */
class SpeechTagVisualTransformation(
  private val enabled: Boolean,
  private val engine: EngineType,
  private val pauseColor: Color,
  private val pauseBg: Color,
  private val emotionColor: Color,
  private val emotionBg: Color,
  private val directiveColor: Color,
  private val directiveBg: Color,
  private val langColor: Color,
  private val langBg: Color,
  private val invalidColor: Color,
  private val invalidBg: Color,
) : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    if (!enabled || text.text.isEmpty()) {
      return TransformedText(text, OffsetMapping.Identity)
    }
    val spans = SpeechTagProcessor.findTagSpans(text.text, engine)
    if (spans.isEmpty()) {
      return TransformedText(text, OffsetMapping.Identity)
    }
    val highlighted = buildAnnotatedString {
      append(text.text)
      for (span in spans) {
        val (fg, bg) = if (!span.isValid) {
          invalidColor to invalidBg
        } else {
          when (span.kind) {
            TagKind.PAUSE -> pauseColor to pauseBg
            TagKind.EMOTION -> emotionColor to emotionBg
            TagKind.SPEECH_MODE, TagKind.SPEED_MODIFIER -> directiveColor to directiveBg
            TagKind.LANGUAGE_EN -> langColor to langBg
            TagKind.INVALID -> invalidColor to invalidBg
          }
        }
        addStyle(
          style = SpanStyle(
            color = fg,
            background = bg,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (!span.isValid) TextDecoration.Underline else TextDecoration.None,
          ),
          start = span.start.coerceIn(0, text.length),
          end = span.endExclusive.coerceIn(0, text.length),
        )
      }
    }
    return TransformedText(highlighted, OffsetMapping.Identity)
  }
}

@Composable
fun rememberSpeechTagVisualTransformation(
  enabled: Boolean,
  engine: EngineType = EngineType.VIENEU_TURBO_ONNX,
): VisualTransformation {
  val cs = MaterialTheme.colorScheme
  return remember(enabled, engine, cs) {
    SpeechTagVisualTransformation(
      enabled = enabled,
      engine = engine,
      pauseColor = cs.primary,
      pauseBg = cs.primaryContainer.copy(alpha = 0.55f),
      emotionColor = cs.tertiary,
      emotionBg = cs.tertiaryContainer.copy(alpha = 0.55f),
      directiveColor = cs.secondary,
      directiveBg = cs.secondaryContainer.copy(alpha = 0.6f),
      langColor = cs.primary,
      langBg = cs.surfaceVariant.copy(alpha = 0.9f),
      invalidColor = cs.error,
      invalidBg = cs.errorContainer.copy(alpha = 0.5f),
    )
  }
}

fun applyQuickTagToTextFieldValue(
  current: TextFieldValue,
  tag: QuickTagSpec,
  maxLength: Int = 20_000,
): TextFieldValue {
  val result = SpeechTagEditor.insertTag(
    text = current.text,
    selectionStart = current.selection.start,
    selectionEnd = current.selection.end,
    tag = tag,
    maxLength = maxLength,
  )
  return TextFieldValue(
    text = result.text,
    selection = TextRange(result.selectionStart, result.selectionEnd),
  )
}

@Composable
fun StudioQuickTagsBar(
  engine: EngineType,
  canUndo: Boolean,
  onInsertTag: (QuickTagSpec) -> Unit,
  onUndo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val config = LocalConfiguration.current
  val isVietnamese = remember(config) {
    val loc = config.locales[0]
    loc?.language.equals("vi", ignoreCase = true)
  }

  var pauseMenuExpanded by remember { mutableStateOf(false) }
  var showCustomPauseDialog by remember { mutableStateOf(false) }
  var customPauseInput by remember { mutableStateOf("1.5s") }

  val isVieNeu = SpeechTagProcessor.isVieNeuEngine(engine)
  val supportsEmotion = engine == EngineType.VIENEU_TURBO || engine == EngineType.VIENEU_TURBO_ONNX

  val pausePresets = remember(isVietnamese) {
    if (isVietnamese) {
      listOf(
        "0.3s" to "[nghỉ 300ms]",
        "0.5s" to "[nghỉ 500ms]",
        "1s" to "[nghỉ 1s]",
        "2s" to "[nghỉ 2s]",
      )
    } else {
      listOf(
        "0.3s" to "[pause 300ms]",
        "0.5s" to "[pause 500ms]",
        "1s" to "[pause 1s]",
        "2s" to "[pause 2s]",
      )
    }
  }

  val directiveTags = remember(isVietnamese) {
    if (isVietnamese) {
      listOf(
        Triple(
          "digits",
          R.string.tags_digits_label,
          QuickTagSpec(id = "digits", insertToken = "[đọc từng số]", closingToken = "[/đọc từng số]", isWrapping = true),
        ),
        Triple(
          "spell",
          R.string.tags_spell_label,
          QuickTagSpec(id = "spell", insertToken = "[đánh vần]", closingToken = "[/đánh vần]", isWrapping = true),
        ),
        Triple(
          "slow",
          R.string.tags_slow_label,
          QuickTagSpec(id = "slow", insertToken = "[chậm]", closingToken = "[/chậm]", isWrapping = true),
        ),
        Triple(
          "fast",
          R.string.tags_fast_label,
          QuickTagSpec(id = "fast", insertToken = "[nhanh]", closingToken = "[/nhanh]", isWrapping = true),
        ),
      )
    } else {
      listOf(
        Triple(
          "digits",
          R.string.tags_digits_label,
          QuickTagSpec(id = "digits", insertToken = "[digits]", closingToken = "[/digits]", isWrapping = true),
        ),
        Triple(
          "spell",
          R.string.tags_spell_label,
          QuickTagSpec(id = "spell", insertToken = "[spell]", closingToken = "[/spell]", isWrapping = true),
        ),
        Triple(
          "slow",
          R.string.tags_slow_label,
          QuickTagSpec(id = "slow", insertToken = "[slow]", closingToken = "[/slow]", isWrapping = true),
        ),
        Triple(
          "fast",
          R.string.tags_fast_label,
          QuickTagSpec(id = "fast", insertToken = "[fast]", closingToken = "[/fast]", isWrapping = true),
        ),
      )
    }
  }

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    LazyRow(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Pause dropdown chip (all offline engines)
      item(key = "pause_chip") {
        Box {
          AssistChip(
            onClick = { pauseMenuExpanded = true },
            leadingIcon = {
              Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text(stringResource(R.string.tags_pause_chip)) },
            modifier = Modifier.testTag("studio_tag_pause_chip"),
          )
          DropdownMenu(
            expanded = pauseMenuExpanded,
            onDismissRequest = { pauseMenuExpanded = false },
          ) {
            pausePresets.forEach { (label, tagStr) ->
              DropdownMenuItem(
                text = { Text("$label  ($tagStr)") },
                onClick = {
                  pauseMenuExpanded = false
                  onInsertTag(QuickTagSpec(id = "pause_$label", insertToken = tagStr))
                },
              )
            }
            DropdownMenuItem(
              text = { Text(stringResource(R.string.tags_pause_custom)) },
              onClick = {
                pauseMenuExpanded = false
                showCustomPauseDialog = true
              },
            )
          }
        }
      }

      // VieNeu <en>...</en> wrap chip
      if (isVieNeu) {
        item(key = "en_wrap_chip") {
          AssistChip(
            onClick = {
              onInsertTag(
                QuickTagSpec(
                  id = "en_wrap",
                  insertToken = "<en>",
                  closingToken = "</en>",
                  isWrapping = true,
                ),
              )
            },
            leadingIcon = {
              Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text("<en> ${stringResource(R.string.tags_en_wrap)}") },
            modifier = Modifier.testTag("studio_tag_en_chip"),
          )
        }
      }

      // VieNeu Turbo experimental emotion tags (slots 1..3 ONLY — never 0, 4..7, or reserved_*)
      if (supportsEmotion) {
        val emotions = if (isVietnamese) {
          listOf(
            "chuckle" to "[cười]",
            "sigh" to "[thở dài]",
            "throat" to "[hắng giọng]",
          )
        } else {
          listOf(
            "chuckle" to "[chuckle]",
            "sigh" to "[sigh]",
            "throat" to "[clear throat]",
          )
        }
        items(emotions, key = { it.first }) { (key, tagStr) ->
          AssistChip(
            onClick = { onInsertTag(QuickTagSpec(id = "emotion_$key", insertToken = tagStr)) },
            label = {
              Text("$tagStr · ${stringResource(R.string.tags_emotion_experimental)}")
            },
            colors = AssistChipDefaults.assistChipColors(
              labelColor = MaterialTheme.colorScheme.tertiary,
            ),
          )
        }
      }

      // Bilingual app-defined tags (displayed per app language, accepted in both VI & EN)
      items(directiveTags, key = { it.first }) { (key, labelRes, spec) ->
        AssistChip(
          onClick = { onInsertTag(spec) },
          leadingIcon = if (key == "slow" || key == "fast") {
            { Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) }
          } else null,
          label = { Text("${stringResource(labelRes)} (${spec.insertToken})") },
          modifier = Modifier.testTag("studio_tag_${key}_chip"),
        )
      }
    }

    if (canUndo) {
      IconButton(
        onClick = onUndo,
        modifier = Modifier.testTag("studio_text_undo_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Undo,
          contentDescription = stringResource(R.string.studio_undo_text),
        )
      }
    }
  }

  if (showCustomPauseDialog) {
    AlertDialog(
      onDismissRequest = { showCustomPauseDialog = false },
      title = { Text(stringResource(R.string.tags_pause_custom_title)) },
      text = {
        Column {
          OutlinedTextField(
            value = customPauseInput,
            onValueChange = { customPauseInput = it },
            placeholder = { Text(stringResource(R.string.tags_pause_custom_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.tags_pause_custom_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val ms = parseCustomPauseToMs(customPauseInput)
            if (ms != null) {
              val tag = if (isVietnamese) {
                if (ms % 1000 == 0) "[nghỉ ${ms / 1000}s]" else "[nghỉ ${ms}ms]"
              } else {
                if (ms % 1000 == 0) "[pause ${ms / 1000}s]" else "[pause ${ms}ms]"
              }
              onInsertTag(QuickTagSpec(id = "pause_custom", insertToken = tag))
              showCustomPauseDialog = false
            }
          },
          enabled = parseCustomPauseToMs(customPauseInput) != null,
        ) {
          Text(stringResource(R.string.action_apply))
        }
      },
      dismissButton = {
        TextButton(onClick = { showCustomPauseDialog = false }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

internal fun parseCustomPauseToMs(raw: String): Int? {
  val clean = raw.trim().lowercase().replace(',', '.')
  if (clean.isEmpty()) return null
  val ms = when {
    clean.endsWith("ms") -> clean.removeSuffix("ms").trim().toDoubleOrNull()?.roundToInt()
    clean.endsWith("s") -> clean.removeSuffix("s").trim().toDoubleOrNull()?.times(1000.0)?.roundToInt()
    else -> {
      val num = clean.toDoubleOrNull() ?: return null
      if (num <= 10.0) (num * 1000.0).roundToInt() else num.roundToInt()
    }
  } ?: return null
  return ms.takeIf { it in 50..10_000 }
}
