package com.example.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import com.example.R
import com.example.data.local.ReaderTextSize
import com.example.domain.model.Question
import com.example.domain.model.StudyProgressCalculator
import com.example.ui.common.QuestionSentenceSelectionBar
import com.example.ui.common.SelectionBoundaryHandle
import com.example.ui.common.annotateSavedWords
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.common.rememberStudySessionTracker
import com.example.ui.common.trackStudyInteractions
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.FestiveGoldCrispCream
import com.example.ui.theme.FestiveGoldWarmCharcoal
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.buildFourPointStarGeometry
import com.example.ui.theme.isNewYearDecorEnabled

private object ReaderEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val Surface: Color @Composable get() = ReedTheme.colors.surface
    val Accent: Color @Composable get() = ReedTheme.colors.accentDark
    val SheetOptionSurface: Color @Composable get() = ReedTheme.colors.sheetOptionSurface
    val OnAccent: Color @Composable get() = ReedTheme.colors.onAccentDark
    val SecondaryText: Color @Composable get() = ReedTheme.colors.textSecondary
    val CardBorder: Color @Composable get() = ReedTheme.colors.cardBorder
    val BorderStrong: Color @Composable get() = ReedTheme.colors.borderStrong
}

@Composable
fun ReaderQuizScreen(
    viewModel: ReaderViewModel,
    onBackClick: () -> Unit,
    onCompleteSession: () -> Unit = {},
    onWordTap: (word: String, contextSentence: String) -> Unit = { _, _ -> },
    onFlushStudySeconds: (Long) -> Unit = {},
    onQuizSubmitted: (readingId: String, correctCount: Int, totalQuestions: Int) -> Unit = { _, _, _ -> },
    readerTextSize: ReaderTextSize = ReaderTextSize.MEDIUM,
    onReaderTextSizeChange: (ReaderTextSize) -> Unit = {},
    initialSessionSeconds: Long = 0L
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val wordSaveFeedback by viewModel.wordSaveFeedback.collectAsStateWithLifecycle()
    val savedWords by viewModel.savedWordsForArticle.collectAsStateWithLifecycle()
    var selectionSentence by remember { mutableStateOf<String?>(null) }
    val currentReadingId = (uiState as? ReaderUiState.Success)?.reading?.id
    val selectionState = rememberSaveable(currentReadingId, saver = ReaderSelectionState.Saver) {
        ReaderSelectionState()
    }
    var activeSessionSeconds by rememberSaveable(currentReadingId, initialSessionSeconds) {
        mutableLongStateOf(initialSessionSeconds.coerceAtLeast(0L))
    }
    val studyTracker = rememberStudySessionTracker(
        sessionKey = currentReadingId,
        onActiveTick = { activeSessionSeconds += 1L },
        onFlushSeconds = onFlushStudySeconds
    )

    LaunchedEffect(wordSaveFeedback?.eventId) {
        val current = wordSaveFeedback ?: return@LaunchedEffect
        kotlinx.coroutines.delay(2_000L)
        viewModel.clearWordSaveFeedback(current.eventId)
    }

    BackHandler {
        studyTracker.onUserInteraction()
        when {
            selectionSentence != null -> selectionSentence = null
            selectionState.activeSelection != null -> selectionState.clearSelection()
            else -> {
                studyTracker.flush()
                onBackClick()
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ReaderEditorialColors.Background)
            .trackStudyInteractions(studyTracker)
            .pointerInput(selectionState, studyTracker) {
                detectTapGestures {
                    studyTracker.onUserInteraction()
                    selectionState.clearSelection()
                }
            }
    ) {
        val density = LocalDensity.current
        val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val hasActiveQuestion = (uiState as? ReaderUiState.Success)?.currentQuestion != null
        val fontScaleExtra = ((density.fontScale - 1f).coerceAtLeast(0f) * 48f).dp
        val handleHeight = if (hasActiveQuestion) {
            140.dp + fontScaleExtra
        } else {
            56.dp + (fontScaleExtra * 0.4f)
        }
        val collapsedSheetHeight = handleHeight + navBarBottomPadding
        val expandedSheetHeight = (maxHeight * 0.60f).coerceAtLeast(collapsedSheetHeight + 240.dp)
        val maxTranslationPx = with(density) {
            (expandedSheetHeight - collapsedSheetHeight).coerceAtLeast(0.dp).toPx()
        }

        when (val state = uiState) {
            is ReaderUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    ReedCircularProgressIndicator(
                        color = ReaderEditorialColors.Accent,
                        strokeWidth = 2.dp
                    )
                }
            }

            is ReaderUiState.NotFound -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    ReedText(
                        text = stringResource(R.string.reader_not_found),
                        style = ReedTheme.typography.bodyLarge,
                        color = ReaderEditorialColors.SecondaryText
                    )
                }
            }

            is ReaderUiState.Success -> {
                val reducedMotion = LocalReducedMotion.current
                val sheetProgress = if (reducedMotion) {
                    if (state.isSheetExpanded) 1f else 0f
                } else {
                    val animated by animateFloatAsState(
                        targetValue = if (state.isSheetExpanded) 1f else 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "quiz_sheet_progress"
                    )
                    animated
                }

                val listState = rememberLazyListState()
                val isScrolled by remember {
                    derivedStateOf {
                        listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24
                    }
                }
                val hasScrolledToEnd by remember {
                    derivedStateOf {
                        isScrolled && !listState.canScrollForward && listState.layoutInfo.totalItemsCount > 0
                    }
                }

                LaunchedEffect(state.reading.id) {
                    kotlinx.coroutines.delay(5_000L)
                    viewModel.recordActiveReadingSession()
                }

                LaunchedEffect(state.reading.id, hasScrolledToEnd) {
                    if (hasScrolledToEnd) {
                        viewModel.recordActiveReadingSession()
                    }
                }

                var isSlideSettled by remember(state.reading.id) { mutableStateOf(false) }
                LaunchedEffect(state.reading.id) {
                    kotlinx.coroutines.delay(com.example.ui.theme.NavEnterDuration.toLong())
                    isSlideSettled = true
                }

                val parsedParagraphs = remember(state.reading.passage, state.parsedParagraphs) {
                    if (state.parsedParagraphs.isNotEmpty()) {
                        state.parsedParagraphs
                    } else {
                        state.reading.passage.split("\n")
                            .filter { it.isNotBlank() }
                            .map { parseEditorialMarkup(it) }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    if (isSlideSettled) {
                        FestiveTopGarland(subtle = true)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ReedIconButton(
                            onClick = {
                                studyTracker.onUserInteraction()
                                studyTracker.flush()
                                onBackClick()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("reader_back_button")
                        ) {
                            ReedIcon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                                tint = ReaderEditorialColors.Accent
                            )
                        }

                        val topBarScrollState = rememberScrollState()
                        val showLeftFade by remember {
                            derivedStateOf { topBarScrollState.canScrollBackward }
                        }
                        val showRightFade by remember {
                            derivedStateOf { topBarScrollState.canScrollForward }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(topBarScrollState)
                            ) {
                            ReaderStopwatchChip(
                                secondsProvider = { activeSessionSeconds },
                                modifier = Modifier.testTag("reader_live_stopwatch")
                            )

                            if (state.reading.isSample) {
                                ReedSurface(
                                    shape = CircleShape,
                                    color = ReedTheme.colors.surfaceSoft,
                                    border = BorderStroke(1.dp, ReedTheme.colors.borderSubtle),
                                    modifier = Modifier.testTag("reader_sample_badge")
                                ) {
                                    ReedText(
                                        text = stringResource(R.string.common_sample_badge),
                                        style = ReedTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = ReaderEditorialColors.Accent,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            ReedSurface(
                                shape = CircleShape,
                                color = ReaderEditorialColors.Surface,
                                border = BorderStroke(1.dp, ReaderEditorialColors.CardBorder),
                                modifier = Modifier.testTag("reader_text_size_selector")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(2.dp)
                                ) {
                                    val reducedMotion = LocalReducedMotion.current
                                    val chipSpec = tween<Color>(
                                        durationMillis = if (reducedMotion) 0 else ReedMotionDuration.TAB,
                                        easing = EditorialEaseOut
                                    )
                                    ReaderTextSize.entries.forEach { sizeOption ->
                                        val isSelected = readerTextSize == sizeOption
                                        val chipBg by animateColorAsState(
                                            targetValue = if (isSelected) {
                                                ReaderEditorialColors.Accent
                                            } else {
                                                Color.Transparent
                                            },
                                            animationSpec = chipSpec,
                                            label = "reader_size_bg_${sizeOption.shortLabel}"
                                        )
                                        val chipFg by animateColorAsState(
                                            targetValue = if (isSelected) {
                                                ReaderEditorialColors.OnAccent
                                            } else {
                                                ReaderEditorialColors.SecondaryText
                                            },
                                            animationSpec = chipSpec,
                                            label = "reader_size_fg_${sizeOption.shortLabel}"
                                        )
                                        ReedSurface(
                                            onClick = {
                                                studyTracker.onUserInteraction()
                                                onReaderTextSizeChange(sizeOption)
                                            },
                                            shape = CircleShape,
                                            color = chipBg,
                                            pressScale = 0.95f,
                                            modifier = Modifier.testTag("reader_text_size_${sizeOption.shortLabel}")
                                        ) {
                                            ReedText(
                                                text = sizeOption.shortLabel,
                                                style = ReedTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = chipFg,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            ReedSurface(
                                shape = CircleShape,
                                color = ReaderEditorialColors.Surface,
                                border = BorderStroke(1.dp, ReaderEditorialColors.CardBorder)
                            ) {
                                ReedText(
                                    text = state.reading.level.displayName,
                                    style = ReedTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = ReaderEditorialColors.Accent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            }
                            if (showLeftFade) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(18.dp)
                                        .height(34.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    ReaderEditorialColors.Background,
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                            }
                            if (showRightFade) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(18.dp)
                                        .height(34.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    ReaderEditorialColors.Background
                                                )
                                            )
                                        )
                                )
                            }
                        }
                    }

                    if (isScrolled) {
                        ReedDivider(color = ReaderEditorialColors.CardBorder)
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 8.dp,
                            bottom = expandedSheetHeight + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "reading_header", contentType = "reading_header") {
                            ReedSurface(
                                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                                color = ReaderEditorialColors.Surface,
                                border = BorderStroke(1.dp, ReaderEditorialColors.CardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reader_passage_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp)
                                ) {
                                    ReedText(
                                        text = state.reading.title,
                                        style = ReedTheme.typography.headlineSmall.copy(
                                            lineHeight = 30.sp
                                        ),
                                        color = ReaderEditorialColors.Accent
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    ReedText(
                                        text = state.reading.topic,
                                        style = ReedTheme.typography.bodySmall,
                                        color = ReaderEditorialColors.SecondaryText
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = parsedParagraphs,
                            key = { index, _ -> "paragraph_$index" },
                            contentType = { _, _ -> "paragraph" }
                        ) { index, parsedParagraph ->
                            SelectableParagraphCard(
                                parsedParagraph = parsedParagraph,
                                paragraphIndex = index,
                                isLast = index == parsedParagraphs.lastIndex,
                                readerTextSize = readerTextSize,
                                selectionState = selectionState,
                                onFragmentSelected = { fragment, contextSentence ->
                                    studyTracker.onUserInteraction()
                                    onWordTap(fragment, contextSentence)
                                }
                            )
                        }
                    }
                }

                SelectionBubbleOverlay(
                    selectionState = selectionState,
                    reducedMotion = reducedMotion,
                    handleHeight = handleHeight,
                    sheetTranslationYProvider = { -(sheetProgress * maxTranslationPx) },
                    onSaveFragment = { fragment, contextSentence ->
                        studyTracker.onUserInteraction()
                        viewModel.saveWordToVocabulary(
                            word = fragment,
                            contextSentence = contextSentence
                        )
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                var isCompletingSession by rememberSaveable(state.reading.id) { mutableStateOf(false) }

                // GPU-only translationY via graphicsLayer
                QuizBottomSheet(
                    state = state,
                    expandedHeight = expandedSheetHeight,
                    shouldComposeBody = state.isSheetExpanded || sheetProgress > 0.01f,
                    showDecorativeProgressBar = isSlideSettled,
                    canCompleteSession = !isCompletingSession,
                    translationYProvider = { (1f - sheetProgress) * maxTranslationPx },
                    onToggleSheet = {
                        studyTracker.onUserInteraction()
                        selectionState.clearSelection()
                        viewModel.toggleSheet()
                    },
                    onSelectOption = { qId, optIdx ->
                        studyTracker.onUserInteraction()
                        viewModel.selectAnswer(qId, optIdx)
                    },
                    onPrevious = {
                        studyTracker.onUserInteraction()
                        viewModel.previousQuestion()
                    },
                    onNext = {
                        studyTracker.onUserInteraction()
                        viewModel.nextQuestion()
                    },
                    onCompleteSession = {
                        if (isCompletingSession) return@QuizBottomSheet
                        isCompletingSession = true
                        studyTracker.onUserInteraction()
                        studyTracker.flush()
                        val correctCount = state.questions.count { q ->
                            state.selectedAnswers[q.id] == q.correctAnswer
                        }
                        onQuizSubmitted(state.reading.id, correctCount, state.questions.size)
                        onCompleteSession()
                    },
                    savedWords = savedWords,
                    onLongPressSentence = { sentence ->
                        studyTracker.onUserInteraction()
                        selectionState.clearSelection()
                        selectionSentence = sentence
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                selectionSentence?.let { activeSentence ->
                    QuestionSentenceSelectionBar(
                        sentence = activeSentence,
                        savedWords = savedWords,
                        onSave = { selectedSpan, contextSentence ->
                            studyTracker.onUserInteraction()
                            viewModel.saveWordToVocabulary(
                                word = selectedSpan,
                                contextSentence = contextSentence,
                                forReview = true
                            )
                        },
                        onDismiss = { selectionSentence = null }
                    )
                }

                val feedback = wordSaveFeedback
                if (feedback != null) {
                    ReedSurface(
                        shape = CircleShape,
                        color = ReaderEditorialColors.Accent,
                        border = BorderStroke(1.dp, ReaderEditorialColors.BorderStrong),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 64.dp)
                            .testTag("reader_word_save_feedback")
                    ) {
                        ReedText(
                            text = when (feedback.type) {
                                WordSaveFeedbackType.SAVED -> stringResource(R.string.reader_word_saved_feedback)
                                WordSaveFeedbackType.SAVED_FOR_REVIEW -> stringResource(R.string.question_word_saved_for_review)
                                WordSaveFeedbackType.ALREADY_SAVED -> stringResource(R.string.reader_word_already_saved_feedback)
                                WordSaveFeedbackType.MERGED_NEW_EXAMPLE -> stringResource(R.string.flashcards_merged_new_example)
                                WordSaveFeedbackType.SAVE_ERROR -> stringResource(R.string.reader_word_save_error)
                                WordSaveFeedbackType.PROGRESS_SAVE_ERROR -> stringResource(R.string.reader_save_error)
                            },
                            style = ReedTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReaderEditorialColors.OnAccent,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderStopwatchChip(
    secondsProvider: () -> Long,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        shape = CircleShape,
        color = ReaderEditorialColors.Surface,
        border = BorderStroke(1.dp, ReaderEditorialColors.CardBorder),
        modifier = modifier
    ) {
        ReedText(
            text = StudyProgressCalculator.formatStopwatch(secondsProvider()),
            style = ReedTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = ReaderEditorialColors.SecondaryText,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SelectableParagraphCard(
    parsedParagraph: AnnotatedString,
    paragraphIndex: Int,
    isLast: Boolean,
    readerTextSize: ReaderTextSize,
    selectionState: ReaderSelectionState,
    onFragmentSelected: (fragment: String, contextSentence: String) -> Unit
) {
    val activeRange by remember(paragraphIndex, selectionState) {
        derivedStateOf {
            selectionState.activeSelection
                ?.takeIf { it.paragraphIndex == paragraphIndex }
                ?.range
        }
    }
    val pinnedRanges by remember(paragraphIndex, selectionState) {
        derivedStateOf {
            selectionState.pinnedHighlights[paragraphIndex].orEmpty()
        }
    }

    val plainParagraph = parsedParagraph.text

    ReedSurface(
        shape = if (isLast) {
            RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
        } else {
            RoundedCornerShape(16.dp)
        },
        color = ReaderEditorialColors.Surface,
        border = BorderStroke(1.dp, ReaderEditorialColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        TappableAnnotatedParagraph(
            readerTextSize = readerTextSize,
            parsedParagraph = parsedParagraph,
            paragraphIndex = paragraphIndex,
            activeRange = activeRange,
            pinnedRanges = pinnedRanges,
            onRangeSelected = { start, end ->
                selectionState.selectRange(
                    paragraphIndex = paragraphIndex,
                    start = start,
                    end = end,
                    paragraph = plainParagraph
                )
                selectionState.activeSelection?.let { current ->
                    if (current.paragraphIndex == paragraphIndex) {
                        onFragmentSelected(current.text, plainParagraph)
                    }
                }
            },
            onEmptyTap = { selectionState.clearSelection() },
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
        )
    }
}

@Composable
private fun SelectionBubbleOverlay(
    selectionState: ReaderSelectionState,
    reducedMotion: Boolean,
    handleHeight: Dp,
    sheetTranslationYProvider: () -> Float,
    onSaveFragment: (fragment: String, contextSentence: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    val activeSelection = selectionState.activeSelection

    if (reducedMotion) {
        if (activeSelection != null) {
            val isHighlighted = selectionState.isSelectionHighlighted(activeSelection)
            Box(
                modifier = modifier
                    .navigationBarsPadding()
                    .padding(bottom = handleHeight + 16.dp)
                    .graphicsLayer {
                        translationY = sheetTranslationYProvider()
                    }
            ) {
                ContextualActionBubble(
                    selectedWord = activeSelection.text,
                    isHighlighted = isHighlighted,
                    onHighlightClick = { selectionState.toggleHighlight(activeSelection) },
                    onSaveClick = {
                        onSaveFragment(activeSelection.text, activeSelection.contextSentence)
                        selectionState.clearSelection()
                    },
                    onCopyClick = {
                        clipboardManager.setText(AnnotatedString(activeSelection.text))
                        selectionState.clearSelection()
                    }
                )
            }
        }
    } else {
        AnimatedVisibility(
            visible = activeSelection != null,
            enter = fadeIn() + scaleIn(
                transformOrigin = TransformOrigin(0.5f, 1f),
                initialScale = 0.92f
            ),
            exit = fadeOut() + scaleOut(
                transformOrigin = TransformOrigin(0.5f, 1f),
                targetScale = 0.92f
            ),
            modifier = modifier
                .navigationBarsPadding()
                .padding(bottom = handleHeight + 16.dp)
                .graphicsLayer {
                    translationY = sheetTranslationYProvider()
                }
        ) {
            activeSelection?.let { selection ->
                val isHighlighted = selectionState.isSelectionHighlighted(selection)
                ContextualActionBubble(
                    selectedWord = selection.text,
                    isHighlighted = isHighlighted,
                    onHighlightClick = { selectionState.toggleHighlight(selection) },
                    onSaveClick = {
                        onSaveFragment(selection.text, selection.contextSentence)
                        selectionState.clearSelection()
                    },
                    onCopyClick = {
                        clipboardManager.setText(AnnotatedString(selection.text))
                        selectionState.clearSelection()
                    }
                )
            }
        }
    }
}

@Composable
private fun TappableAnnotatedParagraph(
    readerTextSize: ReaderTextSize,
    parsedParagraph: AnnotatedString,
    paragraphIndex: Int,
    activeRange: IntRange?,
    pinnedRanges: List<IntRange>,
    onRangeSelected: (start: Int, end: Int) -> Unit,
    onEmptyTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val paragraph = parsedParagraph.text
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val currentLayout by rememberUpdatedState(textLayoutResult)
    val currentActiveRange by rememberUpdatedState(activeRange)
    val currentOnRangeSelected by rememberUpdatedState(onRangeSelected)
    val currentOnEmptyTap by rememberUpdatedState(onEmptyTap)

    val pinnedBg = ReaderEditorialColors.Accent
    val pinnedFg = ReaderEditorialColors.OnAccent
    val activeBg = ReedTheme.colors.surfaceSoft
    val activeFg = ReedTheme.colors.textPrimary

    val annotatedText = remember(parsedParagraph, activeRange, pinnedRanges, pinnedBg, pinnedFg, activeBg, activeFg) {
        buildAnnotatedString {
            append(parsedParagraph)
            if (pinnedRanges.isNotEmpty()) {
                val pinnedStyle = SpanStyle(
                    background = pinnedBg,
                    color = pinnedFg
                )
                for (range in pinnedRanges) {
                    if (range.first >= 0 && range.last < paragraph.length && range.first <= range.last) {
                        addStyle(pinnedStyle, range.first, range.last + 1)
                    }
                }
            }
            if (activeRange != null &&
                activeRange.first >= 0 &&
                activeRange.last < paragraph.length &&
                activeRange.first <= activeRange.last
            ) {
                val activeStyle = SpanStyle(
                    background = activeBg,
                    color = activeFg,
                    textDecoration = TextDecoration.Underline
                )
                addStyle(activeStyle, activeRange.first, activeRange.last + 1)
            }
        }
    }

    var textBoxCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { textBoxCoordinates = it }
    ) {
        ReedText(
            text = annotatedText,
            style = ReedTheme.typography.bodyLarge.copy(
                fontSize = readerTextSize.fontSizeSp.sp,
                lineHeight = readerTextSize.lineHeightSp.sp
            ),
            color = ReaderEditorialColors.Accent,
            onTextLayout = { textLayoutResult = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reader_paragraph_$paragraphIndex")
                .pointerInput(paragraph) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val layout = currentLayout ?: return@awaitEachGesture
                        val touchSlop = viewConfiguration.touchSlop
                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis

                        var upChange: PointerInputChange? = null
                        var movedBeyondSlop = false
                        var finishedBeforeTimeout = false

                        withTimeoutOrNull(longPressTimeout) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) {
                                    finishedBeforeTimeout = true
                                    break
                                }
                                if (!change.pressed) {
                                    upChange = change
                                    finishedBeforeTimeout = true
                                    break
                                }
                                if ((change.position - down.position).getDistance() > touchSlop) {
                                    movedBeyondSlop = true
                                    finishedBeforeTimeout = true
                                    break
                                }
                            }
                        }

                        if (movedBeyondSlop) {
                            return@awaitEachGesture
                        }

                        if (finishedBeforeTimeout) {
                            val released = upChange
                            if (released != null && !released.isConsumed) {
                                val charIdx = resolveCharIndexAtPosition(layout, paragraph, released.position)
                                if (charIdx == null) {
                                    released.consume()
                                    currentOnEmptyTap()
                                } else {
                                    val tappedRange = expandToCodePoint(paragraph, charIdx)
                                    if (tappedRange == null) {
                                        released.consume()
                                        currentOnEmptyTap()
                                    } else {
                                        released.consume()
                                        val active = currentActiveRange
                                        when {
                                            active == null -> {
                                                currentOnRangeSelected(tappedRange.first, tappedRange.last)
                                            }
                                            tappedRange.first >= active.first && tappedRange.last <= active.last -> {
                                                if (active == tappedRange) {
                                                    currentOnEmptyTap()
                                                } else {
                                                    currentOnRangeSelected(tappedRange.first, tappedRange.last)
                                                }
                                            }
                                            else -> {
                                                val mergedStart = minOf(active.first, tappedRange.first)
                                                val mergedEnd = maxOf(active.last, tappedRange.last)
                                                currentOnRangeSelected(mergedStart, mergedEnd)
                                            }
                                        }
                                    }
                                }
                            }
                            return@awaitEachGesture
                        }

                        // Long-press activated: allow arbitrary character-by-character drag selection
                        val anchor = resolveCharIndexAtPosition(layout, paragraph, down.position)
                            ?: return@awaitEachGesture
                        var lastReported = expandToCodePoint(paragraph, anchor) ?: return@awaitEachGesture
                        currentOnRangeSelected(lastReported.first, lastReported.last)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            val focus = resolveDragFocusIndex(layout, paragraph, change.position) ?: continue
                            val nextRange = normalizeCharRange(paragraph, anchor, focus) ?: continue
                            if (nextRange != lastReported) {
                                lastReported = nextRange
                                currentOnRangeSelected(nextRange.first, nextRange.last)
                            }
                        }
                    }
                }
        )

        val layout = textLayoutResult
        if (layout != null &&
            activeRange != null &&
            activeRange.first in paragraph.indices &&
            activeRange.last in paragraph.indices
        ) {
            SelectionBoundaryHandle(
                paragraph = paragraph,
                layout = layout,
                charIndex = activeRange.first,
                fixedAnchorIndex = activeRange.last,
                isStartHandle = true,
                textBoxCoordinatesProvider = { textBoxCoordinates },
                onRangeUpdated = currentOnRangeSelected
            )
            SelectionBoundaryHandle(
                paragraph = paragraph,
                layout = layout,
                charIndex = activeRange.last,
                fixedAnchorIndex = activeRange.first,
                isStartHandle = false,
                textBoxCoordinatesProvider = { textBoxCoordinates },
                onRangeUpdated = currentOnRangeSelected
            )
        }
    }
}


@Composable
private fun ContextualActionBubble(
    selectedWord: String,
    isHighlighted: Boolean,
    onHighlightClick: () -> Unit,
    onSaveClick: () -> Unit,
    onCopyClick: () -> Unit
) {
    ReedSurface(
        shape = CircleShape,
        color = ReaderEditorialColors.Accent,
        border = BorderStroke(1.dp, ReaderEditorialColors.OnAccent.copy(alpha = 0.22f)),
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* consume click */ }
            .testTag("contextual_action_bubble")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BubbleActionButton(
                label = if (isHighlighted) {
                    stringResource(R.string.reader_action_unhighlight)
                } else {
                    stringResource(R.string.reader_action_highlight)
                },
                icon = ReedIcons.BorderColor,
                onClick = onHighlightClick,
                testTag = "bubble_action_highlight"
            )
            BubbleDivider()
            BubbleActionButton(
                label = stringResource(R.string.reader_action_save),
                icon = ReedIcons.BookmarkAdd,
                onClick = onSaveClick,
                testTag = "bubble_action_save"
            )
            BubbleDivider()
            BubbleActionButton(
                label = stringResource(R.string.reader_action_copy),
                icon = ReedIcons.ContentCopy,
                onClick = onCopyClick,
                testTag = "bubble_action_copy"
            )
        }
    }
}

@Composable
private fun BubbleActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ReedIcon(
            imageVector = icon,
            contentDescription = label,
            tint = ReaderEditorialColors.OnAccent,
            modifier = Modifier.size(16.dp)
        )
        ReedText(
            text = label,
            style = ReedTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = ReaderEditorialColors.OnAccent
        )
    }
}

@Composable
private fun BubbleDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(ReaderEditorialColors.OnAccent.copy(alpha = 0.2f))
    )
}

@Composable
private fun QuizBottomSheet(
    state: ReaderUiState.Success,
    expandedHeight: Dp,
    shouldComposeBody: Boolean,
    showDecorativeProgressBar: Boolean,
    canCompleteSession: Boolean,
    translationYProvider: () -> Float,
    onToggleSheet: () -> Unit,
    onSelectOption: (questionId: String, optionIndex: Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCompleteSession: () -> Unit,
    savedWords: Set<String> = emptySet(),
    onLongPressSentence: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val totalQuestions = state.questions.size
    val questionNumber = if (totalQuestions > 0) state.currentQuestionIndex + 1 else 0
    val question = state.currentQuestion
    val canGoPrevious = state.currentQuestionIndex > 0
    val canGoNext = state.currentQuestionIndex < state.questions.lastIndex

    ReedSurface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = ReaderEditorialColors.Accent,
        modifier = modifier
            .fillMaxWidth()
            .height(expandedHeight)
            .graphicsLayer {
                translationY = translationYProvider()
            }
            .testTag("quiz_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            QuizSheetHeader(
                questionNumber = questionNumber,
                totalQuestions = totalQuestions,
                isExpanded = state.isSheetExpanded,
                onToggleSheet = onToggleSheet
            )

            if (showDecorativeProgressBar && totalQuestions > 0 && isNewYearDecorEnabled()) {
                val sheetGold = if (ReedTheme.colors.isDark) FestiveGoldCrispCream else FestiveGoldWarmCharcoal
                val trackGold = ReaderEditorialColors.OnAccent.copy(alpha = 0.16f)
                val quizFraction = (questionNumber.toFloat() / totalQuestions.toFloat()).coerceIn(0f, 1f)
                val tipStarPath = remember { Path() }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(10.dp)
                ) {
                    val y = size.height * 0.5f
                    val barPx = 2.dp.toPx()
                    drawLine(
                        color = trackGold,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = barPx,
                        cap = StrokeCap.Round
                    )
                    if (quizFraction > 0f && size.width > 0f) {
                        val endX = size.width * quizFraction
                        drawLine(
                            color = sheetGold,
                            start = Offset(0f, y),
                            end = Offset(endX, y),
                            strokeWidth = barPx,
                            cap = StrokeCap.Round
                        )
                        val r = 4.dp.toPx()
                        val starX = endX.coerceIn(r, (size.width - r).coerceAtLeast(r))
                        buildFourPointStarGeometry(
                            path = tipStarPath,
                            cx = starX,
                            cy = y,
                            outerRadius = r,
                            innerRadius = r * 0.28f
                        )
                        drawPath(path = tipStarPath, color = sheetGold, style = Fill)
                    }
                }
            }

            if (question != null) {
                QuestionNavigationRow(
                    categoryLabel = stringResource(com.example.ui.common.questionTypeLabelRes(question.type)),
                    canGoPrevious = canGoPrevious,
                    canGoNext = canGoNext,
                    onPrevious = onPrevious,
                    onNext = onNext
                )

                if (shouldComposeBody) {
                    ExpandedQuestionBody(
                        question = question,
                        preParsedQuestionText = state.parsedQuestionTexts[question.id],
                        preParsedOptionTexts = state.parsedOptionTexts[question.id],
                        selectedOption = state.selectedAnswers[question.id],
                        canGoNext = canGoNext,
                        canCompleteSession = canCompleteSession,
                        onSelectOption = { idx -> onSelectOption(question.id, idx) },
                        onCompleteSession = onCompleteSession,
                        savedWords = savedWords,
                        onLongPressSentence = onLongPressSentence,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizSheetHeader(
    questionNumber: Int,
    totalQuestions: Int,
    isExpanded: Boolean,
    onToggleSheet: () -> Unit
) {
    val headerLabel = if (totalQuestions > 0) {
        stringResource(R.string.common_question_of_total, questionNumber, totalQuestions)
    } else {
        stringResource(R.string.reader_questions_progress, 0, 0)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onToggleSheet)
            .padding(horizontal = 20.dp)
            .testTag("quiz_sheet_handle"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReedText(
            text = headerLabel,
            style = ReedTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold
            ),
            color = ReaderEditorialColors.OnAccent,
            modifier = Modifier.testTag("quiz_question_counter")
        )

        ReedIcon(
            imageVector = if (isExpanded) {
                Icons.Default.KeyboardArrowDown
            } else {
                Icons.Default.KeyboardArrowUp
            },
            contentDescription = if (isExpanded) {
                stringResource(R.string.reader_collapse_questions)
            } else {
                stringResource(R.string.reader_expand_questions)
            },
            tint = ReaderEditorialColors.OnAccent
        )
    }
}

@Composable
private fun QuestionNavigationRow(
    categoryLabel: String,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val activeBg = ReaderEditorialColors.OnAccent
    val activeFg = ReaderEditorialColors.Accent
    val prevSurfaceBg = ReaderEditorialColors.SheetOptionSurface
    val disabledBg = remember(prevSurfaceBg) { prevSurfaceBg.copy(alpha = 0.55f) }
    val disabledContent = remember(activeBg) { activeBg.copy(alpha = 0.35f) }
    val badgeBg = remember(activeBg) { activeBg.copy(alpha = 0.14f) }
    val subtleBorder = remember(activeBg) { BorderStroke(1.dp, activeBg.copy(alpha = 0.28f)) }
    val disabledBorder = remember(activeBg) { BorderStroke(1.dp, activeBg.copy(alpha = 0.14f)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReedSurface(
            onClick = onPrevious,
            enabled = canGoPrevious,
            shape = CircleShape,
            color = if (canGoPrevious) prevSurfaceBg else disabledBg,
            border = if (canGoPrevious) subtleBorder else disabledBorder,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("quiz_prev_btn")
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.reader_previous_desc),
                    tint = if (canGoPrevious) activeBg else disabledContent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                ReedText(
                    text = stringResource(R.string.reader_prev),
                    style = ReedTheme.typography.labelLarge,
                    color = if (canGoPrevious) activeBg else disabledContent
                )
            }
        }

        ReedSurface(
            shape = CircleShape,
            color = badgeBg,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 8.dp)
        ) {
            ReedText(
                text = categoryLabel,
                style = ReedTheme.typography.labelSmall,
                color = activeBg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }

        ReedSurface(
            onClick = onNext,
            enabled = canGoNext,
            shape = CircleShape,
            color = if (canGoNext) activeBg else disabledBg,
            border = if (canGoNext) null else disabledBorder,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("quiz_next_btn")
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                ReedText(
                    text = stringResource(R.string.reader_next),
                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (canGoNext) activeFg else disabledContent
                )
                Spacer(modifier = Modifier.width(6.dp))
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.reader_next),
                    tint = if (canGoNext) activeFg else disabledContent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpandedQuestionBody(
    question: Question,
    preParsedQuestionText: AnnotatedString? = null,
    preParsedOptionTexts: List<AnnotatedString>? = null,
    selectedOption: Int?,
    canGoNext: Boolean,
    canCompleteSession: Boolean,
    onSelectOption: (Int) -> Unit,
    onCompleteSession: () -> Unit,
    savedWords: Set<String> = emptySet(),
    onLongPressSentence: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(question.id) {
        scrollState.scrollTo(0)
    }
    val haptic = LocalHapticFeedback.current

    val selectedBg = ReaderEditorialColors.OnAccent
    val selectedFg = ReaderEditorialColors.Accent
    val unselectedBg = ReaderEditorialColors.SheetOptionSurface
    val unselectedIndexFg = remember(selectedBg) { selectedBg.copy(alpha = 0.65f) }
    val selectedBorder = remember(selectedBg) { BorderStroke(1.dp, selectedBg) }
    val unselectedBorder = remember(selectedBg) { BorderStroke(1.dp, selectedBg.copy(alpha = 0.2f)) }
    val darkHighlightBg = remember(selectedBg) { selectedBg.copy(alpha = 0.22f) }
    val lightHighlightBg = remember(selectedFg) { selectedFg.copy(alpha = 0.16f) }

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp)
    ) {
        val rawQuestionText = preParsedQuestionText ?: remember(question.text) {
            parseEditorialMarkup(question.text)
        }
        val formattedQuestionText = remember(rawQuestionText, savedWords, darkHighlightBg) {
            annotateSavedWords(
                parsed = rawQuestionText,
                savedWords = savedWords,
                highlightBg = darkHighlightBg
            )
        }
        ReedText(
            text = formattedQuestionText,
            style = ReedTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                lineHeight = 22.sp
            ),
            color = selectedBg,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressSentence(rawQuestionText.text)
                    }
                )
                .padding(vertical = 8.dp)
                .testTag("quiz_question_stem")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            question.options.forEachIndexed { index, optionText ->
                key(index) {
                    QuizOptionItem(
                        index = index,
                        optionText = optionText,
                        preParsedOptionText = preParsedOptionTexts?.getOrNull(index),
                        isSelected = selectedOption == index,
                        savedWords = savedWords,
                        darkHighlightBg = darkHighlightBg,
                        lightHighlightBg = lightHighlightBg,
                        selectedBg = selectedBg,
                        selectedFg = selectedFg,
                        unselectedBg = unselectedBg,
                        unselectedIndexFg = unselectedIndexFg,
                        selectedBorder = selectedBorder,
                        unselectedBorder = unselectedBorder,
                        onSelectOption = onSelectOption,
                        onLongPressOption = { sentence ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressSentence(sentence)
                        }
                    )
                }
            }
        }

        if (!canGoNext) {
            Spacer(modifier = Modifier.height(12.dp))
            ReedSurface(
                onClick = onCompleteSession,
                enabled = canCompleteSession,
                shape = CircleShape,
                color = selectedBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("quiz_complete_session_btn")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ReedText(
                        text = stringResource(R.string.reader_complete_session),
                        style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = selectedFg
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizOptionItem(
    index: Int,
    optionText: String,
    preParsedOptionText: AnnotatedString? = null,
    isSelected: Boolean,
    savedWords: Set<String> = emptySet(),
    darkHighlightBg: Color,
    lightHighlightBg: Color,
    selectedBg: Color,
    selectedFg: Color,
    unselectedBg: Color,
    unselectedIndexFg: Color,
    selectedBorder: BorderStroke,
    unselectedBorder: BorderStroke,
    onSelectOption: (Int) -> Unit,
    onLongPressOption: (String) -> Unit
) {
    val rawOptionText = preParsedOptionText ?: remember(optionText) {
        parseEditorialMarkup(optionText)
    }
    val highlightBg = if (isSelected) lightHighlightBg else darkHighlightBg
    val formattedOptionText = remember(rawOptionText, savedWords, highlightBg) {
        annotateSavedWords(
            parsed = rawOptionText,
            savedWords = savedWords,
            highlightBg = highlightBg
        )
    }
    ReedSurface(
        onClick = { onSelectOption(index) },
        onLongClick = { onLongPressOption(rawOptionText.text) },
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) selectedBg else unselectedBg,
        border = if (isSelected) selectedBorder else unselectedBorder,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag("quiz_option_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedText(
                text = "${index + 1}.",
                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (isSelected) selectedFg else unselectedIndexFg
            )
            Spacer(modifier = Modifier.width(10.dp))
            ReedText(
                text = formattedOptionText,
                style = ReedTheme.typography.bodyMedium,
                color = if (isSelected) selectedFg else selectedBg
            )
        }
    }
}
