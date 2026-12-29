package com.example.ui.exam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget

@Composable
fun ExamOmrSheetOverlay(
    totalQuestions: Int,
    currentIndex: Int,
    answers: Map<Int, Int>,
    flaggedQuestions: Set<Int>,
    palette: ExamPalette,
    isSubmitting: Boolean = false,
    onJumpToIndex: (Int) -> Unit,
    onFinishAndGrade: () -> Unit,
    onDismiss: () -> Unit
) {
    val answeredCount = answers.size
    val unansweredCount = (totalQuestions - answeredCount).coerceAtLeast(0)
    val rows = remember(totalQuestions) {
        (1..totalQuestions).chunked(5)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(palette.bg)
                .border(
                    width = 1.dp,
                    color = palette.borderStrong,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("exam_omr_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ReedText(
                        text = stringResource(R.string.exam_omr_title),
                        style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.ink
                    )
                    ReedText(
                        text = stringResource(
                            R.string.exam_omr_progress,
                            answeredCount,
                            totalQuestions
                        ),
                        style = ReedTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.muted
                    )
                }
                ReedIconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("exam_omr_close")
                ) {
                    ReedIcon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.common_close),
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Legend row (Answered, Current, Unanswered, Flagged)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OmrLegendItem(color = palette.gold, outlined = false, label = stringResource(R.string.exam_omr_answered), palette = palette)
                OmrLegendItem(color = Color.Transparent, outlined = true, label = stringResource(R.string.exam_omr_current), palette = palette)
                OmrLegendItem(color = palette.card, outlined = false, label = stringResource(R.string.exam_omr_unanswered), palette = palette)
                OmrLegendFlaggedItem(label = stringResource(R.string.exam_omr_flagged), palette = palette)
            }

            ReedDivider(color = palette.border, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rows.forEach { rowNumbers ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowNumbers.forEach { number ->
                            val index = number - 1
                            val isCurrent = index == currentIndex
                            val isAnswered = answers.containsKey(number)
                            val isFlagged = flaggedQuestions.contains(number)
                            val bg = when {
                                isAnswered -> palette.gold
                                else -> palette.card
                            }
                            val borderColor = when {
                                isCurrent -> palette.ink
                                isAnswered -> palette.gold
                                else -> palette.border
                            }
                            val textColor = when {
                                isAnswered -> palette.onGold
                                else -> palette.inkSecondary
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .reedMinTouchTarget()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .border(
                                        width = if (isCurrent) 2.dp else 1.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable(role = Role.Button) { onJumpToIndex(index) }
                                    .testTag("exam_omr_cell_$number")
                            ) {
                                ReedText(
                                    text = number.toString(),
                                    style = ReedTheme.typography.labelLarge.copy(
                                        fontWeight = if (isCurrent || isAnswered) FontWeight.Bold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 13.sp
                                    ),
                                    color = textColor
                                )
                                if (isFlagged) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isAnswered) palette.onGold else palette.gold)
                                    )
                                }
                            }
                        }
                        repeat(5 - rowNumbers.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            ReedDivider(color = palette.border, thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            ReedButton(
                onClick = onFinishAndGrade,
                enabled = !isSubmitting,
                shape = CircleShape,
                containerColor = palette.primaryButtonBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("exam_omr_submit_btn")
            ) {
                ReedText(
                    text = if (unansweredCount > 0) {
                        stringResource(R.string.exam_omr_submit_with_unanswered, unansweredCount)
                    } else {
                        stringResource(R.string.exam_omr_submit_all_done)
                    },
                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.primaryButtonFg
                )
            }
        }
    }
}

@Composable
private fun OmrLegendItem(
    color: Color,
    outlined: Boolean,
    label: String,
    palette: ExamPalette
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
                .border(
                    width = if (outlined) 1.5.dp else 1.dp,
                    color = if (outlined) palette.ink else palette.borderStrong,
                    shape = RoundedCornerShape(3.dp)
                )
        )
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = palette.muted,
            maxLines = 1
        )
    }
}

@Composable
private fun OmrLegendFlaggedItem(
    label: String,
    palette: ExamPalette
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(palette.card)
                .border(1.dp, palette.borderStrong, RoundedCornerShape(3.dp))
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(1.5.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(palette.gold)
            )
        }
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = palette.muted,
            maxLines = 1
        )
    }
}
