package com.example.ui.saved

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardNormalizer
import com.example.domain.model.Vocabulary
import com.example.ui.common.DateFormatUtil
import com.example.ui.common.DeleteArticleConfirmationDialog
import com.example.ui.common.EditorialFilterChip
import com.example.ui.common.PinnedArticleBadge
import com.example.ui.theme.FestivePineSprig
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.reedMinTouchTarget
import com.example.ui.theme.reedTogglePop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.util.Locale

private object SavedEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val OnCharcoal: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.cardBorder
}

private enum class SavedCsvFeedback {
    SUCCESS,
    ERROR
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedArticlesScreen(
    viewModel: SavedVocabularyViewModel,
    onBackClick: () -> Unit,
    onArticleClick: (readingId: String, readingTitle: String) -> Unit
) {
    val uiState by viewModel.savedScreenState.collectAsStateWithLifecycle()
    val liveSearchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }

    var editingVocab by remember { mutableStateOf<Vocabulary?>(null) }
    var actionTarget by remember { mutableStateOf<Pair<Vocabulary, String>?>(null) }
    var pendingDeleteGroup by remember { mutableStateOf<ArticleVocabularyGroupUiModel?>(null) }
    var exportFeedback by remember { mutableStateOf<SavedCsvFeedback?>(null) }
    val flashcardMap by viewModel.flashcardStatusByKey.collectAsStateWithLifecycle()

    LaunchedEffect(exportFeedback) {
        if (exportFeedback != null) {
            delay(3_000L)
            exportFeedback = null
        }
    }

    val csvHeaderTranslation = stringResource(R.string.csv_header_translation)
    val csvHeaderKorean = stringResource(R.string.csv_header_korean)

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val words = viewModel.getVisibleWordsForExport()
                    val csvContent = viewModel.buildAnkiCsvContent(
                        words = words,
                        headerColumns = listOf(csvHeaderTranslation, csvHeaderKorean)
                    )
                    withContext(Dispatchers.IO) {
                        val outputStream = runCatching {
                            context.contentResolver.openOutputStream(uri, "wt")
                        }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
                            ?: error("Unable to open CSV output stream for $uri")
                        outputStream.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
                            writer.write(csvContent)
                            writer.flush()
                        }
                    }
                    viewModel.markWordsExported(words)
                }
                exportFeedback = if (result.isSuccess) {
                    SavedCsvFeedback.SUCCESS
                } else {
                    SavedCsvFeedback.ERROR
                }
            }
        }
    }

    BackHandler {
        when {
            actionTarget != null -> actionTarget = null
            editingVocab != null -> editingVocab = null
            pendingDeleteGroup != null -> pendingDeleteGroup = null
            else -> onBackClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SavedEditorialColors.Background)
    ) {
        WarmCharcoalBottomSnowdrift(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(104.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedIconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("saved_articles_back_btn")
                ) {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = SavedEditorialColors.CharcoalBlack
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val exportEnabled = uiState.visibleWordsCount > 0
                    ReedSurface(
                        onClick = {
                            if (exportEnabled) {
                                val launched = runCatching {
                                    createDocumentLauncher.launch("topik_saved_vocabulary_anki.csv")
                                }
                                if (launched.isFailure) {
                                    exportFeedback = SavedCsvFeedback.ERROR
                                }
                            }
                        },
                        enabled = exportEnabled,
                        shape = CircleShape,
                        color = if (exportEnabled) {
                            SavedEditorialColors.CharcoalBlack
                        } else {
                            SavedEditorialColors.CharcoalBlack.copy(alpha = 0.45f)
                        },
                        modifier = Modifier
                            .reedMinTouchTarget()
                            .testTag("saved_export_csv_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReedIcon(
                                imageVector = ReedIcons.FileDownload,
                                contentDescription = stringResource(R.string.saved_export_all_csv_desc),
                                tint = SavedEditorialColors.OnCharcoal,
                                modifier = Modifier.size(16.dp)
                            )
                            ReedText(
                                text = stringResource(R.string.article_vocab_export_csv),
                                style = ReedTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavedEditorialColors.OnCharcoal,
                                maxLines = 1
                            )
                        }
                    }

                    FestivePineSprig(
                        mirrored = true,
                        color = SavedEditorialColors.CharcoalBlack,
                        tag = "festive_saved_header_sprig",
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(20.dp)
                    )
                }
            }

            ReedText(
                text = stringResource(R.string.saved_articles_title),
                style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                    ReedTheme.typography.headlineLarge
                } else {
                    ReedTheme.typography.headlineLarge.copy(
                        fontSize = 32.sp,
                        letterSpacing = (-0.8).sp
                    )
                },
                color = SavedEditorialColors.CharcoalBlack,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .testTag("saved_articles_title")
            )

            Spacer(modifier = Modifier.height(8.dp))

            ReedTextField(
                value = liveSearchQuery,
                onValueChange = viewModel::setSearchQuery,
                singleLine = true,
                shape = CircleShape,
                textStyle = ReedTheme.typography.bodyMedium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                placeholder = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.Search,
                            contentDescription = null,
                            tint = SavedEditorialColors.MutedGray,
                            modifier = Modifier.size(16.dp)
                        )
                        ReedText(
                            text = stringResource(R.string.saved_search_placeholder),
                            style = ReedTheme.typography.bodyMedium,
                            color = SavedEditorialColors.MutedGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                trailingIcon = if (liveSearchQuery.isNotEmpty()) {
                    {
                        ReedIconButton(
                            onClick = { viewModel.setSearchQuery("") },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("saved_search_clear_btn")
                        ) {
                            ReedIcon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.saved_search_clear),
                                tint = SavedEditorialColors.MutedGray,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("saved_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorialFilterChip(
                    label = stringResource(R.string.saved_view_by_article),
                    selected = uiState.viewMode == SavedVocabViewMode.BY_ARTICLE,
                    onClick = { viewModel.setViewMode(SavedVocabViewMode.BY_ARTICLE) },
                    modifier = Modifier.testTag("saved_mode_by_article")
                )
                EditorialFilterChip(
                    label = stringResource(R.string.saved_view_all_words),
                    selected = uiState.viewMode == SavedVocabViewMode.ALL_WORDS,
                    onClick = { viewModel.setViewMode(SavedVocabViewMode.ALL_WORDS) },
                    modifier = Modifier.testTag("saved_mode_all_words")
                )
                EditorialFilterChip(
                    label = stringResource(R.string.filter_all),
                    selected = uiState.filter == SavedArticleFilter.ALL,
                    onClick = { viewModel.setFilter(SavedArticleFilter.ALL) },
                    modifier = Modifier.testTag("saved_filter_all")
                )
                EditorialFilterChip(
                    label = stringResource(R.string.filter_pinned),
                    selected = uiState.filter == SavedArticleFilter.PINNED,
                    showGoldPinIcon = true,
                    onClick = { viewModel.setFilter(SavedArticleFilter.PINNED) },
                    modifier = Modifier.testTag("saved_filter_pinned")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            ReedDivider(color = SavedEditorialColors.GraphiteBorder)

            val feedback = exportFeedback
            if (feedback != null) {
                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (feedback == SavedCsvFeedback.ERROR) {
                        ReedTheme.colors.surfaceSoft
                    } else {
                        SavedEditorialColors.CardWhite
                    },
                    border = BorderStroke(1.dp, SavedEditorialColors.GraphiteBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .testTag("saved_csv_export_feedback_banner")
                ) {
                    ReedText(
                        text = if (feedback == SavedCsvFeedback.SUCCESS) {
                            stringResource(R.string.article_vocab_export_success)
                        } else {
                            stringResource(R.string.article_vocab_export_error)
                        },
                        style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = SavedEditorialColors.CharcoalBlack,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            val isEmpty = !uiState.isLoading && when (uiState.viewMode) {
                SavedVocabViewMode.BY_ARTICLE -> uiState.groups.isEmpty()
                SavedVocabViewMode.ALL_WORDS -> uiState.allWordRows.isEmpty()
            }

            if (isEmpty) {
                val emptyText = when {
                    uiState.totalSavedWordsCount == 0 -> stringResource(R.string.saved_articles_empty)
                    liveSearchQuery.isNotBlank() -> stringResource(R.string.saved_search_empty)
                    uiState.filter == SavedArticleFilter.PINNED -> stringResource(R.string.saved_pinned_empty)
                    else -> stringResource(R.string.saved_articles_empty)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ReedText(
                        text = emptyText,
                        style = ReedTheme.typography.bodyMedium,
                        color = SavedEditorialColors.MutedGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("saved_articles_empty")
                    )
                }
            } else {
                val listState = rememberLazyListState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("saved_vocab_list"),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (uiState.viewMode) {
                        SavedVocabViewMode.BY_ARTICLE -> {
                            uiState.groups.forEach { group ->
                                item(
                                    key = "group_header_${group.groupId}",
                                    contentType = "saved_group_header"
                                ) {
                                    SavedArticleGroupHeaderCard(
                                        group = group,
                                        locale = locale,
                                        onOpenArticle = {
                                            onArticleClick(group.groupId, group.title)
                                        },
                                        onToggleExpand = {
                                            viewModel.toggleGroupExpanded(group.groupId)
                                        },
                                        onTogglePin = {
                                            viewModel.toggleArticlePinned(group.groupId, group.isPinned)
                                        },
                                        onDeleteClick = {
                                            pendingDeleteGroup = group
                                        }
                                    )
                                }

                                if (group.isExpanded) {
                                    items(
                                        items = group.words,
                                        key = { word -> "group_${group.groupId}_word_${word.id}" },
                                        contentType = { "saved_inline_word" }
                                    ) { word ->
                                        val flashcard = flashcardMap[FlashcardNormalizer.normalize(word.word)]
                                        SavedInlineWordCard(
                                            vocab = word,
                                            flashcard = flashcard,
                                            onClick = { editingVocab = word },
                                            onActionsClick = { actionTarget = word to group.title }
                                        )
                                    }
                                }
                            }
                        }

                        SavedVocabViewMode.ALL_WORDS -> {
                            items(
                                items = uiState.allWordRows,
                                key = { row -> "flat_word_${row.vocab.id}" },
                                contentType = { "saved_flat_word" }
                            ) { row ->
                                val flashcard = flashcardMap[FlashcardNormalizer.normalize(row.vocab.word)]
                                SavedFlatWordCard(
                                    row = row,
                                    flashcard = flashcard,
                                    onClick = { editingVocab = row.vocab },
                                    onActionsClick = {
                                        actionTarget = row.vocab to row.articleTitle.orEmpty()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        val currentEditing = editingVocab
        if (currentEditing != null) {
            EditMeaningModal(
                vocab = currentEditing,
                onDismiss = { editingVocab = null },
                onSave = { newWord, newMeaning ->
                    viewModel.updateWordAndMeaning(currentEditing.id, newWord, newMeaning)
                    editingVocab = null
                }
            )
        }

        val deleteTarget = pendingDeleteGroup
        if (deleteTarget != null) {
            val resolvedTitle = if (deleteTarget.isUnlinkedGeneral || deleteTarget.title.isBlank()) {
                stringResource(R.string.saved_unlinked_group_title)
            } else {
                deleteTarget.title
            }
            DeleteArticleConfirmationDialog(
                articleTitle = resolvedTitle,
                onDismiss = { pendingDeleteGroup = null },
                onConfirmDelete = { deleteLinkedWords ->
                    viewModel.deleteArticle(deleteTarget.groupId, deleteLinkedWords)
                    pendingDeleteGroup = null
                }
            )
        }
        val currentAction = actionTarget
        if (currentAction != null) {
            WordFlashcardActionsModal(
                vocab = currentAction.first,
                onDismiss = { actionTarget = null },
                onPrioritize = {
                    viewModel.prioritizeWord(currentAction.first, currentAction.second)
                    actionTarget = null
                },
                onArchive = {
                    viewModel.archiveWord(currentAction.first, currentAction.second)
                    actionTarget = null
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedArticleGroupHeaderCard(
    group: ArticleVocabularyGroupUiModel,
    locale: Locale,
    onOpenArticle: () -> Unit,
    onToggleExpand: () -> Unit,
    onTogglePin: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val gold = festiveGoldColor()
    val displayTitle = if (group.isUnlinkedGeneral) {
        stringResource(R.string.saved_unlinked_group_title)
    } else {
        group.title
    }
    val dateLabel = remember(group.createdAt, group.isUnlinkedGeneral, locale) {
        if (group.isUnlinkedGeneral) {
            null
        } else {
            DateFormatUtil.formatEditorialDate(group.createdAt, locale)
        }
    }

    ReedSurface(
        onClick = onOpenArticle,
        shape = RoundedCornerShape(24.dp),
        color = SavedEditorialColors.CardWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (group.isPinned) gold.copy(alpha = 0.55f) else SavedEditorialColors.GraphiteBorder
        ),
        pressScale = 0.985f,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_article_card_${group.groupId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    ReedText(
                        text = pluralStringResource(
                            R.plurals.saved_words_count,
                            group.wordCount,
                            group.wordCount
                        ),
                        style = ReedTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = SavedEditorialColors.CharcoalBlack,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )

                    if (group.level != null) {
                        ReedSurface(
                            shape = CircleShape,
                            color = ReedTheme.colors.surfaceSoft,
                            border = BorderStroke(1.dp, ReedTheme.colors.borderSubtle)
                        ) {
                            ReedText(
                                text = group.level.displayName,
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavedEditorialColors.CharcoalBlack,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (group.isPinned) {
                        PinnedArticleBadge(
                            testTag = "saved_pinned_badge_${group.groupId}"
                        )
                    }
                }

                if (dateLabel != null) {
                    ReedText(
                        text = dateLabel,
                        style = ReedTheme.typography.labelSmall,
                        color = SavedEditorialColors.MutedGray,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            ReedText(
                text = displayTitle,
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                ),
                color = SavedEditorialColors.CharcoalBlack,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = stringResource(R.string.saved_group_open),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = SavedEditorialColors.CharcoalBlack,
                    maxLines = 1
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!group.isUnlinkedGeneral) {
                        ReedIconButton(
                            onClick = onTogglePin,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("saved_pin_btn_${group.groupId}")
                        ) {
                            ReedIcon(
                                imageVector = if (group.isPinned) {
                                    ReedIcons.PushPinFilled
                                } else {
                                    ReedIcons.PushPin
                                },
                                contentDescription = stringResource(
                                    if (group.isPinned) R.string.action_unpin else R.string.action_pin
                                ),
                                tint = if (group.isPinned) gold else SavedEditorialColors.MutedGray,
                                modifier = Modifier
                                    .size(18.dp)
                                    .reedTogglePop(group.isPinned)
                            )
                        }

                        ReedIconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("saved_delete_btn_${group.groupId}")
                        ) {
                            ReedIcon(
                                imageVector = ReedIcons.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete_article),
                                tint = SavedEditorialColors.MutedGray,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    ReedIconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("saved_group_toggle_${group.groupId}")
                    ) {
                        ReedIcon(
                            imageVector = if (group.isExpanded) {
                                ReedIcons.ChevronUp
                            } else {
                                ReedIcons.ChevronDown
                            },
                            contentDescription = stringResource(
                                if (group.isExpanded) {
                                    R.string.saved_group_collapse_desc
                                } else {
                                    R.string.saved_group_expand_desc
                                }
                            ),
                            tint = SavedEditorialColors.CharcoalBlack,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedInlineWordCard(
    vocab: Vocabulary,
    flashcard: FlashcardDomain?,
    onClick: () -> Unit,
    onActionsClick: () -> Unit
) {
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SavedEditorialColors.Background,
        border = BorderStroke(1.dp, SavedEditorialColors.GraphiteBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp)
            .testTag("saved_inline_word_${vocab.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ReedText(
                        text = vocab.word,
                        style = ReedTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = SavedEditorialColors.CharcoalBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    WordFlashcardStatusBadge(flashcard = flashcard)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (vocab.transcription.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        ReedText(
                            text = vocab.transcription,
                            style = ReedTheme.typography.labelSmall,
                            color = SavedEditorialColors.MutedGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ReedIconButton(
                        onClick = onActionsClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("saved_inline_word_actions_${vocab.id}")
                    ) {
                        ReedText(
                            text = "⋮",
                            style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SavedEditorialColors.MutedGray
                        )
                    }
                }
            }

            if (vocab.translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyMedium,
                    color = SavedEditorialColors.CharcoalBlack,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }

            if (vocab.example.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                ReedText(
                    text = vocab.example,
                    style = ReedTheme.typography.bodySmall,
                    color = SavedEditorialColors.MutedGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SavedFlatWordCard(
    row: SavedVocabularyWordRowUiModel,
    flashcard: FlashcardDomain?,
    onClick: () -> Unit,
    onActionsClick: () -> Unit
) {
    val vocab = row.vocab
    val gold = festiveGoldColor()
    val articleLabel = row.articleTitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.saved_unlinked_group_title)

    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = SavedEditorialColors.CardWhite,
        border = BorderStroke(1.dp, SavedEditorialColors.GraphiteBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_flat_word_${vocab.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ReedText(
                        text = vocab.word,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = SavedEditorialColors.CharcoalBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    WordFlashcardStatusBadge(flashcard = flashcard)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (vocab.transcription.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        ReedText(
                            text = vocab.transcription,
                            style = ReedTheme.typography.labelMedium,
                            color = SavedEditorialColors.MutedGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ReedIconButton(
                        onClick = onActionsClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("saved_flat_word_actions_${vocab.id}")
                    ) {
                        ReedText(
                            text = "⋮",
                            style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SavedEditorialColors.MutedGray
                        )
                    }
                }
            }

            if (vocab.translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyMedium,
                    color = SavedEditorialColors.CharcoalBlack,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }

            if (vocab.example.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                ReedText(
                    text = vocab.example,
                    style = ReedTheme.typography.bodySmall,
                    color = SavedEditorialColors.MutedGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (row.isArticlePinned) {
                    ReedIcon(
                        imageVector = ReedIcons.PushPinFilled,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(12.dp)
                    )
                }
                ReedText(
                    text = articleLabel,
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = SavedEditorialColors.MutedGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
