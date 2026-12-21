package com.ripple.chat.ui.onboarding

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ripple.chat.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(onNavigateToMain: () -> Unit) {
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("RippleChatPrefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var permTick by remember { mutableIntStateOf(0) }
    var headerVisible by remember { mutableStateOf(false) }
    var cardsVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        headerVisible = true
        delay(90)
        cardsVisible = true
    }

    val launchMain = {
        sharedPrefs.edit().putBoolean("hasCompletedOnboarding", true).apply()
        onNavigateToMain()
    }

    fun checkDefaultSms(): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            rm?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    } catch (_: Exception) {
        false
    }

    fun hasPerm(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    val isDefaultSms by remember(permTick) { derivedStateOf { checkDefaultSms() } }
    val hasSmsPerm by remember(permTick) {
        derivedStateOf {
            hasPerm(Manifest.permission.READ_SMS) &&
                hasPerm(Manifest.permission.RECEIVE_SMS) &&
                hasPerm(Manifest.permission.SEND_SMS)
        }
    }
    val hasContactsPerm by remember(permTick) { derivedStateOf { hasPerm(Manifest.permission.READ_CONTACTS) } }
    val hasPhonePerm by remember(permTick) { derivedStateOf { hasPerm(Manifest.permission.READ_PHONE_STATE) } }
    val hasNotifPerm by remember(permTick) {
        derivedStateOf {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                hasPerm(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val missingPermissions by remember(permTick) {
        derivedStateOf {
            buildList {
                if (!hasPerm(Manifest.permission.READ_SMS)) add(Manifest.permission.READ_SMS)
                if (!hasPerm(Manifest.permission.SEND_SMS)) add(Manifest.permission.SEND_SMS)
                if (!hasPerm(Manifest.permission.RECEIVE_SMS)) add(Manifest.permission.RECEIVE_SMS)
                if (!hasPerm(Manifest.permission.READ_CONTACTS)) add(Manifest.permission.READ_CONTACTS)
                if (!hasPerm(Manifest.permission.READ_PHONE_STATE)) add(Manifest.permission.READ_PHONE_STATE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !hasPerm(Manifest.permission.POST_NOTIFICATIONS)
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permTick++
    }

    var finishAfterRole by remember { mutableStateOf(false) }
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        permTick++
        if (finishAfterRole) {
            finishAfterRole = false
            launchMain()
        }
    }

    val requestDefaultSms: (Boolean) -> Unit = { thenFinish ->
        finishAfterRole = thenFinish
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS) && !roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
            } else if (thenFinish) {
                launchMain()
            }
        } else {
            if (Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) {
                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
                roleLauncher.launch(intent)
            } else if (thenFinish) {
                launchMain()
            }
        }
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })

    // Ambient expressive motion for hero showcase
    val infiniteTransition = rememberInfiniteTransition(label = "onboardingHero")
    val slowRotate by infiniteTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heroRotate"
    )
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heroFloat"
    )

    val onboardAppearance = LocalBromeAppearance.current
    Box(modifier = Modifier.fillMaxSize()) {
        BromeBackground(
            design = onboardAppearance.backgroundDesign,
            seed = onboardAppearance.backgroundSeed,
            washLevel = onboardAppearance.gradientWashLevel
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Expressive Wordmark & Page Counter Pill
            AnimatedVisibility(
                visible = headerVisible,
                enter = fadeIn(ExpressiveMotion.defaultEffects()) +
                    slideInVertically(ExpressiveMotion.defaultSpatial()) { -it / 2 }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "BROME MESSAGES",
                            fontFamily = FigtreeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Brome",
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 30.sp,
                            letterSpacing = (-0.8).sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    TextButton(
                        onClick = launchMain,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = "Skip",
                            fontFamily = FigtreeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3-Page Expressive Pager
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(6.dp))

                    // Organic Hero Visual
                    OnboardingHeroEmblem(
                        page = page,
                        rotationDeg = slowRotate,
                        floatY = floatOffset
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    AnimatedVisibility(
                        visible = cardsVisible,
                        enter = fadeIn(ExpressiveMotion.defaultEffects()) +
                            scaleIn(initialScale = 0.94f, animationSpec = ExpressiveMotion.defaultSpatial())
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val headline = when (page) {
                                0 -> "Expressive messaging,\nprivate by design."
                                1 -> "Smart OTP & Finance,\nzero cloud upload."
                                else -> "Ready to take\nover your inbox?"
                            }
                            val subtitle = when (page) {
                                0 -> "Morphing shapes, tactile motion, and clean category pills keep every thread effortless."
                                1 -> "Auto-expiring one-tap verification codes, scam link guards, and offline bank tracking."
                                else -> "Grant SMS, notification, and contact access so Brome can deliver your messages live."
                            }

                            Text(
                                text = headline,
                                fontFamily = BricolageFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 26.sp,
                                lineHeight = 30.sp,
                                letterSpacing = (-0.6).sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = subtitle,
                                fontFamily = FigtreeFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            when (page) {
                                0 -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        FeatureItem(
                                            icon = Icons.Rounded.ChatBubbleOutline,
                                            iconShape = Cookie8Shape,
                                            itemShape = expressiveGroupedShape(0, 3, 28.dp, 8.dp),
                                            title = "M3 Expressive Clarity",
                                            subtitle = "Fluid tactile cards, theme studio, and DPI & font scaling."
                                        )
                                        FeatureItem(
                                            icon = Icons.Rounded.Swipe,
                                            iconShape = ExpressiveDiagonalLeafShape,
                                            itemShape = expressiveGroupedShape(1, 3, 28.dp, 8.dp),
                                            title = "Fast Inbox Gestures",
                                            subtitle = "Swipe to archive or delete, pin starred chats, and draft sync."
                                        )
                                        FeatureItem(
                                            icon = Icons.Rounded.NotificationsActive,
                                            iconShape = Sunny12Shape,
                                            itemShape = expressiveGroupedShape(2, 3, 28.dp, 8.dp),
                                            title = "Rich Smart Notifications",
                                            subtitle = "Reply inline or copy OTP codes right from rich notifications."
                                        )
                                    }
                                }
                                1 -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        FeatureItem(
                                            icon = Icons.Rounded.Password,
                                            iconShape = Sunny12Shape,
                                            itemShape = expressiveGroupedShape(0, 3, 28.dp, 8.dp),
                                            title = "Auto-Expiring OTP Banner",
                                            subtitle = "Shows fresh verification codes once and clears automatically after expiry."
                                        )
                                        FeatureItem(
                                            icon = Icons.Rounded.AccountBalanceWallet,
                                            iconShape = ExpressiveDiagonalLeafShape,
                                            itemShape = expressiveGroupedShape(1, 3, 28.dp, 8.dp),
                                            title = "On-Device Finance Ledger",
                                            subtitle = "Live 7-day spend, 6-month charts, and CSV export computed locally."
                                        )
                                        FeatureItem(
                                            icon = Icons.Rounded.Shield,
                                            iconShape = ExpressiveShieldBadgeShape,
                                            itemShape = expressiveGroupedShape(2, 3, 28.dp, 8.dp),
                                            title = "Link Guard & Spam Silence",
                                            subtitle = "Checks risky links before opening and quiets blocked senders."
                                        )
                                    }
                                }
                                else -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        PermissionChecklistRow(
                                            icon = Icons.Rounded.MarkChatRead,
                                            iconShape = Sunny12Shape,
                                            itemShape = expressiveGroupedShape(0, 4, 28.dp, 8.dp),
                                            title = "Default SMS App",
                                            subtitle = "Required by Android to receive and store SMS/MMS.",
                                            granted = isDefaultSms,
                                            actionLabel = "Set Default",
                                            onClick = { requestDefaultSms(false) }
                                        )
                                        PermissionChecklistRow(
                                            icon = Icons.Rounded.Sms,
                                            iconShape = Cookie8Shape,
                                            itemShape = expressiveGroupedShape(1, 4, 28.dp, 8.dp),
                                            title = "SMS & MMS Permissions",
                                            subtitle = "Read inbox history, classify OTPs, and send replies.",
                                            granted = hasSmsPerm,
                                            actionLabel = "Allow",
                                            onClick = {
                                                permLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.READ_SMS,
                                                        Manifest.permission.SEND_SMS,
                                                        Manifest.permission.RECEIVE_SMS
                                                    )
                                                )
                                            }
                                        )
                                        PermissionChecklistRow(
                                            icon = Icons.Rounded.Notifications,
                                            iconShape = ExpressiveShieldBadgeShape,
                                            itemShape = expressiveGroupedShape(2, 4, 28.dp, 8.dp),
                                            title = "Live Notifications",
                                            subtitle = "Instant message alerts, inline reply, and OTP chips.",
                                            granted = hasNotifPerm,
                                            actionLabel = "Allow",
                                            onClick = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                                                }
                                            }
                                        )
                                        PermissionChecklistRow(
                                            icon = Icons.Rounded.Contacts,
                                            iconShape = ExpressiveDiagonalLeafShape,
                                            itemShape = expressiveGroupedShape(3, 4, 28.dp, 8.dp),
                                            title = "Contacts & Dual-SIM",
                                            subtitle = "Match sender names and detect active SIM slots.",
                                            granted = hasContactsPerm && hasPhonePerm,
                                            actionLabel = "Allow",
                                            onClick = {
                                                permLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.READ_CONTACTS,
                                                        Manifest.permission.READ_PHONE_STATE
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Expressive Pill Page Indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(
                        targetValue = if (selected) 28.dp else 10.dp,
                        animationSpec = ExpressiveMotion.fastSpatial(),
                        label = "indicatorWidth"
                    )
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        animationSpec = ExpressiveMotion.defaultEffects(),
                        label = "indicatorColor"
                    )
                    Box(
                        modifier = Modifier
                            .height(10.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(pillColor)
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tactile Morphing Expressive CTA
            val ctaInteraction = remember { MutableInteractionSource() }
            val ctaShape = rememberPressedCornerShape(
                interactionSource = ctaInteraction,
                rest = 28.dp,
                pressed = 14.dp
            )

            Button(
                onClick = {
                    when {
                        pagerState.currentPage < 2 -> {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = pagerState.currentPage + 1,
                                    animationSpec = ExpressiveMotion.defaultSpatial()
                                )
                            }
                        }
                        missingPermissions.isNotEmpty() -> {
                            permLauncher.launch(missingPermissions.toTypedArray())
                        }
                        !isDefaultSms -> {
                            requestDefaultSms(true)
                        }
                        else -> launchMain()
                    }
                },
                interactionSource = ctaInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .pressScale(),
                shape = ctaShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                AnimatedContent(
                    targetState = Triple(pagerState.currentPage, missingPermissions.isNotEmpty(), isDefaultSms),
                    transitionSpec = {
                        (fadeIn(ExpressiveMotion.fastEffects()) + scaleIn(initialScale = 0.96f)) togetherWith
                            fadeOut(ExpressiveMotion.fastEffects())
                    },
                    label = "ctaLabel"
                ) { (page, hasMissingPerms, defaultSmsHeld) ->
                    val label = when {
                        page < 2 -> "Next"
                        hasMissingPerms -> "Grant Permissions"
                        !defaultSmsHeld -> "Set Default & Start"
                        else -> "Open Inbox"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = label,
                            fontFamily = FigtreeFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun OnboardingHeroEmblem(
    page: Int,
    rotationDeg: Float,
    floatY: Float
) {
    val bgShape = when (page) {
        0 -> Sunny12Shape
        1 -> ExpressiveShieldBadgeShape
        else -> Cookie8Shape
    }
    val innerShape = when (page) {
        0 -> Cookie8Shape
        1 -> ExpressiveDiagonalLeafShape
        else -> Flower6Shape()
    }
    val icon = when (page) {
        0 -> Icons.Rounded.ChatBubble
        1 -> Icons.Rounded.VerifiedUser
        else -> Icons.Rounded.RocketLaunch
    }
    val containerColor by animateColorAsState(
        targetValue = when (page) {
            0 -> MaterialTheme.colorScheme.primaryContainer
            1 -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "heroContainerColor"
    )
    val contentTint by animateColorAsState(
        targetValue = when (page) {
            0 -> MaterialTheme.colorScheme.onPrimaryContainer
            1 -> MaterialTheme.colorScheme.onTertiaryContainer
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "heroContentTint"
    )

    Box(
        modifier = Modifier
            .size(132.dp)
            .graphicsLayer { translationY = floatY },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(124.dp)
                .graphicsLayer { rotationZ = rotationDeg }
                .clip(bgShape)
                .background(containerColor.copy(alpha = 0.55f))
        )
        Box(
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer { rotationZ = -rotationDeg * 0.6f }
                .clip(innerShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(ExpressiveMotion.fastEffects()) +
                        scaleIn(initialScale = 0.72f, animationSpec = ExpressiveMotion.fastSpatial())) togetherWith
                        fadeOut(ExpressiveMotion.fastEffects())
                },
                label = "heroIcon"
            ) { activeIcon ->
                Icon(
                    imageVector = activeIcon,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionChecklistRow(
    icon: ImageVector,
    iconShape: Shape,
    itemShape: Shape,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    val badgeBg by animateColorAsState(
        targetValue = if (granted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "permBadgeBg"
    )
    val badgeFg by animateColorAsState(
        targetValue = if (granted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "permBadgeFg"
    )
    val scale by animateFloatAsState(
        targetValue = if (granted) 1f else 0.99f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "permRowScale"
    )

    Surface(
        onClick = onClick,
        shape = itemShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pressScale()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(iconShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = BricolageFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontFamily = FigtreeFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = CircleShape,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (granted) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Granted",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (granted) "Ready" else actionLabel,
                        fontFamily = FigtreeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (granted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun FeatureItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconShape: Shape = Cookie8Shape,
    itemShape: Shape = RoundedCornerShape(28.dp)
) {
    Surface(
        shape = itemShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(scaleFactor = 0.98f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(iconShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = BricolageFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontFamily = FigtreeFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
