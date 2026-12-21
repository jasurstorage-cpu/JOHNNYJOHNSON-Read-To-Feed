package com.example.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.example.domain.model.Vocabulary
import com.example.ui.common.DeleteArticleConfirmationDialog
import com.example.ui.common.PinnedArticleBadge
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
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.festiveGoldColor

private object HistoryEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val Surface: Color @Composable get() = ReedTheme.colors.surface
    val Accent: Color @Composable get() = ReedTheme.colors.accentDark
    val OnAccent: Color @Composable get() = ReedTheme.colors.onAccentDark
    val SecondaryText: Color @Composable get() = ReedTheme.colors.textSecondary
    val CardBorder: Color @Composable get() = ReedTheme.colors.cardBorder
    val HighlightSurface: Color @Composable get() = ReedTheme.colors.surfaceSoft
}

@Composable
fun HistoryDetailScreen(
    reading: Reading,
    questions: List<Question>,
    selectedAnswers: Map<String, Int>,
    savedVocabulary: List<Vocabulary> = emptyList(),
    highlightedPhrases: List<String> = emptyList(),
    parsedParagraphs: List<androidx.compose.ui.text.AnnotatedString> = emptyList(),
    preResolvedHighlightedPhrases: List<String>? = null,
    needsAgent2Analysis: Boolean = false,
    isAnalyzing: Boolean = false,
    analysisError: HistoryAnalysisError? = null,
    onAnalyzeClick: (() -> Unit)? = null,
    onBackClick: () -> Unit,
    onReadAgainClick: (() -> Unit)? = null,
    onEditVocabulary: ((id: String, word: String, meaning: String) -> Unit)? = null,
    onFlushReviewSeconds: (Long) -> Unit = {},
    onFlushReviewWithInteraction: ((Long, Boolean) -> Unit)? = null,
    onPerfectScoreReviewReady: ((Int, Int) -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onDeleteArticle: ((deleteLinkedWords: Boolean) -> Unit)? = null,
    onSaveQuestionWord: ((word: String, contextSentence: String) -> Unit)? = null
) {
    var showAssessmentSheet by remember { mutableStateOf(false) }
    var showVocabSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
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
    val savedWordSet = remember(savedVocabulary) {
        savedVocabulary.map { it.word.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    val hasExplanations = remember(questions) {
        questions.any { it.explanation.isNotBlank() }
    }
    var activeReviewTicks by remember(reading.id) { mutableIntStateOf(0) }
    var trackerRef by remember { mutableStateOf<com.example.ui.common.StudySessionTracker?>(null) }
    val studyTracker = rememberStudySessionTracker(
        sessionKey = reading.id,
        onActiveTick = {
            if (hasExplanations) {
                activeReviewTicks += 1
            }
        },
        onFlushSeconds = { seconds ->
            if (hasExplanations) {
                val engaged = trackerRef?.hasEngagedInteraction() ?: false
                if (onFlushReviewWithInteraction != null) {
                    onFlushReviewWithInteraction(seconds, engaged)
                } else {
                    onFlushReviewSeconds(seconds)
                }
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

    val correctCount = remember(questions, selectedAnswers) {
        questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
    }
    LaunchedEffect(reading.id, hasExplanations, correctCount, questions.size) {
        if (hasExplanations && questions.isNotEmpty() &&
            correctCount == questions.size
        ) {
            onPerfectScoreReviewReady?.invoke(correctCount, questions.size)
        }
    }

    val effectiveParsedParagraphs = remember(reading.passage, parsedParagraphs) {
        if (parsedParagraphs.isNotEmpty()) {
            parsedParagraphs
        } else {
            reading.passage.split("\n")
                .filter { it.isNotBlank() }
                .map { parseEditorialMarkup(it) }
        }
    }
    val resolvedHighlightedPhrases = preResolvedHighlightedPhrases ?: remember(highlightedPhrases) {
        highlightedPhrases
            .mapNotNull { rawPhrase ->
                parseEditorialMarkup(rawPhrase).text.takeIf { it.isNotBlank() }
            }
            .distinct()
    }

    BackHandler {
        studyTracker.onUserInteraction()
        when {
            selectionSentence != null -> selectionSentence = null
            showDeleteDialog -> showDeleteDialog = false
            showVocabSheet -> showVocabSheet = false
            showAssessmentSheet -> showAssessmentSheet = false
            else -> {
                studyTracker.flush()
                onBackClick()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HistoryEditorialColors.Background)
            .trackStudyInteractions(studyTracker)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            FestiveTopGarland(subtle = true)
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedIconButton(
                    onClick = {
                        studyTracker.onUserInteraction()
                        studyTracker.flush()
                        onBackClick()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("history_detail_back_btn")
                ) {
                        ReedIcon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = HistoryEditorialColors.Accent
                        )
                    }

                    ReedText(
                        text = reading.title,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = HistoryEditorialColors.Accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    if (onTogglePin != null) {
                        val gold = festiveGoldColor()
                        ReedIconButton(
                            onClick = {
                                studyTracker.onUserInteraction()
                                onTogglePin()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("history_detail_pin_btn")
                        ) {
                            ReedIcon(
                                imageVector = if (reading.isPinned) {
                                    ReedIcons.PushPinFilled
                                } else {
                                    ReedIcons.PushPin
                                },
                                contentDescription = stringResource(
                                    if (reading.isPinned) R.string.action_unpin else R.string.action_pin
                                ),
                                tint = if (reading.isPinned) gold else HistoryEditorialColors.Accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (onDeleteArticle != null) {
                        ReedIconButton(
                            onClick = {
                                studyTracker.onUserInteraction()
                                showDeleteDialog = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("history_detail_delete_btn")
                        ) {
                            ReedIcon(
                                imageVector = ReedIcons.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete_article),
                                tint = HistoryEditorialColors.SecondaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                ReedDivider(color = HistoryEditorialColors.CardBorder)

                // Scrollable Article Body with AnnotatedString Highlights
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 16.dp,
                        bottom = 164.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (needsAgent2Analysis && onAnalyzeClick != null) {
                        item(
                            key = "history_analyze_offer",
                            contentType = "analyze_offer"
                        ) {
                            Agent2AnalysisOfferCard(
                                isAnalyzing = isAnalyzing,
                                analysisError = analysisError,
                                onAnalyzeClick = onAnalyzeClick,
                                cardTestTag = "history_analyze_offer_card",
                                buttonTestTag = "history_analyze_offer_btn"
                            )
                        }
                    }

                    item(
                        key = "history_article_header",
                        contentType = "header"
                    ) {
                        ReedSurface(
                            shape = if (effectiveParsedParagraphs.isEmpty()) {
                                RoundedCornerShape(16.dp)
                            } else {
                                RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                            },
                            color = HistoryEditorialColors.Surface,
                            border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ReedText(
                                        text = reading.level.displayName,
                                        style = ReedTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = HistoryEditorialColors.SecondaryText
                                    )
                                    if (reading.isPinned) {
                                        PinnedArticleBadge(testTag = "history_detail_pinned_badge")
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                ReedText(
                                    text = reading.title,
                                    style = ReedTheme.typography.headlineSmall.copy(
                                        lineHeight = 30.sp
                                    ),
                                    color = HistoryEditorialColors.Accent
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                ReedDivider(color = HistoryEditorialColors.CardBorder)
                            }
                        }
                    }

                    itemsIndexed(
                        items = effectiveParsedParagraphs,
                        key = { index, _ -> "history_paragraph_$index" },
                        contentType = { _, _ -> "paragraph" }
                    ) { index, parsedParagraph ->
                        val isLast = index == effectiveParsedParagraphs.lastIndex
                        ReedSurface(
                            shape = if (isLast) {
                                RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                            } else {
                                RoundedCornerShape(12.dp)
                            },
                            color = HistoryEditorialColors.Surface,
                            border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                                HighlightedParagraphText(
                                    parsedParagraph = parsedParagraph,
                                    resolvedPhrases = resolvedHighlightedPhrases
                                )
                            }
                        }
                    }
                }
            }

            // Fixed Bottom Action Bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(HistoryEditorialColors.Background)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReedButton(
                    onClick = {
                        studyTracker.onUserInteraction()
                        showAssessmentSheet = true
                    },
                    shape = CircleShape,
                    containerColor = HistoryEditorialColors.Accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("view_quiz_analysis_btn")
                ) {
                    ReedText(
                        text = stringResource(R.string.history_detail_view_analysis, correctCount, questions.size),
                        style = ReedTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = HistoryEditorialColors.OnAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReedButton(
                        onClick = {
                            studyTracker.onUserInteraction()
                            showVocabSheet = true
                        },
                        shape = CircleShape,
                        containerColor = HistoryEditorialColors.Surface,
                        border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("history_detail_vocab_btn")
                    ) {
                        ReedText(
                            text = stringResource(
                                R.string.history_detail_vocab_button,
                                savedVocabulary.size
                            ),
                            style = ReedTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = HistoryEditorialColors.Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (onReadAgainClick != null) {
                        ReedButton(
                            onClick = onReadAgainClick,
                            shape = CircleShape,
                            containerColor = HistoryEditorialColors.Surface,
                            border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("history_detail_read_again_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.history_detail_read_again),
                                style = ReedTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = HistoryEditorialColors.Accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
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
                        .trackStudyInteractions(studyTracker)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            studyTracker.onUserInteraction()
                            showAssessmentSheet = false
                        }
                ) {
                    ReedSurface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = HistoryEditorialColors.Background,
                        border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(0.75f)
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
                                .padding(horizontal = 20.dp, vertical = 18.dp)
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
                                    color = HistoryEditorialColors.Accent,
                                    modifier = Modifier.weight(1f)
                                )

                                ReedIconButton(
                                    onClick = { showAssessmentSheet = false },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    ReedIcon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.common_close),
                                        tint = HistoryEditorialColors.Accent
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Clean top summary row showing total score
                            ReedSurface(
                                shape = RoundedCornerShape(12.dp),
                                color = HistoryEditorialColors.Surface,
                                border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("history_assessment_summary_card")
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    FestivePineSprigCorner(
                                        subtle = true,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 2.dp, end = 6.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ReedText(
                                            text = stringResource(R.string.review_summary_score_label),
                                            style = ReedTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 1.1.sp
                                            ),
                                            color = HistoryEditorialColors.SecondaryText
                                        )
                                        ReedText(
                                            text = stringResource(
                                                R.string.review_summary_ratio,
                                                correctCount,
                                                questions.size
                                            ),
                                            style = ReedTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = HistoryEditorialColors.Accent,
                                            modifier = Modifier.testTag("history_assessment_summary_score")
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (needsAgent2Analysis && onAnalyzeClick != null) {
                                Agent2AnalysisOfferCard(
                                    isAnalyzing = isAnalyzing,
                                    analysisError = analysisError,
                                    onAnalyzeClick = onAnalyzeClick,
                                    cardTestTag = "history_sheet_analyze_offer_card",
                                    buttonTestTag = "history_sheet_analyze_offer_btn"
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    items = questions,
                                    key = { _, q -> "history_q_${q.id}" },
                                    contentType = { _, _ -> "history_question" }
                                ) { index, question ->
                                    val selectedOptionIndex = selectedAnswers[question.id]
                                    val isCorrect = selectedOptionIndex == question.correctAnswer
                                    val isExpanded = expandedQuestionIds.contains(question.id)

                                    HistoryQuestionCard(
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
                                        onLongPressSentence = if (onSaveQuestionWord != null) {
                                            { sentence ->
                                                studyTracker.onUserInteraction()
                                                selectionSentence = sentence
                                            }
                                        } else {
                                            null
                                        }
                                    )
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
                                .padding(top = 18.dp),
                            testTag = "history_saved_for_review_toast"
                        )
                    }
                }
            }
        }

        if (showVocabSheet) {
            HistoryVocabularySheet(
                vocabulary = savedVocabulary,
                onDismiss = {
                    studyTracker.onUserInteraction()
                    showVocabSheet = false
                },
                onEditVocabulary = onEditVocabulary,
                studyTracker = studyTracker
            )
        }

        if (showDeleteDialog && onDeleteArticle != null) {
            DeleteArticleConfirmationDialog(
                articleTitle = reading.title,
                onDismiss = { showDeleteDialog = false },
                onConfirmDelete = { deleteLinkedWords ->
                    showDeleteDialog = false
                    onDeleteArticle(deleteLinkedWords)
                }
            )
        }

        val activeSentence = selectionSentence
        if (activeSentence != null && onSaveQuestionWord != null) {
            QuestionSentenceSelectionBar(
                sentence = activeSentence,
                savedWords = savedWordSet,
                onSave = { selectedSpan, contextSentence ->
                    studyTracker.onUserInteraction()
                    val alreadySaved = savedWordSet.contains(selectedSpan.trim())
                    onSaveQuestionWord(selectedSpan, contextSentence)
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
private fun Agent2AnalysisOfferCard(
    isAnalyzing: Boolean,
    analysisError: HistoryAnalysisError?,
    onAnalyzeClick: () -> Unit,
    cardTestTag: String,
    buttonTestTag: String
) {
    ReedSurface(
        shape = RoundedCornerShape(12.dp),
        color = HistoryEditorialColors.Surface,
        border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            ReedText(
                text = stringResource(R.string.history_detail_analyze_offer_body),
                style = ReedTheme.typography.bodySmall.copy(
                    lineHeight = 20.sp
                ),
                color = HistoryEditorialColors.Accent
            )

            if (analysisError != null && !isAnalyzing) {
                Spacer(modifier = Modifier.height(8.dp))
                val errorRes = when (analysisError) {
                    HistoryAnalysisError.MISSING_API_KEY -> R.string.history_detail_analyze_error_missing_key
                    HistoryAnalysisError.BUSY -> R.string.history_detail_analyze_error_busy
                    HistoryAnalysisError.OFFLINE -> R.string.history_detail_analyze_error_offline
                    HistoryAnalysisError.GENERIC -> R.string.history_detail_analyze_error_generic
                }
                ReedText(
                    text = stringResource(errorRes),
                    style = ReedTheme.typography.labelMedium.copy(
                        lineHeight = 18.sp
                    ),
                    color = HistoryEditorialColors.SecondaryText,
                    modifier = Modifier.testTag("${cardTestTag}_error")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ReedButton(
                onClick = onAnalyzeClick,
                enabled = !isAnalyzing,
                shape = CircleShape,
                containerColor = if (isAnalyzing) {
                    HistoryEditorialColors.Accent.copy(alpha = 0.65f)
                } else {
                    HistoryEditorialColors.Accent
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(buttonTestTag)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isAnalyzing) {
                        ReedCircularProgressIndicator(
                            color = HistoryEditorialColors.OnAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    ReedText(
                        text = stringResource(
                            if (isAnalyzing) {
                                R.string.history_detail_analyze_running
                            } else {
                                R.string.history_detail_analyze_offer_cta
                            }
                        ),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = HistoryEditorialColors.OnAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HighlightedParagraphText(
    parsedParagraph: androidx.compose.ui.text.AnnotatedString,
    resolvedPhrases: List<String>
) {
    val highlightBg = HistoryEditorialColors.HighlightSurface
    val highlightFg = HistoryEditorialColors.Accent
    val annotated = remember(parsedParagraph, resolvedPhrases, highlightBg, highlightFg) {
        if (resolvedPhrases.isEmpty()) {
            parsedParagraph
        } else {
            val plain = parsedParagraph.text
            buildAnnotatedString {
                append(parsedParagraph)
                val style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg
                )
                resolvedPhrases.forEach { phrase ->
                    var startIndex = plain.indexOf(phrase)
                    while (startIndex >= 0) {
                        addStyle(style, startIndex, startIndex + phrase.length)
                        startIndex = plain.indexOf(phrase, startIndex + phrase.length)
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
        color = HistoryEditorialColors.Accent
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryQuestionCard(
    questionNumber: Int,
    question: Question,
    selectedOptionIndex: Int?,
    isCorrect: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    savedWords: Set<String> = emptySet(),
    onLongPressSentence: ((String) -> Unit)? = null
) {
    val categoryLabel = stringResource(questionTypeLabelRes(question.type))
    val haptic = LocalHapticFeedback.current
    val highlightBg = HistoryEditorialColors.Accent.copy(alpha = 0.14f)

    ReedSurface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(12.dp),
        color = HistoryEditorialColors.Surface,
        border = BorderStroke(1.dp, HistoryEditorialColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_question_card_$questionNumber")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // 1. Question number + localized TOPIK category + Correct/Incorrect pill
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
                        color = HistoryEditorialColors.Accent
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = categoryLabel,
                        style = ReedTheme.typography.labelSmall,
                        color = HistoryEditorialColors.SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ReedSurface(
                    shape = CircleShape,
                    color = if (isCorrect) HistoryEditorialColors.Accent else HistoryEditorialColors.Background,
                    border = if (isCorrect) null else BorderStroke(1.dp, HistoryEditorialColors.CardBorder)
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
                        color = if (isCorrect) HistoryEditorialColors.OnAccent else HistoryEditorialColors.SecondaryText,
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
            val stemModifier = if (onLongPressSentence != null) {
                Modifier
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
                    .testTag("history_q_stem_$questionNumber")
            } else {
                Modifier
                    .fillMaxWidth()
                    .testTag("history_q_stem_$questionNumber")
            }
            ReedText(
                text = formattedQuestionText,
                style = ReedTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    lineHeight = 22.sp
                ),
                color = HistoryEditorialColors.Accent,
                modifier = stemModifier
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 3. All 4 answer options (always visible; long-press to select any exact word/phrase)
            QuestionOptionsReviewList(
                options = question.options,
                correctAnswer = question.correctAnswer,
                selectedOptionIndex = selectedOptionIndex,
                testTagPrefix = "history_q_${questionNumber}_option",
                savedWords = savedWords,
                onOptionClick = onToggleExpand,
                onOptionLongClick = if (onLongPressSentence != null) {
                    { sentence ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressSentence(sentence)
                    }
                } else {
                    null
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 4. Subtle toggle hint
            ReedText(
                text = stringResource(
                    if (isExpanded) R.string.review_hide_explanation
                    else R.string.review_tap_for_explanation
                ),
                style = ReedTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp
                ),
                color = HistoryEditorialColors.SecondaryText,
                modifier = Modifier.testTag("history_expand_hint_$questionNumber")
            )

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ReedDivider(color = HistoryEditorialColors.CardBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    // 4. Explanation + optional evidence quote
                    ReedText(
                        text = stringResource(R.string.common_explanation_header),
                        style = ReedTheme.typography.labelSmall.copy(
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = HistoryEditorialColors.SecondaryText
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
                            HistoryEditorialColors.Accent
                        } else {
                            HistoryEditorialColors.SecondaryText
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
                            color = HistoryEditorialColors.SecondaryText
                        )
                    }
                }
            }
        }
    }
}
