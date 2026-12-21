package com.ripple.chat.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.ColorUtils
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.MessageDeliveryStatus
import com.ripple.chat.data.OtpBannerItem
import com.ripple.chat.data.RichAttachment
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.theme.*
import com.ripple.chat.ui.chat.HighlightedText
import com.ripple.chat.ui.chat.extractAmount
import com.ripple.chat.ui.chat.formatAmountCompact
import com.ripple.chat.ui.chat.formatTime
import kotlinx.coroutines.delay
import java.util.Locale

// ─────────────────────────────────────────────────────────────────────────────
// 1. VARIANT B DECOR BACKGROUND
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun VariantBDecorBackground(modifier: Modifier = Modifier) {
    val dark = LocalIsDarkTheme.current
    val mode = LocalThemeMode.current
    val dotColor = when (mode) {
        com.ripple.chat.data.ThemeMode.AMOLED -> Color(0xFF1F1F24).copy(alpha = 0.55f)
        com.ripple.chat.data.ThemeMode.PURE_WHITE -> Color(0xFFE0E0E5).copy(alpha = 0.55f)
        else -> if (dark) Color(0xFF3F2E29).copy(alpha = 0.5f) else Color(0xFFEBD6D0).copy(alpha = 0.6f)
    }
    val decorFlowerColor = when (mode) {
        com.ripple.chat.data.ThemeMode.AMOLED -> Color(0xFF2B1814).copy(alpha = 0.45f)
        com.ripple.chat.data.ThemeMode.PURE_WHITE -> Color(0xFFFFEAE4).copy(alpha = 0.55f)
        else -> if (dark) Color(0xFF5E3226).copy(alpha = 0.55f) else Color(0xFFFFDBD0).copy(alpha = 0.65f)
    }
    val faintCookieColor = if (dark) Color(0xFFF9E2A2).copy(alpha = 0.14f) else Color(0xFFF9E2A2).copy(alpha = 0.30f)
    val ringColor = when (mode) {
        com.ripple.chat.data.ThemeMode.AMOLED -> Color(0xFF141416)
        com.ripple.chat.data.ThemeMode.PURE_WHITE -> Color(0xFFF4F4F6)
        else -> if (dark) Color(0xFF261B18) else Color(0xFFF8EBE7)
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Dot Grid
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dotRadius = 1.dp.toPx()
            val spacing = 20.dp.toPx()
            val cols = (size.width / spacing).toInt() + 1
            val rows = (size.height / spacing).toInt() + 1

            for (i in 0..cols) {
                for (j in 0..rows) {
                    drawCircle(
                        color = dotColor,
                        radius = dotRadius,
                        center = androidx.compose.ui.geometry.Offset(i * spacing, j * spacing)
                    )
                }
            }
        }

        // Top-Left Large Decor Flower
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-40).dp, y = (-40).dp)
                .size(240.dp)
                .clip(Flower6Shape())
                .background(decorFlowerColor)
        )

        // Right Faint Yellow Cookie
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 40.dp, y = 80.dp)
                .size(180.dp)
                .clip(Cookie10Shape())
                .background(faintCookieColor)
        )

        // Bottom-Right Thick Ring
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 50.dp, y = 50.dp)
                .size(200.dp)
        ) {
            drawCircle(
                color = ringColor,
                radius = size.width / 2,
                style = Stroke(width = 26.dp.toPx())
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. VARIANT B SHAPED AVATAR
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun VariantBShapedAvatar(
    name: String,
    photoUri: String? = null,
    size: Dp = 52.dp,
    modifier: Modifier = Modifier
) {
    val (shape, accent) = remember(name) { getVariantBAvatarShapeAndAccent(name) }
    val letter = name.trim().firstOrNull()?.uppercase() ?: "?"

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(accent.container),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUri.isNullOrBlank()) {
            coil.compose.AsyncImage(
                model = photoUri,
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } else {
            Text(
                text = letter,
                color = accent.onContainer,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. VARIANT B CATEGORY TILE
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun VariantBCategoryTile(
    label: String,
    count: Int,
    icon: ImageVector,
    accentPair: VariantBAccentPair,
    cornerType: Int, // 0: TL, 1: TR, 2: BL, 3: BR
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = when (cornerType) {
        0 -> RoundedCornerShape(topStart = 36.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 12.dp)
        1 -> RoundedCornerShape(topStart = 12.dp, topEnd = 36.dp, bottomEnd = 12.dp, bottomStart = 12.dp)
        2 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 36.dp)
        else -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomEnd = 36.dp, bottomStart = 12.dp)
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = accentPair.container,
        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, accentPair.onContainer) else null,
        modifier = modifier
            .size(88.dp)
    ) {
        Box(modifier = Modifier.padding(10.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentPair.onContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .size(18.dp)
                    .align(Alignment.TopEnd)
            )

            Column(modifier = Modifier.align(Alignment.BottomStart)) {
                Text(
                    text = count.toString(),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentPair.onContainer,
                    lineHeight = 28.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentPair.onContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. VARIANT B FLOATING TOOLBAR & FAB
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun VariantBFloatingBar(
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .navigationBarsPadding(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Floating Toolbar (64dp tall, containerHigh, fully rounded)
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
            modifier = Modifier.height(64.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val items = listOf(
                    Icons.AutoMirrored.Rounded.Message to "Messages",
                    Icons.Rounded.Contacts to "Contacts"
                )

                items.forEachIndexed { index, (icon, label) ->
                    val isSelected = selectedIndex == index
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (isSelected) VariantBPeach.container else Color.Transparent)
                            .clickable { onTabSelected(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) VariantBPeach.onContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        // Separate 64dp Compose FAB on Right (Yellow, corners 26/32/26/32)
        Surface(
            onClick = onFabClick,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 32.dp, bottomEnd = 26.dp, bottomStart = 32.dp),
            color = VariantBYellow.container,
            shadowElevation = 8.dp,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "New Conversation",
                    tint = VariantBYellow.onContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. VARIANT B CHAT BUBBLE
// ─────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VariantBChatBubble(
    messageText: String,
    timeText: String,
    isSentByMe: Boolean,
    deliveryStatusText: String? = null,
    deliveryStatus: MessageDeliveryStatus? = null,
    failureReason: String? = null,
    onRetry: (() -> Unit)? = null,
    isPrevSameSender: Boolean = false,
    isNextSameSender: Boolean = false,
    onUrlClick: ((String) -> Unit)? = null,
    isSelected: Boolean = false,
    attachment: RichAttachment? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val themeConfig = LocalThemeConfig.current
    val appearance = LocalBromeAppearance.current
    val baseR = appearance.cornerRadius.coerceIn(12f, 32f).dp
    val tightR = 6.dp

    val isOutline = appearance.bubbleTheme == com.ripple.chat.data.BubbleThemeStyle.OUTLINE
    val bubbleShape = when (appearance.bubbleTheme) {
        com.ripple.chat.data.BubbleThemeStyle.ROUND -> RoundedCornerShape(baseR)
        com.ripple.chat.data.BubbleThemeStyle.FLAT -> RoundedCornerShape(8.dp)
        com.ripple.chat.data.BubbleThemeStyle.OUTLINE -> RoundedCornerShape(18.dp)
        else -> if (isSentByMe) {
            RoundedCornerShape(
                topStart = baseR,
                topEnd = if (isPrevSameSender) tightR else baseR,
                bottomEnd = if (isNextSameSender) tightR else 8.dp,
                bottomStart = baseR
            )
        } else {
            RoundedCornerShape(
                topStart = if (isPrevSameSender) tightR else baseR,
                topEnd = baseR,
                bottomEnd = baseR,
                bottomStart = if (isNextSameSender) tightR else 8.dp
            )
        }
    }

    val containerColor = when {
        isSentByMe && themeConfig?.senderBubbleColor != null -> Color(themeConfig.senderBubbleColor)
        !isSentByMe && themeConfig?.receiverBubbleColor != null -> Color(themeConfig.receiverBubbleColor)
        isSentByMe -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    val contentColor = when {
        isOutline -> if (isSentByMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        (isSentByMe && themeConfig?.senderBubbleColor != null) ||
            (!isSentByMe && themeConfig?.receiverBubbleColor != null) -> {
            if (ColorUtils.calculateLuminance(containerColor.toArgb()) > 0.45) Color(0xFF1A1412) else Color.White
        }
        isSentByMe -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val detectedOtp = remember(messageText) {
        if (!isSentByMe && (messageText.contains("OTP", true) || messageText.contains("code", true) || messageText.contains("verification", true))) {
            Regex("\\b\\d{4,8}\\b").find(messageText)?.value
        } else null
    }

    val detectedUrl = remember(messageText) {
        Regex("https?://[^\\s]+").find(messageText)?.value
    }

    var otpCopied by remember { mutableStateOf(false) }
    LaunchedEffect(otpCopied) {
        if (otpCopied) {
            delay(1800)
            otpCopied = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalAlignment = if (isSentByMe) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = bubbleShape,
            color = if (isOutline) Color.Transparent else containerColor,
            border = when {
                isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                isOutline -> BorderStroke(1.5.dp, if (isSentByMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                else -> null
            },
            modifier = Modifier
                .widthIn(max = 304.dp)
                .pressScale(scaleFactor = 0.985f)
                .then(
                    if (onLongClick != null || onClick != null) {
                        Modifier.combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongClick?.invoke()
                            }
                        )
                    } else Modifier
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                if (attachment != null) {
                    if (attachment.mimeType.startsWith("image/")) {
                        var showFullscreenImage by remember { mutableStateOf(false) }
                        val imageModel = remember(attachment.localPath) {
                            java.io.File(attachment.localPath).takeIf { it.exists() }
                                ?: android.net.Uri.parse(attachment.localPath)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 210.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showFullscreenImage = true }
                        ) {
                            coil.compose.AsyncImage(
                                model = imageModel,
                                contentDescription = attachment.displayName,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.ZoomIn,
                                        contentDescription = "View full screen",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (showFullscreenImage) {
                            var zoomScale by remember { mutableFloatStateOf(1f) }
                            var panOffset by remember { mutableStateOf(Offset.Zero) }
                            Dialog(
                                onDismissRequest = { showFullscreenImage = false },
                                properties = DialogProperties(usePlatformDefaultWidth = false)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.94f))
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onDoubleTap = {
                                                    if (zoomScale > 1.2f) {
                                                        zoomScale = 1f
                                                        panOffset = Offset.Zero
                                                    } else {
                                                        zoomScale = 2.4f
                                                    }
                                                }
                                            )
                                        }
                                        .pointerInput(Unit) {
                                            detectTransformGestures { _, pan, zoom, _ ->
                                                val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                                zoomScale = nextScale
                                                panOffset = if (nextScale <= 1.01f) {
                                                    Offset.Zero
                                                } else {
                                                    panOffset + pan
                                                }
                                            }
                                        }
                                ) {
                                    coil.compose.AsyncImage(
                                        model = imageModel,
                                        contentDescription = attachment.displayName,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = zoomScale
                                                scaleY = zoomScale
                                                translationX = panOffset.x
                                                translationY = panOffset.y
                                            }
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.55f)
                                        ) {
                                            Text(
                                                text = attachment.displayName,
                                                color = Color.White,
                                                fontFamily = FigtreeFontFamily,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .widthIn(max = 220.dp)
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                        Surface(
                                            onClick = { showFullscreenImage = false },
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.65f),
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    } else if (attachment.mimeType.startsWith("audio/")) {
                        var isPlayingAudio by remember(attachment.localPath) { mutableStateOf(false) }
                        var isPreparedAudio by remember(attachment.localPath) { mutableStateOf(false) }
                        var positionMs by remember(attachment.localPath) { mutableIntStateOf(0) }
                        var totalDurationMs by remember(attachment.localPath) {
                            mutableIntStateOf((attachment.durationSec.coerceAtLeast(1)) * 1000)
                        }
                        val player = remember(attachment.localPath) { android.media.MediaPlayer() }
                        DisposableEffect(attachment.localPath) {
                            onDispose {
                                try {
                                    if (player.isPlaying) player.stop()
                                    player.release()
                                } catch (_: Exception) {}
                            }
                        }
                        LaunchedEffect(isPlayingAudio) {
                            while (isPlayingAudio) {
                                try {
                                    if (player.isPlaying) {
                                        positionMs = player.currentPosition.coerceAtLeast(0)
                                        val d = player.duration
                                        if (d > 0) totalDurationMs = d
                                    }
                                } catch (_: Exception) {}
                                delay(120)
                            }
                        }
                        fun formatAudioSec(ms: Int): String {
                            val totalSec = (ms / 1000).coerceAtLeast(0)
                            val min = totalSec / 60
                            val sec = totalSec % 60
                            return "$min:${sec.toString().padStart(2, '0')}"
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = contentColor.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            try {
                                                if (isPlayingAudio) {
                                                    player.pause()
                                                    isPlayingAudio = false
                                                } else if (isPreparedAudio) {
                                                    player.start()
                                                    isPlayingAudio = true
                                                } else {
                                                    player.reset()
                                                    player.setDataSource(attachment.localPath)
                                                    player.prepare()
                                                    val d = player.duration
                                                    if (d > 0) totalDurationMs = d
                                                    if (positionMs in 1 until totalDurationMs) {
                                                        player.seekTo(positionMs)
                                                    }
                                                    player.setOnCompletionListener {
                                                        isPlayingAudio = false
                                                        positionMs = 0
                                                    }
                                                    isPreparedAudio = true
                                                    player.start()
                                                    isPlayingAudio = true
                                                }
                                            } catch (_: Exception) {
                                                isPlayingAudio = false
                                                isPreparedAudio = false
                                            }
                                        },
                                        shape = CircleShape,
                                        color = contentColor.copy(alpha = 0.2f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isPlayingAudio) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (isPlayingAudio) "Pause voice note" else "Play voice note",
                                                tint = contentColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Slider(
                                        value = positionMs.toFloat().coerceIn(0f, totalDurationMs.coerceAtLeast(1).toFloat()),
                                        onValueChange = { target ->
                                            positionMs = target.toInt()
                                            if (isPreparedAudio) {
                                                try { player.seekTo(positionMs) } catch (_: Exception) {}
                                            }
                                        },
                                        valueRange = 0f..totalDurationMs.coerceAtLeast(1).toFloat(),
                                        colors = SliderDefaults.colors(
                                            thumbColor = contentColor,
                                            activeTrackColor = contentColor,
                                            inactiveTrackColor = contentColor.copy(alpha = 0.28f)
                                        ),
                                        modifier = Modifier.weight(1f).height(26.dp)
                                    )
                                    Text(
                                        text = "${formatAudioSec(positionMs)}/${formatAudioSec(totalDurationMs)}",
                                        color = contentColor,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    } else {
                        Surface(
                            onClick = {
                                try {
                                    val file = java.io.File(attachment.localPath)
                                    val uri = if (file.exists()) {
                                        androidx.core.content.FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                    } else {
                                        android.net.Uri.parse(attachment.localPath)
                                    }
                                    val viewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, attachment.mimeType.ifBlank { "*/*" })
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(viewIntent)
                                } catch (_: Exception) {
                                    BromeToast.show(context, "No app available to open ${attachment.displayName}")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = contentColor.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                                Text(attachment.displayName, color = contentColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open attachment", tint = contentColor.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                if (onUrlClick != null && detectedUrl != null) {
                    MessageLinkText(
                        text = messageText,
                        textColor = contentColor,
                        linkColor = if (isSentByMe) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        onUrlClick = onUrlClick
                    )
                } else {
                    Text(
                        text = messageText,
                        color = contentColor,
                        fontFamily = FigtreeFontFamily,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    )
                }

                if (detectedOtp != null) {
                    val isDarkBubble = LocalIsDarkTheme.current
                    val wellTextColor = if (isDarkBubble) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("OTP", detectedOtp))
                            otpCopied = true
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "VERIFICATION CODE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = wellTextColor.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = detectedOtp.chunked(3).joinToString(" "),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 19.sp,
                                    letterSpacing = 2.sp,
                                    color = wellTextColor
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (otpCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy OTP",
                                        tint = MaterialTheme.colorScheme.onTertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (otpCopied) "Copied" else "Copy",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onTertiary
                                    )
                                }
                            }
                        }
                    }
                }

                if (detectedUrl != null && onUrlClick != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        onClick = { onUrlClick(detectedUrl) },
                        shape = CircleShape,
                        color = contentColor.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Inspect link safety",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = timeText,
                        fontSize = 11.sp,
                        color = contentColor.copy(alpha = 0.72f)
                    )
                    if (isSentByMe && deliveryStatus != null) {
                        val statusIcon = when (deliveryStatus) {
                            MessageDeliveryStatus.PENDING -> Icons.Rounded.Schedule
                            MessageDeliveryStatus.SENT -> Icons.Rounded.Check
                            MessageDeliveryStatus.DELIVERED -> Icons.Rounded.DoneAll
                            MessageDeliveryStatus.FAILED -> Icons.Rounded.ErrorOutline
                        }
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = deliveryStatus.name,
                            tint = if (deliveryStatus == MessageDeliveryStatus.FAILED) MaterialTheme.colorScheme.error else contentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        if (isSentByMe && deliveryStatus == MessageDeliveryStatus.FAILED && onRetry != null) {
            TextButton(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text(
                    text = failureReason ?: "Tap to retry",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 6. VARIANT B OTP BANNER CARD
// ─────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VariantBOtpBannerSection(
    items: List<OtpBannerItem>,
    dismissedIds: Set<String>,
    onDismiss: (String) -> Unit,
    onNavigateToChat: (Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentTime = rememberTicker()

    val activeItems = remember(items, dismissedIds, currentTime) {
        items.filter { item ->
            !dismissedIds.contains(item.id) && currentTime < item.expiresAt
        }
    }

    if (activeItems.isEmpty()) return

    var isExpanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = activeItems.isNotEmpty(),
        enter = expandVertically(animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f)) + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val mainItem = activeItems.first()

            VariantBOtpBannerCard(
                item = mainItem,
                currentTime = currentTime,
                extraCount = if (activeItems.size > 1) activeItems.size - 1 else 0,
                isExpanded = isExpanded,
                onToggleExpand = { isExpanded = !isExpanded },
                onDismiss = { onDismiss(mainItem.id) },
                onNavigateToChat = { onNavigateToChat(mainItem.threadId, mainItem.sender) }
            )

            if (isExpanded && activeItems.size > 1) {
                activeItems.drop(1).forEach { extraItem ->
                    VariantBOtpBannerCard(
                        item = extraItem,
                        currentTime = currentTime,
                        extraCount = 0,
                        isExpanded = false,
                        onToggleExpand = {},
                        onDismiss = { onDismiss(extraItem.id) },
                        onNavigateToChat = { onNavigateToChat(extraItem.threadId, extraItem.sender) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VariantBOtpBannerCard(
    item: OtpBannerItem,
    currentTime: Long,
    extraCount: Int,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onDismiss: () -> Unit,
    onNavigateToChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val remainingMs = remember(currentTime, item.expiresAt) {
        (item.expiresAt - currentTime).coerceAtLeast(0L)
    }

    val isExpired = remainingMs == 0L
    val isExpiringSoon = remainingMs in 1L..30_000L

    var isCopied by remember { mutableStateOf(false) }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(2000)
            isCopied = false
        }
    }

    val codeSpelledOut = remember(item.code) {
        item.code.toList().joinToString(" ")
    }

    val minutes = remainingMs / 60000
    val seconds = (remainingMs % 60000) / 1000
    val accessibilityDesc = "Verification code $codeSpelledOut, expires in $minutes minutes $seconds seconds"

    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd || dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onDismiss()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {},
        modifier = modifier
    ) {
        val isDark = LocalIsDarkTheme.current
        val wellTextColor = if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

        Surface(
            onClick = onNavigateToChat,
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .semantics { contentDescription = accessibilityDesc }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Top Row: Organic Gold Shield Badge + Sender + Live Timer Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(ExpressiveShieldBadgeShape)
                            .background(MaterialTheme.colorScheme.tertiary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier
                                .size(24.dp)
                                .expressiveIconPulse(minScale = 0.92f, maxScale = 1.09f, durationMs = 2000)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.sender,
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isExpired) "Code expired" else "Detected OTP · auto-expires",
                            fontFamily = FigtreeFontFamily,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Live Countdown Pill
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.height(36.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isExpiringSoon || isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = formatTimeRemaining(remainingMs),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = wellTextColor
                            )
                        }
                    }
                }

                // Individual Digit Tiles (matching M3 Expressive OTP card)
                Spacer(modifier = Modifier.height(14.dp))
                val chars = item.code.trim().toList()
                if (chars.size in 4..8) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        chars.forEach { ch ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = ch.toString(),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (chars.size > 6) 22.sp else 26.sp,
                                        color = wellTextColor,
                                        textDecoration = if (isExpired) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = item.code,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                letterSpacing = 3.sp,
                                color = wellTextColor,
                                textDecoration = if (isExpired) TextDecoration.LineThrough else TextDecoration.None
                            )
                        }
                    }
                }

                // Bottom Action Row: Full-width Copy Code pill + 48dp Dismiss squircle
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            if (!isExpired) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copyOtpToClipboard(context, item.code)
                                isCopied = true
                            }
                        },
                        shape = CircleShape,
                        color = if (isExpired) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .pressScale()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = "Copy OTP",
                                tint = if (isExpired) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isExpired -> "Code expired"
                                    isCopied -> "Copied!"
                                    else -> "Copy code"
                                },
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = if (isExpired) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    if (extraCount > 0) {
                        Surface(
                            onClick = onToggleExpand,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier.height(48.dp).pressScale()
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isExpanded) "Less" else "+$extraCount",
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = wellTextColor
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = wellTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberTicker(): Long {
    var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            currentTime = System.currentTimeMillis()
        }
    }
    return currentTime
}

private fun formatTimeRemaining(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return if (min >= 60) {
        val hrs = min / 60
        val mins = min % 60
        "${hrs}h ${mins}m"
    } else {
        String.format(Locale.US, "%d:%02d", min, sec)
    }
}

private fun copyOtpToClipboard(context: Context, code: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("OTP Code", code)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }

    clipboard.setPrimaryClip(clip)

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        BromeToast.show(context, "OTP $code copied")
    }
}
