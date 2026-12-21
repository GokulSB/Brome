package com.ripple.chat.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.ripple.chat.data.BromeAppearance
import com.ripple.chat.data.ThemeConfig
import com.ripple.chat.data.ThemeMode
import com.ripple.chat.data.ThemeSettings

val LocalThemeConfig = compositionLocalOf<ThemeConfig?> { null }
val LocalBromeAppearance = compositionLocalOf { BromeAppearance() }
val LocalBromeDensityApplied = compositionLocalOf { false }
val LocalIsDarkTheme = compositionLocalOf { false }
val LocalThemeMode = compositionLocalOf { ThemeMode.SYSTEM }

val ExpressiveLightColorScheme = lightColorScheme(
    primary = Color(0xFF9C4136),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDAD3),
    onPrimaryContainer = Color(0xFF561E15),
    secondary = Color(0xFF6B4C47),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4DDD8),
    onSecondaryContainer = Color(0xFF2C1512),
    tertiary = Color(0xFFE6C36A),
    onTertiary = Color(0xFF3A2A00),
    tertiaryContainer = Color(0xFFFCE4A6),
    onTertiaryContainer = Color(0xFF3A2A00),
    background = Color(0xFFFFF8F7),
    onBackground = Color(0xFF231918),
    surface = Color(0xFFFFF8F7),
    onSurface = Color(0xFF231918),
    surfaceVariant = Color(0xFFF5E3DF),
    onSurfaceVariant = Color(0xFF534341),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF0EE),
    surfaceContainer = Color(0xFFF5E3DF),
    surfaceContainerHigh = Color(0xFFEEDAD5),
    surfaceContainerHighest = Color(0xFFE6CFC9),
    outline = Color(0xFF857370),
    outlineVariant = Color(0xFFD8C2BE),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val ExpressiveDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB4A6),
    onPrimary = Color(0xFF561E15),
    primaryContainer = Color(0xFF7A2C20),
    onPrimaryContainer = Color(0xFFFFDAD3),
    secondary = Color(0xFFE8D3CE),
    onSecondary = Color(0xFF442925),
    secondaryContainer = Color(0xFF5C4340),
    onSecondaryContainer = Color(0xFFF7E4DF),
    tertiary = Color(0xFFE6C36A),
    onTertiary = Color(0xFF3A2A00),
    tertiaryContainer = Color(0xFF5A4616),
    onTertiaryContainer = Color(0xFFF7DC8E),
    background = Color(0xFF1A1110),
    onBackground = Color(0xFFF7E4DF),
    surface = Color(0xFF1A1110),
    onSurface = Color(0xFFF7E4DF),
    surfaceVariant = Color(0xFF2B201E),
    onSurfaceVariant = Color(0xFFDCC1BB),
    surfaceContainerLowest = Color(0xFF2A0F0B),
    surfaceContainerLow = Color(0xFF231918),
    surfaceContainer = Color(0xFF2B201E),
    surfaceContainerHigh = Color(0xFF342825),
    surfaceContainerHighest = Color(0xFF3A2C29),
    outline = Color(0xFF857370),
    outlineVariant = Color(0xFF534341),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val PureWhiteColorScheme = lightColorScheme(
    primary = ExpressiveLightPrimary,
    onPrimary = ExpressiveLightOnPrimary,
    primaryContainer = ExpressiveLightPrimaryContainer,
    onPrimaryContainer = ExpressiveLightOnPrimaryContainer,
    secondary = Color(0xFF5F5655),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEBE7E6),
    onSecondaryContainer = Color(0xFF231918),
    tertiary = ExpressiveGold,
    onTertiary = OnExpressiveGold,
    tertiaryContainer = Color(0xFFFCE4A6),
    onTertiaryContainer = OnExpressiveGold,
    background = PureWhiteBackground,
    onBackground = PureWhiteOnSurface,
    surface = PureWhiteSurface,
    onSurface = PureWhiteOnSurface,
    surfaceVariant = PureWhiteSurfaceContainer,
    onSurfaceVariant = PureWhiteOnSurfaceVariant,
    surfaceContainerLowest = PureWhiteSurfaceContainerLowest,
    surfaceContainerLow = PureWhiteSurfaceContainerLow,
    surfaceContainer = PureWhiteSurfaceContainer,
    surfaceContainerHigh = PureWhiteSurfaceContainerHigh,
    surfaceContainerHighest = PureWhiteSurfaceContainerHighest,
    outline = PureWhiteOutline,
    outlineVariant = PureWhiteOutlineVariant,
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val AmoledColorScheme = darkColorScheme(
    primary = ExpressiveDarkPrimary,
    onPrimary = ExpressiveDarkOnPrimary,
    primaryContainer = AmoledPrimaryContainer,
    onPrimaryContainer = ExpressiveDarkOnPrimaryContainer,
    secondary = Color(0xFFE8D3CE),
    onSecondary = Color(0xFF332624),
    secondaryContainer = Color(0xFF242020),
    onSecondaryContainer = Color(0xFFF5ECEA),
    tertiary = ExpressiveGold,
    onTertiary = OnExpressiveGold,
    tertiaryContainer = Color(0xFF473710),
    onTertiaryContainer = Color(0xFFF7DC8E),
    background = AmoledBackground,
    onBackground = AmoledOnSurface,
    surface = AmoledSurface,
    onSurface = AmoledOnSurface,
    surfaceVariant = AmoledSurfaceContainer,
    onSurfaceVariant = AmoledOnSurfaceVariant,
    surfaceContainerLowest = AmoledSurfaceContainerLowest,
    surfaceContainerLow = AmoledSurfaceContainerLow,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = AmoledSurfaceContainerHighest,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineVariant,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

fun createSeedColorScheme(seed: Color, darkTheme: Boolean): ColorScheme {
    val base = if (darkTheme) ExpressiveDarkColorScheme else ExpressiveLightColorScheme
    return applyCustomSeed(base, seed, darkTheme)
}

fun applyCustomSeed(base: ColorScheme, seed: Color, isDark: Boolean): ColorScheme {
    if (seed.toArgb() == ThemeSettings.DEFAULT_COLOR) return base
    val primary = if (isDark) {
        Color(ColorUtils.blendARGB(seed.toArgb(), android.graphics.Color.WHITE, 0.42f))
    } else {
        Color(ColorUtils.blendARGB(seed.toArgb(), android.graphics.Color.BLACK, 0.22f))
    }
    val onPrimary = if (ColorUtils.calculateLuminance(primary.toArgb()) > 0.42) Color(0xFF1A1412) else Color.White
    val primaryContainer = if (isDark) {
        Color(ColorUtils.blendARGB(seed.toArgb(), android.graphics.Color.BLACK, 0.52f))
    } else {
        Color(ColorUtils.blendARGB(seed.toArgb(), android.graphics.Color.WHITE, 0.78f))
    }
    val onPrimaryContainer = if (ColorUtils.calculateLuminance(primaryContainer.toArgb()) > 0.45) Color(0xFF1A1412) else Color(0xFFFCEEEE)
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer
    )
}

val MeadowDarkColorScheme = ExpressiveDarkColorScheme
val MeadowLightColorScheme = ExpressiveLightColorScheme

@Composable
fun BromeTheme(
    dynamicColorEnabled: Boolean = false,
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeMode: ThemeMode = LocalThemeConfig.current?.themeMode ?: ThemeMode.SYSTEM,
    seedColor: Int = ThemeSettings.DEFAULT_COLOR,
    appearance: BromeAppearance = LocalBromeAppearance.current,
    content: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val effectiveDark = when (themeMode) {
        ThemeMode.LIGHT, ThemeMode.PURE_WHITE -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> darkTheme
    }
    val colorScheme = if (dynamicColorEnabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        val dynamic = if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        when (themeMode) {
            ThemeMode.AMOLED -> dynamic.copy(
                background = AmoledBackground,
                surface = AmoledSurface,
                surfaceContainerLowest = AmoledSurfaceContainerLowest,
                surfaceContainerLow = AmoledSurfaceContainerLow,
                surfaceContainer = AmoledSurfaceContainer,
                surfaceContainerHigh = AmoledSurfaceContainerHigh,
                surfaceContainerHighest = AmoledSurfaceContainerHighest
            )
            ThemeMode.PURE_WHITE -> dynamic.copy(
                background = PureWhiteBackground,
                surface = PureWhiteSurface,
                surfaceContainerLowest = PureWhiteSurfaceContainerLowest,
                surfaceContainerLow = PureWhiteSurfaceContainerLow,
                surfaceContainer = PureWhiteSurfaceContainer,
                surfaceContainerHigh = PureWhiteSurfaceContainerHigh,
                surfaceContainerHighest = PureWhiteSurfaceContainerHighest
            )
            else -> dynamic
        }
    } else {
        val base = when (themeMode) {
            ThemeMode.PURE_WHITE -> PureWhiteColorScheme
            ThemeMode.AMOLED -> AmoledColorScheme
            else -> if (effectiveDark) ExpressiveDarkColorScheme else ExpressiveLightColorScheme
        }
        applyCustomSeed(base, Color(seedColor), effectiveDark)
    }

    val (titleFont, bodyFont) = getAppFontFamilies(appearance.typefaceStyle)
    val typography = remember(titleFont, bodyFont) { getAppTypography(titleFont, bodyFont) }

    val cornerBase = appearance.cornerRadius.coerceIn(8f, 40f)
    val shapes = remember(cornerBase) {
        Shapes(
            extraSmall = RoundedCornerShape((cornerBase * 0.30f).coerceAtLeast(4f).dp),
            small = RoundedCornerShape((cornerBase * 0.54f).coerceAtLeast(8f).dp),
            medium = RoundedCornerShape((cornerBase * 0.70f).coerceAtLeast(10f).dp),
            large = RoundedCornerShape(cornerBase.dp),
            extraLarge = RoundedCornerShape((cornerBase * 1.22f).coerceAtMost(44f).dp)
        )
    }

    val currentDensity = LocalDensity.current
    val alreadyScaled = LocalBromeDensityApplied.current
    val targetDpiScale = appearance.dpiScale.coerceIn(0.75f, 1.35f)
    val targetFontScale = appearance.textSizeScale.scale
    val scaledDensity = remember(currentDensity, alreadyScaled, targetDpiScale, targetFontScale) {
        if (alreadyScaled) {
            currentDensity
        } else {
            Density(
                density = currentDensity.density * targetDpiScale,
                fontScale = targetFontScale
            )
        }
    }

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalBromeDensityApplied provides true,
        LocalIsDarkTheme provides effectiveDark,
        LocalThemeMode provides themeMode,
        LocalAppFontFamilies provides Pair(titleFont, bodyFont)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
