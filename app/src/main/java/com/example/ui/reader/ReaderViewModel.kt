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
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

sealed interface ReaderUiState {
    data object Loading : ReaderUiState
    data class Success(
        val reading: Reading,
        val questions: List<Question>,
        val currentQuestionIndex: Int,
        val selectedAnswers: Map<String, Int>,
        val isSheetExpanded: Boolean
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
    private val onReadingActivity: suspend () -> Unit = {}
) : ViewModel() {

    private val currentQuestionIndex = MutableStateFlow(0)
    private val selectedAnswers = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val isSheetExpanded = MutableStateFlow(false)
    private val hasRecordedActiveSession = AtomicBoolean(false)

    val uiState: StateFlow<ReaderUiState> = combine(
        readingRepository.getReadingWithQuestions(readingId),
        currentQuestionIndex,
        selectedAnswers,
        isSheetExpanded
    ) { aggregate, qIndex, answers, expanded ->
        if (aggregate == null) {
            ReaderUiState.NotFound
        } else {
            val mergedAnswers = if (answers.isEmpty() && aggregate.userProgress != null) {
                aggregate.userProgress.answers
            } else {
                answers
            }
            ReaderUiState.Success(
                reading = aggregate.reading,
                questions = aggregate.questions,
                currentQuestionIndex = qIndex.coerceIn(0, (aggregate.questions.size - 1).coerceAtLeast(0)),
                selectedAnswers = mergedAnswers,
                isSheetExpanded = expanded
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReaderUiState.Loading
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
        selectedAnswers.update { current ->
            current + (questionId to optionIndex)
        }
        val state = uiState.value as? ReaderUiState.Success ?: return
        val score = state.questions.count { q ->
            val ans = if (q.id == questionId) optionIndex else state.selectedAnswers[q.id]
            ans == q.correctAnswer
        }
        viewModelScope.launch {
            readingRepository.saveUserProgress(
                readingId = readingId,
                answers = selectedAnswers.value,
                score = score
            )
            recordActiveReadingSession()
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

    fun saveWordToVocabulary(word: String, contextSentence: String) {
        val repo = vocabularyRepository ?: return
        val cleanWord = word.trim()
        if (cleanWord.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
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
            recordActiveReadingSession()
        }
    }

    class Factory(
        private val readingId: String,
        private val readingRepository: ReadingRepository,
        private val vocabularyRepository: VocabularyRepository? = null,
        private val onReadingActivity: suspend () -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(
                readingId = readingId,
                readingRepository = readingRepository,
                vocabularyRepository = vocabularyRepository,
                onReadingActivity = onReadingActivity
            ) as T
        }
    }
}
