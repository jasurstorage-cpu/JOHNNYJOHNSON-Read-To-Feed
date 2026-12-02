package com.example.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

private object HistoryEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val PureWhite: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.borderStrong
    val HighlightGray: Color @Composable get() = ReedTheme.colors.surfaceSoft
}

@Composable
fun HistoryDetailScreen(
    reading: Reading,
    questions: List<Question>,
    selectedAnswers: Map<String, Int>,
    highlightedPhrases: List<String> = emptyList(),
    onBackClick: () -> Unit
) {
    var showAssessmentSheet by remember { mutableStateOf(false) }
    var expandedQuestionIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val correctCount = remember(questions, selectedAnswers) {
        questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
    }

    val paragraphs = remember(reading.passage) {
        reading.passage.split("\n").filter { it.isNotBlank() }
    }

    BackHandler {
        if (showAssessmentSheet) {
            showAssessmentSheet = false
        } else {
            onBackClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HistoryEditorialColors.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedIconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("history_detail_back_btn")
                ) {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = HistoryEditorialColors.CharcoalBlack
                    )
                }

                ReedText(
                    text = reading.title,
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = HistoryEditorialColors.CharcoalBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 16.dp)
                )
            }

            ReedDivider(color = HistoryEditorialColors.GraphiteBorder)

            // Scrollable Article Body with AnnotatedString Highlights
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 16.dp,
                    bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ReedSurface(
                        shape = RoundedCornerShape(24.dp),
                        color = HistoryEditorialColors.CardWhite,
                        border = BorderStroke(1.dp, HistoryEditorialColors.GraphiteBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(24.dp)) {
                            ReedText(
                                text = reading.level.displayName,
                                style = ReedTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = HistoryEditorialColors.MutedGray
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            ReedText(
                                text = reading.title,
                                style = ReedTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 30.sp
                                ),
                                color = HistoryEditorialColors.CharcoalBlack
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            ReedDivider(color = HistoryEditorialColors.GraphiteBorder)
                            Spacer(modifier = Modifier.height(16.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                paragraphs.forEach { paragraph ->
                                    HighlightedParagraphText(
                                        paragraph = paragraph,
                                        highlightedPhrases = highlightedPhrases
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fixed Bottom Action Bar
        ReedButton(
            onClick = { showAssessmentSheet = true },
            shape = CircleShape,
            containerColor = HistoryEditorialColors.CharcoalBlack,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .height(56.dp)
                .testTag("view_quiz_analysis_btn")
        ) {
            ReedText(
                text = stringResource(R.string.history_detail_view_analysis, correctCount, questions.size),
                style = ReedTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = HistoryEditorialColors.PureWhite
            )
        }

        // Contextual Assessment Sheet (~70% height) without Material 3
        if (showAssessmentSheet) {
            Dialog(
                onDismissRequest = { showAssessmentSheet = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ReedTheme.colors.scrim)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showAssessmentSheet = false }
                ) {
                    ReedSurface(
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                        color = HistoryEditorialColors.CardWhite,
                        border = BorderStroke(1.dp, HistoryEditorialColors.GraphiteBorder),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(0.70f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* consume click inside sheet */ }
                            .testTag("history_assessment_sheet")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReedText(
                                    text = stringResource(R.string.history_detail_sheet_title),
                                    style = ReedTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = HistoryEditorialColors.CharcoalBlack,
                                    modifier = Modifier.weight(1f)
                                )

                                ReedIconButton(
                                    onClick = { showAssessmentSheet = false },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    ReedIcon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.common_close),
                                        tint = HistoryEditorialColors.CharcoalBlack
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            ReedDivider(color = HistoryEditorialColors.GraphiteBorder)
                            Spacer(modifier = Modifier.height(12.dp))

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    items = questions,
                                    key = { _, q -> "history_q_${q.id}" }
                                ) { index, question ->
                                    val isCorrect = selectedAnswers[question.id] == question.correctAnswer
                                    val isExpanded = expandedQuestionIds.contains(question.id)

                                    HistoryQuestionCard(
                                        questionNumber = index + 1,
                                        question = question,
                                        isCorrect = isCorrect,
                                        isExpanded = isExpanded,
                                        onToggleExpand = {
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
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightedParagraphText(
    paragraph: String,
    highlightedPhrases: List<String>
) {
    val highlightBg = HistoryEditorialColors.HighlightGray
    val highlightFg = HistoryEditorialColors.CharcoalBlack
    val annotated = remember(paragraph, highlightedPhrases, highlightBg, highlightFg) {
        buildAnnotatedString {
            append(paragraph)
            val style = SpanStyle(
                background = highlightBg,
                color = highlightFg
            )
            highlightedPhrases.forEach { phrase ->
                if (phrase.isNotBlank()) {
                    var startIndex = paragraph.indexOf(phrase)
                    while (startIndex >= 0) {
                        addStyle(style, startIndex, startIndex + phrase.length)
                        startIndex = paragraph.indexOf(phrase, startIndex + phrase.length)
                    }
                }
            }
        }
    }

    ReedText(
        text = annotated,
        style = ReedTheme.typography.bodyLarge.copy(
            fontSize = 17.sp,
            lineHeight = 28.sp
        ),
        color = HistoryEditorialColors.CharcoalBlack
    )
}

@Composable
private fun HistoryQuestionCard(
    questionNumber: Int,
    question: Question,
    isCorrect: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    ReedSurface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(20.dp),
        color = HistoryEditorialColors.Background,
        border = BorderStroke(1.dp, HistoryEditorialColors.GraphiteBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_question_card_$questionNumber")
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
                    text = stringResource(R.string.common_question_number, questionNumber),
                    style = ReedTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = HistoryEditorialColors.CharcoalBlack
                )

                ReedSurface(
                    shape = RoundedCornerShape(50),
                    color = if (isCorrect) HistoryEditorialColors.CharcoalBlack else HistoryEditorialColors.CardWhite,
                    border = if (isCorrect) null else BorderStroke(1.dp, HistoryEditorialColors.GraphiteBorder)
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
                        color = if (isCorrect) HistoryEditorialColors.PureWhite else HistoryEditorialColors.MutedGray,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    ReedDivider(color = HistoryEditorialColors.GraphiteBorder)
                    Spacer(modifier = Modifier.height(10.dp))

                    ReedText(
                        text = question.explanation,
                        style = ReedTheme.typography.bodyMedium.copy(
                            lineHeight = 22.sp
                        ),
                        color = HistoryEditorialColors.CharcoalBlack
                    )
                }
            }
        }
    }
}
