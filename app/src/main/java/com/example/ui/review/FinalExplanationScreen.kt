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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.Question
import com.example.domain.model.Vocabulary
import com.example.ui.common.rememberStudySessionTracker
import com.example.ui.common.trackStudyInteractions
import com.example.ui.theme.LocalAppLanguage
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

private object FinalReviewColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val PureWhite: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.borderStrong
}

@Composable
fun FinalExplanationScreen(
    viewModel: SessionReviewViewModel,
    onDoneClick: () -> Unit,
    onFlushStudySeconds: (Long) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isVocabSheetOpen by remember { mutableStateOf(false) }
    var expandedQuestionIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val studyTracker = rememberStudySessionTracker(
        sessionKey = Unit,
        onFlushSeconds = onFlushStudySeconds
    )

    BackHandler {
        studyTracker.onUserInteraction()
        if (isVocabSheetOpen) {
            isVocabSheetOpen = false
        } else {
            studyTracker.flush()
            onDoneClick()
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
                color = FinalReviewColors.CharcoalBlack,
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

            // Main Zone (Top & Center)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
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
                            tint = FinalReviewColors.CharcoalBlack
                        )
                    }

                    ReedText(
                        text = stringResource(
                            R.string.common_score_correct,
                            uiState.correctCount,
                            uiState.questions.size
                        ),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = FinalReviewColors.MutedGray,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 8.dp,
                        bottom = 104.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "session_review_header", contentType = "header") {
                        ReedText(
                            text = stringResource(R.string.review_session_title),
                            style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                                ReedTheme.typography.headlineLarge
                            } else {
                                ReedTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp,
                                    letterSpacing = (-0.8).sp
                                )
                            },
                            color = FinalReviewColors.CharcoalBlack
                        )
                        if (uiState.readingTitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            ReedText(
                                text = uiState.readingTitle,
                                style = ReedTheme.typography.bodyMedium,
                                color = FinalReviewColors.MutedGray
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        ReedDivider(color = FinalReviewColors.GraphiteBorder)
                        if (uiState.isAnalyzingSession) {
                            Spacer(modifier = Modifier.height(10.dp))
                            ReedLinearProgressIndicator(
                                color = FinalReviewColors.CharcoalBlack,
                                trackColor = FinalReviewColors.GraphiteBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .testTag("session_analysis_progress")
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            ReedText(
                                text = stringResource(R.string.review_analyzing_session),
                                style = ReedTheme.typography.bodySmall,
                                color = FinalReviewColors.MutedGray
                            )
                        } else if (uiState.canRetryAnalysis) {
                            Spacer(modifier = Modifier.height(12.dp))
                            ReedSurface(
                                shape = RoundedCornerShape(18.dp),
                                color = FinalReviewColors.CardWhite,
                                border = BorderStroke(1.dp, FinalReviewColors.GraphiteBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("retry_session_analysis_card")
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    ReedText(
                                        text = stringResource(R.string.review_offline_analysis_hint),
                                        style = ReedTheme.typography.bodySmall,
                                        color = FinalReviewColors.MutedGray
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ReedButton(
                                        onClick = {
                                            studyTracker.onUserInteraction()
                                            viewModel.retrySessionAnalysis()
                                        },
                                        shape = CircleShape,
                                        containerColor = Color.Transparent,
                                        border = BorderStroke(1.dp, FinalReviewColors.CharcoalBlack),
                                        modifier = Modifier.testTag("retry_session_analysis_btn")
                                    ) {
                                        ReedText(
                                            text = stringResource(R.string.review_retry_analysis_cta),
                                            style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = FinalReviewColors.CharcoalBlack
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
                        val isCorrect = uiState.selectedAnswers[question.id] == question.correctAnswer
                        val isExpanded = expandedQuestionIds.contains(question.id)

                        ExpandableQuestionCard(
                            questionNumber = index + 1,
                            question = question,
                            isCorrect = isCorrect,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                studyTracker.onUserInteraction()
                                expandedQuestionIds = if (isExpanded) {
                                    expandedQuestionIds - question.id
                                } else {
                                    expandedQuestionIds + question.id
                                }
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
                    color = FinalReviewColors.CharcoalBlack,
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
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = stringResource(R.string.review_open_vocab_desc),
                            tint = FinalReviewColors.PureWhite,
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
                ReedSurface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = FinalReviewColors.CardWhite,
                    border = BorderStroke(1.dp, FinalReviewColors.GraphiteBorder),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(halfScreenHeight)
                        .graphicsLayer {
                            translationY = (1f - sheetProgress) * sheetHeightPx
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                if (dragAmount > 18f) {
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
                        // Drag Handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(4.dp)
                                .background(
                                    color = FinalReviewColors.GraphiteBorder,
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
                                color = FinalReviewColors.CharcoalBlack
                            )

                            ReedIconButton(
                                onClick = { isVocabSheetOpen = false },
                                modifier = Modifier.size(36.dp)
                            ) {
                                ReedIcon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.review_close_vocab_desc),
                                    tint = FinalReviewColors.CharcoalBlack
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        ReedDivider(color = FinalReviewColors.GraphiteBorder)
                        if (uiState.isEnrichingVocabulary) {
                            Spacer(modifier = Modifier.height(8.dp))
                            ReedLinearProgressIndicator(
                                color = FinalReviewColors.CharcoalBlack,
                                trackColor = FinalReviewColors.GraphiteBorder,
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
                                    color = FinalReviewColors.MutedGray
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = uiState.sessionVocabulary,
                                    key = { "sheet_vocab_${it.id}" }
                                ) { vocab ->
                                    SessionVocabularyCard(vocab = vocab)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableQuestionCard(
    questionNumber: Int,
    question: Question,
    isCorrect: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    ReedSurface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(24.dp),
        color = FinalReviewColors.CardWhite,
        border = BorderStroke(1.dp, FinalReviewColors.GraphiteBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_expandable_card_$questionNumber")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = stringResource(R.string.common_question_number, questionNumber),
                    style = ReedTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = FinalReviewColors.CharcoalBlack
                )

                ReedSurface(
                    shape = RoundedCornerShape(50),
                    color = if (isCorrect) FinalReviewColors.CharcoalBlack else FinalReviewColors.Background
                ) {
                    ReedText(
                        text = if (isCorrect) {
                            stringResource(R.string.common_correct_badge)
                        } else {
                            stringResource(R.string.common_incorrect_badge)
                        },
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = if (isCorrect) FinalReviewColors.PureWhite else FinalReviewColors.MutedGray,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            ReedText(
                text = question.text,
                style = ReedTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = FinalReviewColors.CharcoalBlack
            )

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    ReedDivider(color = FinalReviewColors.GraphiteBorder)
                    Spacer(modifier = Modifier.height(14.dp))

                    ReedText(
                        text = stringResource(R.string.common_explanation_header),
                        style = ReedTheme.typography.labelSmall.copy(
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = FinalReviewColors.MutedGray
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ReedText(
                        text = question.explanation.ifBlank {
                            stringResource(R.string.review_explanation_pending)
                        },
                        style = ReedTheme.typography.bodyMedium.copy(
                            lineHeight = 22.sp
                        ),
                        color = if (question.explanation.isNotBlank()) {
                            FinalReviewColors.CharcoalBlack
                        } else {
                            FinalReviewColors.MutedGray
                        }
                    )

                    if (question.evidence.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        ReedText(
                            text = "“${question.evidence}”",
                            style = ReedTheme.typography.bodySmall,
                            color = FinalReviewColors.MutedGray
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
        shape = RoundedCornerShape(18.dp),
        color = FinalReviewColors.Background,
        border = BorderStroke(1.dp, FinalReviewColors.GraphiteBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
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
                    color = FinalReviewColors.CharcoalBlack
                )
                if (vocab.transcription.isNotBlank()) {
                    ReedText(
                        text = vocab.transcription,
                        style = ReedTheme.typography.labelMedium,
                        color = FinalReviewColors.MutedGray
                    )
                }
            }
            if (vocab.translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyMedium,
                    color = FinalReviewColors.CharcoalBlack
                )
            }
        }
    }
}
