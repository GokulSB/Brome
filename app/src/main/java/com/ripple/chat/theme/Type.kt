package com.ripple.chat.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ripple.chat.R
import com.ripple.chat.data.TypefaceStyle

@OptIn(ExperimentalTextApi::class)
private fun variableFontFamily(resId: Int, weights: List<FontWeight>): FontFamily {
    return try {
        FontFamily(
            weights.map { w ->
                Font(
                    resId = resId,
                    weight = w,
                    style = FontStyle.Normal,
                    variationSettings = FontVariation.Settings(
                        FontVariation.weight(w.weight)
                    )
                )
            }
        )
    } catch (_: Throwable) {
        FontFamily.SansSerif
    }
}

private fun createTypefaceFont(name: String, style: Int, fallback: FontFamily): FontFamily {
    return try {
        FontFamily(android.graphics.Typeface.create(name, style))
    } catch (_: Throwable) {
        fallback
    }
}

val BundledBricolageFontFamily: FontFamily by lazy {
    variableFontFamily(
        R.font.bricolage_variable,
        listOf(FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
    )
}

val BundledFigtreeFontFamily: FontFamily by lazy {
    variableFontFamily(
        R.font.figtree_variable,
        listOf(
            FontWeight.Normal,
            FontWeight.Medium,
            FontWeight.SemiBold,
            FontWeight.Bold,
            FontWeight.ExtraBold
        )
    )
}

val JetBrainsMonoFontFamily: FontFamily by lazy {
    variableFontFamily(
        R.font.jetbrains_mono_variable,
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.Bold, FontWeight.ExtraBold)
    )
}

// 1. TIDE (Expressive Bricolage Grotesque display + Figtree body)
val TideTitleFontFamily: FontFamily get() = BundledBricolageFontFamily
val TideBodyFontFamily: FontFamily get() = BundledFigtreeFontFamily

val DefaultBricolageFontFamily: FontFamily get() = TideTitleFontFamily
val DefaultFigtreeFontFamily: FontFamily get() = TideBodyFontFamily

// 2. ROUNDED (Figtree across display & body)
val RoundedTitleFontFamily: FontFamily get() = BundledBricolageFontFamily
val RoundedBodyFontFamily: FontFamily get() = BundledFigtreeFontFamily

// 3. CLASSIC (Clean, geometric neutral sans-serif)
val ClassicTitleFontFamily = FontFamily.SansSerif
val ClassicBodyFontFamily = FontFamily.SansSerif

// 4. SERIF (Classic editorial book serif)
val SerifTitleFontFamily = FontFamily.Serif
val SerifBodyFontFamily = FontFamily.Serif

// 5. MONO (Bundled JetBrains Mono)
val MonoTitleFontFamily: FontFamily get() = JetBrainsMonoFontFamily
val MonoBodyFontFamily: FontFamily get() = JetBrainsMonoFontFamily

// 6. SYSTEM (Device default)
val SystemTitleFontFamily = FontFamily.Default
val SystemBodyFontFamily = FontFamily.Default

fun getAppFontFamilies(style: TypefaceStyle): Pair<FontFamily, FontFamily> {
    return when (style) {
        TypefaceStyle.TIDE -> Pair(TideTitleFontFamily, TideBodyFontFamily)
        TypefaceStyle.ROUNDED -> Pair(RoundedTitleFontFamily, RoundedBodyFontFamily)
        TypefaceStyle.CLASSIC -> Pair(ClassicTitleFontFamily, ClassicBodyFontFamily)
        TypefaceStyle.SERIF -> Pair(SerifTitleFontFamily, SerifBodyFontFamily)
        TypefaceStyle.MONO -> Pair(MonoTitleFontFamily, MonoBodyFontFamily)
        TypefaceStyle.SYSTEM -> Pair(SystemTitleFontFamily, SystemBodyFontFamily)
    }
}

val LocalAppFontFamilies = staticCompositionLocalOf {
    Pair(TideTitleFontFamily, TideBodyFontFamily)
}

val BricolageFontFamily: FontFamily
    @Composable
    get() = LocalAppFontFamilies.current.first

val FigtreeFontFamily: FontFamily
    @Composable
    get() = LocalAppFontFamilies.current.second

val PlusJakartaSansFontFamily: FontFamily
    @Composable
    get() = LocalAppFontFamilies.current.second

fun getAppTypography(titleFont: FontFamily, bodyFont: FontFamily): Typography {
    return Typography(
        displayLarge = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 44.sp,
            lineHeight = 50.sp,
            letterSpacing = (-1.5).sp
        ),
        displayMedium = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-1).sp
        ),
        displaySmall = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = 0.sp
        ),
        headlineLarge = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-1).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.5).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.sp
        ),
        titleLarge = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.sp
        ),
        titleMedium = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        titleSmall = TextStyle(
            fontFamily = titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.25.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.25.sp
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.25.sp
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.5.sp
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 1.sp
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            letterSpacing = 1.sp
        )
    )
}

val TideTypography = getAppTypography(DefaultBricolageFontFamily, DefaultFigtreeFontFamily)
