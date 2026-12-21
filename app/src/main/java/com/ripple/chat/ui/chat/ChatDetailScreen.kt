package com.ripple.chat.ui.chat

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalClipboardManager
import com.ripple.chat.data.MessageDeliveryStatus
import com.ripple.chat.data.ScheduledMessage
import com.ripple.chat.sms.AddressNormalizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ForwardToInbox
import androidx.compose.material.icons.automirrored.rounded.ScheduleSend
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ripple.chat.data.ThemeMode
import com.ripple.chat.data.ThemeSettings
import com.ripple.chat.theme.*
import com.ripple.chat.ui.components.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    chatId: String,
    address: String?,
    category: String? = null,
    contactName: String? = null,
    photoUri: String? = null,
    initialBody: String? = null,
    onBack: () -> Unit,
    onNavigateToProfile: (String) -> Unit = {},
    viewModel: ChatDetailViewModel = viewModel()
) {
    val context = LocalContext.current
    val themeSettings = remember { ThemeSettings(context) }
    val themeConfig by themeSettings.themeConfigFlow.collectAsState(initial = null)
    val currentThemeMode = themeConfig?.themeMode ?: ThemeMode.SYSTEM

    var hasSendPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }

    var inputText by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    var showEmojiPicker by remember { mutableStateOf(false) }
    val textFieldInteractionSource = remember { MutableInteractionSource() }
    var pendingUrlForSafetyDialog by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(textFieldInteractionSource) {
        textFieldInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release || interaction is FocusInteraction.Focus) {
                showEmojiPicker = false
            }
        }
    }

    BackHandler(enabled = showEmojiPicker) {
        showEmojiPicker = false
    }
    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasSendPermission = results[Manifest.permission.SEND_SMS] == true
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ -> }

    val requestRoleOrSend: (() -> Unit) -> Unit = { onReadyToSend ->
        val hasSmsPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        val hasPhonePerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val isDefault = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }

        if (!isDefault) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                val intent = rm?.createRequestRoleIntent(RoleManager.ROLE_SMS)
                if (intent != null) roleLauncher.launch(intent)
            } else {
                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                    .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                roleLauncher.launch(intent)
            }
        } else if (!hasSmsPerm || !hasPhonePerm) {
            val needed = mutableListOf<String>()
            if (!hasSmsPerm) needed.add(Manifest.permission.SEND_SMS)
            if (!hasPhonePerm) needed.add(Manifest.permission.READ_PHONE_STATE)
            permissionsLauncher.launch(needed.toTypedArray())
        } else {
            onReadyToSend()
        }
    }

    LaunchedEffect(Unit) {
        val needsSend = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED
        val needsPhone = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
        if (needsSend || needsPhone) {
            val needed = mutableListOf<String>()
            if (needsSend) needed.add(Manifest.permission.SEND_SMS)
            if (needsPhone) needed.add(Manifest.permission.READ_PHONE_STATE)
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }

    val messages by viewModel.messages.collectAsState()
    val contactInfo by viewModel.contactInfo.collectAsState()
    val participants by viewModel.participants.collectAsState()
    val selectedSim by viewModel.selectedSim.collectAsState()
    val isThreadStarred by viewModel.isStarred.collectAsState()
    val isThreadArchived by viewModel.isArchived.collectAsState()
    val isThreadBlocked by viewModel.isBlocked.collectAsState()
    val scheduledMessages by viewModel.scheduledMessages.collectAsState()
    val attachmentsMap by viewModel.attachmentsMap.collectAsState()

    LaunchedEffect(chatId, initialBody) {
        val savedDraft = viewModel.loadInitialDraft(chatId, address)
        if (!initialBody.isNullOrBlank() && inputText.isEmpty()) {
            inputText = initialBody
        } else if (savedDraft.isNotEmpty() && inputText.isEmpty()) {
            inputText = savedDraft
        }
    }

    LaunchedEffect(inputText, chatId) {
        delay(250L)
        viewModel.saveDraft(chatId, address, inputText)
    }

    val coroutineScope = rememberCoroutineScope()
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var currentSearchHitIndex by remember { mutableIntStateOf(0) }
    var showDeleteThreadDialog by remember { mutableStateOf(false) }
    var contextMenuMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var messageToForward by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }

    // Voice note recorder state
    var isRecordingAudio by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    val mediaRecorderState = remember { mutableStateOf<MediaRecorder?>(null) }

    LaunchedEffect(isRecordingAudio) {
        if (isRecordingAudio) {
            recordingSeconds = 0
            while (isRecordingAudio) {
                delay(1000L)
                recordingSeconds++
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaRecorderState.value?.apply {
                    stop()
                    release()
                }
            } catch (_: Exception) {}
        }
    }

    val startVoiceRecording = {
        try {
            val dir = File(context.filesDir, "voice_notes").apply { mkdirs() }
            val outFile = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorderState.value = recorder
            recordingFile = outFile
            isRecordingAudio = true
        } catch (_: Exception) {
            BromeToast.show(context, "Unable to start microphone")
            isRecordingAudio = false
        }
    }

    val stopVoiceRecording: (Boolean) -> Unit = { sendAfterStop ->
        val file = recordingFile
        val secs = recordingSeconds.coerceAtLeast(1)
        try {
            mediaRecorderState.value?.apply {
                stop()
                release()
            }
        } catch (_: Exception) {}
        mediaRecorderState.value = null
        isRecordingAudio = false
        recordingFile = null
        if (sendAfterStop && file != null && file.exists()) {
            requestRoleOrSend {
                viewModel.sendRichAttachment(
                    uri = Uri.fromFile(file),
                    mimeType = "audio/mp4",
                    displayName = file.name,
                    caption = "",
                    durationSec = secs,
                    threadId = chatId,
                    fallbackAddress = address
                )
            }
        } else {
            file?.delete()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceRecording() else BromeToast.show(context, "Microphone permission required for voice notes")
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            requestRoleOrSend {
                viewModel.sendRichAttachment(
                    uri = uri,
                    mimeType = context.contentResolver.getType(uri) ?: "image/jpeg",
                    displayName = uri.lastPathSegment ?: "Photo",
                    caption = inputText.trim(),
                    durationSec = 0,
                    threadId = chatId,
                    fallbackAddress = address
                )
                inputText = ""
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            requestRoleOrSend {
                viewModel.sendRichAttachment(
                    uri = uri,
                    mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream",
                    displayName = uri.lastPathSegment ?: "Document",
                    caption = inputText.trim(),
                    durationSec = 0,
                    threadId = chatId,
                    fallbackAddress = address
                )
                inputText = ""
            }
        }
    }

    BackHandler(enabled = selectedMessageIds.isNotEmpty() || isSearchOpen || showEmojiPicker) {
        when {
            selectedMessageIds.isNotEmpty() -> selectedMessageIds = emptySet()
            isSearchOpen -> { isSearchOpen = false; searchQuery = "" }
            else -> showEmojiPicker = false
        }
    }

    val initialScrollTarget by viewModel.initialScrollTarget.collectAsState()
    val firstUnreadIndex by viewModel.firstUnreadIndex.collectAsState()

    val listState = rememberLazyListState()
    var hasInitiallyScrolled by remember(chatId) { mutableStateOf(false) }
    var prevMessageCount by remember(chatId) { mutableIntStateOf(0) }

    DisposableEffect(chatId) {
        onDispose {
            viewModel.resetScrollState()
        }
    }

    LaunchedEffect(chatId) {
        viewModel.loadMessages(chatId, address, contactName, photoUri)
    }

    LaunchedEffect(initialScrollTarget, messages.size) {
        val target = initialScrollTarget ?: if (messages.isNotEmpty()) messages.size - 1 else null
        if (!hasInitiallyScrolled && target != null && messages.isNotEmpty()) {
            val safeIndex = target.coerceIn(0, messages.size - 1)
            listState.scrollToItem(safeIndex)
            hasInitiallyScrolled = true
            prevMessageCount = messages.size
        } else if (hasInitiallyScrolled && messages.size > prevMessageCount) {
            listState.animateScrollToItem(messages.size - 1)
            prevMessageCount = messages.size
        } else if (hasInitiallyScrolled) {
            prevMessageCount = messages.size
        }
    }

    val displayName = contactInfo?.name ?: contactName ?: address ?: "Conversation"
    val subtitleText = if (address?.any { it.isLetter() } == true || category?.equals("FINANCE", ignoreCase = true) == true) "Business sender" else "Mobile"

    // Check if sending messages should be disabled (Bank, Courier/Delivery, Shopping, Service Shortcodes)
    val isGenuineContact = contactInfo?.name != null &&
                           contactInfo?.name != contactInfo?.number &&
                           contactInfo?.name?.isNotBlank() == true

    val addrLower = (address ?: contactInfo?.number ?: "").lowercase()
    val catUpper = (category ?: "").uppercase()

    val isBankOrFinancial = catUpper == "FINANCE" || catUpper == "OTP" ||
        addrLower.containsAny("bank", "bk", "hdfc", "icici", "sbi", "axis", "kotak", "indus", "paytm", "citi", "scb")

    val isCourierOrDelivery = catUpper == "TICKETS" ||
        addrLower.containsAny("courier", "delhivery", "dtdc", "bluedart", "ecom", "fedex", "post", "delivery", "shipping", "track")

    val isShoppingOrPromotional = catUpper == "SHOPPING" || catUpper == "PROMOTIONAL" || catUpper == "PROMOTIONS" || catUpper == "OFFERS" ||
        addrLower.containsAny("amazon", "flipkart", "myntra", "ajio", "meesho", "zomato", "swiggy", "mcdonl", "domino", "kfc")

    val isAlphanumericSender = (address ?: "").any { it.isLetter() }
    val isSendable = remember(address, contactInfo?.number) {
        val target = address ?: contactInfo?.number
        AddressNormalizer.isSendable(target)
    }

    val canReply = isSendable && (isGenuineContact || (!isAlphanumericSender && !isBankOrFinancial && !isCourierOrDelivery && !isShoppingOrPromotional))

    val appearance = LocalBromeAppearance.current

    BromeBackground(
        design = appearance.backgroundDesign,
        seed = appearance.backgroundSeed,
        washLevel = appearance.gradientWashLevel
    ) {
        Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(modifier = Modifier.fillMaxSize()) {

                // ── HEADER (M3 Expressive Squircle Actions + Contact Pill) ──
                var showMoreMenu by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BromeHeaderIconButton(
                        onClick = onBack,
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back"
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    val targetProfileAddr = contactInfo?.number?.takeIf { it.isNotBlank() } ?: address
                    if (selectedMessageIds.isNotEmpty()) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${selectedMessageIds.size} selected",
                                fontFamily = BricolageFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BromeHeaderIconButton(
                                    onClick = {
                                        val joined = messages.filter { it.id in selectedMessageIds }.joinToString("\n") { it.body }
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Messages", joined))
                                        BromeToast.show(context, "Copied ${selectedMessageIds.size} message(s)")
                                        selectedMessageIds = emptySet()
                                    },
                                    icon = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Selected"
                                )
                                BromeHeaderIconButton(
                                    onClick = {
                                        viewModel.deleteMessages(selectedMessageIds)
                                        selectedMessageIds = emptySet()
                                        BromeToast.show(context, "Messages deleted")
                                    },
                                    icon = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete Selected"
                                )
                            }
                        }
                    } else Surface(
                        onClick = {
                            if (!targetProfileAddr.isNullOrBlank()) {
                                onNavigateToProfile(targetProfileAddr)
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(ExpressiveDiagonalLeafShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                val resolvedPhoto = contactInfo?.photoUri ?: photoUri
                                if (!resolvedPhoto.isNullOrBlank()) {
                                    coil.compose.AsyncImage(
                                        model = resolvedPhoto,
                                        contentDescription = displayName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else {
                                    Text(
                                        text = displayName.trim().firstOrNull()?.uppercase() ?: "?",
                                        fontFamily = BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 17.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                val resolvedHeaderTitle = if (participants.size > 1) {
                                    participants.joinToString(", ") { it.name }
                                } else displayName
                                Text(
                                    text = resolvedHeaderTitle,
                                    fontFamily = BricolageFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val displayPhone = if (participants.size > 1) {
                                    "Group · ${participants.size} recipients"
                                } else {
                                    contactInfo?.number?.takeIf { it.isNotBlank() } ?: address ?: subtitleText
                                }
                                Text(
                                    text = displayPhone,
                                    fontFamily = FigtreeFontFamily,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Box {
                        BromeHeaderIconButton(
                            onClick = { showMoreMenu = true },
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "More"
                        )
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            val targetAddr = contactInfo?.number?.takeIf { it.isNotBlank() } ?: address
                            if (!targetAddr.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text("View profile", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onNavigateToProfile(targetAddr)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Search in chat", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    isSearchOpen = !isSearchOpen
                                    if (!isSearchOpen) searchQuery = ""
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isThreadStarred) "Unpin conversation" else "Pin conversation", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(if (isThreadStarred) Icons.Rounded.PushPin else Icons.Rounded.StarOutline, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.toggleStar()
                                    BromeToast.show(context, if (!isThreadStarred) "Conversation pinned" else "Unpinned")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isThreadArchived) "Unarchive" else "Archive", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.toggleArchive()
                                    BromeToast.show(context, if (!isThreadArchived) "Moved to Archive" else "Restored from Archive")
                                }
                            )
                            val muteTargetAddr = targetAddr ?: participants.joinToString(",") { it.number }
                            if (muteTargetAddr.isNotBlank()) {
                                val mutedKeysState by com.ripple.chat.data.ContactMuteManager.mutedKeys.collectAsState()
                                val isMutedNow = remember(mutedKeysState, muteTargetAddr) {
                                    com.ripple.chat.data.ContactMuteManager.isMuted(context, muteTargetAddr)
                                }
                                DropdownMenuItem(
                                    text = { Text(if (isMutedNow) "Unmute notifications" else "Mute notifications", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = { Icon(if (isMutedNow) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        val nextMuted = com.ripple.chat.data.ContactMuteManager.toggleMuted(context, muteTargetAddr)
                                        BromeToast.show(context, if (nextMuted) "Notifications muted" else "Notifications unmuted")
                                    }
                                )
                            }
                            if (!targetAddr.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text("Copy address", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Address", targetAddr))
                                        BromeToast.show(context, "Copied $targetAddr")
                                    }
                                )
                                if (isSendable) {
                                    DropdownMenuItem(
                                        text = { Text("Call contact", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            try {
                                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$targetAddr"))
                                                context.startActivity(dialIntent)
                                            } catch (_: Exception) {}
                                        }
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("Mark as Spam", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Rounded.Report, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.markCurrentThreadAsSpam()
                                    BromeToast.show(context, "Moved to Spam")
                                    onBack()
                                }
                            )
                            if (!targetAddr.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text(if (isThreadBlocked) "Unblock sender" else "Block sender", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.toggleBlockAddress()
                                        BromeToast.show(context, if (!isThreadBlocked) "Sender blocked" else "Sender unblocked")
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete conversation", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteThreadDialog = true
                                }
                            )
                        }
                    }
                }

                // ── IN-CHAT SEARCH BAR ──
                val searchMatchIndices = remember(messages, searchQuery) {
                    if (searchQuery.isBlank()) emptyList()
                    else messages.mapIndexedNotNull { idx, m -> if (m.body.contains(searchQuery, ignoreCase = true)) idx else null }
                }
                AnimatedVisibility(visible = isSearchOpen) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) Text("Search in conversation...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = {
                                        searchQuery = it
                                        currentSearchHitIndex = 0
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface)
                                )
                            }
                            if (searchMatchIndices.isNotEmpty()) {
                                Text(
                                    text = "${(currentSearchHitIndex % searchMatchIndices.size) + 1}/${searchMatchIndices.size}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = {
                                        currentSearchHitIndex = (currentSearchHitIndex - 1 + searchMatchIndices.size) % searchMatchIndices.size
                                        coroutineScope.launch { listState.animateScrollToItem(searchMatchIndices[currentSearchHitIndex]) }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Prev", modifier = Modifier.size(18.dp)) }
                                IconButton(
                                    onClick = {
                                        currentSearchHitIndex = (currentSearchHitIndex + 1) % searchMatchIndices.size
                                        coroutineScope.launch { listState.animateScrollToItem(searchMatchIndices[currentSearchHitIndex]) }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next", modifier = Modifier.size(18.dp)) }
                            }
                            IconButton(
                                onClick = { isSearchOpen = false; searchQuery = "" },
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(18.dp)) }
                        }
                    }
                }

                // ── MESSAGES BODY (Clean M3 Expressive Canvas) ──
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = if (hasInitiallyScrolled || messages.isEmpty()) 1f else 0f
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                showEmojiPicker = false
                                keyboardController?.hide()
                            },
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        itemsIndexed(messages, key = { _, it -> it.id }) { index, message ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .expressiveListScrollTransform(
                                        listState = listState,
                                        itemKey = message.id,
                                        style = appearance.listScrollAnimation
                                    )
                                    .then(expressiveItemMotion(appearance.listScrollAnimation))
                            ) {
                                val showDateHeader = index == 0 || !isSameCalendarDay(messages[index - 1].date, message.date)
                            if (showDateHeader) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = formatMessageDateHeader(message.date),
                                                fontFamily = FigtreeFontFamily,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (firstUnreadIndex != null && index == firstUnreadIndex) {
                                UnreadMessagesDivider()
                            }

                            val isPrevSame = index > 0 && messages[index - 1].isSentByMe == message.isSentByMe
                            val isNextSame = index < messages.size - 1 && messages[index + 1].isSentByMe == message.isSentByMe

                            val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                            val timeText = sdf.format(Date(message.date))

                            VariantBChatBubble(
                                messageText = message.body,
                                timeText = timeText,
                                isSentByMe = message.isSentByMe,
                                deliveryStatus = if (message.isSentByMe) message.deliveryStatus else null,
                                failureReason = message.failureReason,
                                onRetry = if (message.isSentByMe && message.deliveryStatus == MessageDeliveryStatus.FAILED) {
                                    { viewModel.retryMessage(message) }
                                } else null,
                                isPrevSameSender = isPrevSame,
                                isNextSameSender = isNextSame,
                                isSelected = message.id in selectedMessageIds,
                                attachment = attachmentsMap[message.id],
                                onClick = {
                                    if (selectedMessageIds.isNotEmpty()) {
                                        selectedMessageIds = if (message.id in selectedMessageIds) selectedMessageIds - message.id else selectedMessageIds + message.id
                                    }
                                },
                                onLongClick = {
                                    if (selectedMessageIds.isNotEmpty()) {
                                        selectedMessageIds = if (message.id in selectedMessageIds) selectedMessageIds - message.id else selectedMessageIds + message.id
                                    } else {
                                        contextMenuMessage = message
                                    }
                                },
                                onUrlClick = { clickedUrl ->
                                    if (appearance.linkSafetyEnabled) {
                                        pendingUrlForSafetyDialog = clickedUrl
                                    } else {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clickedUrl)))
                                        } catch (_: Exception) {}
                                    }
                                }
                            )

                                Spacer(modifier = Modifier.height(if (isNextSame) 2.dp else 8.dp))
                            }
                        }
                    }
                }

                // ── SMART REPLIES (M3 Expressive Tonal Pills) ──
                if (canReply && messages.isNotEmpty()) {
                    val smartReplies = listOf(
                        Triple("Thanks!", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface),
                        Triple("Sounds good 👍", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer),
                        Triple("I'll call you later", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(smartReplies) { (suggestion, chipBg, chipFg) ->
                            Surface(
                                onClick = {
                                    requestRoleOrSend {
                                        viewModel.sendMessage(suggestion, chatId, address)
                                        viewModel.clearDraft(chatId, address)
                                        inputText = ""
                                    }
                                },
                                shape = CircleShape,
                                color = chipBg,
                                modifier = Modifier.height(38.dp).pressScale()
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = suggestion,
                                        color = chipFg,
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // ── INPUT BAR OR DISABLED REPLY BANNER ──
                if (!canReply) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                                .navigationBarsPadding(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "You can't reply to this sender",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FigtreeFontFamily
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        if (scheduledMessages.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(scheduledMessages, key = { it.id }) { sched ->
                                    val timeLabel = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(sched.sendAtMs))
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                            Text(
                                                text = "$timeLabel: ${sched.body.take(18)}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = "Send",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.clickable { viewModel.sendScheduledNow(sched) }
                                            )
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Cancel",
                                                modifier = Modifier.size(14.dp).clickable { viewModel.cancelScheduledMessage(sched.id) },
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isRecordingAudio) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Text(
                                            text = "Recording voice note · ${recordingSeconds}s",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { stopVoiceRecording(false) }) {
                                            Text("Discard", color = MaterialTheme.colorScheme.error)
                                        }
                                        Button(onClick = { stopVoiceRecording(true) }) {
                                            Text("Send")
                                        }
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { showAttachSheet = true },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Attach or Schedule",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (!showEmojiPicker) {
                                            keyboardController?.hide()
                                            showEmojiPicker = true
                                        } else {
                                            showEmojiPicker = false
                                        }
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showEmojiPicker) Icons.Rounded.Keyboard else Icons.Rounded.SentimentSatisfiedAlt,
                                        contentDescription = if (showEmojiPicker) "Keyboard" else "Emoji",
                                        tint = if (showEmojiPicker) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(21.dp)
                                            .expressiveIconBounce(trigger = showEmojiPicker)
                                    )
                                }

                                BasicTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                                    interactionSource = textFieldInteractionSource,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = FigtreeFontFamily
                                    ),
                                    singleLine = true,
                                    decorationBox = { innerTextField ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (inputText.isEmpty()) {
                                                Text(
                                                    "Message",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontFamily = FigtreeFontFamily,
                                                    fontSize = 15.sp
                                                )
                                            }
                                            innerTextField()
                                        }
                                    }
                                )

                                val availableSims = viewModel.getAvailableSims()
                                val currentSimLabel = availableSims.find { it.first == selectedSim }?.second ?: "SIM $selectedSim"

                                Surface(
                                    onClick = {
                                        val canPhone = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                                        if (!canPhone) {
                                            permissionsLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
                                        }
                                        val sims = viewModel.getAvailableSims()
                                        val nextSim = if (sims.size > 1) {
                                            val idx = sims.indexOfFirst { it.first == selectedSim }
                                            val nextIdx = (if (idx >= 0) idx + 1 else 0) % sims.size
                                            sims[nextIdx].first
                                        } else {
                                            sims.firstOrNull()?.first ?: 1
                                        }
                                        viewModel.setSelectedSim(nextSim)
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.padding(end = 6.dp).pressScale()
                                ) {
                                    Text(
                                        text = currentSimLabel,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }

                                // Send button: circle while empty, springs to a gold squircle when ready
                                val sendReady = inputText.isNotBlank()
                                val sendCorner by animateDpAsState(
                                    targetValue = if (sendReady) 18.dp else 24.dp,
                                    animationSpec = ExpressiveMotion.fastSpatial(),
                                    label = "sendCorner"
                                )
                                val sendColor by animateColorAsState(
                                    targetValue = if (sendReady) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainer,
                                    animationSpec = ExpressiveMotion.defaultEffects(),
                                    label = "sendColor"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .pressScale(scaleFactor = 0.9f)
                                        .clip(RoundedCornerShape(sendCorner.coerceAtLeast(0.dp)))
                                        .background(sendColor)
                                        .clickable {
                                            if (inputText.isNotBlank()) {
                                                val textToSend = inputText
                                                requestRoleOrSend {
                                                    viewModel.sendMessage(textToSend, chatId, address)
                                                    viewModel.clearDraft(chatId, address)
                                                    inputText = ""
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send",
                                        tint = if (sendReady) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier
                                            .size(21.dp)
                                            .expressiveIconActiveWobble(active = sendReady, activeScale = 1.12f, activeRotation = -10f)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showEmojiPicker,
                            enter = androidx.compose.animation.expandVertically(animationSpec = ExpressiveMotion.defaultSpatial()) + fadeIn(ExpressiveMotion.defaultEffects()),
                            exit = androidx.compose.animation.shrinkVertically(animationSpec = ExpressiveMotion.defaultSpatial()) + fadeOut(ExpressiveMotion.fastEffects())
                        ) {
                            BromeEmojiPicker(
                                onEmojiSelect = { emoji ->
                                    inputText += emoji
                                },
                                onBackspace = {
                                    if (inputText.isNotEmpty()) {
                                        if (inputText.length >= 2 && Character.isSurrogatePair(inputText[inputText.length - 2], inputText[inputText.length - 1])) {
                                            inputText = inputText.substring(0, inputText.length - 2)
                                        } else {
                                            inputText = inputText.substring(0, inputText.length - 1)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    pendingUrlForSafetyDialog?.let { targetUrl ->
        LinkSafetyDialog(
            url = targetUrl,
            onDismiss = { pendingUrlForSafetyDialog = null }
        )
    }

    if (showDeleteThreadDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteThreadDialog = false },
            title = { Text("Delete Conversation?") },
            text = { Text("Move all messages in this conversation to Trash?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteThreadDialog = false
                        viewModel.deleteCurrentThread()
                        BromeToast.show(context, "Moved to Trash")
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteThreadDialog = false }) { Text("Cancel") } }
        )
    }

    contextMenuMessage?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { contextMenuMessage = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = msg.body.take(60),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                listOf(
                    Triple(Icons.Rounded.ContentCopy, "Copy message") {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Message", msg.body))
                        BromeToast.show(context, "Message copied")
                    },
                    Triple(Icons.AutoMirrored.Rounded.ForwardToInbox, "Forward message") {
                        messageToForward = msg
                    },
                    Triple(Icons.Rounded.CheckCircleOutline, "Select multiple") {
                        selectedMessageIds = setOf(msg.id)
                    },
                    Triple(Icons.Rounded.DeleteOutline, "Delete message") {
                        viewModel.deleteMessages(setOf(msg.id))
                        BromeToast.show(context, "Message deleted")
                    }
                ).forEachIndexed { idx, (ic, label, act) ->
                    Surface(
                        onClick = {
                            contextMenuMessage = null
                            act()
                        },
                        shape = expressiveGroupedShape(idx, 4, outerRadius = 24.dp, innerRadius = 8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(ic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }

    messageToForward?.let { msg ->
        var fwdRecipient by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { messageToForward = null },
            title = { Text("Forward Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(msg.body.take(120), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = fwdRecipient,
                        onValueChange = { fwdRecipient = it },
                        label = { Text("Phone number") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = fwdRecipient.trim()
                        if (target.isNotBlank()) {
                            requestRoleOrSend {
                                viewModel.forwardMessageTo(target, msg.body)
                                BromeToast.show(context, "Forwarded to $target")
                            }
                            messageToForward = null
                        }
                    }
                ) { Text("Send") }
            },
            dismissButton = {
                TextButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, msg.body)
                    }
                    context.startActivity(Intent.createChooser(share, "Forward via"))
                    messageToForward = null
                }) { Text("System Share") }
            }
        )
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Attach or Schedule", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                listOf(
                    Triple(Icons.Rounded.Image, "Photo / Image") { imagePickerLauncher.launch("image/*") },
                    Triple(Icons.Rounded.AttachFile, "Document / File") { filePickerLauncher.launch(arrayOf("*/*")) },
                    Triple(Icons.Rounded.Mic, "Record Voice Note") {
                        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) startVoiceRecording() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    Triple(Icons.AutoMirrored.Rounded.ScheduleSend, "Schedule SMS") { showScheduleDialog = true }
                ).forEachIndexed { idx, (ic, title, action) ->
                    Surface(
                        onClick = {
                            showAttachSheet = false
                            action()
                        },
                        shape = expressiveGroupedShape(idx, 4, outerRadius = 24.dp, innerRadius = 8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(ic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(title, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }

    if (showScheduleDialog) {
        var schedText by remember { mutableStateOf(inputText) }
        val alarmManager = remember(context) { context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager }
        var needsExactAlarmPermission by remember {
            mutableStateOf(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    alarmManager?.canScheduleExactAlarms() == false
            )
        }
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text("Schedule Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (needsExactAlarmPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "Exact alarms permission helps scheduled SMS fire right on time.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                TextButton(
                                    onClick = {
                                        val alarmIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        runCatching { context.startActivity(alarmIntent) }
                                        needsExactAlarmPermission = alarmManager?.canScheduleExactAlarms() == false
                                    }
                                ) {
                                    Text("Allow Exact Alarms")
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = schedText,
                        onValueChange = { schedText = it },
                        label = { Text("Message text") },
                        maxLines = 3
                    )
                    Text("Pick delivery time:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "15 min" to 15 * 60 * 1000L,
                            "1 hour" to 60 * 60 * 1000L
                        ).forEach { (lbl, offset) ->
                            FilledTonalButton(onClick = {
                                if (schedText.isNotBlank()) {
                                    requestRoleOrSend {
                                        viewModel.scheduleMessage(schedText.trim(), System.currentTimeMillis() + offset, chatId, address)
                                        inputText = ""
                                        BromeToast.show(context, "Scheduled for $lbl from now")
                                    }
                                    showScheduleDialog = false
                                }
                            }) { Text(lbl, fontSize = 12.sp) }
                        }
                        FilledTonalButton(onClick = {
                            val cal = Calendar.getInstance()
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    TimePickerDialog(
                                        context,
                                        { _, h, min ->
                                            val targetCal = Calendar.getInstance().apply {
                                                set(y, m, d, h, min, 0)
                                            }
                                            val sendAt = targetCal.timeInMillis.coerceAtLeast(System.currentTimeMillis() + 60_000L)
                                            if (schedText.isNotBlank()) {
                                                requestRoleOrSend {
                                                    viewModel.scheduleMessage(schedText.trim(), sendAt, chatId, address)
                                                    inputText = ""
                                                    BromeToast.show(context, "Message scheduled")
                                                }
                                                showScheduleDialog = false
                                            }
                                        },
                                        cal.get(Calendar.HOUR_OF_DAY),
                                        cal.get(Calendar.MINUTE),
                                        false
                                    ).show()
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        }) { Text("Custom", fontSize = 12.sp) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showScheduleDialog = false }) { Text("Close") } }
        )
    }
}

private fun String.containsAny(vararg keywords: String): Boolean {
    return keywords.any { this.contains(it) }
}

fun formatMessageDateHeader(timestamp: Long): String {
    val messageCal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val nowCal = Calendar.getInstance()

    val isSameYear = messageCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
    val isSameDay = isSameYear && messageCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
    if (isSameDay) return "Today"

    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = messageCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
                      messageCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "Yesterday"

    return if (isSameYear) {
        SimpleDateFormat("MMMM d", Locale.getDefault()).format(Date(timestamp))
    } else {
        SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
    }
}

fun isSameCalendarDay(t1: Long, t2: Long): Boolean {
    val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
    val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
           c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

@Composable
private fun UnreadMessagesDivider(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            thickness = 1.dp
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .height(28.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MarkEmailUnread,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Unread messages",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            thickness = 1.dp
        )
    }
}

