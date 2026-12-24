package com.example.ui.flashcards

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ReedTheme

@Immutable
data class FlashcardPalette(
    val background: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val divider: Color,
    val highlightFill: Color,
    val highlightInk: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val progressFill: Color,
    val progressTrack: Color,
    val toggleBorder: Color,
    val toggleBg: Color,
    val againFill: Color,
    val againBorder: Color,
    val againText: Color,
    val hardFill: Color,
    val hardBorder: Color,
    val hardText: Color,
    val easyFill: Color,
    val easyBorder: Color,
    val easyText: Color,
    val leechFill: Color,
    val leechBorder: Color,
    val leechText: Color
)

private val DarkFlashcardPalette = FlashcardPalette(
    background = Color(0xFF11100E),
    cardSurface = Color(0xFF1C1A17),
    cardBorder = Color(0xFF2D2924),
    divider = Color(0xFF2D2924),
    highlightFill = Color(0xFFDDD4C1),
    highlightInk = Color(0xFF141210),
    textPrimary = Color(0xFFE8E0CC),
    textSecondary = Color(0xFF9A9080),
    progressFill = Color(0xFFC89D54),
    progressTrack = Color(0xFF26231E),
    toggleBorder = Color(0xFF3A352E),
    toggleBg = Color(0xFF1C1A17),
    againFill = Color(0xFF261C18),
    againBorder = Color(0xFF6E4B3E),
    againText = Color(0xFFE8E0CC),
    hardFill = Color(0xFF211E1A),
    hardBorder = Color(0xFF3A352E),
    hardText = Color(0xFFE8E0CC),
    easyFill = Color(0xFF1E1C19),
    easyBorder = Color(0xFF332F29),
    easyText = Color(0xFFE8E0CC),
    leechFill = Color(0xFF2B1F1B),
    leechBorder = Color(0xFF7D5346),
    leechText = Color(0xFFD69F8A)
)

private val LightFlashcardPalette = FlashcardPalette(
    background = Color(0xFFF4EFE6),
    cardSurface = Color(0xFFFBF8F2),
    cardBorder = Color(0xFFD5CCB9),
    divider = Color(0xFFE0D7C6),
    highlightFill = Color(0xFFDDD4C1),
    highlightInk = Color(0xFF141210),
    textPrimary = Color(0xFF2B2118),
    textSecondary = Color(0xFF6B6053),
    progressFill = Color(0xFFC89D54),
    progressTrack = Color(0xFFE2D9C8),
    toggleBorder = Color(0xFFC7BDA9),
    toggleBg = Color(0xFFEAE2D3),
    againFill = Color(0xFFF2E6E2),
    againBorder = Color(0xFFA97463),
    againText = Color(0xFF2B2118),
    hardFill = Color(0xFFEFE9DD),
    hardBorder = Color(0xFFC7BDA9),
    hardText = Color(0xFF2B2118),
    easyFill = Color(0xFFF6F2EA),
    easyBorder = Color(0xFFD5CCB9),
    easyText = Color(0xFF2B2118),
    leechFill = Color(0xFFF1E3DC),
    leechBorder = Color(0xFFBA8674),
    leechText = Color(0xFF7A4535)
)

@Composable
fun flashcardPalette(): FlashcardPalette =
    if (ReedTheme.colors.isDark) DarkFlashcardPalette else LightFlashcardPalette
