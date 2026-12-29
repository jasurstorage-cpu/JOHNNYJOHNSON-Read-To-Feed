package com.example.ui.exam

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamOptionsLayout
import com.example.domain.model.ExamQuestion
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget

@Composable
fun ExamSessionScreen(
    viewModel: ExamSessionViewModel,
    onExitToHome: () -> Unit,
    onExamSubmitted: (ExamAttempt) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val autoExpired by viewModel.autoExpiredEvent.collectAsStateWithLifecycle()
    val palette = rememberExamPalette()
    val isRussian = LocalAppLanguage.current == AppLanguage.RUSSIAN

    LaunchedEffect(autoExpired) {
        if (autoExpired) {
            viewModel.consumeAutoExpiredEvent()
            viewModel.submitExam(onExamSubmitted)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.syncClock()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.saveDraftSilently()
    }

    BackHandler {
        val active = uiState as? ExamSessionUiState.Active
        when {
            active == null -> onExitToHome()
            active.showOmrSheet -> viewModel.setShowOmrSheet(false)
            active.showExitDialog -> viewModel.setShowExitDialog(false)
            else -> viewModel.setShowExitDialog(true)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        when (val state = uiState) {
            is ExamSessionUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ReedCircularProgressIndicator(color = palette.gold, strokeWidth = 2.dp)
                }
            }

            is ExamSessionUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    ReedText(
                        text = stringResource(R.string.exam_load_error),
                        style = ReedTheme.typography.bodyLarge,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ReedButton(
                        onClick = onExitToHome,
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

            is ExamSessionUiState.Active -> {
                ExamSessionContent(
                    state = state,
                    palette = palette,
                    isRussian = isRussian,
                    onBackClick = { viewModel.setShowExitDialog(true) },
                    onFlagToggle = { qNum -> viewModel.toggleFlag(qNum) },
                    onOpenOmr = { viewModel.setShowOmrSheet(true) },
                    onSelectAnswer = { qNum, idx -> viewModel.selectAnswer(qNum, idx) },
                    onDismissError = viewModel::clearPersistenceError,
                    onPrevious = viewModel::goPrevious,
                    onNextOrFinish = {
                        if (state.currentIndex >= state.exam.questions.lastIndex) {
                            viewModel.setShowOmrSheet(true)
                        } else {
                            viewModel.goNext()
                        }
                    }
                )

                AnimatedVisibility(
                    visible = state.showOmrSheet,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 12 },
                    exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 12 }
                ) {
                    ExamOmrSheetOverlay(
                        totalQuestions = state.exam.questions.size,
                        currentIndex = state.currentIndex,
                        answers = state.answers,
                        flaggedQuestions = state.flaggedQuestions,
                        palette = palette,
                        isSubmitting = state.isSubmitting,
                        onJumpToIndex = viewModel::goToIndex,
                        onFinishAndGrade = { viewModel.submitExam(onExamSubmitted) },
                        onDismiss = { viewModel.setShowOmrSheet(false) }
                    )
                }

                AnimatedVisibility(
                    visible = state.showExitDialog,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 20 },
                    exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 20 }
                ) {
                    ExamExitConfirmDialog(
                        palette = palette,
                        onSaveAndExit = {
                            viewModel.setShowExitDialog(false)
                            viewModel.saveDraftAndExit(onExitToHome)
                        },
                        onStay = { viewModel.setShowExitDialog(false) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamSessionContent(
    state: ExamSessionUiState.Active,
    palette: ExamPalette,
    isRussian: Boolean,
    onBackClick: () -> Unit,
    onFlagToggle: (Int) -> Unit,
    onOpenOmr: () -> Unit,
    onSelectAnswer: (Int, Int) -> Unit,
    onDismissError: () -> Unit,
    onPrevious: () -> Unit,
    onNextOrFinish: () -> Unit
) {
    val question = state.currentQuestion ?: return
    val group = remember(state.exam, question.groupId) {
        state.exam.groupById(question.groupId)
    }
    val passage = remember(state.exam, question.passageId) {
        state.exam.passageById(question.passageId)
    }
    val selectedOption = state.answers[question.number]
    val isFlagged = state.flaggedQuestions.contains(question.number)
    val isFreeReview = state.mode == ExamMode.FREE_REVIEW
    val isLowTime = state.mode == ExamMode.TIMED_EXAM && state.remainingSeconds < 600
    val shortTitle = remember(state.exam.titleKo) {
        state.exam.titleKo.replace("TOPIK II ", "")
    }
    val scrollState = rememberScrollState()
    LaunchedEffect(question.passageId) {
        scrollState.scrollTo(0)
    }
    val progressFraction = if (state.exam.questions.isEmpty()) 0f else {
        (state.currentIndex + 1).toFloat() / state.exam.questions.size.toFloat()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Top Header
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
                    .testTag("exam_session_back_btn")
            ) {
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = palette.ink
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.exam_eyebrow),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = palette.gold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ReedText(
                    text = shortTitle,
                    style = ReedTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Timer badge (outlined normally; gold-filled only when < 10:00)
            if (state.mode == ExamMode.TIMED_EXAM) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isLowTime) palette.gold else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (isLowTime) palette.gold else palette.borderStrong,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                        .testTag("exam_session_timer")
                ) {
                    ReedText(
                        text = formatExamTimer(state.remainingSeconds),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        ),
                        color = if (isLowTime) palette.onGold else palette.ink
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, palette.borderStrong, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("exam_session_review_badge")
                ) {
                    ReedText(
                        text = stringResource(R.string.exam_mode_badge_review),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = palette.gold
                    )
                }
            }

            ReedIconButton(
                onClick = { onFlagToggle(question.number) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("exam_flag_btn")
            ) {
                ReedIcon(
                    imageVector = if (isFlagged) ExamVectorIcons.BookmarkFilled else ReedIcons.BookmarkBorder,
                    contentDescription = stringResource(R.string.exam_flag_question),
                    tint = if (isFlagged) palette.gold else palette.inkSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }

            ReedIconButton(
                onClick = onOpenOmr,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("exam_omr_open_btn")
            ) {
                ReedIcon(
                    imageVector = ExamVectorIcons.OmrGrid,
                    contentDescription = stringResource(R.string.exam_omr_title),
                    tint = palette.inkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Thin 2.dp gold progress bar below header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(palette.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(palette.gold)
            )
        }

        state.persistenceError?.let { errorType ->
            val errRes = if (errorType == ExamPersistenceError.SUBMIT_FAILED) {
                R.string.exam_submit_error
            } else {
                R.string.exam_save_error
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.incorrectTint)
                    .border(1.dp, palette.incorrect.copy(alpha = 0.5f))
                    .clickable(onClick = onDismissError)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("exam_persistence_error_banner"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = stringResource(errRes),
                    style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.ink,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Scrollable reading & options area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Metadata chip row
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExamMetaChip(
                        text = "№ ${question.number}",
                        palette = palette,
                        highlighted = true
                    )
                    if (question.subtype.isNotBlank()) {
                        ExamMetaChip(
                            text = stringResource(examSubtypeLabelRes(question.subtype)),
                            palette = palette
                        )
                    }
                    if (question.level.isNotBlank()) {
                        ExamMetaChip(
                            text = question.level,
                            palette = palette
                        )
                    }
                    ExamMetaChip(
                        text = "${group?.pointsPerQuestion ?: 2}점",
                        palette = palette
                    )
                }

                // Subtle Korean group instruction
                val instruction = group?.instructionKo.orEmpty()
                if (instruction.isNotBlank()) {
                    ReedText(
                        text = instruction,
                        style = ReedTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)
                        ),
                        color = palette.muted
                    )
                }

                // Shared passage card keyed steadily on passageId for paired/triple passages
                if (passage != null) {
                    key(passage.passageId) {
                        ExamPassageCard(
                            passage = passage,
                            activeQuestion = question,
                            selectedOptionIndex = selectedOption,
                            palette = palette,
                            onInsertMarkerClick = { idx -> onSelectAnswer(question.number, idx) }
                        )
                    }
                }

                // Subtle 120ms crossfade for question prompt, options, and explanation
                AnimatedContent(
                    targetState = question,
                    transitionSpec = {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                    },
                    label = "exam_question_crossfade"
                ) { targetQuestion ->
                    val targetSelected = state.answers[targetQuestion.number]
                    val targetShowFeedback = isFreeReview && targetSelected != null
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!targetQuestion.promptKo.isNullOrBlank()) {
                            ReedText(
                                text = "${targetQuestion.number}. ${targetQuestion.promptKo}",
                                style = ReedTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)
                                ),
                                color = palette.ink,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }

                        ExamOptionsSection(
                            question = targetQuestion,
                            selectedIndex = targetSelected,
                            showFeedback = targetShowFeedback,
                            palette = palette,
                            onSelectOption = { idx -> onSelectAnswer(targetQuestion.number, idx) }
                        )

                        if (targetShowFeedback) {
                            val isCorrect = targetSelected == targetQuestion.correctIndex
                            val explanation = if (isRussian) {
                                targetQuestion.explanationRu.ifBlank { targetQuestion.explanationEn }
                            } else {
                                targetQuestion.explanationEn.ifBlank { targetQuestion.explanationRu }
                            }
                            ExamExplanationCard(
                                isCorrect = isCorrect,
                                correctBadge = examCircledNumber(targetQuestion.correctIndex),
                                explanation = explanation,
                                palette = palette
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }

        // Bottom elevated dock
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.cardElevated)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ReedDivider(color = palette.border, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val canGoPrev = state.currentIndex > 0
                    ReedSurface(
                        onClick = onPrevious,
                        enabled = canGoPrev,
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (canGoPrev) palette.borderStrong else palette.border.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("exam_prev_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 16.dp)
                        ) {
                            ReedIcon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = if (canGoPrev) palette.ink else palette.muted.copy(alpha = 0.45f),
                                modifier = Modifier.size(16.dp)
                            )
                            ReedText(
                                text = stringResource(R.string.exam_nav_prev),
                                style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (canGoPrev) palette.ink else palette.muted.copy(alpha = 0.45f),
                                maxLines = 1
                            )
                        }
                    }

                    // Centered OMR · X/50 pill
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(palette.card)
                            .border(1.dp, palette.border, CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenOmr)
                            .padding(horizontal = 12.dp)
                            .testTag("exam_dock_omr_pill")
                    ) {
                        ReedText(
                            text = "OMR · ${state.answers.size}/${state.exam.questions.size}",
                            style = ReedTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.inkSecondary,
                            maxLines = 1
                        )
                    }

                    val isLast = state.currentIndex >= state.exam.questions.lastIndex
                    ReedButton(
                        onClick = onNextOrFinish,
                        shape = CircleShape,
                        containerColor = palette.primaryButtonBg,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("exam_next_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                        ) {
                            ReedText(
                                text = if (isLast) {
                                    stringResource(R.string.exam_nav_finish)
                                } else {
                                    stringResource(R.string.exam_nav_next)
                                },
                                style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.primaryButtonFg,
                                maxLines = 1
                            )
                            if (!isLast) {
                                ReedIcon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = palette.primaryButtonFg,
                                    modifier = Modifier.size(16.dp)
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
private fun ExamMetaChip(
    text: String,
    palette: ExamPalette,
    highlighted: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (highlighted) palette.selectedTint else palette.card)
            .border(
                width = 1.dp,
                color = if (highlighted) palette.gold else palette.border,
                shape = RoundedCornerShape(4.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        ReedText(
            text = text,
            style = ReedTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = if (highlighted) palette.gold else palette.inkSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ExamOptionsSection(
    question: ExamQuestion,
    selectedIndex: Int?,
    showFeedback: Boolean,
    palette: ExamPalette,
    onSelectOption: (Int) -> Unit
) {
    when (question.parsedLayout) {
        ExamOptionsLayout.ROW_1X4 -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                question.options.forEachIndexed { idx, opt ->
                    ExamOptionCard(
                        index = idx,
                        text = opt,
                        isSelected = selectedIndex == idx,
                        isCorrect = idx == question.correctIndex,
                        showFeedback = showFeedback,
                        compact = true,
                        palette = palette,
                        onClick = { onSelectOption(idx) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        ExamOptionsLayout.GRID_2X2 -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                question.options.chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEachIndexed { colIdx, opt ->
                            val idx = rowIdx * 2 + colIdx
                            ExamOptionCard(
                                index = idx,
                                text = opt,
                                isSelected = selectedIndex == idx,
                                isCorrect = idx == question.correctIndex,
                                showFeedback = showFeedback,
                                compact = false,
                                palette = palette,
                                onClick = { onSelectOption(idx) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        ExamOptionsLayout.VERTICAL_LIST -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                question.options.forEachIndexed { idx, opt ->
                    ExamOptionCard(
                        index = idx,
                        text = opt,
                        isSelected = selectedIndex == idx,
                        isCorrect = idx == question.correctIndex,
                        showFeedback = showFeedback,
                        compact = false,
                        palette = palette,
                        onClick = { onSelectOption(idx) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamOptionCard(
    index: Int,
    text: String,
    isSelected: Boolean,
    isCorrect: Boolean,
    showFeedback: Boolean,
    compact: Boolean,
    palette: ExamPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        showFeedback && isCorrect -> palette.correctTint
        showFeedback && isSelected && !isCorrect -> palette.incorrectTint
        isSelected -> palette.selectedTint
        else -> palette.card
    }
    val borderColor = when {
        showFeedback && isCorrect -> palette.correct
        showFeedback && isSelected && !isCorrect -> palette.incorrect
        isSelected -> palette.gold
        else -> palette.border
    }
    val badgeBg = when {
        showFeedback && isCorrect -> palette.correct
        showFeedback && isSelected && !isCorrect -> palette.incorrect
        isSelected -> palette.gold
        else -> Color.Transparent
    }
    val badgeFg = when {
        (showFeedback && (isCorrect || isSelected)) || isSelected -> palette.onGold
        else -> palette.inkSecondary
    }
    val badgeBorder = when {
        showFeedback && isCorrect -> palette.correct
        showFeedback && isSelected && !isCorrect -> palette.incorrect
        isSelected -> palette.gold
        else -> palette.borderStrong
    }

    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        pressScale = 0.985f,
        modifier = modifier
            .reedMinTouchTarget()
            .testTag("exam_option_$index")
    ) {
        if (compact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(1.dp, badgeBorder, CircleShape)
                ) {
                    ReedText(
                        text = (index + 1).toString(),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = badgeFg
                    )
                }
                ReedText(
                    text = text,
                    style = ReedTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = palette.ink
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(1.dp, badgeBorder, CircleShape)
                ) {
                    ReedText(
                        text = (index + 1).toString(),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = badgeFg
                    )
                }
                ReedText(
                    text = text,
                    style = ReedTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)
                    ),
                    color = palette.ink,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ExamExplanationCard(
    isCorrect: Boolean,
    correctBadge: String,
    explanation: String,
    palette: ExamPalette
) {
    val accent = if (isCorrect) palette.correct else palette.incorrect
    val bg = if (isCorrect) palette.correctTint else palette.incorrectTint
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(14.dp)
            .testTag("exam_inline_explanation"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ReedText(
            text = if (isCorrect) {
                stringResource(R.string.exam_review_correct, correctBadge)
            } else {
                stringResource(R.string.exam_review_wrong, correctBadge)
            },
            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
        if (explanation.isNotBlank()) {
            ReedText(
                text = explanation,
                style = ReedTheme.typography.bodySmall.copy(
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp
                ),
                color = palette.ink
            )
        }
    }
}

@Composable
private fun ExamExitConfirmDialog(
    palette: ExamPalette,
    onSaveAndExit: () -> Unit,
    onStay: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onStay
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.bg)
                .border(1.dp, palette.borderStrong, RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(22.dp)
                .testTag("exam_exit_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ReedText(
                text = stringResource(R.string.exam_exit_title),
                style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.ink
            )
            ReedText(
                text = stringResource(R.string.exam_exit_message),
                style = ReedTheme.typography.bodyMedium,
                color = palette.inkSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedTextButton(
                    onClick = onStay,
                    modifier = Modifier.reedMinTouchTarget()
                ) {
                    ReedText(
                        text = stringResource(R.string.exam_exit_stay),
                        style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.inkSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                ReedButton(
                    onClick = onSaveAndExit,
                    shape = CircleShape,
                    containerColor = palette.primaryButtonBg,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("exam_exit_confirm_btn")
                ) {
                    ReedText(
                        text = stringResource(R.string.exam_exit_save_leave),
                        style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.primaryButtonFg
                    )
                }
            }
        }
    }
}
