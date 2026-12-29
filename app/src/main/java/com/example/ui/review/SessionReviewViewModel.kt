package com.example.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.client.GeminiApiClient
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.Question
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class SessionReviewUiState(
    val isInitialLoading: Boolean = true,
    val isAnalyzingSession: Boolean = false,
    val isEnrichingVocabulary: Boolean = false,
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
    val readingId: String,
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val geminiApiClient: GeminiApiClient? = null,
    private val languageFlow: Flow<AppLanguage> = flowOf(AppLanguage.ENGLISH),
    private val flashcardRepository: com.example.data.repository.FlashcardRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionReviewUiState(isInitialLoading = true))
    val uiState: StateFlow<SessionReviewUiState> = _uiState.asStateFlow()
    private val vocabSaveMutex = Mutex()
    private val isRetryingAnalysis = AtomicBoolean(false)

    init {
        loadAndAnalyzeSession()
    }

    fun saveWordFromQuestion(word: String, contextSentence: String) {
        val cleanWord = word.trim()
        if (cleanWord.isBlank()) return
        viewModelScope.launch {
            try {
                vocabSaveMutex.withLock {
                    if (vocabularyRepository.existsForReading(readingId, cleanWord)) return@withLock
                    val now = System.currentTimeMillis()
                    vocabularyRepository.saveVocabulary(
                        Vocabulary(
                            id = "vocab-${UUID.randomUUID()}",
                            word = cleanWord,
                            translation = "",
                            transcription = "",
                            example = contextSentence.trim(),
                            exampleTranslation = "",
                            translationStatus = TranslationStatus.NotTranslated,
                            learningStatus = LearningStatus.NotStarted,
                            exportStatus = ExportStatus.NeedsExport,
                            sourceReadingId = readingId,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    val cachedReading = readingRepository.getCachedReading(readingId)?.reading
                    flashcardRepository?.saveFromArticle(
                        headword = cleanWord,
                        levelTag = cachedReading?.level?.displayName,
                        exampleKo = contextSentence.trim(),
                        articleId = readingId,
                        articleTitle = cachedReading?.title.orEmpty(),
                        nowEpochMs = now
                    )
                    val refreshed = vocabularyRepository.getVocabulary(
                        VocabularyFilter(sourceReadingId = readingId)
                    ).first()
                    _uiState.update { current ->
                        current.copy(
                            sessionVocabulary = refreshed,
                            canRetryAnalysis = true
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { current ->
                    current.copy(
                        canRetryAnalysis = true,
                        analysisErrorMessage = e.message
                    )
                }
            }
        }
    }

    fun retrySessionAnalysis() {
        if (_uiState.value.isAnalyzingSession) return
        if (!isRetryingAnalysis.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val aggregate = readingRepository.getReadingWithQuestions(readingId).firstOrNull()
                val savedVocab = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).firstOrNull().orEmpty()
                val questions = aggregate?.questions.orEmpty()
                val selectedAnswers = aggregate?.userProgress?.answers.orEmpty()
                val untranslated = savedVocab.filter {
                    it.translationStatus != TranslationStatus.Translated || it.translation.isBlank()
                }
                runAgent2Batch(
                    questions = questions,
                    selectedAnswers = selectedAnswers,
                    untranslated = untranslated
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzingSession = false,
                        isEnrichingVocabulary = false,
                        canRetryAnalysis = true,
                        analysisErrorMessage = e.message
                    )
                }
            } finally {
                isRetryingAnalysis.set(false)
            }
        }
    }

    private fun loadAndAnalyzeSession() {
        viewModelScope.launch {
            try {
                val aggregate = readingRepository.getReadingWithQuestions(readingId).firstOrNull()
                val savedVocab = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).firstOrNull().orEmpty()

                val questions = aggregate?.questions.orEmpty()
                val selectedAnswers = aggregate?.userProgress?.answers.orEmpty()
                val untranslated = savedVocab.filter {
                    it.translationStatus == TranslationStatus.NotTranslated
                }
                val needsExplanations = questions.any { it.explanation.isBlank() }
                val needsAgent2 = (needsExplanations && questions.isNotEmpty()) || untranslated.isNotEmpty()

                val unavailableClient = needsAgent2 && geminiApiClient == null
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        isAnalyzingSession = needsAgent2 && geminiApiClient != null,
                        isEnrichingVocabulary = untranslated.isNotEmpty() && geminiApiClient != null,
                        canRetryAnalysis = unavailableClient,
                        analysisErrorMessage = if (unavailableClient) {
                            "Analysis service is unavailable. Please configure your API key in Settings and retry."
                        } else {
                            null
                        },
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
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        isAnalyzingSession = false,
                        isEnrichingVocabulary = false,
                        canRetryAnalysis = true,
                        analysisErrorMessage = e.message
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
        val client = geminiApiClient ?: run {
            _uiState.update {
                it.copy(
                    isAnalyzingSession = false,
                    isEnrichingVocabulary = false,
                    canRetryAnalysis = true,
                    analysisErrorMessage = "Analysis service is unavailable. Please configure your API key in Settings and retry."
                )
            }
            return
        }
        if (questions.isEmpty() && untranslated.isEmpty()) return

        _uiState.update {
            it.copy(
                isAnalyzingSession = true,
                isEnrichingVocabulary = untranslated.isNotEmpty(),
                canRetryAnalysis = false,
                analysisErrorMessage = null
            )
        }

        try {
            val preGradedInputs = questions.mapIndexed { index, q ->
                val userIdx = selectedAnswers[q.id]
                Agent2QuestionInput(
                    questionId = index + 1,
                    questionText = q.text,
                    userChoice = userIdx?.let { q.options.getOrNull(it) } ?: "No answer",
                    correctOption = q.options.getOrNull(q.correctAnswer).orEmpty(),
                    isCorrect = userIdx == q.correctAnswer,
                    evidence = q.evidence,
                    options = q.options
                )
            }.filterIndexed { index, _ ->
                questions[index].explanation.isBlank()
            }
            val preCalculatedScore = questions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
            val activeLanguage = languageFlow.firstOrNull() ?: AppLanguage.ENGLISH
            val passage = readingRepository.getCachedReading(readingId)?.reading?.passage
                ?: readingRepository.getReadingWithQuestions(readingId).firstOrNull()?.reading?.passage.orEmpty()

            val result = client.analyzeSessionWithAgent2(
                score = preCalculatedScore,
                preGradedQuestions = preGradedInputs,
                highlightedWords = untranslated.map { it.word to it.example },
                targetLanguage = activeLanguage,
                passage = passage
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
                if (explanationsToPersist.isNotEmpty()) {
                    readingRepository.updateQuestionExplanations(explanationsToPersist)
                }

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
                    val vocabByLowerTerm = analysisResponse.vocabularyList.associateBy { it.term.trim().lowercase() }
                    val vocabByLowerCanonical = analysisResponse.vocabularyList
                        .filter { it.canonicalWord.isNotBlank() }
                        .associateBy { it.canonicalWord.trim().lowercase() }
                    val vocabByLowerNormalized = analysisResponse.vocabularyList
                        .filter { it.normalizedTerm.isNotBlank() }
                        .associateBy { it.normalizedTerm.trim().lowercase() }

                    untranslated.forEach { original ->
                        val key = original.word.trim()
                        val lowerKey = key.lowercase()
                        val matched = vocabByTerm[key]
                            ?: vocabByCanonical[key]
                            ?: vocabByNormalized[key]
                            ?: vocabByLowerTerm[lowerKey]
                            ?: vocabByLowerCanonical[lowerKey]
                            ?: vocabByLowerNormalized[lowerKey]
                        if (matched != null && matched.translation.isNotBlank()) {
                            val candidate = matched.resolvedWord(original.word).trim()
                            val wordToPersist = resolveNonDuplicateWord(
                                originalWord = key,
                                candidateWord = candidate,
                                occupiedWords = occupiedWords
                            )
                            val resolvedExample = matched.example.trim().ifBlank { original.example.trim() }
                            vocabularyRepository.updateTranslation(
                                id = original.id,
                                word = wordToPersist,
                                translation = matched.translation.trim(),
                                transcription = matched.transcription.trim(),
                                example = matched.example.trim(),
                                status = TranslationStatus.Translated
                            )
                            flashcardRepository?.updateExistingFromTranslation(
                                readingId = readingId,
                                originalHeadword = original.word,
                                canonicalHeadword = wordToPersist,
                                translation = matched.translation.trim(),
                                pronunciation = matched.transcription.trim(),
                                exampleKo = resolvedExample,
                                targetLanguage = activeLanguage
                            )
                        }
                    }
                }

                val updatedVocab = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).first()

                val stillMissingExplanations = updatedQuestions.any { it.explanation.isBlank() }
                val stillMissingTranslations = updatedVocab.any {
                    it.translationStatus == TranslationStatus.NotTranslated || it.translation.isBlank()
                }
                _uiState.update {
                    it.copy(
                        isAnalyzingSession = false,
                        isEnrichingVocabulary = false,
                        canRetryAnalysis = stillMissingExplanations || stillMissingTranslations,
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
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    canRetryAnalysis = true,
                    analysisErrorMessage = e.message
                )
            }
        } finally {
            _uiState.update {
                it.copy(
                    isAnalyzingSession = false,
                    isEnrichingVocabulary = false
                )
            }
        }
    }

    class Factory(
        private val readingId: String,
        private val readingRepository: ReadingRepository,
        private val vocabularyRepository: VocabularyRepository,
        private val geminiApiClient: GeminiApiClient? = null,
        private val languageFlow: Flow<AppLanguage> = flowOf(AppLanguage.ENGLISH),
        private val flashcardRepository: com.example.data.repository.FlashcardRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SessionReviewViewModel(
                readingId = readingId,
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository,
                geminiApiClient = geminiApiClient,
                languageFlow = languageFlow,
                flashcardRepository = flashcardRepository
            ) as T
        }
    }
}
