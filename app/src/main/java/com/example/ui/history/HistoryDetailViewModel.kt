package com.example.ui.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HistoryDetailUiState {
    data object Loading : HistoryDetailUiState
    data object NotFound : HistoryDetailUiState

    @Immutable
    data class Ready(
        val reading: Reading,
        val questions: List<Question>,
        val selectedAnswers: Map<String, Int>,
        val savedVocabulary: List<Vocabulary>
    ) : HistoryDetailUiState
}

class HistoryDetailViewModel(
    private val readingId: String,
    readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository
) : ViewModel() {

    val uiState: StateFlow<HistoryDetailUiState> = combine(
        readingRepository.getReadingWithQuestions(readingId),
        vocabularyRepository.getVocabulary(VocabularyFilter(sourceReadingId = readingId))
    ) { aggregate, savedVocabulary ->
        if (aggregate == null) {
            HistoryDetailUiState.NotFound
        } else {
            HistoryDetailUiState.Ready(
                reading = aggregate.reading,
                questions = aggregate.questions,
                selectedAnswers = aggregate.userProgress?.answers.orEmpty(),
                savedVocabulary = savedVocabulary
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryDetailUiState.Loading
    )

    fun updateVocabularyItem(id: String, word: String, meaning: String) {
        val trimmedWord = word.trim()
        val trimmedMeaning = meaning.trim()
        if (trimmedWord.isEmpty() || trimmedMeaning.isEmpty()) return
        viewModelScope.launch {
            vocabularyRepository.updateWordAndMeaning(
                id = id,
                word = trimmedWord,
                translation = trimmedMeaning,
                status = TranslationStatus.Translated
            )
        }
    }

    class Factory(
        private val readingId: String,
        private val readingRepository: ReadingRepository,
        private val vocabularyRepository: VocabularyRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryDetailViewModel(
                readingId = readingId,
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository
            ) as T
        }
    }
}
