package com.example.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.Question
import com.example.ui.common.QuestionOptionsReviewList
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.common.questionTypeLabelRes
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

private object ExplanationEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val PureWhite: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.cardBorder
}

@Composable
fun ExplanationScreen(
    question: Question,
    questionNumber: Int,
    totalQuestions: Int,
    selectedOptionIndex: Int?,
    onBackClick: () -> Unit,
    onActionClick: () -> Unit
) {
    BackHandler {
        onBackClick()
    }

    val isCorrect = selectedOptionIndex == question.correctAnswer
    val isLastQuestion = questionNumber >= totalQuestions
    var isExplanationExpanded by remember(question.id) { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExplanationEditorialColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Minimal Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedIconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("explanation_back_button")
            ) {
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.explanation_back_to_review),
                    tint = ExplanationEditorialColors.CharcoalBlack
                )
            }

            ReedText(
                text = stringResource(R.string.common_question_of_total, questionNumber, totalQuestions),
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = ExplanationEditorialColors.MutedGray,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .testTag("explanation_question_counter")
            )
        }

        // Scrollable Editorial Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 2. The Core Question Card (header + question + all 4 options + collapsible explanation)
            ReedSurface(
                onClick = { isExplanationExpanded = !isExplanationExpanded },
                shape = RoundedCornerShape(12.dp),
                color = ExplanationEditorialColors.CardWhite,
                border = BorderStroke(1.dp, ExplanationEditorialColors.GraphiteBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("explanation_question_card")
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
                            text = stringResource(questionTypeLabelRes(question.type)),
                            style = ReedTheme.typography.labelSmall.copy(
                                letterSpacing = 0.8.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ExplanationEditorialColors.MutedGray,
                            modifier = Modifier.weight(1f)
                        )

                        ReedSurface(
                            shape = CircleShape,
                            color = if (isCorrect) {
                                ExplanationEditorialColors.CharcoalBlack
                            } else {
                                ExplanationEditorialColors.Background
                            },
                            border = if (isCorrect) {
                                null
                            } else {
                                BorderStroke(1.dp, ExplanationEditorialColors.GraphiteBorder)
                            },
                            modifier = Modifier.testTag("explanation_verdict_banner")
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
                                color = if (isCorrect) {
                                    ExplanationEditorialColors.PureWhite
                                } else {
                                    ExplanationEditorialColors.MutedGray
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val formattedQuestionText = remember(question.text) {
                        parseEditorialMarkup(question.text)
                    }
                    ReedText(
                        text = formattedQuestionText,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 24.sp
                        ),
                        color = ExplanationEditorialColors.CharcoalBlack
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    QuestionOptionsReviewList(
                        options = question.options,
                        correctAnswer = question.correctAnswer,
                        selectedOptionIndex = selectedOptionIndex,
                        testTagPrefix = "explanation_option"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ReedText(
                        text = if (isExplanationExpanded) {
                            stringResource(R.string.review_hide_explanation)
                        } else {
                            stringResource(R.string.review_tap_for_explanation)
                        },
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = ExplanationEditorialColors.MutedGray,
                        modifier = Modifier.testTag("explanation_toggle_hint")
                    )

                    AnimatedVisibility(
                        visible = isExplanationExpanded,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            ReedDivider(color = ExplanationEditorialColors.GraphiteBorder)
                            Spacer(modifier = Modifier.height(12.dp))

                            ReedText(
                                text = stringResource(R.string.common_explanation_header),
                                style = ReedTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.4.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ExplanationEditorialColors.MutedGray
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            val formattedExplanation = remember(question.explanation) {
                                parseEditorialMarkup(question.explanation)
                            }
                            ReedText(
                                text = formattedExplanation,
                                style = ReedTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    lineHeight = 26.sp
                                ),
                                color = ExplanationEditorialColors.CharcoalBlack,
                                modifier = Modifier.testTag("explanation_body_text")
                            )

                            if (question.evidence.isNotBlank()) {
                                Spacer(modifier = Modifier.height(14.dp))

                                val formattedEvidence = remember(question.evidence) {
                                    buildAnnotatedString {
                                        append("“")
                                        append(parseEditorialMarkup(question.evidence))
                                        append("”")
                                    }
                                }
                                ReedText(
                                    text = formattedEvidence,
                                    style = ReedTheme.typography.bodyMedium.copy(
                                        lineHeight = 22.sp
                                    ),
                                    color = ExplanationEditorialColors.MutedGray
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // 5. Bottom Fixed Action Pill
        ReedButton(
            onClick = onActionClick,
            shape = CircleShape,
            containerColor = ExplanationEditorialColors.CharcoalBlack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .height(56.dp)
                .testTag("explanation_action_pill")
        ) {
            ReedText(
                text = if (isLastQuestion) {
                    stringResource(R.string.explanation_back_to_review)
                } else {
                    stringResource(R.string.explanation_next_question)
                },
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = ExplanationEditorialColors.PureWhite
            )
        }
    }
}
