package com.ripple.chat.theme

import androidx.compose.ui.graphics.Color

// Expressive Light Theme Tokens
val ExpressiveLightBackground = Color(0xFFFFF8F7)
val ExpressiveLightSurface = Color(0xFFFFF8F7)
val ExpressiveLightSurfaceContainerLowest = Color(0xFFFFFFFF)
val ExpressiveLightSurfaceContainerLow = Color(0xFFFFF0EE)
val ExpressiveLightSurfaceContainer = Color(0xFFF5E3DF)
val ExpressiveLightSurfaceContainerHigh = Color(0xFFEEDAD5)
val ExpressiveLightSurfaceContainerHighest = Color(0xFFE6CFC9)
val ExpressiveLightPrimaryContainer = Color(0xFFFFDAD3)
val ExpressiveLightOnPrimaryContainer = Color(0xFF561E15)
val ExpressiveLightPrimary = Color(0xFF9C4136)
val ExpressiveLightOnPrimary = Color(0xFFFFFFFF)
val ExpressiveLightOnSurface = Color(0xFF231918)
val ExpressiveLightOnSurfaceVariant = Color(0xFF534341)
val ExpressiveLightOutline = Color(0xFF857370)

// Pure White Theme Tokens
val PureWhiteBackground = Color(0xFFFFFFFF)
val PureWhiteSurface = Color(0xFFFFFFFF)
val PureWhiteSurfaceContainerLowest = Color(0xFFFFFFFF)
val PureWhiteSurfaceContainerLow = Color(0xFFFAFAFC)
val PureWhiteSurfaceContainer = Color(0xFFF3F3F6)
val PureWhiteSurfaceContainerHigh = Color(0xFFEBEBEF)
val PureWhiteSurfaceContainerHighest = Color(0xFFE2E2E8)
val PureWhiteOnSurface = Color(0xFF141416)
val PureWhiteOnSurfaceVariant = Color(0xFF525258)
val PureWhiteOutline = Color(0xFF8A8A92)
val PureWhiteOutlineVariant = Color(0xFFE0E0E6)

// Expressive Dark Theme Tokens (Matching M3 Expressive Mockup)
val ExpressiveDarkBackground = Color(0xFF1A1110)
val ExpressiveDarkSurface = Color(0xFF1A1110)
val ExpressiveDarkSurfaceContainerLowest = Color(0xFF2A0F0B)
val ExpressiveDarkSurfaceContainerLow = Color(0xFF231918)
val ExpressiveDarkSurfaceContainer = Color(0xFF2B201E)
val ExpressiveDarkSurfaceContainerHigh = Color(0xFF342825)
val ExpressiveDarkSurfaceContainerHighest = Color(0xFF3A2C29)
val ExpressiveDarkPrimaryContainer = Color(0xFF7A2C20)
val ExpressiveDarkOnPrimaryContainer = Color(0xFFFFDAD3)
val ExpressiveDarkPrimary = Color(0xFFFFB4A6)
val ExpressiveDarkOnPrimary = Color(0xFF561E15)
val ExpressiveDarkOnSurface = Color(0xFFF7E4DF)
val ExpressiveDarkOnSurfaceVariant = Color(0xFFDCC1BB)
val ExpressiveDarkOutline = Color(0xFF857370)

// AMOLED Pure Black Theme Tokens
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF000000)
val AmoledSurfaceContainerLowest = Color(0xFF000000)
val AmoledSurfaceContainerLow = Color(0xFF0A0A0A)
val AmoledSurfaceContainer = Color(0xFF121214)
val AmoledSurfaceContainerHigh = Color(0xFF1C1C1F)
val AmoledSurfaceContainerHighest = Color(0xFF26262A)
val AmoledPrimaryContainer = Color(0xFF5E1F16)
val AmoledOnSurface = Color(0xFFF7F2F0)
val AmoledOnSurfaceVariant = Color(0xFFC8BEBC)
val AmoledOutline = Color(0xFF706B6A)
val AmoledOutlineVariant = Color(0xFF2C2C30)

// Expressive Semantic & Accent Tokens
val VerifiedGreen = Color(0xFF3DDC97)
val VerifiedGreenLight = Color(0xFF1E9E63)
val OnVerifiedGreen = Color(0xFF0A2A1B)
val OnVerifiedGreenLight = Color(0xFFFFFFFF)
val ChipMutedBgDark = Color(0xFF442925)
val OtpSubtleTextDark = Color(0xFFF2C5BC)
val ExpressiveGold = Color(0xFFE6C36A)
val OnExpressiveGold = Color(0xFF3A2A00)

// Fixed Status Colors
val BadgeGreen = Color(0xFF3DDC97)
val BadgeRed = Color(0xFFEA3323)
val OnlineGreen = Color(0xFF3DDC97)

// Avatar Accent Colors (Light / Dark)
data class AvatarColorPair(val bgLight: Color, val bgDark: Color)

val AvatarAccentPairs = listOf(
    AvatarColorPair(Color(0xFFFFDAD3), Color(0xFF7A2C20)), // Terracotta
    AvatarColorPair(Color(0xFFFCE0A6), Color(0xFF5A4616)), // Gold
    AvatarColorPair(Color(0xFFF4DDD8), Color(0xFF5C4340)), // Warm Umber
    AvatarColorPair(Color(0xFFD8E8C8), Color(0xFF3D4D2E))  // Sage
)

val AvatarLetterLight = Color(0xFF3A0B01)
val AvatarLetterDark = Color(0xFFFFDAD3)

// Decorative Shape Colors
val DecorPeachLight = Color(0xFFFFDAD3)
val DecorPeachDark = Color(0xFF7A2C20)
val DecorYellowLight = Color(0xFFF7DC8E)
val DecorYellowDark = Color(0xFF5A4616)
val DecorGreenLight = Color(0xFFD8E8C8)
val DecorGreenDark = Color(0xFF3D4D2E)

// Legacy / Settings Fallbacks
val SettingsChatsAccent = Color(0xFF9C4136)
val SettingsChatsAccentBg = Color(0xFF2B201E)
val SettingsCategorizationAccent = Color(0xFFE6C36A)
val SettingsCategorizationAccentBg = Color(0xFF342825)
val SettingsThemeAccent = Color(0xFFFFB4A6)
val SettingsThemeAccentBg = Color(0xFF7A2C20)
val SettingsMutedAccent = Color(0xFFA08C89)
val SettingsMutedAccentBg = Color(0xFF2B201E)
