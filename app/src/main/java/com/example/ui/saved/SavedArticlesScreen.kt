package com.example.ui.saved

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.data.repository.FlashcardBulkAction
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardNormalizer
import com.example.domain.flashcards.FlashcardStatus
import com.example.domain.model.Vocabulary
import com.example.ui.common.DateFormatUtil
import com.example.ui.common.PinnedArticleBadge
import com.example.ui.theme.BitterFontFamily
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.reedMinTouchTarget
import com.example.ui.theme.reedTogglePop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.util.Locale

@Immutable
private data class WordListPalette(
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val barBorder: Color,
    val divider: Color,
    val creamFill: Color,
    val creamInk: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val mutedGold: Color,
    val mutedPillFill: Color,
    val pillBorder: Color
)

@Composable
private fun wordListPalette(): WordListPalette = if (ReedTheme.colors.isDark) {
    WordListPalette(
        background = Color(0xFF11100E),
        card = Color(0xFF1C1A17),
        cardBorder = Color(0xFF2D2924),
        barBorder = Color(0xFF353028),
        divider = Color(0xFF2D2924),
        creamFill = Color(0xFFDDD4C1),
        creamInk = Color(0xFF141210),
        textPrimary = Color(0xFFE8E0CC),
        textSecondary = Color(0xFF9A9080),
        mutedGold = Color(0xFFC89D54),
        mutedPillFill = Color(0xFF24211D),
        pillBorder = Color(0xFF3A352E)
    )
} else {
    WordListPalette(
        background = ReedTheme.colors.background,
        card = ReedTheme.colors.surface,
        cardBorder = ReedTheme.colors.cardBorder,
        barBorder = ReedTheme.colors.borderStrong,
        divider = ReedTheme.colors.cardBorder,
        creamFill = Color(0xFFDDD4C1),
        creamInk = Color(0xFF141210),
        textPrimary = ReedTheme.colors.textPrimary,
        textSecondary = ReedTheme.colors.textSecondary,
        mutedGold = Color(0xFFB5893D),
        mutedPillFill = ReedTheme.colors.surfaceSoft,
        pillBorder = ReedTheme.colors.borderStrong
    )
}

private enum class SavedCsvFeedback {
    SUCCESS,
    ERROR
}

@Composable
fun SavedArticlesScreen(
    viewModel: SavedVocabularyViewModel,
    onBackClick: () -> Unit,
    onArticleClick: (readingId: String, readingTitle: String) -> Unit,
    dueFlashcardCount: Int = 0,
    onStudyCardsClick: () -> Unit = {}
) {
    val uiState by viewModel.savedScreenState.collectAsStateWithLifecycle()
    val liveSearchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val flashcardMap by viewModel.flashcardStatusByKey.collectAsStateWithLifecycle()
    val bulkBanner by viewModel.bulkBanner.collectAsStateWithLifecycle()

    val palette = wordListPalette()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }

    var editingVocab by remember { mutableStateOf<Vocabulary?>(null) }
    var actionTarget by remember { mutableStateOf<Pair<Vocabulary, String>?>(null) }
    var pendingDeleteGroup by remember { mutableStateOf<ArticleVocabularyGroupUiModel?>(null) }
    var pendingDeleteSingleWord by remember { mutableStateOf<Vocabulary?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var pendingExportScope by remember { mutableStateOf<CsvExportScope?>(null) }
    var exportFeedback by remember { mutableStateOf<SavedCsvFeedback?>(null) }
    var lastExportedCount by remember { mutableStateOf(0) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedWordIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showUndoneToast by remember { mutableStateOf(false) }
    val appLanguage = LocalAppLanguage.current

    val visibleWordIds by remember(uiState) {
        derivedStateOf {
            when (uiState.viewMode) {
                SavedVocabViewMode.BY_ARTICLE -> uiState.groups.flatMap { g -> g.words.map { it.id } }.toSet()
                SavedVocabViewMode.ALL_WORDS -> uiState.allWordRows.map { it.vocab.id }.toSet()
            }
        }
    }

    val exitSelectionMode = {
        isSelectionMode = false
        selectedWordIds = emptySet()
    }

    val toggleWordSelection: (String) -> Unit = { wordId ->
        selectedWordIds = if (wordId in selectedWordIds) {
            selectedWordIds - wordId
        } else {
            selectedWordIds + wordId
        }
    }

    val enterSelectionWithWords: (Set<String>) -> Unit = { ids ->
        isSelectionMode = true
        selectedWordIds = ids
    }

    LaunchedEffect(exportFeedback) {
        if (exportFeedback != null) {
            delay(3_000L)
            exportFeedback = null
        }
    }

    LaunchedEffect(bulkBanner?.timestampMs) {
        if (bulkBanner != null) {
            delay(4_500L)
            viewModel.dismissBulkBanner()
        }
    }

    LaunchedEffect(showUndoneToast) {
        if (showUndoneToast) {
            delay(2_200L)
            showUndoneToast = false
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val selectedScope = pendingExportScope ?: CsvExportScope.ALL
        pendingExportScope = null
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val words = viewModel.getWordsForExport(
                        scope = selectedScope,
                        selectedIds = selectedWordIds
                    )
                    val csvContent = viewModel.buildAnkiCsvWithExamplesContent(
                        words = words,
                        headerColumns = CsvExporter.headerColumnsWithExamplesFor(appLanguage)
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
                    words.size
                }
                result.onSuccess { count ->
                    lastExportedCount = count
                    exportFeedback = SavedCsvFeedback.SUCCESS
                }.onFailure {
                    exportFeedback = SavedCsvFeedback.ERROR
                }
            }
        }
    }

    BackHandler {
        when {
            showExportSheet -> showExportSheet = false
            showBulkDeleteConfirm -> showBulkDeleteConfirm = false
            pendingDeleteSingleWord != null -> pendingDeleteSingleWord = null
            actionTarget != null -> actionTarget = null
            editingVocab != null -> editingVocab = null
            pendingDeleteGroup != null -> pendingDeleteGroup = null
            isSelectionMode -> exitSelectionMode()
            else -> onBackClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: compact circle back arrow (left) + sleek CSV pill & optional Done (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedIconButton(
                    onClick = {
                        if (isSelectionMode) exitSelectionMode() else onBackClick()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("saved_articles_back_btn")
                ) {
                    ReedSurface(
                        shape = CircleShape,
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            ReedIcon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val exportEnabled = uiState.totalSavedWordsCount > 0
                    if (isSelectionMode) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .reedMinTouchTarget()
                                .clickable(
                                    enabled = exportEnabled,
                                    role = Role.Button,
                                    onClick = { showExportSheet = true }
                                )
                                .testTag("saved_export_csv_btn")
                        ) {
                            ReedSurface(
                                shape = CircleShape,
                                color = if (exportEnabled) palette.card else palette.card.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    1.dp,
                                    if (exportEnabled) palette.pillBorder else palette.cardBorder.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    ReedIcon(
                                        imageVector = ReedIcons.FileDownload,
                                        contentDescription = stringResource(R.string.saved_export_all_csv_desc),
                                        tint = if (exportEnabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.55f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .reedMinTouchTarget()
                                .clickable(
                                    role = Role.Button,
                                    onClick = exitSelectionMode
                                )
                                .testTag("saved_selection_done_btn")
                        ) {
                            ReedSurface(
                                shape = CircleShape,
                                color = palette.creamFill,
                                modifier = Modifier.height(34.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = 14.dp)
                                ) {
                                    BasicText(
                                        text = stringResource(R.string.saved_selection_done),
                                        style = ReedTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.creamInk,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .reedMinTouchTarget()
                                .clickable(
                                    enabled = exportEnabled,
                                    role = Role.Button,
                                    onClick = { showExportSheet = true }
                                )
                                .padding(end = 4.dp)
                                .testTag("saved_export_csv_btn")
                        ) {
                            ReedSurface(
                                shape = CircleShape,
                                color = if (exportEnabled) palette.card else palette.card.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    1.dp,
                                    if (exportEnabled) palette.pillBorder else palette.cardBorder.copy(alpha = 0.5f)
                                ),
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
                                        contentDescription = stringResource(R.string.saved_export_all_csv_desc),
                                        tint = if (exportEnabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.55f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    BasicText(
                                        text = stringResource(R.string.article_vocab_export_csv),
                                        style = ReedTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (exportEnabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.55f),
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Serif heading "Список слов" / "Word list"
            ReedText(
                text = stringResource(R.string.saved_articles_title),
                style = ReedTheme.typography.headlineLarge.copy(
                    fontFamily = BitterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) 28.sp else 30.sp,
                    letterSpacing = (-0.5).sp
                ),
                color = palette.textPrimary,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .testTag("saved_articles_title")
            )

            // Quiet selection counter + select all / clear toggle
            AnimatedVisibility(visible = isSelectionMode) {
                val allVisibleSelected = visibleWordIds.isNotEmpty() && selectedWordIds.containsAll(visibleWordIds)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.saved_selection_count_format, selectedWordIds.size),
                        style = ReedTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textSecondary,
                        modifier = Modifier.testTag("saved_selection_count_text")
                    )
                    ReedText(
                        text = "·",
                        style = ReedTheme.typography.bodySmall,
                        color = palette.textSecondary.copy(alpha = 0.6f)
                    )
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .reedMinTouchTarget()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = {
                                    selectedWordIds = if (allVisibleSelected) {
                                        emptySet()
                                    } else {
                                        visibleWordIds
                                    }
                                }
                            )
                            .testTag("saved_selection_toggle_all_btn")
                    ) {
                        ReedText(
                            text = stringResource(
                                if (allVisibleSelected) {
                                    R.string.saved_selection_clear_all
                                } else {
                                    R.string.saved_selection_select_all
                                }
                            ),
                            style = ReedTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.creamFill
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Rounded search capsule
            ReedTextField(
                value = liveSearchQuery,
                onValueChange = viewModel::setSearchQuery,
                singleLine = true,
                shape = CircleShape,
                textStyle = ReedTheme.typography.bodyMedium.copy(color = palette.textPrimary),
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
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        ReedText(
                            text = stringResource(R.string.saved_search_placeholder),
                            style = ReedTheme.typography.bodyMedium,
                            color = palette.textSecondary,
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
                                tint = palette.textSecondary,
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

            Spacer(modifier = Modifier.height(8.dp))

            // Clean 2-row filter pills (uniform 34.dp visual height, single-line)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Row 1: "По статьям" | "Все слова" (34.dp inner pill, 14.dp horizontal padding)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactWordListFilterPill(
                        label = stringResource(R.string.saved_view_by_article),
                        selected = uiState.viewMode == SavedVocabViewMode.BY_ARTICLE,
                        palette = palette,
                        pillHeight = 34.dp,
                        horizontalPadding = 14.dp,
                        onClick = { viewModel.setViewMode(SavedVocabViewMode.BY_ARTICLE) },
                        modifier = Modifier.testTag("saved_mode_by_article")
                    )
                    CompactWordListFilterPill(
                        label = stringResource(R.string.saved_view_all_words),
                        selected = uiState.viewMode == SavedVocabViewMode.ALL_WORDS,
                        palette = palette,
                        pillHeight = 34.dp,
                        horizontalPadding = 14.dp,
                        onClick = { viewModel.setViewMode(SavedVocabViewMode.ALL_WORDS) },
                        modifier = Modifier.testTag("saved_mode_all_words")
                    )
                }

                // Row 2: "Все" | "Закреплённые" | "В карточках" (32.dp inner pill, 12.dp horizontal padding)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactWordListFilterPill(
                        label = stringResource(R.string.filter_all),
                        selected = uiState.filter == SavedArticleFilter.ALL,
                        palette = palette,
                        pillHeight = 32.dp,
                        horizontalPadding = 12.dp,
                        onClick = { viewModel.setFilter(SavedArticleFilter.ALL) },
                        modifier = Modifier.testTag("saved_filter_all")
                    )
                    CompactWordListFilterPill(
                        label = stringResource(R.string.filter_pinned),
                        selected = uiState.filter == SavedArticleFilter.PINNED,
                        palette = palette,
                        pillHeight = 32.dp,
                        horizontalPadding = 12.dp,
                        showPinIcon = true,
                        onClick = { viewModel.setFilter(SavedArticleFilter.PINNED) },
                        modifier = Modifier.testTag("saved_filter_pinned")
                    )
                    CompactWordListFilterPill(
                        label = stringResource(R.string.saved_filter_in_cards),
                        selected = uiState.filter == SavedArticleFilter.IN_CARDS,
                        palette = palette,
                        pillHeight = 32.dp,
                        horizontalPadding = 12.dp,
                        onClick = { viewModel.setFilter(SavedArticleFilter.IN_CARDS) },
                        modifier = Modifier.testTag("saved_filter_in_cards")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            ReedDivider(color = palette.divider)

            val feedback = exportFeedback
            if (feedback != null) {
                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .testTag("saved_csv_export_feedback_banner")
                ) {
                    ReedText(
                        text = if (feedback == SavedCsvFeedback.SUCCESS) {
                            stringResource(R.string.saved_csv_exported_count, lastExportedCount)
                        } else {
                            stringResource(R.string.article_vocab_export_error)
                        },
                        style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary,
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
                    uiState.filter == SavedArticleFilter.IN_CARDS -> stringResource(R.string.saved_in_cards_empty)
                    else -> stringResource(R.string.saved_articles_empty)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, end = 24.dp, bottom = 92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ReedText(
                        text = emptyText,
                        style = ReedTheme.typography.bodyMedium,
                        color = palette.textSecondary,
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
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 14.dp,
                        bottom = 112.dp
                    ),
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
                                        palette = palette,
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
                                        },
                                        onSelectArticleWords = {
                                            if (!group.isExpanded) {
                                                viewModel.toggleGroupExpanded(group.groupId)
                                            }
                                            enterSelectionWithWords(group.words.map { it.id }.toSet())
                                        },
                                        onAddAllToCards = {
                                            viewModel.activateAllInArticle(group)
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
                                            palette = palette,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = word.id in selectedWordIds,
                                            onClick = {
                                                if (isSelectionMode) {
                                                    toggleWordSelection(word.id)
                                                } else {
                                                    editingVocab = word
                                                }
                                            },
                                            onLongClick = {
                                                if (!isSelectionMode) {
                                                    enterSelectionWithWords(setOf(word.id))
                                                } else {
                                                    toggleWordSelection(word.id)
                                                }
                                            },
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
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = row.vocab.id in selectedWordIds,
                                    onClick = {
                                        if (isSelectionMode) {
                                            toggleWordSelection(row.vocab.id)
                                        } else {
                                            editingVocab = row.vocab
                                        }
                                    },
                                    onLongClick = {
                                        if (!isSelectionMode) {
                                            enterSelectionWithWords(setOf(row.vocab.id))
                                        } else {
                                            toggleWordSelection(row.vocab.id)
                                        }
                                    },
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

        // Bottom sticky CTA or floating 3-pill bulk bar + Undo snackbar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val activeBanner = bulkBanner
            AnimatedVisibility(
                visible = activeBanner != null || showUndoneToast,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { it / 2 }
            ) {
                ReedSurface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.barBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_bulk_undo_snackbar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val message = when {
                            activeBanner != null -> when (activeBanner.action) {
                                FlashcardBulkAction.ACTIVATE -> stringResource(
                                    R.string.saved_bulk_added_message,
                                    activeBanner.count
                                )
                                FlashcardBulkAction.PRIORITIZE -> stringResource(
                                    R.string.saved_bulk_prioritized_message,
                                    activeBanner.count
                                )
                                FlashcardBulkAction.ARCHIVE -> stringResource(
                                    R.string.saved_bulk_archived_message,
                                    activeBanner.count
                                )
                            }
                            else -> stringResource(R.string.saved_bulk_undone_message)
                        }
                        ReedText(
                            text = message,
                            style = ReedTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (activeBanner != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .reedMinTouchTarget()
                                    .clickable(
                                        role = Role.Button,
                                        onClick = {
                                            viewModel.undoBulkAction()
                                            showUndoneToast = true
                                        }
                                    )
                                    .padding(horizontal = 12.dp)
                                    .testTag("saved_bulk_undo_btn")
                            ) {
                                BasicText(
                                    text = stringResource(R.string.saved_bulk_undo_action),
                                    style = ReedTheme.typography.labelLarge.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.creamFill,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = isSelectionMode,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 3 })
                },
                label = "saved_bottom_bar_mode"
            ) { selecting ->
                if (!selecting) {
                    val ctaLabel = if (dueFlashcardCount > 0) {
                        stringResource(R.string.saved_study_cards_cta, dueFlashcardCount)
                    } else {
                        stringResource(R.string.saved_study_cards_cta_plain)
                    }
                    ReedSurface(
                        onClick = onStudyCardsClick,
                        shape = CircleShape,
                        color = palette.creamFill,
                        pressScale = 0.98f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("saved_study_cards_cta")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            BasicText(
                                text = ctaLabel,
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    color = palette.creamInk,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    val hasSelection = selectedWordIds.isNotEmpty()
                    ReedSurface(
                        shape = RoundedCornerShape(22.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.barBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("saved_bulk_action_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BulkActionPill(
                                label = stringResource(R.string.saved_bulk_learn),
                                enabled = hasSelection,
                                fillColor = palette.creamFill,
                                borderColor = null,
                                textColor = palette.creamInk,
                                onClick = {
                                    viewModel.bulkUpdateSelectedWords(selectedWordIds, FlashcardBulkAction.ACTIVATE)
                                    exitSelectionMode()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("saved_bulk_learn_btn")
                            )
                            BulkActionPill(
                                label = stringResource(R.string.saved_bulk_front),
                                enabled = hasSelection,
                                fillColor = palette.card,
                                borderColor = palette.mutedGold,
                                textColor = palette.textPrimary,
                                onClick = {
                                    viewModel.bulkUpdateSelectedWords(selectedWordIds, FlashcardBulkAction.PRIORITIZE)
                                    exitSelectionMode()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("saved_bulk_front_btn")
                            )
                            BulkActionPill(
                                label = stringResource(R.string.saved_bulk_archive),
                                enabled = hasSelection,
                                fillColor = palette.mutedPillFill,
                                borderColor = palette.cardBorder,
                                textColor = palette.textSecondary,
                                onClick = {
                                    viewModel.bulkUpdateSelectedWords(selectedWordIds, FlashcardBulkAction.ARCHIVE)
                                    exitSelectionMode()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("saved_bulk_archive_btn")
                            )
                            val dangerAlpha = if (hasSelection) 1f else 0.42f
                            ReedIconButton(
                                onClick = {
                                    if (hasSelection) {
                                        showBulkDeleteConfirm = true
                                    }
                                },
                                enabled = hasSelection,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("saved_bulk_delete_btn")
                            ) {
                                ReedSurface(
                                    shape = CircleShape,
                                    color = palette.background.copy(alpha = dangerAlpha),
                                    border = BorderStroke(
                                        1.dp,
                                        (if (ReedTheme.colors.isDark) Color(0xFFD9826C) else Color(0xFFA63D2F)).copy(alpha = 0.45f * dangerAlpha)
                                    ),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        ReedIcon(
                                            imageVector = ReedIcons.DeleteOutline,
                                            contentDescription = stringResource(R.string.saved_bulk_delete_desc),
                                            tint = (if (ReedTheme.colors.isDark) Color(0xFFD9826C) else Color(0xFFA63D2F)).copy(alpha = dangerAlpha),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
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
            SafeDeleteArticleWordsSheet(
                articleTitle = resolvedTitle,
                wordCount = deleteTarget.allArticleWords.size,
                addedCount = deleteTarget.addedCount,
                onDismiss = { pendingDeleteGroup = null },
                onRemoveFromCards = {
                    viewModel.removeArticleWordsFromCards(deleteTarget)
                    pendingDeleteGroup = null
                },
                onDeleteWordsFromList = {
                    viewModel.deleteArticleWordsSafely(deleteTarget)
                    pendingDeleteGroup = null
                }
            )
        }

        val currentAction = actionTarget
        if (currentAction != null) {
            val isTargetActive = flashcardMap[FlashcardNormalizer.normalize(currentAction.first.word)]?.status == FlashcardStatus.ACTIVE
            WordFlashcardActionsModal(
                vocab = currentAction.first,
                onDismiss = { actionTarget = null },
                onActivate = if (isTargetActive) {
                    null
                } else {
                    {
                        viewModel.activateWord(currentAction.first, currentAction.second)
                        actionTarget = null
                    }
                },
                onRemoveFromCards = if (isTargetActive) {
                    {
                        viewModel.removeWordFromCards(currentAction.first)
                        actionTarget = null
                    }
                } else {
                    null
                },
                onPrioritize = {
                    viewModel.prioritizeWord(currentAction.first, currentAction.second)
                    actionTarget = null
                },
                onArchive = {
                    viewModel.archiveWord(currentAction.first, currentAction.second)
                    actionTarget = null
                },
                onDeleteWord = {
                    pendingDeleteSingleWord = currentAction.first
                    actionTarget = null
                }
            )
        }

        val deleteWordTarget = pendingDeleteSingleWord
        if (deleteWordTarget != null) {
            SafeDeleteWordsConfirmSheet(
                title = stringResource(R.string.saved_safe_delete_single_title),
                wordCount = 1,
                onDismiss = { pendingDeleteSingleWord = null },
                onConfirmDelete = {
                    viewModel.deleteSingleWordSafely(deleteWordTarget)
                    pendingDeleteSingleWord = null
                }
            )
        }

        if (showBulkDeleteConfirm) {
            SafeDeleteWordsConfirmSheet(
                title = stringResource(R.string.saved_safe_delete_bulk_title),
                wordCount = selectedWordIds.size,
                onDismiss = { showBulkDeleteConfirm = false },
                onConfirmDelete = {
                    val idsToDelete = selectedWordIds
                    showBulkDeleteConfirm = false
                    exitSelectionMode()
                    viewModel.deleteSelectedWordsSafely(idsToDelete)
                }
            )
        }

        if (showExportSheet) {
            val filteredOptionCount = if (uiState.hasActiveFilterOrSearch &&
                uiState.visibleWordsCount != uiState.totalSavedWordsCount
            ) {
                uiState.visibleWordsCount
            } else {
                null
            }
            val selectedOptionCount = if (isSelectionMode && selectedWordIds.isNotEmpty()) {
                selectedWordIds.size
            } else {
                null
            }
            CsvExportBottomSheet(
                totalAllCount = uiState.totalSavedWordsCount,
                activeCardsCount = uiState.activeCardsCount,
                filteredCount = filteredOptionCount,
                selectedCount = selectedOptionCount,
                onSelectScope = { scopeChoice ->
                    showExportSheet = false
                    pendingExportScope = scopeChoice
                    val launched = runCatching {
                        createDocumentLauncher.launch("topik_saved_vocabulary_anki.csv")
                    }
                    if (launched.isFailure) {
                        pendingExportScope = null
                        exportFeedback = SavedCsvFeedback.ERROR
                    }
                },
                onDismiss = { showExportSheet = false }
            )
        }
    }
}

@Composable
private fun CompactWordListFilterPill(
    label: String,
    selected: Boolean,
    palette: WordListPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pillHeight: Dp = 34.dp,
    horizontalPadding: Dp = 14.dp,
    showPinIcon: Boolean = false
) {
    val gold = festiveGoldColor()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .reedMinTouchTarget()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        ReedSurface(
            shape = CircleShape,
            color = if (selected) palette.creamFill else palette.card,
            border = if (selected) null else BorderStroke(1.dp, palette.cardBorder),
            modifier = Modifier.height(pillHeight)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = horizontalPadding)
            ) {
                if (showPinIcon) {
                    ReedIcon(
                        imageVector = ReedIcons.PushPinFilled,
                        contentDescription = null,
                        tint = if (selected) palette.creamInk else gold,
                        modifier = Modifier.size(12.dp)
                    )
                }
                BasicText(
                    text = label,
                    style = ReedTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) palette.creamInk else palette.textPrimary,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BulkActionPill(
    label: String,
    enabled: Boolean,
    fillColor: Color,
    borderColor: Color?,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alpha = if (enabled) 1f else 0.42f
    ReedSurface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = fillColor.copy(alpha = if (fillColor == Color.Transparent) 0f else alpha),
        border = borderColor?.let { BorderStroke(1.dp, it.copy(alpha = alpha)) },
        pressScale = 0.97f,
        modifier = modifier.height(48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp)
        ) {
            BasicText(
                text = label,
                style = ReedTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor.copy(alpha = alpha),
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SavedArticleGroupHeaderCard(
    group: ArticleVocabularyGroupUiModel,
    locale: Locale,
    palette: WordListPalette,
    onOpenArticle: () -> Unit,
    onToggleExpand: () -> Unit,
    onTogglePin: () -> Unit,
    onDeleteClick: () -> Unit,
    onSelectArticleWords: () -> Unit,
    onAddAllToCards: () -> Unit
) {
    val gold = festiveGoldColor()
    val displayTitle = if (group.isUnlinkedGeneral) {
        stringResource(R.string.saved_unlinked_group_title)
    } else {
        group.title
    }
    val dateLabel = remember(group.createdAt, group.isUnlinkedGeneral, locale) {
        if (group.isUnlinkedGeneral) null else DateFormatUtil.formatEditorialDate(group.createdAt, locale)
    }

    val allAdded = group.totalNonArchivedCount > 0 && group.addedCount == group.totalNonArchivedCount
    val partiallyAdded = group.addedCount in 1 until group.totalNonArchivedCount

    ReedSurface(
        onClick = onOpenArticle,
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(
            width = 1.dp,
            color = if (group.isPinned) gold.copy(alpha = 0.55f) else palette.cardBorder
        ),
        pressScale = 0.99f,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (allAdded) 0.72f else 1f }
            .testTag("saved_article_card_${group.groupId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 16.dp, bottom = 8.dp)
        ) {
            // Top micro-row: "58 слов · 3급" + progress + pin badge + date
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    val countText = pluralStringResource(
                        R.plurals.saved_words_short_count,
                        group.wordCount,
                        group.wordCount
                    )
                    val metaText = if (group.level != null) {
                        "$countText · ${group.level.displayName}"
                    } else {
                        countText
                    }
                    ReedText(
                        text = metaText,
                        style = ReedTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (partiallyAdded) {
                        ReedText(
                            text = stringResource(
                                R.string.saved_article_added_progress,
                                group.addedCount,
                                group.totalNonArchivedCount
                            ),
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.mutedGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("saved_article_progress_${group.groupId}")
                        )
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
                        style = ReedTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = palette.textSecondary.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            ReedText(
                text = displayTitle,
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                ),
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Inline compact pills: "Выбрать" | ("Все в карточки" / "Добавить остальные" / "Добавлено ✓") + pin/delete/expand
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    InlineArticlePill(
                        label = stringResource(R.string.saved_article_select),
                        palette = palette,
                        isPrimary = false,
                        onClick = onSelectArticleWords,
                        modifier = Modifier.testTag("saved_article_select_btn_${group.groupId}")
                    )
                    when {
                        allAdded -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .reedMinTouchTarget()
                                    .testTag("saved_article_all_added_pill_${group.groupId}")
                            ) {
                                ReedSurface(
                                    shape = CircleShape,
                                    color = if (ReedTheme.colors.isDark) Color(0xFF26221C) else palette.creamFill.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, palette.cardBorder),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = 12.dp)
                                    ) {
                                        BasicText(
                                            text = stringResource(R.string.saved_article_all_added),
                                            style = ReedTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (ReedTheme.colors.isDark) palette.creamFill else palette.creamInk,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                        partiallyAdded -> {
                            InlineArticlePill(
                                label = stringResource(R.string.saved_article_add_remaining),
                                palette = palette,
                                isPrimary = true,
                                onClick = onAddAllToCards,
                                modifier = Modifier.testTag("saved_article_add_all_btn_${group.groupId}")
                            )
                        }
                        group.totalNonArchivedCount > 0 -> {
                            InlineArticlePill(
                                label = stringResource(R.string.saved_article_add_all_to_cards),
                                palette = palette,
                                isPrimary = true,
                                onClick = onAddAllToCards,
                                modifier = Modifier.testTag("saved_article_add_all_btn_${group.groupId}")
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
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
                                tint = if (group.isPinned) gold else palette.textSecondary,
                                modifier = Modifier
                                    .size(17.dp)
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
                                contentDescription = stringResource(R.string.saved_remove_article_words_desc),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(17.dp)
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
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineArticlePill(
    label: String,
    palette: WordListPalette,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .reedMinTouchTarget()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        ReedSurface(
            shape = CircleShape,
            color = if (isPrimary) palette.mutedPillFill else Color.Transparent,
            border = BorderStroke(
                1.dp,
                if (isPrimary) palette.pillBorder else palette.cardBorder
            ),
            modifier = Modifier.height(32.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp)
            ) {
                BasicText(
                    text = label,
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPrimary) palette.creamFill else palette.textSecondary,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedInlineWordCard(
    vocab: Vocabulary,
    flashcard: FlashcardDomain?,
    palette: WordListPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onActionsClick: () -> Unit
) {
    ReedSurface(
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(
            1.dp,
            if (isSelected) palette.creamFill.copy(alpha = 0.7f) else palette.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("saved_inline_word_${vocab.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (isSelectionMode) 14.dp else 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                SelectionCircleCheckbox(
                    selected = isSelected,
                    palette = palette
                )
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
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
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        WordFlashcardStatusBadge(flashcard = flashcard)
                    }

                    if (!isSelectionMode) {
                        ReedIconButton(
                            onClick = onActionsClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("saved_inline_word_actions_${vocab.id}")
                        ) {
                            ReedText(
                                text = "⋮",
                                style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textSecondary
                            )
                        }
                    } else if (vocab.transcription.isNotBlank()) {
                        ReedText(
                            text = vocab.transcription,
                            style = ReedTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                }

                if (vocab.translation.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = vocab.translation,
                        style = ReedTheme.typography.bodyMedium,
                        color = palette.textPrimary.copy(alpha = 0.92f),
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }

                if (vocab.example.isNotBlank()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    ReedText(
                        text = vocab.example,
                        style = ReedTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedFlatWordCard(
    row: SavedVocabularyWordRowUiModel,
    flashcard: FlashcardDomain?,
    palette: WordListPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onActionsClick: () -> Unit
) {
    val vocab = row.vocab
    val gold = festiveGoldColor()
    val articleLabel = row.articleTitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.saved_unlinked_group_title)

    ReedSurface(
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(
            1.dp,
            if (isSelected) palette.creamFill.copy(alpha = 0.7f) else palette.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("saved_flat_word_${vocab.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (isSelectionMode) 14.dp else 18.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                SelectionCircleCheckbox(
                    selected = isSelected,
                    palette = palette
                )
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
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
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        WordFlashcardStatusBadge(flashcard = flashcard)
                    }

                    if (!isSelectionMode) {
                        ReedIconButton(
                            onClick = onActionsClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("saved_flat_word_actions_${vocab.id}")
                        ) {
                            ReedText(
                                text = "⋮",
                                style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textSecondary
                            )
                        }
                    } else if (vocab.transcription.isNotBlank()) {
                        ReedText(
                            text = vocab.transcription,
                            style = ReedTheme.typography.labelMedium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                }

                if (vocab.translation.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = vocab.translation,
                        style = ReedTheme.typography.bodyMedium,
                        color = palette.textPrimary.copy(alpha = 0.92f),
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }

                if (vocab.example.isNotBlank()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    ReedText(
                        text = vocab.example,
                        style = ReedTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 12.dp)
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
                        style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionCircleCheckbox(
    selected: Boolean,
    palette: WordListPalette
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) palette.creamFill else Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (selected) palette.creamFill else palette.textSecondary.copy(alpha = 0.65f),
                shape = CircleShape
            )
    ) {
        if (selected) {
            ReedIcon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = palette.creamInk,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
