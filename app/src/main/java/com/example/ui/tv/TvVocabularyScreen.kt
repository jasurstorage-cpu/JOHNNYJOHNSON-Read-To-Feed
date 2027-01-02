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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.flashcards.FlashcardNormalizer
import com.example.domain.flashcards.FlashcardStatus
import com.example.domain.model.Vocabulary
import com.example.ui.saved.SavedArticleFilter
import com.example.ui.saved.SavedVocabViewMode
import com.example.ui.saved.SavedVocabularyViewModel
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Dedicated Android TV Vocabulary screen using a two-pane Master-Detail layout.
 * Left pane picks view mode, filters, search, or article group; right pane shows crisp 10-foot word cards.
 */
@Composable
fun TvVocabularyScreen(
    viewModel: SavedVocabularyViewModel,
    onBackClick: () -> Unit,
    dueFlashcardCount: Int,
    onStudyCardsClick: () -> Unit,
    onTriageClick: () -> Unit = {}
) {
    val state by viewModel.savedScreenState.collectAsStateWithLifecycle()
    val statusByKey by viewModel.flashcardStatusByKey.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors

    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var activeWordAction by remember { mutableStateOf<Pair<Vocabulary, String>?>(null) }
    val initialFocus = remember { FocusRequester() }

    LaunchedEffect(state.groups) {
        if (selectedGroupId == null || state.groups.none { it.groupId == selectedGroupId }) {
            selectedGroupId = state.groups.firstOrNull()?.groupId
        }
    }
    LaunchedEffect(Unit) {
        runCatching { initialFocus.requestFocus() }
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_vocabulary_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_nav_vocabulary),
            subtitle = "${state.totalSavedWordsCount} · ${state.activeCardsCount} cards",
            onBackClick = onBackClick,
            trailing = {
                TvActionButton(
                    label = if (state.searchQuery.isBlank()) {
                        stringResource(R.string.tv_search)
                    } else {
                        "\"${state.searchQuery}\""
                    },
                    isPrimary = false,
                    height = 42.dp,
                    onClick = { showSearchDialog = true },
                    focusRequester = initialFocus,
                    modifier = Modifier.testTag("tv_vocab_search_btn")
                )
                TvActionButton(
                    label = stringResource(R.string.tv_triage_inbox),
                    isPrimary = false,
                    height = 42.dp,
                    onClick = onTriageClick
                )
                TvActionButton(
                    label = if (dueFlashcardCount > 0) {
                        "${stringResource(R.string.tv_nav_flashcards)} ($dueFlashcardCount)"
                    } else {
                        stringResource(R.string.tv_nav_flashcards)
                    },
                    isPrimary = true,
                    height = 42.dp,
                    onClick = onStudyCardsClick,
                    modifier = Modifier.testTag("tv_vocab_study_btn")
                )
            }
        )

        // Filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvChip(
                label = stringResource(R.string.saved_view_by_article),
                selected = state.viewMode == SavedVocabViewMode.BY_ARTICLE,
                onClick = { viewModel.setViewMode(SavedVocabViewMode.BY_ARTICLE) }
            )
            TvChip(
                label = stringResource(R.string.saved_view_all_words),
                selected = state.viewMode == SavedVocabViewMode.ALL_WORDS,
                onClick = { viewModel.setViewMode(SavedVocabViewMode.ALL_WORDS) }
            )
            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
            TvChip(
                label = stringResource(R.string.filter_all),
                selected = state.filter == SavedArticleFilter.ALL,
                onClick = { viewModel.setFilter(SavedArticleFilter.ALL) }
            )
            TvChip(
                label = stringResource(R.string.filter_pinned),
                selected = state.filter == SavedArticleFilter.PINNED,
                onClick = { viewModel.setFilter(SavedArticleFilter.PINNED) }
            )
            TvChip(
                label = stringResource(R.string.saved_filter_in_cards),
                selected = state.filter == SavedArticleFilter.IN_CARDS,
                onClick = { viewModel.setFilter(SavedArticleFilter.IN_CARDS) }
            )
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ReedCircularProgressIndicator(color = tvPalette.gold, strokeWidth = 3.dp)
            }
        } else if (state.groups.isEmpty() && state.allWordRows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(metrics.safeHorizontal),
                contentAlignment = Alignment.Center
            ) {
                TvEmptyPanel(
                    title = stringResource(R.string.tv_nav_vocabulary),
                    message = stringResource(R.string.tv_feature_tv_csv_note)
                )
            }
        } else if (state.viewMode == SavedVocabViewMode.ALL_WORDS) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.allWordRows, key = { it.vocab.id }) { row ->
                    val status = statusByKey[FlashcardNormalizer.normalize(row.vocab.word)]?.status
                    TvVocabWordRow(
                        vocab = row.vocab,
                        articleTitle = row.articleTitle,
                        cardStatus = status,
                        onClick = { activeWordAction = row.vocab to row.articleTitle.orEmpty() }
                    )
                }
            }
        } else {
            val activeGroup = state.groups.firstOrNull { it.groupId == selectedGroupId }
                ?: state.groups.firstOrNull()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Left master list of articles
                LazyColumn(
                    modifier = Modifier
                        .weight(0.36f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.groups, key = { it.groupId }) { group ->
                        val isSelected = group.groupId == activeGroup?.groupId
                        TvFocusableCard(
                            onClick = { selectedGroupId = group.groupId },
                            selected = isSelected,
                            shape = RoundedCornerShape(12.dp),
                            containerColor = tvPalette.panelSurface,
                            selectedContainerColor = tvPalette.focusSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    ReedText(
                                        text = group.level?.displayName.orEmpty(),
                                        style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = tvPalette.gold
                                    )
                                    ReedText(
                                        text = "${group.wordCount}",
                                        style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textSecondary
                                    )
                                }
                                TvKoreanText(
                                    text = group.title,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }

                // Right detail list of words
                Column(
                    modifier = Modifier
                        .weight(0.64f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeGroup != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvKoreanText(
                                text = activeGroup.title,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            TvActionButton(
                                label = stringResource(R.string.saved_filter_in_cards),
                                isPrimary = false,
                                height = 40.dp,
                                onClick = { viewModel.activateAllInArticle(activeGroup) }
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(activeGroup.allArticleWords, key = { it.id }) { vocab ->
                                val status = statusByKey[FlashcardNormalizer.normalize(vocab.word)]?.status
                                TvVocabWordRow(
                                    vocab = vocab,
                                    articleTitle = null,
                                    cardStatus = status,
                                    onClick = { activeWordAction = vocab to activeGroup.title }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Subtle TV notice regarding CSV export
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 6.dp)
        ) {
            ReedText(
                text = stringResource(R.string.tv_feature_tv_csv_note),
                style = ReedTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showSearchDialog) {
        TvTextInputDialog(
            title = stringResource(R.string.tv_search_vocab_title),
            initialValue = state.searchQuery,
            placeholder = stringResource(R.string.tv_search),
            confirmLabel = stringResource(R.string.tv_search),
            onConfirm = { query ->
                viewModel.setSearchQuery(query)
                showSearchDialog = false
            },
            onDismiss = { showSearchDialog = false }
        )
    }

    activeWordAction?.let { (vocab, articleTitle) ->
        val status = statusByKey[FlashcardNormalizer.normalize(vocab.word)]?.status
        TvDialogFrame(
            title = vocab.word,
            subtitle = vocab.translation.ifBlank { vocab.example },
            onDismiss = { activeWordAction = null }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (status != FlashcardStatus.ACTIVE) {
                    TvActionButton(
                        label = stringResource(R.string.saved_filter_in_cards),
                        isPrimary = true,
                        onClick = {
                            viewModel.activateWord(vocab, articleTitle)
                            activeWordAction = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.tv_nav_flashcards),
                    isPrimary = false,
                    onClick = {
                        viewModel.prioritizeWord(vocab, articleTitle)
                        activeWordAction = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (status == FlashcardStatus.ACTIVE) {
                    TvActionButton(
                        label = stringResource(R.string.saved_remove_article_words_desc),
                        isPrimary = false,
                        onClick = {
                            viewModel.removeWordFromCards(vocab)
                            activeWordAction = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.delete_article_confirm),
                    isPrimary = false,
                    contentColorOverride = tvPalette.wrong,
                    onClick = {
                        viewModel.deleteSingleWordSafely(vocab)
                        activeWordAction = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                TvActionButton(
                    label = stringResource(R.string.common_cancel),
                    isPrimary = false,
                    onClick = { activeWordAction = null },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun TvVocabWordRow(
    vocab: Vocabulary,
    articleTitle: String?,
    cardStatus: FlashcardStatus?,
    onClick: () -> Unit
) {
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    TvFocusableCard(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        containerColor = tvPalette.panelSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvKoreanText(
                    text = vocab.word,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (cardStatus != null) {
                    Box(
                        modifier = Modifier
                            .background(tvPalette.panelElevated, RoundedCornerShape(6.dp))
                            .border(
                                1.dp,
                                if (cardStatus == FlashcardStatus.ACTIVE) tvPalette.gold.copy(alpha = 0.6f) else colors.borderSubtle,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        ReedText(
                            text = cardStatus.name,
                            style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (cardStatus == FlashcardStatus.ACTIVE) tvPalette.gold else colors.textSecondary
                        )
                    }
                }
            }
            if (vocab.translation.isNotBlank()) {
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (vocab.example.isNotBlank()) {
                TvKoreanText(
                    text = vocab.example,
                    fontSize = 15.sp,
                    color = colors.textSecondary,
                    maxLines = 2
                )
            }
            if (!articleTitle.isNullOrBlank()) {
                ReedText(
                    text = articleTitle,
                    style = ReedTheme.typography.labelSmall,
                    color = tvPalette.gold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Dedicated Android TV Article Vocabulary screen reusing SavedVocabularyViewModel.
 */
@Composable
fun TvArticleVocabularyScreen(
    readingId: String,
    readingTitle: String,
    viewModel: SavedVocabularyViewModel,
    onBackClick: () -> Unit
) {
    val flow = remember(viewModel, readingId) { viewModel.observeVocabularyForArticle(readingId) }
    val state by flow.collectAsStateWithLifecycle(
        initialValue = com.example.ui.saved.ArticleVocabularyUiState()
    )
    val statusByKey by viewModel.flashcardStatusByKey.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_article_vocab_screen")
    ) {
        TvTopBar(
            title = readingTitle.ifBlank { stringResource(R.string.tv_nav_vocabulary) },
            subtitle = "${state.totalCount} words · ${state.activeCount} cards",
            onBackClick = onBackClick
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.words, key = { it.id }) { vocab ->
                val status = statusByKey[FlashcardNormalizer.normalize(vocab.word)]?.status
                TvVocabWordRow(
                    vocab = vocab,
                    articleTitle = null,
                    cardStatus = status,
                    onClick = { viewModel.activateWord(vocab, readingTitle) }
                )
            }
        }
    }
}
