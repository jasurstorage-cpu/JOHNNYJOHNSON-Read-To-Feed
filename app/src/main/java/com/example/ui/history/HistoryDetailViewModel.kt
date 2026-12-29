package com.example.ui.history

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.client.GeminiHttpException
import com.example.data.remote.client.MissingApiKeyException
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import androidx.compose.ui.text.AnnotatedString
import com.example.ui.common.ReadingMarkupCache
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.review.resolveNonDuplicateWord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class HistoryAnalysisError {
    MISSING_API_KEY,
    BUSY,
    OFFLINE,
    GENERIC
}

sealed interface HistoryDetailUiState {
    data object Loading : HistoryDetailUiState
    data object NotFound : HistoryDetailUiState

    @Immutable
    data class Ready(
        val reading: Reading,
        val questions: List<Question>,
        val selectedAnswers: Map<String, Int>,
        val savedVocabulary: List<Vocabulary>,
        val needsAgent2Analysis: Boolean = questions.any { it.explanation.isBlank() },
        val isAnalyzing: Boolean = false,
        val analysisError: HistoryAnalysisError? = null,
        val parsedParagraphs: List<AnnotatedString> = emptyList(),
        val resolvedHighlightedPhrases: List<String> = emptyList()
    ) : HistoryDetailUiState
}

class HistoryDetailViewModel(
    private val readingId: String,
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val geminiApiClient: GeminiApiClient? = null,
    private val languageFlow: Flow<AppLanguage> = flowOf(AppLanguage.ENGLISH),
    private val flashcardRepository: com.example.data.repository.FlashcardRepository? = null
) : ViewModel() {

    private val isAnalyzingFlow = MutableStateFlow(false)
    private val analysisErrorFlow = MutableStateFlow<HistoryAnalysisError?>(null)
    private val vocabSaveMutex = Mutex()
    private val isDeleting = AtomicBoolean(false)
    private var analysisJob: Job? = null

    // Frame-1 instant state from the bounded LRU hot cache (zero spinner flash during NavHost slide).
    private val initialUiState: HistoryDetailUiState = readingRepository.getCachedReading(readingId)?.let { cached ->
        val preParsed = ReadingMarkupCache.get(cached.reading.id, cached.reading.passage)
        HistoryDetailUiState.Ready(
            reading = cached.reading,
            questions = cached.questions,
            selectedAnswers = cached.userProgress?.answers.orEmpty(),
            savedVocabulary = emptyList(),
            needsAgent2Analysis = cached.questions.any { it.explanation.isBlank() },
            parsedParagraphs = preParsed?.paragraphs.orEmpty(),
            resolvedHighlightedPhrases = emptyList()
        )
    } ?: HistoryDetailUiState.Loading

    val uiState: StateFlow<HistoryDetailUiState> = combine(
        readingRepository.getReadingWithQuestions(readingId),
        vocabularyRepository.getVocabulary(VocabularyFilter(sourceReadingId = readingId)),
        isAnalyzingFlow,
        analysisErrorFlow
    ) { aggregate, savedVocabulary, isAnalyzing, analysisError ->
        if (aggregate == null) {
            HistoryDetailUiState.NotFound
        } else {
            val hasUntranslatedVocab = savedVocabulary.any {
                it.translationStatus != TranslationStatus.Translated || it.translation.isBlank()
            }
            val needsAnalysis = aggregate.questions.any { it.explanation.isBlank() } || hasUntranslatedVocab
            val markup = ReadingMarkupCache.getOrParse(
                readingId = aggregate.reading.id,
                passage = aggregate.reading.passage
            )
            val resolvedPhrases = savedVocabulary
                .mapNotNull { vocab ->
                    vocab.word.takeIf { it.isNotBlank() }?.let { raw ->
                        parseEditorialMarkup(raw).text.takeIf { it.isNotBlank() }
                    }
                }
                .distinct()
            HistoryDetailUiState.Ready(
                reading = aggregate.reading,
                questions = aggregate.questions,
                selectedAnswers = aggregate.userProgress?.answers.orEmpty(),
                savedVocabulary = savedVocabulary,
                needsAgent2Analysis = needsAnalysis,
                isAnalyzing = isAnalyzing && needsAnalysis,
                analysisError = if (needsAnalysis) analysisError else null,
                parsedParagraphs = markup.paragraphs,
                resolvedHighlightedPhrases = resolvedPhrases
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = initialUiState
        )

    /**
     * Runs Agent 2 exactly once for an article whose questions are still missing explanations.
     * Strictly guards against duplicate or concurrent runs once all explanations are stored in Room.
     */
    fun runOnDemandAgent2Analysis() {
        val client = geminiApiClient ?: return
        if (isAnalyzingFlow.value || analysisJob?.isActive == true) return

        val ready = uiState.value as? HistoryDetailUiState.Ready ?: return
        if (!ready.needsAgent2Analysis) return

        analysisJob = viewModelScope.launch {
            isAnalyzingFlow.value = true
            analysisErrorFlow.value = null
            try {
                val aggregate = readingRepository.getReadingWithQuestions(readingId).firstOrNull()
                    ?: return@launch
                val questions = aggregate.questions
                val currentVocab = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).first()
                val untranslated = currentVocab.filter {
                    it.translationStatus != TranslationStatus.Translated || it.translation.isBlank()
                }
                if (questions.none { it.explanation.isBlank() } && untranslated.isEmpty()) {
                    // Already analyzed in Room with no pending vocabulary; never run a second time.
                    return@launch
                }

                val selectedAnswers = aggregate.userProgress?.answers.orEmpty()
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

                val result = client.analyzeSessionWithAgent2(
                    score = preCalculatedScore,
                    preGradedQuestions = preGradedInputs,
                    highlightedWords = untranslated.map { it.word to it.example },
                    targetLanguage = activeLanguage,
                    passage = aggregate.reading.passage
                )

                val analysisResponse = result.getOrNull()
                if (analysisResponse == null) {
                    analysisErrorFlow.value = mapAnalysisError(result.exceptionOrNull())
                    return@launch
                }

                val explanationByIndex = analysisResponse.questionAnalyses.associateBy { it.questionId }
                val explanationsToPersist = mutableMapOf<String, String>()
                questions.forEachIndexed { index, q ->
                    val explanation = explanationByIndex[index + 1]?.explanation?.trim().orEmpty()
                    if (explanation.isNotBlank()) {
                        explanationsToPersist[q.id] = explanation
                    }
                }
                if (explanationsToPersist.isNotEmpty()) {
                    readingRepository.updateQuestionExplanations(explanationsToPersist)
                }

                if (untranslated.isNotEmpty()) {
                    val occupiedWords = currentVocab.map { it.word.trim() }.toMutableSet()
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

                val remainingMissing = questions.any { q ->
                    q.explanation.isBlank() && explanationsToPersist[q.id].isNullOrBlank()
                }
                if (remainingMissing) {
                    analysisErrorFlow.value = HistoryAnalysisError.GENERIC
                }
            } catch (e: TimeoutCancellationException) {
                analysisErrorFlow.value = HistoryAnalysisError.BUSY
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analysisErrorFlow.value = mapAnalysisError(e)
            } finally {
                isAnalyzingFlow.value = false
                analysisJob = null
            }
        }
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
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("HistoryDetailVM", "Failed saving word from question", e)
            }
        }
    }

    fun updateVocabularyItem(id: String, word: String, meaning: String) {
        val trimmedWord = word.trim()
        val trimmedMeaning = meaning.trim()
        if (trimmedWord.isEmpty() || trimmedMeaning.isEmpty()) return
        viewModelScope.launch {
            try {
                val articleWords = vocabularyRepository.getVocabulary(
                    VocabularyFilter(sourceReadingId = readingId)
                ).first()
                val current = articleWords.firstOrNull { it.id == id }
                val duplicate = articleWords.firstOrNull { existing ->
                    existing.id != id && existing.word.trim() == trimmedWord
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
                        exportStatus = if (duplicate.exportStatus == com.example.domain.model.ExportStatus.Exported ||
                            current.exportStatus == com.example.domain.model.ExportStatus.Exported
                        ) {
                            com.example.domain.model.ExportStatus.Exported
                        } else {
                            duplicate.exportStatus
                        },
                        updatedAt = System.currentTimeMillis()
                    )
                    vocabularyRepository.saveVocabulary(merged)
                    vocabularyRepository.deleteVocabulary(current.id)
                } else {
                    vocabularyRepository.updateWordAndMeaning(
                        id = id,
                        word = trimmedWord,
                        translation = trimmedMeaning,
                        status = TranslationStatus.Translated
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("HistoryDetailVM", "Failed updating vocabulary item $id", e)
            }
        }
    }

    fun togglePin() {
        val current = (uiState.value as? HistoryDetailUiState.Ready)?.reading ?: return
        viewModelScope.launch {
            try {
                readingRepository.setReadingPinned(readingId, !current.isPinned)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("HistoryDetailVM", "Failed toggling pin for $readingId", e)
            }
        }
    }

    fun deleteReading(deleteLinkedWords: Boolean, onDeleted: () -> Unit) {
        if (!isDeleting.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                readingRepository.deleteReading(readingId, deleteLinkedWords)
                onDeleted()
            } catch (ce: CancellationException) {
                isDeleting.set(false)
                throw ce
            } catch (e: Exception) {
                isDeleting.set(false)
                Log.w("HistoryDetailVM", "Failed deleting reading $readingId", e)
            }
        }
    }

    private fun mapAnalysisError(error: Throwable?): HistoryAnalysisError = when (error) {
        is MissingApiKeyException -> HistoryAnalysisError.MISSING_API_KEY
        is SocketTimeoutException, is TimeoutCancellationException -> HistoryAnalysisError.BUSY
        is GeminiHttpException -> when (error.statusCode) {
            429, in 500..599 -> HistoryAnalysisError.BUSY
            else -> HistoryAnalysisError.GENERIC
        }
        is IOException -> HistoryAnalysisError.OFFLINE
        else -> HistoryAnalysisError.GENERIC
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
            return HistoryDetailViewModel(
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
