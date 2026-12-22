package com.example.ui.exam

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.ExamQuestion
import com.example.domain.model.ExamReadingLevelBand
import com.example.domain.model.ExamSubtypeStat
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget

@Composable
fun ExamResultsScreen(
    viewModel: ExamResultsViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberExamPalette()
    val isRussian = LocalAppLanguage.current == AppLanguage.RUSSIAN

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedIconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("exam_results_back_btn")
            ) {
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = palette.ink
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                ReedText(
                    text = stringResource(R.string.exam_results_eyebrow),
                    style = ReedTheme.typography.labelSmall.copy(
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp
                    ),
                    color = palette.gold
                )
                ReedText(
                    text = (uiState as? ExamResultsUiState.Success)?.exam?.titleKo
                        ?: stringResource(R.string.exam_results_title),
                    style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        ReedDivider(color = palette.border, thickness = 1.dp)

        when (val state = uiState) {
            is ExamResultsUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ReedCircularProgressIndicator(color = palette.gold, strokeWidth = 2.dp)
                }
            }

            is ExamResultsUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    ReedText(
                        text = stringResource(R.string.exam_results_missing),
                        style = ReedTheme.typography.bodyLarge,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ReedButton(
                        onClick = onBackClick,
                        shape = CircleShape,
                        containerColor = palette.primaryButtonBg
                    ) {
                        ReedText(
                            text = stringResource(R.string.common_back),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.primaryButtonFg
                        )
                    }
                }
            }

            is ExamResultsUiState.Success -> {
                val filteredQuestions = remember(state.exam.questions, state.attempt, state.filter) {
                    state.exam.questions.filter { q ->
                        when (state.filter) {
                            ExamResultsFilter.ALL -> true
                            ExamResultsFilter.WRONG -> state.attempt.answers[q.number] != q.correctIndex
                            ExamResultsFilter.FLAGGED -> state.attempt.flaggedQuestions.contains(q.number)
                        }
                    }
                }
                val levelBand = remember(state.attempt.score, state.attempt.totalPoints) {
                    ExamReadingLevelBand.fromReadingScore(state.attempt.score, state.attempt.totalPoints)
                }
                val wrongCount = remember(state.exam.questions, state.attempt) {
                    state.exam.questions.count { state.attempt.answers[it.number] != it.correctIndex }
                }
                val flaggedCount = state.attempt.flaggedQuestions.size

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "score_hero") {
                            ScoreHeroCard(
                                score = state.attempt.score,
                                totalPoints = state.attempt.totalPoints,
                                correctCount = state.attempt.correctCount,
                                questionCount = state.attempt.questionCount,
                                elapsedSeconds = state.attempt.elapsedSeconds,
                                levelBand = levelBand,
                                palette = palette
                            )
                        }

                        if (state.attempt.subtypeStats.isNotEmpty()) {
                            item(key = "subtype_breakdown") {
                                SubtypeBreakdownCard(
                                    stats = state.attempt.subtypeStats,
                                    palette = palette
                                )
                            }
                        }

                        item(key = "filter_chips") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ResultsFilterChip(
                                    label = stringResource(R.string.exam_filter_all, state.exam.questions.size),
                                    selected = state.filter == ExamResultsFilter.ALL,
                                    palette = palette,
                                    onClick = { viewModel.setFilter(ExamResultsFilter.ALL) },
                                    testTag = "exam_results_filter_all"
                                )
                                ResultsFilterChip(
                                    label = stringResource(R.string.exam_filter_wrong, wrongCount),
                                    selected = state.filter == ExamResultsFilter.WRONG,
                                    palette = palette,
                                    onClick = { viewModel.setFilter(ExamResultsFilter.WRONG) },
                                    testTag = "exam_results_filter_wrong"
                                )
                                ResultsFilterChip(
                                    label = stringResource(R.string.exam_filter_flagged, flaggedCount),
                                    selected = state.filter == ExamResultsFilter.FLAGGED,
                                    palette = palette,
                                    onClick = { viewModel.setFilter(ExamResultsFilter.FLAGGED) },
                                    testTag = "exam_results_filter_flagged"
                                )
                            }
                        }

                        if (filteredQuestions.isEmpty()) {
                            item(key = "empty_filter") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ReedText(
                                        text = stringResource(R.string.exam_results_empty_filter),
                                        style = ReedTheme.typography.bodyMedium,
                                        color = palette.muted
                                    )
                                }
                            }
                        } else {
                            items(
                                items = filteredQuestions,
                                key = { it.number }
                            ) { q ->
                                ReviewQuestionCard(
                                    question = q,
                                    userAnswerIndex = state.attempt.answers[q.number],
                                    isFlagged = state.attempt.flaggedQuestions.contains(q.number),
                                    isExpanded = state.expandedQuestionNumbers.contains(q.number),
                                    isRussian = isRussian,
                                    palette = palette,
                                    onToggleExpand = { viewModel.toggleExpanded(q.number) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreHeroCard(
    score: Int,
    totalPoints: Int,
    correctCount: Int,
    questionCount: Int,
    elapsedSeconds: Int,
    levelBand: ExamReadingLevelBand,
    palette: ExamPalette
) {
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.borderStrong, shape)
            .editorialCornerTicks(color = palette.gold.copy(alpha = 0.6f), tickLength = 8.dp, strokeWidth = 1.dp, inset = 5.dp)
            .padding(20.dp)
            .testTag("exam_results_score_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                ReedText(
                    text = score.toString(),
                    style = ReedTheme.typography.headlineLarge.copy(
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.gold
                )
                ReedText(
                    text = " / $totalPoints",
                    style = ReedTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.muted,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                ReedText(
                    text = stringResource(R.string.exam_results_elapsed, formatExamDuration(elapsedSeconds)),
                    style = ReedTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.ink
                )
                ReedText(
                    text = stringResource(R.string.exam_results_correct_ratio, correctCount, questionCount),
                    style = ReedTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = palette.muted
                )
            }
        }
        ReedDivider(color = palette.border, thickness = 1.dp)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ReedText(
                text = stringResource(
                    R.string.exam_results_level_estimate,
                    stringResource(examLevelBandLabelRes(levelBand))
                ),
                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = palette.ink
            )
            ReedText(
                text = stringResource(R.string.exam_results_level_disclaimer),
                style = ReedTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = palette.muted
            )
        }
    }
}

@Composable
private fun SubtypeBreakdownCard(
    stats: List<ExamSubtypeStat>,
    palette: ExamPalette
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ReedText(
            text = stringResource(R.string.exam_results_breakdown_title),
            style = ReedTheme.typography.labelMedium.copy(
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = palette.gold
        )
        stats.forEach { stat ->
            val pct = (stat.accuracyFraction * 100f).toInt()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReedText(
                        text = stringResource(examSubtypeLabelRes(stat.subtype)),
                        style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    ReedText(
                        text = "${stat.correctCount}/${stat.totalCount} · $pct%",
                        style = ReedTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.inkSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(palette.border)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(stat.accuracyFraction.coerceIn(0f, 1f))
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    stat.accuracyFraction >= 0.75f -> palette.correct
                                    stat.accuracyFraction >= 0.45f -> palette.gold
                                    else -> palette.incorrect
                                }
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultsFilterChip(
    label: String,
    selected: Boolean,
    palette: ExamPalette,
    onClick: () -> Unit,
    testTag: String
) {
    ReedSurface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) palette.gold else palette.card,
        border = BorderStroke(1.dp, if (selected) palette.gold else palette.border),
        modifier = Modifier
            .reedMinTouchTarget()
            .testTag(testTag)
    ) {
        ReedText(
            text = label,
            style = ReedTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = if (selected) palette.onGold else palette.inkSecondary,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun ReviewQuestionCard(
    question: ExamQuestion,
    userAnswerIndex: Int?,
    isFlagged: Boolean,
    isExpanded: Boolean,
    isRussian: Boolean,
    palette: ExamPalette,
    onToggleExpand: () -> Unit
) {
    val isCorrect = userAnswerIndex != null && userAnswerIndex == question.correctIndex
    val statusColor = when {
        isCorrect -> palette.correct
        else -> palette.incorrect
    }
    val userBadge = userAnswerIndex?.let(::examCircledNumber) ?: "—"
    val correctBadge = examCircledNumber(question.correctIndex)
    val explanation = if (isRussian) {
        question.explanationRu.ifBlank { question.explanationEn }
    } else {
        question.explanationEn.ifBlank { question.explanationRu }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.card)
            .border(1.dp, if (isExpanded) palette.borderStrong else palette.border, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onToggleExpand)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("exam_result_q_${question.number}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isCorrect) palette.correctTint else palette.incorrectTint)
                    .border(1.dp, statusColor, RoundedCornerShape(6.dp))
            ) {
                ReedText(
                    text = question.number.toString(),
                    style = ReedTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = statusColor
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                ReedText(
                    text = stringResource(examSubtypeLabelRes(question.subtype)),
                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ReedText(
                    text = stringResource(R.string.exam_results_answer_pair, userBadge, correctBadge),
                    style = ReedTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = if (isCorrect) palette.correct else palette.inkSecondary
                )
            }
            if (isFlagged) {
                ReedIcon(
                    imageVector = ExamVectorIcons.BookmarkFilled,
                    contentDescription = stringResource(R.string.exam_flag_question),
                    tint = palette.gold,
                    modifier = Modifier.size(16.dp)
                )
            }
            ReedIcon(
                imageVector = if (isExpanded) ReedIcons.ChevronUp else ReedIcons.ChevronDown,
                contentDescription = null,
                tint = palette.muted,
                modifier = Modifier.size(18.dp)
            )
        }

        if (isExpanded) {
            ReedDivider(color = palette.border, thickness = 1.dp)
            if (!question.promptKo.isNullOrBlank()) {
                ReedText(
                    text = question.promptKo,
                    style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.ink
                )
            }
            question.options.getOrNull(question.correctIndex)?.let { correctText ->
                ReedText(
                    text = "$correctBadge $correctText",
                    style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.correct
                )
            }
            if (userAnswerIndex != null && userAnswerIndex != question.correctIndex) {
                question.options.getOrNull(userAnswerIndex)?.let { wrongText ->
                    ReedText(
                        text = "$userBadge $wrongText",
                        style = ReedTheme.typography.bodySmall,
                        color = palette.incorrect
                    )
                }
            }
            if (explanation.isNotBlank()) {
                ReedText(
                    text = explanation,
                    style = ReedTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    color = palette.inkSecondary
                )
            }
        }
    }
}
