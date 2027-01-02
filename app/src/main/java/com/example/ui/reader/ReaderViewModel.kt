package com.example.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.data.repository.FlashcardRepository
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import com.example.ui.common.ReadingMarkupCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class WordSaveFeedbackType {
    SAVED,
    SAVED_FOR_REVIEW,
    ALREADY_SAVED,
    MERGED_NEW_EXAMPLE,
    SAVE_ERROR,
    PROGRESS_SAVE_ERROR
}

data class WordSaveFeedback(
    val type: WordSaveFeedbackType,
    val eventId: Long
)

sealed interface ReaderUiState {
    data object Loading : ReaderUiState

    @Immutable
    data class Success(
        val reading: Reading,
        val questions: List<Question>,
        val currentQuestionIndex: Int,
        val selectedAnswers: Map<String, Int>,
        val isSheetExpanded: Boolean,
        val parsedParagraphs: List<AnnotatedString> = emptyList(),
        val parsedQuestionTexts: Map<String, AnnotatedString> = emptyMap(),
        val parsedOptionTexts: Map<String, List<AnnotatedString>> = emptyMap()
    ) : ReaderUiState {
        val currentQuestion: Question?
            get() = questions.getOrNull(currentQuestionIndex)
        val answeredCount: Int
            get() = selectedAnswers.size
    }
    data object NotFound : ReaderUiState
}

class ReaderViewModel(
    private val readingId: String,
    private val readingRepository: ReadingRepository,
    private val vocabularyRepository: VocabularyRepository? = null,
    private val onReadingActivity: suspend () -> Unit = {},
    private val flashcardRepository: FlashcardRepository? = null
) : ViewModel() {

    private val currentQuestionIndex = MutableStateFlow(0)
    private val selectedAnswers = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val isSheetExpanded = MutableStateFlow(false)
    private val hasRecordedActiveSession = AtomicBoolean(false)
    private val progressSaveMutex = Mutex()
    private val vocabSaveMutex = Mutex()
    private val feedbackEventSeq = AtomicLong(0L)
    @Volatile
    private var latestPersistedAnswers: Map<String, Int> = emptyMap()

    // Frame-1 instant state from the bounded LRU hot cache (zero spinner flash during NavHost slide).
    private val initialUiState: ReaderUiState = readingRepository.getCachedReading(readingId)?.let { cached ->
        val persisted = cached.userProgress?.answers.orEmpty()
        latestPersistedAnswers = persisted
        val preParsed = ReadingMarkupCache.get(cached.reading.id, cached.reading.passage)
        ReaderUiState.Success(
            reading = cached.reading,
            questions = cached.questions,
            currentQuestionIndex = 0,
            selectedAnswers = persisted,
            isSheetExpanded = false,
            parsedParagraphs = preParsed?.paragraphs.orEmpty(),
            parsedQuestionTexts = preParsed?.questionTexts.orEmpty(),
            parsedOptionTexts = preParsed?.optionTexts.orEmpty()
        )
    } ?: ReaderUiState.Loading

    private val parsedReadingFlow = readingRepository.getReadingWithQuestions(readingId)
        .map { aggregate ->
            if (aggregate == null) {
                null
            } else {
                val markup = ReadingMarkupCache.getOrParse(
                    readingId = aggregate.reading.id,
                    passage = aggregate.reading.passage,
                    questions = aggregate.questions
                )
                aggregate to markup
            }
        }
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<ReaderUiState> = combine(
        parsedReadingFlow,
        currentQuestionIndex,
        selectedAnswers,
        isSheetExpanded
    ) { parsed, qIndex, answers, expanded ->
        if (parsed == null) {
            ReaderUiState.NotFound
        } else {
            val (aggregate, markup) = parsed
            val persisted = aggregate.userProgress?.answers.orEmpty()
            latestPersistedAnswers = persisted
            val mergedAnswers = persisted + answers
            ReaderUiState.Success(
                reading = aggregate.reading,
                questions = aggregate.questions,
                currentQuestionIndex = qIndex.coerceIn(0, (aggregate.questions.size - 1).coerceAtLeast(0)),
                selectedAnswers = mergedAnswers,
                isSheetExpanded = expanded,
                parsedParagraphs = markup.paragraphs,
                parsedQuestionTexts = markup.questionTexts,
                parsedOptionTexts = markup.optionTexts
            )
        }
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = initialUiState
        )

    fun recordActiveReadingSession() {
        if (!hasRecordedActiveSession.compareAndSet(false, true)) return
        viewModelScope.launch {
            onReadingActivity()
        }
    }

    fun toggleSheet() {
        isSheetExpanded.update { !it }
    }

    fun selectAnswer(questionId: String, optionIndex: Int) {
        val state = uiState.value as? ReaderUiState.Success
        val targetQuestion = state?.questions?.firstOrNull { it.id == questionId }
        if (targetQuestion != null && optionIndex !in targetQuestion.options.indices) {
            return
        }
        val currentPersisted = latestPersistedAnswers.ifEmpty {
            state?.selectedAnswers.orEmpty()
        }
        selectedAnswers.update { current ->
            currentPersisted + current + (questionId to optionIndex)
        }
        viewModelScope.launch {
            var persisted = false
            try {
                progressSaveMutex.withLock {
                    val latestState = uiState.value as? ReaderUiState.Success
                    val answersSnapshot = latestPersistedAnswers + selectedAnswers.value
                    val score = (latestState?.questions ?: state?.questions)?.count { q ->
                        answersSnapshot[q.id] == q.correctAnswer
                    } ?: 0
                    readingRepository.saveUserProgress(
                        readingId = readingId,
                        answers = answersSnapshot,
                        score = score
                    )
                    persisted = true
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _wordSaveFeedback.value = WordSaveFeedback(
                    type = WordSaveFeedbackType.PROGRESS_SAVE_ERROR,
                    eventId = feedbackEventSeq.incrementAndGet()
                )
            }
            if (persisted) {
                recordActiveReadingSession()
            }
        }
    }

    fun nextQuestion() {
        val state = uiState.value as? ReaderUiState.Success ?: return
        if (state.currentQuestionIndex < state.questions.lastIndex) {
            currentQuestionIndex.update { it + 1 }
        }
    }

    fun previousQuestion() {
        if (currentQuestionIndex.value > 0) {
            currentQuestionIndex.update { it - 1 }
        }
    }

    private val _wordSaveFeedback = MutableStateFlow<WordSaveFeedback?>(null)
    val wordSaveFeedback: StateFlow<WordSaveFeedback?> = _wordSaveFeedback

    val savedWordsForArticle: StateFlow<Set<String>> = vocabularyRepository
        ?.getVocabulary(VocabularyFilter(sourceReadingId = readingId))
        ?.map { list -> list.map { it.word.trim() }.filter { it.isNotEmpty() }.toSet() }
        ?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptySet()
        ) ?: MutableStateFlow(emptySet())

    fun clearWordSaveFeedback(eventId: Long) {
        _wordSaveFeedback.update { current ->
            if (current?.eventId == eventId) null else current
        }
    }

    fun saveWordToVocabulary(
        word: String,
        contextSentence: String,
        forReview: Boolean = false
    ) {
        val repo = vocabularyRepository ?: return
        val cleanWord = word.trim()
        if (cleanWord.isBlank()) return
        viewModelScope.launch {
            var savedNew = false
            try {
                vocabSaveMutex.withLock {
                    val now = System.currentTimeMillis()
                    val alreadyExists = repo.existsForReading(readingId, cleanWord)
                    if (!alreadyExists) {
                        repo.saveVocabulary(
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
                        savedNew = true
                    }
                    val reading = (uiState.value as? ReaderUiState.Success)?.reading
                    val mergeResult = flashcardRepository?.saveFromArticle(
                        headword = cleanWord,
                        levelTag = reading?.level?.displayName,
                        exampleKo = contextSentence.trim(),
                        articleId = readingId,
                        articleTitle = reading?.title.orEmpty(),
                        nowEpochMs = now
                    )
                    if (mergeResult?.addedNewExample == true || mergeResult?.merged == false) {
                        savedNew = true
                    }
                    _wordSaveFeedback.value = WordSaveFeedback(
                        type = when {
                            mergeResult?.merged == true &&
                                (mergeResult.addedNewExample || !alreadyExists) ->
                                WordSaveFeedbackType.MERGED_NEW_EXAMPLE
                            mergeResult?.merged == false ->
                                if (forReview) WordSaveFeedbackType.SAVED_FOR_REVIEW else WordSaveFeedbackType.SAVED
                            alreadyExists ->
                                WordSaveFeedbackType.ALREADY_SAVED
                            forReview ->
                                WordSaveFeedbackType.SAVED_FOR_REVIEW
                            else ->
                                WordSaveFeedbackType.SAVED
                        },
                        eventId = feedbackEventSeq.incrementAndGet()
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _wordSaveFeedback.value = WordSaveFeedback(
                    type = WordSaveFeedbackType.SAVE_ERROR,
                    eventId = feedbackEventSeq.incrementAndGet()
                )
                return@launch
            }
            if (savedNew) {
                recordActiveReadingSession()
            }
        }
    }

    class Factory(
        private val readingId: String,
        private val readingRepository: ReadingRepository,
        private val vocabularyRepository: VocabularyRepository? = null,
        private val onReadingActivity: suspend () -> Unit = {},
        private val flashcardRepository: FlashcardRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(
                readingId = readingId,
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository,
                onReadingActivity = onReadingActivity,
                flashcardRepository = flashcardRepository
            ) as T
        }
    }
}
