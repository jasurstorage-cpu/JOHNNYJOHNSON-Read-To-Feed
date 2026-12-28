package com.example.ui.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.exam.ExamRepository
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamDocument
import com.example.domain.model.ExamDraft
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamQuestion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface ExamSessionUiState {
    data object Loading : ExamSessionUiState
    data object Error : ExamSessionUiState
    data class Active(
        val exam: ExamDocument,
        val mode: ExamMode,
        val currentIndex: Int = 0,
        val answers: Map<Int, Int> = emptyMap(),
        val flaggedQuestions: Set<Int> = emptySet(),
        val remainingSeconds: Int = 70 * 60,
        val elapsedSeconds: Int = 0,
        val showOmrSheet: Boolean = false,
        val showExitDialog: Boolean = false,
        val isSubmitting: Boolean = false
    ) : ExamSessionUiState {
        val currentQuestion: ExamQuestion?
            get() = exam.questions.getOrNull(currentIndex)
    }
}

class ExamSessionViewModel(
    private val examId: String,
    private val requestedMode: ExamMode,
    private val restartSession: Boolean,
    private val examRepository: ExamRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<ExamSessionUiState>(ExamSessionUiState.Loading)
    val uiState: StateFlow<ExamSessionUiState> = _uiState.asStateFlow()

    private val _autoExpiredEvent = MutableStateFlow(false)
    val autoExpiredEvent: StateFlow<Boolean> = _autoExpiredEvent.asStateFlow()

    private val draftMutex = Mutex()
    @Volatile
    private var hasSubmitted = false
    private var timerJob: Job? = null
    private var autoSubmitTriggered = false

    init {
        viewModelScope.launch {
            val exam = examRepository.loadExam(examId)
            if (exam == null || exam.questions.isEmpty()) {
                _uiState.value = ExamSessionUiState.Error
                return@launch
            }
            val persistence = examRepository.ensurePersistenceLoaded()
            val existingDraft = if (!restartSession) persistence.draftsByExamId[examId] else null
            val totalSeconds = (exam.timeLimitMinutes.coerceAtLeast(1)) * 60

            val initialState = if (existingDraft != null && existingDraft.mode == requestedMode) {
                ExamSessionUiState.Active(
                    exam = exam,
                    mode = existingDraft.mode,
                    currentIndex = existingDraft.currentIndex.coerceIn(0, exam.questions.lastIndex),
                    answers = existingDraft.answers,
                    flaggedQuestions = existingDraft.flaggedQuestions,
                    remainingSeconds = existingDraft.remainingSeconds.coerceIn(0, totalSeconds),
                    elapsedSeconds = existingDraft.elapsedSeconds.coerceAtLeast(0)
                )
            } else {
                ExamSessionUiState.Active(
                    exam = exam,
                    mode = requestedMode,
                    currentIndex = 0,
                    answers = emptyMap(),
                    flaggedQuestions = emptySet(),
                    remainingSeconds = totalSeconds,
                    elapsedSeconds = 0
                )
            }

            _uiState.value = initialState
            if (restartSession) {
                saveDraftNow(initialState)
            }
            startTimerIfNeeded(initialState.mode)
        }
    }

    private fun startTimerIfNeeded(mode: ExamMode) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val active = _uiState.value as? ExamSessionUiState.Active ?: continue
                if (active.isSubmitting) continue
                val nextRemaining = if (mode == ExamMode.TIMED_EXAM) {
                    (active.remainingSeconds - 1).coerceAtLeast(0)
                } else {
                    active.remainingSeconds
                }
                val nextElapsed = active.elapsedSeconds + 1
                _uiState.update { state ->
                    val cur = state as? ExamSessionUiState.Active ?: return@update state
                    cur.copy(remainingSeconds = nextRemaining, elapsedSeconds = nextElapsed)
                }
                if (nextElapsed % 15 == 0) {
                    (_uiState.value as? ExamSessionUiState.Active)?.let { persistDraftAsync(it) }
                }
                if (mode == ExamMode.TIMED_EXAM && nextRemaining == 0 && !autoSubmitTriggered) {
                    autoSubmitTriggered = true
                    _autoExpiredEvent.value = true
                }
            }
        }
    }

    fun consumeAutoExpiredEvent() {
        _autoExpiredEvent.value = false
    }

    fun selectAnswer(questionNumber: Int, optionIndex: Int) {
        val updated = updateActive { state ->
            state.copy(answers = state.answers + (questionNumber to optionIndex))
        } ?: return
        persistDraftAsync(updated)
    }

    fun toggleFlag(questionNumber: Int) {
        val updated = updateActive { state ->
            val next = if (state.flaggedQuestions.contains(questionNumber)) {
                state.flaggedQuestions - questionNumber
            } else {
                state.flaggedQuestions + questionNumber
            }
            state.copy(flaggedQuestions = next)
        } ?: return
        persistDraftAsync(updated)
    }

    fun goToIndex(index: Int) {
        val updated = updateActive { state ->
            state.copy(
                currentIndex = index.coerceIn(0, state.exam.questions.lastIndex),
                showOmrSheet = false
            )
        } ?: return
        persistDraftAsync(updated)
    }

    fun goNext() {
        val active = _uiState.value as? ExamSessionUiState.Active ?: return
        if (active.currentIndex < active.exam.questions.lastIndex) {
            goToIndex(active.currentIndex + 1)
        }
    }

    fun goPrevious() {
        val active = _uiState.value as? ExamSessionUiState.Active ?: return
        if (active.currentIndex > 0) {
            goToIndex(active.currentIndex - 1)
        }
    }

    fun setShowOmrSheet(show: Boolean) {
        updateActive { it.copy(showOmrSheet = show) }
    }

    fun setShowExitDialog(show: Boolean) {
        updateActive { it.copy(showExitDialog = show) }
    }

    fun saveDraftAndExit(onDone: () -> Unit) {
        val active = _uiState.value as? ExamSessionUiState.Active
        if (active == null || hasSubmitted || active.isSubmitting) {
            onDone()
            return
        }
        timerJob?.cancel()
        viewModelScope.launch {
            draftMutex.withLock {
                if (!hasSubmitted) {
                    saveDraftNow(active)
                }
            }
            onDone()
        }
    }

    fun saveDraftSilently() {
        val active = _uiState.value as? ExamSessionUiState.Active ?: return
        if (active.isSubmitting) return
        persistDraftAsync(active)
    }

    fun submitExam(onSubmitted: (ExamAttempt) -> Unit) {
        val active = _uiState.value as? ExamSessionUiState.Active ?: return
        if (active.isSubmitting || hasSubmitted) return
        hasSubmitted = true
        timerJob?.cancel()
        _uiState.update { state ->
            (state as? ExamSessionUiState.Active)?.copy(
                isSubmitting = true,
                showOmrSheet = false,
                showExitDialog = false
            ) ?: state
        }
        viewModelScope.launch {
            val attempt = draftMutex.withLock {
                examRepository.submitExam(
                    exam = active.exam,
                    mode = active.mode,
                    answers = active.answers,
                    flaggedQuestions = active.flaggedQuestions,
                    elapsedSeconds = active.elapsedSeconds
                )
            }
            onSubmitted(attempt)
        }
    }

    private fun updateActive(transform: (ExamSessionUiState.Active) -> ExamSessionUiState.Active): ExamSessionUiState.Active? {
        var result: ExamSessionUiState.Active? = null
        _uiState.update { state ->
            val cur = state as? ExamSessionUiState.Active ?: return@update state
            transform(cur).also { result = it }
        }
        return result
    }

    private fun persistDraftAsync(state: ExamSessionUiState.Active) {
        if (hasSubmitted || state.isSubmitting) return
        viewModelScope.launch {
            draftMutex.withLock {
                if (hasSubmitted) return@withLock
                saveDraftNow(state)
            }
        }
    }

    private suspend fun saveDraftNow(state: ExamSessionUiState.Active) {
        examRepository.saveDraft(
            ExamDraft(
                examId = state.exam.examId,
                mode = state.mode,
                currentIndex = state.currentIndex,
                answers = state.answers,
                flaggedQuestions = state.flaggedQuestions,
                remainingSeconds = state.remainingSeconds,
                elapsedSeconds = state.elapsedSeconds,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val examId: String,
        private val requestedMode: ExamMode,
        private val restartSession: Boolean,
        private val examRepository: ExamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExamSessionViewModel(
                examId = examId,
                requestedMode = requestedMode,
                restartSession = restartSession,
                examRepository = examRepository
            ) as T
        }
    }
}
