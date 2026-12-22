package com.example.ui.exam

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamDraft
import com.example.domain.model.ExamManifestEntry
import com.example.domain.model.ExamMode
import com.example.ui.common.DateFormatUtil
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget
import java.util.Locale

@Composable
fun ExamModeSheetOverlay(
    entry: ExamManifestEntry,
    draft: ExamDraft?,
    attempts: List<ExamAttempt>,
    onStartTimedExam: (restart: Boolean) -> Unit,
    onStartFreeReview: (restart: Boolean) -> Unit,
    onOpenAttempt: (ExamAttempt) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = rememberExamPalette()
    val isRussian = LocalAppLanguage.current == AppLanguage.RUSSIAN
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }
    val subtitle = if (isRussian) {
        entry.subtitleRu.ifBlank { entry.subtitleEn }
    } else {
        entry.subtitleEn.ifBlank { entry.subtitleRu }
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
                .padding(horizontal = 22.dp, vertical = 20.dp)
                .testTag("exam_mode_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = stringResource(R.string.exam_eyebrow),
                    style = ReedTheme.typography.labelSmall.copy(
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = palette.gold
                )
                ReedIconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("exam_mode_sheet_close")
                ) {
                    ReedIcon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.common_close),
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            ReedText(
                text = entry.titleKo,
                style = ReedTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = palette.ink
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                ReedText(
                    text = subtitle,
                    style = ReedTheme.typography.bodyMedium,
                    color = palette.inkSecondary
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Resume active draft option if present
            if (draft != null) {
                val qNum = (draft.currentIndex + 1).coerceIn(1, entry.questionCount)
                val statusText = if (draft.mode == ExamMode.TIMED_EXAM) {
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
                ModeActionCard(
                    title = stringResource(R.string.exam_mode_resume_title),
                    subtitle = statusText,
                    palette = palette,
                    highlighted = true,
                    onClick = {
                        if (draft.mode == ExamMode.TIMED_EXAM) {
                            onStartTimedExam(false)
                        } else {
                            onStartFreeReview(false)
                        }
                    },
                    testTag = "exam_mode_resume_btn"
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            ModeActionCard(
                title = stringResource(R.string.exam_mode_timed_title, entry.timeLimitMinutes),
                subtitle = stringResource(R.string.exam_mode_timed_subtitle),
                palette = palette,
                highlighted = draft == null,
                onClick = { onStartTimedExam(true) },
                testTag = "exam_mode_timed_btn"
            )
            Spacer(modifier = Modifier.height(10.dp))
            ModeActionCard(
                title = stringResource(R.string.exam_mode_review_title),
                subtitle = stringResource(R.string.exam_mode_review_subtitle),
                palette = palette,
                highlighted = false,
                onClick = { onStartFreeReview(true) },
                testTag = "exam_mode_review_btn"
            )

            if (attempts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(18.dp))
                ReedDivider(color = palette.border, thickness = 1.dp)
                Spacer(modifier = Modifier.height(12.dp))
                ReedText(
                    text = stringResource(R.string.exam_attempts_history_title),
                    style = ReedTheme.typography.labelMedium.copy(
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = palette.muted
                )
                Spacer(modifier = Modifier.height(8.dp))
                attempts.take(3).forEach { attempt ->
                    val modeLabel = if (attempt.mode == ExamMode.TIMED_EXAM) {
                        stringResource(R.string.exam_mode_badge_timed)
                    } else {
                        stringResource(R.string.exam_mode_badge_review)
                    }
                    val dateLabel = remember(attempt.timestampMillis, locale) {
                        DateFormatUtil.formatEditorialDate(attempt.timestampMillis, locale)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .reedMinTouchTarget()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { onOpenAttempt(attempt) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("exam_attempt_row_${attempt.attemptId}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReedIcon(
                                imageVector = ReedIcons.History,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(16.dp)
                            )
                            ReedText(
                                text = "$dateLabel · $modeLabel",
                                style = ReedTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReedText(
                                text = "${attempt.score}/${attempt.totalPoints}",
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.gold
                            )
                            ReedIcon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeActionCard(
    title: String,
    subtitle: String,
    palette: ExamPalette,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bg = if (highlighted) palette.selectedTint else palette.card
    val border = if (highlighted) palette.gold else palette.border
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ReedText(
                    text = title,
                    style = ReedTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = palette.ink
                )
                ReedText(
                    text = subtitle,
                    style = ReedTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
            }
            Spacer(modifier = Modifier.size(10.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (highlighted) palette.gold else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (highlighted) palette.gold else palette.borderStrong,
                        shape = CircleShape
                    )
            ) {
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = if (highlighted) palette.onGold else palette.inkSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
