package com.example.ui.exam

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ExamReadingLevelBand
import com.example.ui.theme.ReedTheme

@Immutable
data class ExamPalette(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val cardElevated: Color,
    val slipPaper: Color,
    val selectedTint: Color,
    val ink: Color,
    val inkSecondary: Color,
    val muted: Color,
    val border: Color,
    val borderStrong: Color,
    val gold: Color,
    val onGold: Color,
    val barPrimary: Color,
    val barSecondary: Color,
    val primaryButtonBg: Color,
    val primaryButtonFg: Color,
    val correct: Color,
    val correctTint: Color,
    val incorrect: Color,
    val incorrectTint: Color
)

@Composable
fun rememberExamPalette(): ExamPalette {
    val isDark = ReedTheme.colors.isDark
    return remember(isDark) {
        if (isDark) {
            ExamPalette(
                isDark = true,
                bg = Color(0xFF1E1B18),
                card = Color(0xFF26221D),
                cardElevated = Color(0xFF2B2620),
                slipPaper = Color(0xFF2C261F),
                selectedTint = Color(0xFF2F281D),
                ink = Color(0xFFE8E0CC),
                inkSecondary = Color(0xFFBDB39E),
                muted = Color(0xFF8F8573),
                border = Color(0xFF3A342C),
                borderStrong = Color(0xFF52493D),
                gold = Color(0xFFC89D54),
                onGold = Color(0xFF1E1B18),
                barPrimary = Color(0xFFE8E0CC),
                barSecondary = Color(0xFFC89D54),
                primaryButtonBg = Color(0xFFE8E0CC),
                primaryButtonFg = Color(0xFF1E1B18),
                correct = Color(0xFF7FA674),
                correctTint = Color(0xFF252E22),
                incorrect = Color(0xFFC97365),
                incorrectTint = Color(0xFF332320)
            )
        } else {
            ExamPalette(
                isDark = false,
                bg = Color(0xFFF4EFE6),
                card = Color(0xFFEAE2D3),
                cardElevated = Color(0xFFF9F5ED),
                slipPaper = Color(0xFFFBF8F2),
                selectedTint = Color(0xFFE3D5BC),
                ink = Color(0xFF2B2118),
                inkSecondary = Color(0xFF5C5248),
                muted = Color(0xFF7D7265),
                border = Color(0xFFD5CAB7),
                borderStrong = Color(0xFFB9AB94),
                gold = Color(0xFFA67A30),
                onGold = Color(0xFFFBF8F2),
                barPrimary = Color(0xFF2B2118),
                barSecondary = Color(0xFFC89D54),
                primaryButtonBg = Color(0xFF2B2118),
                primaryButtonFg = Color(0xFFF4EFE6),
                correct = Color(0xFF3E6B38),
                correctTint = Color(0xFFDCE6D8),
                incorrect = Color(0xFF9F4235),
                incorrectTint = Color(0xFFEDD9D5)
            )
        }
    }
}

/**
 * Draws crisp hairline archival corner ticks inside all 4 corners of a card.
 * Zero extra layout nodes, zero shadows/blur.
 */
fun Modifier.editorialCornerTicks(
    color: Color,
    tickLength: Dp = 8.dp,
    strokeWidth: Dp = 1.dp,
    inset: Dp = 4.dp
): Modifier = drawWithContent {
    drawContent()
    val len = tickLength.toPx()
    val sw = strokeWidth.toPx()
    val pad = inset.toPx()
    val r = size.width - pad
    val b = size.height - pad

    // Top-left
    drawLine(color, Offset(pad, pad), Offset(pad + len, pad), sw)
    drawLine(color, Offset(pad, pad), Offset(pad, pad + len), sw)
    // Top-right
    drawLine(color, Offset(r - len, pad), Offset(r, pad), sw)
    drawLine(color, Offset(r, pad), Offset(r, pad + len), sw)
    // Bottom-left
    drawLine(color, Offset(pad, b), Offset(pad + len, b), sw)
    drawLine(color, Offset(pad, b - len), Offset(pad, b), sw)
    // Bottom-right
    drawLine(color, Offset(r - len, b), Offset(r, b), sw)
    drawLine(color, Offset(r, b - len), Offset(r, b), sw)
}

fun formatExamTimer(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

fun formatExamDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

fun examCircledNumber(index: Int): String = when (index) {
    0 -> "①"
    1 -> "②"
    2 -> "③"
    3 -> "④"
    else -> (index + 1).toString()
}

fun examSubtypeLabelRes(subtype: String): Int = when (subtype) {
    "grammar_blank" -> R.string.exam_subtype_grammar_blank
    "synonym_underline" -> R.string.exam_subtype_synonym_underline
    "topic_id" -> R.string.exam_subtype_topic_id
    "detail_match" -> R.string.exam_subtype_detail_match
    "sentence_order" -> R.string.exam_subtype_sentence_order
    "content_blank" -> R.string.exam_subtype_content_blank
    "conjunction_blank" -> R.string.exam_subtype_conjunction_blank
    "main_topic" -> R.string.exam_subtype_main_topic
    "idiom_blank" -> R.string.exam_subtype_idiom_blank
    "emotion" -> R.string.exam_subtype_emotion
    "news_headline" -> R.string.exam_subtype_news_headline
    "sentence_insertion" -> R.string.exam_subtype_sentence_insertion
    "attitude" -> R.string.exam_subtype_attitude
    "purpose" -> R.string.exam_subtype_purpose
    else -> R.string.exam_subtype_other
}

fun examLevelBandLabelRes(band: ExamReadingLevelBand): Int = when (band) {
    ExamReadingLevelBand.BELOW_LEVEL_3 -> R.string.exam_level_below_3
    ExamReadingLevelBand.LEVEL_3 -> R.string.exam_level_3
    ExamReadingLevelBand.LEVEL_4 -> R.string.exam_level_4
    ExamReadingLevelBand.LEVEL_5 -> R.string.exam_level_5
    ExamReadingLevelBand.LEVEL_6 -> R.string.exam_level_6
}

object ExamVectorIcons {
    val BookmarkFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "ExamBookmarkFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 3f)
                horizontalLineTo(7f)
                curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f)
                verticalLineTo(21f)
                lineTo(12f, 18f)
                lineTo(19f, 21f)
                verticalLineTo(5f)
                curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f)
                close()
            }
        }.build()
    }

    val OmrGrid: ImageVector by lazy {
        ImageVector.Builder(
            name = "ExamOmrGrid",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            val coords = listOf(4f, 10f, 16f)
            coords.forEach { y ->
                coords.forEach { x ->
                    path(fill = SolidColor(Color.Black)) {
                        moveTo(x, y)
                        horizontalLineTo(x + 4f)
                        verticalLineTo(y + 4f)
                        horizontalLineTo(x)
                        close()
                    }
                }
            }
        }.build()
    }
}
