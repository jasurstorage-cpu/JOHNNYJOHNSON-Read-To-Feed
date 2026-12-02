package com.example.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.Question
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

private object ReaderEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val CharcoalSurface: Color @Composable get() = ReedTheme.colors.sheetOptionSurface
    val PureWhite: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.borderStrong
}

private data class WordSelection(
    val paragraphIndex: Int,
    val start: Int,
    val end: Int,
    val word: String,
    val contextSentence: String
)

@Composable
fun ReaderQuizScreen(
    viewModel: ReaderViewModel,
    onBackClick: () -> Unit,
    onCompleteSession: () -> Unit = {},
    onWordTap: (word: String, contextSentence: String) -> Unit = { _, _ -> }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current

    var activeSelection by remember { mutableStateOf<WordSelection?>(null) }
    var pinnedHighlights by remember { mutableStateOf<Map<Int, List<IntRange>>>(emptyMap()) }

    BackHandler {
        if (activeSelection != null) {
            activeSelection = null
        } else {
            onBackClick()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ReaderEditorialColors.Background)
            .pointerInput(Unit) {
                detectTapGestures {
                    activeSelection = null
                }
            }
    ) {
        val density = LocalDensity.current
        val collapsedSheetHeight = 76.dp
        val expandedSheetHeight = maxHeight * 0.56f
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
                        color = ReaderEditorialColors.CharcoalBlack,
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
                        color = ReaderEditorialColors.MutedGray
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

                val paragraphs = remember(state.reading.passage) {
                    state.reading.passage.split("\n").filter { it.isNotBlank() }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ReedIconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("reader_back_button")
                        ) {
                            ReedIcon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                                tint = ReaderEditorialColors.CharcoalBlack
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                                        color = ReaderEditorialColors.CharcoalBlack,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            ReedSurface(
                                shape = CircleShape,
                                color = ReaderEditorialColors.CardWhite,
                                border = BorderStroke(1.dp, ReaderEditorialColors.GraphiteBorder)
                            ) {
                                ReedText(
                                    text = state.reading.level.displayName,
                                    style = ReedTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = ReaderEditorialColors.CharcoalBlack,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (isScrolled) {
                        ReedDivider(color = ReaderEditorialColors.GraphiteBorder)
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
                                color = ReaderEditorialColors.CardWhite,
                                border = BorderStroke(1.dp, ReaderEditorialColors.GraphiteBorder),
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
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 30.sp
                                        ),
                                        color = ReaderEditorialColors.CharcoalBlack
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    ReedText(
                                        text = state.reading.topic,
                                        style = ReedTheme.typography.bodySmall,
                                        color = ReaderEditorialColors.MutedGray
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = paragraphs,
                            key = { index, _ -> "paragraph_$index" },
                            contentType = { _, _ -> "paragraph" }
                        ) { index, paragraph ->
                            val isLast = index == paragraphs.lastIndex
                            val activeRange = activeSelection?.takeIf { it.paragraphIndex == index }?.let {
                                it.start..it.end
                            }
                            val pinnedForParagraph = pinnedHighlights[index].orEmpty()

                            ReedSurface(
                                shape = if (isLast) {
                                    RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
                                } else {
                                    RoundedCornerShape(16.dp)
                                },
                                color = ReaderEditorialColors.CardWhite,
                                border = BorderStroke(1.dp, ReaderEditorialColors.GraphiteBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TappableAnnotatedParagraph(
                                    paragraph = paragraph,
                                    activeRange = activeRange,
                                    pinnedRanges = pinnedForParagraph,
                                    onWordSelected = { start, end, word ->
                                        activeSelection = WordSelection(
                                            paragraphIndex = index,
                                            start = start,
                                            end = end,
                                            word = word,
                                            contextSentence = paragraph
                                        )
                                        onWordTap(word, paragraph)
                                    },
                                    onEmptyTap = { activeSelection = null },
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
                                )
                            }
                        }
                    }
                }

                if (reducedMotion) {
                    if (activeSelection != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = collapsedSheetHeight + 16.dp)
                                .graphicsLayer {
                                    translationY = -(sheetProgress * maxTranslationPx)
                                }
                        ) {
                            activeSelection?.let { selection ->
                                val currentPinned = pinnedHighlights[selection.paragraphIndex].orEmpty()
                                val targetRange = selection.start..selection.end
                                val isAlreadyHighlighted = currentPinned.contains(targetRange)

                                ContextualActionBubble(
                                    selectedWord = selection.word,
                                    isHighlighted = isAlreadyHighlighted,
                                    onHighlightClick = {
                                        val updatedList = if (isAlreadyHighlighted) {
                                            currentPinned.filterNot { it.first == targetRange.first && it.last == targetRange.last }
                                        } else {
                                            currentPinned.plusElement(targetRange)
                                        }
                                        pinnedHighlights = pinnedHighlights + (selection.paragraphIndex to updatedList)
                                        activeSelection = null
                                    },
                                    onSaveClick = {
                                        viewModel.saveWordToVocabulary(
                                            word = selection.word,
                                            contextSentence = selection.contextSentence
                                        )
                                        activeSelection = null
                                    },
                                    onCopyClick = {
                                        clipboardManager.setText(AnnotatedString(selection.word))
                                        activeSelection = null
                                    }
                                )
                            }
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
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = collapsedSheetHeight + 16.dp)
                            .graphicsLayer {
                                translationY = -(sheetProgress * maxTranslationPx)
                            }
                    ) {
                        activeSelection?.let { selection ->
                            val currentPinned = pinnedHighlights[selection.paragraphIndex].orEmpty()
                            val targetRange = selection.start..selection.end
                            val isAlreadyHighlighted = currentPinned.contains(targetRange)

                            ContextualActionBubble(
                                selectedWord = selection.word,
                                isHighlighted = isAlreadyHighlighted,
                                onHighlightClick = {
                                    val updatedList = if (isAlreadyHighlighted) {
                                        currentPinned.filterNot { it.first == targetRange.first && it.last == targetRange.last }
                                    } else {
                                        currentPinned.plusElement(targetRange)
                                    }
                                    pinnedHighlights = pinnedHighlights + (selection.paragraphIndex to updatedList)
                                    activeSelection = null
                                },
                                onSaveClick = {
                                    viewModel.saveWordToVocabulary(
                                        word = selection.word,
                                        contextSentence = selection.contextSentence
                                    )
                                    activeSelection = null
                                },
                                onCopyClick = {
                                    clipboardManager.setText(AnnotatedString(selection.word))
                                    activeSelection = null
                                }
                            )
                        }
                    }
                }

                // GPU-only translationY via graphicsLayer
                QuizBottomSheet(
                    state = state,
                    expandedHeight = expandedSheetHeight,
                    translationYProvider = { (1f - sheetProgress) * maxTranslationPx },
                    onToggleSheet = {
                        activeSelection = null
                        viewModel.toggleSheet()
                    },
                    onSelectOption = { qId, optIdx -> viewModel.selectAnswer(qId, optIdx) },
                    onPrevious = viewModel::previousQuestion,
                    onNext = viewModel::nextQuestion,
                    onCompleteSession = onCompleteSession,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
private fun TappableAnnotatedParagraph(
    paragraph: String,
    activeRange: IntRange?,
    pinnedRanges: List<IntRange>,
    onWordSelected: (start: Int, end: Int, word: String) -> Unit,
    onEmptyTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val pinnedBg = ReaderEditorialColors.CharcoalBlack
    val pinnedFg = ReaderEditorialColors.PureWhite
    val activeBg = ReaderEditorialColors.GraphiteBorder
    val activeFg = ReaderEditorialColors.CharcoalBlack

    val annotatedText = remember(paragraph, activeRange, pinnedRanges, pinnedBg, pinnedFg, activeBg, activeFg) {
        buildAnnotatedString {
            append(paragraph)
            val pinnedStyle = SpanStyle(
                background = pinnedBg,
                color = pinnedFg
            )
            val activeStyle = SpanStyle(
                background = activeBg,
                color = activeFg,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
            )
            pinnedRanges.forEach { range ->
                if (range.first >= 0 && range.last < paragraph.length) {
                    addStyle(pinnedStyle, range.first, range.last + 1)
                }
            }
            if (activeRange != null && activeRange.first >= 0 && activeRange.last < paragraph.length) {
                addStyle(activeStyle, activeRange.first, activeRange.last + 1)
            }
        }
    }

    ReedText(
        text = annotatedText,
        style = ReedTheme.typography.bodyLarge.copy(
            fontSize = 17.sp,
            lineHeight = 28.sp
        ),
        color = ReaderEditorialColors.CharcoalBlack,
        onTextLayout = { textLayoutResult = it },
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(paragraph, activeRange) {
                detectTapGestures { offset ->
                    val layout = textLayoutResult ?: return@detectTapGestures
                    val charOffset = layout.getOffsetForPosition(offset)
                    val bounds = findWordBounds(paragraph, charOffset)
                    if (bounds != null) {
                        // If a selection already exists in this paragraph, tapping another word extends the phrase range
                        val finalStart = if (activeRange != null) minOf(activeRange.first, bounds.first) else bounds.first
                        val finalEnd = if (activeRange != null) maxOf(activeRange.last, bounds.last) else bounds.last
                        val phrase = paragraph.substring(finalStart, finalEnd + 1)
                        onWordSelected(finalStart, finalEnd, phrase)
                    } else {
                        onEmptyTap()
                    }
                }
            }
    )
}

private fun findWordBounds(text: String, offset: Int): IntRange? {
    if (text.isEmpty() || offset !in text.indices) return null
    if (!text[offset].isLetterOrDigit()) return null

    var start = offset
    while (start > 0 && text[start - 1].isLetterOrDigit()) {
        start--
    }
    var end = offset
    while (end < text.lastIndex && text[end + 1].isLetterOrDigit()) {
        end++
    }
    return start..end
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
        color = ReaderEditorialColors.CharcoalBlack,
        border = BorderStroke(1.dp, ReaderEditorialColors.PureWhite.copy(alpha = 0.22f)),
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
                icon = Icons.Default.BorderColor,
                onClick = onHighlightClick,
                testTag = "bubble_action_highlight"
            )
            BubbleDivider()
            BubbleActionButton(
                label = stringResource(R.string.reader_action_save),
                icon = Icons.Default.BookmarkAdd,
                onClick = onSaveClick,
                testTag = "bubble_action_save"
            )
            BubbleDivider()
            BubbleActionButton(
                label = stringResource(R.string.reader_action_copy),
                icon = Icons.Default.ContentCopy,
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
            tint = ReaderEditorialColors.PureWhite,
            modifier = Modifier.size(16.dp)
        )
        ReedText(
            text = label,
            style = ReedTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = ReaderEditorialColors.PureWhite
        )
    }
}

@Composable
private fun BubbleDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(ReaderEditorialColors.PureWhite.copy(alpha = 0.2f))
    )
}

@Composable
private fun QuizBottomSheet(
    state: ReaderUiState.Success,
    expandedHeight: Dp,
    translationYProvider: () -> Float,
    onToggleSheet: () -> Unit,
    onSelectOption: (questionId: String, optionIndex: Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCompleteSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = ReaderEditorialColors.CharcoalBlack,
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
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clickable(onClick = onToggleSheet)
                    .padding(horizontal = 24.dp)
                    .testTag("quiz_sheet_handle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = stringResource(
                        R.string.reader_questions_progress,
                        state.answeredCount,
                        state.questions.size
                    ),
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = ReaderEditorialColors.PureWhite
                )

                ReedIcon(
                    imageVector = if (state.isSheetExpanded) {
                        Icons.Default.KeyboardArrowDown
                    } else {
                        Icons.Default.KeyboardArrowUp
                    },
                    contentDescription = if (state.isSheetExpanded) {
                        stringResource(R.string.reader_collapse_questions)
                    } else {
                        stringResource(R.string.reader_expand_questions)
                    },
                    tint = ReaderEditorialColors.PureWhite
                )
            }

            val question = state.currentQuestion
            if (question != null) {
                ExpandedQuestionContent(
                    question = question,
                    questionNumber = state.currentQuestionIndex + 1,
                    totalQuestions = state.questions.size,
                    selectedOption = state.selectedAnswers[question.id],
                    onSelectOption = { idx -> onSelectOption(question.id, idx) },
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onCompleteSession = onCompleteSession,
                    canGoPrevious = state.currentQuestionIndex > 0,
                    canGoNext = state.currentQuestionIndex < state.questions.lastIndex
                )
            }
        }
    }
}

@Composable
private fun ExpandedQuestionContent(
    question: Question,
    questionNumber: Int,
    totalQuestions: Int,
    selectedOption: Int?,
    onSelectOption: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCompleteSession: () -> Unit,
    canGoPrevious: Boolean,
    canGoNext: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedText(
                text = stringResource(R.string.common_question_of_total, questionNumber, totalQuestions),
                style = ReedTheme.typography.labelLarge,
                color = ReaderEditorialColors.PureWhite.copy(alpha = 0.65f)
            )

            ReedSurface(
                shape = CircleShape,
                color = ReaderEditorialColors.PureWhite.copy(alpha = 0.14f)
            ) {
                ReedText(
                    text = question.type.categoryNameKo,
                    style = ReedTheme.typography.labelSmall,
                    color = ReaderEditorialColors.PureWhite,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        ReedText(
            text = question.text,
            style = ReedTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                lineHeight = 24.sp
            ),
            color = ReaderEditorialColors.PureWhite
        )

        Spacer(modifier = Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            question.options.forEachIndexed { index, optionText ->
                val isSelected = selectedOption == index
                ReedSurface(
                    onClick = { onSelectOption(index) },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) ReaderEditorialColors.PureWhite else ReaderEditorialColors.CharcoalSurface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) ReaderEditorialColors.PureWhite else ReaderEditorialColors.PureWhite.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quiz_option_$index")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = "${index + 1}.",
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelected) ReaderEditorialColors.CharcoalBlack else ReaderEditorialColors.PureWhite.copy(alpha = 0.65f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        ReedText(
                            text = optionText,
                            style = ReedTheme.typography.bodyMedium,
                            color = if (isSelected) ReaderEditorialColors.CharcoalBlack else ReaderEditorialColors.PureWhite
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedSurface(
                onClick = onPrevious,
                enabled = canGoPrevious,
                shape = CircleShape,
                color = ReaderEditorialColors.CharcoalSurface,
                modifier = Modifier.testTag("quiz_prev_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.reader_previous_desc),
                        tint = if (canGoPrevious) ReaderEditorialColors.PureWhite else ReaderEditorialColors.PureWhite.copy(alpha = 0.3f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    ReedText(
                        text = stringResource(R.string.reader_prev),
                        style = ReedTheme.typography.labelLarge,
                        color = if (canGoPrevious) ReaderEditorialColors.PureWhite else ReaderEditorialColors.PureWhite.copy(alpha = 0.3f)
                    )
                }
            }

            if (canGoNext) {
                ReedSurface(
                    onClick = onNext,
                    shape = CircleShape,
                    color = ReaderEditorialColors.PureWhite,
                    modifier = Modifier.testTag("quiz_next_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = stringResource(R.string.reader_next),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = ReaderEditorialColors.CharcoalBlack
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        ReedIcon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.reader_next),
                            tint = ReaderEditorialColors.CharcoalBlack,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                ReedSurface(
                    onClick = onCompleteSession,
                    shape = CircleShape,
                    color = ReaderEditorialColors.PureWhite,
                    modifier = Modifier.testTag("quiz_complete_session_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = stringResource(R.string.reader_complete_session),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = ReaderEditorialColors.CharcoalBlack
                        )
                    }
                }
            }
        }
    }
}
