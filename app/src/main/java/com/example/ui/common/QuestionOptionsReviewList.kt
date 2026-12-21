package com.example.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Flat editorial list displaying all 4 TOPIK answer options in review/history cards,
 * clearly distinguishing the correct answer and the user's selected choice while keeping
 * every Korean option legible.
 */
@Composable
fun QuestionOptionsReviewList(
    options: List<String>,
    correctAnswer: Int,
    selectedOptionIndex: Int?,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "review_option",
    savedWords: Set<String> = emptySet(),
    onOptionClick: (() -> Unit)? = null,
    onOptionLongClick: ((String) -> Unit)? = null
) {
    val accent = ReedTheme.colors.accentDark
    val onAccent = ReedTheme.colors.onAccentDark
    val secondary = ReedTheme.colors.textSecondary
    val cardBorder = ReedTheme.colors.cardBorder
    val correctBg = ReedTheme.colors.surfaceSoft
    val wrongBg = ReedTheme.colors.background
    val savedHighlightBg = remember(accent) { accent.copy(alpha = 0.14f) }
    val correctBorder = remember(accent) { BorderStroke(1.dp, accent.copy(alpha = 0.28f)) }
    val subtleBorder = remember(cardBorder) { BorderStroke(1.dp, cardBorder) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEachIndexed { index, rawOption ->
            val isCorrectOption = index == correctAnswer
            val isSelected = selectedOptionIndex == index
            val isWrongSelection = isSelected && !isCorrectOption

            val cleanOption = remember(rawOption) {
                parseEditorialMarkup(rawOption.trim())
            }
            val formattedOption = remember(cleanOption, savedWords, savedHighlightBg) {
                annotateSavedWords(
                    parsed = cleanOption,
                    savedWords = savedWords,
                    highlightBg = savedHighlightBg
                )
            }

            val containerColor = when {
                isCorrectOption -> correctBg
                isWrongSelection -> wrongBg
                else -> Color.Transparent
            }
            val border = when {
                isCorrectOption -> correctBorder
                isWrongSelection -> subtleBorder
                else -> null
            }
            val indexColor = when {
                isCorrectOption -> accent
                else -> secondary
            }
            val textColor = when {
                isCorrectOption -> accent
                isWrongSelection -> secondary
                else -> accent.copy(alpha = 0.82f)
            }

            val optionTagModifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_$index")

            if (onOptionLongClick != null) {
                ReedSurface(
                    onClick = { onOptionClick?.invoke() },
                    onLongClick = { onOptionLongClick(cleanOption.text) },
                    pressScale = 0.99f,
                    shape = RoundedCornerShape(8.dp),
                    color = containerColor,
                    border = border,
                    modifier = optionTagModifier
                ) {
                    QuestionOptionReviewRow(
                        index = index,
                        formattedOption = formattedOption,
                        isCorrectOption = isCorrectOption,
                        isWrongSelection = isWrongSelection,
                        accent = accent,
                        onAccent = onAccent,
                        secondary = secondary,
                        indexColor = indexColor,
                        textColor = textColor,
                        subtleBorder = subtleBorder
                    )
                }
            } else {
                ReedSurface(
                    shape = RoundedCornerShape(8.dp),
                    color = containerColor,
                    border = border,
                    modifier = optionTagModifier
                ) {
                    QuestionOptionReviewRow(
                        index = index,
                        formattedOption = formattedOption,
                        isCorrectOption = isCorrectOption,
                        isWrongSelection = isWrongSelection,
                        accent = accent,
                        onAccent = onAccent,
                        secondary = secondary,
                        indexColor = indexColor,
                        textColor = textColor,
                        subtleBorder = subtleBorder
                    )
                }
            }
        }

        if (selectedOptionIndex == null) {
            ReedText(
                text = stringResource(R.string.review_unanswered),
                style = ReedTheme.typography.labelSmall,
                color = secondary,
                modifier = Modifier.padding(start = 10.dp, top = 2.dp)
            )
        }
    }
}

@Composable
private fun QuestionOptionReviewRow(
    index: Int,
    formattedOption: androidx.compose.ui.text.AnnotatedString,
    isCorrectOption: Boolean,
    isWrongSelection: Boolean,
    accent: Color,
    onAccent: Color,
    secondary: Color,
    indexColor: Color,
    textColor: Color,
    subtleBorder: BorderStroke
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top
    ) {
        ReedText(
            text = "${index + 1}.",
            style = ReedTheme.typography.bodySmall.copy(
                fontWeight = if (isCorrectOption || isWrongSelection) {
                    FontWeight.Bold
                } else {
                    FontWeight.Medium
                },
                lineHeight = 19.sp
            ),
            color = indexColor
        )

        Spacer(modifier = Modifier.width(8.dp))

        ReedText(
            text = formattedOption,
            style = ReedTheme.typography.bodySmall.copy(
                fontWeight = if (isCorrectOption) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = 19.sp
            ),
            color = textColor,
            modifier = Modifier.weight(1f)
        )

        if (isCorrectOption) {
            Spacer(modifier = Modifier.width(8.dp))
            ReedSurface(
                shape = CircleShape,
                color = accent
            ) {
                ReedText(
                    text = stringResource(R.string.review_option_tag_correct),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = onAccent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        } else if (isWrongSelection) {
            Spacer(modifier = Modifier.width(8.dp))
            ReedSurface(
                shape = CircleShape,
                color = Color.Transparent,
                border = subtleBorder
            ) {
                ReedText(
                    text = stringResource(R.string.review_option_tag_your_choice),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = secondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}
