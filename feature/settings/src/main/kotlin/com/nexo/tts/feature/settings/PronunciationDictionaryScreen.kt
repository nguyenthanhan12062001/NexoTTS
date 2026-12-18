package com.nexo.tts.feature.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.model.PronunciationRule
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.NexoEmptyState
import com.nexo.tts.core.ui.components.NexoSearchField
import java.util.UUID
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PronunciationDictionaryScreen(
  viewModel: SettingsViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val rules = state.settings.pronunciationRules
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var searchQuery by remember { mutableStateOf("") }
  var editingRule by remember { mutableStateOf<PronunciationRule?>(null) }
  var showEditorDialog by remember { mutableStateOf(false) }

  val filteredRules = remember(rules, searchQuery) {
    if (searchQuery.isBlank()) {
      rules
    } else {
      rules.filter {
        it.source.contains(searchQuery, ignoreCase = true) ||
          it.replacement.contains(searchQuery, ignoreCase = true)
      }
    }
  }

  val presetsAddedFmt = stringResource(R.string.dict_presets_added)
  val presetsNoneMsg = stringResource(R.string.dict_presets_already_added)
  val exportedFmt = stringResource(R.string.dict_exported_notice)
  val importedFmt = stringResource(R.string.dict_imported_notice)
  val importEmptyMsg = stringResource(R.string.dict_import_empty_notice)

  val exportDictLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    if (uri != null) {
      viewModel.exportPronunciationRules(context, uri) { result ->
        scope.launch {
          val msg = result.fold(
            onSuccess = { count -> String.format(exportedFmt, count) },
            onFailure = { it.message ?: "Export failed" },
          )
          snackbarHostState.showSnackbar(msg)
        }
      }
    }
  }

  val importDictLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.importPronunciationRules(context, uri) { result ->
        scope.launch {
          val msg = result.fold(
            onSuccess = { count -> if (count > 0) String.format(importedFmt, count) else importEmptyMsg },
            onFailure = { it.message ?: "Import failed" },
          )
          snackbarHostState.showSnackbar(msg)
        }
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
        .navigationBarsPadding()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val useTwoCols = maxWidth >= 720.dp

      Column(
        modifier = Modifier
          .widthIn(max = 1040.dp)
          .fillMaxSize()
          .padding(horizontal = if (useTwoCols) 20.dp else 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("dict_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
          Text(
            text = stringResource(R.string.title_pronunciation_dict),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { importDictLauncher.launch(arrayOf("application/json", "text/csv", "text/plain", "*/*")) },
            modifier = Modifier.testTag("dict_import_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.FileUpload,
              contentDescription = stringResource(R.string.dict_import_cta),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          if (rules.isNotEmpty()) {
            IconButton(
              onClick = { exportDictLauncher.launch("nexotts_pronunciation_dict.json") },
              modifier = Modifier.testTag("dict_export_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.FileDownload,
                contentDescription = stringResource(R.string.dict_export_cta),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
          TextButton(
            onClick = {
              viewModel.addStarterPronunciationRules { added ->
                scope.launch {
                  val msg = if (added > 0) String.format(presetsAddedFmt, added) else presetsNoneMsg
                  snackbarHostState.showSnackbar(msg)
                }
              }
            },
            modifier = Modifier.testTag("dict_presets_button"),
          ) {
            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.dict_load_presets))
          }
        }

        NexoSearchField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = stringResource(R.string.dict_search_hint),
          testTag = "dict_search_input",
        )

        if (filteredRules.isEmpty()) {
          Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            NexoEmptyState(
              icon = Icons.Filled.Spellcheck,
              title = stringResource(R.string.dict_empty_title),
              body = stringResource(R.string.dict_empty_body),
              action = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = {
                      editingRule = null
                      showEditorDialog = true
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("dict_empty_add_button"),
                  ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.dict_add_rule))
                  }
                  OutlinedButton(
                    onClick = {
                      viewModel.addStarterPronunciationRules { added ->
                        scope.launch {
                          val msg = if (added > 0) String.format(presetsAddedFmt, added) else presetsNoneMsg
                          snackbarHostState.showSnackbar(msg)
                        }
                      }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text(stringResource(R.string.dict_load_presets))
                  }
                }
              },
            )
          }
        } else if (useTwoCols) {
          val rows = filteredRules.chunked(2)
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(rows, key = { row -> row.joinToString("_") { it.id } }) { rowRules ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                rowRules.forEach { rule ->
                  PronunciationRuleCard(
                    rule = rule,
                    onPreview = {
                      viewModel.previewPronunciationRule(rule.replacement) { err ->
                        scope.launch { snackbarHostState.showSnackbar(err) }
                      }
                    },
                    onEdit = {
                      editingRule = rule
                      showEditorDialog = true
                    },
                    onToggle = { viewModel.togglePronunciationRule(rule.id) },
                    onDelete = { viewModel.deletePronunciationRule(rule.id) },
                    modifier = Modifier.weight(1f),
                  )
                }
                if (rowRules.size == 1) {
                  Spacer(Modifier.weight(1f))
                }
              }
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(filteredRules, key = { it.id }) { rule ->
              PronunciationRuleCard(
                rule = rule,
                onPreview = {
                  viewModel.previewPronunciationRule(rule.replacement) { err ->
                    scope.launch { snackbarHostState.showSnackbar(err) }
                  }
                },
                onEdit = {
                  editingRule = rule
                  showEditorDialog = true
                },
                onToggle = { viewModel.togglePronunciationRule(rule.id) },
                onDelete = { viewModel.deletePronunciationRule(rule.id) },
              )
            }
          }
        }

        if (filteredRules.isNotEmpty()) {
          OutlinedButton(
            onClick = {
              editingRule = null
              showEditorDialog = true
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp)
              .testTag("dict_add_fab"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.dict_add_rule), style = MaterialTheme.typography.titleSmall)
          }
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Info,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = stringResource(R.string.dict_banner_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }

  if (showEditorDialog) {
    PronunciationRuleEditorDialog(
      initial = editingRule,
      onDismiss = { showEditorDialog = false },
      onSave = { rule ->
        viewModel.upsertPronunciationRule(rule)
        showEditorDialog = false
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PronunciationRuleCard(
  rule: PronunciationRule,
  onPreview: () -> Unit,
  onEdit: () -> Unit,
  onToggle: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onEdit)
      .testTag("dict_rule_card_${rule.id}"),
  ) {
    Row(
      modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = rule.source,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = rule.replacement,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RuleBadge(
            text = stringResource(
              if (rule.matchWholeWord) R.string.dict_badge_whole else R.string.dict_badge_substr,
            ),
          )
          if (rule.caseSensitive) {
            RuleBadge(text = stringResource(R.string.dict_badge_case))
          }
        }
      }
      IconButton(
        onClick = onPreview,
        modifier = Modifier.testTag("dict_rule_preview_${rule.id}"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.VolumeUp,
          contentDescription = stringResource(R.string.dict_preview_cd),
          tint = MaterialTheme.colorScheme.primary,
        )
      }
      Switch(
        checked = rule.isEnabled,
        onCheckedChange = { onToggle() },
        modifier = Modifier.testTag("dict_rule_toggle_${rule.id}"),
      )
      IconButton(onClick = onEdit) {
        Icon(
          imageVector = Icons.Filled.Edit,
          contentDescription = stringResource(R.string.dict_edit_rule),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("dict_rule_delete_${rule.id}"),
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

@Composable
private fun RuleBadge(text: String) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}

@Composable
private fun PronunciationRuleEditorDialog(
  initial: PronunciationRule?,
  onDismiss: () -> Unit,
  onSave: (PronunciationRule) -> Unit,
) {
  var source by remember(initial) { mutableStateOf(initial?.source.orEmpty()) }
  var replacement by remember(initial) { mutableStateOf(initial?.replacement.orEmpty()) }
  var matchWholeWord by remember(initial) { mutableStateOf(initial?.matchWholeWord ?: true) }
  var caseSensitive by remember(initial) { mutableStateOf(initial?.caseSensitive ?: false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        stringResource(if (initial == null) R.string.dict_add_rule else R.string.dict_edit_rule),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = source,
          onValueChange = { source = it },
          label = { Text(stringResource(R.string.dict_source_label)) },
          placeholder = { Text(stringResource(R.string.dict_source_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dict_source_input"),
        )
        OutlinedTextField(
          value = replacement,
          onValueChange = { replacement = it },
          label = { Text(stringResource(R.string.dict_replacement_label)) },
          placeholder = { Text(stringResource(R.string.dict_replacement_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dict_replacement_input"),
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { matchWholeWord = !matchWholeWord },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(stringResource(R.string.dict_whole_word), style = MaterialTheme.typography.bodyMedium)
          Switch(checked = matchWholeWord, onCheckedChange = { matchWholeWord = it })
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { caseSensitive = !caseSensitive },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(stringResource(R.string.dict_case_sensitive), style = MaterialTheme.typography.bodyMedium)
          Switch(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cleanSrc = source.trim()
          val cleanRep = replacement.trim()
          if (cleanSrc.isNotEmpty() && cleanRep.isNotEmpty()) {
            onSave(
              PronunciationRule(
                id = initial?.id ?: "rule_${UUID.randomUUID().toString().take(8)}",
                source = cleanSrc,
                replacement = cleanRep,
                isEnabled = initial?.isEnabled ?: true,
                matchWholeWord = matchWholeWord,
                caseSensitive = caseSensitive,
              ),
            )
          }
        },
        enabled = source.trim().isNotEmpty() && replacement.trim().isNotEmpty(),
        modifier = Modifier.testTag("dict_save_rule_button"),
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
