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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionReviewUiState(
    val isInitialLoading: Boolean = true,
    val isAnalyzingSession: Boolean = false,
    val isEnrichingVocabulary: Boolean = false,
    val isProcessing: Boolean = false,
    val canRetryAnalysis: Boolean = false,
    val analysisErrorMessage: String? = null,
    val readingTitle: String = "",
    val questions: List<Question> = emptyList(),
    val selectedAnswers: Map<String, Int> = emptyMap(),
    val sessionVocabulary: List<Vocabulary> = emptyList()
) {
    val correctCount: Int
        get() = questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
}

/**
 * Coordinates Agent 2 batch post-quiz analysis on session completion without blocking navigation:
 * 1. Emits Room reading/questions/saved vocabulary & local score immediately so FinalExplanationScreen renders right away.
 * 2. Runs Agent 2 ONCE (in a single batch request) when explanations or word translations are missing,
 *    persisting results to Room DB, and exposes [retrySessionAnalysis] when offline or failed.
 */
class SessionReviewViewModel(
    private val readingId: String,
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val vocabularyProcessorService: VocabularyProcessorService? = null,
    private val geminiApiClient: GeminiApiClient? = null,
    private val languageFlow: Flow<AppLanguage> = flowOf(AppLanguage.ENGLISH)
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionReviewUiState(isInitialLoading = true))
    val uiState: StateFlow<SessionReviewUiState> = _uiState.asStateFlow()

    init {
        loadAndAnalyzeSession()
    }

    fun retrySessionAnalysis() {
        if (_uiState.value.isAnalyzingSession) return
        viewModelScope.launch {
            val aggregate = readingRepository.getReadingWithQuestions(readingId).firstOrNull()
            val savedVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).firstOrNull().orEmpty()
            val questions = aggregate?.questions.orEmpty()
            val selectedAnswers = aggregate?.userProgress?.answers.orEmpty()
            val untranslated = savedVocab.filter { it.translationStatus == TranslationStatus.NotTranslated }
            runAgent2Batch(
                questions = questions,
                selectedAnswers = selectedAnswers,
                untranslated = untranslated
            )
        }
    }

    private fun loadAndAnalyzeSession() {
        viewModelScope.launch {
            val aggregate = readingRepository.getReadingWithQuestions(readingId).first()
            val savedVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).first()

            val questions = aggregate?.questions.orEmpty()
            val selectedAnswers = aggregate?.userProgress?.answers.orEmpty()
            val untranslated = savedVocab.filter {
                it.translationStatus == TranslationStatus.NotTranslated
            }
            val needsExplanations = questions.any { it.explanation.isBlank() }
            val needsAgent2 = (needsExplanations && questions.isNotEmpty()) || untranslated.isNotEmpty()

            _uiState.update {
                it.copy(
                    isInitialLoading = false,
                    isAnalyzingSession = needsAgent2 && geminiApiClient != null,
                    isEnrichingVocabulary = untranslated.isNotEmpty() && (geminiApiClient != null || vocabularyProcessorService != null),
                    isProcessing = false,
                    canRetryAnalysis = false,
                    analysisErrorMessage = null,
                    readingTitle = aggregate?.reading?.title.orEmpty(),
                    questions = questions,
                    selectedAnswers = selectedAnswers,
                    sessionVocabulary = savedVocab
                )
            }

            if (needsAgent2 && geminiApiClient != null) {
                runAgent2Batch(
                    questions = questions,
                    selectedAnswers = selectedAnswers,
                    untranslated = untranslated
                )
            } else if (untranslated.isNotEmpty() && vocabularyProcessorService != null) {
                val occupiedWords = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).first().map { it.word.trim() }.toMutableSet()
                val pairs = untranslated.map { it.word to it.example }
                vocabularyProcessorService.processWordsBatch(pairs, readingId).collectIndexed { idx, result ->
                    result.getOrNull()?.let { enriched ->
                        val original = untranslated.getOrNull(idx)
                            ?: untranslated.firstOrNull { it.word.trim() == enriched.word.trim() }
                        if (original != null) {
                            val originalTrimmed = original.word.trim()
                            val candidate = enriched.word.trim().ifBlank { originalTrimmed }
                            val wordToPersist = resolveNonDuplicateWord(
                                originalWord = originalTrimmed,
                                candidateWord = candidate,
                                occupiedWords = occupiedWords
                            )
                            vocabularyRepository.updateTranslation(
                                id = original.id,
                                word = wordToPersist,
                                translation = enriched.translation.trim(),
                                transcription = enriched.transcription.trim(),
                                example = enriched.example.trim(),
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
                        isAnalyzingSession = false,
                        isEnrichingVocabulary = false,
                        sessionVocabulary = updatedVocab
                    )
                }
            }
        }
    }

    private suspend fun runAgent2Batch(
        questions: List<Question>,
        selectedAnswers: Map<String, Int>,
        untranslated: List<Vocabulary>
    ) {
        val client = geminiApiClient ?: return
        if (questions.isEmpty() && untranslated.isEmpty()) return

        _uiState.update {
            it.copy(
                isAnalyzingSession = true,
                isEnrichingVocabulary = untranslated.isNotEmpty(),
                canRetryAnalysis = false,
                analysisErrorMessage = null
            )
        }

        val preGradedInputs = questions.mapIndexed { index, q ->
            val userIdx = selectedAnswers[q.id]
            Agent2QuestionInput(
                questionId = index + 1,
                questionText = q.text,
                userChoice = userIdx?.let { q.options.getOrNull(it) } ?: "No answer",
                correctOption = q.options.getOrNull(q.correctAnswer).orEmpty(),
                isCorrect = userIdx == q.correctAnswer
            )
        }
        val preCalculatedScore = preGradedInputs.count { it.isCorrect }
        val activeLanguage = languageFlow.firstOrNull() ?: AppLanguage.ENGLISH

        val result = client.analyzeSessionWithAgent2(
            score = preCalculatedScore,
            preGradedQuestions = preGradedInputs,
            highlightedWords = untranslated.map { it.word to it.example },
            targetLanguage = activeLanguage
        )

        val analysisResponse = result.getOrNull()
        if (analysisResponse != null) {
            val explanationByIndex = analysisResponse.questionAnalyses.associateBy { it.questionId }
            val explanationsToPersist = mutableMapOf<String, String>()
            val updatedQuestions = questions.mapIndexed { index, q ->
                val explanation = explanationByIndex[index + 1]?.explanation?.trim().orEmpty()
                if (explanation.isNotBlank()) {
                    explanationsToPersist[q.id] = explanation
                    q.copy(explanation = explanation)
                } else {
                    q
                }
            }
            readingRepository.updateQuestionExplanations(explanationsToPersist)

            if (untranslated.isNotEmpty()) {
                val occupiedWords = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).first().map { it.word.trim() }.toMutableSet()
                val vocabByTerm = analysisResponse.vocabularyList.associateBy { it.term.trim() }
                val vocabByCanonical = analysisResponse.vocabularyList
                    .filter { it.canonicalWord.isNotBlank() }
                    .associateBy { it.canonicalWord.trim() }
                val vocabByNormalized = analysisResponse.vocabularyList
                    .filter { it.normalizedTerm.isNotBlank() }
                    .associateBy { it.normalizedTerm.trim() }
                untranslated.forEachIndexed { idx, original ->
                    val key = original.word.trim()
                    val matched = vocabByTerm[key]
                        ?: vocabByCanonical[key]
                        ?: vocabByNormalized[key]
                        ?: analysisResponse.vocabularyList.getOrNull(idx)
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

            val updatedVocab = vocabularyRepository.getVocabulary(
                VocabularyFilter(sourceReadingId = readingId)
            ).first()

            _uiState.update {
                it.copy(
                    isAnalyzingSession = false,
                    isEnrichingVocabulary = false,
                    canRetryAnalysis = false,
                    analysisErrorMessage = null,
                    questions = updatedQuestions,
                    sessionVocabulary = updatedVocab
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isAnalyzingSession = false,
                    isEnrichingVocabulary = false,
                    canRetryAnalysis = true,
                    analysisErrorMessage = result.exceptionOrNull()?.message
                )
            }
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
            return SessionReviewViewModel(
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
