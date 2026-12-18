package com.nexo.tts.feature.reader

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.ReadingTimeEstimator
import com.nexo.tts.core.ui.R
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
  state: ReaderUiState,
  onImportUri: (Uri) -> Unit,
  onOpenBook: (String) -> Unit,
  onTogglePlayBook: (String) -> Unit,
  onOpenFromStudio: (String) -> Unit,
  onRenameBook: (String, String) -> Unit,
  onSetBookFinished: (String, Boolean) -> Unit,
  onDeleteBook: (DocumentSession) -> Unit,
  onUndoDelete: () -> Unit,
  onClearUndoPrompt: () -> Unit,
  onSearchChange: (String) -> Unit,
  onSortChange: (BookshelfSortMode) -> Unit,
  onToggleGridView: () -> Unit,
  onToggleSkipNonContentEpub: (Boolean) -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onClearSnackbar: () -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  var renamingBook by remember { mutableStateOf<DocumentSession?>(null) }
  var renameText by remember { mutableStateOf("") }

  val openDocLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) onImportUri(uri)
  }

  val undoLabel = stringResource(R.string.action_undo)
  val deletedMsgTemplate = stringResource(R.string.bookshelf_deleted_undo)

  LaunchedEffect(state.deletedBookTitleForUndo) {
    val deletedTitle = state.deletedBookTitleForUndo ?: return@LaunchedEffect
    val result = snackbarHostState.showSnackbar(
      message = String.format(deletedMsgTemplate, deletedTitle),
      actionLabel = undoLabel,
      duration = SnackbarDuration.Short,
    )
    if (result == SnackbarResult.ActionPerformed) {
      onUndoDelete()
    } else {
      onClearUndoPrompt()
    }
  }

  LaunchedEffect(state.snackbarMessage) {
    val msg = state.snackbarMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
    onClearSnackbar()
  }

  val heroBook = remember(state.documents, state.searchQuery) {
    if (state.searchQuery.isNotBlank()) null
    else state.documents.firstOrNull { !it.isFinished } ?: state.documents.firstOrNull()
  }
  val otherBooks = remember(state.documents, heroBook) {
    if (heroBook == null) state.documents else state.documents.filterNot { it.id == heroBook.id }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.title_read),
            fontWeight = FontWeight.SemiBold,
          )
        },
        actions = {
          IconButton(
            onClick = onToggleGridView,
            modifier = Modifier.testTag("bookshelf_view_toggle"),
          ) {
            Icon(
              imageVector = if (state.isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
              contentDescription = stringResource(
                if (state.isGridView) R.string.bookshelf_view_list else R.string.bookshelf_view_grid,
              ),
            )
          }
          FilledTonalIconButton(
            onClick = {
              openDocLauncher.launch(
                arrayOf(
                  "application/epub+zip",
                  "application/pdf",
                  "text/plain",
                  "*/*",
                ),
              )
            },
            modifier = Modifier
              .padding(end = 8.dp)
              .testTag("bookshelf_import_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = stringResource(R.string.bookshelf_import_cta),
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 920.dp),
      ) {
        if (state.importProgress.isImporting) {
          ImportProgressBanner(progress = state.importProgress)
        }

        if (state.documents.isEmpty() && state.searchQuery.isBlank()) {
          BookshelfEmptyState(
            hasStudioDraft = state.studioDraftText.isNotBlank(),
            skipNonContentEpub = state.skipNonContentEpub,
            onToggleSkipNonContent = onToggleSkipNonContentEpub,
            onImportClick = {
              openDocLauncher.launch(
                arrayOf("application/epub+zip", "application/pdf", "text/plain", "*/*"),
              )
            },
            onOpenStudioDraft = { onOpenFromStudio(state.studioDraftText) },
          )
        } else {
          BookshelfSearchAndControls(
            query = state.searchQuery,
            sortMode = state.sortMode,
            skipNonContentEpub = state.skipNonContentEpub,
            onQueryChange = onSearchChange,
            onSortChange = onSortChange,
            onToggleSkipNonContent = onToggleSkipNonContentEpub,
          )

          if (state.isGridView) {
            LazyVerticalGrid(
              columns = GridCells.Adaptive(minSize = 156.dp),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              if (heroBook != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "hero_${heroBook.id}") {
                  ContinueReadingHeroCard(
                    book = heroBook,
                    speed = state.defaultSpeed,
                    isPlayingThis = state.playback.activeDocumentId == heroBook.id && state.playback.isReading,
                    onOpen = { onOpenBook(heroBook.id) },
                    onTogglePlay = {
                      onRequestNotificationPermission()
                      onTogglePlayBook(heroBook.id)
                    },
                  )
                }
              }
              items(otherBooks, key = { it.id }) { doc ->
                BookGridCard(
                  book = doc,
                  speed = state.defaultSpeed,
                  isPlayingThis = state.playback.activeDocumentId == doc.id && state.playback.isReading,
                  onOpen = { onOpenBook(doc.id) },
                  onToggleFinished = { onSetBookFinished(doc.id, !doc.isFinished) },
                  onRename = {
                    renamingBook = doc
                    renameText = doc.title
                  },
                  onDelete = { onDeleteBook(doc) },
                )
              }
            }
          } else {
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              if (heroBook != null) {
                item(key = "hero_${heroBook.id}") {
                  ContinueReadingHeroCard(
                    book = heroBook,
                    speed = state.defaultSpeed,
                    isPlayingThis = state.playback.activeDocumentId == heroBook.id && state.playback.isReading,
                    onOpen = { onOpenBook(heroBook.id) },
                    onTogglePlay = {
                      onRequestNotificationPermission()
                      onTogglePlayBook(heroBook.id)
                    },
                  )
                }
              }
              items(otherBooks, key = { it.id }) { doc ->
                BookListRowCard(
                  book = doc,
                  speed = state.defaultSpeed,
                  isPlayingThis = state.playback.activeDocumentId == doc.id && state.playback.isReading,
                  onOpen = { onOpenBook(doc.id) },
                  onTogglePlay = {
                    onRequestNotificationPermission()
                    onTogglePlayBook(doc.id)
                  },
                  onToggleFinished = { onSetBookFinished(doc.id, !doc.isFinished) },
                  onRename = {
                    renamingBook = doc
                    renameText = doc.title
                  },
                  onDelete = { onDeleteBook(doc) },
                )
              }
            }
          }
        }
      }
    }
  }

  renamingBook?.let { target ->
    AlertDialog(
      onDismissRequest = { renamingBook = null },
      title = { Text(stringResource(R.string.action_rename)) },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = { renameText = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onRenameBook(target.id, renameText)
            renamingBook = null
          },
          enabled = renameText.isNotBlank(),
        ) {
          Text(stringResource(R.string.action_save))
        }
      },
      dismissButton = {
        TextButton(onClick = { renamingBook = null }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@Composable
private fun ImportProgressBanner(progress: ReaderImportProgress) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp),
    shape = RoundedCornerShape(14.dp),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      val label = if (progress.ocrTotalPages > 0) {
        stringResource(R.string.bookshelf_ocr_progress, progress.ocrPage, progress.ocrTotalPages)
      } else {
        stringResource(R.string.bookshelf_importing)
      }
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
      )
      if (progress.ocrTotalPages > 0) {
        LinearProgressIndicator(
          progress = { (progress.ocrPage.toFloat() / progress.ocrTotalPages).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    }
  }
}

@Composable
private fun BookshelfSearchAndControls(
  query: String,
  sortMode: BookshelfSortMode,
  skipNonContentEpub: Boolean,
  onQueryChange: (String) -> Unit,
  onSortChange: (BookshelfSortMode) -> Unit,
  onToggleSkipNonContent: (Boolean) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      placeholder = { Text(stringResource(R.string.bookshelf_search_hint)) },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      trailingIcon = {
        if (query.isNotEmpty()) {
          IconButton(onClick = { onQueryChange("") }) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_clear_text))
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("bookshelf_search_input"),
    )

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      item {
        FilterChip(
          selected = sortMode == BookshelfSortMode.RECENT,
          onClick = { onSortChange(BookshelfSortMode.RECENT) },
          label = { Text(stringResource(R.string.bookshelf_sort_recent)) },
        )
      }
      item {
        FilterChip(
          selected = sortMode == BookshelfSortMode.TITLE,
          onClick = { onSortChange(BookshelfSortMode.TITLE) },
          label = { Text(stringResource(R.string.bookshelf_sort_title)) },
        )
      }
      item {
        FilterChip(
          selected = sortMode == BookshelfSortMode.PROGRESS,
          onClick = { onSortChange(BookshelfSortMode.PROGRESS) },
          label = { Text(stringResource(R.string.bookshelf_sort_progress)) },
        )
      }
      item {
        FilterChip(
          selected = skipNonContentEpub,
          onClick = { onToggleSkipNonContent(!skipNonContentEpub) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.FilterList,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = { Text(stringResource(R.string.bookshelf_skip_epub_chip)) },
          modifier = Modifier.testTag("bookshelf_skip_epub_toggle"),
        )
      }
    }
  }
}

@Composable
private fun ContinueReadingHeroCard(
  book: DocumentSession,
  speed: Float,
  isPlayingThis: Boolean,
  onOpen: () -> Unit,
  onTogglePlay: () -> Unit,
) {
  val remainingText = formatRemainingTimeLabel(book, speed)
  val activeChapter = book.chapterForChunk(book.clampedChunkIndex)?.title

  Card(
    onClick = onOpen,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("bookshelf_hero_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BookCoverArt(
        title = book.title,
        coverPath = book.coverPath,
        sourceBadge = book.sourceType.label,
        modifier = Modifier
          .width(76.dp)
          .height(106.dp),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = stringResource(R.string.bookshelf_continue_reading).uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = book.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val metaLine = buildString {
          if (book.author.isNotBlank()) append(book.author)
          if (!activeChapter.isNullOrBlank()) {
            if (isNotEmpty()) append(" · ")
            append(activeChapter)
          }
        }
        if (metaLine.isNotBlank()) {
          Text(
            text = metaLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        LinearProgressIndicator(
          progress = { book.progressFraction },
          modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(CircleShape),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${(book.progressFraction * 100).roundToInt()}% · $remainingText",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FilledTonalButton(
            onClick = onTogglePlay,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.testTag("bookshelf_hero_play_button"),
          ) {
            Icon(
              imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = stringResource(if (isPlayingThis) R.string.action_pause else R.string.action_play),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BookGridCard(
  book: DocumentSession,
  speed: Float,
  isPlayingThis: Boolean,
  onOpen: () -> Unit,
  onToggleFinished: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Card(
    onClick = onOpen,
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("bookshelf_item_${book.id}"),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(modifier = Modifier.fillMaxWidth()) {
        BookCoverArt(
          title = book.title,
          coverPath = book.coverPath,
          sourceBadge = book.sourceType.label,
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.78f),
        )
        if (book.isFinished) {
          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = CircleShape,
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = stringResource(R.string.bookshelf_finished_badge),
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier
                .padding(3.dp)
                .size(14.dp),
            )
          }
        }
        Box(modifier = Modifier.align(Alignment.TopEnd)) {
          IconButton(onClick = { menuExpanded = true }) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = null,
              tint = Color.White,
            )
          }
          BookItemDropdownMenu(
            expanded = menuExpanded,
            isFinished = book.isFinished,
            onDismiss = { menuExpanded = false },
            onToggleFinished = {
              menuExpanded = false
              onToggleFinished()
            },
            onRename = {
              menuExpanded = false
              onRename()
            },
            onDelete = {
              menuExpanded = false
              onDelete()
            },
          )
        }
      }

      Text(
        text = book.title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (book.author.isNotBlank()) {
        Text(
          text = book.author,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      LinearProgressIndicator(
        progress = { book.progressFraction },
        modifier = Modifier
          .fillMaxWidth()
          .height(4.dp)
          .clip(CircleShape),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = if (isPlayingThis) "● ${(book.progressFraction * 100).roundToInt()}%" else "${(book.progressFraction * 100).roundToInt()}%",
          style = MaterialTheme.typography.labelSmall,
          color = if (isPlayingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = formatRemainingTimeLabel(book, speed),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun BookListRowCard(
  book: DocumentSession,
  speed: Float,
  isPlayingThis: Boolean,
  onOpen: () -> Unit,
  onTogglePlay: () -> Unit,
  onToggleFinished: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .testTag("bookshelf_item_${book.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BookCoverArt(
        title = book.title,
        coverPath = book.coverPath,
        sourceBadge = book.sourceType.label,
        modifier = Modifier
          .width(52.dp)
          .height(72.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = book.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val sub = buildString {
          if (book.author.isNotBlank()) append(book.author)
          if (book.chapters.isNotEmpty()) {
            if (isNotEmpty()) append(" · ")
            append("${book.chapters.size} ch.")
          }
          if (isNotEmpty()) append(" · ")
          append(formatRemainingTimeLabel(book, speed))
        }
        Text(
          text = sub,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
          progress = { book.progressFraction },
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape),
        )
      }
      IconButton(onClick = onTogglePlay) {
        Icon(
          imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription = stringResource(if (isPlayingThis) R.string.action_pause else R.string.action_play),
          tint = MaterialTheme.colorScheme.primary,
        )
      }
      Box {
        IconButton(onClick = { menuExpanded = true }) {
          Icon(Icons.Rounded.MoreVert, contentDescription = null)
        }
        BookItemDropdownMenu(
          expanded = menuExpanded,
          isFinished = book.isFinished,
          onDismiss = { menuExpanded = false },
          onToggleFinished = {
            menuExpanded = false
            onToggleFinished()
          },
          onRename = {
            menuExpanded = false
            onRename()
          },
          onDelete = {
            menuExpanded = false
            onDelete()
          },
        )
      }
    }
  }
}

@Composable
private fun BookItemDropdownMenu(
  expanded: Boolean,
  isFinished: Boolean,
  onDismiss: () -> Unit,
  onToggleFinished: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    DropdownMenuItem(
      text = {
        Text(
          stringResource(
            if (isFinished) R.string.bookshelf_mark_unread else R.string.bookshelf_mark_finished,
          ),
        )
      },
      leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
      onClick = onToggleFinished,
    )
    DropdownMenuItem(
      text = { Text(stringResource(R.string.action_rename)) },
      leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
      onClick = onRename,
    )
    DropdownMenuItem(
      text = { Text(stringResource(R.string.action_delete)) },
      leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
      onClick = onDelete,
    )
  }
}

@Composable
fun BookCoverArt(
  title: String,
  coverPath: String?,
  sourceBadge: String,
  modifier: Modifier = Modifier,
) {
  val palette = listOf(
    Color(0xFF1F4E5F),
    Color(0xFF3E4C5E),
    Color(0xFF5A3E4C),
    Color(0xFF2D5A4B),
    Color(0xFF4D426D),
    Color(0xFF6B4E37),
  )
  val bgColor = palette[abs(title.hashCode()) % palette.size]
  val initial = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "N"

  Box(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(bgColor),
  ) {
    val file = coverPath?.let(::File)?.takeIf { it.isFile }
    if (file != null) {
      AsyncImage(
        model = file,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Text(
        text = initial,
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
        color = Color.White.copy(alpha = 0.86f),
        modifier = Modifier.align(Alignment.Center),
      )
    }
    Surface(
      color = Color.Black.copy(alpha = 0.55f),
      shape = RoundedCornerShape(6.dp),
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(6.dp),
    ) {
      Text(
        text = sourceBadge,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
      )
    }
  }
}

@Composable
private fun BookshelfEmptyState(
  hasStudioDraft: Boolean,
  skipNonContentEpub: Boolean,
  onToggleSkipNonContent: (Boolean) -> Unit,
  onImportClick: () -> Unit,
  onOpenStudioDraft: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(32.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
      shape = CircleShape,
      modifier = Modifier.size(72.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.MenuBook,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(34.dp),
        )
      }
    }
    Spacer(Modifier.height(16.dp))
    Text(
      text = stringResource(R.string.bookshelf_empty_title),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.bookshelf_empty_body),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(20.dp))
    Button(
      onClick = onImportClick,
      modifier = Modifier.testTag("bookshelf_empty_import_button"),
    ) {
      Icon(Icons.Rounded.Add, contentDescription = null)
      Spacer(Modifier.width(6.dp))
      Text(stringResource(R.string.bookshelf_import_cta))
    }
    if (hasStudioDraft) {
      Spacer(Modifier.height(10.dp))
      OutlinedButton(
        onClick = onOpenStudioDraft,
        modifier = Modifier.testTag("bookshelf_read_studio_button"),
      ) {
        Text(stringResource(R.string.bookshelf_read_from_studio))
      }
    }
    Spacer(Modifier.height(14.dp))
    FilterChip(
      selected = skipNonContentEpub,
      onClick = { onToggleSkipNonContent(!skipNonContentEpub) },
      leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
      label = { Text(stringResource(R.string.bookshelf_skip_epub_chip)) },
    )
  }
}

@Composable
internal fun formatRemainingTimeLabel(book: DocumentSession, speed: Float): String {
  if (book.isFinished) return stringResource(R.string.bookshelf_finished_badge)
  val remainingMs = ReadingTimeEstimator.estimateRemainingMs(
    chunks = book.chunks,
    fromChunkIndex = book.clampedChunkIndex,
    speed = speed,
  )
  val totalMinutes = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
  val timePart = if (totalMinutes >= 60) {
    stringResource(R.string.bookshelf_remaining_hours_min, totalMinutes / 60, totalMinutes % 60)
  } else {
    stringResource(R.string.bookshelf_remaining_short_min, totalMinutes)
  }
  return stringResource(R.string.bookshelf_remaining_time, timePart)
}
