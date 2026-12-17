package com.nexo.tts.feature.models

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.data.ModelInstallState
import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.ModelInstallStatus
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.formatFileSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
  viewModel: ModelsViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var importTargetModelId by remember { mutableStateOf<String?>(null) }
  var deleteTarget by remember { mutableStateOf<ModelInstallState?>(null) }

  val modelFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
    val targetId = importTargetModelId
    if (targetId != null && uris.isNotEmpty()) {
      viewModel.importLocalFiles(targetId, uris)
    }
    importTargetModelId = null
  }

  val cloningWavPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) viewModel.importCloningSample(uri)
  }

  LaunchedEffect(state.statusMessage) {
    state.statusMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearMessage()
    }
  }

  val grouped = remember(state.models) {
    state.models.groupBy { it.spec.engine.groupRank() }.toSortedMap()
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.title_models)) },
        navigationIcon = {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("models_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      grouped.forEach { (rank, itemsInGroup) ->
        item(key = "header_$rank") {
          val titleRes = when (rank) {
            0 -> R.string.models_group_piper
            1 -> R.string.models_group_kokoro
            else -> R.string.models_group_vieneu
          }
          Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 6.dp),
          )
        }

        items(itemsInGroup, key = { it.spec.id }) { item ->
          ModelCard(
            item = item,
            onDownload = { viewModel.downloadModel(item.spec.id) },
            onCancel = { viewModel.cancelDownload(item.spec.id) },
            onImportLocal = {
              importTargetModelId = item.spec.id
              modelFilePicker.launch(arrayOf("*/*"))
            },
            onDelete = { deleteTarget = item },
          )
        }
      }

      // Voice cloning sample manager for VieNeu-TTS v3 Turbo
      item(key = "cloning_section") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(stringResource(R.string.control_voice_cloning), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = state.activeCloningPath == null,
                onClick = { viewModel.selectCloningSample(null) },
                label = { Text(stringResource(R.string.control_voice_cloning_none)) },
              )
              state.cloningSamples.forEach { sample ->
                FilterChip(
                  selected = state.activeCloningPath == sample.absolutePath,
                  onClick = { viewModel.selectCloningSample(sample.absolutePath) },
                  label = { Text(sample.name, maxLines = 1) },
                )
              }
            }
            OutlinedButton(onClick = { cloningWavPicker.launch(arrayOf("audio/wav", "audio/*")) }) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text(stringResource(R.string.control_pick_cloning_wav))
            }
          }
        }
      }
    }
  }

  deleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      title = { Text(stringResource(R.string.action_delete)) },
      text = { Text(stringResource(R.string.models_delete_confirm, target.spec.name)) },
      confirmButton = {
        Button(onClick = {
          viewModel.deleteModel(target.spec.id)
          deleteTarget = null
        }) { Text(stringResource(R.string.action_delete)) }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) }
      },
    )
  }
}

@Composable
private fun ModelCard(
  item: ModelInstallState,
  onDownload: () -> Unit,
  onCancel: () -> Unit,
  onImportLocal: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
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
        Column(modifier = Modifier.weight(1f)) {
          Text(item.spec.name, style = MaterialTheme.typography.titleSmall)
          Text(
            text = "${item.spec.languageLabel} · ~${formatFileSize(item.spec.downloadSizeBytes)} · ${item.spec.sampleRateHz / 1000}kHz",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (item.status == ModelInstallStatus.INSTALLED) {
          IconButton(onClick = onDelete) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
          }
        }
      }

      Text(item.spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

      val statusLabel = when (item.status) {
        ModelInstallStatus.NOT_INSTALLED -> stringResource(R.string.models_status_not_installed)
        ModelInstallStatus.QUEUED -> stringResource(R.string.models_status_queued)
        ModelInstallStatus.DOWNLOADING -> stringResource(
          R.string.models_status_downloading,
          formatFileSize(item.downloadedBytes),
          formatFileSize(item.totalBytes),
        )
        ModelInstallStatus.VERIFYING -> stringResource(R.string.models_status_verifying)
        ModelInstallStatus.INSTALLED -> stringResource(
          R.string.models_status_installed,
          formatFileSize(item.installedBytesOnDisk.coerceAtLeast(item.spec.installedSizeBytes)),
        )
        ModelInstallStatus.FAILED -> stringResource(R.string.models_status_failed, item.errorMessage.orEmpty())
        ModelInstallStatus.PAUSED -> stringResource(R.string.action_pause)
      }
      Text(statusLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

      if (item.status == ModelInstallStatus.DOWNLOADING) {
        LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth())
      } else if (item.status == ModelInstallStatus.QUEUED || item.status == ModelInstallStatus.VERIFYING) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (item.status) {
          ModelInstallStatus.NOT_INSTALLED, ModelInstallStatus.FAILED, ModelInstallStatus.PAUSED -> {
            Button(onClick = onDownload) {
              Icon(Icons.Filled.Download, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.action_download))
            }
            OutlinedButton(onClick = onImportLocal) {
              Text(stringResource(R.string.action_import_files))
            }
          }
          ModelInstallStatus.QUEUED, ModelInstallStatus.DOWNLOADING -> {
            OutlinedButton(onClick = onCancel) {
              Icon(Icons.Filled.Close, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.action_cancel))
            }
          }
          ModelInstallStatus.INSTALLED -> {
            OutlinedButton(onClick = onImportLocal) {
              Text(stringResource(R.string.action_import_files))
            }
          }
          ModelInstallStatus.VERIFYING -> Unit
        }
      }
    }
  }
}
