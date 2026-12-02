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
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionAnalysisUiState(
    val isProcessing: Boolean = true,
    val score: Int = 0,
    val questions: List<Question> = emptyList(),
    val selectedAnswers: Map<String, Int> = emptyMap(),
    val sessionVocabulary: List<Vocabulary> = emptyList(),
    val currentQuestionIndex: Int = 0
) {
    val currentQuestion: Question?
        get() = questions.getOrNull(currentQuestionIndex)
}

class SessionAnalysisViewModel(
    private val readingId: String,
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val vocabularyProcessorService: VocabularyProcessorService? = null,
    private val geminiApiClient: com.example.data.remote.client.GeminiApiClient? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionAnalysisUiState())
    val uiState: StateFlow<SessionAnalysisUiState> = _uiState.asStateFlow()

    init {
        analyzeSession()
    }

    private fun analyzeSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }

            val aggregate = readingRepository.getReadingWithQuestions(readingId).firstOrNull()
            val savedVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).firstOrNull().orEmpty()

            val questions = aggregate?.questions.orEmpty()
            val selectedAnswers = aggregate?.userProgress?.answers.orEmpty()

            // Client-side pre-grading before invoking Agent 2
            val preGradedInputs = questions.mapIndexed { index, q ->
                val userIdx = selectedAnswers[q.id]
                val isCorrect = userIdx == q.correctAnswer
                com.example.data.remote.ai.Agent2QuestionInput(
                    questionId = index + 1,
                    questionText = q.text,
                    userChoice = userIdx?.let { q.options.getOrNull(it) } ?: "No answer",
                    correctOption = q.options.getOrNull(q.correctAnswer).orEmpty(),
                    isCorrect = isCorrect
                )
            }
            val preCalculatedScore = preGradedInputs.count { it.isCorrect }

            val untranslated = savedVocab.filter { it.translationStatus == TranslationStatus.NotTranslated }

            var updatedQuestions = questions
            if (geminiApiClient != null && questions.isNotEmpty()) {
                val analysisResult = geminiApiClient.analyzeSessionWithAgent2(
                    score = preCalculatedScore,
                    preGradedQuestions = preGradedInputs,
                    highlightedWords = untranslated.map { it.word to it.example }
                ).getOrNull()

                if (analysisResult != null) {
                    val explanationByIndex = analysisResult.questionAnalyses.associateBy { it.questionId }
                    updatedQuestions = questions.mapIndexed { index, q ->
                        val analysis = explanationByIndex[index + 1]
                        if (analysis != null && analysis.explanation.isNotBlank()) {
                            q.copy(explanation = analysis.explanation)
                        } else {
                            q
                        }
                    }
                }
            }

            // Batch process any untranslated words saved during reading via Pipeline #2
            if (untranslated.isNotEmpty() && vocabularyProcessorService != null) {
                val pairs = untranslated.map { it.word to it.example }
                vocabularyProcessorService.processWordsBatch(pairs, readingId).collect { result ->
                    result.getOrNull()?.let { processed ->
                        vocabularyRepository.saveVocabulary(processed)
                    }
                }
            }

            val finalVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).firstOrNull().orEmpty()

            _uiState.update {
                it.copy(
                    isProcessing = false,
                    score = preCalculatedScore,
                    questions = updatedQuestions,
                    selectedAnswers = selectedAnswers,
                    sessionVocabulary = finalVocab,
                    currentQuestionIndex = 0
                )
            }
        }
    }

    fun nextQuestionOrFinish(onFinish: () -> Unit) {
        val current = _uiState.value
        if (current.currentQuestionIndex < current.questions.lastIndex) {
            _uiState.update { it.copy(currentQuestionIndex = it.currentQuestionIndex + 1) }
        } else {
            onFinish()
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
            return SessionAnalysisViewModel(
                readingId = readingId,
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository,
                vocabularyProcessorService = vocabularyProcessorService
            ) as T
        }
    }
}
