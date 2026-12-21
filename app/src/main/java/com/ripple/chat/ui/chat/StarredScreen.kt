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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.ripple.chat.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.ReminderAlarmManager
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.theme.*
import com.ripple.chat.ui.components.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredScreen(
    starredThreads: List<ChatThread>,
    onUnstarThread: (Long) -> Unit,
    onNavigateToChat: (String, String?, String?, String?, String?) -> Unit,
    onNavigateToProfile: (String?) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onRowSwipeActiveChange: (Boolean) -> Unit = {},
    onShowUndo: ((String, () -> Unit) -> Unit)? = null,
    chatsViewModel: ChatsViewModel = viewModel()
) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    var selectedFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchVisible by remember { mutableStateOf(false) }

    val isSelectionMode by chatsViewModel.isSelectionMode.collectAsState()
    val selectedThreadIds by chatsViewModel.selectedThreadIds.collectAsState()

    var showReminderDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var revealedActionsThreadId by remember { mutableStateOf<Long?>(null) }
    val starredListState = rememberLazyListState()
    val appearanceNow = LocalBromeAppearance.current

    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    var undoAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val showUndo: (String, () -> Unit) -> Unit = { msg, undo ->
        if (onShowUndo != null) {
            onShowUndo(msg, undo)
        } else {
            snackbarMessage = msg
            undoAction = undo
        }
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

    val filteredList = remember(starredThreads, selectedFilter, searchQuery) {
        val catList = when (selectedFilter) {
            "Chats" -> starredThreads.filter { it.category == SmsCategory.PERSONAL }
            "Money" -> starredThreads.filter { it.category == SmsCategory.FINANCE }
            "Tickets" -> starredThreads.filter { it.category == SmsCategory.TICKETS }
            else -> starredThreads
        }
        if (searchQuery.isBlank()) catList else {
            catList.filter {
                it.contactName?.contains(searchQuery, ignoreCase = true) == true ||
                it.address.contains(searchQuery, ignoreCase = true) ||
                it.body.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Header Row
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (isSelectionMode) {
                    val allSelected = filteredList.isNotEmpty() && selectedThreadIds.size >= filteredList.size && filteredList.all { it.threadId in selectedThreadIds }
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
                                chatsViewModel.selectAll(filteredList.map { it.threadId })
                            }
                        }
                    )
                } else {
                    ExpressiveScreenHeader(
                        eyebrow = "SAVED THREADS",
                        title = stringResource(R.string.starred_title),
                        subtitle = stringResource(R.string.starred_subtitle, starredThreads.size),
                        onBack = onBack,
                        actions = {
                            BromeHeaderIconButton(
                                onClick = {
                                    if (isSearchVisible && searchQuery.isNotEmpty()) searchQuery = ""
                                    isSearchVisible = !isSearchVisible
                                },
                                icon = if (isSearchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search)
                            )
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = isSearchVisible && !isSelectionMode,
                enter = expandVertically(animationSpec = ExpressiveMotion.defaultSpatial()) + fadeIn(),
                exit = shrinkVertically(animationSpec = ExpressiveMotion.defaultSpatial()) + fadeOut()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search starred...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    fontFamily = FigtreeFontFamily,
                                    fontSize = 14.sp
                                )
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = FigtreeFontFamily,
                                    fontSize = 14.sp
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp).clickable { searchQuery = "" }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Filter Chips Row
            if (!isSelectionMode) {
                val inactiveBadgeBg = if (dark) ChipMutedBgDark else MaterialTheme.colorScheme.surfaceContainerHighest
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf(
                        "All" to starredThreads.size,
                        "Chats" to starredThreads.count { it.category == SmsCategory.PERSONAL },
                        "Money" to starredThreads.count { it.category == SmsCategory.FINANCE },
                        "Tickets" to starredThreads.count { it.category == SmsCategory.TICKETS }
                    )

                    items(filters) { (filter, count) ->
                        val isSelected = selectedFilter == filter
                        Surface(
                            onClick = { selectedFilter = filter },
                            shape = CircleShape,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.height(40.dp).pressScale()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = filter,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FigtreeFontFamily,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary
                                )
                                if (count > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else inactiveBadgeBg,
                                        modifier = Modifier.height(22.dp).defaultMinSize(minWidth = 22.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = count.toString(),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FigtreeFontFamily,
                                                color = if (isSelected) {
                                                    if (dark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                                } else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            if (filteredList.isEmpty()) {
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
                                .expressiveIconSpin(durationMs = 18000)
                                .clip(Cookie8Shape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(40.dp)
                                    .expressiveIconPulse()
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.starred_empty),
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap the star icon on any message to keep it close.",
                            fontFamily = FigtreeFontFamily,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = starredListState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    itemsIndexed(filteredList, key = { _, thread -> thread.threadId }) { index, thread ->
                        val isSelected = selectedThreadIds.contains(thread.threadId)
                        val isActionsRevealed = revealedActionsThreadId == thread.threadId
                        val rowShape = expressiveGroupedShape(index, filteredList.size, outerRadius = appearanceNow.cornerRadius.coerceIn(14f, 32f).dp, innerRadius = 8.dp)

                        val rowItem: @Composable () -> Unit = {
                            TideMessageRow(
                                thread = thread,
                                index = index,
                                searchQuery = searchQuery,
                                isSelected = isSelected,
                                isStarred = true,
                                itemShape = rowShape,
                                isActionsRevealed = isActionsRevealed,
                                onToggleRevealActions = { show ->
                                    revealedActionsThreadId = if (show) thread.threadId else null
                                },
                                onAvatarClick = {
                                    revealedActionsThreadId = null
                                    onNavigateToProfile(thread.address)
                                },
                                onAvatarLongClick = {
                                    revealedActionsThreadId = null
                                    if (!isSelectionMode) {
                                        chatsViewModel.setSelectionMode(true)
                                    }
                                    chatsViewModel.toggleSelection(thread.threadId)
                                },
                                onQuickArchive = {
                                    chatsViewModel.archiveThreads(setOf(thread.threadId))
                                    showUndo("Archived conversation") {
                                        chatsViewModel.unarchiveThreads(setOf(thread.threadId))
                                    }
                                },
                                onQuickStar = {
                                    onUnstarThread(thread.threadId)
                                    showUndo("Removed from Starred") {
                                        chatsViewModel.starThreads(setOf(thread.threadId))
                                    }
                                },
                                onQuickDelete = {
                                    chatsViewModel.deleteThread(thread.threadId)
                                    showUndo("Moved conversation to Trash") {
                                        chatsViewModel.restoreThreads(setOf(thread.threadId))
                                    }
                                },
                                modifier = Modifier.expressiveListScrollTransform(
                                    listState = starredListState,
                                    itemKey = thread.threadId,
                                    style = appearanceNow.listScrollAnimation
                                ),
                                onClick = {
                                    if (isSelectionMode) {
                                        chatsViewModel.toggleSelection(thread.threadId)
                                    } else {
                                        revealedActionsThreadId = null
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
                            modifier = expressiveItemMotion(appearanceNow.listScrollAnimation)
                        ) {
                            rowItem()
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
            val allSelected = filteredList.isNotEmpty() && selectedThreadIds.size >= filteredList.size && filteredList.all { it.threadId in selectedThreadIds }
            val selectedList = filteredList.filter { it.threadId in selectedThreadIds }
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
                        chatsViewModel.selectAll(filteredList.map { it.threadId })
                    }
                },
                allStarred = true,
                isStarredScreen = true,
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
                    val idsToUnstar = selectedThreadIds
                    chatsViewModel.unstarThreads(idsToUnstar)
                    val msg = if (count == 1) "Removed 1 conversation from Starred" else "Removed $count conversations from Starred"
                    showUndo(msg) {
                        chatsViewModel.starThreads(idsToUnstar)
                    }
                    chatsViewModel.clearSelection()
                },
                onArchiveClick = {
                    val count = selectedThreadIds.size
                    val idsToArchive = selectedThreadIds
                    chatsViewModel.archiveThreads(idsToArchive)
                    val msg = if (count == 1) "Moved to Archive" else "Archived $count conversations"
                    showUndo(msg) {
                        chatsViewModel.unarchiveThreads(idsToArchive)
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

        // UNDO SNACKBAR (Standalone fallback above bottom nav)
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
