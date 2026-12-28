package com.ripple.chat.ui.settings

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.ripple.chat.data.*
import com.ripple.chat.theme.*
import com.ripple.chat.ui.AppStrings
import com.ripple.chat.ui.components.BromeToast
import com.ripple.chat.ui.components.ExpressiveScreenHeader
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class SettingsCategory(val label: String, val icon: ImageVector) {
    ALL("All", Icons.Rounded.GridView),
    THEME_STUDIO("Theme Studio", Icons.Rounded.Palette),
    DISPLAY("Display", Icons.Rounded.AspectRatio),
    SAFETY("SMS & Safety", Icons.Rounded.Shield),
    BACKUP("Backup", Icons.Rounded.CloudSync)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigateToThemeStudio: () -> Unit = {},
    onNavigateToSelfTest: () -> Unit = {},
    initialCategory: SettingsCategory = SettingsCategory.ALL
) {
    val context = LocalContext.current
    val bromeSettings = remember { BromeSettings(context) }
    val themeSettings = remember { ThemeSettings(context) }
    val themeConfig by themeSettings.themeConfigFlow.collectAsState(initial = null)
    val appearance by bromeSettings.appearanceFlow.collectAsState(initial = BromeAppearance())
    val coroutineScope = rememberCoroutineScope()

    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var simRefreshTick by remember { mutableIntStateOf(0) }
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showDeleteAllMessagesDialog by remember { mutableStateOf(false) }
    var resetFinanceOnDeleteAll by remember { mutableStateOf(true) }
    var showResetFinanceDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var colorPickerTarget by remember { mutableStateOf<String?>(null) } // "seed" | "sender" | "receiver"
    var seedShuffleTick by remember { mutableIntStateOf(0) }
    val smsRepo = remember(context) { SmsRepository(context) }
    val keywordsVersion by CategoryKeywordManager.keywordsVersion.collectAsState()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = BackupExportManager.exportBackupJson(context)
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                BromeToast.show(context, "Backup exported successfully")
            } catch (_: Exception) {
                BromeToast.show(context, "Backup export failed")
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val result = BackupExportManager.importBackupJson(context, json)
                simRefreshTick++
                val summary = if (result.skippedSmsNotDefault) {
                    "Restored ${result.metaCount} settings (set Brome as Default SMS app to restore SMS)"
                } else {
                    "Restored ${result.metaCount} settings & ${result.smsCount} messages"
                }
                BromeToast.show(context, summary)
            } catch (_: Exception) {
                BromeToast.show(context, "Invalid backup file")
            }
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        simRefreshTick++
    }
    val phonePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        simRefreshTick++
    }

    val isDefaultSmsApp = remember(context, simRefreshTick) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
            } else {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }
        } catch (_: Exception) {
            false
        }
    }

    val activeSimSummary = remember(context, simRefreshTick) {
        val hasPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) {
            null
        } else {
            try {
                val subMgr = context.getSystemService(SubscriptionManager::class.java)
                val active = subMgr?.activeSubscriptionInfoList ?: emptyList()
                if (active.isEmpty()) "No SIM"
                else active.joinToString(" · ") { info ->
                    val slot = info.simSlotIndex + 1
                    val carrier = info.carrierName?.toString()?.takeIf { it.isNotBlank() }
                        ?: info.displayName?.toString()?.takeIf { it.isNotBlank() }
                        ?: "SIM $slot"
                    "SIM $slot: $carrier"
                }
            } catch (_: Exception) {
                "SIM Ready"
            }
        }
    }

    val currentMode = themeConfig?.themeMode ?: ThemeMode.SYSTEM
    val useDynamic = themeConfig?.useDynamicColor ?: false
    val isDarkNow = LocalIsDarkTheme.current
    val baseDpi = remember(context) { context.resources.displayMetrics.densityDpi }
    var sliderDpi by remember(appearance.dpiScale) { mutableFloatStateOf(appearance.dpiScale) }
    val blockedCount = remember(simRefreshTick) { smsRepo.getBlockedAddresses().size }

    Box(modifier = Modifier.fillMaxSize()) {
        BromeBackground(
            design = appearance.backgroundDesign,
            seed = appearance.backgroundSeed,
            washLevel = appearance.gradientWashLevel
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ExpressiveScreenHeader(
                    eyebrow = "PERSONALIZATION & PRIVACY",
                    title = "Settings",
                    onBack = onBack
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Horizontal Expressive Category Filter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsCategory.entries.forEach { cat ->
                    val isSel = selectedCategory == cat
                    val chipBg by animateColorAsState(
                        targetValue = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        animationSpec = ExpressiveMotion.defaultEffects(),
                        label = "catChipBg"
                    )
                    val chipFg by animateColorAsState(
                        targetValue = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = ExpressiveMotion.defaultEffects(),
                        label = "catChipFg"
                    )
                    Surface(
                        onClick = { selectedCategory = cat },
                        shape = CircleShape,
                        color = chipBg,
                        modifier = Modifier.height(38.dp).pressScale()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                tint = chipFg,
                                modifier = Modifier
                                    .size(16.dp)
                                    .expressiveIconBounce(trigger = isSel)
                            )
                            Text(
                                text = cat.label,
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = chipFg
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // ── 2x2 EXPRESSIVE CATEGORY HUB GRID ──
                SettingsSectionTitle("CATEGORIES")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryHubGridCard(
                            title = "Theme Studio",
                            subtitle = "${themeModeDisplayName(currentMode)} · ${appearance.backgroundDesign.label}",
                            icon = Icons.Rounded.Palette,
                            iconShape = Sunny12Shape,
                            containerColor = if (selectedCategory == SettingsCategory.THEME_STUDIO) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (selectedCategory == SettingsCategory.THEME_STUDIO) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                            isSelected = selectedCategory == SettingsCategory.THEME_STUDIO,
                            spinIcon = true,
                            onClick = {
                                selectedCategory = if (selectedCategory == SettingsCategory.THEME_STUDIO) SettingsCategory.ALL else SettingsCategory.THEME_STUDIO
                            },
                            modifier = Modifier.weight(1f)
                        )
                        CategoryHubGridCard(
                            title = "Display & Grid",
                            subtitle = "${(appearance.dpiScale * 100).roundToInt()}% DPI · ${appearance.categoryGridColumns}×${appearance.categoryGridRows}",
                            icon = Icons.Rounded.AspectRatio,
                            iconShape = Cookie8Shape,
                            containerColor = if (selectedCategory == SettingsCategory.DISPLAY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = if (selectedCategory == SettingsCategory.DISPLAY) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onTertiaryContainer,
                            isSelected = selectedCategory == SettingsCategory.DISPLAY,
                            onClick = {
                                selectedCategory = if (selectedCategory == SettingsCategory.DISPLAY) SettingsCategory.ALL else SettingsCategory.DISPLAY
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryHubGridCard(
                            title = "SMS & Safety",
                            subtitle = if (isDefaultSmsApp) "Default SMS · Guard ${if (appearance.linkSafetyEnabled) "On" else "Off"}" else "Set Default SMS",
                            icon = Icons.Rounded.Shield,
                            iconShape = ExpressiveShieldBadgeShape,
                            containerColor = if (selectedCategory == SettingsCategory.SAFETY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (selectedCategory == SettingsCategory.SAFETY) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                            isSelected = selectedCategory == SettingsCategory.SAFETY,
                            pulseIcon = true,
                            onClick = {
                                selectedCategory = if (selectedCategory == SettingsCategory.SAFETY) SettingsCategory.ALL else SettingsCategory.SAFETY
                            },
                            modifier = Modifier.weight(1f)
                        )
                        CategoryHubGridCard(
                            title = "Backup & Lists",
                            subtitle = "JSON Backup · $blockedCount blocked",
                            icon = Icons.Rounded.CloudSync,
                            iconShape = ExpressiveDiagonalLeafShape,
                            containerColor = if (selectedCategory == SettingsCategory.BACKUP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (selectedCategory == SettingsCategory.BACKUP) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            isSelected = selectedCategory == SettingsCategory.BACKUP,
                            onClick = {
                                selectedCategory = if (selectedCategory == SettingsCategory.BACKUP) SettingsCategory.ALL else SettingsCategory.BACKUP
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                AnimatedContent(
                    targetState = selectedCategory,
                    transitionSpec = {
                        (fadeIn(ExpressiveMotion.defaultEffects()) +
                            scaleIn(initialScale = 0.97f, animationSpec = ExpressiveMotion.fastSpatial())) togetherWith
                            fadeOut(ExpressiveMotion.fastEffects())
                    },
                    label = "settingsCategoryContent"
                ) { activeCategory ->
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        val showAll = activeCategory == SettingsCategory.ALL

                        // ── 1. INTEGRATED THEME STUDIO ──
                        if (showAll || activeCategory == SettingsCategory.THEME_STUDIO) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsSectionTitle("THEME STUDIO · COLORS & BACKDROP")

                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    SettingsToggleCard(
                                        icon = Icons.Rounded.AutoAwesome,
                                        iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        title = "Wallpaper Dynamic Colors",
                                        subtitle = "Adapt Material You palette from wallpaper (off = Expressive Coral)",
                                        checked = useDynamic,
                                        itemShape = RoundedCornerShape(24.dp),
                                        onCheckedChange = { checked ->
                                            coroutineScope.launch { themeSettings.setUseDynamicColor(checked) }
                                            BromeToast.show(context, if (checked) "Material You enabled" else "Custom palette enabled")
                                        }
                                    )
                                }

                                // Theme Mode Grid (2-col Expressive cards)
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "Theme Mode",
                                            fontFamily = BricolageFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val modes = listOf(
                                            Triple(ThemeMode.SYSTEM, "System", Icons.Rounded.BrightnessAuto),
                                            Triple(ThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
                                            Triple(ThemeMode.PURE_WHITE, "Pure White", Icons.Rounded.WbSunny),
                                            Triple(ThemeMode.DARK, "Dark", Icons.Rounded.DarkMode),
                                            Triple(ThemeMode.AMOLED, "AMOLED", Icons.Rounded.Contrast)
                                        )
                                        modes.chunked(2).forEach { pair ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                pair.forEach { (mode, label, mIcon) ->
                                                    val isSel = currentMode == mode
                                                    Surface(
                                                        onClick = { coroutineScope.launch { themeSettings.setThemeMode(mode) } },
                                                        shape = RoundedCornerShape(18.dp),
                                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.weight(1f).height(46.dp).pressScale()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = mIcon,
                                                                contentDescription = null,
                                                                tint = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(18.dp).expressiveIconBounce(trigger = isSel)
                                                            )
                                                            Text(
                                                                text = label,
                                                                fontFamily = FigtreeFontFamily,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 12.sp,
                                                                maxLines = 1,
                                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }

                                // Custom App Accent Color Wheel + Swatch Grid (when dynamic is off)
                                if (!useDynamic && themeConfig != null) {
                                    Surface(
                                        shape = RoundedCornerShape(28.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Accent Seed Color", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    val hexTag = String.format("#%06X", 0xFFFFFF and themeConfig!!.customSeedColor)
                                                    Surface(
                                                        onClick = { colorPickerTarget = "seed" },
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.height(28.dp).pressScale()
                                                    ) {
                                                        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                                            Text(hexTag, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                                        }
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(themeConfig!!.customSeedColor))
                                                            .clickable { colorPickerTarget = "seed" }
                                                    )
                                                }
                                            }
                                            ColorWheel(
                                                modifier = Modifier.size(210.dp),
                                                onColorSelected = { colorInt ->
                                                    coroutineScope.launch { themeSettings.setCustomSeedColor(colorInt) }
                                                }
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                listOf(
                                                    0xFFE85D3F.toInt() to "Coral",
                                                    0xFF00698B.toInt() to "Teal",
                                                    0xFF2F855A.toInt() to "Sage",
                                                    0xFF6B3FD4.toInt() to "Iris",
                                                    0xFFE6C36A.toInt() to "Gold",
                                                    0xFFC53030.toInt() to "Crimson"
                                                ).forEach { (colInt, name) ->
                                                    val active = themeConfig!!.customSeedColor == colInt
                                                    Surface(
                                                        onClick = { coroutineScope.launch { themeSettings.setCustomSeedColor(colInt) } },
                                                        shape = CircleShape,
                                                        color = Color(colInt),
                                                        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null,
                                                        modifier = Modifier.height(34.dp).pressScale()
                                                    ) {
                                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                            Text(name, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Background Design Presets 3-Column Visual Grid
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Background Design Presets", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                                Text("Tap a pattern preset or shuffle geometry seed", fontFamily = FigtreeFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Surface(
                                                onClick = {
                                                    seedShuffleTick++
                                                    val nextSeed = (1000..9999).random()
                                                    coroutineScope.launch { bromeSettings.setBackgroundSeed(nextSeed) }
                                                    BromeToast.show(context, "Pattern seed #$nextSeed")
                                                },
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                modifier = Modifier.height(34.dp).pressScale()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Shuffle,
                                                        contentDescription = "Shuffle",
                                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.size(15.dp).expressiveIconBounce(trigger = seedShuffleTick)
                                                    )
                                                    Text("Shuffle", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                                }
                                            }
                                        }

                                        BackgroundDesign.entries.chunked(3).forEach { rowDesigns ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                rowDesigns.forEach { bg ->
                                                    val isSel = appearance.backgroundDesign == bg
                                                    Surface(
                                                        onClick = { coroutineScope.launch { bromeSettings.setBackgroundDesign(bg) } },
                                                        shape = RoundedCornerShape(18.dp),
                                                        color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        border = if (isSel) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                                        modifier = Modifier.weight(1f).pressScale()
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = backgroundPresetIcon(bg),
                                                                contentDescription = bg.label,
                                                                tint = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(20.dp).expressiveIconBounce(trigger = isSel)
                                                            )
                                                            Text(
                                                                text = bg.label,
                                                                fontFamily = FigtreeFontFamily,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 11.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                            )
                                                        }
                                                    }
                                                }
                                                repeat(3 - rowDesigns.size) { Spacer(modifier = Modifier.weight(1f)) }
                                            }
                                        }

                                        Text("Gradient Wash", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            GradientWashLevel.entries.forEach { wash ->
                                                val isSel = appearance.gradientWashLevel == wash
                                                Surface(
                                                    onClick = { coroutineScope.launch { bromeSettings.setGradientWashLevel(wash) } },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.weight(1f).height(34.dp).pressScale()
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(wash.label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Chat Bubble Colors, Style, Typography & Corner Roundness
                                if (themeConfig != null) {
                                    val bubbleSwatches = listOf(
                                        null to "Default",
                                        0xFF9C4136.toInt() to "Terracotta",
                                        0xFF2B6CB0.toInt() to "Ocean",
                                        0xFF2F855A.toInt() to "Sage",
                                        0xFF6B46C1.toInt() to "Plum",
                                        0xFFB7791F.toInt() to "Amber"
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(28.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Text("Chat Bubbles & Typeface", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)

                                            Text("Sent Bubble Color", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                bubbleSwatches.forEach { (colInt, _) ->
                                                    val isSel = themeConfig!!.senderBubbleColor == colInt
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(colInt?.let { Color(it) } ?: MaterialTheme.colorScheme.primaryContainer)
                                                            .clickable { coroutineScope.launch { themeSettings.setSenderBubbleColor(colInt) } }
                                                            .pressScale(),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (isSel) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                                val customSenderSel = themeConfig!!.senderBubbleColor != null && bubbleSwatches.none { it.first == themeConfig!!.senderBubbleColor }
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(if (customSenderSel) Color(themeConfig!!.senderBubbleColor!!) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                                        .clickable { colorPickerTarget = "sender" }
                                                        .pressScale(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Colorize,
                                                        contentDescription = "Custom Sent Bubble Color",
                                                        tint = if (customSenderSel) Color.White else MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }

                                            Text("Received Bubble Color", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                bubbleSwatches.forEach { (colInt, _) ->
                                                    val isSel = themeConfig!!.receiverBubbleColor == colInt
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(colInt?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh)
                                                            .clickable { coroutineScope.launch { themeSettings.setReceiverBubbleColor(colInt) } }
                                                            .pressScale(),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (isSel) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                                val customRecvSel = themeConfig!!.receiverBubbleColor != null && bubbleSwatches.none { it.first == themeConfig!!.receiverBubbleColor }
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(if (customRecvSel) Color(themeConfig!!.receiverBubbleColor!!) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                                        .clickable { colorPickerTarget = "receiver" }
                                                        .pressScale(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Colorize,
                                                        contentDescription = "Custom Received Bubble Color",
                                                        tint = if (customRecvSel) Color.White else MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }

                                            Text("Bubble Style", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                BubbleThemeStyle.entries.forEach { bs ->
                                                    val isSel = appearance.bubbleTheme == bs
                                                    Surface(
                                                        onClick = { coroutineScope.launch { bromeSettings.setBubbleTheme(bs) } },
                                                        shape = CircleShape,
                                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.weight(1f).height(34.dp).pressScale()
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(bs.name.lowercase().replaceFirstChar { it.uppercase() }, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                            }

                                            Text("Typeface Style", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            TypefaceStyle.entries.chunked(3).forEach { rowTf ->
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    rowTf.forEach { tf ->
                                                        val isSel = appearance.typefaceStyle == tf
                                                        Surface(
                                                            onClick = { coroutineScope.launch { bromeSettings.setTypefaceStyle(tf) } },
                                                            shape = CircleShape,
                                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                            modifier = Modifier.weight(1f).height(34.dp).pressScale()
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Text(tf.name.lowercase().replaceFirstChar { it.uppercase() }, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                            }
                                                        }
                                                    }
                                                    repeat(3 - rowTf.size) { Spacer(modifier = Modifier.weight(1f)) }
                                                }
                                            }

                                            var sliderRadius by remember(appearance.cornerRadius) { mutableFloatStateOf(appearance.cornerRadius) }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Corner Roundness", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("${sliderRadius.roundToInt()}dp", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                            }
                                            Slider(
                                                value = sliderRadius,
                                                onValueChange = { sliderRadius = it },
                                                onValueChangeFinished = {
                                                    val r = sliderRadius.roundToInt().toFloat()
                                                    sliderRadius = r
                                                    coroutineScope.launch {
                                                        bromeSettings.setCornerRadius(r)
                                                        themeSettings.setCornerRadius(r)
                                                    }
                                                },
                                                valueRange = 8f..36f
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Sharp Tailed Card Corner", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                    Text("Keep one expressive corner sharper on cards", fontFamily = FigtreeFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Switch(
                                                    checked = appearance.keepOneSharpCorner,
                                                    onCheckedChange = { coroutineScope.launch { bromeSettings.setKeepOneSharpCorner(it) } }
                                                )
                                            }

                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Liquid Glass (Nav Bar & FAB)", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                    Text("Optical lens refraction, specular rim & droplet indicator", fontFamily = FigtreeFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Switch(
                                                    checked = appearance.liquidGlassEnabled,
                                                    onCheckedChange = { enabled ->
                                                        coroutineScope.launch { bromeSettings.setLiquidGlassEnabled(enabled) }
                                                        BromeToast.show(context, if (enabled) "Liquid Glass enabled on Nav Bar & FAB" else "Liquid Glass disabled")
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    // Custom Categories & Chip Arrangement + Unique Keywords Studio
                                    Surface(
                                        shape = RoundedCornerShape(28.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val cfg = themeConfig!!
                                        val customMap = remember(cfg.customCategories) { cfg.customCategories.associateBy { it.id } }
                                        val orderedAllCats = remember(cfg.categoryOrder, cfg.customCategories) {
                                            (cfg.categoryOrder + cfg.customCategories.map { it.id }).distinct()
                                        }
                                        val editableKeywordCats = remember(orderedAllCats) {
                                            (orderedAllCats.filter { it != "UNREAD" } + listOf("PERSONAL")).distinct()
                                        }
                                        var selectedKwCat by remember(editableKeywordCats) {
                                            mutableStateOf(editableKeywordCats.firstOrNull() ?: "FINANCE")
                                        }
                                        var newKeywordInput by remember { mutableStateOf("") }
                                        var keywordConflictMsg by remember { mutableStateOf<String?>(null) }
                                        val activeKeywordsForSelected = remember(selectedKwCat, keywordsVersion, cfg.customCategories) {
                                            CategoryKeywordManager.getKeywords(context, selectedKwCat)
                                        }

                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Category Chips & Keywords", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                                    Text("Drag handles to reorder · toggle, delete, or assign unique keywords", fontFamily = FigtreeFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                FilledTonalButton(
                                                    onClick = { showAddCategoryDialog = true },
                                                    modifier = Modifier.height(34.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("New", fontSize = 12.sp)
                                                }
                                            }

                                            // Drag-and-Drop Category Chip Reordering, Enable & Delete Controls
                                            val haptic = LocalHapticFeedback.current
                                            val density = LocalDensity.current
                                            val spacingPx = remember(density) { with(density) { 6.dp.toPx() } }
                                            var localOrder by remember(orderedAllCats) { mutableStateOf(orderedAllCats) }
                                            var draggingCatId by remember { mutableStateOf<String?>(null) }
                                            var dragDeltaY by remember { mutableFloatStateOf(0f) }
                                            var slotHeightPx by remember { mutableFloatStateOf(140f) }

                                            LaunchedEffect(orderedAllCats) {
                                                if (draggingCatId == null) {
                                                    localOrder = orderedAllCats
                                                }
                                            }

                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                localOrder.forEach { catId ->
                                                    key(catId) {
                                                        val customCat = customMap[catId]
                                                        val isEnabled = catId in cfg.enabledCategories
                                                        val displayLabel = customCat?.name ?: AppStrings.categoryName(catId)
                                                        val isDragging = draggingCatId == catId

                                                        Surface(
                                                            shape = RoundedCornerShape(16.dp),
                                                            color = if (isDragging) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                            shadowElevation = if (isDragging) 8.dp else 0.dp,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .zIndex(if (isDragging) 10f else 0f)
                                                                .onSizeChanged { sz ->
                                                                    val total = sz.height + spacingPx
                                                                    if (total > 20f) slotHeightPx = total
                                                                }
                                                                .graphicsLayer {
                                                                    translationY = if (isDragging) dragDeltaY else 0f
                                                                    val s = if (isDragging) 1.02f else 1f
                                                                    scaleX = s
                                                                    scaleY = s
                                                                }
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(34.dp)
                                                                        .clip(RoundedCornerShape(10.dp))
                                                                        .pointerInput(catId) {
                                                                            detectDragGestures(
                                                                                onDragStart = {
                                                                                    draggingCatId = catId
                                                                                    dragDeltaY = 0f
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                },
                                                                                onDrag = { change, dragAmount ->
                                                                                    change.consume()
                                                                                    dragDeltaY += dragAmount.y
                                                                                    val curIdx = localOrder.indexOf(catId)
                                                                                    val threshold = (slotHeightPx * 0.55f).coerceAtLeast(30f)
                                                                                    if (curIdx >= 0) {
                                                                                        if (dragDeltaY > threshold && curIdx < localOrder.lastIndex) {
                                                                                            val updated = localOrder.toMutableList()
                                                                                            updated.removeAt(curIdx)
                                                                                            updated.add(curIdx + 1, catId)
                                                                                            localOrder = updated
                                                                                            dragDeltaY -= slotHeightPx
                                                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                        } else if (dragDeltaY < -threshold && curIdx > 0) {
                                                                                            val updated = localOrder.toMutableList()
                                                                                            updated.removeAt(curIdx)
                                                                                            updated.add(curIdx - 1, catId)
                                                                                            localOrder = updated
                                                                                            dragDeltaY += slotHeightPx
                                                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                        }
                                                                                    }
                                                                                },
                                                                                onDragEnd = {
                                                                                    val finalOrder = localOrder.toList()
                                                                                    draggingCatId = null
                                                                                    dragDeltaY = 0f
                                                                                    coroutineScope.launch { themeSettings.setCategoryOrder(finalOrder) }
                                                                                },
                                                                                onDragCancel = {
                                                                                    draggingCatId = null
                                                                                    dragDeltaY = 0f
                                                                                    localOrder = orderedAllCats
                                                                                }
                                                                            )
                                                                        },
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.DragIndicator,
                                                                        contentDescription = "Drag to reorder",
                                                                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        modifier = Modifier.size(20.dp)
                                                                    )
                                                                }
                                                                if (customCat != null) {
                                                                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(customCat.color)))
                                                                }
                                                                Text(
                                                                    text = displayLabel,
                                                                    fontFamily = FigtreeFontFamily,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontSize = 13.sp,
                                                                    color = if (isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                                Switch(
                                                                    checked = isEnabled,
                                                                    onCheckedChange = { on ->
                                                                        coroutineScope.launch { themeSettings.setCategoryEnabled(catId, on) }
                                                                    }
                                                                )
                                                                if (customCat != null || catId !in setOf("UNREAD")) {
                                                                    IconButton(
                                                                        onClick = {
                                                                            coroutineScope.launch { themeSettings.deleteCategoryChip(catId, isCustom = customCat != null) }
                                                                            BromeToast.show(context, if (customCat != null) "Deleted ${customCat.name}" else "Removed $displayLabel chip")
                                                                        },
                                                                        modifier = Modifier.size(30.dp)
                                                                    ) {
                                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(
                                                    onClick = {
                                                        coroutineScope.launch { themeSettings.resetDefaultCategories() }
                                                        BromeToast.show(context, "Restored default category chips")
                                                    }
                                                ) {
                                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Reset Default Chips", fontSize = 12.sp)
                                                }
                                            }

                                            HorizontalDivider()

                                            Text("Category Auto-Move Keywords", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                            Text("Incoming & synced messages containing these words move here automatically. Keywords cannot repeat across categories.", fontFamily = FigtreeFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                editableKeywordCats.forEach { cid ->
                                                    val label = customMap[cid]?.name ?: AppStrings.categoryName(cid)
                                                    val isSel = selectedKwCat == cid
                                                    Surface(
                                                        onClick = {
                                                            selectedKwCat = cid
                                                            keywordConflictMsg = null
                                                        },
                                                        shape = CircleShape,
                                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.height(32.dp).pressScale()
                                                    ) {
                                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                            Text(label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                            }

                                            // Existing Keywords Chips
                                            if (activeKeywordsForSelected.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    activeKeywordsForSelected.forEach { kw ->
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                                            modifier = Modifier.height(30.dp)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 10.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Text(kw, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                                                Icon(
                                                                    Icons.Rounded.Close,
                                                                    contentDescription = "Remove",
                                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                    modifier = Modifier
                                                                        .size(14.dp)
                                                                        .clickable {
                                                                            CategoryKeywordManager.removeKeyword(context, selectedKwCat, kw)
                                                                        }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            } else {
                                                Text("No keywords yet for this category.", fontFamily = FigtreeFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }

                                            OutlinedTextField(
                                                value = newKeywordInput,
                                                onValueChange = {
                                                    newKeywordInput = it
                                                    keywordConflictMsg = null
                                                },
                                                label = { Text("Add keyword to ${customMap[selectedKwCat]?.name ?: AppStrings.categoryName(selectedKwCat)}") },
                                                singleLine = true,
                                                isError = keywordConflictMsg != null,
                                                trailingIcon = {
                                                    TextButton(
                                                        onClick = {
                                                            when (val res = CategoryKeywordManager.addKeywordUnique(context, selectedKwCat, newKeywordInput)) {
                                                                is CategoryKeywordManager.KeywordAssignResult.Added -> {
                                                                    BromeToast.show(context, "Added \"$newKeywordInput\" — messages updated")
                                                                    newKeywordInput = ""
                                                                    keywordConflictMsg = null
                                                                }
                                                                is CategoryKeywordManager.KeywordAssignResult.AlreadyInCategory -> {
                                                                    keywordConflictMsg = "Keyword is already in this category"
                                                                }
                                                                is CategoryKeywordManager.KeywordAssignResult.Conflict -> {
                                                                    val otherName = customMap[res.existingCategory]?.name
                                                                        ?: res.existingCategory.lowercase().replaceFirstChar { it.uppercase() }
                                                                    keywordConflictMsg = "\"${newKeywordInput.trim()}\" is already used in $otherName"
                                                                }
                                                                is CategoryKeywordManager.KeywordAssignResult.Blank -> {
                                                                    keywordConflictMsg = "Enter a keyword first"
                                                                }
                                                            }
                                                        }
                                                    ) { Text("Add") }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            if (keywordConflictMsg != null) {
                                                Text(
                                                    text = keywordConflictMsg!!,
                                                    fontFamily = FigtreeFontFamily,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── 2. DISPLAY & LAYOUT GRID ──
                        if (showAll || activeCategory == SettingsCategory.DISPLAY) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsSectionTitle("DISPLAY SCALING & LAYOUT")

                                // DPI Scale Card
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Display Scaling (DPI)", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                                Text("Adjust overall UI density across the app", fontFamily = FigtreeFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                                val pct = (sliderDpi * 100).roundToInt()
                                                val effectiveDpi = (baseDpi * sliderDpi).roundToInt()
                                                Text(
                                                    text = "$pct% · ${effectiveDpi}dpi",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                        Slider(
                                            value = sliderDpi,
                                            onValueChange = { sliderDpi = it },
                                            onValueChangeFinished = {
                                                val snapped = (sliderDpi * 20f).roundToInt() / 20f
                                                sliderDpi = snapped
                                                coroutineScope.launch { bromeSettings.setDpiScale(snapped) }
                                            },
                                            valueRange = 0.75f..1.35f,
                                            steps = 11
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(0.85f to "Compact", 1.00f to "100%", 1.14f to "Comfort", 1.25f to "Large").forEach { (preset, label) ->
                                                val isSel = kotlin.math.abs(appearance.dpiScale - preset) < 0.02f
                                                Surface(
                                                    onClick = {
                                                        sliderDpi = preset
                                                        coroutineScope.launch { bromeSettings.setDpiScale(preset) }
                                                    },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.weight(1f).height(34.dp).pressScale()
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Message List Scroll Animation Selector Card
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Message List Scroll Animation", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                        Text("Choose how message rows animate while scrolling lists across the app", fontFamily = FigtreeFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        ListScrollAnimation.entries.chunked(2).forEach { rowAnims ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                rowAnims.forEach { animOpt ->
                                                    val isSel = appearance.listScrollAnimation == animOpt
                                                    Surface(
                                                        onClick = {
                                                            coroutineScope.launch { bromeSettings.setListScrollAnimation(animOpt) }
                                                            BromeToast.show(context, "Scroll style: ${animOpt.label}")
                                                        },
                                                        shape = RoundedCornerShape(18.dp),
                                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.weight(1f).pressScale()
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            Text(
                                                                text = animOpt.label,
                                                                fontFamily = BricolageFontFamily,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                fontSize = 13.sp,
                                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                            )
                                                            Text(
                                                                text = animOpt.subtitle,
                                                                fontFamily = FigtreeFontFamily,
                                                                fontSize = 11.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                                if (rowAnims.size == 1) Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }

                                // 2-Column Layout Preferences Grid
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // Text Size tile
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Text Size", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                            TextSizeScale.entries.forEach { scaleOption ->
                                                val isSel = appearance.textSizeScale == scaleOption
                                                Surface(
                                                    onClick = { coroutineScope.launch { bromeSettings.setTextSizeScale(scaleOption) } },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.fillMaxWidth().height(32.dp).pressScale()
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(scaleOption.label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Category Grid Size tile
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Category Grid", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                            listOf(2 to 2, 3 to 2, 4 to 2).forEach { (cols, rows) ->
                                                val isSel = appearance.categoryGridColumns == cols && appearance.categoryGridRows == rows
                                                Surface(
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            bromeSettings.setCategoryGridColumns(cols)
                                                            bromeSettings.setCategoryGridRows(rows)
                                                        }
                                                    },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.fillMaxWidth().height(32.dp).pressScale()
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text("${cols}×${rows} Chips", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Navigation Pill, FAB Size, Liquid Glass & Search Hint
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Navigation Bar, FAB & Search", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Liquid Glass Effect", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("Live optical lens blur & droplet physics on Nav Bar & FAB", fontFamily = FigtreeFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Switch(
                                                checked = appearance.liquidGlassEnabled,
                                                onCheckedChange = { enabled ->
                                                    coroutineScope.launch { bromeSettings.setLiquidGlassEnabled(enabled) }
                                                    BromeToast.show(context, if (enabled) "Liquid Glass enabled on Nav Bar & FAB" else "Liquid Glass disabled")
                                                }
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("Pill Height", fontFamily = FigtreeFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                NavPillHeight.entries.forEach { np ->
                                                    val isSel = appearance.navPillHeight == np
                                                    Surface(
                                                        onClick = { coroutineScope.launch { bromeSettings.setNavPillHeight(np) } },
                                                        shape = CircleShape,
                                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.fillMaxWidth().height(30.dp).pressScale()
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(np.name.lowercase().replaceFirstChar { it.uppercase() }, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("Compose FAB", fontFamily = FigtreeFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                FabSize.entries.forEach { fs ->
                                                    val isSel = appearance.fabSize == fs
                                                    Surface(
                                                        onClick = { coroutineScope.launch { bromeSettings.setFabSize(fs) } },
                                                        shape = CircleShape,
                                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.fillMaxWidth().height(30.dp).pressScale()
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(fs.name.lowercase().replaceFirstChar { it.uppercase() }, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        var hintDraft by remember(appearance.searchHintText) { mutableStateOf(appearance.searchHintText) }
                                        OutlinedTextField(
                                            value = hintDraft,
                                            onValueChange = { hintDraft = it.take(30) },
                                            label = { Text("Inbox Search Hint") },
                                            singleLine = true,
                                            trailingIcon = {
                                                TextButton(onClick = {
                                                    coroutineScope.launch { bromeSettings.setSearchHintText(hintDraft.ifBlank { "Search messages" }) }
                                                    BromeToast.show(context, "Search hint updated")
                                                }) { Text("Save") }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // ── 3. SMS, SIM & SMART PROTECTION ──
                        if (showAll || activeCategory == SettingsCategory.SAFETY) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsSectionTitle("SMS, DUAL SIM & SMART PROTECTION")

                                val verifiedTint = if (isDarkNow) VerifiedGreen else VerifiedGreenLight

                                // Live Default SMS & Dual SIM Status Card
                                Surface(
                                    onClick = {
                                        if (!isDefaultSmsApp) {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                val rm = context.getSystemService(RoleManager::class.java)
                                                val intent = rm?.createRequestRoleIntent(RoleManager.ROLE_SMS)
                                                if (intent != null) roleLauncher.launch(intent)
                                            } else {
                                                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                                                    .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                                                roleLauncher.launch(intent)
                                            }
                                        } else if (activeSimSummary == null) {
                                            phonePermLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                                        } else {
                                            BromeToast.show(context, "Default SMS active · $activeSimSummary")
                                        }
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth().pressScale()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SimCard,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp).expressiveIconBounce(trigger = simRefreshTick)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Default SMS & Dual SIM", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                            Text(
                                                text = when {
                                                    !isDefaultSmsApp -> "Tap to set Brome as default SMS app"
                                                    activeSimSummary == null -> "Tap to grant Phone State for live SIM info"
                                                    else -> activeSimSummary
                                                },
                                                fontFamily = FigtreeFontFamily,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isDefaultSmsApp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Text(
                                                text = if (isDefaultSmsApp) "DEFAULT" else "SET DEFAULT",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = if (isDefaultSmsApp) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                SettingsToggleCard(
                                    icon = Icons.Rounded.Shield,
                                    iconBg = verifiedTint.copy(alpha = 0.16f),
                                    iconTint = verifiedTint,
                                    title = "Link Safety Guard",
                                    subtitle = "Scan SMS URLs before opening external links",
                                    checked = appearance.linkSafetyEnabled,
                                    itemShape = expressiveGroupedShape(0, 4, outerRadius = 28.dp, innerRadius = 8.dp),
                                    onCheckedChange = { enabled ->
                                        coroutineScope.launch { bromeSettings.setLinkSafetyEnabled(enabled) }
                                        BromeToast.show(context, if (enabled) "Link Safety Guard enabled" else "Link Safety Guard disabled")
                                    }
                                )

                                SettingsToggleCard(
                                    icon = Icons.Rounded.AutoDelete,
                                    iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    title = "Quick 24h OTP Cleanup",
                                    subtitle = "Automatically remove expired OTPs after 24 hours",
                                    checked = appearance.otpAutoDelete != OtpAutoDeleteTime.NEVER,
                                    itemShape = expressiveGroupedShape(1, 4, outerRadius = 28.dp, innerRadius = 8.dp),
                                    onCheckedChange = { enabled ->
                                        coroutineScope.launch {
                                            bromeSettings.setOtpAutoDelete(
                                                if (enabled) OtpAutoDeleteTime.HOURS_24 else OtpAutoDeleteTime.NEVER
                                            )
                                        }
                                        BromeToast.show(context, "Auto-Delete schedule saved")
                                    }
                                )

                                // Auto-Delete Retention Card
                                Surface(
                                    shape = expressiveGroupedShape(2, 4, outerRadius = 28.dp, innerRadius = 8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Auto-Delete Schedules", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                        Text("OTP expiry: ${appearance.otpAutoDelete.label}", fontFamily = FigtreeFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OtpAutoDeleteTime.entries.forEach { opt ->
                                                val isSel = appearance.otpAutoDelete == opt
                                                Surface(
                                                    onClick = { coroutineScope.launch { bromeSettings.setOtpAutoDelete(opt) } },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.height(32.dp).pressScale()
                                                ) {
                                                    Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                        Text(opt.label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                        Text("Spam purge: ${appearance.spamAutoDelete.label}", fontFamily = FigtreeFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            SpamAutoDeleteTime.entries.forEach { opt ->
                                                val isSel = appearance.spamAutoDelete == opt
                                                Surface(
                                                    onClick = { coroutineScope.launch { bromeSettings.setSpamAutoDelete(opt) } },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.height(32.dp).pressScale()
                                                ) {
                                                    Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                        Text(opt.label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                        Text("Trash purge: ${appearance.trashAutoDelete.label}", fontFamily = FigtreeFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TrashAutoDeleteTime.entries.forEach { opt ->
                                                val isSel = appearance.trashAutoDelete == opt
                                                Surface(
                                                    onClick = { coroutineScope.launch { bromeSettings.setTrashAutoDelete(opt) } },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.height(32.dp).pressScale()
                                                ) {
                                                    Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                        Text(opt.label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Language Grid Card
                                Surface(
                                    shape = expressiveGroupedShape(3, 4, outerRadius = 28.dp, innerRadius = 8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("App Language", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                        listOf(
                                            "system" to "System",
                                            "en" to "English",
                                            "de" to "Deutsch",
                                            "fr" to "Français",
                                            "es" to "Español",
                                            "it" to "Italiano",
                                            "pl" to "Polski",
                                            "hu" to "Magyar"
                                        ).chunked(4).forEach { langRow ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                langRow.forEach { (code, label) ->
                                                    val isSel = appearance.languageCode == code
                                                    Surface(
                                                        onClick = { coroutineScope.launch { bromeSettings.setLanguageCode(code) } },
                                                        shape = CircleShape,
                                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier.weight(1f).height(32.dp).pressScale()
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── 4. BACKUP, BLOCKLIST & DIAGNOSTICS 2x2 ACTION GRID ──
                        if (showAll || activeCategory == SettingsCategory.BACKUP) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsSectionTitle("BACKUP, SAFETY LISTS & TOOLS")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ActionGridTile(
                                        icon = Icons.Rounded.UploadFile,
                                        title = "Export Backup",
                                        subtitle = "Save JSON archive",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        onClick = { exportBackupLauncher.launch("brome_messages_backup.json") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ActionGridTile(
                                        icon = Icons.Rounded.DownloadDone,
                                        title = "Restore Backup",
                                        subtitle = "Import JSON file",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ActionGridTile(
                                        icon = Icons.Rounded.Block,
                                        title = "Blocked Senders",
                                        subtitle = if (blockedCount == 0) "No blocked" else "$blockedCount blocked",
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        onClick = { showBlockedDialog = true },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ActionGridTile(
                                        icon = Icons.Rounded.Visibility,
                                        title = "UI Token Preview",
                                        subtitle = "Inspect palette & tiles",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        onClick = onNavigateToSelfTest,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ActionGridTile(
                                        icon = Icons.Rounded.AccountBalanceWallet,
                                        title = "Reset Finance Data",
                                        subtitle = "Clear ledger & categories",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        onClick = { showResetFinanceDialog = true },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ActionGridTile(
                                        icon = Icons.Rounded.DeleteForever,
                                        title = "Delete All Messages",
                                        subtitle = "Wipe device, SIM & bin",
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        onClick = { showDeleteAllMessagesDialog = true },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Finance Currency Mode (Auto Location vs Manual) Card
                                val detectedCurr = remember(context) {
                                    com.ripple.chat.data.finance.CurrencyManager.detectDeviceCurrency(context)
                                }
                                val activeCurr = remember(appearance.currencyMode, appearance.manualCurrencyCode, context) {
                                    com.ripple.chat.data.finance.CurrencyManager.resolveActiveCurrency(
                                        context,
                                        appearance.currencyMode,
                                        appearance.manualCurrencyCode
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Finance Currency", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                                Text(
                                                    text = if (appearance.currencyMode == com.ripple.chat.data.finance.CurrencySelectionMode.AUTO) {
                                                        "Auto (${detectedCurr.currency.code} · ${detectedCurr.sourceLabel})"
                                                    } else {
                                                        "Manual (${activeCurr.currency.code} · ${activeCurr.currency.displayName})"
                                                    },
                                                    fontFamily = FigtreeFontFamily,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "${activeCurr.currency.symbol.trim()} ${activeCurr.currency.code}",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            com.ripple.chat.data.finance.CurrencySelectionMode.entries.forEach { mode ->
                                                val isSel = appearance.currencyMode == mode
                                                Surface(
                                                    onClick = { coroutineScope.launch { bromeSettings.setCurrencyMode(mode) } },
                                                    shape = CircleShape,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.weight(1f).height(34.dp).pressScale()
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(mode.label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            com.ripple.chat.data.finance.AppCurrency.entries.forEach { cur ->
                                                val isCurSel = appearance.currencyMode == com.ripple.chat.data.finance.CurrencySelectionMode.MANUAL &&
                                                    appearance.manualCurrencyCode == cur.code
                                                Surface(
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            bromeSettings.setManualCurrencyCode(cur.code)
                                                            bromeSettings.setCurrencyMode(com.ripple.chat.data.finance.CurrencySelectionMode.MANUAL)
                                                        }
                                                        BromeToast.show(context, "Currency set to ${cur.code} (${cur.symbol.trim()})")
                                                    },
                                                    shape = CircleShape,
                                                    color = if (isCurSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.height(32.dp).pressScale()
                                                ) {
                                                    Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = "${cur.symbol.trim()} ${cur.code}",
                                                            fontFamily = FigtreeFontFamily,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 11.sp,
                                                            color = if (isCurSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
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

                    // ── ABOUT & OPEN SOURCE LICENSES ──
                    val pkgInfo = remember(context) {
                        try {
                            context.packageManager.getPackageInfo(context.packageName, 0)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val appVerLabel = remember(pkgInfo) {
                        val verName = pkgInfo?.versionName ?: "3.0"
                        val verCode = if (pkgInfo != null) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
                        } else 18L
                        "Brome Messages v$verName ($verCode)"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsSectionTitle("ABOUT & LEGAL")
                        Surface(
                            onClick = { showLicensesDialog = true },
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().pressScale()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Gavel,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Open Source Licenses",
                                        fontFamily = BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$appVerLabel · Third-party notices",
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    colorPickerTarget?.let { target ->
        val initialInt = when (target) {
            "sender" -> themeConfig?.senderBubbleColor ?: MaterialTheme.colorScheme.primaryContainer.toArgb()
            "receiver" -> themeConfig?.receiverBubbleColor ?: MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
            else -> themeConfig?.customSeedColor ?: ThemeSettings.DEFAULT_COLOR
        }
        val title = when (target) {
            "sender" -> "Custom Sent Bubble Color"
            "receiver" -> "Custom Received Bubble Color"
            else -> "Custom Accent Seed Color"
        }
        var pickedColorInt by remember(target) { mutableIntStateOf(initialInt) }
        var hexDraft by remember(target) { mutableStateOf(String.format("#%06X", 0xFFFFFF and initialInt)) }
        val initHsv = remember(initialInt) {
            FloatArray(3).also { android.graphics.Color.colorToHSV(initialInt, it) }
        }
        var brightness by remember(target) { mutableFloatStateOf(initHsv[2].coerceIn(0.25f, 1f)) }

        AlertDialog(
            onDismissRequest = { colorPickerTarget = null },
            title = { Text(title, fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ColorWheel(
                        modifier = Modifier.size(200.dp),
                        brightness = brightness,
                        onColorSelected = { col ->
                            pickedColorInt = col
                            hexDraft = String.format("#%06X", 0xFFFFFF and col)
                        }
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Brightness: ${(brightness * 100).roundToInt()}%",
                            fontFamily = FigtreeFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = brightness,
                            onValueChange = { v ->
                                brightness = v
                                val hsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(pickedColorInt, hsv)
                                hsv[2] = v
                                val adjusted = android.graphics.Color.HSVToColor(hsv)
                                pickedColorInt = adjusted
                                hexDraft = String.format("#%06X", 0xFFFFFF and adjusted)
                            },
                            valueRange = 0.25f..1f
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(pickedColorInt))
                        )
                        OutlinedTextField(
                            value = hexDraft,
                            onValueChange = { raw ->
                                hexDraft = raw.take(9)
                                val cleaned = raw.trim().removePrefix("#")
                                if (cleaned.length == 6) {
                                    cleaned.toLongOrNull(16)?.let { parsed ->
                                        pickedColorInt = (0xFF000000L or parsed).toInt()
                                    }
                                }
                            },
                            label = { Text("Hex (#RRGGBB)") },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    coroutineScope.launch {
                        when (target) {
                            "sender" -> themeSettings.setSenderBubbleColor(pickedColorInt)
                            "receiver" -> themeSettings.setReceiverBubbleColor(pickedColorInt)
                            else -> themeSettings.setCustomSeedColor(pickedColorInt)
                        }
                    }
                    colorPickerTarget = null
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { colorPickerTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showResetFinanceDialog) {
        AlertDialog(
            onDismissRequest = { showResetFinanceDialog = false },
            icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Reset Finance Ledger?") },
            text = { Text("Clears tracked transactions, charts, and custom merchant category overrides. Your SMS messages remain untouched.") },
            confirmButton = {
                Button(
                    onClick = {
                        com.ripple.chat.data.finance.FinanceStateManager.clearFinanceData(context, clearCategoryOverrides = true)
                        showResetFinanceDialog = false
                        BromeToast.show(context, "Finance ledger reset")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showResetFinanceDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDeleteAllMessagesDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllMessagesDialog = false },
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete All Messages?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isDefaultSmsApp) {
                            "This permanently deletes all SMS, MMS, SIM card messages, drafts, scheduled messages, and Trash."
                        } else {
                            "Set Brome as Default SMS app to wipe system SMS/MMS. Continuing will still clear SIM/local caches, drafts, scheduled messages, and Trash."
                        },
                        fontFamily = FigtreeFontFamily,
                        fontSize = 13.sp
                    )
                    Surface(
                        onClick = { resetFinanceOnDeleteAll = !resetFinanceOnDeleteAll },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = resetFinanceOnDeleteAll,
                                onCheckedChange = { resetFinanceOnDeleteAll = it }
                            )
                            Text(
                                text = "Also reset Finance Ledger & category rules",
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllMessagesDialog = false
                        coroutineScope.launch {
                            smsRepo.deleteAllMessagesAndSim(resetFinance = resetFinanceOnDeleteAll)
                            BromeToast.show(
                                context,
                                if (resetFinanceOnDeleteAll) "All messages deleted & finance reset" else "All messages deleted"
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Everything") }
            },
            dismissButton = { TextButton(onClick = { showDeleteAllMessagesDialog = false }) { Text("Cancel") } }
        )
    }

    if (showBlockedDialog) {
        val blockedList = remember(simRefreshTick, showBlockedDialog) { smsRepo.getBlockedAddresses().sorted() }
        AlertDialog(
            onDismissRequest = { showBlockedDialog = false },
            title = { Text("Blocked Senders") },
            text = {
                if (blockedList.isEmpty()) {
                    Text("No numbers are currently blocked.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        blockedList.forEach { addr ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(addr, modifier = Modifier.weight(1f), fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp)
                                TextButton(onClick = {
                                    smsRepo.unblockAddress(addr)
                                    simRefreshTick++
                                    BromeToast.show(context, "Unblocked $addr")
                                }) { Text("Unblock") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBlockedDialog = false }) { Text("Close") } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            icon = { Icon(Icons.Rounded.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Open Source Licenses", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "LiquidGlass for Android",
                        fontFamily = BricolageFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Optical lens AGSL shader and navigation bar / FAB animation concepts adapted from github.com/QWEA0/Liquid-Glass-Android.",
                        fontFamily = FigtreeFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "MIT License\n\n" +
                                "Copyright (c) 2025-2026 pandadog\n\n" +
                                "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the \"Software\"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:\n\n" +
                                "The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.\n\n" +
                                "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(
                        text = "AndroidX, Jetpack Compose, Material3, Coil & libphonenumber",
                        fontFamily = BricolageFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Licensed under the Apache License, Version 2.0.",
                        fontFamily = FigtreeFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text("Close", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showAddCategoryDialog) {
        var catName by remember { mutableStateOf("") }
        var keywordsText by remember { mutableStateOf("") }
        var chosenColor by remember { mutableIntStateOf(0xFF2B6CB0.toInt()) }
        var dialogError by remember { mutableStateOf<String?>(null) }
        val palette = listOf(0xFF2B6CB0.toInt(), 0xFF2F855A.toInt(), 0xFF9C4136.toInt(), 0xFF6B46C1.toInt(), 0xFFB7791F.toInt())
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            title = { Text("New Custom Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = catName, onValueChange = { catName = it; dialogError = null }, label = { Text("Category Name") }, singleLine = true)
                    OutlinedTextField(value = keywordsText, onValueChange = { keywordsText = it; dialogError = null }, label = { Text("Keywords (comma-separated, unique)") })
                    if (dialogError != null) {
                        Text(dialogError!!, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .clickable { chosenColor = c },
                                contentAlignment = Alignment.Center
                            ) {
                                if (chosenColor == c) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = catName.trim()
                        if (trimmed.isNotEmpty()) {
                            val kws = keywordsText.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
                            val id = "CUSTOM_${trimmed.uppercase().replace(Regex("[^A-Z0-9]+"), "_")}_${System.currentTimeMillis() % 1000}"
                            val conflict = kws.firstNotNullOfOrNull { kw ->
                                CategoryKeywordManager.findConflictCategory(context, id, kw)?.let { kw to it }
                            }
                            if (conflict != null) {
                                val conflictLabel = themeConfig?.customCategories
                                    ?.firstOrNull { it.id == conflict.second }?.name
                                    ?: conflict.second.lowercase().replaceFirstChar { it.uppercase() }
                                dialogError = "\"${conflict.first}\" is already assigned to $conflictLabel"
                            } else {
                                coroutineScope.launch {
                                    themeSettings.addCustomCategory(CustomCategory(id = id, name = trimmed, color = chosenColor, iconName = "Category", defaultKeywords = kws))
                                }
                                showAddCategoryDialog = false
                            }
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddCategoryDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        fontFamily = FigtreeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun CategoryHubGridCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconShape: Shape,
    containerColor: Color,
    contentColor: Color,
    isSelected: Boolean,
    spinIcon: Boolean = false,
    pulseIcon: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgAnim by animateColorAsState(targetValue = containerColor, animationSpec = ExpressiveMotion.defaultEffects(), label = "hubBg")
    val fgAnim by animateColorAsState(targetValue = contentColor, animationSpec = ExpressiveMotion.defaultEffects(), label = "hubFg")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = bgAnim,
        modifier = modifier.height(104.dp).pressScale()
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(iconShape)
                        .background(fgAnim.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    val iconAnim = when {
                        spinIcon -> Modifier.expressiveIconSpin(durationMs = 14000)
                        pulseIcon -> Modifier.expressiveIconPulse()
                        else -> Modifier
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fgAnim,
                        modifier = Modifier
                            .size(20.dp)
                            .expressiveIconBounce(trigger = isSelected)
                            .then(iconAnim)
                    )
                }
                if (isSelected) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = fgAnim, modifier = Modifier.size(18.dp))
                }
            }
            Column {
                Text(
                    text = title,
                    fontFamily = BricolageFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    color = fgAnim
                )
                Text(
                    text = subtitle,
                    fontFamily = FigtreeFontFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = fgAnim.copy(alpha = 0.80f)
                )
            }
        }
    }
}

@Composable
private fun ActionGridTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var clicks by remember { mutableIntStateOf(0) }
    Surface(
        onClick = {
            clicks++
            onClick()
        },
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        modifier = modifier.height(94.dp).pressScale()
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp).expressiveIconBounce(trigger = clicks)
            )
            Column {
                Text(title, fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1, color = contentColor)
                Text(subtitle, fontFamily = FigtreeFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = contentColor.copy(alpha = 0.80f))
            }
        }
    }
}

@Composable
private fun SettingsToggleCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    itemShape: Shape = RoundedCornerShape(24.dp),
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = itemShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp).expressiveIconBounce(trigger = checked)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = BricolageFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontFamily = FigtreeFontFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

private fun themeModeDisplayName(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "System"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.PURE_WHITE -> "Pure White"
    ThemeMode.DARK -> "Dark"
    ThemeMode.AMOLED -> "AMOLED"
}

private fun backgroundPresetIcon(design: BackgroundDesign): ImageVector = when (design) {
    BackgroundDesign.SHARDS -> Icons.Rounded.AutoAwesomeMosaic
    BackgroundDesign.BLOBS -> Icons.Rounded.BubbleChart
    BackgroundDesign.WAVES -> Icons.Rounded.Waves
    BackgroundDesign.SHAPES -> Icons.Rounded.Interests
    BackgroundDesign.CONTOURS -> Icons.Rounded.Terrain
    BackgroundDesign.DOTS -> Icons.Rounded.Grain
    BackgroundDesign.MIST -> Icons.Rounded.CloudQueue
    BackgroundDesign.AURORA -> Icons.Rounded.AutoAwesome
    BackgroundDesign.RIPPLES -> Icons.Rounded.RadioButtonChecked
    BackgroundDesign.GRID_GLOW -> Icons.Rounded.GridOn
    BackgroundDesign.STARBURST -> Icons.Rounded.Flare
    BackgroundDesign.PLAIN -> Icons.Rounded.CropSquare
    BackgroundDesign.AMOLED -> Icons.Rounded.Contrast
}

@Composable
private fun ColorWheel(
    modifier: Modifier = Modifier,
    brightness: Float = 1f,
    onColorSelected: (Int) -> Unit
) {
    Canvas(
        modifier = modifier
            .pointerInput(brightness) {
                detectDragGestures { change, _ ->
                    handleWheelTouch(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat(), brightness, onColorSelected)
                }
            }
            .pointerInput(brightness) {
                detectTapGestures { offset ->
                    handleWheelTouch(offset.x, offset.y, size.width.toFloat(), size.height.toFloat(), brightness, onColorSelected)
                }
            }
    ) {
        val r = min(size.width, size.height) / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val colors = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
        drawCircle(
            brush = Brush.sweepGradient(colors, center = Offset(cx, cy)),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color.Transparent),
                center = Offset(cx, cy),
                radius = r
            ),
            radius = r,
            center = Offset(cx, cy)
        )
        if (brightness < 0.99f) {
            drawCircle(
                color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.75f)),
                radius = r,
                center = Offset(cx, cy)
            )
        }
    }
}

private fun handleWheelTouch(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    brightness: Float,
    onColorSelected: (Int) -> Unit
) {
    val r = min(width, height) / 2f
    val cx = width / 2f
    val cy = height / 2f
    val dx = x - cx
    val dy = y - cy
    val d = sqrt(dx * dx + dy * dy)
    if (d <= r && r > 0f) {
        var theta = atan2(dy.toDouble(), dx.toDouble()) * 180.0 / Math.PI
        if (theta < 0) theta += 360.0
        val hsv = floatArrayOf(theta.toFloat(), (d / r).coerceIn(0f, 1f), brightness.coerceIn(0.25f, 1f))
        onColorSelected(android.graphics.Color.HSVToColor(hsv))
    }
}
