package com.example.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.local.AppLanguage

@Immutable
data class ReedPalette(
    val headerBackground: Color,
    val background: Color,
    val sheetBackground: Color,
    val surface: Color,
    val cardSurface: Color,
    val surfaceSoft: Color,
    val accentDark: Color,
    val onAccentDark: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val cardBorder: Color,
    val sheetOptionSurface: Color,
    val scrim: Color,
    val progressTrack: Color,
    val progressFill: Color,
    val snowParticleColor: Color,
    val snowRimColor: Color,
    val snowAlphaMin: Float,
    val snowAlphaMax: Float,
    val snowRimAlpha: Float,
    val isDark: Boolean,
    val hasSnow: Boolean,
    val hasSnowdrift: Boolean,
    val isFestiveDecorEnabled: Boolean
)

typealias AppColors = ReedPalette

val CrispCreamPalette = ReedPalette(
    headerBackground = CrispCreamBackground,
    background = CrispCreamBackground,
    sheetBackground = CrispCreamSheetBackground,
    surface = CrispCreamSurface,
    cardSurface = CrispCreamCardSurface,
    surfaceSoft = CrispCreamMutedSurface,
    accentDark = CrispCreamPrimaryInk,
    onAccentDark = CrispCreamBackground,
    textPrimary = CrispCreamPrimaryInk,
    textSecondary = CrispCreamSecondaryText,
    borderSubtle = CrispCreamBorderSubtle,
    borderStrong = CrispCreamBorderStrong,
    cardBorder = CrispCreamPrimaryInk.copy(alpha = 0.12f),
    sheetOptionSurface = CrispCreamSheetOptionSurface,
    scrim = Color.Black.copy(alpha = 0.22f),
    progressTrack = CrispCreamMutedSurface,
    progressFill = CrispCreamPrimaryInk,
    snowParticleColor = Color.Transparent,
    snowRimColor = Color.Transparent,
    snowAlphaMin = 0f,
    snowAlphaMax = 0f,
    snowRimAlpha = 0f,
    isDark = false,
    hasSnow = false,
    hasSnowdrift = false,
    isFestiveDecorEnabled = true
)

val WarmCharcoalPalette = ReedPalette(
    headerBackground = WarmCharcoalBackground,
    background = WarmCharcoalBackground,
    sheetBackground = WarmCharcoalSheetBackground,
    surface = WarmCharcoalSurface,
    cardSurface = WarmCharcoalCardSurface,
    surfaceSoft = WarmCharcoalMutedSurface,
    accentDark = WarmCharcoalPrimaryInk,
    onAccentDark = WarmCharcoalBackground,
    textPrimary = WarmCharcoalPrimaryInk,
    textSecondary = WarmCharcoalSecondaryText,
    borderSubtle = WarmCharcoalBorderSubtle,
    borderStrong = WarmCharcoalBorderStrong,
    cardBorder = WarmCharcoalPrimaryInk.copy(alpha = 0.12f),
    sheetOptionSurface = WarmCharcoalSheetOptionSurface,
    scrim = Color.Black.copy(alpha = 0.45f),
    progressTrack = WarmCharcoalMutedSurface,
    progressFill = WarmCharcoalPrimaryInk,
    snowParticleColor = WarmCharcoalSnowCore,
    snowRimColor = WarmCharcoalSnowCore,
    snowAlphaMin = 0.35f,
    snowAlphaMax = 0.75f,
    snowRimAlpha = 0.08f,
    isDark = true,
    hasSnow = true,
    hasSnowdrift = true,
    isFestiveDecorEnabled = true
)

fun paletteForTheme(appTheme: AppTheme): ReedPalette = when (appTheme) {
    AppTheme.CRISP_CREAM -> CrispCreamPalette
    AppTheme.WARM_CHARCOAL -> WarmCharcoalPalette
}

val LocalAppColors = compositionLocalOf { CrispCreamPalette }
val LocalReedPalette = LocalAppColors
val LocalAppTheme = staticCompositionLocalOf { AppTheme.CRISP_CREAM }
val LocalReedTypography = staticCompositionLocalOf { Typography }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalIsLowRamDevice = staticCompositionLocalOf { false }
val LocalWinterSnowEnabled = staticCompositionLocalOf { true }
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

object ReedTheme {
    val colors: ReedPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalAppColors.current

    val typography: ReedTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalReedTypography.current
}

@Composable
fun MyApplicationTheme(
    appTheme: AppTheme = AppTheme.CRISP_CREAM,
    reducedMotion: Boolean = false,
    isLowRamDevice: Boolean = false,
    winterSnowEnabled: Boolean = true,
    appLanguage: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit,
) {
    val targetPalette = paletteForTheme(appTheme)
    val palette = if (reducedMotion || isLowRamDevice) {
        targetPalette
    } else {
        animatedReedPalette(targetPalette)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.setBackgroundDrawable(ColorDrawable(targetPalette.background.toArgb()))
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !appTheme.isDark
            insetsController.isAppearanceLightNavigationBars = !appTheme.isDark
        }
    }

    val effectiveSnowEnabled = winterSnowEnabled && appTheme == AppTheme.WARM_CHARCOAL

    CompositionLocalProvider(
        LocalAppColors provides palette,
        LocalAppTheme provides appTheme,
        LocalReedTypography provides typographyForLanguage(appLanguage),
        LocalReducedMotion provides reducedMotion,
        LocalIsLowRamDevice provides isLowRamDevice,
        LocalWinterSnowEnabled provides effectiveSnowEnabled,
        LocalAppLanguage provides appLanguage,
        content = content
    )
}

@Composable
private fun animatedReedPalette(targetPalette: ReedPalette): ReedPalette {
    val animSpec = tween<Color>(
        durationMillis = 450,
        easing = FastOutSlowInEasing
    )

    val headerBackground by animateColorAsState(targetPalette.headerBackground, animSpec, label = "headerBg")
    val background by animateColorAsState(targetPalette.background, animSpec, label = "bg")
    val sheetBackground by animateColorAsState(targetPalette.sheetBackground, animSpec, label = "sheetBg")
    val surface by animateColorAsState(targetPalette.surface, animSpec, label = "surface")
    val cardSurface by animateColorAsState(targetPalette.cardSurface, animSpec, label = "cardSurface")
    val surfaceSoft by animateColorAsState(targetPalette.surfaceSoft, animSpec, label = "surfaceSoft")
    val textPrimary by animateColorAsState(targetPalette.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(targetPalette.textSecondary, animSpec, label = "textSecondary")
    val accentDark by animateColorAsState(targetPalette.accentDark, animSpec, label = "accentDark")
    val onAccentDark by animateColorAsState(targetPalette.onAccentDark, animSpec, label = "onAccentDark")
    val borderSubtle by animateColorAsState(targetPalette.borderSubtle, animSpec, label = "borderSubtle")
    val borderStrong by animateColorAsState(targetPalette.borderStrong, animSpec, label = "borderStrong")
    val cardBorder by animateColorAsState(targetPalette.cardBorder, animSpec, label = "cardBorder")
    val sheetOptionSurface by animateColorAsState(targetPalette.sheetOptionSurface, animSpec, label = "sheetOptionSurface")
    val scrim by animateColorAsState(targetPalette.scrim, animSpec, label = "scrim")
    val progressTrack by animateColorAsState(targetPalette.progressTrack, animSpec, label = "progressTrack")
    val progressFill by animateColorAsState(targetPalette.progressFill, animSpec, label = "progressFill")

    return targetPalette.copy(
        headerBackground = headerBackground,
        background = background,
        sheetBackground = sheetBackground,
        surface = surface,
        cardSurface = cardSurface,
        surfaceSoft = surfaceSoft,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        accentDark = accentDark,
        onAccentDark = onAccentDark,
        borderSubtle = borderSubtle,
        borderStrong = borderStrong,
        cardBorder = cardBorder,
        sheetOptionSurface = sheetOptionSurface,
        scrim = scrim,
        progressTrack = progressTrack,
        progressFill = progressFill
    )
}
