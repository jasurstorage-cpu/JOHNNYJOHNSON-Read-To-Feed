package com.example.ui.saved

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.ui.theme.ReedIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardNormalizer
import com.example.domain.flashcards.FlashcardStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.VocabularyRepository
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

private object ArticleVocabColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val Surface: Color @Composable get() = ReedTheme.colors.surface
    val Accent: Color @Composable get() = ReedTheme.colors.accentDark
    val OnAccent: Color @Composable get() = ReedTheme.colors.onAccentDark
    val SecondaryText: Color @Composable get() = ReedTheme.colors.textSecondary
    val CardBorder: Color @Composable get() = ReedTheme.colors.cardBorder
    val BorderStrong: Color @Composable get() = ReedTheme.colors.borderStrong
}

private enum class CsvExportFeedback {
    SUCCESS,
    ERROR
}

@Composable
fun ArticleVocabularyScreen(
    readingId: String,
    readingTitle: String,
    viewModel: SavedVocabularyViewModel,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val displayTitle = if (readingId == VocabularyRepository.UNLINKED_GROUP_ID && readingTitle.isBlank()) {
        stringResource(R.string.saved_unlinked_group_title)
    } else {
        readingTitle
    }

    var editingVocab by remember { mutableStateOf<Vocabulary?>(null) }
    var actionTargetVocab by remember { mutableStateOf<Vocabulary?>(null) }
    var exportFeedback by remember { mutableStateOf<CsvExportFeedback?>(null) }
    val flashcardMap by viewModel.flashcardStatusByKey.collectAsStateWithLifecycle()

    LaunchedEffect(readingId) {
        viewModel.resetVocabularyPagination(readingId)
    }

    LaunchedEffect(exportFeedback) {
        if (exportFeedback != null) {
            delay(3_000L)
            exportFeedback = null
        }
    }

    val vocabFlow = remember(readingId) {
        viewModel.observeVocabularyForArticle(readingId)
    }
    val uiState by vocabFlow.collectAsStateWithLifecycle(initialValue = ArticleVocabularyUiState())

    val csvHeaderTranslation = stringResource(R.string.csv_header_translation)
    val csvHeaderKorean = stringResource(R.string.csv_header_korean)

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val allWords = viewModel.getAllVocabularyForExport(readingId)
                    val csvContent = viewModel.buildAnkiCsvContent(
                        words = allWords,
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
                    viewModel.markWordsExported(allWords)
                }
                exportFeedback = if (result.isSuccess) {
                    CsvExportFeedback.SUCCESS
                } else {
                    CsvExportFeedback.ERROR
                }
            }
        }
    }

    BackHandler {
        when {
            actionTargetVocab != null -> actionTargetVocab = null
            editingVocab != null -> editingVocab = null
            else -> onBackClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArticleVocabColors.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            FestiveTopGarland(subtle = true)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    ReedIconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("article_vocab_back_btn")
                    ) {
                        ReedIcon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = ArticleVocabColors.Accent
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    ReedText(
                        text = displayTitle,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = ArticleVocabColors.Accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                val exportEnabled = uiState.totalCount > 0 || uiState.words.isNotEmpty()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .reedMinTouchTarget()
                        .clickable(
                            enabled = exportEnabled,
                            role = Role.Button,
                            onClick = {
                                val safeName = displayTitle
                                    .take(24)
                                    .replace(Regex("[^a-zA-Z0-9а-яА-ЯёЁ가-힣_-]"), "_")
                                    .trim('_')
                                    .ifBlank { "vocab" }
                                val launched = runCatching {
                                    createDocumentLauncher.launch("topik_${safeName}_anki.csv")
                                }
                                if (launched.isFailure) {
                                    exportFeedback = CsvExportFeedback.ERROR
                                }
                            }
                        )
                        .testTag("export_csv_btn")
                ) {
                    ReedSurface(
                        shape = CircleShape,
                        color = if (exportEnabled) ArticleVocabColors.Accent else ArticleVocabColors.Accent.copy(alpha = 0.45f),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            ReedIcon(
                                imageVector = ReedIcons.FileDownload,
                                contentDescription = stringResource(R.string.article_vocab_export_csv),
                                tint = ArticleVocabColors.OnAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            ReedText(
                                text = stringResource(R.string.article_vocab_export_csv),
                                style = ReedTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ArticleVocabColors.OnAccent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            ReedDivider(color = ArticleVocabColors.CardBorder)

            val feedback = exportFeedback
            if (feedback != null) {
                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (feedback == CsvExportFeedback.ERROR) {
                        ReedTheme.colors.surfaceSoft
                    } else {
                        ArticleVocabColors.Surface
                    },
                    border = BorderStroke(1.dp, ArticleVocabColors.CardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .testTag("csv_export_feedback_banner")
                ) {
                    ReedText(
                        text = if (feedback == CsvExportFeedback.SUCCESS) {
                            stringResource(R.string.article_vocab_export_success)
                        } else {
                            stringResource(R.string.article_vocab_export_error)
                        },
                        style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = ArticleVocabColors.Accent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            val listState = rememberLazyListState()
            val itemCount = uiState.words.size
            val hasMore = uiState.hasMore
            val shouldLoadMore by remember(itemCount, hasMore) {
                derivedStateOf {
                    if (!hasMore || itemCount == 0) return@derivedStateOf false
                    val layoutInfo = listState.layoutInfo
                    val totalItems = layoutInfo.totalItemsCount
                    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                    totalItems > 0 && lastVisible >= totalItems - 4
                }
            }

            LaunchedEffect(shouldLoadMore, itemCount) {
                if (shouldLoadMore) {
                    viewModel.loadNextVocabularyPage(readingId)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = uiState.words,
                    key = { it.id },
                    contentType = { "article_vocab_row" }
                ) { vocab ->
                    val flashcard = flashcardMap[FlashcardNormalizer.normalize(vocab.word)]
                    ArticleWordRow(
                        vocab = vocab,
                        flashcard = flashcard,
                        onClick = { editingVocab = vocab },
                        onActionsClick = { actionTargetVocab = vocab }
                    )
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

        val currentActionTarget = actionTargetVocab
        if (currentActionTarget != null) {
            WordFlashcardActionsModal(
                vocab = currentActionTarget,
                onDismiss = { actionTargetVocab = null },
                onActivate = {
                    viewModel.activateWord(currentActionTarget, displayTitle)
                    actionTargetVocab = null
                },
                onPrioritize = {
                    viewModel.prioritizeWord(currentActionTarget, displayTitle)
                    actionTargetVocab = null
                },
                onArchive = {
                    viewModel.archiveWord(currentActionTarget, displayTitle)
                    actionTargetVocab = null
                }
            )
        }
    }
}

@Composable
private fun ArticleWordRow(
    vocab: Vocabulary,
    flashcard: FlashcardDomain?,
    onClick: () -> Unit,
    onActionsClick: () -> Unit
) {
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = ArticleVocabColors.Surface,
        border = BorderStroke(1.dp, ArticleVocabColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("article_vocab_row_${vocab.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 14.dp)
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
                        color = ArticleVocabColors.Accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    WordFlashcardStatusBadge(flashcard = flashcard)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (vocab.transcription.isNotBlank()) {
                        ReedText(
                            text = vocab.transcription,
                            style = ReedTheme.typography.labelMedium,
                            color = ArticleVocabColors.SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ReedIconButton(
                        onClick = onActionsClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("article_vocab_actions_${vocab.id}")
                    ) {
                        ReedText(
                            text = "⋮",
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = ArticleVocabColors.SecondaryText
                        )
                    }
                }
            }

            if (vocab.translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyMedium,
                    color = ArticleVocabColors.Accent,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }

            if (vocab.example.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                ReedText(
                    text = vocab.example,
                    style = ReedTheme.typography.bodySmall,
                    color = ArticleVocabColors.SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
        }
    }
}

@Composable
internal fun WordFlashcardStatusBadge(
    flashcard: FlashcardDomain?,
    modifier: Modifier = Modifier
) {
    if (flashcard == null) return
    val showPriority = flashcard.priorityBoost > 0 && flashcard.status != FlashcardStatus.ARCHIVED
    val showInCards = flashcard.status == FlashcardStatus.ACTIVE
    val showArchived = flashcard.status == FlashcardStatus.ARCHIVED
    if (!showPriority && !showInCards && !showArchived) return

    val goldColor = Color(0xFFC89D54)
    val creamInk = Color(0xFF141210)
    val creamFill = Color(0xFFDDD4C1)

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        if (showInCards) {
            ReedSurface(
                shape = CircleShape,
                color = if (ReedTheme.colors.isDark) Color(0xFF26221C) else creamFill.copy(alpha = 0.55f),
                border = BorderStroke(
                    1.dp,
                    if (ReedTheme.colors.isDark) Color(0xFF3E3830) else ReedTheme.colors.cardBorder
                )
            ) {
                ReedText(
                    text = stringResource(R.string.saved_badge_in_cards),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (ReedTheme.colors.isDark) Color(0xFFDDD4C1) else creamInk,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        if (showPriority) {
            ReedSurface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, goldColor.copy(alpha = 0.65f))
            ) {
                ReedText(
                    text = stringResource(R.string.flashcards_badge_prioritized),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = goldColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        if (showArchived) {
            ReedSurface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, ReedTheme.colors.cardBorder)
            ) {
                ReedText(
                    text = stringResource(R.string.flashcards_badge_archived),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ReedTheme.colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun WordFlashcardActionsModal(
    vocab: Vocabulary,
    onDismiss: () -> Unit,
    onActivate: (() -> Unit)? = null,
    onPrioritize: () -> Unit,
    onArchive: () -> Unit
) {
    val creamFill = Color(0xFFDDD4C1)
    val creamInk = Color(0xFF141210)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(horizontal = 24.dp)
            .testTag("word_actions_backdrop")
    ) {
        ReedSurface(
            shape = RoundedCornerShape(20.dp),
            color = if (ReedTheme.colors.isDark) Color(0xFF1C1A17) else ArticleVocabColors.Surface,
            border = BorderStroke(
                1.dp,
                if (ReedTheme.colors.isDark) Color(0xFF2D2924) else ArticleVocabColors.CardBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .pointerInput(Unit) { detectTapGestures {} }
                .testTag("word_actions_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReedText(
                    text = vocab.word,
                    style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = ArticleVocabColors.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (onActivate != null) {
                    ReedSurface(
                        onClick = onActivate,
                        shape = CircleShape,
                        color = creamFill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("word_action_activate_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            ReedText(
                                text = stringResource(R.string.saved_menu_to_cards),
                                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = creamInk,
                                maxLines = 1
                            )
                        }
                    }
                }

                ReedSurface(
                    onClick = onPrioritize,
                    shape = CircleShape,
                    color = if (ReedTheme.colors.isDark) Color(0xFF141210) else ArticleVocabColors.Background,
                    border = BorderStroke(1.dp, Color(0xFFC89D54).copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("word_action_prioritize_btn")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        ReedText(
                            text = stringResource(R.string.flashcards_menu_prioritize),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = ArticleVocabColors.Accent,
                            maxLines = 1
                        )
                    }
                }

                ReedSurface(
                    onClick = onArchive,
                    shape = CircleShape,
                    color = ArticleVocabColors.Background,
                    border = BorderStroke(1.dp, ArticleVocabColors.CardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("word_action_archive_btn")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        ReedText(
                            text = stringResource(R.string.flashcards_menu_archive),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = ArticleVocabColors.SecondaryText,
                            maxLines = 1
                        )
                    }
                }

                ReedSurface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("word_action_cancel_btn")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        ReedText(
                            text = stringResource(R.string.common_cancel),
                            style = ReedTheme.typography.labelMedium,
                            color = ArticleVocabColors.SecondaryText,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditMeaningModal(
    vocab: Vocabulary,
    onDismiss: () -> Unit,
    onSave: (word: String, meaning: String) -> Unit
) {
    var wordInput by remember(vocab.id) { mutableStateOf(vocab.word) }
    var meaningInput by remember(vocab.id) { mutableStateOf(vocab.translation) }
    val canSave = wordInput.trim().isNotBlank() && meaningInput.trim().isNotBlank()

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .imePadding()
            .padding(horizontal = 24.dp)
            .testTag("edit_meaning_backdrop")
    ) {
        ReedSurface(
            shape = RoundedCornerShape(16.dp),
            color = ArticleVocabColors.Surface,
            border = BorderStroke(1.dp, ArticleVocabColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .pointerInput(Unit) { detectTapGestures {} }
                .testTag("edit_meaning_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.vocab_edit_meaning_title),
                    style = ReedTheme.typography.labelSmall.copy(
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = ArticleVocabColors.SecondaryText
                )

                Spacer(modifier = Modifier.height(14.dp))

                ReedText(
                    text = stringResource(R.string.vocab_edit_word_label),
                    style = ReedTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ArticleVocabColors.SecondaryText
                )

                Spacer(modifier = Modifier.height(6.dp))

                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = ArticleVocabColors.Background,
                    border = BorderStroke(1.dp, ArticleVocabColors.BorderStrong),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (wordInput.isEmpty()) {
                            ReedText(
                                text = stringResource(R.string.vocab_edit_word_placeholder),
                                style = ReedTheme.typography.bodyMedium,
                                color = ArticleVocabColors.SecondaryText
                            )
                        }
                        BasicTextField(
                            value = wordInput,
                            onValueChange = { wordInput = it },
                            textStyle = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = ArticleVocabColors.Accent
                            ),
                            cursorBrush = SolidColor(ArticleVocabColors.Accent),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_meaning_word")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                ReedText(
                    text = stringResource(R.string.vocab_edit_meaning_label),
                    style = ReedTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ArticleVocabColors.SecondaryText
                )

                Spacer(modifier = Modifier.height(6.dp))

                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = ArticleVocabColors.Background,
                    border = BorderStroke(1.dp, ArticleVocabColors.BorderStrong),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (meaningInput.isEmpty()) {
                            ReedText(
                                text = stringResource(R.string.vocab_edit_meaning_placeholder),
                                style = ReedTheme.typography.bodyMedium,
                                color = ArticleVocabColors.SecondaryText
                            )
                        }
                        BasicTextField(
                            value = meaningInput,
                            onValueChange = { meaningInput = it },
                            textStyle = ReedTheme.typography.bodyMedium.copy(
                                color = ArticleVocabColors.Accent
                            ),
                            cursorBrush = SolidColor(ArticleVocabColors.Accent),
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_meaning_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReedSurface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = ArticleVocabColors.Background,
                        border = BorderStroke(1.dp, ArticleVocabColors.CardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .reedMinTouchTarget()
                            .testTag("edit_meaning_cancel_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.common_cancel),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ArticleVocabColors.Accent
                            )
                        }
                    }

                    ReedButton(
                        onClick = { if (canSave) onSave(wordInput.trim(), meaningInput.trim()) },
                        enabled = canSave,
                        shape = CircleShape,
                        containerColor = if (canSave) {
                            ArticleVocabColors.Accent
                        } else {
                            ArticleVocabColors.Accent.copy(alpha = 0.4f)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("edit_meaning_save_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.common_save),
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ArticleVocabColors.OnAccent
                        )
                    }
                }
            }
        }
    }
}
