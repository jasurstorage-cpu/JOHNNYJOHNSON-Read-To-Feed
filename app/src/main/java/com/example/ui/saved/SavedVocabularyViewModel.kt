package com.example.ui.saved

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.ExportStatus
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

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

@OptIn(ExperimentalCoroutinesApi::class)
class SavedVocabularyViewModel(
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository
) : ViewModel() {

    private companion object {
        const val ARTICLES_PAGE_SIZE = 20
        const val VOCAB_PAGE_SIZE = 25
    }

    private val articlesPageLimit = MutableStateFlow(ARTICLES_PAGE_SIZE)
    private val vocabPageLimits = ConcurrentHashMap<String, MutableStateFlow<Int>>()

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
            val duplicate = if (current?.sourceReadingId != null) {
                allWords.firstOrNull { existing ->
                    existing.id != vocabId &&
                        existing.sourceReadingId == current.sourceReadingId &&
                        existing.word.trim() == trimmedWord
                }
            } else {
                null
            }
            if (duplicate != null && current != null) {
                val mergedTranscription = duplicate.transcription.ifBlank { current.transcription }
                val mergedExample = duplicate.example.ifBlank { current.example }
                vocabularyRepository.updateTranslation(
                    id = duplicate.id,
                    word = trimmedWord,
                    translation = trimmedMeaning,
                    transcription = mergedTranscription,
                    example = mergedExample,
                    status = TranslationStatus.Translated
                )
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

    class Factory(
        private val readingRepository: ReadingRepository,
        private val vocabularyRepository: VocabularyRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SavedVocabularyViewModel(readingRepository, vocabularyRepository) as T
        }
    }
}
