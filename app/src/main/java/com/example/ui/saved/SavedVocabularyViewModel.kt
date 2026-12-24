package com.example.ui.saved

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.ExportStatus
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.TopikLevel
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.data.repository.FlashcardRepository
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class SavedVocabViewMode {
    BY_ARTICLE,
    ALL_WORDS
}

enum class SavedArticleFilter {
    ALL,
    PINNED
}

@Immutable
data class ArticleVocabularyGroupUiModel(
    val groupId: String,
    val title: String,
    val level: TopikLevel?,
    val isPinned: Boolean,
    val createdAt: Long,
    val isUnlinkedGeneral: Boolean,
    val words: List<Vocabulary>,
    val wordCount: Int,
    val isExpanded: Boolean
)

@Immutable
data class SavedVocabularyWordRowUiModel(
    val vocab: Vocabulary,
    val sourceReadingId: String?,
    val articleTitle: String?,
    val isArticlePinned: Boolean
)

@Immutable
data class SavedVocabularyScreenUiState(
    val viewMode: SavedVocabViewMode = SavedVocabViewMode.BY_ARTICLE,
    val filter: SavedArticleFilter = SavedArticleFilter.ALL,
    val searchQuery: String = "",
    val groups: List<ArticleVocabularyGroupUiModel> = emptyList(),
    val allWordRows: List<SavedVocabularyWordRowUiModel> = emptyList(),
    val totalSavedWordsCount: Int = 0,
    val visibleWordsCount: Int = 0,
    val isLoading: Boolean = true
)

@Immutable
data class SavedArticlesUiState(
    val articles: List<SavedArticleSummary> = emptyList(),
    val hasMore: Boolean = false,
    val isLoading: Boolean = true
)

@Immutable
data class ArticleVocabularyUiState(
    val words: List<Vocabulary> = emptyList(),
    val totalCount: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true
)

private data class SavedScreenFilterInputs(
    val viewMode: SavedVocabViewMode,
    val filter: SavedArticleFilter,
    val searchQuery: String,
    val expandedGroupIds: Set<String>
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SavedVocabularyViewModel(
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val flashcardRepository: FlashcardRepository? = null
) : ViewModel() {

    private companion object {
        const val ARTICLES_PAGE_SIZE = 20
        const val VOCAB_PAGE_SIZE = 25
    }

    private val articlesPageLimit = MutableStateFlow(ARTICLES_PAGE_SIZE)
    private val vocabPageLimits = ConcurrentHashMap<String, MutableStateFlow<Int>>()

    private val viewModeFlow = MutableStateFlow(SavedVocabViewMode.BY_ARTICLE)
    private val filterFlow = MutableStateFlow(SavedArticleFilter.ALL)
    private val searchQueryFlow = MutableStateFlow("")
    private val expandedGroupIdsFlow = MutableStateFlow<Set<String>>(emptySet())

    val searchQuery: StateFlow<String> = searchQueryFlow.asStateFlow()

    val flashcardStatusByKey: StateFlow<Map<String, FlashcardDomain>> =
        flashcardRepository?.observeAllByNormalizedKey()?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap()
        ) ?: MutableStateFlow(emptyMap())

    private fun vocabPageLimitFor(readingId: String): MutableStateFlow<Int> =
        vocabPageLimits.getOrPut(readingId) { MutableStateFlow(VOCAB_PAGE_SIZE) }

    val savedArticlesState: StateFlow<SavedArticlesUiState> = combine(
        articlesPageLimit.flatMapLatest { limit -> readingRepository.getSavedArticleSummaries(limit) },
        readingRepository.getSavedArticleCountFlow()
    ) { summaries, totalCount ->
        SavedArticlesUiState(
            articles = summaries,
            hasMore = summaries.size < totalCount,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SavedArticlesUiState()
    )

    private val filterInputsFlow: Flow<SavedScreenFilterInputs> = combine(
        viewModeFlow,
        filterFlow,
        searchQueryFlow
            .debounce { query -> if (query.isEmpty()) 0L else 150L }
            .distinctUntilChanged(),
        expandedGroupIdsFlow
    ) { viewMode, filter, searchQuery, expandedGroupIds ->
        SavedScreenFilterInputs(
            viewMode = viewMode,
            filter = filter,
            searchQuery = searchQuery,
            expandedGroupIds = expandedGroupIds
        )
    }

    val savedScreenState: StateFlow<SavedVocabularyScreenUiState> = combine(
        readingRepository.getReadingSummaries(Int.MAX_VALUE),
        vocabularyRepository.getVocabulary(),
        filterInputsFlow
    ) { readingSummaries, allVocabulary, inputs ->
        val readingsMap = readingSummaries.associateBy { it.id }
        val normalizedQuery = inputs.searchQuery.trim().lowercase(Locale.ROOT)
        val isSearching = normalizedQuery.isNotEmpty()

        val groupedWords = allVocabulary.groupBy { vocab ->
            val sourceId = vocab.sourceReadingId?.trim().orEmpty()
            if (sourceId.isNotEmpty() && readingsMap.containsKey(sourceId)) {
                sourceId
            } else {
                VocabularyRepository.UNLINKED_GROUP_ID
            }
        }

        val groups = groupedWords.entries.mapNotNull { (groupId, groupWords) ->
            val isUnlinked = groupId == VocabularyRepository.UNLINKED_GROUP_ID
            val reading = if (isUnlinked) null else readingsMap[groupId]

            if (inputs.filter == SavedArticleFilter.PINNED && (isUnlinked || reading?.isPinned != true)) {
                return@mapNotNull null
            }

            val matchingWords = if (isSearching) {
                groupWords.filter { it.matchesSearchQuery(normalizedQuery) }
            } else {
                groupWords
            }
            if (matchingWords.isEmpty()) {
                return@mapNotNull null
            }

            ArticleVocabularyGroupUiModel(
                groupId = groupId,
                title = reading?.title.orEmpty(),
                level = reading?.level,
                isPinned = reading?.isPinned == true,
                createdAt = reading?.createdAt ?: Long.MIN_VALUE,
                isUnlinkedGeneral = isUnlinked,
                words = matchingWords,
                wordCount = matchingWords.size,
                isExpanded = isSearching || inputs.expandedGroupIds.contains(groupId)
            )
        }.sortedWith(
            compareBy<ArticleVocabularyGroupUiModel>(
                { it.isUnlinkedGeneral },
                { !it.isPinned }
            ).thenByDescending { it.createdAt }
        )

        val allWordRows = allVocabulary.mapNotNull { vocab ->
            val sourceId = vocab.sourceReadingId?.trim().orEmpty()
            val reading = if (sourceId.isNotEmpty()) readingsMap[sourceId] else null

            if (inputs.filter == SavedArticleFilter.PINNED && reading?.isPinned != true) {
                return@mapNotNull null
            }
            if (isSearching && !vocab.matchesSearchQuery(normalizedQuery)) {
                return@mapNotNull null
            }

            SavedVocabularyWordRowUiModel(
                vocab = vocab,
                sourceReadingId = reading?.id,
                articleTitle = reading?.title,
                isArticlePinned = reading?.isPinned == true
            )
        }

        val visibleWordsCount = when (inputs.viewMode) {
            SavedVocabViewMode.BY_ARTICLE -> groups.sumOf { it.wordCount }
            SavedVocabViewMode.ALL_WORDS -> allWordRows.size
        }

        SavedVocabularyScreenUiState(
            viewMode = inputs.viewMode,
            filter = inputs.filter,
            searchQuery = inputs.searchQuery,
            groups = groups,
            allWordRows = allWordRows,
            totalSavedWordsCount = allVocabulary.size,
            visibleWordsCount = visibleWordsCount,
            isLoading = false
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SavedVocabularyScreenUiState()
        )

    fun setViewMode(mode: SavedVocabViewMode) {
        viewModeFlow.value = mode
    }

    fun setFilter(filter: SavedArticleFilter) {
        filterFlow.value = filter
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleGroupExpanded(groupId: String) {
        expandedGroupIdsFlow.update { current ->
            if (current.contains(groupId)) current - groupId else current + groupId
        }
    }

    fun toggleArticlePinned(readingId: String, currentlyPinned: Boolean) {
        if (readingId.isBlank() || readingId == VocabularyRepository.UNLINKED_GROUP_ID) return
        viewModelScope.launch {
            readingRepository.setReadingPinned(readingId, !currentlyPinned)
        }
    }

    fun deleteArticle(readingId: String, deleteLinkedWords: Boolean) {
        if (readingId.isBlank() || readingId == VocabularyRepository.UNLINKED_GROUP_ID) return
        viewModelScope.launch {
            readingRepository.deleteReading(readingId, deleteLinkedWords)
        }
    }

    fun getVisibleWordsForExport(): List<Vocabulary> {
        val current = savedScreenState.value
        return when (current.viewMode) {
            SavedVocabViewMode.BY_ARTICLE -> current.groups.flatMap { it.words }
            SavedVocabViewMode.ALL_WORDS -> current.allWordRows.map { it.vocab }
        }
    }

    fun loadNextArticlesPage() {
        articlesPageLimit.update { current -> current + ARTICLES_PAGE_SIZE }
    }

    fun resetVocabularyPagination(readingId: String? = null) {
        if (readingId == null) {
            vocabPageLimits.values.forEach { it.value = VOCAB_PAGE_SIZE }
        } else {
            vocabPageLimitFor(readingId).value = VOCAB_PAGE_SIZE
        }
    }

    fun loadNextVocabularyPage(readingId: String) {
        vocabPageLimitFor(readingId).update { current -> current + VOCAB_PAGE_SIZE }
    }

    fun observeVocabularyForArticle(readingId: String): Flow<ArticleVocabularyUiState> {
        return combine(
            vocabPageLimitFor(readingId).flatMapLatest { limit ->
                vocabularyRepository.getVocabularyForReading(readingId, limit)
            },
            vocabularyRepository.getVocabularyCountForReading(readingId)
        ) { words, totalCount ->
            ArticleVocabularyUiState(
                words = words,
                totalCount = totalCount,
                hasMore = words.size < totalCount,
                isLoading = false
            )
        }
    }

    suspend fun getAllVocabularyForExport(readingId: String): List<Vocabulary> = withContext(Dispatchers.IO) {
        vocabularyRepository.getVocabulary(VocabularyFilter(sourceReadingId = readingId)).first()
    }

    /**
     * Formats vocabulary list into UTF-8 RFC 4180 2-column CSV (Translation, Korean)
     * with UTF-8 BOM and localized header row.
     */
    fun buildAnkiCsvContent(
        words: List<Vocabulary>,
        delimiter: Char = CsvExporter.DEFAULT_DELIMITER,
        headerColumns: List<String> = CsvExporter.HEADER_COLUMNS
    ): String = CsvExporter.formatVocabularyCsv(
        words = words,
        delimiter = delimiter,
        headerColumns = headerColumns
    )

    fun updateWordMeaning(vocabId: String, newMeaning: String) {
        val trimmed = newMeaning.trim()
        if (vocabId.isBlank() || trimmed.isBlank()) return
        viewModelScope.launch {
            vocabularyRepository.updateMeaning(
                id = vocabId,
                translation = trimmed
            )
        }
    }

    fun updateWordAndMeaning(vocabId: String, newWord: String, newMeaning: String) {
        val trimmedWord = newWord.trim()
        val trimmedMeaning = newMeaning.trim()
        if (vocabId.isBlank() || trimmedWord.isBlank() || trimmedMeaning.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val allWords = vocabularyRepository.getVocabulary().first()
            val current = allWords.firstOrNull { it.id == vocabId }
            val duplicate = if (!current?.sourceReadingId.isNullOrBlank()) {
                allWords.firstOrNull { existing ->
                    existing.id != vocabId &&
                        existing.sourceReadingId == current?.sourceReadingId &&
                        existing.word.trim() == trimmedWord
                }
            } else {
                null
            }
            if (duplicate != null && current != null) {
                val merged = duplicate.copy(
                    word = trimmedWord,
                    translation = trimmedMeaning,
                    transcription = duplicate.transcription.ifBlank { current.transcription },
                    example = duplicate.example.ifBlank { current.example },
                    exampleTranslation = duplicate.exampleTranslation.ifBlank { current.exampleTranslation },
                    translationStatus = TranslationStatus.Translated,
                    learningStatus = if (duplicate.learningStatus.ordinal >= current.learningStatus.ordinal) {
                        duplicate.learningStatus
                    } else {
                        current.learningStatus
                    },
                    exportStatus = if (duplicate.exportStatus == ExportStatus.Exported ||
                        current.exportStatus == ExportStatus.Exported
                    ) {
                        ExportStatus.Exported
                    } else {
                        duplicate.exportStatus
                    },
                    updatedAt = System.currentTimeMillis()
                )
                vocabularyRepository.saveVocabulary(merged)
                vocabularyRepository.deleteVocabulary(vocabId)
            } else {
                vocabularyRepository.updateWordAndMeaning(
                    id = vocabId,
                    word = trimmedWord,
                    translation = trimmedMeaning,
                    status = TranslationStatus.Translated
                )
            }
        }
    }

    suspend fun markWordsExported(words: List<Vocabulary>) {
        val idsToMark = words
            .asSequence()
            .filter { it.exportStatus != ExportStatus.Exported }
            .map { it.id }
            .toList()
        if (idsToMark.isEmpty()) return
        withContext(Dispatchers.IO) {
            vocabularyRepository.updateExportStatusBatch(idsToMark, ExportStatus.Exported)
        }
    }

    fun archiveWord(vocab: Vocabulary, articleTitle: String = "") {
        val repo = flashcardRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.archiveWordFromDictionary(
                headword = vocab.word,
                meaning = vocab.translation,
                pronunciation = vocab.transcription.takeIf { it.isNotBlank() },
                exampleKo = vocab.example,
                articleId = vocab.sourceReadingId.orEmpty(),
                articleTitle = articleTitle
            )
        }
    }

    fun prioritizeWord(vocab: Vocabulary, articleTitle: String = "") {
        val repo = flashcardRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.prioritizeWordFromDictionary(
                headword = vocab.word,
                meaning = vocab.translation,
                pronunciation = vocab.transcription.takeIf { it.isNotBlank() },
                exampleKo = vocab.example,
                articleId = vocab.sourceReadingId.orEmpty(),
                articleTitle = articleTitle
            )
        }
    }

    class Factory(
        private val readingRepository: ReadingRepository,
        private val vocabularyRepository: VocabularyRepository,
        private val flashcardRepository: FlashcardRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SavedVocabularyViewModel(
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository,
                flashcardRepository = flashcardRepository
            ) as T
        }
    }
}

private fun Vocabulary.matchesSearchQuery(normalizedQuery: String): Boolean {
    if (normalizedQuery.isEmpty()) return true
    return word.lowercase(Locale.ROOT).contains(normalizedQuery) ||
        translation.lowercase(Locale.ROOT).contains(normalizedQuery) ||
        transcription.lowercase(Locale.ROOT).contains(normalizedQuery) ||
        example.lowercase(Locale.ROOT).contains(normalizedQuery) ||
        exampleTranslation.lowercase(Locale.ROOT).contains(normalizedQuery)
}
