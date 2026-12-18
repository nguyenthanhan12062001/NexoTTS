package com.nexo.tts.feature.studio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.NexoEmptyState
import com.nexo.tts.core.ui.components.NexoFilterPill
import com.nexo.tts.core.ui.components.formatDurationMs
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle
import java.util.Locale

@Composable
fun DocumentReaderScreen(
  viewModel: StudioViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var showSleepTimerDialog by remember { mutableStateOf(false) }

  val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      viewModel.importDocumentFromUri(uri)
    }
  }

  val openDocPicker: () -> Unit = {
    docPicker.launch(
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

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearSnackbar()
    }
  }

  val finishedNotice = stringResource(R.string.reader_finished_notice)
  val expiredNotice = stringResource(R.string.reader_sleep_expired)
  val defaultEditorTitle = stringResource(R.string.reader_card_title)
  val audiobookDoneNotice = stringResource(R.string.reader_export_audiobook_done)
  val session = state.documentSession

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
    bottomBar = {
      if (session != null) {
        ReaderBottomControlsBar(
          isReading = state.isReadingDocument,
          progress = session.progressFraction,
          speed = state.params.speed,
          sleepTimerActive = state.sleepTimer.isActive,
          sleepRemainingSeconds = state.sleepTimer.remainingSeconds,
          onTogglePlayPause = { viewModel.toggleDocumentReading(finishedNotice) },
          onCycleSpeed = {
            val nextSpeed = when {
              state.params.speed < 0.95f -> 1.0f
              state.params.speed < 1.15f -> 1.2f
              state.params.speed < 1.45f -> 1.5f
              else -> 0.8f
            }
            viewModel.onUpdateParams(state.params.copy(speed = nextSpeed))
          },
          onOpenSleepTimer = { showSleepTimerDialog = true },
          modifier = Modifier.navigationBarsPadding(),
        )
      }
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 820.dp)
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("reader_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
          Text(
            text = stringResource(R.string.title_document_reader),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = openDocPicker,
            enabled = !state.isExtractingDocument,
            modifier = Modifier.testTag("reader_import_button"),
          ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.reader_import_doc))
          }
          if (session != null) {
            IconButton(
              onClick = viewModel::closeDocumentSession,
              modifier = Modifier.testTag("reader_close_doc_button"),
            ) {
              Icon(Icons.Default.Close, contentDescription = stringResource(R.string.reader_clear_doc))
            }
          }
        }

        if (state.isExtractingDocument) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = stringResource(R.string.reader_importing),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }
        }

        // Multi-document Bookshelf switcher
        if (state.savedDocuments.size > 1) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = stringResource(R.string.reader_bookshelf_title, state.savedDocuments.size),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              state.savedDocuments.forEach { doc ->
                val active = doc.id == session?.id
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                  border = BorderStroke(
                    1.dp,
                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                  ),
                  modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clickable { viewModel.selectSavedDocument(doc.id) }
                    .testTag("reader_shelf_doc_${doc.id}"),
                ) {
                  Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = doc.title.take(22),
                      style = MaterialTheme.typography.labelMedium,
                      color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                    )
                    IconButton(
                      onClick = { viewModel.deleteSavedDocument(doc.id) },
                      modifier = Modifier.size(28.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_delete),
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Audiobook Export Progress Card
        state.audiobookExportProgress?.let { (done, total) ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = stringResource(R.string.reader_export_audiobook_progress, done, total.coerceAtLeast(1)),
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = viewModel::cancelAudiobookExport) {
                  Text(stringResource(R.string.action_cancel))
                }
              }
              LinearProgressIndicator(
                progress = { (done.toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        if (session == null) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              NexoEmptyState(
                icon = Icons.Filled.MenuBook,
                title = stringResource(R.string.reader_empty_title),
                body = stringResource(R.string.reader_empty_body),
                action = {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Button(
                      onClick = openDocPicker,
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Text(stringResource(R.string.reader_import_doc))
                    }
                    if (state.text.isNotBlank()) {
                      OutlinedButton(
                        onClick = { viewModel.loadCurrentTextAsDocument(defaultEditorTitle) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("reader_load_editor_button"),
                      ) {
                        Text(stringResource(R.string.reader_load_from_editor))
                      }
                    }
                  }
                },
              )
            }
          }
        } else {
          // Document title chip / switcher
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = !state.isExtractingDocument, onClick = openDocPicker),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "${session.sourceType.label} · ${session.title}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              if (state.audiobookExportProgress == null) {
                IconButton(
                  onClick = { viewModel.exportDocumentAsAudiobook(audiobookDoneNotice) },
                  modifier = Modifier.testTag("reader_export_audiobook_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = stringResource(R.string.reader_export_audiobook),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }

          // Chunk pagination + Bookmark toggle
          val isCurrentBookmarked = session.clampedChunkIndex in session.bookmarks
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { viewModel.stepDocumentChunk(-1, finishedNotice) },
              enabled = session.clampedChunkIndex > 0,
              modifier = Modifier.testTag("reader_prev_button"),
            ) {
              Icon(Icons.Filled.ChevronLeft, contentDescription = stringResource(R.string.reader_prev_chunk))
            }
            Text(
              text = stringResource(R.string.reader_page_counter, session.clampedChunkIndex + 1, session.totalChunks),
              style = NexoMonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
              modifier = Modifier.padding(horizontal = 14.dp),
            )
            IconButton(
              onClick = { viewModel.stepDocumentChunk(+1, finishedNotice) },
              enabled = session.clampedChunkIndex < session.chunks.lastIndex,
              modifier = Modifier.testTag("reader_next_button"),
            ) {
              Icon(Icons.Filled.ChevronRight, contentDescription = stringResource(R.string.reader_next_chunk))
            }
            IconButton(
              onClick = viewModel::toggleCurrentBookmark,
              modifier = Modifier.testTag("reader_bookmark_toggle"),
            ) {
              Icon(
                imageVector = if (isCurrentBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = stringResource(
                  if (isCurrentBookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add,
                ),
                tint = if (isCurrentBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          // Bookmarks quick-jump bar
          if (session.bookmarks.isNotEmpty()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = stringResource(R.string.reader_bookmarks_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              session.bookmarks.forEach { bmIdx ->
                NexoFilterPill(
                  label = stringResource(R.string.reader_bookmark_chip, bmIdx + 1),
                  selected = bmIdx == session.clampedChunkIndex,
                  onClick = { viewModel.jumpToDocumentChunk(bmIdx, finishedNotice) },
                  modifier = Modifier.testTag("reader_bookmark_chip_$bmIdx"),
                )
              }
            }
          }

          // Main reading viewport
          val currentChunk = session.chunks.getOrNull(session.clampedChunkIndex).orEmpty()
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = currentChunk,
                style = MaterialTheme.typography.bodyLarge.copy(
                  fontSize = 17.sp,
                  lineHeight = 27.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("reader_chunk_text"),
              )
            }
          }
        }
      }
    }
  }

  if (showSleepTimerDialog) {
    val options = listOf(0, 15, 30, 45, 60)
    AlertDialog(
      onDismissRequest = { showSleepTimerDialog = false },
      title = { Text(stringResource(R.string.reader_sleep_timer)) },
      text = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(3).forEach { rowItems ->
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { mins ->
                  val selected = (mins == 0 && !state.sleepTimer.isActive) ||
                    (mins > 0 && state.sleepTimer.selectedMinutes == mins && state.sleepTimer.isActive)
                  NexoFilterPill(
                    label = if (mins == 0) {
                      stringResource(R.string.reader_sleep_off)
                    } else {
                      stringResource(R.string.reader_sleep_minutes, mins)
                    },
                    selected = selected,
                    onClick = {
                      viewModel.setSleepTimerMinutes(mins, expiredNotice)
                      showSleepTimerDialog = false
                    },
                    modifier = Modifier.testTag("reader_sleep_chip_$mins"),
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSleepTimerDialog = false }) {
          Text(stringResource(R.string.action_close))
        }
      },
    )
  }
}

@Composable
private fun ReaderBottomControlsBar(
  isReading: Boolean,
  progress: Float,
  speed: Float,
  sleepTimerActive: Boolean,
  sleepRemainingSeconds: Int,
  onTogglePlayPause: () -> Unit,
  onCycleSpeed: () -> Unit,
  onOpenSleepTimer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onTogglePlayPause)
            .testTag("reader_play_pause_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isReading) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = stringResource(if (isReading) R.string.action_pause else R.string.reader_play_start),
              modifier = Modifier.size(24.dp),
            )
          }
        }
        LinearProgressIndicator(
          progress = { progress.coerceIn(0f, 1f) },
          modifier = Modifier
            .weight(1f)
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
        )
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onCycleSpeed)
            .testTag("reader_speed_pill"),
        ) {
          Text(
            text = String.format(Locale.US, "%.1fx", speed),
            style = NexoMonoTextStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(
          onClick = onOpenSleepTimer,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 50.dp)
            .testTag("reader_sleep_button"),
        ) {
          Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (sleepTimerActive) {
              formatDurationMs(sleepRemainingSeconds * 1000L)
            } else {
              stringResource(R.string.reader_sleep_button)
            },
            maxLines = 1,
          )
        }
        Button(
          onClick = onTogglePlayPause,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 50.dp)
            .testTag("reader_resume_button"),
        ) {
          Text(
            text = if (isReading) stringResource(R.string.action_pause) else stringResource(R.string.reader_play_resume),
            maxLines = 1,
          )
        }
      }
    }
  }
}
