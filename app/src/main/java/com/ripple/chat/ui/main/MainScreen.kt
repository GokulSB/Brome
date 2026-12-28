package com.ripple.chat.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ripple.chat.theme.BromeBackground
import com.ripple.chat.theme.BromeTheme
import com.ripple.chat.theme.ExpressiveMotion
import com.ripple.chat.ui.chat.ChatsScreen
import com.ripple.chat.ui.chat.ChatsViewModel
import com.ripple.chat.ui.chat.StarredScreen
import com.ripple.chat.ui.components.LocalLiquidGlassBackdrop
import com.ripple.chat.ui.components.TideFloatingNavAndFab
import com.ripple.chat.ui.components.TideUndoSnackbar
import com.ripple.chat.ui.components.recordLiquidGlassBackdrop
import com.ripple.chat.ui.components.rememberLiquidGlassBackdropState
import com.ripple.chat.ui.contacts.ContactsScreen
import com.ripple.chat.ui.finance.FinanceLedgerScreen
import com.ripple.chat.ui.finance.FinanceLedgerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    onNavigateToChat: (String, String?, String?, String?, String?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToProfile: (String?) -> Unit,
    onNavigateToThemes: () -> Unit,
    onNavigateToTrash: () -> Unit,
    onNavigateToFinanceLedger: () -> Unit,
    onNavigateToNewMessage: () -> Unit,
    onNavigateToArchive: () -> Unit = {},
    initialTab: Int = 0,
    chatsViewModel: ChatsViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 3), pageCount = { 4 })

    LaunchedEffect(initialTab) {
        val target = initialTab.coerceIn(0, 3)
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }

    val threads by chatsViewModel.threads.collectAsState()
    val starredThreadIds by chatsViewModel.starredThreadIds.collectAsState()
    val archivedThreadIds by chatsViewModel.archivedThreadIds.collectAsState()
    val isSelectionMode by chatsViewModel.isSelectionMode.collectAsState()

    var isRowSwiping by remember { mutableStateOf(false) }
    var isSubViewOpen by remember { mutableStateOf(false) }

    var globalSnackbarMessage by remember { mutableStateOf<String?>(null) }
    var globalUndoAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var snackbarNonce by remember { mutableIntStateOf(0) }

    val showGlobalUndo: (String, () -> Unit) -> Unit = { msg, undo ->
        globalSnackbarMessage = msg
        globalUndoAction = undo
        snackbarNonce++
    }

    LaunchedEffect(snackbarNonce) {
        if (globalSnackbarMessage != null) {
            delay(4500)
            globalSnackbarMessage = null
            globalUndoAction = null
        }
    }

    val financeViewModel: FinanceLedgerViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FinanceLedgerViewModel(context.applicationContext) as T
            }
        }
    )

    val themeConfig = com.ripple.chat.theme.LocalThemeConfig.current
    val appearance = com.ripple.chat.theme.LocalBromeAppearance.current
    val currentThemeMode = themeConfig?.themeMode ?: com.ripple.chat.data.ThemeMode.SYSTEM
    val darkTheme = when (currentThemeMode) {
        com.ripple.chat.data.ThemeMode.LIGHT,
        com.ripple.chat.data.ThemeMode.PURE_WHITE -> false
        com.ripple.chat.data.ThemeMode.DARK,
        com.ripple.chat.data.ThemeMode.AMOLED -> true
        com.ripple.chat.data.ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val dynamicColorEnabled = themeConfig?.useDynamicColor ?: false
    val seedColor = themeConfig?.customSeedColor ?: com.ripple.chat.data.ThemeSettings.DEFAULT_COLOR

    val starredThreads = remember(threads, starredThreadIds) {
        threads.filter { it.threadId in starredThreadIds }
    }

    val inboxThreads = remember(threads, archivedThreadIds) {
        threads.filter { it.threadId !in archivedThreadIds }
    }

    BromeTheme(
        dynamicColorEnabled = dynamicColorEnabled,
        darkTheme = darkTheme,
        themeMode = currentThemeMode,
        seedColor = seedColor,
        appearance = appearance
    ) {
        val backdropState = rememberLiquidGlassBackdropState()
        LaunchedEffect(pagerState.currentPage, pagerState.currentPageOffsetFraction, appearance.liquidGlassEnabled) {
            if (appearance.liquidGlassEnabled) {
                backdropState.bump()
            }
        }
        CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides backdropState
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .recordLiquidGlassBackdrop(backdropState, enabled = appearance.liquidGlassEnabled)
                ) {
            BromeBackground(
                design = appearance.backgroundDesign,
                seed = appearance.backgroundSeed,
                washLevel = appearance.gradientWashLevel
            )

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isSelectionMode && !isRowSwiping && !isSubViewOpen,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> ChatsScreen(
                        inboxThreads = inboxThreads,
                        onNavigateToChat = onNavigateToChat,
                        onNavigateToSettings = onNavigateToSettings,
                        onNavigateToProfile = onNavigateToProfile,
                        onNavigateToThemes = onNavigateToThemes,
                        onNavigateToTrash = onNavigateToTrash,
                        onNavigateToFinanceLedger = {
                            scope.launch {
                                pagerState.animateScrollToPage(2, animationSpec = ExpressiveMotion.defaultSpatial())
                            }
                        },
                        onNavigateToNewMessage = onNavigateToNewMessage,
                        onNavigateToArchive = onNavigateToArchive,
                        onNavigateToContacts = {
                            scope.launch {
                                pagerState.animateScrollToPage(1, animationSpec = ExpressiveMotion.defaultSpatial())
                            }
                        },
                        onRowSwipeActiveChange = { isRowSwiping = it },
                        onSubViewOpenChange = { isSubViewOpen = it },
                        onShowUndo = showGlobalUndo,
                        chatsViewModel = chatsViewModel
                    )
                    1 -> ContactsScreen(
                        onNavigateToChat = { chatId, address, name, photo ->
                            onNavigateToChat(chatId, address, "PERSONAL", name, photo)
                        }
                    )
                    2 -> FinanceLedgerScreen(
                        viewModel = financeViewModel,
                        onBack = {
                            scope.launch {
                                pagerState.animateScrollToPage(0, animationSpec = ExpressiveMotion.defaultSpatial())
                            }
                        },
                        showBack = false
                    )
                    3 -> StarredScreen(
                        starredThreads = starredThreads,
                        onUnstarThread = { threadId ->
                            chatsViewModel.unstarThreads(setOf(threadId))
                        },
                        onNavigateToChat = onNavigateToChat,
                        onNavigateToProfile = onNavigateToProfile,
                        onBack = {
                            scope.launch {
                                pagerState.animateScrollToPage(0, animationSpec = ExpressiveMotion.defaultSpatial())
                            }
                        },
                        onRowSwipeActiveChange = { isRowSwiping = it },
                        onShowUndo = showGlobalUndo,
                        chatsViewModel = chatsViewModel
                    )
                }
            }
            }

            // Tide Nav Pill and Compose FAB (visible on all 4 main tabs including Finance!)
            AnimatedVisibility(
                visible = !isSelectionMode && !isSubViewOpen,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val totalUnread = remember(inboxThreads) {
                    inboxThreads.filter { !it.read && it.category != com.ripple.chat.data.SmsCategory.SPAM }
                        .sumOf { if (it.unreadCount > 0) it.unreadCount else 1 }
                }
                TideFloatingNavAndFab(
                    selectedIndex = pagerState.currentPage,
                    unreadCount = totalUnread,
                    onTabSelected = { index ->
                        when (index) {
                            in 0..3 -> scope.launch {
                                pagerState.animateScrollToPage(index, animationSpec = ExpressiveMotion.defaultSpatial())
                            }
                            4 -> onNavigateToSettings()
                        }
                    },
                    onComposeClick = onNavigateToNewMessage
                )
            }

            // Elevated Global Undo Snackbar (renders above nav bar & never blocked by nav scrim)
            val navBarEffective = when (appearance.navPillHeight) {
                com.ripple.chat.data.NavPillHeight.COMPACT -> 60
                com.ripple.chat.data.NavPillHeight.LARGE -> 80
                else -> 72
            }
            val fabEffective = when (appearance.fabSize) {
                com.ripple.chat.data.FabSize.SMALL -> 60
                com.ripple.chat.data.FabSize.LARGE -> 80
                else -> 72
            }
            val undoBottomPad = (maxOf(navBarEffective, fabEffective) + 52).dp

            AnimatedVisibility(
                visible = globalSnackbarMessage != null && !isSelectionMode && !isSubViewOpen,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(95f)
                    .navigationBarsPadding()
                    .padding(bottom = undoBottomPad)
                    .semantics { this.liveRegion = LiveRegionMode.Polite }
            ) {
                globalSnackbarMessage?.let { msg ->
                    TideUndoSnackbar(
                        message = msg,
                        onUndo = {
                            globalUndoAction?.invoke()
                            globalSnackbarMessage = null
                            globalUndoAction = null
                        }
                    )
                }
            }
            }
        }
    }
}
