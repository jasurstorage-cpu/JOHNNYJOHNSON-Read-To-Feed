package com.example.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.Question
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import com.example.domain.service.VocabularyProcessorService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionReviewUiState(
    val isProcessing: Boolean = true,
    val readingTitle: String = "",
    val questions: List<Question> = emptyList(),
    val selectedAnswers: Map<String, Int> = emptyMap(),
    val sessionVocabulary: List<Vocabulary> = emptyList()
) {
    val correctCount: Int
        get() = questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
}

/**
 * Coordinates Stage 2 AI batch processing on session completion:
 * 1. Collects all user quiz answers for the reading.
 * 2. Collects all untranslated words saved during reading.
 * 3. Calls [VocabularyProcessorService.processWordsBatch] to translate & enrich them.
 * 4. Persists updated vocabulary to Room and transitions from ProcessingScreen -> FinalExplanationScreen.
 */
class SessionReviewViewModel(
    private val readingId: String,
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val vocabularyProcessorService: VocabularyProcessorService? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionReviewUiState(isProcessing = true))
    val uiState: StateFlow<SessionReviewUiState> = _uiState.asStateFlow()

    init {
        runBatchAnalysis()
    }

    private fun runBatchAnalysis() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }

            val aggregate = readingRepository.getReadingWithQuestions(readingId).first()
            val savedVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).first()

            val untranslated = savedVocab.filter {
                it.translationStatus == TranslationStatus.NotTranslated
            }

            if (untranslated.isNotEmpty() && vocabularyProcessorService != null) {
                val pairs = untranslated.map { it.word to it.example }
                vocabularyProcessorService.processWordsBatch(pairs, readingId).collect { result ->
                    result.getOrNull()?.let { enriched ->
                        val original = untranslated.firstOrNull { it.word == enriched.word }
                        if (original != null) {
                            vocabularyRepository.updateTranslation(
                                id = original.id,
                                translation = enriched.translation,
                                transcription = enriched.transcription,
                                status = TranslationStatus.Translated
                            )
                        }
                    }
                }
            } else {
                // Brief editorial synthesis pause for smooth UX
                delay(1200L)
            }

            val updatedVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).first()

            _uiState.update {
                it.copy(
                    isProcessing = false,
                    readingTitle = aggregate?.reading?.title.orEmpty(),
                    questions = aggregate?.questions.orEmpty(),
                    selectedAnswers = aggregate?.userProgress?.answers.orEmpty(),
                    sessionVocabulary = updatedVocab
                )
            }
        }
    }

    class Factory(
        private val readingId: String,
        private val readingRepository: ReadingRepository,
        private val vocabularyRepository: VocabularyRepository,
        private val vocabularyProcessorService: VocabularyProcessorService? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SessionReviewViewModel(
                readingId = readingId,
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository,
                vocabularyProcessorService = vocabularyProcessorService
            ) as T
        }
    }
}
