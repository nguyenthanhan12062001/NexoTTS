package com.nexo.tts.feature.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.tts.core.model.DocumentChapter
import com.nexo.tts.core.model.DocumentSession
import com.nexo.tts.core.model.SentenceHighlightRange
import com.nexo.tts.core.model.SentenceTimingEstimator
import com.nexo.tts.core.model.SleepTimerState
import com.nexo.tts.core.model.SpeechPreset
import com.nexo.tts.core.model.SpeechPresetDefaults
import com.nexo.tts.core.model.VoiceProfile
import com.nexo.tts.core.ui.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DocumentReaderScreen(
  state: ReaderUiState,
  onNavigateBack: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onStartFromChunk: (Int) -> Unit,
  onJumpToChunk: (Int) -> Unit,
  onNextChunk: () -> Unit,
  onPreviousChunk: () -> Unit,
  onToggleBookmark: (Int) -> Unit,
  onToggleFullTextMode: (Boolean) -> Unit,
  onToggleSentenceHighlight: (Boolean) -> Unit,
  onUpdateBookVoiceAndPreset: (documentId: String, voiceId: String?, presetId: String?) -> Unit,
  onSetSleepTimerMinutes: (Int) -> Unit,
  onSetSleepTimerEndOfChunk: () -> Unit,
  onCancelSleepTimer: () -> Unit,
  onPreSynthChapter: (DocumentSession, DocumentChapter, String) -> Unit,
  onExportAudiobook: (DocumentSession, String) -> Unit,
  onSendChunkToStudio: (String) -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onShowMessage: (String) -> Unit,
  onClearSnackbar: () -> Unit,
) {
  val session = state.activeDocument
  val snackbarHostState = remember { SnackbarHostState() }
  val clipboardManager = LocalClipboardManager.current
  val coroutineScope = rememberCoroutineScope()

  var showTocSheet by remember { mutableStateOf(false) }
  var showVoicePresetSheet by remember { mutableStateOf(false) }
  var showSleepDialog by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var chunkContextIndex by remember { mutableStateOf<Int?>(null) }

  LaunchedEffect(state.snackbarMessage) {
    val msg = state.snackbarMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
    onClearSnackbar()
  }

  if (session == null) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(stringResource(R.string.title_read)) },
          navigationIcon = {
            IconButton(onClick = onNavigateBack) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
          },
        )
      },
    ) { padding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding),
        contentAlignment = Alignment.Center,
      ) {
        Text(stringResource(R.string.bookshelf_empty_title))
      }
    }
    return
  }

  val isThisBookActive = state.playback.activeDocumentId == session.id
  val activeChunkIndex = if (isThisBookActive && state.playback.isSessionActive) {
    state.playback.activeChunkIndex.coerceIn(0, session.chunks.lastIndex.coerceAtLeast(0))
  } else {
    session.clampedChunkIndex
  }
  val isReadingThis = isThisBookActive && state.playback.isReading
  val isBufferingThis = isThisBookActive && state.playback.isBufferingChunk
  val currentChapter = session.chapterForChunk(activeChunkIndex)
  val effectiveSpeed = if (isThisBookActive && state.playback.effectiveSpeed > 0f) {
    state.playback.effectiveSpeed
  } else {
    state.defaultSpeed
  }

  // Compute live sentence highlight span for active chunk (D4-D).
  val activeSentenceRange: SentenceHighlightRange? = remember(
    session.id,
    activeChunkIndex,
    state.sentenceHighlightEnabled,
    isReadingThis,
    state.audioPlayback.durationMs,
    state.audioPlayback.positionMs,
  ) {
    if (!state.sentenceHighlightEnabled || !isReadingThis) return@remember null
    val chunkText = session.chunks.getOrNull(activeChunkIndex) ?: return@remember null
    val dur = state.audioPlayback.durationMs
    if (dur <= 0L) return@remember null
    val ranges = SentenceTimingEstimator.estimate(chunkText, dur)
    SentenceTimingEstimator.activeRangeAt(ranges, state.audioPlayback.positionMs)
  }

  val listState = rememberLazyListState(initialFirstVisibleItemIndex = activeChunkIndex)
  var userScrolledAway by remember { mutableStateOf(false) }

  LaunchedEffect(listState.isScrollInProgress) {
    if (listState.isScrollInProgress) {
      val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == activeChunkIndex }
      if (!visible) userScrolledAway = true
    }
  }

  val isActiveChunkVisible by remember(activeChunkIndex) {
    derivedStateOf {
      listState.layoutInfo.visibleItemsInfo.any { it.index == activeChunkIndex }
    }
  }

  LaunchedEffect(activeChunkIndex, state.fullTextMode) {
    if (state.fullTextMode && !userScrolledAway) {
      runCatching {
        listState.animateScrollToItem(index = activeChunkIndex, scrollOffset = -48)
      }
    }
  }

  val chapterStartMap = remember(session.chapters) {
    session.chapters.associateBy { it.startChunkIndex }
  }
  val copiedMsg = stringResource(R.string.reader_chunk_copied)
  val chapterQueuedTemplate = stringResource(R.string.reader_toc_chapter_queued)
  val audiobookQueuedMsg = stringResource(R.string.queue_enqueued_notice)

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("reader_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
        },
        title = {
          Column {
            Text(
              text = session.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val subtitle = buildString {
              if (currentChapter != null) {
                append(currentChapter.title)
                append(" · ")
              }
              append(formatRemainingTimeLabel(session.copy(currentChunkIndex = activeChunkIndex), effectiveSpeed))
            }
            Text(
              text = subtitle,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { showTocSheet = true },
            modifier = Modifier.testTag("reader_toc_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.FormatListBulleted,
              contentDescription = stringResource(R.string.reader_toc_title),
            )
          }
          IconButton(
            onClick = { showVoicePresetSheet = true },
            modifier = Modifier.testTag("reader_voice_preset_button"),
          ) {
            Icon(
              Icons.Rounded.RecordVoiceOver,
              contentDescription = stringResource(R.string.reader_voice_preset_title),
              tint = if (session.voiceId != null || session.speechPresetId != null) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }
          IconButton(
            onClick = { showSleepDialog = true },
            modifier = Modifier.testTag("reader_sleep_button"),
          ) {
            Icon(
              Icons.Rounded.Bedtime,
              contentDescription = stringResource(R.string.reader_sleep_timer),
              tint = if (state.playback.sleepTimer.isActive) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }
          Box {
            IconButton(onClick = { showOverflowMenu = true }) {
              Icon(Icons.Rounded.MoreVert, contentDescription = null)
            }
            DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
              DropdownMenuItem(
                text = {
                  Text(
                    stringResource(
                      if (state.fullTextMode) R.string.reader_mode_paged else R.string.reader_mode_full_text,
                    ),
                  )
                },
                leadingIcon = {
                  Icon(
                    if (state.fullTextMode) Icons.Rounded.ViewAgenda else Icons.Rounded.Article,
                    contentDescription = null,
                  )
                },
                onClick = {
                  showOverflowMenu = false
                  onToggleFullTextMode(!state.fullTextMode)
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reader_sentence_highlight_toggle)) },
                trailingIcon = {
                  if (state.sentenceHighlightEnabled) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  }
                },
                onClick = {
                  showOverflowMenu = false
                  onToggleSentenceHighlight(!state.sentenceHighlightEnabled)
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reader_export_audiobook)) },
                leadingIcon = { Icon(Icons.Rounded.QueueMusic, contentDescription = null) },
                onClick = {
                  showOverflowMenu = false
                  onRequestNotificationPermission()
                  onExportAudiobook(session, audiobookQueuedMsg)
                },
              )
            }
          }
        },
      )
    },
    bottomBar = {
      ReaderTransportBar(
        activeChunkIndex = activeChunkIndex,
        totalChunks = session.chunks.size,
        isReading = isReadingThis,
        isBuffering = isBufferingThis,
        isBookmarked = activeChunkIndex in session.bookmarks,
        sleepTimer = state.playback.sleepTimer,
        onToggleBookmark = { onToggleBookmark(activeChunkIndex) },
        onPrevious = onPreviousChunk,
        onTogglePlayPause = {
          onRequestNotificationPermission()
          onTogglePlayPause()
        },
        onNext = onNextChunk,
        onSleepClick = { showSleepDialog = true },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (state.fullTextMode) {
        LazyColumn(
          state = listState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 84.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .testTag("reader_full_text_list"),
        ) {
          if (session.bookmarks.isNotEmpty()) {
            item(key = "bookmarks_strip") {
              BookmarksQuickStrip(
                bookmarks = session.bookmarks,
                activeChunkIndex = activeChunkIndex,
                onJump = { idx ->
                  userScrolledAway = false
                  onJumpToChunk(idx)
                },
              )
            }
          }

          itemsIndexed(
            items = session.chunks,
            key = { index, _ -> "${session.id}_$index" },
          ) { index, chunkText ->
            val chapterHeader = chapterStartMap[index]
            if (chapterHeader != null) {
              ChapterDividerHeader(title = chapterHeader.title)
            }
            val isCurrent = index == activeChunkIndex
            FullTextParagraphItem(
              chunkText = chunkText,
              isActive = isCurrent,
              isBookmarked = index in session.bookmarks,
              sentenceHighlight = if (isCurrent) activeSentenceRange else null,
              onClick = {
                userScrolledAway = false
                onJumpToChunk(index)
              },
              onLongClick = { chunkContextIndex = index },
            )
          }
        }

        AnimatedVisibility(
          visible = userScrolledAway && !isActiveChunkVisible,
          enter = fadeIn() + slideInVertically { it / 2 },
          exit = fadeOut() + slideOutVertically { it / 2 },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 16.dp),
        ) {
          ExtendedFloatingActionButton(
            onClick = {
              userScrolledAway = false
              coroutineScope.launch {
                listState.animateScrollToItem(activeChunkIndex)
              }
            },
            icon = { Icon(Icons.Rounded.MyLocation, contentDescription = null) },
            text = { Text(stringResource(R.string.reader_back_to_current)) },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.testTag("reader_back_to_current_pill"),
          )
        }
      } else {
        // Paged single-chunk view
        Column(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          if (currentChapter != null) {
            ChapterDividerHeader(title = currentChapter.title)
          }
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
          ) {
            val chunkText = session.chunks.getOrElse(activeChunkIndex) { "" }
            val annotated = buildHighlightedParagraph(
              text = chunkText,
              highlight = activeSentenceRange,
              highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
              highlightTextColor = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = annotated,
              style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 18.sp,
                lineHeight = 29.sp,
              ),
              modifier = Modifier
                .padding(20.dp)
                .combinedClickable(
                  onClick = {},
                  onLongClick = { chunkContextIndex = activeChunkIndex },
                ),
            )
          }
        }
      }
    }
  }

  // Long-press chunk context sheet
  chunkContextIndex?.let { idx ->
    val text = session.chunks.getOrNull(idx).orEmpty()
    val isBookmarked = idx in session.bookmarks
    ModalBottomSheet(onDismissRequest = { chunkContextIndex = null }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 24.dp),
      ) {
        Text(
          text = text.take(90) + if (text.length > 90) "…" else "",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        HorizontalDivider()
        SheetActionRow(
          icon = Icons.Rounded.PlayArrow,
          label = stringResource(R.string.reader_chunk_menu_read_here),
          onClick = {
            chunkContextIndex = null
            userScrolledAway = false
            onRequestNotificationPermission()
            onStartFromChunk(idx)
          },
        )
        SheetActionRow(
          icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
          label = stringResource(if (isBookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add),
          onClick = {
            chunkContextIndex = null
            onToggleBookmark(idx)
          },
        )
        SheetActionRow(
          icon = Icons.Rounded.ContentCopy,
          label = stringResource(R.string.reader_chunk_menu_copy),
          onClick = {
            chunkContextIndex = null
            clipboardManager.setText(AnnotatedString(text))
            onShowMessage(copiedMsg)
          },
        )
        SheetActionRow(
          icon = Icons.Rounded.EditNote,
          label = stringResource(R.string.reader_chunk_menu_studio),
          onClick = {
            chunkContextIndex = null
            onSendChunkToStudio(text)
          },
        )
      }
    }
  }

  // TOC Bottom Sheet (D4-C + D6 Chapter Pre-synthesis)
  if (showTocSheet) {
    ModalBottomSheet(onDismissRequest = { showTocSheet = false }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 8.dp),
      ) {
        Text(
          text = stringResource(R.string.reader_toc_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(10.dp))
        if (session.chapters.isEmpty()) {
          Text(
            text = stringResource(R.string.reader_toc_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .height(360.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            items(session.chapters, key = { it.index }) { ch ->
              val isActiveCh = currentChapter?.index == ch.index
              Surface(
                color = if (isActiveCh) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                      onClick = {
                        showTocSheet = false
                        userScrolledAway = false
                        onJumpToChunk(ch.startChunkIndex)
                      },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = ch.title,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = if (isActiveCh) FontWeight.SemiBold else FontWeight.Normal,
                      color = if (isActiveCh) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${ch.chunkCount} đoạn",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(
                    onClick = {
                      onRequestNotificationPermission()
                      onPreSynthChapter(session, ch, String.format(chapterQueuedTemplate, ch.title))
                    },
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.QueueMusic,
                      contentDescription = stringResource(R.string.reader_toc_presynth_chapter),
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
        }
        Spacer(Modifier.height(16.dp))
      }
    }
  }

  // Per-book Voice & Speech Preset Sheet (D5)
  if (showVoicePresetSheet) {
    BookVoicePresetBottomSheet(
      session = session,
      voices = state.availableVoices,
      presets = state.presets,
      onDismiss = { showVoicePresetSheet = false },
      onApply = { voiceId, presetId ->
        onUpdateBookVoiceAndPreset(session.id, voiceId, presetId)
        showVoicePresetSheet = false
      },
    )
  }

  // Upgraded Sleep Timer Dialog (D3: fixed + End of current chunk + fade hint)
  if (showSleepDialog) {
    SleepTimerDialog(
      current = state.playback.sleepTimer,
      onDismiss = { showSleepDialog = false },
      onSelectMinutes = { min ->
        onSetSleepTimerMinutes(min)
        showSleepDialog = false
      },
      onSelectEndOfChunk = {
        onSetSleepTimerEndOfChunk()
        showSleepDialog = false
      },
      onCancelTimer = {
        onCancelSleepTimer()
        showSleepDialog = false
      },
    )
  }
}

@Composable
private fun ChapterDividerHeader(title: String) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 12.dp, bottom = 4.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FullTextParagraphItem(
  chunkText: String,
  isActive: Boolean,
  isBookmarked: Boolean,
  sentenceHighlight: SentenceHighlightRange?,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
) {
  val containerColor = if (isActive) {
    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
  } else {
    Color.Transparent
  }
  val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
  val highlightFg = MaterialTheme.colorScheme.onSurface

  val styledText = remember(chunkText, sentenceHighlight, highlightBg, highlightFg) {
    buildHighlightedParagraph(
      text = chunkText,
      highlight = sentenceHighlight,
      highlightBg = highlightBg,
      highlightTextColor = highlightFg,
    )
  }

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (isActive) {
        Box(
          modifier = Modifier
            .width(3.dp)
            .height(26.dp)
            .padding(top = 4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        )
      }
      Text(
        text = styledText,
        style = MaterialTheme.typography.bodyLarge.copy(
          fontSize = 17.sp,
          lineHeight = 28.sp,
        ),
        color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
        modifier = Modifier.weight(1f),
      )
      if (isBookmarked) {
        Icon(
          imageVector = Icons.Rounded.Bookmark,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier
            .padding(top = 4.dp)
            .size(16.dp),
        )
      }
    }
  }
}

internal fun buildHighlightedParagraph(
  text: String,
  highlight: SentenceHighlightRange?,
  highlightBg: Color,
  highlightTextColor: Color,
): AnnotatedString {
  if (highlight == null || text.isEmpty()) return AnnotatedString(text)
  val start = highlight.startChar.coerceIn(0, text.length)
  val end = highlight.endChar.coerceIn(start, text.length)
  if (end <= start) return AnnotatedString(text)
  return buildAnnotatedString {
    append(text)
    addStyle(
      style = SpanStyle(
        background = highlightBg,
        color = highlightTextColor,
        fontWeight = FontWeight.Medium,
      ),
      start = start,
      end = end,
    )
  }
}

@Composable
private fun BookmarksQuickStrip(
  bookmarks: List<Int>,
  activeChunkIndex: Int,
  onJump: (Int) -> Unit,
) {
  LazyRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.padding(bottom = 6.dp),
  ) {
    items(bookmarks) { idx ->
      FilterChip(
        selected = idx == activeChunkIndex,
        onClick = { onJump(idx) },
        leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(14.dp)) },
        label = { Text(stringResource(R.string.reader_bookmark_chip, idx + 1)) },
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderTransportBar(
  activeChunkIndex: Int,
  totalChunks: Int,
  isReading: Boolean,
  isBuffering: Boolean,
  isBookmarked: Boolean,
  sleepTimer: SleepTimerState,
  onToggleBookmark: () -> Unit,
  onPrevious: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onNext: () -> Unit,
  onSleepClick: () -> Unit,
) {
  val progress = if (totalChunks > 0) ((activeChunkIndex + 1).toFloat() / totalChunks).coerceIn(0f, 1f) else 0f

  Surface(
    tonalElevation = 4.dp,
    shadowElevation = 6.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(3.dp),
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${activeChunkIndex + 1} / ${totalChunks.coerceAtLeast(1)}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
          )
          if (sleepTimer.isActive) {
            val timerText = if (sleepTimer.stopAtEndOfChunk) {
              stringResource(R.string.reader_sleep_end_of_chunk)
            } else {
              "%02d:%02d".format(sleepTimer.remainingSeconds / 60, sleepTimer.remainingSeconds % 60)
            }
            Text(
              text = "⏱ $timerText",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.combinedClickable(onClick = onSleepClick),
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(onClick = onToggleBookmark) {
            Icon(
              imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
              contentDescription = stringResource(if (isBookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add),
              tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onPrevious,
            enabled = activeChunkIndex > 0,
            modifier = Modifier.testTag("reader_prev_chunk"),
          ) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.cd_previous_track))
          }
          FilledIconButton(
            onClick = onTogglePlayPause,
            modifier = Modifier
              .size(48.dp)
              .testTag("reader_play_pause"),
          ) {
            if (isBuffering) {
              CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
              )
            } else {
              Icon(
                imageVector = if (isReading) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isReading) R.string.action_pause else R.string.action_play),
              )
            }
          }
          IconButton(
            onClick = onNext,
            enabled = activeChunkIndex < totalChunks - 1,
            modifier = Modifier.testTag("reader_next_chunk"),
          ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.cd_next_track))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookVoicePresetBottomSheet(
  session: DocumentSession,
  voices: List<VoiceProfile>,
  presets: List<SpeechPreset>,
  onDismiss: () -> Unit,
  onApply: (voiceId: String?, presetId: String?) -> Unit,
) {
  var selectedVoiceId by remember(session.id) { mutableStateOf(session.voiceId) }
  var selectedPresetId by remember(session.id) { mutableStateOf(session.speechPresetId) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.reader_voice_preset_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.reader_voice_preset_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Text(
        text = stringResource(R.string.control_speaker),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
      )
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = selectedVoiceId == null,
            onClick = { selectedVoiceId = null },
            label = { Text(stringResource(R.string.reader_voice_use_default)) },
          )
        }
        items(voices, key = { it.id }) { voice ->
          FilterChip(
            selected = selectedVoiceId == voice.id,
            onClick = { selectedVoiceId = voice.id },
            label = { Text(voice.name) },
          )
        }
      }

      Text(
        text = stringResource(R.string.studio_voice_controls),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
      )
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = selectedPresetId == null,
            onClick = { selectedPresetId = null },
            label = { Text(stringResource(R.string.reader_preset_use_default)) },
          )
        }
        items(presets, key = { it.id }) { preset ->
          FilterChip(
            selected = selectedPresetId == preset.id,
            onClick = { selectedPresetId = preset.id },
            label = { Text(resolvePresetLabel(preset)) },
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onDismiss) {
          Text(stringResource(R.string.action_cancel))
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { onApply(selectedVoiceId, selectedPresetId) }) {
          Text(stringResource(R.string.action_apply))
        }
      }
    }
  }
}

@Composable
private fun SleepTimerDialog(
  current: SleepTimerState,
  onDismiss: () -> Unit,
  onSelectMinutes: (Int) -> Unit,
  onSelectEndOfChunk: () -> Unit,
  onCancelTimer: () -> Unit,
) {
  var customMinutesText by remember { mutableStateOf("") }
  val options = listOf(10, 15, 30, 45, 60)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.reader_sleep_timer)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(options) { mins ->
            FilterChip(
              selected = current.selectedMinutes == mins && !current.stopAtEndOfChunk,
              onClick = { onSelectMinutes(mins) },
              label = { Text("${mins}m") },
            )
          }
        }
        FilterChip(
          selected = current.stopAtEndOfChunk,
          onClick = onSelectEndOfChunk,
          label = { Text(stringResource(R.string.reader_sleep_end_of_chunk)) },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = customMinutesText,
          onValueChange = { customMinutesText = it.filter(Char::isDigit).take(3) },
          label = { Text(stringResource(R.string.tags_pause_custom)) },
          suffix = { Text("min") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          text = stringResource(R.string.reader_sleep_fade_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      val customMin = customMinutesText.toIntOrNull()
      if (customMin != null && customMin > 0) {
        TextButton(onClick = { onSelectMinutes(customMin) }) {
          Text(stringResource(R.string.action_apply))
        }
      } else {
        TextButton(onClick = onDismiss) {
          Text(stringResource(R.string.action_close))
        }
      }
    },
    dismissButton = {
      if (current.isActive) {
        TextButton(onClick = onCancelTimer) {
          Text(stringResource(R.string.action_cancel))
        }
      }
    },
  )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SheetActionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .combinedClickable(onClick = onClick)
      .padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text = label, style = MaterialTheme.typography.bodyLarge)
  }
}

@Composable
private fun resolvePresetLabel(preset: SpeechPreset): String = when (preset.builtInKey) {
  SpeechPresetDefaults.KEY_STORYTELLING -> stringResource(R.string.preset_storytelling)
  SpeechPresetDefaults.KEY_NEWS -> stringResource(R.string.preset_news)
  SpeechPresetDefaults.KEY_STUDY -> stringResource(R.string.preset_study)
  else -> preset.name
}
