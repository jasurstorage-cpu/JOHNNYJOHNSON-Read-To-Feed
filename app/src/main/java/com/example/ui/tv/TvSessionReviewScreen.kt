package com.example.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.common.StudySessionTracker
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.review.SessionReviewViewModel
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Split 10-foot Android TV Results & Post-Quiz Explanations screen.
 * Left column shows score summary & actions; right column scrolls detailed explanations.
 */
@Composable
fun TvSessionReviewScreen(
    viewModel: SessionReviewViewModel,
    onDoneClick: () -> Unit,
    onFlushReviewWithInteraction: (seconds: Long, hasInteracted: Boolean) -> Unit = { _, _ -> },
    onPerfectScoreReviewReady: (correctCount: Int, totalQuestions: Int) -> Unit = { _, _ -> },
    earnedCookies: Int? = null,
    blockedByAntiClicker: Boolean = false
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val doneFocus = remember { FocusRequester() }

    val tracker = remember {
        StudySessionTracker(onFlushSeconds = { secs -> onFlushReviewWithInteraction(secs, true) })
    }
    DisposableEffect(tracker) {
        onDispose { tracker.flush() }
    }

    LaunchedEffect(uiState.isInitialLoading, uiState.questions.size) {
        if (!uiState.isInitialLoading && uiState.questions.isNotEmpty()) {
            onPerfectScoreReviewReady(uiState.correctCount, uiState.questions.size)
            runCatching { doneFocus.requestFocus() }
        }
    }

    BackHandler {
        tracker.flush()
        onDoneClick()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_session_review_screen")
    ) {
        TvTopBar(
            title = uiState.readingTitle.ifBlank { stringResource(R.string.tv_nav_home) },
            subtitle = "${uiState.correctCount}/${uiState.questions.size}",
            onBackClick = {
                tracker.flush()
                onDoneClick()
            }
        )

        if (uiState.isInitialLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ReedCircularProgressIndicator(color = tvPalette.gold, strokeWidth = 3.dp)
            }
        } else {
            val total = uiState.questions.size
            val pct = if (total > 0) (uiState.correctCount * 100) / total else 0

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Left summary panel
                Column(
                    modifier = Modifier
                        .weight(0.32f)
                        .fillMaxHeight()
                        .background(tvPalette.panelSurface, RoundedCornerShape(metrics.cardRadius))
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(metrics.cardRadius))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ReedText(
                        text = "$pct%",
                        style = ReedTheme.typography.headlineLarge.copy(
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (pct >= 60) tvPalette.correct else tvPalette.gold
                    )
                    ReedText(
                        text = "${uiState.correctCount} / $total",
                        style = ReedTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    if (earnedCookies != null && earnedCookies > 0) {
                        ReedText(
                            text = "+$earnedCookies ${stringResource(R.string.tv_cookies_label)}",
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = tvPalette.gold
                        )
                    } else if (blockedByAntiClicker) {
                        ReedText(
                            text = stringResource(R.string.home_weekly_articles_tooltip),
                            style = ReedTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    if (uiState.isAnalyzingSession) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReedCircularProgressIndicator(
                                color = tvPalette.gold,
                                strokeWidth = 2.dp,
                                modifier = Modifier.padding(2.dp)
                            )
                            ReedText(
                                text = stringResource(R.string.history_detail_analyze_running),
                                style = ReedTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (uiState.canRetryAnalysis) {
                        TvActionButton(
                            label = stringResource(R.string.review_retry_analysis_cta),
                            isPrimary = false,
                            onClick = { viewModel.retrySessionAnalysis() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    TvActionButton(
                        label = stringResource(R.string.tv_done_home),
                        isPrimary = true,
                        focusRequester = doneFocus,
                        onClick = {
                            tracker.flush()
                            onDoneClick()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tv_review_done_btn")
                    )
                }

                // Right scrollable explanations list
                LazyColumn(
                    modifier = Modifier
                        .weight(0.68f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(uiState.questions, key = { _, q -> q.id }) { idx, q ->
                        val picked = uiState.selectedAnswers[q.id]
                        val isCorrect = picked == q.correctAnswer
                        TvFocusableCard(
                            onClick = { tracker.onEngagedInteraction() },
                            shape = RoundedCornerShape(metrics.cardRadius),
                            containerColor = if (isCorrect) tvPalette.correctBg else tvPalette.wrongBg,
                            focusedContainerColor = if (isCorrect) tvPalette.correctBg else tvPalette.wrongBg,
                            borderColor = if (isCorrect) tvPalette.correct.copy(alpha = 0.5f) else tvPalette.wrong.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    ReedText(
                                        text = "${stringResource(R.string.tv_question_label)} ${idx + 1}",
                                        style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (isCorrect) tvPalette.correct else tvPalette.wrong
                                    )
                                    ReedText(
                                        text = "✓ ${q.correctAnswer + 1}" + if (picked != null && picked != q.correctAnswer) "  ·  ✗ ${picked + 1}" else "",
                                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                }
                                TvKoreanText(
                                    text = parseEditorialMarkup(q.text),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (q.explanation.isNotBlank()) {
                                    ReedText(
                                        text = q.explanation,
                                        style = ReedTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp),
                                        color = colors.textPrimary
                                    )
                                }
                                if (q.evidence.isNotBlank()) {
                                    TvKoreanText(
                                        text = "“${q.evidence}”",
                                        fontSize = 16.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
