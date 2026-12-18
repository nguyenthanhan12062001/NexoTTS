package com.nexo.tts.feature.studio

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.model.SpeechPreset
import com.nexo.tts.core.model.SpeechPresetDefaults
import com.nexo.tts.core.ui.R

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpeechPresetBar(
  presets: List<SpeechPreset>,
  activePresetId: String?,
  isActivePresetModified: Boolean,
  hasHiddenBuiltIns: Boolean,
  currentVoiceName: String,
  onSelectPreset: (SpeechPreset) -> Unit,
  onSaveNewPreset: (name: String, attachVoice: Boolean) -> Unit,
  onUpdateActivePreset: () -> Unit,
  onRenamePreset: (presetId: String, newName: String) -> Unit,
  onDeleteOrHidePreset: (presetId: String) -> Unit,
  onRestoreDefaults: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showAddDialog by remember { mutableStateOf(false) }
  var newPresetName by remember { mutableStateOf("") }
  var attachCurrentVoice by remember { mutableStateOf(true) }

  var renamingPreset by remember { mutableStateOf<SpeechPreset?>(null) }
  var renameValue by remember { mutableStateOf("") }

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      items(presets, key = { it.id }) { preset ->
        val isSelected = preset.id == activePresetId
        var menuOpen by remember { mutableStateOf(false) }
        val displayName = resolveStudioPresetName(preset)

        Box {
          Surface(
            color = if (isSelected) {
              MaterialTheme.colorScheme.secondaryContainer
            } else {
              MaterialTheme.colorScheme.surfaceContainerLow
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .combinedClickable(
                onClick = { onSelectPreset(preset) },
                onLongClick = { menuOpen = true },
              )
              .testTag("studio_preset_${preset.id}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              if (isSelected) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.size(15.dp),
                )
              }
              Text(
                text = if (isSelected && isActivePresetModified) "$displayName*" else displayName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) {
                  MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
              )
              if (!preset.voiceId.isNullOrBlank()) {
                Icon(
                  imageVector = Icons.Rounded.RecordVoiceOver,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(13.dp),
                )
              }
            }
          }

          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (!preset.isBuiltIn) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.action_rename)) },
                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                onClick = {
                  menuOpen = false
                  renamingPreset = preset
                  renameValue = preset.name
                },
              )
            }
            DropdownMenuItem(
              text = {
                Text(stringResource(if (preset.isBuiltIn) R.string.preset_hide else R.string.action_delete))
              },
              leadingIcon = {
                Icon(
                  if (preset.isBuiltIn) Icons.Rounded.VisibilityOff else Icons.Rounded.Delete,
                  contentDescription = null,
                )
              },
              onClick = {
                menuOpen = false
                onDeleteOrHidePreset(preset.id)
              },
            )
            if (hasHiddenBuiltIns) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.preset_restore_defaults)) },
                leadingIcon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
                onClick = {
                  menuOpen = false
                  onRestoreDefaults()
                },
              )
            }
          }
        }
      }

      item(key = "add_preset") {
        AssistChip(
          onClick = {
            newPresetName = ""
            attachCurrentVoice = true
            showAddDialog = true
          },
          leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(stringResource(R.string.preset_modified_save_new)) },
          modifier = Modifier.testTag("studio_preset_add_button"),
        )
      }

      if (hasHiddenBuiltIns) {
        item(key = "restore_presets") {
          AssistChip(
            onClick = onRestoreDefaults,
            leadingIcon = { Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(stringResource(R.string.preset_restore_defaults)) },
          )
        }
      }
    }

    // Inline save/update bar when active preset has been tweaked
    val activePreset = presets.firstOrNull { it.id == activePresetId }
    if (isActivePresetModified && activePreset != null) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (!activePreset.isBuiltIn) {
          TextButton(onClick = onUpdateActivePreset) {
            Text(stringResource(R.string.preset_modified_update))
          }
        }
        TextButton(
          onClick = {
            newPresetName = "${resolveStudioPresetNameRaw(activePreset)} (2)"
            attachCurrentVoice = true
            showAddDialog = true
          },
        ) {
          Text(stringResource(R.string.preset_modified_save_new))
        }
      }
    }
  }

  if (showAddDialog) {
    AlertDialog(
      onDismissRequest = { showAddDialog = false },
      title = { Text(stringResource(R.string.preset_add_title)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = newPresetName,
            onValueChange = { newPresetName = it },
            placeholder = { Text(stringResource(R.string.preset_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Checkbox(
              checked = attachCurrentVoice,
              onCheckedChange = { attachCurrentVoice = it },
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.preset_attach_voice, currentVoiceName),
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            onSaveNewPreset(newPresetName, attachCurrentVoice)
            showAddDialog = false
          },
          enabled = newPresetName.isNotBlank(),
        ) {
          Text(stringResource(R.string.action_save))
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }

  renamingPreset?.let { target ->
    AlertDialog(
      onDismissRequest = { renamingPreset = null },
      title = { Text(stringResource(R.string.preset_rename_title)) },
      text = {
        OutlinedTextField(
          value = renameValue,
          onValueChange = { renameValue = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onRenamePreset(target.id, renameValue)
            renamingPreset = null
          },
          enabled = renameValue.isNotBlank(),
        ) {
          Text(stringResource(R.string.action_save))
        }
      },
      dismissButton = {
        TextButton(onClick = { renamingPreset = null }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@Composable
private fun resolveStudioPresetName(preset: SpeechPreset): String = when (preset.builtInKey) {
  SpeechPresetDefaults.KEY_STORYTELLING -> stringResource(R.string.preset_storytelling)
  SpeechPresetDefaults.KEY_NEWS -> stringResource(R.string.preset_news)
  SpeechPresetDefaults.KEY_STUDY -> stringResource(R.string.preset_study)
  else -> preset.name
}

private fun resolveStudioPresetNameRaw(preset: SpeechPreset): String = preset.name
