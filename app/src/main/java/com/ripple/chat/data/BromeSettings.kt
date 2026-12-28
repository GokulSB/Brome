package com.ripple.chat.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.ripple.chat.data.finance.CurrencySelectionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import kotlin.random.Random

val Context.bromeDataStore: DataStore<Preferences> by preferencesDataStore(name = "brome_settings")

enum class BubbleThemeStyle { TIDE, ROUND, FLAT, OUTLINE }
enum class TypefaceStyle { TIDE, ROUNDED, CLASSIC, SERIF, MONO, SYSTEM }
enum class TextSizeScale(val scale: Float, val label: String) { SMALL(0.9f, "Small"), DEFAULT(1.0f, "Default"), LARGE(1.15f, "Large") }

enum class BackgroundDesign(val label: String) {
    SHARDS("Shards"),
    BLOBS("Blobs"),
    WAVES("Waves"),
    SHAPES("Shapes"),
    CONTOURS("Contours"),
    DOTS("Dots"),
    MIST("Mist"),
    AURORA("Aurora"),
    RIPPLES("Ripples"),
    GRID_GLOW("Grid Glow"),
    STARBURST("Starburst"),
    PLAIN("Plain"),
    AMOLED("AMOLED")
}

enum class GradientWashLevel(val label: String, val topAlpha: Float, val bottomAlpha: Float) {
    OFF("Off", 0.0f, 0.0f),
    MINOR("Minor", 0.07f, 0.05f),
    SOFT("Soft", 0.15f, 0.11f)
}

enum class NavPillHeight(val heightDp: Int) { COMPACT(49), DEFAULT(49), LARGE(64) }
enum class FabSize(val sizeDp: Int) { SMALL(47), DEFAULT(47), LARGE(62) }
enum class ListScrollAnimation(val label: String, val subtitle: String) {
    OFF("Off", "Crisp flat scroll"),
    GENTLE_SCALE("Scale Fade", "Subtle edge shrink"),
    STACK_CARDS("Stack Reveal", "Layered card lift"),
    WAVE_TILT("3D Tilt Wave", "Perspective card tilt"),
    POP_SLIDE("Pop Slide", "Elastic side reveal")
}
enum class OtpAutoDeleteTime(val hours: Long, val label: String) { HOUR_1(1, "1 hour"), HOURS_6(6, "6 hours"), HOURS_24(24, "24 hours"), DAYS_3(72, "3 days"), NEVER(-1, "Never") }
enum class SpamAutoDeleteTime(val days: Long, val label: String) { DAY_1(1, "1 day"), DAYS_7(7, "7 days"), DAYS_30(30, "30 days"), NEVER(-1, "Never") }
enum class TrashAutoDeleteTime(val days: Long, val label: String) { DAYS_7(7, "7 days"), DAYS_15(15, "15 days"), DAYS_30(30, "30 days"), DAYS_60(60, "60 days") }

data class BromeAppearance(
    val bubbleTheme: BubbleThemeStyle = BubbleThemeStyle.TIDE,
    val typefaceStyle: TypefaceStyle = TypefaceStyle.ROUNDED,
    val textSizeScale: TextSizeScale = TextSizeScale.DEFAULT,
    val cornerRadius: Float = 26f,
    val keepOneSharpCorner: Boolean = false,
    val backgroundDesign: BackgroundDesign = BackgroundDesign.PLAIN,
    val backgroundSeed: Int = 4821,
    val gradientWashLevel: GradientWashLevel = GradientWashLevel.MINOR,
    val navPillHeight: NavPillHeight = NavPillHeight.DEFAULT,
    val fabSize: FabSize = FabSize.DEFAULT,
    val navPillHeightDp: Int = 49,
    val fabSizeDp: Int = 47,
    val searchHintText: String = "Search messages",
    val otpAutoDelete: OtpAutoDeleteTime = OtpAutoDeleteTime.HOURS_24,
    val spamAutoDelete: SpamAutoDeleteTime = SpamAutoDeleteTime.DAYS_7,
    val trashAutoDelete: TrashAutoDeleteTime = TrashAutoDeleteTime.DAYS_30,
    val languageCode: String = "system",
    val categoryGridColumns: Int = 2,
    val categoryGridRows: Int = 2,
    val selectionBarScale: Float = 1.0f,
    val dpiScale: Float = 1.0f,
    val linkSafetyEnabled: Boolean = true,
    val listScrollAnimation: ListScrollAnimation = ListScrollAnimation.GENTLE_SCALE,
    val currencyMode: CurrencySelectionMode = CurrencySelectionMode.AUTO,
    val manualCurrencyCode: String = "INR",
    val liquidGlassEnabled: Boolean = true
)

class BromeSettings(private val context: Context) {
    private object K {
        val BUBBLE_THEME = stringPreferencesKey("brome_bubble_theme")
        val TYPEFACE_STYLE = stringPreferencesKey("brome_typeface_style")
        val TEXT_SIZE_SCALE = stringPreferencesKey("brome_text_size_scale")
        val CORNER_RADIUS = floatPreferencesKey("brome_corner_radius")
        val KEEP_ONE_SHARP_CORNER = booleanPreferencesKey("brome_keep_one_sharp_corner")
        val BACKGROUND_DESIGN = stringPreferencesKey("brome_background_design")
        val BACKGROUND_SEED = intPreferencesKey("brome_background_seed")
        val GRADIENT_WASH_LEVEL = stringPreferencesKey("brome_gradient_wash_level")
        val NAV_PILL_HEIGHT = stringPreferencesKey("brome_nav_pill_height")
        val FAB_SIZE = stringPreferencesKey("brome_fab_size")
        val NAV_PILL_HEIGHT_DP = intPreferencesKey("brome_nav_pill_height_dp")
        val FAB_SIZE_DP = intPreferencesKey("brome_fab_size_dp")
        val SEARCH_HINT_TEXT = stringPreferencesKey("brome_search_hint_text")
        val OTP_AUTO_DELETE = stringPreferencesKey("brome_otp_auto_delete")
        val SPAM_AUTO_DELETE = stringPreferencesKey("brome_spam_auto_delete")
        val TRASH_AUTO_DELETE = stringPreferencesKey("brome_trash_auto_delete")
        val LANGUAGE_CODE = stringPreferencesKey("brome_language_code")
        val CATEGORY_GRID_COLUMNS = intPreferencesKey("category_grid_columns")
        val CATEGORY_GRID_ROWS = intPreferencesKey("category_grid_rows")
        val SELECTION_BAR_SCALE = floatPreferencesKey("brome_selection_bar_scale")
        val DPI_SCALE = floatPreferencesKey("brome_dpi_scale")
        val LINK_SAFETY_ENABLED = booleanPreferencesKey("brome_link_safety_enabled")
        val LIST_SCROLL_ANIMATION = stringPreferencesKey("brome_list_scroll_animation")
        val CURRENCY_MODE = stringPreferencesKey("brome_currency_mode")
        val MANUAL_CURRENCY_CODE = stringPreferencesKey("brome_manual_currency_code")
        val LIQUID_GLASS_ENABLED = booleanPreferencesKey("brome_liquid_glass_enabled")
    }

    val appearanceFlow: Flow<BromeAppearance> = context.bromeDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            val navEnum = tryEnum(prefs[K.NAV_PILL_HEIGHT], NavPillHeight.DEFAULT)
            val fabEnum = tryEnum(prefs[K.FAB_SIZE], FabSize.DEFAULT)
            val navDp = prefs[K.NAV_PILL_HEIGHT_DP] ?: 49
            val fabDp = prefs[K.FAB_SIZE_DP] ?: 47

            val isMigratedV2 = prefs[booleanPreferencesKey("m3_expressive_v2_migrated")] ?: false
            val resolvedTypeface = if (!isMigratedV2) TypefaceStyle.ROUNDED else tryEnum(prefs[K.TYPEFACE_STYLE], TypefaceStyle.ROUNDED)
            val resolvedBg = if (!isMigratedV2) BackgroundDesign.PLAIN else tryEnum(prefs[K.BACKGROUND_DESIGN], BackgroundDesign.PLAIN)
            val resolvedSharp = if (!isMigratedV2) false else (prefs[K.KEEP_ONE_SHARP_CORNER] ?: false)
            val resolvedRadius = if (!isMigratedV2) 26f else (prefs[K.CORNER_RADIUS] ?: 26f)

            BromeAppearance(
                bubbleTheme = tryEnum(prefs[K.BUBBLE_THEME], BubbleThemeStyle.TIDE),
                typefaceStyle = resolvedTypeface,
                textSizeScale = tryEnum(prefs[K.TEXT_SIZE_SCALE], TextSizeScale.DEFAULT),
                cornerRadius = resolvedRadius,
                keepOneSharpCorner = resolvedSharp,
                backgroundDesign = resolvedBg,
                backgroundSeed = prefs[K.BACKGROUND_SEED] ?: 4821,
                gradientWashLevel = tryEnum(prefs[K.GRADIENT_WASH_LEVEL], GradientWashLevel.MINOR),
                navPillHeight = navEnum,
                fabSize = fabEnum,
                navPillHeightDp = navDp,
                fabSizeDp = fabDp,
                searchHintText = prefs[K.SEARCH_HINT_TEXT] ?: "Search messages",
                otpAutoDelete = tryEnum(prefs[K.OTP_AUTO_DELETE], OtpAutoDeleteTime.HOURS_24),
                spamAutoDelete = tryEnum(prefs[K.SPAM_AUTO_DELETE], SpamAutoDeleteTime.DAYS_7),
                trashAutoDelete = tryEnum(prefs[K.TRASH_AUTO_DELETE], TrashAutoDeleteTime.DAYS_30),
                languageCode = prefs[K.LANGUAGE_CODE] ?: "system",
                categoryGridColumns = (prefs[K.CATEGORY_GRID_COLUMNS] ?: 2).coerceIn(2, 4),
                categoryGridRows = (prefs[K.CATEGORY_GRID_ROWS] ?: 2).coerceIn(1, 3),
                selectionBarScale = (prefs[K.SELECTION_BAR_SCALE] ?: 1.0f).coerceIn(0.70f, 1.0f),
                dpiScale = (prefs[K.DPI_SCALE] ?: 1.0f).coerceIn(0.75f, 1.35f),
                linkSafetyEnabled = prefs[K.LINK_SAFETY_ENABLED] ?: true,
                listScrollAnimation = tryEnum(prefs[K.LIST_SCROLL_ANIMATION], ListScrollAnimation.GENTLE_SCALE),
                currencyMode = tryEnum(prefs[K.CURRENCY_MODE], CurrencySelectionMode.AUTO),
                manualCurrencyCode = prefs[K.MANUAL_CURRENCY_CODE] ?: "INR",
                liquidGlassEnabled = prefs[K.LIQUID_GLASS_ENABLED] ?: true
            ).also { Log.d("BromeSettings", "emit appearance=$it") }
        }
        .distinctUntilChanged()

    suspend fun setBubbleTheme(style: BubbleThemeStyle) = write("bubble_theme", style) { it[K.BUBBLE_THEME] = style.name }
    suspend fun setTypefaceStyle(style: TypefaceStyle) = write("typeface_style", style) {
        it[booleanPreferencesKey("m3_expressive_v2_migrated")] = true
        it[K.TYPEFACE_STYLE] = style.name
    }
    suspend fun setTextSizeScale(scale: TextSizeScale) = write("text_size_scale", scale) { it[K.TEXT_SIZE_SCALE] = scale.name }
    suspend fun setCornerRadius(radius: Float) = write("corner_radius", radius) {
        it[booleanPreferencesKey("m3_expressive_v2_migrated")] = true
        it[K.CORNER_RADIUS] = radius.coerceIn(8f, 40f)
    }
    suspend fun setKeepOneSharpCorner(keep: Boolean) = write("keep_one_sharp_corner", keep) {
        it[booleanPreferencesKey("m3_expressive_v2_migrated")] = true
        it[K.KEEP_ONE_SHARP_CORNER] = keep
    }
    suspend fun setBackgroundDesign(design: BackgroundDesign) = write("background_design", design) {
        it[booleanPreferencesKey("m3_expressive_v2_migrated")] = true
        it[K.BACKGROUND_DESIGN] = design.name
    }
    suspend fun setBackgroundSeed(seed: Int) = write("background_seed", seed) { it[K.BACKGROUND_SEED] = seed }
    suspend fun setGradientWashLevel(level: GradientWashLevel) = write("gradient_wash_level", level) { it[K.GRADIENT_WASH_LEVEL] = level.name }
    suspend fun setNavPillHeight(height: NavPillHeight) = write("nav_pill_height", height) {
        it[K.NAV_PILL_HEIGHT] = height.name
        it[K.NAV_PILL_HEIGHT_DP] = height.heightDp
    }
    suspend fun setFabSize(size: FabSize) = write("fab_size", size) {
        it[K.FAB_SIZE] = size.name
        it[K.FAB_SIZE_DP] = size.sizeDp
    }
    suspend fun setNavPillHeightDp(heightDp: Int) = write("nav_pill_height_dp", heightDp) {
        val clamped = heightDp.coerceIn(44, 68)
        it[K.NAV_PILL_HEIGHT_DP] = clamped
        val mappedEnum = when {
            clamped <= 52 -> NavPillHeight.COMPACT
            clamped <= 58 -> NavPillHeight.DEFAULT
            else -> NavPillHeight.LARGE
        }
        it[K.NAV_PILL_HEIGHT] = mappedEnum.name
    }
    suspend fun setFabSizeDp(sizeDp: Int) = write("fab_size_dp", sizeDp) {
        val clamped = sizeDp.coerceIn(42, 66)
        it[K.FAB_SIZE_DP] = clamped
        val mappedEnum = when {
            clamped <= 50 -> FabSize.SMALL
            clamped <= 58 -> FabSize.DEFAULT
            else -> FabSize.LARGE
        }
        it[K.FAB_SIZE] = mappedEnum.name
    }
    suspend fun setSearchHintText(hint: String) = write("search_hint_text", hint) { it[K.SEARCH_HINT_TEXT] = hint.take(30) }
    suspend fun setOtpAutoDelete(time: OtpAutoDeleteTime) = write("otp_auto_delete", time) { it[K.OTP_AUTO_DELETE] = time.name }
    suspend fun setSpamAutoDelete(time: SpamAutoDeleteTime) = write("spam_auto_delete", time) { it[K.SPAM_AUTO_DELETE] = time.name }
    suspend fun setTrashAutoDelete(time: TrashAutoDeleteTime) = write("trash_auto_delete", time) { it[K.TRASH_AUTO_DELETE] = time.name }
    suspend fun setLanguageCode(code: String) = write("language_code", code) { it[K.LANGUAGE_CODE] = code }
    suspend fun setCategoryGridColumns(cols: Int) = write("category_grid_columns", cols) { it[K.CATEGORY_GRID_COLUMNS] = cols.coerceIn(2, 4) }
    suspend fun setCategoryGridRows(rows: Int) = write("category_grid_rows", rows) { it[K.CATEGORY_GRID_ROWS] = rows.coerceIn(1, 3) }
    suspend fun setSelectionBarScale(scale: Float) = write("selection_bar_scale", scale) {
        it[K.SELECTION_BAR_SCALE] = scale.coerceIn(0.70f, 1.0f)
    }
    suspend fun setDpiScale(scale: Float) = write("dpi_scale", scale) {
        it[K.DPI_SCALE] = scale.coerceIn(0.75f, 1.35f)
    }
    suspend fun setLinkSafetyEnabled(enabled: Boolean) = write("link_safety_enabled", enabled) {
        it[K.LINK_SAFETY_ENABLED] = enabled
    }
    suspend fun setListScrollAnimation(anim: ListScrollAnimation) = write("list_scroll_animation", anim) {
        it[K.LIST_SCROLL_ANIMATION] = anim.name
    }
    suspend fun setCurrencyMode(mode: CurrencySelectionMode) = write("currency_mode", mode) {
        it[K.CURRENCY_MODE] = mode.name
    }
    suspend fun setManualCurrencyCode(code: String) = write("manual_currency_code", code) {
        it[K.MANUAL_CURRENCY_CODE] = code.trim().uppercase().ifBlank { "INR" }
    }
    suspend fun setLiquidGlassEnabled(enabled: Boolean) = write("liquid_glass_enabled", enabled) {
        it[K.LIQUID_GLASS_ENABLED] = enabled
    }

    private suspend fun write(name: String, value: Any, block: (MutablePreferences) -> Unit) {
        Log.d("BromeSettings", "write $name=$value")
        context.bromeDataStore.edit(block)
    }

    private inline fun <reified T : Enum<T>> tryEnum(value: String?, default: T): T {
        if (value == null) return default
        return try { enumValueOf<T>(value) } catch (e: Exception) { default }
    }
}
