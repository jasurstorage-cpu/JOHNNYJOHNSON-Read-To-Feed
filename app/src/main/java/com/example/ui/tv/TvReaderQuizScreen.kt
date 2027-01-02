package com.example.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ReaderTextSize
import com.example.ui.common.StudySessionTracker
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.common.questionTypeLabelRes
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.reader.ReaderUiState
import com.example.ui.reader.ReaderViewModel
import com.example.ui.reader.WordSaveFeedbackType

/**
 * Dedicated Android TV Reading & Quiz screen displaying the Korean passage
 * and comprehension questions SIDE BY SIDE for effortless 10-foot reading.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvReaderQuizScreen(
    viewModel: ReaderViewModel,
    onBackClick: () -> Unit,
    onCompleteSession: () -> Unit,
    onFlushStudySeconds: (Long) -> Unit = {},
    onQuizSubmitted: (readingId: String, correctCount: Int, totalQuestions: Int) -> Unit = { _, _, _ -> },
    readerTextSize: ReaderTextSize = ReaderTextSize.MEDIUM,
    onReaderTextSizeChange: (ReaderTextSize) -> Unit = {},
    initialSessionSeconds: Long = 0L
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedWords by viewModel.savedWordsForArticle.collectAsStateWithLifecycle()
    val wordFeedback by viewModel.wordSaveFeedback.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors

    var showSaveWordDialog by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val savedMsg = stringResource(R.string.tv_word_saved_hint)
    val saveErrMsg = stringResource(R.string.reader_word_save_error)
    val progressErrMsg = stringResource(R.string.reader_save_error)

    LaunchedEffect(wordFeedback?.eventId) {
        val event = wordFeedback ?: return@LaunchedEffect
        statusNotice = when (event.type) {
            WordSaveFeedbackType.SAVED,
            WordSaveFeedbackType.SAVED_FOR_REVIEW,
            WordSaveFeedbackType.MERGED_NEW_EXAMPLE -> savedMsg
            WordSaveFeedbackType.ALREADY_SAVED -> savedMsg
            WordSaveFeedbackType.SAVE_ERROR -> saveErrMsg
            WordSaveFeedbackType.PROGRESS_SAVE_ERROR -> progressErrMsg
        }
        viewModel.clearWordSaveFeedback(event.eventId)
    }

    val studyTracker = remember {
        StudySessionTracker(
            onFlushSeconds = { seconds -> onFlushStudySeconds(seconds) }
        )
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        studyTracker.onLifecycleResume()
        viewModel.recordActiveReadingSession()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        studyTracker.onLifecyclePauseOrStop()
    }
    DisposableEffect(studyTracker) {
        onDispose {
            studyTracker.flush()
        }
    }

    val option0Focus = remember { FocusRequester() }
    val passageFocus = remember { FocusRequester() }

    BackHandler {
        studyTracker.flush()
        onBackClick()
    }

    val tvKoreanFontSp = remember(readerTextSize, metrics) {
        val base = metrics.bodyKoreanSize.value
        when (readerTextSize) {
            ReaderTextSize.SMALL -> (base - 2f).sp
            ReaderTextSize.MEDIUM -> base.sp
            ReaderTextSize.LARGE -> (base + 4f).sp
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_reader_screen")
    ) {
        when (val state = uiState) {
            ReaderUiState.Loading -> {
                TvTopBar(
                    title = stringResource(R.string.tv_passage_label),
                    onBackClick = onBackClick
                )
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ReedCircularProgressIndicator(color = tvPalette.gold, strokeWidth = 3.dp)
                }
            }

            ReaderUiState.NotFound -> {
                TvTopBar(
                    title = stringResource(R.string.tv_passage_label),
                    onBackClick = onBackClick
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(metrics.safeHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    TvEmptyPanel(
                        title = stringResource(R.string.reader_not_found),
                        message = "",
                        actionLabel = stringResource(R.string.common_back),
                        onAction = onBackClick
                    )
                }
            }

            is ReaderUiState.Success -> {
                val activeQuestion = state.currentQuestion
                val passageScroll = rememberScrollState()
                LaunchedEffect(state.reading.id) {
                    viewModel.recordActiveReadingSession()
                    runCatching { option0Focus.requestFocus() }
                }

                TvTopBar(
                    title = state.reading.title.ifBlank { state.reading.topic },
                    subtitle = "${state.reading.level.displayName} · ${stringResource(R.string.tv_answered_label)} ${state.answeredCount}/${state.questions.size}" +
                        if (initialSessionSeconds > 0L) " · ${initialSessionSeconds / 60}m" else "",
                    onBackClick = {
                        studyTracker.flush()
                        onBackClick()
                    },
                    trailing = {
                        TvChip(
                            label = "A-",
                            selected = readerTextSize == ReaderTextSize.SMALL,
                            onClick = {
                                val next = when (readerTextSize) {
                                    ReaderTextSize.LARGE -> ReaderTextSize.MEDIUM
                                    else -> ReaderTextSize.SMALL
                                }
                                onReaderTextSizeChange(next)
                            }
                        )
                        TvChip(
                            label = "A+",
                            selected = readerTextSize == ReaderTextSize.LARGE,
                            onClick = {
                                val next = when (readerTextSize) {
                                    ReaderTextSize.SMALL -> ReaderTextSize.MEDIUM
                                    else -> ReaderTextSize.LARGE
                                }
                                onReaderTextSizeChange(next)
                            }
                        )
                        TvActionButton(
                            label = stringResource(R.string.tv_save_word),
                            isPrimary = false,
                            height = 42.dp,
                            onClick = {
                                studyTracker.onUserInteraction()
                                showSaveWordDialog = true
                            },
                            modifier = Modifier.testTag("tv_reader_save_word_btn")
                        )
                    }
                )

                if (!statusNotice.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = metrics.safeHorizontal, vertical = 2.dp)
                            .background(tvPalette.panelElevated, RoundedCornerShape(8.dp))
                            .border(1.dp, tvPalette.gold.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        ReedText(
                            text = statusNotice.orEmpty(),
                            style = ReedTheme.typography.labelSmall,
                            color = tvPalette.gold
                        )
                    }
                }

                // Side-by-side split reading & questions workspace
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = metrics.safeHorizontal, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Left Pane: Korean Passage
                    TvScrollablePane(
                        scrollState = passageScroll,
                        focusRequester = passageFocus,
                        hintLabel = stringResource(R.string.tv_hint_scroll),
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight()
                            .testTag("tv_reader_passage_pane")
                    ) {
                        ReedText(
                            text = stringResource(R.string.tv_passage_label).uppercase(),
                            style = ReedTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            ),
                            color = tvPalette.gold
                        )
                        val paragraphs = state.parsedParagraphs
                        if (paragraphs.isNotEmpty()) {
                            paragraphs.forEach { para ->
                                TvKoreanText(
                                    text = para,
                                    fontSize = tvKoreanFontSp
                                )
                            }
                        } else {
                            TvKoreanText(
                                text = parseEditorialMarkup(state.reading.passage),
                                fontSize = tvKoreanFontSp
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Right Pane: Active Question & Options
                    Column(
                        modifier = Modifier
                            .weight(0.45f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .testTag("tv_reader_question_pane"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (activeQuestion != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReedText(
                                    text = "${stringResource(R.string.tv_question_label)} ${state.currentQuestionIndex + 1}/${state.questions.size}",
                                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = tvPalette.gold
                                )
                                ReedText(
                                    text = stringResource(questionTypeLabelRes(activeQuestion.type)),
                                    style = ReedTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val parsedQ = state.parsedQuestionTexts[activeQuestion.id]
                                ?: parseEditorialMarkup(activeQuestion.text)
                            TvKoreanText(
                                text = parsedQ,
                                fontSize = (tvKoreanFontSp.value - 1f).coerceAtLeast(18f).sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            val selectedIdx = state.selectedAnswers[activeQuestion.id]
                            val parsedOptions = state.parsedOptionTexts[activeQuestion.id]

                            activeQuestion.options.forEachIndexed { idx, opt ->
                                val isSelected = selectedIdx == idx
                                val circled = when (idx) {
                                    0 -> "①"
                                    1 -> "②"
                                    2 -> "③"
                                    else -> "④"
                                }
                                val optText = parsedOptions?.getOrNull(idx) ?: parseEditorialMarkup(opt)
                                TvFocusableCard(
                                    onClick = {
                                        studyTracker.onEngagedInteraction()
                                        viewModel.selectAnswer(activeQuestion.id, idx)
                                    },
                                    selected = isSelected,
                                    shape = RoundedCornerShape(12.dp),
                                    containerColor = tvPalette.panelSurface,
                                    selectedContainerColor = tvPalette.focusSurface,
                                    selectedBorderColor = tvPalette.gold,
                                    focusRequester = if (idx == 0) option0Focus else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tv_reader_option_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ReedText(
                                            text = circled,
                                            style = ReedTheme.typography.titleMedium.copy(
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isSelected) tvPalette.gold else colors.textSecondary
                                        )
                                        TvKoreanText(
                                            text = optText,
                                            fontSize = (tvKoreanFontSp.value - 2f).coerceAtLeast(16f).sp,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f)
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
                                    enabled = state.currentQuestionIndex > 0,
                                    onClick = {
                                        studyTracker.onUserInteraction()
                                        viewModel.previousQuestion()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tv_reader_prev_btn")
                                )
                                if (state.currentQuestionIndex < state.questions.lastIndex) {
                                    TvActionButton(
                                        label = stringResource(R.string.tv_next),
                                        isPrimary = true,
                                        onClick = {
                                            studyTracker.onUserInteraction()
                                            viewModel.nextQuestion()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tv_reader_next_btn")
                                    )
                                } else {
                                    TvActionButton(
                                        label = stringResource(R.string.tv_finish_quiz),
                                        isPrimary = true,
                                        onClick = {
                                            studyTracker.onUserInteraction()
                                            studyTracker.flush()
                                            val correct = state.questions.count { q ->
                                                state.selectedAnswers[q.id] == q.correctAnswer
                                            }
                                            onQuizSubmitted(state.reading.id, correct, state.questions.size)
                                            onCompleteSession()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tv_reader_finish_btn")
                                    )
                                }
                            }
                        }
                    }
                }

                Box(modifier = Modifier.padding(horizontal = metrics.safeHorizontal, vertical = 8.dp)) {
                    TvKeyHintBar(
                        hints = listOf(
                            "◀▶" to "${stringResource(R.string.tv_passage_label)} / ${stringResource(R.string.tv_question_label)}",
                            "▲▼" to stringResource(R.string.tv_hint_scroll),
                            "OK" to stringResource(R.string.tv_hint_select),
                            "BACK" to stringResource(R.string.tv_hint_back)
                        )
                    )
                }

                if (showSaveWordDialog) {
                    val tokens = remember(state.reading.passage) {
                        extractKoreanTokensForTv(state.reading.passage)
                    }
                    TvDialogFrame(
                        title = stringResource(R.string.tv_save_word_title),
                        subtitle = stringResource(R.string.tv_save_word_subtitle),
                        maxWidth = 760.dp,
                        onDismiss = { showSaveWordDialog = false }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tokens.forEach { (word, contextSentence) ->
                                    val isSaved = word in savedWords
                                    TvChip(
                                        label = word,
                                        selected = isSaved,
                                        onClick = {
                                            viewModel.saveWordToVocabulary(word, contextSentence)
                                        }
                                    )
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Spacer(modifier = Modifier.width(8.dp))
                            TvActionButton(
                                label = stringResource(R.string.saved_selection_done),
                                onClick = { showSaveWordDialog = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

private val KOREAN_TOKEN_REGEX = Regex("[가-힣]{2,10}")

internal fun extractKoreanTokensForTv(passage: String, maxTokens: Int = 36): List<Pair<String, String>> {
    val clean = passage.replace(Regex("<[^>]+>"), " ")
    val sentences = clean.split(Regex("[.!?\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }
    val seen = LinkedHashSet<String>()
    val result = ArrayList<Pair<String, String>>(maxTokens)
    for (sentence in sentences) {
        for (match in KOREAN_TOKEN_REGEX.findAll(sentence)) {
            val word = match.value
            if (seen.add(word)) {
                result.add(word to sentence)
                if (result.size >= maxTokens) return result
            }
        }
    }
    return result
}
