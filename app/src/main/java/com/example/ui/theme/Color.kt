package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class AppTheme(
    val storageKey: String,
    val swatchColor: Color,
    val isDark: Boolean
) {
    CRISP_CREAM(
        storageKey = "CRISP_CREAM",
        swatchColor = Color(0xFFF4EFE6),
        isDark = false
    ),
    WARM_CHARCOAL(
        storageKey = "WARM_CHARCOAL",
        swatchColor = Color(0xFF1E1B18),
        isDark = true
    );

    companion object {
        fun fromStorageKey(raw: String?): AppTheme {
            return entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: CRISP_CREAM
        }
    }
}

// Theme 1: Crisp Cream (Default, Festive Monochrome, NO snow)
val CrispCreamBackground = Color(0xFFF4EFE6)
val CrispCreamSheetBackground = Color(0xFFEAE2D3)
val CrispCreamSurface = Color(0xFFEAE2D3)
val CrispCreamCardSurface = Color(0xFFEAE2D3)
val CrispCreamMutedSurface = Color(0xFFD5CCB9)
val CrispCreamPrimaryInk = Color(0xFF2B2118)
val CrispCreamSheetOptionSurface = Color(0xFF3C3025)
val CrispCreamSecondaryText = Color(0xFF8C7F70)
val CrispCreamBorderStrong = Color(0xFF2B2118)
val CrispCreamBorderSubtle = Color(0xFFD5CCB9)

// Theme 2: Warm Charcoal (Night, WITH snow & bottom snowdrift)
val WarmCharcoalBackground = Color(0xFF1E1B18)
val WarmCharcoalSheetBackground = Color(0xFF0D0B0A)
val WarmCharcoalSurface = Color(0xFF0D0B0A)
val WarmCharcoalCardSurface = Color(0xFF0D0B0A)
val WarmCharcoalMutedSurface = Color(0xFF3A332C)
val WarmCharcoalPrimaryInk = Color(0xFFE8E0CC)
val WarmCharcoalSheetOptionSurface = Color(0xFFD7CEB8)
val WarmCharcoalSecondaryText = Color(0xFF9E9587)
val WarmCharcoalBorderStrong = Color(0xFFE8E0CC)
val WarmCharcoalBorderSubtle = Color(0xFF3A332C)
val WarmCharcoalSnowCore = Color(0xFFFFFFFF)
