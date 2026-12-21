package com.ripple.chat.ui.chat

import com.ripple.chat.ui.components.BromeHeaderIconButton
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ripple.chat.data.OtpBannerItem
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.theme.*
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtpScreen(
    otpItems: List<OtpBannerItem>,
    historyThreads: List<com.ripple.chat.data.ChatThread> = emptyList(),
    onBack: () -> Unit,
    onNavigateToChat: (Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    val otpQuad = BromeCategoryColors.getColors(SmsCategory.OTP, dark)

    var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            currentTime = System.currentTimeMillis()
        }
    }

    var usedCodeIds by remember { mutableStateOf(setOf<String>()) }
    var isCopiedHero by remember { mutableStateOf(false) }

    LaunchedEffect(isCopiedHero) {
        if (isCopiedHero) {
            delay(1200)
            isCopiedHero = false
        }
    }

    val activeUnexpired = remember(otpItems, currentTime, usedCodeIds) {
        otpItems.filter { it.id !in usedCodeIds && currentTime < it.expiresAt }
    }

    val heroItem = activeUnexpired.firstOrNull()
    val earlierItems = remember(otpItems, heroItem) {
        if (heroItem != null) otpItems.filter { it.id != heroItem.id } else otpItems
    }
    val combinedEarlier = remember(earlierItems, historyThreads, heroItem) {
        val activeThreadIds = (earlierItems.map { it.threadId } + listOfNotNull(heroItem?.threadId)).toSet()
        val historicalConverted = historyThreads
            .filter { it.threadId !in activeThreadIds }
            .take(30)
            .mapNotNull { thread ->
                val parsed = com.ripple.chat.utils.OtpParser.parseOtp(thread.body, thread.date)
                val code = parsed?.code ?: Regex("\\b\\d{4,8}\\b").find(thread.body)?.value
                if (code != null) {
                    OtpBannerItem(
                        id = "hist_${thread.threadId}_${thread.date}",
                        threadId = thread.threadId,
                        sender = thread.contactName ?: thread.address,
                        code = code,
                        expiresAt = thread.date,
                        durationMs = parsed?.durationMs ?: 0L,
                        usedDefaultExpiry = true,
                        receivedAt = thread.date,
                        fullText = thread.body
                    )
                } else null
            }
        earlierItems + historicalConverted
    }

    val bromeSettings = remember { com.ripple.chat.data.BromeSettings(context) }
    val appearance by bromeSettings.appearanceFlow.collectAsState(initial = com.ripple.chat.data.BromeAppearance())

    val otpAutoDeleteSubtitle = when (appearance.otpAutoDelete) {
        com.ripple.chat.data.OtpAutoDeleteTime.NEVER -> "Auto-delete disabled"
        else -> "Auto-clears after ${appearance.otpAutoDelete.label}"
    }
    val wellTextColor = if (dark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Box(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            com.ripple.chat.ui.components.ExpressiveScreenHeader(
                eyebrow = "VERIFICATION",
                title = "OTP Codes",
                subtitle = otpAutoDeleteSubtitle,
                onBack = onBack
            )

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // HERO CARD FOR NEWEST UNEXPIRED CODE (Individual Digit Tiles)
                if (heroItem != null) {
                    item {
                        val remainingMs = (heroItem.expiresAt - currentTime).coerceAtLeast(0L)
                        val mins = remainingMs / 60000
                        val secs = (remainingMs % 60000) / 1000
                        val timeStr = String.format(Locale.US, "%d:%02d", mins, secs)

                        Surface(
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clickable { onNavigateToChat(heroItem.threadId, heroItem.sender) }
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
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
                                            Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = heroItem.sender,
                                            fontFamily = BricolageFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Active OTP · auto-expires",
                                            fontFamily = FigtreeFontFamily,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                                        )
                                    }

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
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                            Text(
                                                text = timeStr,
                                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = wellTextColor
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                val chars = heroItem.code.trim().toList()
                                if (chars.size in 4..8) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        chars.forEach { ch ->
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                modifier = Modifier.weight(1f).height(56.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = ch.toString(),
                                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 26.sp,
                                                        color = wellTextColor
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        modifier = Modifier.fillMaxWidth().height(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = heroItem.code,
                                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 24.sp,
                                                letterSpacing = 3.sp,
                                                color = wellTextColor
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            copyToClipboard(context, heroItem.code)
                                            isCopiedHero = true
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f).height(48.dp).pressScale()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                if (isCopiedHero) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isCopiedHero) "Copied!" else "Copy code",
                                                fontFamily = FigtreeFontFamily,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            usedCodeIds = usedCodeIds + heroItem.id
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        modifier = Modifier.height(48.dp).pressScale()
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Mark used",
                                                fontFamily = FigtreeFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = wellTextColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // EARLIER TODAY / RECENT OTP MESSAGES SECTION (Segmented M3 Expressive Cards)
                if (combinedEarlier.isNotEmpty()) {
                    item {
                        Text(
                            text = if (earlierItems.isNotEmpty()) "EARLIER & RECENT OTP MESSAGES" else "RECENT OTP MESSAGES",
                            fontFamily = FigtreeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 6.dp)
                        )
                    }

                    items(combinedEarlier.size) { idx ->
                        val item = combinedEarlier[idx]
                        val isExpired = currentTime > item.expiresAt
                        val isUsed = usedCodeIds.contains(item.id)
                        val isInactive = isExpired || isUsed

                        Surface(
                            shape = expressiveGroupedShape(idx, combinedEarlier.size, outerRadius = 28.dp, innerRadius = 8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToChat(item.threadId, item.sender) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(ExpressiveShieldBadgeShape)
                                        .background(if (isInactive) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.VpnKey,
                                        contentDescription = null,
                                        tint = if (isInactive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.sender,
                                        fontFamily = BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.code,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        letterSpacing = 1.5.sp,
                                        color = if (isInactive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                        textDecoration = if (isInactive) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isUsed || isExpired) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = if (isUsed) "Used" else "Expired",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FigtreeFontFamily,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { copyToClipboard(context, item.code) },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(36.dp).pressScale()
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.ContentCopy,
                                                contentDescription = "Copy ${item.code}",
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // FOOTER LINE
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Codes are read on your phone only",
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

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("OTP Code", text)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        com.ripple.chat.ui.components.BromeToast.show(context, "Copied: $text")
    }
}
