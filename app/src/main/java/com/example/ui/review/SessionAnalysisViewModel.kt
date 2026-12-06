package com.example.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.client.GeminiApiClient
import com.example.domain.model.Question
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import com.example.domain.service.VocabularyProcessorService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionAnalysisUiState(
    val isProcessing: Boolean = true,
    val canRetryAnalysis: Boolean = false,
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
    private val geminiApiClient: GeminiApiClient? = null,
    private val languageFlow: Flow<AppLanguage> = flowOf(AppLanguage.ENGLISH)
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionAnalysisUiState())
    val uiState: StateFlow<SessionAnalysisUiState> = _uiState.asStateFlow()

    init {
        analyzeSession()
    }

    fun retryAnalysis() {
        analyzeSession()
    }

    private fun analyzeSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, canRetryAnalysis = false) }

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
                Agent2QuestionInput(
                    questionId = index + 1,
                    questionText = q.text,
                    userChoice = userIdx?.let { q.options.getOrNull(it) } ?: "No answer",
                    correctOption = q.options.getOrNull(q.correctAnswer).orEmpty(),
                    isCorrect = isCorrect
                )
            }
            val preCalculatedScore = preGradedInputs.count { it.isCorrect }

            val untranslated = savedVocab.filter { it.translationStatus == TranslationStatus.NotTranslated }
            val needsExplanations = questions.any { it.explanation.isBlank() }
            val needsAgent2 = needsExplanations || untranslated.isNotEmpty()

            var updatedQuestions = questions
            var retryNeeded = false

            if (needsAgent2 && geminiApiClient != null && questions.isNotEmpty()) {
                val activeLanguage = languageFlow.firstOrNull() ?: AppLanguage.ENGLISH
                val analysisResult = geminiApiClient.analyzeSessionWithAgent2(
                    score = preCalculatedScore,
                    preGradedQuestions = preGradedInputs,
                    highlightedWords = untranslated.map { it.word to it.example },
                    targetLanguage = activeLanguage
                ).getOrNull()

                if (analysisResult != null) {
                    val explanationByIndex = analysisResult.questionAnalyses.associateBy { it.questionId }
                    val explanationsToPersist = mutableMapOf<String, String>()
                    updatedQuestions = questions.mapIndexed { index, q ->
                        val analysis = explanationByIndex[index + 1]
                        val newExplanation = analysis?.explanation?.trim().orEmpty()
                        if (newExplanation.isNotBlank()) {
                            explanationsToPersist[q.id] = newExplanation
                            q.copy(explanation = newExplanation)
                        } else {
                            q
                        }
                    }
                    readingRepository.updateQuestionExplanations(explanationsToPersist)

                    if (untranslated.isNotEmpty()) {
                        val occupiedWords = vocabularyRepository.getVocabulary(
                            VocabularyFilter(sourceReadingId = readingId)
                        ).firstOrNull().orEmpty().map { it.word.trim() }.toMutableSet()
                        val vocabByTerm = analysisResult.vocabularyList.associateBy { it.term.trim() }
                        val vocabByCanonical = analysisResult.vocabularyList
                            .filter { it.canonicalWord.isNotBlank() }
                            .associateBy { it.canonicalWord.trim() }
                        val vocabByNormalized = analysisResult.vocabularyList
                            .filter { it.normalizedTerm.isNotBlank() }
                            .associateBy { it.normalizedTerm.trim() }
                        untranslated.forEachIndexed { idx, original ->
                            val key = original.word.trim()
                            val matched = vocabByTerm[key]
                                ?: vocabByCanonical[key]
                                ?: vocabByNormalized[key]
                                ?: analysisResult.vocabularyList.getOrNull(idx)
                            if (matched != null && matched.translation.isNotBlank()) {
                                val candidate = matched.resolvedWord(original.word).trim()
                                val wordToPersist = resolveNonDuplicateWord(
                                    originalWord = key,
                                    candidateWord = candidate,
                                    occupiedWords = occupiedWords
                                )
                                vocabularyRepository.updateTranslation(
                                    id = original.id,
                                    word = wordToPersist,
                                    translation = matched.translation.trim(),
                                    transcription = matched.transcription.trim(),
                                    example = matched.example.trim(),
                                    status = TranslationStatus.Translated
                                )
                            }
                        }
                    }
                } else {
                    retryNeeded = true
                }
            } else if (untranslated.isNotEmpty() && vocabularyProcessorService != null) {
                val occupiedWords = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).firstOrNull().orEmpty().map { it.word.trim() }.toMutableSet()
                val pairs = untranslated.map { it.word to it.example }
                vocabularyProcessorService.processWordsBatch(pairs, readingId).collectIndexed { idx, result ->
                    result.getOrNull()?.let { processed ->
                        val original = untranslated.getOrNull(idx)
                            ?: untranslated.firstOrNull { it.word.trim() == processed.word.trim() }
                        if (original != null) {
                            val originalTrimmed = original.word.trim()
                            val candidate = processed.word.trim().ifBlank { originalTrimmed }
                            val wordToPersist = resolveNonDuplicateWord(
                                originalWord = originalTrimmed,
                                candidateWord = candidate,
                                occupiedWords = occupiedWords
                            )
                            vocabularyRepository.updateTranslation(
                                id = original.id,
                                word = wordToPersist,
                                translation = processed.translation.trim(),
                                transcription = processed.transcription.trim(),
                                example = processed.example.trim(),
                                status = TranslationStatus.Translated
                            )
                        }
                    }
                }
            }

            val finalVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).firstOrNull().orEmpty()

            _uiState.update {
                it.copy(
                    isProcessing = false,
                    canRetryAnalysis = retryNeeded,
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
        private val vocabularyProcessorService: VocabularyProcessorService? = null,
        private val geminiApiClient: GeminiApiClient? = null,
        private val languageFlow: Flow<AppLanguage> = flowOf(AppLanguage.ENGLISH)
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SessionAnalysisViewModel(
                readingId = readingId,
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository,
                vocabularyProcessorService = vocabularyProcessorService,
                geminiApiClient = geminiApiClient,
                languageFlow = languageFlow
            ) as T
        }
    }
}
