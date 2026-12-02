package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.local.AppLanguage

@Immutable
data class ReedPalette(
    val headerBackground: Color,
    val background: Color,
    val surface: Color,
    val surfaceSoft: Color,
    val accentDark: Color,
    val onAccentDark: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val sheetOptionSurface: Color,
    val scrim: Color
)

val TerracottaLightPalette = ReedPalette(
    headerBackground = TerracottaHeader,
    background = WarmChalkBackground,
    surface = TerracottaSoftSurface,
    surfaceSoft = TerracottaHeader,
    accentDark = EspressoPrimary,
    onAccentDark = WarmChalkBackground,
    textPrimary = EspressoPrimary,
    textSecondary = WarmGreyBrownSecondary,
    borderSubtle = TerracottaBorderSubtle,
    borderStrong = TerracottaBorderStrong,
    sheetOptionSurface = EspressoSheetSurface,
    scrim = Color.Black.copy(alpha = 0.22f)
)

val TerracottaDarkPalette = ReedPalette(
    headerBackground = DarkEspressoSurface,
    background = DarkEspressoBackground,
    surface = DarkEspressoSurface,
    surfaceSoft = DarkEspressoSurfaceElevated,
    accentDark = DarkWarmTextPrimary,
    onAccentDark = DarkEspressoBackground,
    textPrimary = DarkWarmTextPrimary,
    textSecondary = DarkWarmTextSecondary,
    borderSubtle = DarkEspressoBorderSubtle,
    borderStrong = DarkEspressoBorderStrong,
    sheetOptionSurface = DarkSheetOptionSurface,
    scrim = Color.Black.copy(alpha = 0.36f)
)

val LocalReedPalette = staticCompositionLocalOf { TerracottaLightPalette }
val LocalReedTypography = staticCompositionLocalOf { Typography }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

object ReedTheme {
    val colors: ReedPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalReedPalette.current

    val typography: ReedTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalReedTypography.current
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = false,
    appLanguage: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit,
) {
    val targetPalette = if (darkTheme) TerracottaDarkPalette else TerracottaLightPalette
    val palette = if (reducedMotion) {
        targetPalette
    } else {
        animatedReedPalette(targetPalette)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalReedPalette provides palette,
        LocalReedTypography provides typographyForLanguage(appLanguage),
        LocalReducedMotion provides reducedMotion,
        LocalAppLanguage provides appLanguage,
        content = content
    )
}

@Composable
private fun animatedReedPalette(targetPalette: ReedPalette): ReedPalette {
    val animSpec = tween<Color>(durationMillis = 200)

    val headerBackground by animateColorAsState(targetPalette.headerBackground, animSpec, label = "headerBg")
    val background by animateColorAsState(targetPalette.background, animSpec, label = "bg")
    val surface by animateColorAsState(targetPalette.surface, animSpec, label = "surface")
    val surfaceSoft by animateColorAsState(targetPalette.surfaceSoft, animSpec, label = "surfaceSoft")
    val accentDark by animateColorAsState(targetPalette.accentDark, animSpec, label = "accentDark")
    val onAccentDark by animateColorAsState(targetPalette.onAccentDark, animSpec, label = "onAccentDark")
    val textPrimary by animateColorAsState(targetPalette.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(targetPalette.textSecondary, animSpec, label = "textSecondary")
    val borderSubtle by animateColorAsState(targetPalette.borderSubtle, animSpec, label = "borderSubtle")
    val borderStrong by animateColorAsState(targetPalette.borderStrong, animSpec, label = "borderStrong")
    val sheetOptionSurface by animateColorAsState(targetPalette.sheetOptionSurface, animSpec, label = "sheetOpt")

    return targetPalette.copy(
        headerBackground = headerBackground,
        background = background,
        surface = surface,
        surfaceSoft = surfaceSoft,
        accentDark = accentDark,
        onAccentDark = onAccentDark,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        borderSubtle = borderSubtle,
        borderStrong = borderStrong,
        sheetOptionSurface = sheetOptionSurface
    )
}
