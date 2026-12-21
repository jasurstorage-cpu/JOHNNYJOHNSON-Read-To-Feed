package com.example.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import com.example.ui.theme.ReedIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.Question
import com.example.domain.model.Vocabulary
import androidx.compose.ui.text.buildAnnotatedString
import com.example.ui.common.QuestionOptionsReviewList
import com.example.ui.common.QuestionSentenceSelectionBar
import com.example.ui.common.SavedForReviewToast
import com.example.ui.common.annotateSavedWords
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.common.questionTypeLabelRes
import com.example.ui.common.rememberStudySessionTracker
import com.example.ui.common.trackStudyInteractions
import com.example.ui.theme.FestivePineSprigCorner
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedLinearProgressIndicator
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.isNewYearDecorEnabled

private object FinalReviewColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val Surface: Color @Composable get() = ReedTheme.colors.surface
    val Accent: Color @Composable get() = ReedTheme.colors.accentDark
    val OnAccent: Color @Composable get() = ReedTheme.colors.onAccentDark
    val SecondaryText: Color @Composable get() = ReedTheme.colors.textSecondary
    val CardBorder: Color @Composable get() = ReedTheme.colors.cardBorder
}

@Composable
fun FinalExplanationScreen(
    viewModel: SessionReviewViewModel,
    onDoneClick: () -> Unit,
    onFlushStudySeconds: (Long) -> Unit = {},
    earnedCookies: Int? = null,
    blockedByAntiClicker: Boolean = false,
    onFlushReviewWithInteraction: ((Long, Boolean) -> Unit)? = null,
    onPerfectScoreReviewReady: ((Int, Int) -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isVocabSheetOpen by remember { mutableStateOf(false) }
    var expandedQuestionIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectionSentence by remember { mutableStateOf<String?>(null) }
    var savedToastSeq by remember { mutableIntStateOf(0) }
    var savedToastAlreadyExists by remember { mutableStateOf(false) }
    var showSavedToast by remember { mutableStateOf(false) }
    LaunchedEffect(savedToastSeq) {
        if (savedToastSeq > 0) {
            kotlinx.coroutines.delay(2_000L)
            showSavedToast = false
        }
    }
    val savedWordSet = remember(uiState.sessionVocabulary) {
        uiState.sessionVocabulary.map { it.word.trim() }.filter { it.isNotEmpty() }.toSet()
    }
    val hasExplanations = remember(uiState.questions) {
        uiState.questions.any { it.explanation.isNotBlank() }
    }
    var activeReviewTicks by remember(viewModel.readingId) { mutableIntStateOf(0) }
    var trackerRef by remember { mutableStateOf<com.example.ui.common.StudySessionTracker?>(null) }
    val studyTracker = rememberStudySessionTracker(
        sessionKey = viewModel.readingId,
        isPaused = uiState.isInitialLoading,
        onActiveTick = {
            if (hasExplanations) {
                activeReviewTicks += 1
            }
        },
        onFlushSeconds = { seconds ->
            val engaged = trackerRef?.hasEngagedInteraction() ?: false
            if (onFlushReviewWithInteraction != null) {
                onFlushReviewWithInteraction(seconds, engaged)
            } else {
                onFlushStudySeconds(seconds)
            }
        }
    )
    SideEffect {
        trackerRef = studyTracker
    }
    LaunchedEffect(studyTracker, activeReviewTicks, hasExplanations) {
        if (hasExplanations && activeReviewTicks > 0 && activeReviewTicks % 10 == 0) {
            studyTracker.flush()
        }
    }
    LaunchedEffect(hasExplanations, uiState.correctCount, uiState.questions.size) {
        if (hasExplanations && uiState.questions.isNotEmpty() &&
            uiState.correctCount == uiState.questions.size
        ) {
            onPerfectScoreReviewReady?.invoke(uiState.correctCount, uiState.questions.size)
        }
    }

    BackHandler {
        studyTracker.onUserInteraction()
        when {
            selectionSentence != null -> selectionSentence = null
            isVocabSheetOpen -> isVocabSheetOpen = false
            else -> {
                studyTracker.flush()
                onDoneClick()
            }
        }
    }

    if (uiState.isInitialLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FinalReviewColors.Background)
                .trackStudyInteractions(studyTracker)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            ReedCircularProgressIndicator(
                color = FinalReviewColors.Accent,
                strokeWidth = 2.dp
            )
        }
    } else {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(FinalReviewColors.Background)
                .trackStudyInteractions(studyTracker)
        ) {
            val reducedMotion = LocalReducedMotion.current
            val density = LocalDensity.current
            val halfScreenHeight = maxHeight * 0.5f
            val sheetHeightPx = with(density) { halfScreenHeight.toPx() }

            val sheetProgress = if (reducedMotion) {
                if (isVocabSheetOpen) 1f else 0f
            } else {
                val animated by animateFloatAsState(
                    targetValue = if (isVocabSheetOpen) 1f else 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "vocab_sheet_progress"
                )
                animated
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                FestiveTopGarland(subtle = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReedIconButton(
                        onClick = {
                            studyTracker.onUserInteraction()
                            studyTracker.flush()
                            onDoneClick()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("final_review_back_btn")
                    ) {
                        ReedIcon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.review_back_to_home),
                            tint = FinalReviewColors.Accent
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 4.dp,
                        bottom = 104.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "session_review_header", contentType = "header") {
                        ReedText(
                            text = stringResource(R.string.review_session_title),
                            style = ReedTheme.typography.headlineLarge.copy(
                                letterSpacing = (-0.6).sp
                            ),
                            color = FinalReviewColors.Accent
                        )
                        if (uiState.readingTitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            ReedText(
                                text = uiState.readingTitle,
                                style = ReedTheme.typography.bodyMedium,
                                color = FinalReviewColors.SecondaryText
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        SessionSummaryCard(
                            correctCount = uiState.correctCount,
                            totalCount = uiState.questions.size,
                            earnedCookies = earnedCookies?.takeIf { it > 0 }
                        )

                        if (blockedByAntiClicker) {
                            Spacer(modifier = Modifier.height(10.dp))
                            ReedSurface(
                                shape = RoundedCornerShape(12.dp),
                                color = FinalReviewColors.Surface,
                                border = BorderStroke(1.dp, FinalReviewColors.CardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("review_anti_clicker_hint")
                            ) {
                                ReedText(
                                    text = stringResource(R.string.review_anti_clicker_hint),
                                    style = ReedTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = FinalReviewColors.SecondaryText,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }

                        if (uiState.isAnalyzingSession) {
                            Spacer(modifier = Modifier.height(12.dp))
                            ReedLinearProgressIndicator(
                                color = if (isNewYearDecorEnabled()) festiveGoldColor() else FinalReviewColors.Accent,
                                trackColor = FinalReviewColors.CardBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .testTag("session_analysis_progress")
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            ReedText(
                                text = stringResource(R.string.review_analyzing_session),
                                style = ReedTheme.typography.bodySmall,
                                color = FinalReviewColors.SecondaryText
                            )
                        } else if (uiState.canRetryAnalysis) {
                            Spacer(modifier = Modifier.height(12.dp))
                            ReedSurface(
                                shape = RoundedCornerShape(12.dp),
                                color = FinalReviewColors.Surface,
                                border = BorderStroke(1.dp, FinalReviewColors.CardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("retry_session_analysis_card")
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    ReedText(
                                        text = stringResource(R.string.review_offline_analysis_hint),
                                        style = ReedTheme.typography.bodySmall,
                                        color = FinalReviewColors.SecondaryText
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ReedButton(
                                        onClick = {
                                            studyTracker.onUserInteraction()
                                            viewModel.retrySessionAnalysis()
                                        },
                                        shape = CircleShape,
                                        containerColor = Color.Transparent,
                                        border = BorderStroke(1.dp, FinalReviewColors.Accent),
                                        modifier = Modifier.testTag("retry_session_analysis_btn")
                                    ) {
                                        ReedText(
                                            text = stringResource(R.string.review_retry_analysis_cta),
                                            style = ReedTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = FinalReviewColors.Accent
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    itemsIndexed(
                        items = uiState.questions,
                        key = { _, q -> "q_${q.id}" },
                        contentType = { _, _ -> "question_card" }
                    ) { index, question ->
                        val selectedOptionIndex = uiState.selectedAnswers[question.id]
                        val isCorrect = selectedOptionIndex == question.correctAnswer
                        val isExpanded = expandedQuestionIds.contains(question.id)

                        ExpandableQuestionCard(
                            questionNumber = index + 1,
                            question = question,
                            selectedOptionIndex = selectedOptionIndex,
                            isCorrect = isCorrect,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                studyTracker.onEngagedInteraction()
                                expandedQuestionIds = if (isExpanded) {
                                    expandedQuestionIds - question.id
                                } else {
                                    expandedQuestionIds + question.id
                                }
                            },
                            savedWords = savedWordSet,
                            onLongPressSentence = { sentence ->
                                studyTracker.onUserInteraction()
                                selectionSentence = sentence
                            }
                        )
                    }
                }
            }

            // Circular Vocabulary FAB (Bottom-Right)
            if (!isVocabSheetOpen) {
                ReedSurface(
                    onClick = {
                        studyTracker.onUserInteraction()
                        isVocabSheetOpen = true
                    },
                    shape = CircleShape,
                    color = FinalReviewColors.Accent,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 24.dp, bottom = 24.dp)
                        .size(60.dp)
                        .testTag("vocab_sheet_fab")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.MenuBook,
                            contentDescription = stringResource(R.string.review_open_vocab_desc),
                            tint = FinalReviewColors.OnAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Scrim for dismissing the half-screen Vocabulary Bottom Sheet
            if (sheetProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ReedTheme.colors.scrim.copy(alpha = 0.22f * sheetProgress))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { isVocabSheetOpen = false }
                )
            }

            // Half-Screen Vocabulary Bottom Sheet (50% screen height)
            if (sheetProgress > 0.001f) {
                val vocabListState = androidx.compose.foundation.lazy.rememberLazyListState()
                ReedSurface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = FinalReviewColors.Surface,
                    border = BorderStroke(1.dp, FinalReviewColors.CardBorder),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(halfScreenHeight)
                        .graphicsLayer {
                            translationY = (1f - sheetProgress) * sheetHeightPx
                        }
                        .pointerInput(vocabListState) {
                            detectVerticalDragGestures { _, dragAmount ->
                                val isAtTop = vocabListState.firstVisibleItemIndex == 0 &&
                                    vocabListState.firstVisibleItemScrollOffset == 0
                                if (isAtTop && dragAmount > 18f) {
                                    isVocabSheetOpen = false
                                }
                            }
                        }
                        .testTag("session_vocab_bottom_sheet")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(4.dp)
                                .background(
                                    color = FinalReviewColors.CardBorder,
                                    shape = CircleShape
                                )
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReedText(
                                text = stringResource(
                                    R.string.review_vocab_sheet_title,
                                    uiState.sessionVocabulary.size
                                ),
                                style = ReedTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = FinalReviewColors.Accent
                            )

                            ReedIconButton(
                                onClick = { isVocabSheetOpen = false },
                                modifier = Modifier.size(48.dp)
                            ) {
                                ReedIcon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.review_close_vocab_desc),
                                    tint = FinalReviewColors.Accent
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        ReedDivider(color = FinalReviewColors.CardBorder)
                        if (uiState.isEnrichingVocabulary) {
                            Spacer(modifier = Modifier.height(8.dp))
                            ReedLinearProgressIndicator(
                                color = if (isNewYearDecorEnabled()) festiveGoldColor() else FinalReviewColors.Accent,
                                trackColor = FinalReviewColors.CardBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        if (uiState.sessionVocabulary.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                ReedText(
                                    text = stringResource(R.string.review_vocab_empty),
                                    style = ReedTheme.typography.bodyMedium,
                                    color = FinalReviewColors.SecondaryText
                                )
                            }
                        } else {
                            LazyColumn(
                                state = vocabListState,
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = uiState.sessionVocabulary,
                                    key = { "sheet_vocab_${it.id}" },
                                    contentType = { "session_vocab_card" }
                                ) { vocab ->
                                    SessionVocabularyCard(vocab = vocab)
                                }
                            }
                        }
                    }
                }
            }

            if (showSavedToast) {
                SavedForReviewToast(
                    alreadySaved = savedToastAlreadyExists,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 64.dp),
                    testTag = "review_saved_for_review_toast"
                )
            }
        }

        selectionSentence?.let { activeSentence ->
            QuestionSentenceSelectionBar(
                sentence = activeSentence,
                savedWords = savedWordSet,
                onSave = { selectedSpan, contextSentence ->
                    studyTracker.onUserInteraction()
                    val alreadySaved = savedWordSet.contains(selectedSpan.trim())
                    viewModel.saveWordFromQuestion(selectedSpan, contextSentence)
                    savedToastAlreadyExists = alreadySaved
                    showSavedToast = true
                    savedToastSeq += 1
                },
                onDismiss = { selectionSentence = null }
            )
        }
    }
}

@Composable
private fun SessionSummaryCard(
    correctCount: Int,
    totalCount: Int,
    earnedCookies: Int?
) {
    ReedSurface(
        shape = RoundedCornerShape(12.dp),
        color = FinalReviewColors.Surface,
        border = BorderStroke(1.dp, FinalReviewColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_summary_card")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            FestivePineSprigCorner(
                subtle = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 26.dp, y = (-18).dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 54.dp, top = 16.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    ReedText(
                        text = stringResource(R.string.review_summary_score_label),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp
                        ),
                        color = FinalReviewColors.SecondaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = stringResource(R.string.review_summary_ratio, correctCount, totalCount),
                        style = ReedTheme.typography.headlineMedium,
                        color = FinalReviewColors.Accent,
                        modifier = Modifier.testTag("review_summary_score")
                    )
                }

                if (earnedCookies != null && earnedCookies > 0) {
                    ReedSurface(
                        shape = CircleShape,
                        color = FinalReviewColors.Accent,
                        modifier = Modifier.testTag("review_summary_cookies")
                    ) {
                        ReedText(
                            text = pluralStringResource(
                                R.plurals.review_cookies_earned,
                                earnedCookies,
                                earnedCookies
                            ),
                            style = ReedTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = FinalReviewColors.OnAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpandableQuestionCard(
    questionNumber: Int,
    question: Question,
    selectedOptionIndex: Int?,
    isCorrect: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    savedWords: Set<String> = emptySet(),
    onLongPressSentence: (String) -> Unit = {}
) {
    val categoryLabel = stringResource(questionTypeLabelRes(question.type))
    val haptic = LocalHapticFeedback.current
    val highlightBg = FinalReviewColors.Accent.copy(alpha = 0.14f)

    ReedSurface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(12.dp),
        color = FinalReviewColors.Surface,
        border = BorderStroke(1.dp, FinalReviewColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_expandable_card_$questionNumber")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // 1. Question number + localized TOPIK category + Correct/Incorrect badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.common_question_number, questionNumber),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = FinalReviewColors.Accent
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = categoryLabel,
                        style = ReedTheme.typography.labelSmall,
                        color = FinalReviewColors.SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ReedSurface(
                    shape = CircleShape,
                    color = if (isCorrect) FinalReviewColors.Accent else FinalReviewColors.Background,
                    border = if (isCorrect) null else BorderStroke(1.dp, FinalReviewColors.CardBorder)
                ) {
                    ReedText(
                        text = if (isCorrect) {
                            stringResource(R.string.common_correct_badge)
                        } else {
                            stringResource(R.string.common_incorrect_badge)
                        },
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        ),
                        color = if (isCorrect) FinalReviewColors.OnAccent else FinalReviewColors.SecondaryText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Korean question text (long-press to select any exact word/phrase)
            val cleanQuestionText = remember(question.text) {
                parseEditorialMarkup(question.text)
            }
            val formattedQuestionText = remember(cleanQuestionText, savedWords, highlightBg) {
                annotateSavedWords(
                    parsed = cleanQuestionText,
                    savedWords = savedWords,
                    highlightBg = highlightBg
                )
            }
            ReedText(
                text = formattedQuestionText,
                style = ReedTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    lineHeight = 22.sp
                ),
                color = FinalReviewColors.Accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleExpand,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressSentence(cleanQuestionText.text)
                        }
                    )
                    .testTag("review_q_stem_$questionNumber")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 3. All 4 answer options (always visible; long-press to select any exact word/phrase)
            QuestionOptionsReviewList(
                options = question.options,
                correctAnswer = question.correctAnswer,
                selectedOptionIndex = selectedOptionIndex,
                testTagPrefix = "review_q_${questionNumber}_option",
                savedWords = savedWords,
                onOptionClick = onToggleExpand,
                onOptionLongClick = { sentence ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPressSentence(sentence)
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 4. Compact expand/collapse hint
            ReedText(
                text = if (isExpanded) {
                    stringResource(R.string.review_hide_explanation)
                } else {
                    stringResource(R.string.review_tap_for_explanation)
                },
                style = ReedTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = FinalReviewColors.SecondaryText,
                modifier = Modifier.testTag("review_expand_hint_$questionNumber")
            )

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ReedDivider(color = FinalReviewColors.CardBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    // 5. Agent 2 explanation + evidence quote
                    ReedText(
                        text = stringResource(R.string.common_explanation_header),
                        style = ReedTheme.typography.labelSmall.copy(
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = FinalReviewColors.SecondaryText
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    val explanationPending = stringResource(R.string.review_explanation_pending)
                    val formattedExplanation = remember(question.explanation, explanationPending) {
                        parseEditorialMarkup(question.explanation.ifBlank { explanationPending })
                    }
                    ReedText(
                        text = formattedExplanation,
                        style = ReedTheme.typography.bodyMedium.copy(
                            lineHeight = 22.sp
                        ),
                        color = if (question.explanation.isNotBlank()) {
                            FinalReviewColors.Accent
                        } else {
                            FinalReviewColors.SecondaryText
                        }
                    )

                    if (question.evidence.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val formattedEvidence = remember(question.evidence) {
                            buildAnnotatedString {
                                append("“")
                                append(parseEditorialMarkup(question.evidence))
                                append("”")
                            }
                        }
                        ReedText(
                            text = formattedEvidence,
                            style = ReedTheme.typography.bodySmall.copy(
                                lineHeight = 19.sp
                            ),
                            color = FinalReviewColors.SecondaryText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionVocabularyCard(vocab: Vocabulary) {
    ReedSurface(
        shape = RoundedCornerShape(12.dp),
        color = FinalReviewColors.Background,
        border = BorderStroke(1.dp, FinalReviewColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = vocab.word,
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = FinalReviewColors.Accent
                )
                if (vocab.transcription.isNotBlank()) {
                    ReedText(
                        text = vocab.transcription,
                        style = ReedTheme.typography.labelMedium,
                        color = FinalReviewColors.SecondaryText
                    )
                }
            }
            if (vocab.translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyMedium,
                    color = FinalReviewColors.Accent
                )
            }
        }
    }
}
