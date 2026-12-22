package com.example.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamDraft
import com.example.domain.model.ExamManifestEntry
import com.example.domain.model.ExamMode
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArchivalExamCard(
    entry: ExamManifestEntry,
    draft: ExamDraft?,
    bestAttempt: ExamAttempt?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = rememberExamPalette()
    val isRussian = LocalAppLanguage.current == AppLanguage.RUSSIAN
    val subtitle = if (isRussian) {
        entry.subtitleRu.ifBlank { entry.subtitleEn }
    } else {
        entry.subtitleEn.ifBlank { entry.subtitleRu }
    }

    val statusText: String
    val statusHighlighted: Boolean
    when {
        draft != null -> {
            val qNum = (draft.currentIndex + 1).coerceIn(1, entry.questionCount)
            statusText = if (draft.mode == ExamMode.TIMED_EXAM) {
                stringResource(
                    R.string.exam_continue_timed_status,
                    qNum,
                    entry.questionCount,
                    formatExamTimer(draft.remainingSeconds)
                )
            } else {
                stringResource(
                    R.string.exam_continue_review_status,
                    qNum,
                    entry.questionCount
                )
            }
            statusHighlighted = true
        }

        bestAttempt != null -> {
            statusText = stringResource(
                R.string.exam_best_score_status,
                bestAttempt.score,
                bestAttempt.totalPoints
            )
            statusHighlighted = false
        }

        else -> {
            statusText = stringResource(R.string.exam_status_new)
            statusHighlighted = true
        }
    }

    val shape = RoundedCornerShape(10.dp)
    ReedSurface(
        onClick = onClick,
        shape = shape,
        color = palette.card,
        border = BorderStroke(1.dp, if (draft != null) palette.gold else palette.border),
        pressScale = 0.985f,
        modifier = modifier
            .fillMaxWidth()
            .editorialCornerTicks(
                color = palette.gold.copy(alpha = 0.45f),
                tickLength = 7.dp,
                strokeWidth = 1.dp,
                inset = 4.dp
            )
            .testTag("home_exam_card_${entry.examId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.exam_eyebrow),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.gold
                    )
                    ReedText(
                        text = entry.titleKo,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        ReedText(
                            text = subtitle,
                            style = ReedTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.size(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .border(1.dp, palette.borderStrong, CircleShape)
                ) {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = palette.gold,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Meta pills: 50 вопросов · 70 мин · Проверен ✓
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExamCardPill(
                    text = stringResource(R.string.exam_pill_questions, entry.questionCount),
                    palette = palette
                )
                ExamCardPill(
                    text = stringResource(R.string.exam_pill_minutes, entry.timeLimitMinutes),
                    palette = palette
                )
                if (entry.verified) {
                    ExamCardPill(
                        text = stringResource(R.string.exam_pill_verified),
                        palette = palette,
                        goldAccent = true
                    )
                }
            }

            ReedDivider(color = palette.border, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (statusHighlighted) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.gold)
                        )
                    }
                    ReedText(
                        text = statusText,
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (statusHighlighted) palette.gold else palette.ink
                    )
                }
                if (draft != null && bestAttempt != null) {
                    ReedText(
                        text = stringResource(
                            R.string.exam_best_score_status,
                            bestAttempt.score,
                            bestAttempt.totalPoints
                        ),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.muted
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamCardPill(
    text: String,
    palette: ExamPalette,
    goldAccent: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (goldAccent) palette.selectedTint else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (goldAccent) palette.gold.copy(alpha = 0.6f) else palette.border,
                shape = RoundedCornerShape(4.dp)
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        ReedText(
            text = text,
            style = ReedTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = if (goldAccent) palette.gold else palette.inkSecondary,
            maxLines = 1
        )
    }
}
