package com.example.ui.exam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamDraft
import com.example.domain.model.ExamManifestEntry
import com.example.domain.model.ExamMode
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

@Composable
fun ExamBookletGridRow(
    entries: List<ExamManifestEntry>,
    draftsByExamId: Map<String, ExamDraft>,
    bestAttemptFor: (String) -> ExamAttempt?,
    onExamClick: (ExamManifestEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember(entries) {
        entries.chunked(2)
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { rowEntries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowEntries.forEach { entry ->
                    ArchivalExamBookletCard(
                        entry = entry,
                        draft = draftsByExamId[entry.examId],
                        bestAttempt = bestAttemptFor(entry.examId),
                        onClick = { onExamClick(entry) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowEntries.size == 1) {
                    UpcomingExamPlaceholderCard(
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun ArchivalExamBookletCard(
    entry: ExamManifestEntry,
    draft: ExamDraft?,
    bestAttempt: ExamAttempt?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = ReedTheme.colors.isDark
    val surfaceColor = if (isDark) Color(0xFF211E1A) else Color(0xFFF9F5ED)
    val borderColor = if (isDark) Color(0xFF3E3830) else Color(0xFFCFC4B2)
    val spineColor = if (isDark) Color(0xFF7A7060) else Color(0xFF9C907D)
    val inkCream = if (isDark) Color(0xFFE8E0CC) else Color(0xFF2B2118)
    val mutedText = if (isDark) Color(0xFF9D9280) else Color(0xFF6E6355)
    val dividerColor = if (isDark) Color(0xFF3A342C) else Color(0xFFD9CFBF)
    val trackColor = if (isDark) Color(0xFF332E28) else Color(0xFFDFD5C5)
    val fillGold = Color(0xFFB99455)

    val shortNumberTitle = remember(entry.titleKo) {
        val match = Regex("제\\d+회").find(entry.titleKo)
        match?.value ?: entry.titleKo.replace("TOPIK II 읽기", "").trim().ifBlank { entry.titleKo }
    }

    val totalQuestions = entry.questionCount.coerceAtLeast(1)
    val progressLabel: String
    val timeOrMetaLabel: String
    val progressFraction: Float
    val bottomActionText: String

    when {
        draft != null -> {
            val answered = draft.answers.size
            val qDisplay = (draft.currentIndex + 1).coerceIn(1, totalQuestions)
            progressLabel = "Q$qDisplay/$totalQuestions"
            timeOrMetaLabel = if (draft.mode == ExamMode.TIMED_EXAM) {
                formatExamTimer(draft.remainingSeconds)
            } else {
                "$answered/$totalQuestions"
            }
            progressFraction = (answered.toFloat() / totalQuestions.toFloat()).coerceIn(0.06f, 1f)
            bottomActionText = stringResource(R.string.exam_booklet_action_continue)
        }

        bestAttempt != null -> {
            progressLabel = "${bestAttempt.score}/${bestAttempt.totalPoints}"
            timeOrMetaLabel = "${bestAttempt.correctCount}/$totalQuestions"
            progressFraction = (bestAttempt.score.toFloat() / bestAttempt.totalPoints.coerceAtLeast(1).toFloat())
                .coerceIn(0f, 1f)
            bottomActionText = stringResource(R.string.exam_booklet_action_review)
        }

        else -> {
            progressLabel = "Q0/$totalQuestions"
            timeOrMetaLabel = "${entry.timeLimitMinutes}:00"
            progressFraction = 0f
            bottomActionText = stringResource(R.string.exam_booklet_action_start)
        }
    }

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .aspectRatio(3f / 4f)
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("home_exam_card_${entry.examId}")
    ) {
        // Subtle 3.dp muted taupe-parchment vertical spine on the left edge
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(3.dp)
                .fillMaxHeight()
                .background(spineColor)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 15.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top micro-row: "TOPIK II" + subtle "✓" badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = "TOPIK II",
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = mutedText,
                    maxLines = 1
                )
                if (entry.verified) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .border(1.dp, mutedText.copy(alpha = 0.55f), CircleShape)
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.Check,
                            contentDescription = stringResource(R.string.exam_pill_verified),
                            tint = mutedText,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            // Centered serif edition title + subtitle
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                ReedText(
                    text = shortNumberTitle,
                    style = ReedTheme.typography.headlineMedium.copy(
                        fontFamily = FontFamily.Serif,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = inkCream,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ReedText(
                    text = stringResource(R.string.exam_booklet_subtitle),
                    style = ReedTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = mutedText,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bottom progress & action section
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Faint dashed horizontal divider
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                ) {
                    drawLine(
                        color = dividerColor,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = progressLabel,
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = mutedText,
                            maxLines = 1
                        )
                        ReedText(
                            text = timeOrMetaLabel,
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Medium
                            ),
                            color = mutedText,
                            maxLines = 1
                        )
                    }

                    // Thin 3.dp progress track with muted antique gold fill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(trackColor)
                    ) {
                        if (progressFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(fillGold)
                            )
                        }
                    }
                }

                ReedText(
                    text = bottomActionText,
                    style = ReedTheme.typography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = inkCream,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun UpcomingExamPlaceholderCard(
    modifier: Modifier = Modifier
) {
    val isDark = ReedTheme.colors.isDark
    val bgColor = if (isDark) Color(0xFF1B1815) else Color(0xFFEFE9DE)
    val dashedBorderColor = if (isDark) Color(0xFF353029) else Color(0xFFC8BCAA)
    val mutedTitle = if (isDark) Color(0xFF6B6254) else Color(0xFF8C8171)
    val mutedSub = if (isDark) Color(0xFF564F44) else Color(0xFF9E9384)
    val pillBg = if (isDark) Color(0xFF231F1B) else Color(0xFFE6DEC9)

    val shape = RoundedCornerShape(10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(3f / 4f)
            .clip(shape)
            .background(bgColor)
            .drawBehind {
                val strokeWidth = 1.dp.toPx()
                val radiusPx = 10.dp.toPx()
                drawRoundRect(
                    color = dashedBorderColor,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                )
            }
            .testTag("home_exam_placeholder_card")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            ReedText(
                text = stringResource(R.string.exam_placeholder_title),
                style = ReedTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Serif,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp
                ),
                color = mutedTitle,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            ReedText(
                text = stringResource(R.string.exam_placeholder_subtitle),
                style = ReedTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = mutedSub,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(1.dp, dashedBorderColor, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.exam_placeholder_pill),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = mutedTitle,
                    maxLines = 1
                )
            }
        }
    }
}
