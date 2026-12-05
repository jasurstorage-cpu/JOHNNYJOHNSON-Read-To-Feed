package com.example.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.Question
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

private object ReviewEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val PureWhite: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.cardBorder
}

@Composable
fun QuestionsListScreen(
    questions: List<Question>,
    selectedAnswers: Map<String, Int>,
    onBackClick: () -> Unit,
    onQuestionClick: (Question) -> Unit
) {
    BackHandler {
        onBackClick()
    }

    val correctCount = remember(questions, selectedAnswers) {
        questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ReviewEditorialColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimalist Top Navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedIconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("review_back_button")
            ) {
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = ReviewEditorialColors.CharcoalBlack
                )
            }
        }

        // Clean Editorial Header ("Review" + compact "7/10 Correct" counter)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            ReedText(
                text = stringResource(R.string.review_title),
                style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                    ReedTheme.typography.headlineLarge
                } else {
                    ReedTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp,
                        letterSpacing = (-0.8).sp
                    )
                },
                color = ReviewEditorialColors.CharcoalBlack,
                modifier = Modifier.testTag("review_header_title")
            )

            ReedText(
                text = stringResource(R.string.common_score_correct, correctCount, questions.size),
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReviewEditorialColors.MutedGray,
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .testTag("review_score_counter")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        ReedDivider(
            color = ReviewEditorialColors.GraphiteBorder,
            thickness = 1.dp
        )

        // Optimized LazyColumn of Questions
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = questions,
                key = { _, question -> question.id }
            ) { index, question ->
                val isCorrect = selectedAnswers[question.id] == question.correctAnswer
                QuestionReviewRow(
                    questionNumber = index + 1,
                    question = question,
                    isCorrect = isCorrect,
                    onClick = { onQuestionClick(question) }
                )
            }
        }
    }
}

@Composable
private fun QuestionReviewRow(
    questionNumber: Int,
    question: Question,
    isCorrect: Boolean,
    onClick: () -> Unit
) {
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = ReviewEditorialColors.CardWhite,
        border = BorderStroke(1.dp, ReviewEditorialColors.GraphiteBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_question_row_$questionNumber")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.common_question_number, questionNumber),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = ReviewEditorialColors.CharcoalBlack
                    )

                    ReedText(
                        text = "• ${question.type.categoryNameKo}",
                        style = ReedTheme.typography.labelSmall,
                        color = ReviewEditorialColors.MutedGray
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                val formattedQuestionText = remember(question.text) {
                    parseEditorialMarkup(question.text)
                }
                ReedText(
                    text = formattedQuestionText,
                    style = ReedTheme.typography.bodyMedium,
                    color = ReviewEditorialColors.CharcoalBlack.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Strict Monochrome Status Indicator (✓ or ✕)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        color = if (isCorrect) {
                            ReviewEditorialColors.CharcoalBlack
                        } else {
                            ReviewEditorialColors.Background
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                ReedText(
                    text = if (isCorrect) "✓" else "✕",
                    style = ReedTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isCorrect) {
                        ReviewEditorialColors.PureWhite
                    } else {
                        ReviewEditorialColors.MutedGray
                    }
                )
            }
        }
    }
}
