package com.ripple.chat.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import android.provider.Telephony
import com.ripple.chat.R
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.MessageDeliveryStatus
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.theme.*
import com.ripple.chat.ui.AppStrings
import com.ripple.chat.ui.chat.extractAmount
import com.ripple.chat.ui.chat.formatAmountCompact
import com.ripple.chat.ui.chat.formatTime
import kotlinx.coroutines.delay

fun userProfileIconForKey(key: String): ImageVector? = when (key.uppercase()) {
    "PERSON" -> Icons.Rounded.Person
    "FACE" -> Icons.Rounded.SentimentSatisfiedAlt
    "BOLT" -> Icons.Rounded.Bolt
    "SPARKLES" -> Icons.Rounded.AutoAwesome
    "STAR" -> Icons.Rounded.Star
    "PETS" -> Icons.Rounded.Pets
    "ROCKET" -> Icons.Rounded.RocketLaunch
    "PALETTE" -> Icons.Rounded.Palette
    else -> null
}

// ─────────────────────────────────────────────────────────────────────────────
// 1. TOP ROW: M3 EXPRESSIVE HEADER ("BROME MESSAGES / Inbox" + Search & Profile)
// ─────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TideTopBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onTrashClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onThemesClick: (() -> Unit)? = null,
    onFinanceClick: (() -> Unit)? = null,
    onArchiveClick: (() -> Unit)? = null,
    onContactsClick: (() -> Unit)? = null,
    onProfileClick: (() -> Unit)? = null,
    onAiCleanupClick: (() -> Unit)? = null,
    aiCleanupCount: Int = 0,
    unreadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appearance = LocalBromeAppearance.current
    val hintText = appearance.searchHintText.ifBlank { "Search words, ₹500, unread, from..." }
    val userProfileState by com.ripple.chat.data.UserProfileManager.getProfileFlow(context).collectAsState()
    val userProfile = userProfileState ?: com.ripple.chat.data.UserProfile()
    var isSearchExpanded by remember { mutableStateOf(false) }
    val showSearchBar = isSearchExpanded || searchQuery.isNotEmpty()
    var showProfileSheet by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Expressive Top App Bar ("BROME MESSAGES / Inbox" + Search Squircle & Profile Circle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 2.dp, top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "BROME MESSAGES",
                    fontFamily = FigtreeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Inbox",
                    fontFamily = BricolageFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 44.sp,
                    lineHeight = 50.sp,
                    letterSpacing = (-1).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                val searchSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        if (showSearchBar && searchQuery.isNotEmpty()) {
                            onSearchChange("")
                        }
                        isSearchExpanded = !isSearchExpanded
                    },
                    interactionSource = searchSource,
                    shape = rememberPressedCornerShape(searchSource, rest = 18.dp, pressed = 24.dp),
                    color = if (showSearchBar) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(48.dp).pressScale()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = if (showSearchBar) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(22.dp)
                                .expressiveIconBounce(trigger = showSearchBar)
                        )
                    }
                }

                if (onAiCleanupClick != null) {
                    val aiSource = remember { MutableInteractionSource() }
                    Surface(
                        onClick = onAiCleanupClick,
                        interactionSource = aiSource,
                        shape = rememberPressedCornerShape(aiSource, rest = 18.dp, pressed = 24.dp),
                        color = if (aiCleanupCount > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(48.dp).pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "AI Search & Cleanup",
                                tint = if (aiCleanupCount > 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .size(21.dp)
                                    .expressiveIconPulse(enabled = aiCleanupCount > 0, durationMs = 2000)
                            )
                            if (aiCleanupCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .pressScale()
                        .combinedClickable(
                            onClick = { showProfileSheet = true },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTrashClick()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val profileIcon = userProfileIconForKey(userProfile.avatarIconKey)
                    when {
                        !userProfile.avatarPhotoPath.isNullOrBlank() -> {
                            coil.compose.AsyncImage(
                                model = userProfile.avatarPhotoPath,
                                contentDescription = userProfile.displayName,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        profileIcon != null -> {
                            Icon(
                                imageVector = profileIcon,
                                contentDescription = userProfile.displayName,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        else -> {
                            Text(
                                text = userProfile.initials,
                                fontFamily = BricolageFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Expressive Search Pill
        AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically(animationSpec = ExpressiveMotion.defaultSpatial()) + fadeIn(),
            exit = shrinkVertically(animationSpec = ExpressiveMotion.defaultSpatial()) + fadeOut()
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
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
                                text = hintText,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                fontFamily = FigtreeFontFamily,
                                fontSize = 14.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = FigtreeFontFamily,
                                fontSize = 14.sp
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable {
                                onSearchChange("")
                                isSearchExpanded = false
                            }
                    )
                }
            }
        }
    }

    if (showProfileSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            val menuItems = buildList {
                if (onArchiveClick != null) {
                    add(Triple(Icons.Rounded.Archive, "Archived Messages", onArchiveClick))
                }
                if (onContactsClick != null) {
                    add(Triple(Icons.Rounded.Contacts, "Contacts Directory", onContactsClick))
                }
                add(Triple(Icons.Rounded.DeleteOutline, "Recycle Bin / Trash", onTrashClick))
                if (onFinanceClick != null) {
                    add(Triple(Icons.Rounded.AccountBalanceWallet, "Finance Ledger", onFinanceClick))
                }
                if (onProfileClick != null) {
                    add(Triple(Icons.Rounded.Person, "My Profile", onProfileClick))
                }
                add(Triple(Icons.Rounded.Tune, "Settings & Appearance", onSettingsClick))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        val sheetIcon = userProfileIconForKey(userProfile.avatarIconKey)
                        when {
                            !userProfile.avatarPhotoPath.isNullOrBlank() -> {
                                coil.compose.AsyncImage(
                                    model = userProfile.avatarPhotoPath,
                                    contentDescription = userProfile.displayName,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            sheetIcon != null -> {
                                Icon(
                                    imageVector = sheetIcon,
                                    contentDescription = userProfile.displayName,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            else -> {
                                Text(
                                    text = userProfile.initials,
                                    fontFamily = BricolageFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                    Column {
                        Text(
                            text = userProfile.displayName,
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = userProfile.profileLink.ifBlank { userProfile.phoneOrBio.ifBlank { "Quick navigation & mailbox tools" } },
                            fontFamily = FigtreeFontFamily,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    menuItems.forEachIndexed { idx, (icon, label, action) ->
                        Surface(
                            onClick = {
                                showProfileSheet = false
                                action()
                            },
                            shape = expressiveGroupedShape(idx, menuItems.size, outerRadius = 24.dp, innerRadius = 8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().pressScale(scaleFactor = 0.98f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = label,
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1A. SHARED M3 EXPRESSIVE SCREEN HEADER FOR SECONDARY SCREENS
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun ExpressiveScreenHeader(
    eyebrow: String,
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onBack != null) {
            BromeHeaderIconButton(
                onClick = onBack,
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = eyebrow.uppercase(),
                fontFamily = FigtreeFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.8.sp,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                fontFamily = BricolageFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 34.sp,
                lineHeight = 40.sp,
                letterSpacing = (-0.8).sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontFamily = FigtreeFontFamily,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1B. SELECTION MODE TOP BAR
// ─────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TideSelectionTopBar(
    selectedCount: Int,
    isAllSelected: Boolean = false,
    onCloseClick: () -> Unit,
    onSelectAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val appearance = com.ripple.chat.theme.LocalBromeAppearance.current
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCloseClick()
            },
            shape = RoundedCornerShape(appearance.cornerRadius.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .size(52.dp)
                .pressScale()
                .semantics {
                    role = Role.Button
                    contentDescription = "Exit Selection"
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Exit Selection",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = "$selectedCount selected",
            fontFamily = BricolageFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
            }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. EXPRESSIVE CATEGORY PILL CHIPS (MATCHING MOCKUP #category-pills)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun TideCategoryGrid(
    counts: Map<String, Int>,
    selectedCategoryKey: String?,
    onCategoryClick: (String?) -> Unit,
    dimmed: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val themeConfig = com.ripple.chat.theme.LocalThemeConfig.current
    val appearance = com.ripple.chat.theme.LocalBromeAppearance.current
    val isDark = LocalIsDarkTheme.current

    val categoryOrder = themeConfig?.categoryOrder ?: com.ripple.chat.data.ThemeSettings.DEFAULT_CATEGORY_ORDER
    val enabledKeys = themeConfig?.enabledCategories ?: com.ripple.chat.data.ThemeSettings.DEFAULT_CATEGORIES
    val customCatsMap = remember(themeConfig?.customCategories) {
        themeConfig?.customCategories?.associateBy { it.id } ?: emptyMap()
    }

    val filteredCategories = remember(categoryOrder, enabledKeys) {
        categoryOrder.filter { enabledKeys.contains(it) && it != "UNREAD" }
    }

    val allChipCount = counts["ALL"] ?: (counts["UNREAD"] ?: 0)
    val inactiveBadgeBg = if (isDark) ChipMutedBgDark else MaterialTheme.colorScheme.surfaceContainerHighest

    val useGridLayout = appearance.categoryGridRows > 2 || appearance.categoryGridColumns > 2
    if (useGridLayout) {
        val cols = appearance.categoryGridColumns.coerceIn(2, 4)
        val chipEntries: List<Pair<String?, Pair<String, Int>>> = buildList {
            add(null to ("All" to allChipCount))
            filteredCategories.forEach { catKey ->
                val customCat = customCatsMap[catKey]
                add(catKey to ((customCat?.name ?: AppStrings.categoryName(catKey)) to (counts[catKey] ?: 0)))
            }
        }
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .graphicsLayer { alpha = if (dimmed) 0.4f else 1f },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chipEntries.take(cols * appearance.categoryGridRows).chunked(cols).forEach { rowEntries ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowEntries.forEach { (catKey, pair) ->
                        val (catName, cnt) = pair
                        val isSelected = if (catKey == null) selectedCategoryKey == null else selectedCategoryKey == catKey
                        Surface(
                            onClick = {
                                if (!dimmed) {
                                    if (catKey == null) onCategoryClick(null)
                                    else onCategoryClick(if (isSelected) null else catKey)
                                }
                            },
                            shape = CircleShape,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.weight(1f).height(38.dp).then(if (!dimmed) Modifier.pressScale() else Modifier)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = catName,
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary
                                )
                                if (cnt > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = cnt.toString(),
                                        fontFamily = FigtreeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                    repeat(cols - rowEntries.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        return
    }

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (dimmed) 0.4f else 1f },
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // "All" pill chip
        item(key = "ALL") {
            val isAllSelected = selectedCategoryKey == null
            Surface(
                onClick = { if (!dimmed) onCategoryClick(null) },
                shape = CircleShape,
                color = if (isAllSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = if (isAllSelected) 2.dp else 0.dp,
                modifier = Modifier
                    .height(40.dp)
                    .then(if (!dimmed) Modifier.pressScale() else Modifier)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "All",
                        fontFamily = FigtreeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (isAllSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary
                    )
                    if (allChipCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = if (isAllSelected) MaterialTheme.colorScheme.onPrimary else inactiveBadgeBg,
                            modifier = Modifier.height(22.dp).defaultMinSize(minWidth = 22.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = allChipCount.toString(),
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isAllSelected) {
                                        if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                    } else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        items(filteredCategories, key = { it }) { catKey ->
            val isSelected = selectedCategoryKey == catKey
            val customCat = customCatsMap[catKey]
            val count = counts[catKey] ?: 0
            val catName = customCat?.name ?: AppStrings.categoryName(catKey)

            Surface(
                onClick = {
                    if (!dimmed) {
                        onCategoryClick(if (isSelected) null else catKey)
                    }
                },
                shape = CircleShape,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = if (isSelected) 2.dp else 0.dp,
                modifier = Modifier
                    .height(40.dp)
                    .then(if (!dimmed) Modifier.pressScale() else Modifier)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = catName,
                        fontFamily = FigtreeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        softWrap = false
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
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isSelected) {
                                        if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                    } else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. MESSAGE CARD (MATCHING MOCKUP M3 EXPRESSIVE SEGMENTED GROUP ROW)
// ─────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TideMessageRow(
    thread: ChatThread,
    index: Int,
    searchQuery: String,
    isSelected: Boolean = false,
    isStarred: Boolean = false,
    isUnreadTab: Boolean = false,
    draftText: String? = null,
    hasScheduled: Boolean = false,
    isMuted: Boolean = false,
    itemShape: Shape = RoundedCornerShape(26.dp),
    isActionsRevealed: Boolean = false,
    onToggleRevealActions: (Boolean) -> Unit = {},
    onAvatarClick: (() -> Unit)? = null,
    onAvatarLongClick: (() -> Unit)? = null,
    onQuickArchive: (() -> Unit)? = null,
    onQuickStar: (() -> Unit)? = null,
    onQuickDelete: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val appearance = LocalBromeAppearance.current
    val effectiveRowShape = if (appearance.keepOneSharpCorner) {
        getTideCornerShape(index, baseRadius = appearance.cornerRadius.coerceIn(14f, 32f).dp, keepOneSharp = true)
    } else {
        itemShape
    }
    val isUnread = !thread.read
    val displayName = thread.contactName ?: thread.address
    val bodyText = thread.body

    val avatarShape = remember(index) {
        when (index % 4) {
            0 -> CircleShape
            1 -> RoundedCornerShape(18.dp)
            2 -> ExpressiveDiagonalLeafShape
            else -> ExpressiveOrganicEggShape
        }
    }

    val (avatarBg, avatarFg) = when (index % 4) {
        0 -> Pair(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        1 -> Pair(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        2 -> Pair(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        else -> Pair(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
    }

    val isVerifiedSender = thread.category in setOf(
        SmsCategory.FINANCE,
        SmsCategory.OTP,
        SmsCategory.PROMOTIONAL,
        SmsCategory.SHOPPING,
        SmsCategory.TICKETS
    )

    val cardBgTarget = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val cardBg by animateColorAsState(
        targetValue = cardBgTarget,
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "rowContainer"
    )

    val cardBorder = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    val hasQuickTray = onQuickArchive != null || onQuickStar != null || onQuickDelete != null
    val showTray = isActionsRevealed && !isSelected && hasQuickTray
    val slideOffsetDp by animateDpAsState(
        targetValue = if (showTray) (-156).dp else 0.dp,
        animationSpec = ExpressiveMotion.defaultSpatial(),
        label = "rowRevealSlide"
    )
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { slideOffsetDp.toPx().roundToInt() }

    Box(
        modifier = modifier.fillMaxWidth()
    ) {
        if (hasQuickTray && (showTray || slideOffsetDp < (-4).dp)) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onQuickArchive != null) {
                    Surface(
                        onClick = {
                            onToggleRevealActions(false)
                            onQuickArchive()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(44.dp).pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Archive,
                                contentDescription = "Archive",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp).expressiveIconBounce(trigger = showTray)
                            )
                        }
                    }
                }
                if (onQuickStar != null) {
                    Surface(
                        onClick = {
                            onToggleRevealActions(false)
                            onQuickStar()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp).pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = if (isStarred) "Unstar" else "Star",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp).expressiveIconBounce(trigger = showTray)
                            )
                        }
                    }
                }
                if (onQuickDelete != null) {
                    Surface(
                        onClick = {
                            onToggleRevealActions(false)
                            onQuickDelete()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(44.dp).pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp).expressiveIconBounce(trigger = showTray)
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = effectiveRowShape,
            color = cardBg,
            border = cardBorder,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .offset { IntOffset(slideOffsetPx, 0) }
                .pressScale()
                .combinedClickable(
                    onClick = {
                        if (isActionsRevealed) onToggleRevealActions(false)
                        else onClick()
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (hasQuickTray && !isSelected) {
                            onToggleRevealActions(!isActionsRevealed)
                        } else {
                            onLongClick()
                        }
                    }
                )
                .semantics {
                    this.contentDescription = "Message from $displayName"
                    this.customActions = listOf(
                        CustomAccessibilityAction("Select") { onLongClick(); true }
                    )
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 52dp Expressive Shape Avatar: Single Tap -> Profile Card, Long Press -> Multi-Select
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .combinedClickable(
                            onClick = {
                                if (isActionsRevealed) {
                                    onToggleRevealActions(false)
                                } else if (onAvatarClick != null && !isSelected) {
                                    onAvatarClick()
                                } else {
                                    onClick()
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (onAvatarLongClick != null) onAvatarLongClick() else onLongClick()
                            }
                        )
                ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(avatarShape)
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else avatarBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    } else if (!thread.contactPhotoUri.isNullOrBlank()) {
                        coil.compose.AsyncImage(
                            model = thread.contactPhotoUri,
                            contentDescription = displayName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    } else {
                        val initial = remember(displayName) {
                            displayName.trim()
                                .firstOrNull { it.isLetterOrDigit() }
                                ?.uppercase()
                                ?: "?"
                        }
                        Text(
                            text = initial,
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = avatarFg
                        )
                    }
                }

                if (isStarred && !isSelected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .size(20.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = 2.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(11.dp).rotate(45f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                // Row 1: Sender Name + Verified check + Timestamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Text(
                            text = displayName,
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isVerifiedSender) {
                            val isDarkRow = LocalIsDarkTheme.current
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(if (isDarkRow) VerifiedGreen else VerifiedGreenLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Verified sender",
                                    tint = if (isDarkRow) OnVerifiedGreen else OnVerifiedGreenLight,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                        if (isMuted) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = "Muted",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hasScheduled) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.height(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = "Scheduled",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "Scheduled",
                                        fontFamily = FigtreeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                        Text(
                            text = formatTime(thread.date),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FigtreeFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Row 2: Clean single-line preview + Unread count badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isOutgoing = thread.lastMessageIsFromMe || thread.type != Telephony.Sms.MESSAGE_TYPE_INBOX
                    val hasDraft = !draftText.isNullOrBlank()
                    val displayPreview = when {
                        hasDraft -> "Draft: $draftText"
                        isOutgoing -> "You: $bodyText"
                        else -> bodyText
                    }

                    Text(
                        text = displayPreview,
                        fontFamily = FigtreeFontFamily,
                        fontWeight = if (isUnread || hasDraft) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 14.sp,
                        color = when {
                            hasDraft -> MaterialTheme.colorScheme.primary
                            isUnread -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (isUnread) {
                        Spacer(modifier = Modifier.width(10.dp))
                        val countText = if (thread.unreadCount > 99) "99+" else if (thread.unreadCount > 0) "${thread.unreadCount}" else "1"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.height(24.dp).defaultMinSize(minWidth = 24.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = countText,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontFamily = FigtreeFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. FLOATING SELECTION ACTION BAR (PART 1)
// ─────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TideSelectionIconButton(
    icon: ImageVector,
    contentDescription: String,
    tooltipText: String,
    containerColor: Color,
    contentColor: Color,
    buttonSize: Dp,
    buttonWidth: Dp = buttonSize,
    iconSize: Dp = 24.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tooltipState = rememberTooltipState()
    val haptic = LocalHapticFeedback.current

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip {
                Text(
                    text = tooltipText,
                    fontFamily = FigtreeFontFamily,
                    fontSize = 12.sp
                )
            }
        },
        state = tooltipState
    ) {
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            shape = CircleShape,
            color = containerColor,
            modifier = modifier
                .size(width = buttonWidth, height = buttonSize)
                .minimumInteractiveComponentSize()
                .pressScale()
                .semantics {
                    role = Role.Button
                    this.contentDescription = contentDescription
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = icon,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(200)) + scaleIn(initialScale = 0.85f, animationSpec = tween(200)))
                            .togetherWith(fadeOut(animationSpec = tween(200)) + scaleOut(targetScale = 0.85f, animationSpec = tween(200)))
                    },
                    label = "SelectionBarIconTransition"
                ) { currentIcon ->
                    Icon(
                        imageVector = currentIcon,
                        contentDescription = contentDescription,
                        tint = contentColor,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
    }
}

@Composable
fun DeleteConfirmationDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Delete $count conversations?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = "These conversations will be moved to the recycle bin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp).pressScale()
            ) {
                Text(
                    text = "Delete",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(
                    text = "Cancel",
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. FLOATING SELECTION ACTION BAR (ICON-ONLY WITH SELECT ALL / DESELECT ALL)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun TideSelectionActionBar(
    selectedCount: Int,
    isAllSelected: Boolean,
    onSelectAllToggle: () -> Unit,
    allStarred: Boolean,
    isArchiveScreen: Boolean = false,
    isStarredScreen: Boolean = false,
    isSpamTab: Boolean = false,
    hasUnreadSelected: Boolean = false,
    onMarkReadClick: (() -> Unit)? = null,
    onMarkUnreadClick: (() -> Unit)? = null,
    onNotSpamClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
    onStarClick: () -> Unit,
    onArchiveClick: () -> Unit,
    onOverflowClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val appearance = com.ripple.chat.theme.LocalBromeAppearance.current
    val themeConfig = com.ripple.chat.theme.LocalThemeConfig.current
    val themeStrokeColor = if (themeConfig?.useDynamicColor == false && themeConfig.customSeedColor != 0) {
        Color(themeConfig.customSeedColor)
    } else {
        MaterialTheme.colorScheme.primary
    }
    val scale = appearance.selectionBarScale.coerceIn(0.70f, 1.0f)
    val t = ((scale - 0.70f) / 0.30f).coerceIn(0f, 1f)

    // Bar height does not reduce - stays constant at 68dp with CircleShape pill shape
    val barHeight = 68.dp

    // As scale reduces: buttons shrink, gaps reduce, icons shrink, shrinking horizontally towards center
    val buttonSize = (38f + 12f * t).dp
    val extraPillWidth = (12f + 8f * t).dp
    val pillWidth = buttonSize + extraPillWidth
    val gap = (3f + 5f * t).dp
    val horizontalPadding = (6f + 4f * t).dp
    val iconSize = (16f + 8f * t).dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.5.dp, themeStrokeColor.copy(alpha = 0.75f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .height(barHeight)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                }
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = horizontalPadding, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Select all / Deselect all
                val selectAllIcon = if (isAllSelected) Icons.Rounded.Deselect else Icons.Rounded.SelectAll
                val selectAllLabel = if (isAllSelected) "Deselect all" else "Select all"
                TideSelectionIconButton(
                    icon = selectAllIcon,
                    contentDescription = selectAllLabel,
                    tooltipText = selectAllLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    buttonSize = buttonSize,
                    iconSize = iconSize,
                    onClick = onSelectAllToggle
                )

                // 2. Mark read / unread
                val isMarkReadAction = hasUnreadSelected
                val readIcon = if (isMarkReadAction) Icons.Rounded.MarkEmailRead else Icons.Rounded.MarkEmailUnread
                val readLabel = if (isMarkReadAction) "Mark as read" else "Mark as unread"
                TideSelectionIconButton(
                    icon = readIcon,
                    contentDescription = readLabel,
                    tooltipText = readLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    buttonSize = buttonSize,
                    iconSize = iconSize,
                    onClick = {
                        if (isMarkReadAction) onMarkReadClick?.invoke() else onMarkUnreadClick?.invoke()
                    }
                )

                // 3. Star / Unstar
                val isStarred = allStarred || isStarredScreen
                val starIcon = if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline
                val starLabel = if (isStarred) "Unstar" else "Star"
                val starContentColor = if (isStarred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                TideSelectionIconButton(
                    icon = starIcon,
                    contentDescription = starLabel,
                    tooltipText = starLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = starContentColor,
                    buttonSize = buttonSize,
                    iconSize = iconSize,
                    onClick = onStarClick
                )

                // 4. Archive / Unarchive (Primary pill action, slightly wider)
                val archiveIcon = when {
                    isSpamTab -> Icons.Rounded.CheckCircle
                    isArchiveScreen -> Icons.Rounded.Unarchive
                    else -> Icons.Rounded.Archive
                }
                val archiveLabel = when {
                    isSpamTab -> "Not spam"
                    isArchiveScreen -> "Unarchive"
                    else -> "Archive"
                }
                TideSelectionIconButton(
                    icon = archiveIcon,
                    contentDescription = archiveLabel,
                    tooltipText = archiveLabel,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    buttonSize = buttonSize,
                    buttonWidth = pillWidth,
                    iconSize = iconSize,
                    onClick = {
                        if (isSpamTab) onNotSpamClick?.invoke() ?: onArchiveClick() else onArchiveClick()
                    }
                )

                // 5. Delete (Red error container circle)
                TideSelectionIconButton(
                    icon = Icons.Rounded.Delete,
                    contentDescription = "Delete",
                    tooltipText = "Delete",
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    buttonSize = buttonSize,
                    iconSize = iconSize,
                    onClick = { onDeleteClick?.invoke() }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. UNDO SNACKBAR

// ─────────────────────────────────────────────────────────────────────────────
// 5. UNDO SNACKBAR
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun TideUndoSnackbar(
    message: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalBromeAppearance.current
    val corner = appearance.cornerRadius.coerceIn(14f, 28f).dp
    Surface(
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(58.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = FigtreeFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Surface(
                onClick = onUndo,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(36.dp).pressScale()
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Undo",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontFamily = FigtreeFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 6. SLEEK SPAM STRIP
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun TideSpamStrip(
    blockedCount: Int = 9,
    onReviewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (blockedCount == 1) "1 spam message filtered" else "$blockedCount spam messages filtered",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FigtreeFontFamily,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                onClick = onReviewClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.height(34.dp).pressScale()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Review",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FigtreeFontFamily,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 7. FLOATING PILL NAV BAR + SEPARATE SQUIRCLE COMPOSE FAB (MATCHING MOCKUP)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun TideFloatingNavAndFab(
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    onComposeClick: () -> Unit,
    unreadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val appearance = LocalBromeAppearance.current
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val navBarHeight = when (appearance.navPillHeight) {
        com.ripple.chat.data.NavPillHeight.COMPACT -> 60.dp
        com.ripple.chat.data.NavPillHeight.LARGE -> 80.dp
        else -> 72.dp
    }
    val fabSize = when (appearance.fabSize) {
        com.ripple.chat.data.FabSize.SMALL -> 60.dp
        com.ripple.chat.data.FabSize.LARGE -> 80.dp
        else -> 72.dp
    }
    val navItems = remember {
        listOf(
            Icons.Rounded.ChatBubble to R.string.nav_messages,
            Icons.Rounded.Contacts to null,
            Icons.Rounded.CreditCard to null,
            Icons.Rounded.Star to R.string.nav_starred,
            Icons.Rounded.Tune to R.string.settings_title
        )
    }
    val navLabels = listOf(
        stringResource(R.string.nav_messages),
        "Contacts",
        "Finance Ledger",
        stringResource(R.string.nav_starred),
        stringResource(R.string.settings_title)
    )

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (appearance.liquidGlassEnabled) {
                // Floating Liquid Glass Pill Navigation Bar (ported from QWEA0/Liquid-Glass-Android)
                val pillCornerDp = navBarHeight.value * 0.5f
                var isDraggingTab by remember { mutableStateOf(false) }
                var dragTabFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
                var pillTouchPos by remember { mutableStateOf(Offset.Zero) }
                var pillIsPressed by remember { mutableStateOf(false) }
                val dropletPos = remember { Animatable(selectedIndex.toFloat()) }
                val stretchPulse = remember { Animatable(0f) }
                var currentStretchAmp by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(selectedIndex) {
                    if (!isDraggingTab) {
                        val dist = abs(selectedIndex - dropletPos.value)
                        currentStretchAmp = (0.22f * min(1f, dist / 3f)).coerceIn(0f, 0.22f)
                        launch {
                            dropletPos.animateTo(
                                targetValue = selectedIndex.toFloat(),
                                animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f)
                            )
                        }
                        if (dist > 0.05f) {
                            stretchPulse.snapTo(0f)
                            stretchPulse.animateTo(1f, animationSpec = tween(380))
                            stretchPulse.snapTo(0f)
                        }
                    }
                }

                val dragScale by animateFloatAsState(
                    targetValue = if (isDraggingTab) 1.06f else 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                    label = "dropletDragScale"
                )
                val pressProgress by animateFloatAsState(
                    targetValue = if (pillIsPressed || isDraggingTab) 1f else 0f,
                    animationSpec = ExpressiveMotion.defaultEffects(),
                    label = "pillPressProgress"
                )
                val pulseWave = sin(PI.toFloat() * min(stretchPulse.value * 1.15f, 1f))
                val dropletScaleX = if (isDraggingTab) dragScale else 1f + currentStretchAmp * pulseWave
                val dropletScaleY = if (isDraggingTab) dragScale else 1f - currentStretchAmp * 0.55f * pulseWave

                val primaryColor = MaterialTheme.colorScheme.primary
                val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer
                val richAccentTint = if (isDark) {
                    Color(ColorUtils.blendARGB(primaryContainerColor.toArgb(), primaryColor.toArgb(), 0.48f))
                } else {
                    primaryColor
                }
                val pillTint = richAccentTint.copy(alpha = if (isDark) 0.24f else 0.16f)
                val visualActiveIndex = if (isDraggingTab) {
                    dragTabFraction.roundToInt().coerceIn(0, navItems.lastIndex)
                } else {
                    selectedIndex
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(navBarHeight)
                        .shadow(elevation = 14.dp, shape = CircleShape, clip = false)
                        .liquidGlassLensSurface(
                            cornerRadiiDp = floatArrayOf(pillCornerDp, pillCornerDp, pillCornerDp, pillCornerDp),
                            tintColor = pillTint,
                            glassTint = richAccentTint.copy(alpha = if (isDark) 0.34f else 0.26f),
                            adaptiveTint = false,
                            blurRadiusDp = 20f,
                            refractDp = 16f,
                            dispersion = 0.06f,
                            specStrength = 0.96f,
                            dimAmount = if (isDark) 0.10f else 0.01f,
                            satFactor = 1.32f,
                            pressProgress = pressProgress,
                            touchPosPx = pillTouchPos,
                            touchAmp = if (pillIsPressed || isDraggingTab) 0.75f else 0f,
                            isDark = isDark
                        )
                        .pointerInput(navItems.size) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull()
                                    if (change != null) {
                                        pillTouchPos = change.position
                                        pillIsPressed = change.pressed
                                    } else {
                                        pillIsPressed = false
                                    }
                                }
                            }
                        }
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 5.dp)
                    ) {
                        val tabCount = navItems.size
                        val slotWidth = maxWidth / tabCount
                        val slotWidthPx = with(density) { slotWidth.toPx() }.coerceAtLeast(1f)
                        val padPx = with(density) { 5.dp.toPx() }
                        val dropletHeight = (navBarHeight - 10.dp).coerceAtLeast(44.dp)
                        val dropletCornerDp = dropletHeight.value * 0.5f
                        val scope = rememberCoroutineScope()

                        // Moving Liquid Glass Droplet Indicator behind icons (stronger wallpaper/seed accent tint)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset {
                                    val clamped = dropletPos.value.coerceIn(0f, (tabCount - 1).toFloat())
                                    IntOffset(x = (clamped * slotWidthPx).roundToInt(), y = 0)
                                }
                                .width(slotWidth)
                                .height(dropletHeight)
                                .graphicsLayer {
                                    scaleX = dropletScaleX
                                    scaleY = dropletScaleY
                                }
                                .liquidGlassLensSurface(
                                    cornerRadiiDp = floatArrayOf(dropletCornerDp, dropletCornerDp, dropletCornerDp, dropletCornerDp),
                                    tintColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.18f),
                                    glassTint = richAccentTint.copy(alpha = if (isDark) 0.56f else 0.44f),
                                    adaptiveTint = false,
                                    blurRadiusDp = 12f,
                                    refractDp = 18f,
                                    dispersion = 0.065f,
                                    specStrength = 0.98f,
                                    dimAmount = if (isDark) 0.04f else 0.0f,
                                    satFactor = 1.44f,
                                    pressProgress = pressProgress,
                                    touchPosPx = pillTouchPos,
                                    touchAmp = if (pillIsPressed || isDraggingTab) 0.55f else 0f,
                                    isDark = isDark
                                )
                                .clip(CircleShape)
                                .border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isDark) 0.52f else 0.85f),
                                            Color.White.copy(alpha = if (isDark) 0.14f else 0.28f),
                                            Color.White.copy(alpha = if (isDark) 0.34f else 0.55f)
                                        )
                                    ),
                                    shape = CircleShape
                                )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(tabCount, slotWidthPx) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { startOffset ->
                                            isDraggingTab = true
                                            val initial = ((startOffset.x - padPx) / slotWidthPx)
                                                .coerceIn(0f, (tabCount - 1).toFloat())
                                            dragTabFraction = initial
                                            scope.launch { dropletPos.snapTo(initial) }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            pillTouchPos = change.position
                                            val next = (dragTabFraction + dragAmount / slotWidthPx)
                                                .coerceIn(0f, (tabCount - 1).toFloat())
                                            dragTabFraction = next
                                            scope.launch { dropletPos.snapTo(next) }
                                        },
                                        onDragEnd = {
                                            val target = dragTabFraction.roundToInt().coerceIn(0, tabCount - 1)
                                            isDraggingTab = false
                                            onTabSelected(target)
                                            scope.launch {
                                                dropletPos.animateTo(
                                                    targetValue = target.toFloat(),
                                                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f)
                                                )
                                            }
                                        },
                                        onDragCancel = {
                                            isDraggingTab = false
                                            scope.launch {
                                                dropletPos.animateTo(
                                                    targetValue = selectedIndex.toFloat(),
                                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)
                                                )
                                            }
                                        }
                                    )
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            navItems.forEachIndexed { index, (icon, _) ->
                                val isSelected = visualActiveIndex == index
                                val activeContent = if (isDark || ColorUtils.calculateLuminance(richAccentTint.toArgb()) < 0.36) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                                val inactiveContent = if (isDark) Color.White.copy(alpha = 0.84f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                                val contentColor by animateColorAsState(
                                    targetValue = if (isSelected) activeContent else inactiveContent,
                                    animationSpec = ExpressiveMotion.defaultEffects(),
                                    label = "liquidNavContent"
                                )
                                val iconAnimModifier = when (index) {
                                    1 -> Modifier
                                        .expressiveIconBounce(trigger = isSelected)
                                        .expressiveIconActiveWobble(isSelected, activeScale = 1.12f, activeRotation = -8f)
                                    3 -> Modifier
                                        .expressiveIconBounce(trigger = isSelected)
                                        .expressiveIconActiveWobble(isSelected, activeScale = 1.14f, activeRotation = 16f)
                                    4 -> Modifier
                                        .expressiveIconBounce(trigger = isSelected)
                                        .expressiveIconSpin(durationMs = 15000)
                                    else -> Modifier.expressiveIconBounce(trigger = isSelected)
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Tab) { onTabSelected(index) }
                                        .pressScale(scaleFactor = 0.92f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = navLabels[index],
                                        tint = contentColor,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .then(iconAnimModifier)
                                    )
                                    if (index == 0 && unreadCount > 0 && !isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 10.dp, end = 10.dp)
                                                .size(8.dp)
                                                .expressiveIconPulse(minScale = 0.8f, maxScale = 1.25f, durationMs = 1300)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Liquid Glass Compose FAB (ported from QWEA0/Liquid-Glass-Android LiquidGlassFab)
                val fabSource = remember { MutableInteractionSource() }
                var fabTapCount by remember { mutableIntStateOf(0) }
                var fabIsPressed by remember { mutableStateOf(false) }
                var fabTouchPos by remember { mutableStateOf(Offset.Zero) }
                val fabPressProgress by animateFloatAsState(
                    targetValue = if (fabIsPressed) 1f else 0f,
                    animationSpec = ExpressiveMotion.defaultEffects(),
                    label = "fabGlassPress"
                )
                val fabBulgeScale by animateFloatAsState(
                    targetValue = if (fabIsPressed) 1.07f else 1f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
                    label = "fabGlassBulge"
                )
                val restCornerDp = fabSize.value * 0.31f
                val pressedCornerDp = fabSize.value * 0.24f
                val fabShape = rememberPressedCornerShape(
                    fabSource,
                    rest = restCornerDp.dp,
                    pressed = pressedCornerDp.dp
                )
                val fabCornerDp = if (fabIsPressed) pressedCornerDp else restCornerDp
                val fabAccentTint = richAccentTint
                val fabBackdropTint = fabAccentTint.copy(alpha = if (isDark) 0.30f else 0.28f)
                val fabIconTint = if (isDark || ColorUtils.calculateLuminance(fabAccentTint.toArgb()) < 0.36) {
                    Color.White
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Box(
                    modifier = Modifier
                        .size(fabSize)
                        .graphicsLayer {
                            scaleX = fabBulgeScale
                            scaleY = fabBulgeScale
                        }
                        .shadow(elevation = 14.dp, shape = fabShape, clip = false)
                        .liquidGlassLensSurface(
                            cornerRadiiDp = floatArrayOf(fabCornerDp, fabCornerDp, fabCornerDp, fabCornerDp),
                            tintColor = fabBackdropTint,
                            adaptiveTint = false,
                            glassTint = fabAccentTint.copy(alpha = if (isDark) 0.68f else 0.58f),
                            blurRadiusDp = 18f,
                            refractDp = 16f,
                            dispersion = 0.075f,
                            specStrength = 1.0f,
                            dimAmount = if (isDark) 0.06f else 0.0f,
                            satFactor = 1.44f,
                            pressProgress = fabPressProgress,
                            touchPosPx = fabTouchPos,
                            touchAmp = fabPressProgress,
                            isDark = isDark
                        )
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull()
                                    if (change != null) {
                                        fabTouchPos = change.position
                                        fabIsPressed = change.pressed
                                    } else {
                                        fabIsPressed = false
                                    }
                                }
                            }
                        }
                        .clip(fabShape)
                        .clickable(
                            interactionSource = fabSource,
                            indication = ripple(),
                            onClick = {
                                fabTapCount++
                                onComposeClick()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.nav_compose),
                        tint = fabIconTint,
                        modifier = Modifier
                            .size(26.dp)
                            .expressiveIconBounce(trigger = fabTapCount)
                    )
                }
            } else {
                // Classic Floating Pill Navigation Bar
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tonalElevation = 4.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(navBarHeight)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        navItems.forEachIndexed { index, (icon, _) ->
                            val isSelected = selectedIndex == index
                            val indicator by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                animationSpec = ExpressiveMotion.defaultEffects(),
                                label = "navIndicator"
                            )
                            val contentColor by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.secondary,
                                animationSpec = ExpressiveMotion.defaultEffects(),
                                label = "navContent"
                            )
                            val iconAnimModifier = when (index) {
                                1 -> Modifier
                                    .expressiveIconBounce(trigger = isSelected)
                                    .expressiveIconActiveWobble(isSelected, activeScale = 1.12f, activeRotation = -8f)
                                3 -> Modifier
                                    .expressiveIconBounce(trigger = isSelected)
                                    .expressiveIconActiveWobble(isSelected, activeScale = 1.14f, activeRotation = 16f)
                                4 -> Modifier
                                    .expressiveIconBounce(trigger = isSelected)
                                    .expressiveIconSpin(durationMs = 15000)
                                else -> Modifier.expressiveIconBounce(trigger = isSelected)
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .background(indicator)
                                    .clickable(role = Role.Tab) { onTabSelected(index) }
                                    .pressScale(scaleFactor = 0.92f),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = navLabels[index],
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .then(iconAnimModifier)
                                )
                                if (index == 0 && unreadCount > 0 && !isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 10.dp, end = 10.dp)
                                            .size(8.dp)
                                            .expressiveIconPulse(minScale = 0.8f, maxScale = 1.25f, durationMs = 1300)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }
                }

                // Classic Expressive Squircle Compose FAB (Gold tertiary)
                val fabSource = remember { MutableInteractionSource() }
                var fabTapCount by remember { mutableIntStateOf(0) }
                Surface(
                    onClick = {
                        fabTapCount++
                        onComposeClick()
                    },
                    interactionSource = fabSource,
                    shape = rememberPressedCornerShape(fabSource, rest = 26.dp, pressed = 20.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .size(fabSize)
                        .pressScale(scaleFactor = 0.93f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.nav_compose),
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier
                                .size(28.dp)
                                .expressiveIconBounce(trigger = fabTapCount)
                        )
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Code", text)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        BromeToast.show(context, "Copied: $text")
    }
}
