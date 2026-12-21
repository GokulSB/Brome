package com.ripple.chat.ui.chat

import com.ripple.chat.ui.components.BromeHeaderContainer
import com.ripple.chat.ui.components.BromeBodyContainer
import com.ripple.chat.ui.components.BromeHeaderIconButton
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ripple.chat.R
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.ReminderAlarmManager
import com.ripple.chat.theme.*
import com.ripple.chat.ui.components.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(
    archivedThreads: List<ChatThread>,
    onUnarchiveThread: (Long) -> Unit,
    onNavigateToChat: (String, String?, String?, String?, String?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    chatsViewModel: ChatsViewModel = viewModel()
) {
    val context = LocalContext.current
    val isSelectionMode by chatsViewModel.isSelectionMode.collectAsState()
    val selectedThreadIds by chatsViewModel.selectedThreadIds.collectAsState()

    var showReminderDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    var undoAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val showUndo: (String, () -> Unit) -> Unit = { msg, undo ->
        snackbarMessage = msg
        undoAction = undo
    }

    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            delay(4000)
            snackbarMessage = null
            undoAction = null
        }
    }

    BackHandler(enabled = isSelectionMode) {
        chatsViewModel.clearSelection()
    }

    val appearance = com.ripple.chat.theme.LocalBromeAppearance.current
    Box(modifier = modifier.fillMaxSize()) {
        com.ripple.chat.theme.BromeBackground(
            design = appearance.backgroundDesign,
            seed = appearance.backgroundSeed,
            washLevel = appearance.gradientWashLevel
        )
        Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Header Row
            if (isSelectionMode) {
                val allSelected = archivedThreads.isNotEmpty() && selectedThreadIds.size >= archivedThreads.size && archivedThreads.all { it.threadId in selectedThreadIds }
                TideSelectionTopBar(
                    selectedCount = selectedThreadIds.size,
                    isAllSelected = allSelected,
                    onCloseClick = {
                        chatsViewModel.clearSelection()
                    },
                    onSelectAllClick = {
                        if (allSelected) {
                            chatsViewModel.clearSelection()
                        } else {
                            chatsViewModel.selectAll(archivedThreads.map { it.threadId })
                        }
                    }
                )
            } else {
                ExpressiveScreenHeader(
                    eyebrow = "ARCHIVED THREADS",
                    title = stringResource(R.string.archive_title),
                    subtitle = stringResource(R.string.archive_subtitle),
                    onBack = onBack
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (archivedThreads.isEmpty()) {
                // Empty State
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .expressiveIconSpin(durationMs = 20000)
                                .clip(Cookie8Shape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Archive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(40.dp)
                                    .expressiveIconPulse()
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.archive_empty),
                            fontFamily = BricolageFontFamily,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                val archiveListState = androidx.compose.foundation.lazy.rememberLazyListState()
                LazyColumn(
                    state = archiveListState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    itemsIndexed(archivedThreads, key = { _, thread -> thread.threadId }) { index, thread ->
                        val isSelected = selectedThreadIds.contains(thread.threadId)
                        val rowShape = expressiveGroupedShape(index, archivedThreads.size, outerRadius = appearance.cornerRadius.coerceIn(14f, 32f).dp, innerRadius = 8.dp)

                        val rowItem: @Composable () -> Unit = {
                            TideMessageRow(
                                thread = thread,
                                index = index,
                                searchQuery = "",
                                isSelected = isSelected,
                                isStarred = false,
                                itemShape = rowShape,
                                modifier = Modifier.expressiveListScrollTransform(
                                    listState = archiveListState,
                                    itemKey = thread.threadId,
                                    style = appearance.listScrollAnimation
                                ),
                                onClick = {
                                    if (isSelectionMode) {
                                        chatsViewModel.toggleSelection(thread.threadId)
                                    } else {
                                        onNavigateToChat(thread.threadId.toString(), thread.address, thread.category.name, thread.contactName, thread.contactPhotoUri)
                                    }
                                },
                                onLongClick = {
                                    if (!isSelectionMode) {
                                        chatsViewModel.setSelectionMode(true)
                                        chatsViewModel.toggleSelection(thread.threadId)
                                    } else {
                                        chatsViewModel.toggleSelection(thread.threadId)
                                    }
                                }
                            )
                        }

                        Box(
                            modifier = expressiveItemMotion(appearance.listScrollAnimation)
                        ) {
                            rowItem()
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Long-press a conversation to move it back to your inbox",
                                    fontSize = 12.sp,
                                    fontFamily = FigtreeFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // FLOATING SELECTION ACTION BAR (PART 1)
        AnimatedVisibility(
            visible = isSelectionMode && selectedThreadIds.isNotEmpty(),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val allSelected = archivedThreads.isNotEmpty() && selectedThreadIds.size >= archivedThreads.size && archivedThreads.all { it.threadId in selectedThreadIds }
            val selectedList = archivedThreads.filter { it.threadId in selectedThreadIds }
            val hasUnreadSelected = selectedList.any { !it.read }

            fun executeDelete(ids: Set<Long>) {
                val count = ids.size
                chatsViewModel.deleteThreads(ids)
                val msg = if (count == 1) "Moved 1 conversation to Trash" else "Moved $count conversations to Trash"
                showUndo(msg) {
                    chatsViewModel.restoreThreads(ids)
                }
                chatsViewModel.clearSelection()
            }

            TideSelectionActionBar(
                selectedCount = selectedThreadIds.size,
                isAllSelected = allSelected,
                onSelectAllToggle = {
                    if (allSelected) {
                        chatsViewModel.clearSelection()
                    } else {
                        chatsViewModel.selectAll(archivedThreads.map { it.threadId })
                    }
                },
                allStarred = false,
                isArchiveScreen = true,
                hasUnreadSelected = hasUnreadSelected,
                onMarkReadClick = {
                    val count = selectedThreadIds.size
                    val idsToProcess = selectedThreadIds.toList()
                    chatsViewModel.markAllAsRead(idsToProcess)
                    val msg = if (count == 1) "Marked 1 conversation as read" else "Marked $count conversations as read"
                    showUndo(msg) {
                        chatsViewModel.markAllAsUnread(idsToProcess)
                    }
                    chatsViewModel.clearSelection()
                },
                onMarkUnreadClick = {
                    val count = selectedThreadIds.size
                    val idsToProcess = selectedThreadIds.toList()
                    chatsViewModel.markAllAsUnread(idsToProcess)
                    val msg = if (count == 1) "Marked 1 conversation as unread" else "Marked $count conversations as unread"
                    showUndo(msg) {
                        chatsViewModel.markAllAsRead(idsToProcess)
                    }
                    chatsViewModel.clearSelection()
                },
                onStarClick = {
                    val count = selectedThreadIds.size
                    val idsToProcess = selectedThreadIds
                    chatsViewModel.starThreads(idsToProcess)
                    val msg = if (count == 1) "Starred 1 conversation" else "Starred $count conversations"
                    showUndo(msg) {
                        chatsViewModel.unstarThreads(idsToProcess)
                    }
                    chatsViewModel.clearSelection()
                },
                onArchiveClick = {
                    val count = selectedThreadIds.size
                    val idsToUnarchive = selectedThreadIds
                    chatsViewModel.unarchiveThreads(idsToUnarchive)
                    val msg = if (count == 1) "Moved 1 conversation to Inbox" else "Moved $count conversations to Inbox"
                    showUndo(msg) {
                        chatsViewModel.archiveThreads(idsToUnarchive)
                    }
                    chatsViewModel.clearSelection()
                },
                onDeleteClick = {
                    val idsToDelete = selectedThreadIds.toSet()
                    if (idsToDelete.size > 20) {
                        showDeleteConfirmDialog = true
                    } else {
                        executeDelete(idsToDelete)
                    }
                },
                onOverflowClick = {
                    showReminderDialog = true
                }
            )
        }

        // UNDO SNACKBAR
        AnimatedVisibility(
            visible = snackbarMessage != null && !isSelectionMode,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(95f)
                .navigationBarsPadding()
                .padding(bottom = 132.dp)
                .semantics { this.liveRegion = LiveRegionMode.Polite }
        ) {
            snackbarMessage?.let { msg ->
                TideUndoSnackbar(
                    message = msg,
                    onUndo = {
                        undoAction?.invoke()
                        snackbarMessage = null
                        undoAction = null
                    }
                )
            }
        }
        }
    }

    if (showDeleteConfirmDialog && selectedThreadIds.isNotEmpty()) {
        val idsToDelete = selectedThreadIds.toSet()
        DeleteConfirmationDialog(
            count = idsToDelete.size,
            onDismiss = { showDeleteConfirmDialog = false },
            onConfirm = {
                showDeleteConfirmDialog = false
                val count = idsToDelete.size
                chatsViewModel.deleteThreads(idsToDelete)
                val msg = if (count == 1) "Moved 1 conversation to Trash" else "Moved $count conversations to Trash"
                showUndo(msg) {
                    chatsViewModel.restoreThreads(idsToDelete)
                }
                chatsViewModel.clearSelection()
            }
        )
    }

    if (showReminderDialog && selectedThreadIds.isNotEmpty()) {
        val idsToRemind = selectedThreadIds.toList()
        ReminderOptionDialog(
            onDismiss = { showReminderDialog = false },
            onSelectMinutes = { mins ->
                val alarmManager = ReminderAlarmManager(context)
                alarmManager.setRepeatingSnooze(idsToRemind, mins)
                com.ripple.chat.ui.components.BromeToast.show(context, "Reminder set for $mins mins")
                chatsViewModel.clearSelection()
                showReminderDialog = false
            }
        )
    }
}
