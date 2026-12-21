package com.ripple.chat.ui.chat

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import com.ripple.chat.ai.SmartMessageAiEngine
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.ripple.chat.R
import com.ripple.chat.ui.AppStrings
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.ReminderAlarmManager
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.data.CategoryKeywordManager
import com.ripple.chat.utils.CategoryClassifier
import com.ripple.chat.theme.*
import com.ripple.chat.ui.components.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.*

enum class DashboardTab {
    ALL, MESSAGES, IMPORTANT, PROMOTIONS, FINANCE, OTP, TICKETS, REMINDERS, SUBSCRIPTIONS, SHOPPING, SPAM, OTHERS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    inboxThreads: List<ChatThread>,
    onNavigateToChat: (String, String?, String?, String?, String?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToProfile: (String?) -> Unit,
    onNavigateToThemes: () -> Unit,
    onNavigateToTrash: () -> Unit,
    onNavigateToFinanceLedger: () -> Unit,
    onNavigateToNewMessage: () -> Unit = {},
    onNavigateToArchive: () -> Unit = {},
    onNavigateToContacts: () -> Unit = {},
    onRowSwipeActiveChange: (Boolean) -> Unit = {},
    onSubViewOpenChange: (Boolean) -> Unit = {},
    onShowUndo: ((String, () -> Unit) -> Unit)? = null,
    chatsViewModel: ChatsViewModel = viewModel()
) {
    val context = LocalContext.current
    val isLoading by chatsViewModel.isLoading.collectAsState()
    val otpBannerItems by chatsViewModel.otpBannerItems.collectAsState()
    val dismissedOtpIds by chatsViewModel.dismissedOtpIds.collectAsState()

    val starredThreadIds by chatsViewModel.starredThreadIds.collectAsState()
    val draftsMap by com.ripple.chat.data.DraftsManager.draftsByThread.collectAsState()
    val scheduledVer by com.ripple.chat.data.ScheduledSmsManager.scheduledVersion.collectAsState()
    val scheduledItems = remember(scheduledVer, context) {
        com.ripple.chat.data.ScheduledSmsManager(context).getAllScheduled()
    }
    val scheduledThreadIds = remember(scheduledItems) {
        scheduledItems.map { it.threadId }.filter { it > 0L }.toSet()
    }
    val scheduledAddresses = remember(scheduledItems) {
        scheduledItems.mapNotNull { com.ripple.chat.utils.MessageParser.cleanAddress(it.address) }.toSet()
    }
    val mutedKeys by com.ripple.chat.data.ContactMuteManager.mutedKeys.collectAsState()
    LaunchedEffect(context) { com.ripple.chat.data.ContactMuteManager.ensureLoaded(context) }
    val isSelectionMode by chatsViewModel.isSelectionMode.collectAsState()
    val selectedThreadIds by chatsViewModel.selectedThreadIds.collectAsState()

    val listState = rememberLazyListState()

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }

    var isDefaultSmsApp by remember {
        mutableStateOf(checkIsDefaultSms(context))
    }

    val defaultPrefs = remember { context.getSharedPreferences("brome_default_banner_prefs", Context.MODE_PRIVATE) }
    var isDefaultBannerDismissed by rememberSaveable {
        mutableStateOf(defaultPrefs.getBoolean("banner_dismissed", false))
    }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val isDefault = checkIsDefaultSms(context)
        isDefaultSmsApp = isDefault
        if (isDefault) {
            defaultPrefs.edit().putBoolean("banner_dismissed", true).apply()
            chatsViewModel.loadThreads()
        }
    }

    val requestDefaultSms: () -> Unit = {
        if (checkIsDefaultSms(context)) {
            isDefaultSmsApp = true
            defaultPrefs.edit().putBoolean("banner_dismissed", true).apply()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (roleManager?.isRoleAvailable(RoleManager.ROLE_SMS) == true) {
                if (!roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                    defaultSmsLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
                } else {
                    isDefaultSmsApp = true
                }
            } else {
                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
                defaultSmsLauncher.launch(intent)
            }
        } else {
            val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            }
            defaultSmsLauncher.launch(intent)
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val isGranted = permissions[Manifest.permission.READ_SMS] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        hasSmsPermission = isGranted
        if (isGranted) chatsViewModel.loadThreads()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
                hasSmsPermission = isGranted
                val isDefault = checkIsDefaultSms(context)
                isDefaultSmsApp = isDefault
                if (isGranted) chatsViewModel.loadThreads()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_SMS)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.SEND_SMS)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECEIVE_SMS)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_PHONE_STATE)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_CONTACTS)
        }
        if (needed.isNotEmpty()) {
            smsPermissionLauncher.launch(needed.toTypedArray())
        } else {
            chatsViewModel.loadThreads()
        }
    }

    val sortedThreads = remember(inboxThreads) {
        inboxThreads.sortedByDescending { it.date }
    }

    val isContactMessage: (ChatThread) -> Boolean = remember {
        { thread ->
            val name = thread.contactName?.trim()
            val addr = thread.address.trim()
            val digits = addr.replace(Regex("[^0-9+]"), "")
            !name.isNullOrBlank() && 
            !name.equals(addr, ignoreCase = true) && 
            !name.equals(digits, ignoreCase = true)
        }
    }

    val isPersonalConversation: (ChatThread) -> Boolean = remember {
        { thread ->
            val clean = com.ripple.chat.sms.AddressNormalizer.cleanAndSanitize(thread.address)
            val isAlpha = com.ripple.chat.sms.AddressNormalizer.isAlphanumericSender(clean)
            val digits = clean.filter { it.isDigit() }
            val isStandardPhone = !isAlpha && digits.length >= 7
            val hasContact = isContactMessage(thread)
            val isNotSpam = thread.category != SmsCategory.SPAM

            hasContact ||
            thread.category == SmsCategory.PERSONAL ||
            (thread.hasOutgoing && !isAlpha) ||
            (thread.lastMessageIsFromMe && !isAlpha) ||
            (isStandardPhone && isNotSpam)
        }
    }

    val chats = sortedThreads.filter { it.category == SmsCategory.PERSONAL }
    val personal = sortedThreads.filter { isPersonalConversation(it) }
    val finance = sortedThreads.filter { it.category == SmsCategory.FINANCE }
    val otp = sortedThreads.filter { it.category == SmsCategory.OTP || com.ripple.chat.utils.OtpParser.parseOtp(it.body, it.date) != null }
    val promotions = sortedThreads.filter { it.category == SmsCategory.PROMOTIONAL }
    val shopping = sortedThreads.filter { it.category == SmsCategory.SHOPPING }
    val tickets = sortedThreads.filter { it.category == SmsCategory.TICKETS }
    val reminders = sortedThreads.filter { it.category == SmsCategory.REMINDERS }
    val subscriptions = sortedThreads.filter { it.category == SmsCategory.SUBSCRIPTIONS }
    val spam = sortedThreads.filter { it.category == SmsCategory.SPAM }

    val themeConfig = com.ripple.chat.theme.LocalThemeConfig.current
    val customCats = themeConfig?.customCategories ?: emptyList()
    val keywordsVersion by CategoryKeywordManager.keywordsVersion.collectAsState()
    val allActiveKeywords = remember(themeConfig, keywordsVersion) {
        CategoryKeywordManager.getAllKeywords(context)
    }

    val matchesCustomCategory: (ChatThread, String) -> Boolean = remember(customCats, allActiveKeywords) {
        { thread, catKey ->
            val cat = customCats.firstOrNull { it.id == catKey }
            if (cat == null) false
            else {
                val keywords = allActiveKeywords[catKey] ?: cat.defaultKeywords
                keywords.any { kw ->
                    CategoryClassifier.matchesCategory(thread.address, thread.body, thread.contactName, kw)
                }
            }
        }
    }

    var selectedCategoryKey by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var revealedActionsThreadId by remember { mutableStateOf<Long?>(null) }
    var showOtpScreenView by remember { mutableStateOf(false) }
    LaunchedEffect(showOtpScreenView) {
        onSubViewOpenChange(showOtpScreenView)
    }

    var showAiAssistantDialog by remember { mutableStateOf(false) }
    var aiBannerDismissed by remember { mutableStateOf(false) }
    val cleanupCandidates = remember(inboxThreads, starredThreadIds) {
        SmartMessageAiEngine.findCleanupCandidates(inboxThreads, starredThreadIds)
    }

    var showReminderDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var spamThreadForAction by remember { mutableStateOf<ChatThread?>(null) }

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

    val categoryCounts = remember(sortedThreads, customCats, allActiveKeywords) {
        val counts = mutableMapOf<String, Int>()
        fun countUnread(list: List<ChatThread>): Int {
            return list.filter { !it.read }.sumOf { if (it.unreadCount > 0) it.unreadCount else 1 }
        }
        counts["ALL"] = sortedThreads.size
        counts["UNREAD"] = countUnread(sortedThreads.filter { it.category != SmsCategory.SPAM })
        counts["PERSONAL"] = personal.size
        counts["OTP"] = otp.size
        counts["FINANCE"] = finance.size
        counts["PROMOTIONS"] = promotions.size
        counts["SHOPPING"] = shopping.size
        counts["TICKETS"] = tickets.size
        counts["REMINDERS"] = reminders.size
        counts["SUBSCRIPTIONS"] = subscriptions.size
        counts["IMPORTANT"] = sortedThreads.count { it.category == SmsCategory.IMPORTANT }
        counts["SPAM"] = spam.size
        customCats.forEach { cat ->
            counts[cat.id] = sortedThreads.count { matchesCustomCategory(it, cat.id) }
        }
        counts
    }

    val listToShow = when (selectedCategoryKey) {
        null -> sortedThreads
        "PERSONAL" -> personal
        "UNREAD" -> sortedThreads.filter { !it.read && it.category != SmsCategory.SPAM }
        "FINANCE" -> finance
        "OTP" -> otp
        "PROMOTIONS" -> promotions
        "SHOPPING" -> shopping
        "TICKETS" -> tickets
        "REMINDERS" -> reminders
        "SUBSCRIPTIONS" -> subscriptions
        "IMPORTANT" -> sortedThreads.filter { it.category == SmsCategory.IMPORTANT }
        "SPAM" -> spam
        else -> {
            if (customCats.any { it.id == selectedCategoryKey }) {
                sortedThreads.filter { matchesCustomCategory(it, selectedCategoryKey!!) }
            } else {
                sortedThreads
            }
        }
    }

    val filteredList = remember(listToShow, searchQuery) {
        if (searchQuery.isBlank()) listToShow
        else listToShow.filter { SmartMessageAiEngine.matchesSmartQuery(it, searchQuery) }
    }

    if (showOtpScreenView) {
        OtpScreen(
            otpItems = otpBannerItems,
            historyThreads = otp,
            onBack = { showOtpScreenView = false },
            onNavigateToChat = { threadId, address ->
                onNavigateToChat(threadId.toString(), address, "OTP", null, null)
            }
        )
    } else {
        Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // ── TOP ROW: NORMAL OR SELECTION MODE ──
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
                        TideTopBar(
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            onTrashClick = onNavigateToTrash,
                            onSettingsClick = onNavigateToSettings,
                            onThemesClick = onNavigateToThemes,
                            onFinanceClick = onNavigateToFinanceLedger,
                            onArchiveClick = onNavigateToArchive,
                            onContactsClick = onNavigateToContacts,
                            onProfileClick = { onNavigateToProfile(null) },
                            onAiCleanupClick = { showAiAssistantDialog = true },
                            aiCleanupCount = cleanupCandidates.size,
                            unreadCount = categoryCounts["UNREAD"] ?: 0
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ── DEFAULT SMS APP PROMPT BANNER ──
                if (!isSelectionMode && !isDefaultSmsApp && !isDefaultBannerDismissed) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 14.dp)
                            .clickable { requestDefaultSms() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(ExpressiveShieldBadgeShape)
                                    .background(MaterialTheme.colorScheme.tertiary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sms,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Set Brome as default SMS",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontFamily = BricolageFontFamily
                                )
                                Text(
                                    text = "Required to send & receive messages",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    fontFamily = FigtreeFontFamily
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                onClick = { requestDefaultSms() }
                            ) {
                                Text(
                                    text = "Set",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    fontFamily = FigtreeFontFamily
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    isDefaultBannerDismissed = true
                                    defaultPrefs.edit().putBoolean("banner_dismissed", true).apply()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // ── CATEGORY PILL CHIPS (edge-to-edge scrolling, matching mockup) ──
                if (themeConfig?.enableCategorization != false) {
                    TideCategoryGrid(
                        counts = categoryCounts,
                        selectedCategoryKey = selectedCategoryKey,
                        dimmed = isSelectionMode,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        onCategoryClick = { catKey ->
                            if (!isSelectionMode) {
                                if (catKey == "OTP" && selectedCategoryKey == "OTP") {
                                    showOtpScreenView = true
                                } else {
                                    selectedCategoryKey = catKey
                                }
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // ── LIVE OTP HERO BANNER CARD + GROUPED MESSAGE LIST ──
                val groupedSections = remember(filteredList, starredThreadIds, searchQuery) {
                    val nowCal = Calendar.getInstance()
                    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                    val pinnedList = mutableListOf<ChatThread>()
                    val todayList = mutableListOf<ChatThread>()
                    val yesterdayList = mutableListOf<ChatThread>()
                    val earlierList = mutableListOf<ChatThread>()

                    filteredList.forEach { t ->
                        if (searchQuery.isBlank() && t.threadId in starredThreadIds) {
                            pinnedList.add(t)
                        } else {
                            val c = Calendar.getInstance().apply { timeInMillis = t.date }
                            val sameYear = c.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
                            val isToday = sameYear && c.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
                            val isYesterday = c.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
                                c.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)
                            when {
                                isToday -> todayList.add(t)
                                isYesterday -> yesterdayList.add(t)
                                else -> earlierList.add(t)
                            }
                        }
                    }

                    buildList {
                        if (pinnedList.isNotEmpty()) add("Pinned" to pinnedList.toList())
                        if (todayList.isNotEmpty()) add("Today" to todayList.toList())
                        if (yesterdayList.isNotEmpty()) add("Yesterday" to yesterdayList.toList())
                        if (earlierList.isNotEmpty()) add("Earlier" to earlierList.toList())
                    }
                }

                PullToRefreshBox(
                    isRefreshing = isLoading,
                    onRefresh = { chatsViewModel.loadThreads() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (!isSelectionMode) {
                            item(key = "otp_hero_section") {
                                VariantBOtpBannerSection(
                                    items = otpBannerItems,
                                    dismissedIds = dismissedOtpIds,
                                    onDismiss = { id -> chatsViewModel.dismissOtpBanner(id) },
                                    onNavigateToChat = { threadId, address ->
                                        onNavigateToChat(threadId.toString(), address, "OTP", null, null)
                                    },
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                            if (cleanupCandidates.isNotEmpty() && !aiBannerDismissed && searchQuery.isBlank() && selectedCategoryKey == null) {
                                item(key = "ai_cleanup_suggestion") {
                                    Surface(
                                        onClick = { showAiAssistantDialog = true },
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp)
                                            .pressScale(scaleFactor = 0.98f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(Sunny12Shape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(19.dp).expressiveIconPulse()
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "AI found ${cleanupCandidates.size} messages to clean up",
                                                    fontFamily = BricolageFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                                Text(
                                                    text = "Expired OTPs, old promos & clutter · Tap to review",
                                                    fontFamily = FigtreeFontFamily,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                                )
                                            }
                                            IconButton(
                                                onClick = { aiBannerDismissed = true },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Dismiss",
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (filteredList.isEmpty()) {
                            item(key = "empty_inbox") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 56.dp, horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(84.dp)
                                            .expressiveIconSpin(durationMs = 20000)
                                            .clip(Cookie8Shape)
                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MarkChatRead,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .expressiveIconPulse()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = if (searchQuery.isNotBlank()) "No matching conversations" else "All caught up",
                                        fontFamily = BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (searchQuery.isNotBlank()) "Try a different sender or keyword." else "New messages in this category will appear here.",
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            var runningGlobalIndex = 0
                            groupedSections.forEach { (sectionTitle, sectionThreads) ->
                                item(key = "header_$sectionTitle") {
                                    Text(
                                        text = sectionTitle.uppercase(),
                                        fontFamily = FigtreeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        letterSpacing = 1.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp)
                                    )
                                }

                                val sectionCount = sectionThreads.size
                                val baseIndex = runningGlobalIndex
                                runningGlobalIndex += sectionCount

                                itemsIndexed(sectionThreads, key = { _, thread -> thread.threadId }) { indexInGroup, thread ->
                                    val isSelected = selectedThreadIds.contains(thread.threadId)
                                    val isStarred = starredThreadIds.contains(thread.threadId)
                                    val isActionsRevealed = revealedActionsThreadId == thread.threadId
                                    val appearanceNow = LocalBromeAppearance.current
                                    val rowShape = expressiveGroupedShape(
                                        index = indexInGroup,
                                        count = sectionCount,
                                        outerRadius = appearanceNow.cornerRadius.coerceIn(14f, 32f).dp,
                                        innerRadius = 8.dp
                                    )

                                    val scrollDimModifier = Modifier.expressiveListScrollTransform(
                                        listState = listState,
                                        itemKey = thread.threadId,
                                        style = appearanceNow.listScrollAnimation
                                    )

                                    val rowContent: @Composable () -> Unit = {
                                        val cleanThreadAddr = com.ripple.chat.utils.MessageParser.cleanAddress(thread.address)
                                        val threadHasScheduled = (thread.threadId in scheduledThreadIds) ||
                                            (cleanThreadAddr != null && cleanThreadAddr in scheduledAddresses)
                                        val threadIsMuted = remember(mutedKeys, thread.address) {
                                            com.ripple.chat.data.ContactMuteManager.isMuted(context, thread.address)
                                        }
                                        TideMessageRow(
                                            thread = thread,
                                            index = baseIndex + indexInGroup,
                                            searchQuery = searchQuery,
                                            isSelected = isSelected,
                                            isStarred = isStarred,
                                            isUnreadTab = (selectedCategoryKey == "UNREAD"),
                                            draftText = draftsMap[thread.threadId],
                                            hasScheduled = threadHasScheduled,
                                            isMuted = threadIsMuted,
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
                                                if (isStarred) {
                                                    chatsViewModel.unstarThreads(setOf(thread.threadId))
                                                    showUndo("Removed star") { chatsViewModel.starThreads(setOf(thread.threadId)) }
                                                } else {
                                                    chatsViewModel.starThreads(setOf(thread.threadId))
                                                    showUndo("Starred conversation") { chatsViewModel.unstarThreads(setOf(thread.threadId)) }
                                                }
                                            },
                                            onQuickDelete = {
                                                chatsViewModel.deleteThread(thread.threadId)
                                                showUndo("Moved conversation to Trash") {
                                                    chatsViewModel.restoreThreads(setOf(thread.threadId))
                                                }
                                            },
                                            modifier = scrollDimModifier,
                                            onClick = {
                                                if (isSelectionMode) {
                                                    chatsViewModel.toggleSelection(thread.threadId)
                                                } else {
                                                    revealedActionsThreadId = null
                                                    onNavigateToChat(thread.threadId.toString(), thread.address, thread.category.name, thread.contactName, thread.contactPhotoUri)
                                                }
                                            },
                                            onLongClick = {
                                                if (selectedCategoryKey == "SPAM" && !isSelectionMode) {
                                                    spamThreadForAction = thread
                                                } else {
                                                    if (!isSelectionMode) {
                                                        chatsViewModel.setSelectionMode(true)
                                                    }
                                                    chatsViewModel.toggleSelection(thread.threadId)
                                                }
                                            }
                                        )
                                    }

                                    Box(
                                        modifier = expressiveItemMotion(appearanceNow.listScrollAnimation)
                                    ) {
                                        rowContent()
                                    }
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
                val selectedList = filteredList.filter { it.threadId in selectedThreadIds }
                val allStarred = selectedList.isNotEmpty() && selectedList.all { it.threadId in starredThreadIds }
                val isSpam = selectedCategoryKey == "SPAM" || (selectedList.isNotEmpty() && selectedList.all { it.category == SmsCategory.SPAM })
                val hasUnreadSelected = selectedList.any { !it.read }
                val allSelected = filteredList.isNotEmpty() && selectedThreadIds.size >= filteredList.size && filteredList.all { it.threadId in selectedThreadIds }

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
                    allStarred = allStarred,
                    isSpamTab = isSpam,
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
                    onNotSpamClick = {
                        val count = selectedThreadIds.size
                        val idsToProcess = selectedThreadIds
                        chatsViewModel.markAsNonSpam(idsToProcess)
                        val msg = if (count == 1) "Marked 1 conversation as not spam" else "Marked $count conversations as not spam"
                        showUndo(msg) {
                            chatsViewModel.unmarkAsNonSpam(idsToProcess)
                        }
                        chatsViewModel.clearSelection()
                    },
                    onDeleteClick = {
                        val idsToProcess = selectedThreadIds.toSet()
                        if (idsToProcess.size > 20) {
                            showDeleteConfirmDialog = true
                        } else {
                            executeDelete(idsToProcess)
                        }
                    },
                    onStarClick = {
                        val count = selectedThreadIds.size
                        val idsToProcess = selectedThreadIds
                        if (allStarred) {
                            chatsViewModel.unstarThreads(idsToProcess)
                            val msg = if (count == 1) "Removed 1 conversation from Starred" else "Removed $count conversations from Starred"
                            showUndo(msg) {
                                chatsViewModel.starThreads(idsToProcess)
                            }
                        } else {
                            chatsViewModel.starThreads(idsToProcess)
                            val msg = if (count == 1) "Starred 1 conversation" else "Starred $count conversations"
                            showUndo(msg) {
                                chatsViewModel.unstarThreads(idsToProcess)
                            }
                        }
                        chatsViewModel.clearSelection()
                    },
                    onArchiveClick = {
                        val count = selectedThreadIds.size
                        val idsToProcess = selectedThreadIds
                        chatsViewModel.archiveThreads(idsToProcess)
                        val msg = if (count == 1) "Archived 1 conversation" else "Archived $count conversations"
                        showUndo(msg) {
                            chatsViewModel.unarchiveThreads(idsToProcess)
                        }
                        chatsViewModel.clearSelection()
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

    // AI SEARCH & CLEANUP BOTTOM SHEET (Respects active DPI & corner radius settings; fixed height + LazyColumn prevents swipe shudder)
    if (showAiAssistantDialog) {
        val appearanceNow = LocalBromeAppearance.current
        val sheetCornerDp = (themeConfig?.cornerRadius ?: appearanceNow.cornerRadius).coerceIn(16f, 36f).dp
        val maxSheetHeightDp = (LocalConfiguration.current.screenHeightDp * 0.84f).coerceAtLeast(360f).dp
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var aiQueryDraft by remember { mutableStateOf("") }
        val chosenCleanupIds = remember(cleanupCandidates) {
            mutableStateListOf<Long>().apply { addAll(cleanupCandidates.map { it.thread.threadId }) }
        }
        val aiMatchedThreads = remember(inboxThreads, aiQueryDraft) {
            if (aiQueryDraft.isBlank()) emptyList()
            else inboxThreads.filter { SmartMessageAiEngine.matchesSmartQuery(it, aiQueryDraft) }.take(25)
        }
        val upwardOverscrollShield = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: NestedScrollSource
                ): androidx.compose.ui.geometry.Offset {
                    // Absorb upward overscroll at list bottom so the ModalBottomSheet anchor never shudders trying to move fullscreen
                    return if (available.y < 0f) androidx.compose.ui.geometry.Offset(0f, available.y)
                    else androidx.compose.ui.geometry.Offset.Zero
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity
                ): Velocity {
                    return if (available.y < 0f) Velocity(0f, available.y)
                    else Velocity.Zero
                }
            }
        }
        val shownCandidates = remember(cleanupCandidates) { cleanupCandidates.take(25) }

        ModalBottomSheet(
            onDismissRequest = { showAiAssistantDialog = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = sheetCornerDp, topEnd = sheetCornerDp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(maxSheetHeightDp)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(Sunny12Shape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp).expressiveIconPulse()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Search & Cleanup",
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Smart amount/keyword search & clutter advisor",
                            fontFamily = FigtreeFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(sheetCornerDp.coerceAtMost(24.dp)),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = aiQueryDraft,
                            onValueChange = { aiQueryDraft = it },
                            label = { Text("Search word, ₹500, over 1000, from...") },
                            trailingIcon = {
                                if (aiQueryDraft.isNotEmpty()) {
                                    IconButton(onClick = { aiQueryDraft = "" }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape((sheetCornerDp * 0.65f).coerceAtLeast(12.dp)),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("over ₹500", "unread", "links", "otp", "today").forEach { preset ->
                                val active = aiQueryDraft == preset
                                Surface(
                                    onClick = { aiQueryDraft = if (active) "" else preset },
                                    shape = CircleShape,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.height(32.dp).pressScale()
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = preset,
                                            fontFamily = FigtreeFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .nestedScroll(upwardOverscrollShield),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    if (aiQueryDraft.isNotBlank()) {
                        item(key = "ai_matches_hdr") {
                            Text(
                                text = "Matches (${aiMatchedThreads.size}${if (aiMatchedThreads.size >= 25) "+" else ""})",
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        if (aiMatchedThreads.isEmpty()) {
                            item(key = "ai_matches_empty") {
                                Surface(
                                    shape = RoundedCornerShape(sheetCornerDp.coerceAtMost(24.dp)),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                ) {
                                    Text(
                                        text = "No conversations match \"$aiQueryDraft\".",
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(aiMatchedThreads, key = { _, t -> "match_${t.threadId}" }) { idx, t ->
                                Surface(
                                    onClick = {
                                        showAiAssistantDialog = false
                                        onNavigateToChat(t.threadId.toString(), t.address, t.category.name, t.contactName, t.contactPhotoUri)
                                    },
                                    shape = expressiveGroupedShape(idx, aiMatchedThreads.size, outerRadius = sheetCornerDp, innerRadius = 8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth().pressScale(scaleFactor = 0.98f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(t.contactName ?: t.address, fontFamily = BricolageFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                                        Text(t.body, fontFamily = FigtreeFontFamily, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "ai_cleanup_hdr") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Suggested Cleanup (${cleanupCandidates.size})",
                                fontFamily = BricolageFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            if (cleanupCandidates.isNotEmpty()) {
                                val allChosen = chosenCleanupIds.size == cleanupCandidates.size
                                TextButton(
                                    onClick = {
                                        if (allChosen) chosenCleanupIds.clear()
                                        else {
                                            chosenCleanupIds.clear()
                                            chosenCleanupIds.addAll(cleanupCandidates.map { it.thread.threadId })
                                        }
                                    }
                                ) {
                                    Text(if (allChosen) "Clear All" else "Select All", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (shownCandidates.isEmpty()) {
                        item(key = "ai_cleanup_empty") {
                            Surface(
                                shape = RoundedCornerShape(sheetCornerDp.coerceAtMost(24.dp)),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Your inbox looks tidy! No stale OTPs, spam, or old promo clutter found.",
                                    fontFamily = FigtreeFontFamily,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        itemsIndexed(shownCandidates, key = { _, c -> "cleanup_${c.thread.threadId}" }) { idx, candidate ->
                            val tid = candidate.thread.threadId
                            val checked = tid in chosenCleanupIds
                            Surface(
                                onClick = {
                                    if (checked) chosenCleanupIds.remove(tid) else chosenCleanupIds.add(tid)
                                },
                                shape = expressiveGroupedShape(idx, shownCandidates.size, outerRadius = sheetCornerDp, innerRadius = 8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { on ->
                                            if (on && !checked) chosenCleanupIds.add(tid) else if (!on) chosenCleanupIds.remove(tid)
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(candidate.thread.contactName ?: candidate.thread.address, fontFamily = BricolageFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                                        Text("${candidate.reason.label} · ${candidate.detail}", fontFamily = FigtreeFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAiAssistantDialog = false },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Close", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold)
                    }
                    if (chosenCleanupIds.isNotEmpty()) {
                        Button(
                            onClick = {
                                val idsToTrash = chosenCleanupIds.toSet()
                                chatsViewModel.deleteThreads(idsToTrash)
                                showAiAssistantDialog = false
                                showUndo("Cleaned up ${idsToTrash.size} message(s)") {
                                    chatsViewModel.restoreThreads(idsToTrash)
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.weight(1.4f).height(48.dp).pressScale()
                        ) {
                            Text("Clean Up (${chosenCleanupIds.size})", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }

    if (showReminderDialog && selectedThreadIds.isNotEmpty()) {
        val idsToRemind = selectedThreadIds.toList()
        ReminderOptionDialog(
            onDismiss = { showReminderDialog = false },
            onSelectMinutes = { mins ->
                val alarmManager = ReminderAlarmManager(context)
                alarmManager.setRepeatingSnooze(idsToRemind, mins)
                BromeToast.show(context, "Reminder set for $mins mins")
                chatsViewModel.clearSelection()
                showReminderDialog = false
            }
        )
    }

    // SPAM LONG PRESS ACTION DIALOG
    if (spamThreadForAction != null) {
        val targetSpam = spamThreadForAction!!
        AlertDialog(
            onDismissRequest = { spamThreadForAction = null },
            icon = {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = targetSpam.contactName ?: targetSpam.address,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = targetSpam.body.take(120),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        onClick = {
                            val targetId = targetSpam.threadId
                            chatsViewModel.markAsNonSpam(setOf(targetId))
                            showUndo("Marked as not spam") {
                                chatsViewModel.unmarkAsNonSpam(setOf(targetId))
                            }
                            spamThreadForAction = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mark as Not Spam",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            chatsViewModel.deleteThread(targetSpam.threadId)
                            spamThreadForAction = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Delete",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            val targetId = targetSpam.threadId
                            spamThreadForAction = null
                            chatsViewModel.setSelectionMode(true)
                            chatsViewModel.toggleSelection(targetId)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Select Multiple",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { spamThreadForAction = null }) {
                    Text("Cancel")
                }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }
}

@Composable
fun ReminderOptionDialog(
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("Set Reminder", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Select when you want to be notified about these messages:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val options = listOf(
                    15 to "In 15 minutes",
                    60 to "In 1 hour",
                    180 to "In 3 hours",
                    720 to "Tomorrow 9:00 AM"
                )

                options.forEach { (mins, label) ->
                    Surface(
                        onClick = {
                            onSelectMinutes(mins)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}
