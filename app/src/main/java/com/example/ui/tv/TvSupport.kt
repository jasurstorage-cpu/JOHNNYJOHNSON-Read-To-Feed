package com.example.ui.tv

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ReedTheme

/**
 * Provides TV runtime mode and touchscreen availability across the shared Compose tree.
 */
val LocalIsTv = staticCompositionLocalOf { false }
val LocalHasTouchscreen = staticCompositionLocalOf { true }
val LocalTvFocusRegistry = staticCompositionLocalOf<TvFocusRegistry?> { null }

/**
 * Detects Android TV / Google TV / Leanback devices accurately across API 24-36.
 */
object TvSupport {
    fun isAndroidTv(context: Context): Boolean {
        val uiModeManager = context.getSystemService(UiModeManager::class.java)
        if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true
        }
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
    }

    fun hasTouchscreen(context: Context): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    }

    fun hasDocumentPicker(context: Context, intent: android.content.Intent): Boolean {
        return runCatching {
            intent.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
    }
}

/**
 * Remembers the last focused item key per logical screen so returning via Back
 * restores D-pad focus predictably to the item or control the user previously left.
 */
@Stable
class TvFocusRegistry {
    private val lastFocusedKeyByScreen = HashMap<String, String>(16)

    fun save(screenKey: String, itemKey: String) {
        if (screenKey.isNotBlank() && itemKey.isNotBlank()) {
            lastFocusedKeyByScreen[screenKey] = itemKey
        }
    }

    fun get(screenKey: String): String? = lastFocusedKeyByScreen[screenKey]

    fun clear(screenKey: String) {
        lastFocusedKeyByScreen.remove(screenKey)
    }

    fun clearAll() {
        lastFocusedKeyByScreen.clear()
    }
}

@Composable
fun rememberTvFocusRegistry(): TvFocusRegistry = remember { TvFocusRegistry() }

/**
 * Resolution-adaptive 10-foot layout & typography metrics tuned for:
 * - 720p TVs (~960x540dp or 1280x720dp compact height)
 * - 1080p TVs (standard ~960x540dp at 320dpi / 1920x1080px)
 * - 4K TVs (larger dp width/height)
 * Preserves comfortable overscan safe margins on every TV panel.
 */
@Immutable
data class TvUiMetrics(
    val isCompact720p: Boolean,
    val isLarge4K: Boolean,
    val safeHorizontal: Dp,
    val safeVertical: Dp,
    val railWidth: Dp,
    val cardRadius: Dp,
    val focusStroke: Dp,
    val contentGap: Dp,
    val sectionGap: Dp,
    val heroTitleSize: TextUnit,
    val sectionTitleSize: TextUnit,
    val bodyKoreanSize: TextUnit,
    val bodyKoreanLineHeight: TextUnit,
    val labelSize: TextUnit,
    val buttonHeight: Dp,
    val shelfCardWidth: Dp,
    val historyGridColumns: Int
)

@Composable
fun rememberTvUiMetrics(): TvUiMetrics {
    val config = LocalConfiguration.current
    val widthDp = config.screenWidthDp
    val heightDp = config.screenHeightDp
    return remember(widthDp, heightDp) {
        when {
            heightDp <= 560 || widthDp <= 980 -> TvUiMetrics(
                isCompact720p = true,
                isLarge4K = false,
                safeHorizontal = 32.dp,
                safeVertical = 20.dp,
                railWidth = 204.dp,
                cardRadius = 14.dp,
                focusStroke = 3.dp,
                contentGap = 14.dp,
                sectionGap = 20.dp,
                heroTitleSize = 26.sp,
                sectionTitleSize = 18.sp,
                bodyKoreanSize = 20.sp,
                bodyKoreanLineHeight = 34.sp,
                labelSize = 13.sp,
                buttonHeight = 46.dp,
                shelfCardWidth = 268.dp,
                historyGridColumns = 2
            )
            widthDp >= 1500 -> TvUiMetrics(
                isCompact720p = false,
                isLarge4K = true,
                safeHorizontal = 56.dp,
                safeVertical = 32.dp,
                railWidth = 252.dp,
                cardRadius = 18.dp,
                focusStroke = 3.5.dp,
                contentGap = 20.dp,
                sectionGap = 28.dp,
                heroTitleSize = 34.sp,
                sectionTitleSize = 22.sp,
                bodyKoreanSize = 25.sp,
                bodyKoreanLineHeight = 43.sp,
                labelSize = 15.sp,
                buttonHeight = 56.dp,
                shelfCardWidth = 340.dp,
                historyGridColumns = 3
            )
            else -> TvUiMetrics(
                isCompact720p = false,
                isLarge4K = false,
                safeHorizontal = 42.dp,
                safeVertical = 24.dp,
                railWidth = 224.dp,
                cardRadius = 16.dp,
                focusStroke = 3.dp,
                contentGap = 16.dp,
                sectionGap = 24.dp,
                heroTitleSize = 30.sp,
                sectionTitleSize = 20.sp,
                bodyKoreanSize = 22.sp,
                bodyKoreanLineHeight = 38.sp,
                labelSize = 14.sp,
                buttonHeight = 52.dp,
                shelfCardWidth = 304.dp,
                historyGridColumns = 3
            )
        }
    }
}

/**
 * Editorial TV semantic colors built directly on ReedTheme (zero Material 3).
 */
@Immutable
data class TvPalette(
    val focusRing: Color,
    val focusSurface: Color,
    val railBackground: Color,
    val panelSurface: Color,
    val panelElevated: Color,
    val correct: Color,
    val correctBg: Color,
    val wrong: Color,
    val wrongBg: Color,
    val gold: Color,
    val onGold: Color
)

@Composable
fun rememberTvPalette(): TvPalette {
    val colors = ReedTheme.colors
    val isDark = colors.isDark
    return remember(isDark, colors.background, colors.cardSurface, colors.surfaceSoft) {
        if (isDark) {
            TvPalette(
                focusRing = Color(0xFFC89D54),
                focusSurface = Color(0xFF2B251E),
                railBackground = Color(0xFF161310),
                panelSurface = Color(0xFF24201C),
                panelElevated = Color(0xFF2E2923),
                correct = Color(0xFF8AB57E),
                correctBg = Color(0xFF233020),
                wrong = Color(0xFFD67E6E),
                wrongBg = Color(0xFF36221E),
                gold = Color(0xFFC89D54),
                onGold = Color(0xFF181410)
            )
        } else {
            TvPalette(
                focusRing = Color(0xFF9A6F26),
                focusSurface = Color(0xFFEEE6D5),
                railBackground = Color(0xFFE7DEC9),
                panelSurface = Color(0xFFFBF8F2),
                panelElevated = Color(0xFFEFE7D7),
                correct = Color(0xFF3B6A34),
                correctBg = Color(0xFFDFEAD9),
                wrong = Color(0xFF9E3F32),
                wrongBg = Color(0xFFF2DDD9),
                gold = Color(0xFF9A6F26),
                onGold = Color(0xFFFBF8F2)
            )
        }
    }
}

/**
 * Primary top-level destinations shown in the Android TV left navigation rail.
 */
enum class TvRailDestination {
    HOME,
    CREATE,
    VOCABULARY,
    FLASHCARDS,
    HISTORY,
    EXAMS,
    LEADERBOARD,
    SETTINGS
}
