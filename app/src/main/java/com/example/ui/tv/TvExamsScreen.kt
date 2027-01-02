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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.local.AppLanguage
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamReadingLevelBand
import com.example.ui.exam.ExamPassageCard
import com.example.ui.exam.ExamResultsFilter
import com.example.ui.exam.ExamResultsUiState
import com.example.ui.exam.ExamResultsViewModel
import com.example.ui.exam.ExamSessionUiState
import com.example.ui.exam.ExamSessionViewModel
import com.example.ui.exam.examCircledNumber
import com.example.ui.exam.examLevelBandLabelRes
import com.example.ui.exam.examSubtypeLabelRes
import com.example.ui.exam.formatExamDuration
import com.example.ui.exam.formatExamTimer
import com.example.ui.exam.rememberExamPalette
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Side-by-side 10-foot Android TV TOPIK II Exam Session screen.
 * Reuses ExamSessionViewModel and ExamPassageCard (notices, charts, insert boxes, order sentences).
 */
@Composable
fun TvExamSessionScreen(
    viewModel: ExamSessionViewModel,
    onExitToHome: () -> Unit,
    onExamSubmitted: (ExamAttempt) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val autoExpired by viewModel.autoExpiredEvent.collectAsStateWithLifecycle()
    val examPalette = rememberExamPalette()
    val tvPalette = rememberTvPalette()
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors
    val appLanguage = LocalAppLanguage.current

    var showSubmitConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(autoExpired) {
        if (autoExpired) {
            viewModel.consumeAutoExpiredEvent()
            viewModel.submitExam(onExamSubmitted)
        }
    }

    val active = uiState as? ExamSessionUiState.Active
    BackHandler {
        if (active == null) {
            onExitToHome()
        } else if (active.showOmrSheet) {
            viewModel.setShowOmrSheet(false)
        } else {
            viewModel.setShowExitDialog(!active.showExitDialog)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(examPalette.bg)
            .testTag("tv_exam_session_screen")
    ) {
        when (val state = uiState) {
            ExamSessionUiState.Loading -> {
                TvTopBar(title = stringResource(R.string.tv_nav_exams), onBackClick = onExitToHome)
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ReedCircularProgressIndicator(color = examPalette.gold, strokeWidth = 3.dp)
                }
            }

            ExamSessionUiState.Error -> {
                TvTopBar(title = stringResource(R.string.tv_nav_exams), onBackClick = onExitToHome)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(metrics.safeHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    TvEmptyPanel(
                        title = stringResource(R.string.exam_load_error),
                        message = "",
                        actionLabel = stringResource(R.string.common_back),
                        onAction = onExitToHome
                    )
                }
            }

            is ExamSessionUiState.Active -> {
                val question = state.currentQuestion
                val passage = question?.let { state.exam.passageById(it.passageId) }
                val group = question?.let { state.exam.groupById(it.groupId) }
                val option0Focus = remember { FocusRequester() }
                val passageScroll = rememberScrollState()

                LaunchedEffect(state.currentIndex) {
                    passageScroll.scrollTo(0)
                    runCatching { option0Focus.requestFocus() }
                }

                val timerText = if (state.mode == ExamMode.TIMED_EXAM) {
                    formatExamTimer(state.remainingSeconds)
                } else {
                    formatExamDuration(state.elapsedSeconds)
                }
                val isFlagged = question != null && question.number in state.flaggedQuestions

                TvTopBar(
                    title = state.exam.titleKo,
                    subtitle = "Q${state.currentIndex + 1}/${state.exam.questions.size} · ${state.answers.size} answered · $timerText",
                    onBackClick = { viewModel.setShowExitDialog(true) },
                    trailing = {
                        if (question != null) {
                            TvChip(
                                label = if (isFlagged) stringResource(R.string.tv_flagged) else stringResource(R.string.tv_flag),
                                selected = isFlagged,
                                onClick = { viewModel.toggleFlag(question.number) }
                            )
                        }
                        TvActionButton(
                            label = stringResource(R.string.tv_omr_grid),
                            isPrimary = false,
                            height = 42.dp,
                            onClick = { viewModel.setShowOmrSheet(true) },
                            modifier = Modifier.testTag("tv_exam_omr_btn")
                        )
                        TvActionButton(
                            label = stringResource(R.string.tv_submit_exam),
                            isPrimary = true,
                            height = 42.dp,
                            enabled = !state.isSubmitting,
                            onClick = { showSubmitConfirm = true },
                            modifier = Modifier.testTag("tv_exam_submit_btn")
                        )
                    }
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = metrics.safeHorizontal, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Left: Official exam passage card inside D-pad scrollable pane
                    TvScrollablePane(
                        scrollState = passageScroll,
                        hintLabel = stringResource(R.string.tv_hint_scroll),
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight()
                            .testTag("tv_exam_passage_pane")
                    ) {
                        if (group != null && group.instructionKo.isNotBlank()) {
                            ReedText(
                                text = "${group.rangeLabel}  ${group.instructionKo}",
                                style = ReedTheme.typography.titleSmall.copy(fontSize = 15.sp),
                                color = examPalette.gold
                            )
                        }
                        if (passage != null && question != null) {
                            ExamPassageCard(
                                passage = passage,
                                activeQuestion = question,
                                selectedOptionIndex = state.answers[question.number],
                                palette = examPalette,
                                onInsertMarkerClick = { idx ->
                                    viewModel.selectAnswer(question.number, idx)
                                }
                            )
                        }
                    }

                    // Right: Question prompt, 4 large D-pad options & navigation
                    Column(
                        modifier = Modifier
                            .weight(0.45f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (question != null) {
                            ReedText(
                                text = "${question.number}.  ${question.promptKo.orEmpty()}",
                                style = ReedTheme.typography.titleMedium.copy(
                                    fontSize = 20.sp,
                                    lineHeight = 30.sp
                                ),
                                color = examPalette.ink
                            )

                            val selectedOpt = state.answers[question.number]
                            val showInstantFeedback = state.mode == ExamMode.FREE_REVIEW && selectedOpt != null

                            question.options.forEachIndexed { idx, opt ->
                                val isSelected = selectedOpt == idx
                                val isCorrectOpt = idx == question.correctIndex
                                val bg = when {
                                    showInstantFeedback && isCorrectOpt -> tvPalette.correctBg
                                    showInstantFeedback && isSelected && !isCorrectOpt -> tvPalette.wrongBg
                                    isSelected -> tvPalette.focusSurface
                                    else -> tvPalette.panelSurface
                                }
                                TvFocusableCard(
                                    onClick = { viewModel.selectAnswer(question.number, idx) },
                                    selected = isSelected,
                                    shape = RoundedCornerShape(12.dp),
                                    containerColor = bg,
                                    selectedContainerColor = bg,
                                    focusRequester = if (idx == 0) option0Focus else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tv_exam_option_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        ReedText(
                                            text = examCircledNumber(idx),
                                            style = ReedTheme.typography.titleMedium.copy(
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isSelected) examPalette.gold else colors.textSecondary
                                        )
                                        TvKoreanText(
                                            text = opt,
                                            fontSize = 18.sp,
                                            color = examPalette.ink,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            if (showInstantFeedback) {
                                val expl = if (appLanguage == AppLanguage.RUSSIAN) {
                                    question.explanationRu.ifBlank { question.explanationEn }
                                } else {
                                    question.explanationEn.ifBlank { question.explanationRu }
                                }
                                if (expl.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(tvPalette.panelElevated, RoundedCornerShape(10.dp))
                                            .padding(14.dp)
                                    ) {
                                        ReedText(
                                            text = expl,
                                            style = ReedTheme.typography.bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                            color = examPalette.ink
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TvActionButton(
                                    label = stringResource(R.string.tv_prev),
                                    isPrimary = false,
                                    enabled = state.currentIndex > 0,
                                    onClick = viewModel::goPrevious,
                                    modifier = Modifier.weight(1f)
                                )
                                TvActionButton(
                                    label = stringResource(R.string.tv_next),
                                    isPrimary = true,
                                    enabled = state.currentIndex < state.exam.questions.lastIndex,
                                    onClick = viewModel::goNext,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (state.showOmrSheet) {
                    TvDialogFrame(
                        title = stringResource(R.string.exam_omr_title),
                        subtitle = stringResource(
                            R.string.exam_omr_progress,
                            state.answers.size,
                            state.exam.questions.size
                        ),
                        maxWidth = 780.dp,
                        onDismiss = { viewModel.setShowOmrSheet(false) }
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(10),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                        ) {
                            itemsIndexed(state.exam.questions, key = { _, q -> q.number }) { idx, q ->
                                val answered = state.answers.containsKey(q.number)
                                val flagged = q.number in state.flaggedQuestions
                                TvFocusableCard(
                                    onClick = {
                                        viewModel.goToIndex(idx)
                                        viewModel.setShowOmrSheet(false)
                                    },
                                    selected = idx == state.currentIndex,
                                    shape = RoundedCornerShape(8.dp),
                                    containerColor = when {
                                        flagged -> tvPalette.wrongBg
                                        answered -> tvPalette.correctBg
                                        else -> tvPalette.panelElevated
                                    },
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.height(42.dp)
                                ) {
                                    ReedText(
                                        text = q.number.toString(),
                                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TvActionButton(
                                label = stringResource(R.string.common_close),
                                isPrimary = false,
                                onClick = { viewModel.setShowOmrSheet(false) }
                            )
                        }
                    }
                }

                if (state.showExitDialog) {
                    TvDialogFrame(
                        title = stringResource(R.string.exam_exit_title),
                        subtitle = stringResource(R.string.tv_exit_exam_confirm),
                        onDismiss = { viewModel.setShowExitDialog(false) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TvActionButton(
                                label = stringResource(R.string.exam_exit_stay),
                                isPrimary = false,
                                onClick = { viewModel.setShowExitDialog(false) },
                                modifier = Modifier.weight(1f)
                            )
                            TvActionButton(
                                label = stringResource(R.string.exam_exit_save_leave),
                                isPrimary = true,
                                onClick = { viewModel.saveDraftAndExit(onExitToHome) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (showSubmitConfirm) {
                    TvDialogFrame(
                        title = stringResource(R.string.tv_submit_exam),
                        subtitle = stringResource(R.string.tv_submit_exam_confirm),
                        onDismiss = { showSubmitConfirm = false }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TvActionButton(
                                label = stringResource(R.string.common_cancel),
                                isPrimary = false,
                                onClick = { showSubmitConfirm = false },
                                modifier = Modifier.weight(1f)
                            )
                            TvActionButton(
                                label = stringResource(R.string.tv_submit_exam),
                                isPrimary = true,
                                onClick = {
                                    showSubmitConfirm = false
                                    viewModel.submitExam(onExamSubmitted)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Split 10-foot Android TV TOPIK II Exam Results screen reusing ExamResultsViewModel.
 */
@Composable
fun TvExamResultsScreen(
    viewModel: ExamResultsViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tvPalette = rememberTvPalette()
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors
    val appLanguage = LocalAppLanguage.current

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_exam_results_screen")
    ) {
        when (val state = uiState) {
            ExamResultsUiState.Loading -> {
                TvTopBar(title = stringResource(R.string.exam_results_title), onBackClick = onBackClick)
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ReedCircularProgressIndicator(color = tvPalette.gold, strokeWidth = 3.dp)
                }
            }

            ExamResultsUiState.Error -> {
                TvTopBar(title = stringResource(R.string.exam_results_title), onBackClick = onBackClick)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(metrics.safeHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    TvEmptyPanel(
                        title = stringResource(R.string.exam_results_missing),
                        message = "",
                        actionLabel = stringResource(R.string.common_back),
                        onAction = onBackClick
                    )
                }
            }

            is ExamResultsUiState.Success -> {
                val band = ExamReadingLevelBand.fromReadingScore(
                    score = state.attempt.score,
                    totalPoints = state.attempt.totalPoints
                )
                val wrongCount = state.exam.questions.count { q ->
                    state.attempt.answers[q.number] != q.correctIndex
                }
                val flaggedCount = state.attempt.flaggedQuestions.size
                val filteredQuestions = remember(state.exam.questions, state.attempt, state.filter) {
                    when (state.filter) {
                        ExamResultsFilter.ALL -> state.exam.questions
                        ExamResultsFilter.WRONG -> state.exam.questions.filter { q ->
                            state.attempt.answers[q.number] != q.correctIndex
                        }
                        ExamResultsFilter.FLAGGED -> state.exam.questions.filter { q ->
                            q.number in state.attempt.flaggedQuestions
                        }
                    }
                }

                TvTopBar(
                    title = state.exam.titleKo,
                    subtitle = stringResource(R.string.exam_results_elapsed, formatExamDuration(state.attempt.elapsedSeconds)),
                    onBackClick = onBackClick
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    // Left Summary Column
                    Column(
                        modifier = Modifier
                            .weight(0.32f)
                            .fillMaxHeight()
                            .background(tvPalette.panelSurface, RoundedCornerShape(metrics.cardRadius))
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(metrics.cardRadius))
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ReedText(
                            text = "${state.attempt.score}/${state.attempt.totalPoints}",
                            style = ReedTheme.typography.headlineLarge.copy(
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = tvPalette.gold
                        )
                        ReedText(
                            text = stringResource(
                                R.string.exam_results_level_estimate,
                                stringResource(examLevelBandLabelRes(band))
                            ),
                            style = ReedTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        ReedText(
                            text = stringResource(
                                R.string.exam_results_correct_ratio,
                                state.attempt.correctCount,
                                state.attempt.questionCount
                            ),
                            style = ReedTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        TvChip(
                            label = stringResource(R.string.exam_filter_all, state.exam.questions.size),
                            selected = state.filter == ExamResultsFilter.ALL,
                            onClick = { viewModel.setFilter(ExamResultsFilter.ALL) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        TvChip(
                            label = stringResource(R.string.exam_filter_wrong, wrongCount),
                            selected = state.filter == ExamResultsFilter.WRONG,
                            onClick = { viewModel.setFilter(ExamResultsFilter.WRONG) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        TvChip(
                            label = stringResource(R.string.exam_filter_flagged, flaggedCount),
                            selected = state.filter == ExamResultsFilter.FLAGGED,
                            onClick = { viewModel.setFilter(ExamResultsFilter.FLAGGED) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TvActionButton(
                            label = stringResource(R.string.common_back),
                            onClick = onBackClick,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Right Question Breakdown
                    LazyColumn(
                        modifier = Modifier
                            .weight(0.68f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredQuestions, key = { it.number }) { q ->
                            val picked = state.attempt.answers[q.number]
                            val isCorrect = picked == q.correctIndex
                            val isExpanded = q.number in state.expandedQuestionNumbers
                            val expl = if (appLanguage == AppLanguage.RUSSIAN) {
                                q.explanationRu.ifBlank { q.explanationEn }
                            } else {
                                q.explanationEn.ifBlank { q.explanationRu }
                            }
                            TvFocusableCard(
                                onClick = { viewModel.toggleExpanded(q.number) },
                                shape = RoundedCornerShape(12.dp),
                                containerColor = if (isCorrect) tvPalette.correctBg else tvPalette.wrongBg,
                                focusedContainerColor = if (isCorrect) tvPalette.correctBg else tvPalette.wrongBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        ReedText(
                                            text = "Q${q.number} · ${stringResource(examSubtypeLabelRes(q.subtype))}",
                                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (isCorrect) tvPalette.correct else tvPalette.wrong
                                        )
                                        ReedText(
                                            text = stringResource(
                                                R.string.exam_results_answer_pair,
                                                picked?.let { examCircledNumber(it) } ?: "—",
                                                examCircledNumber(q.correctIndex)
                                            ),
                                            style = ReedTheme.typography.labelMedium,
                                            color = colors.textPrimary
                                        )
                                    }
                                    if (!q.promptKo.isNullOrBlank()) {
                                        TvKoreanText(text = q.promptKo.orEmpty(), fontSize = 17.sp)
                                    }
                                    if (isExpanded && expl.isNotBlank()) {
                                        ReedText(
                                            text = expl,
                                            style = ReedTheme.typography.bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                            color = colors.textPrimary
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
}
