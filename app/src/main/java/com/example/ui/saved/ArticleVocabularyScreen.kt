package com.example.ui.saved

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.Vocabulary
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

private object ArticleVocabColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val PureWhite: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.borderStrong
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

    LaunchedEffect(readingId) {
        viewModel.resetVocabularyPagination()
    }

    val vocabFlow = remember(readingId) {
        viewModel.observeVocabularyForArticle(readingId)
    }
    val uiState by vocabFlow.collectAsStateWithLifecycle(initialValue = ArticleVocabularyUiState())

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val allWords = viewModel.getAllVocabularyForExport(readingId)
                    val csvContent = viewModel.buildAnkiCsvContent(allWords)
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
            }
        }
    }

    BackHandler {
        onBackClick()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArticleVocabColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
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
                        tint = ArticleVocabColors.CharcoalBlack
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                ReedText(
                    text = readingTitle,
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = ArticleVocabColors.CharcoalBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            val exportEnabled = uiState.totalCount > 0 || uiState.words.isNotEmpty()
            ReedSurface(
                onClick = {
                    if (exportEnabled) {
                        val safeName = readingTitle
                            .take(24)
                            .replace(Regex("[^a-zA-Z0-9а-яА-ЯёЁ가-힣_-]"), "_")
                            .trim('_')
                            .ifBlank { "vocab" }
                        runCatching {
                            createDocumentLauncher.launch("topik_${safeName}_anki.csv")
                        }
                    }
                },
                enabled = exportEnabled,
                shape = CircleShape,
                color = if (exportEnabled) ArticleVocabColors.CharcoalBlack else ArticleVocabColors.CharcoalBlack.copy(alpha = 0.45f),
                modifier = Modifier
                    .padding(end = 8.dp)
                    .testTag("export_csv_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReedIcon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = stringResource(R.string.article_vocab_export_csv),
                        tint = ArticleVocabColors.PureWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    ReedText(
                        text = stringResource(R.string.article_vocab_export_csv),
                        style = ReedTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ArticleVocabColors.PureWhite
                    )
                }
            }
        }

        ReedDivider(color = ArticleVocabColors.GraphiteBorder)

        val listState = rememberLazyListState()
        val shouldLoadMore by remember(uiState.hasMore) {
            derivedStateOf {
                if (!uiState.hasMore) return@derivedStateOf false
                val layoutInfo = listState.layoutInfo
                val totalItems = layoutInfo.totalItemsCount
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                totalItems > 0 && lastVisible >= totalItems - 4
            }
        }

        LaunchedEffect(shouldLoadMore) {
            if (shouldLoadMore) {
                viewModel.loadNextVocabularyPage()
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
                ArticleWordRow(vocab = vocab)
            }
        }
    }
}

@Composable
private fun ArticleWordRow(vocab: Vocabulary) {
    ReedSurface(
        shape = RoundedCornerShape(20.dp),
        color = ArticleVocabColors.CardWhite,
        border = BorderStroke(1.dp, ArticleVocabColors.GraphiteBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("article_vocab_row_${vocab.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = vocab.word,
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = ArticleVocabColors.CharcoalBlack
                )

                if (vocab.transcription.isNotBlank()) {
                    ReedText(
                        text = vocab.transcription,
                        style = ReedTheme.typography.labelMedium,
                        color = ArticleVocabColors.MutedGray
                    )
                }
            }

            if (vocab.translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyMedium,
                    color = ArticleVocabColors.CharcoalBlack
                )
            }

            if (vocab.example.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                ReedText(
                    text = vocab.example,
                    style = ReedTheme.typography.bodySmall,
                    color = ArticleVocabColors.MutedGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
