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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionReviewUiState(
    val isInitialLoading: Boolean = true,
    val isEnrichingVocabulary: Boolean = false,
    val isProcessing: Boolean = false,
    val readingTitle: String = "",
    val questions: List<Question> = emptyList(),
    val selectedAnswers: Map<String, Int> = emptyMap(),
    val sessionVocabulary: List<Vocabulary> = emptyList()
) {
    val correctCount: Int
        get() = questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
}

/**
 * Coordinates Stage 2 AI batch processing on session completion without blocking navigation:
 * 1. Emits Room reading/questions/saved vocabulary immediately so FinalExplanationScreen renders right away.
 * 2. Runs optional background batch enrichment via [VocabularyProcessorService] inside the screen.
 */
class SessionReviewViewModel(
    private val readingId: String,
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val vocabularyProcessorService: VocabularyProcessorService? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionReviewUiState(isInitialLoading = true))
    val uiState: StateFlow<SessionReviewUiState> = _uiState.asStateFlow()

    init {
        loadAndEnrichSession()
    }

    private fun loadAndEnrichSession() {
        viewModelScope.launch {
            val aggregate = readingRepository.getReadingWithQuestions(readingId).first()
            val savedVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).first()

            val untranslated = savedVocab.filter {
                it.translationStatus == TranslationStatus.NotTranslated
            }
            val shouldEnrich = untranslated.isNotEmpty() && vocabularyProcessorService != null

            _uiState.update {
                it.copy(
                    isInitialLoading = false,
                    isEnrichingVocabulary = shouldEnrich,
                    isProcessing = false,
                    readingTitle = aggregate?.reading?.title.orEmpty(),
                    questions = aggregate?.questions.orEmpty(),
                    selectedAnswers = aggregate?.userProgress?.answers.orEmpty(),
                    sessionVocabulary = savedVocab
                )
            }

            if (shouldEnrich) {
                val processor = vocabularyProcessorService ?: return@launch
                val pairs = untranslated.map { it.word to it.example }
                processor.processWordsBatch(pairs, readingId).collect { result ->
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
                val updatedVocab = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).first()
                _uiState.update {
                    it.copy(
                        isEnrichingVocabulary = false,
                        sessionVocabulary = updatedVocab
                    )
                }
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
