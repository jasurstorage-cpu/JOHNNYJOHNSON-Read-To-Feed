package com.example.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.Vocabulary
import com.example.ui.common.DateFormatUtil
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.history.ArticleFilter
import com.example.ui.history.HistoryViewModel
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Multi-column 10-foot Android TV History grid with filter pills and pagination.
 */
@Composable
fun TvHistoryScreen(
    viewModel: HistoryViewModel,
    onBackClick: () -> Unit,
    onReadingClick: (com.example.domain.model.ReadingSummary) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val filterFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { filterFocus.requestFocus() }
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_history_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_nav_history),
            subtitle = "${state.items.size}",
            onBackClick = onBackClick,
            trailing = {
                TvChip(
                    label = stringResource(R.string.filter_all),
                    selected = state.filter == ArticleFilter.ALL,
                    onClick = { viewModel.setFilter(ArticleFilter.ALL) },
                    focusRequester = filterFocus
                )
                TvChip(
                    label = stringResource(R.string.filter_pinned),
                    selected = state.filter == ArticleFilter.PINNED,
                    onClick = { viewModel.setFilter(ArticleFilter.PINNED) }
                )
            }
        )

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ReedCircularProgressIndicator(color = tvPalette.gold, strokeWidth = 3.dp)
            }
        } else if (state.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(metrics.safeHorizontal),
                contentAlignment = Alignment.Center
            ) {
                TvEmptyPanel(
                    title = stringResource(R.string.tv_nav_history),
                    message = stringResource(R.string.home_to_read_empty)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(metrics.historyGridColumns),
                verticalArrangement = Arrangement.spacedBy(metrics.contentGap),
                horizontalArrangement = Arrangement.spacedBy(metrics.contentGap),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp)
            ) {
                items(state.items, key = { it.id }) { summary ->
                    val dateLabel = remember(summary.createdAt) {
                        DateFormatUtil.formatEditorialDate(summary.createdAt)
                    }
                    TvFocusableCard(
                        onClick = { onReadingClick(summary) },
                        shape = RoundedCornerShape(metrics.cardRadius),
                        containerColor = tvPalette.panelSurface,
                        screenKey = "tv_history",
                        itemKey = summary.id,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(152.dp)
                            .testTag("tv_history_card_${summary.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ReedText(
                                    text = summary.level.displayName,
                                    style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tvPalette.gold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (summary.isPinned) {
                                        ReedText(
                                            text = "★",
                                            style = ReedTheme.typography.labelSmall,
                                            color = tvPalette.gold
                                        )
                                    }
                                    if (summary.isCompleted && summary.score != null) {
                                        ReedText(
                                            text = "${summary.score}/${summary.totalQuestions}",
                                            style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = tvPalette.correct
                                        )
                                    }
                                }
                            }
                            TvKoreanText(
                                text = summary.title.ifBlank { summary.topic },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2
                            )
                            ReedText(
                                text = "$dateLabel · ${summary.answeredCount}/${summary.totalQuestions}",
                                style = ReedTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (state.hasMore) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TvActionButton(
                        label = stringResource(R.string.tv_next),
                        isPrimary = false,
                        onClick = viewModel::loadNextPage
                    )
                }
            }
        }
    }
}

/**
 * Side-by-side 10-foot Android TV History Detail screen: passage left, answers & explanations right.
 */
@Composable
fun TvHistoryDetailScreen(
    reading: Reading,
    questions: List<Question>,
    selectedAnswers: Map<String, Int>,
    savedVocabulary: List<Vocabulary>,
    parsedParagraphs: List<AnnotatedString>,
    needsAgent2Analysis: Boolean,
    isAnalyzing: Boolean,
    onAnalyzeClick: () -> Unit,
    onBackClick: () -> Unit,
    onReadAgainClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDeleteArticle: (deleteLinkedWords: Boolean) -> Unit
) {
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    var showDeleteDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBackClick)

    val correctCount = remember(questions, selectedAnswers) {
        questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_history_detail_screen")
    ) {
        TvTopBar(
            title = reading.title.ifBlank { reading.topic },
            subtitle = "${reading.level.displayName} · $correctCount/${questions.size} · ${savedVocabulary.size} words",
            onBackClick = onBackClick,
            trailing = {
                TvActionButton(
                    label = if (reading.isPinned) "★" else "☆",
                    isPrimary = false,
                    height = 42.dp,
                    onClick = onTogglePin
                )
                if (needsAgent2Analysis && !isAnalyzing) {
                    TvActionButton(
                        label = stringResource(R.string.history_detail_analyze_offer_cta),
                        isPrimary = false,
                        height = 42.dp,
                        onClick = onAnalyzeClick
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.delete_article_confirm),
                    isPrimary = false,
                    height = 42.dp,
                    contentColorOverride = tvPalette.wrong,
                    onClick = { showDeleteDialog = true }
                )
                TvActionButton(
                    label = stringResource(R.string.history_detail_read_again),
                    isPrimary = true,
                    height = 42.dp,
                    onClick = onReadAgainClick
                )
            }
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            TvScrollablePane(
                scrollState = rememberScrollState(),
                hintLabel = stringResource(R.string.tv_hint_scroll),
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight()
            ) {
                if (parsedParagraphs.isNotEmpty()) {
                    parsedParagraphs.forEach { p -> TvKoreanText(text = p) }
                } else {
                    TvKoreanText(text = parseEditorialMarkup(reading.passage))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(questions, key = { _, q -> q.id }) { idx, q ->
                    val picked = selectedAnswers[q.id]
                    val isCorrect = picked == q.correctAnswer
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isCorrect) tvPalette.correctBg else tvPalette.wrongBg,
                                RoundedCornerShape(12.dp)
                            )
                            .border(
                                1.dp,
                                if (isCorrect) tvPalette.correct.copy(alpha = 0.45f) else tvPalette.wrong.copy(alpha = 0.45f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReedText(
                            text = "${stringResource(R.string.tv_question_label)} ${idx + 1} · ✓ ${q.correctAnswer + 1}",
                            style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isCorrect) tvPalette.correct else tvPalette.wrong
                        )
                        TvKoreanText(
                            text = parseEditorialMarkup(q.text),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (q.explanation.isNotBlank()) {
                            ReedText(
                                text = q.explanation,
                                style = ReedTheme.typography.bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        TvDialogFrame(
            title = stringResource(R.string.delete_article_dialog_title),
            subtitle = reading.title.ifBlank { reading.topic },
            onDismiss = { showDeleteDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TvActionButton(
                    label = stringResource(R.string.common_cancel),
                    isPrimary = false,
                    onClick = { showDeleteDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TvActionButton(
                    label = stringResource(R.string.delete_article_confirm),
                    isPrimary = true,
                    containerOverride = tvPalette.wrong,
                    onClick = {
                        showDeleteDialog = false
                        onDeleteArticle(false)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
