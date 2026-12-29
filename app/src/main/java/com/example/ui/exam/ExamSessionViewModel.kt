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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class ExamPersistenceError {
    SAVE_FAILED,
    SUBMIT_FAILED
}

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
        val isSubmitting: Boolean = false,
        val persistenceError: ExamPersistenceError? = null,
        val sessionStartedAtMillis: Long = 0L,
        val deadlineAtMillis: Long = 0L
    ) : ExamSessionUiState {
        val currentQuestion: ExamQuestion?
            get() = exam.questions.getOrNull(currentIndex)
    }
}

class ExamSessionViewModel(
    private val examId: String,
    private val requestedMode: ExamMode,
    private val restartSession: Boolean,
    private val examRepository: ExamRepository,
    private val clockMillis: () -> Long = System::currentTimeMillis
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
            val now = clockMillis()
            val validQuestionsByNum = exam.questions.associateBy { it.number }

            val initialState = if (existingDraft != null && existingDraft.mode == requestedMode) {
                val sanitizedAnswers = existingDraft.answers.filter { (qNum, optIdx) ->
                    val q = validQuestionsByNum[qNum]
                    q != null && optIdx in q.options.indices
                }
                val sanitizedFlags = existingDraft.flaggedQuestions.filter { it in validQuestionsByNum }.toSet()
                val restoredElapsedBase = existingDraft.elapsedSeconds.coerceAtLeast(0)
                val restoredRemainingBase = existingDraft.remainingSeconds.coerceIn(0, totalSeconds)
                val startedAt = if (existingDraft.sessionStartedAtMillis > 0L) {
                    existingDraft.sessionStartedAtMillis
                } else {
                    now - (restoredElapsedBase * 1_000L)
                }
                val deadlineAt = when {
                    existingDraft.mode != ExamMode.TIMED_EXAM -> 0L
                    existingDraft.deadlineAtMillis > 0L -> existingDraft.deadlineAtMillis
                    else -> now + (restoredRemainingBase * 1_000L)
                }
                val (computedRemaining, computedElapsed) = computeClockValues(
                    mode = existingDraft.mode,
                    totalSeconds = totalSeconds,
                    sessionStartedAtMillis = startedAt,
                    deadlineAtMillis = deadlineAt,
                    nowMillis = now
                )
                ExamSessionUiState.Active(
                    exam = exam,
                    mode = existingDraft.mode,
                    currentIndex = existingDraft.currentIndex.coerceIn(0, exam.questions.lastIndex),
                    answers = sanitizedAnswers,
                    flaggedQuestions = sanitizedFlags,
                    remainingSeconds = computedRemaining,
                    elapsedSeconds = computedElapsed,
                    sessionStartedAtMillis = startedAt,
                    deadlineAtMillis = deadlineAt
                )
            } else {
                val deadlineAt = if (requestedMode == ExamMode.TIMED_EXAM) {
                    now + (totalSeconds * 1_000L)
                } else {
                    0L
                }
                ExamSessionUiState.Active(
                    exam = exam,
                    mode = requestedMode,
                    currentIndex = 0,
                    answers = emptyMap(),
                    flaggedQuestions = emptySet(),
                    remainingSeconds = totalSeconds,
                    elapsedSeconds = 0,
                    sessionStartedAtMillis = now,
                    deadlineAtMillis = deadlineAt
                )
            }

            _uiState.value = initialState
            if (restartSession || (existingDraft != null && existingDraft.deadlineAtMillis == 0L && requestedMode == ExamMode.TIMED_EXAM)) {
                saveDraftNow(initialState)
            }
            if (initialState.mode == ExamMode.TIMED_EXAM && initialState.remainingSeconds == 0 && !autoSubmitTriggered) {
                autoSubmitTriggered = true
                _autoExpiredEvent.value = true
            } else {
                startTimerIfNeeded()
            }
        }
    }

    private fun startTimerIfNeeded() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var tickCount = 0
            while (true) {
                delay(1_000L)
                tickCount += 1
                syncClock(persistPeriodic = tickCount % 15 == 0)
            }
        }
    }

    /**
     * Recomputes remaining/elapsed time from persisted wall-clock anchors so backgrounding,
     * Doze throttling, and process restarts keep accurate exam timing.
     */
    fun syncClock(persistPeriodic: Boolean = false) {
        val active = _uiState.value as? ExamSessionUiState.Active ?: return
        if (active.isSubmitting || hasSubmitted) return
        val totalSeconds = (active.exam.timeLimitMinutes.coerceAtLeast(1)) * 60
        val (nextRemaining, nextElapsed) = computeClockValues(
            mode = active.mode,
            totalSeconds = totalSeconds,
            sessionStartedAtMillis = active.sessionStartedAtMillis,
            deadlineAtMillis = active.deadlineAtMillis,
            nowMillis = clockMillis()
        )
        if (nextRemaining != active.remainingSeconds || nextElapsed != active.elapsedSeconds) {
            _uiState.update { state ->
                val cur = state as? ExamSessionUiState.Active ?: return@update state
                cur.copy(remainingSeconds = nextRemaining, elapsedSeconds = nextElapsed)
            }
        }
        if (persistPeriodic) {
            (_uiState.value as? ExamSessionUiState.Active)?.let { persistDraftAsync(it) }
        }
        if (active.mode == ExamMode.TIMED_EXAM && nextRemaining == 0 && !autoSubmitTriggered) {
            autoSubmitTriggered = true
            _autoExpiredEvent.value = true
        }
    }

    fun consumeAutoExpiredEvent() {
        _autoExpiredEvent.value = false
    }

    fun clearPersistenceError() {
        updateActive { it.copy(persistenceError = null) }
    }

    fun selectAnswer(questionNumber: Int, optionIndex: Int) {
        val updated = updateActive { state ->
            val question = state.exam.questions.firstOrNull { it.number == questionNumber }
                ?: return@updateActive state
            if (optionIndex !in question.options.indices) return@updateActive state
            state.copy(
                answers = state.answers + (questionNumber to optionIndex),
                persistenceError = null
            )
        } ?: return
        persistDraftAsync(updated)
    }

    fun toggleFlag(questionNumber: Int) {
        val updated = updateActive { state ->
            if (state.exam.questions.none { it.number == questionNumber }) return@updateActive state
            val next = if (state.flaggedQuestions.contains(questionNumber)) {
                state.flaggedQuestions - questionNumber
            } else {
                state.flaggedQuestions + questionNumber
            }
            state.copy(flaggedQuestions = next, persistenceError = null)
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
        syncClock(persistPeriodic = false)
        val snapshot = (_uiState.value as? ExamSessionUiState.Active) ?: active
        timerJob?.cancel()
        viewModelScope.launch {
            val saved = draftMutex.withLock {
                if (hasSubmitted) {
                    true
                } else {
                    saveDraftNow(snapshot).isSuccess
                }
            }
            if (saved) {
                onDone()
            } else {
                updateActive { it.copy(persistenceError = ExamPersistenceError.SAVE_FAILED) }
                startTimerIfNeeded()
            }
        }
    }

    fun saveDraftSilently() {
        syncClock(persistPeriodic = false)
        val active = _uiState.value as? ExamSessionUiState.Active ?: return
        if (active.isSubmitting || hasSubmitted) return
        persistDraftAsync(active)
    }

    fun submitExam(onSubmitted: (ExamAttempt) -> Unit) {
        val active = _uiState.value as? ExamSessionUiState.Active ?: return
        if (active.isSubmitting || hasSubmitted) return
        syncClock(persistPeriodic = false)
        val snapshot = (_uiState.value as? ExamSessionUiState.Active) ?: active
        hasSubmitted = true
        timerJob?.cancel()
        _uiState.update { state ->
            (state as? ExamSessionUiState.Active)?.copy(
                isSubmitting = true,
                showOmrSheet = false,
                showExitDialog = false,
                persistenceError = null
            ) ?: state
        }
        viewModelScope.launch {
            val result = try {
                draftMutex.withLock {
                    Result.success(
                        examRepository.submitExam(
                            exam = snapshot.exam,
                            mode = snapshot.mode,
                            answers = snapshot.answers,
                            flaggedQuestions = snapshot.flaggedQuestions,
                            elapsedSeconds = snapshot.elapsedSeconds,
                            timestampMillis = clockMillis()
                        )
                    )
                }
            } catch (ce: CancellationException) {
                hasSubmitted = false
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            val attempt = result.getOrNull()
            if (attempt != null) {
                onSubmitted(attempt)
            } else {
                hasSubmitted = false
                autoSubmitTriggered = false
                _uiState.update { state ->
                    (state as? ExamSessionUiState.Active)?.copy(
                        isSubmitting = false,
                        persistenceError = ExamPersistenceError.SUBMIT_FAILED
                    ) ?: state
                }
                startTimerIfNeeded()
            }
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
            val result = draftMutex.withLock {
                if (hasSubmitted) return@withLock Result.success(Unit)
                saveDraftNow(state)
            }
            if (result.isFailure && !hasSubmitted) {
                updateActive { it.copy(persistenceError = ExamPersistenceError.SAVE_FAILED) }
            }
        }
    }

    private suspend fun saveDraftNow(state: ExamSessionUiState.Active): Result<Unit> {
        return examRepository.saveDraft(
            ExamDraft(
                examId = state.exam.examId,
                mode = state.mode,
                currentIndex = state.currentIndex,
                answers = state.answers,
                flaggedQuestions = state.flaggedQuestions,
                remainingSeconds = state.remainingSeconds,
                elapsedSeconds = state.elapsedSeconds,
                updatedAtMillis = clockMillis(),
                sessionStartedAtMillis = state.sessionStartedAtMillis,
                deadlineAtMillis = state.deadlineAtMillis
            )
        )
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }

    companion object {
        internal fun computeClockValues(
            mode: ExamMode,
            totalSeconds: Int,
            sessionStartedAtMillis: Long,
            deadlineAtMillis: Long,
            nowMillis: Long
        ): Pair<Int, Int> {
            val safeTotal = totalSeconds.coerceAtLeast(1)
            return if (mode == ExamMode.TIMED_EXAM) {
                val remainingMs = (deadlineAtMillis - nowMillis).coerceAtLeast(0L)
                val remainingSec = ((remainingMs + 999L) / 1_000L).toInt().coerceIn(0, safeTotal)
                val elapsedSec = (safeTotal - remainingSec).coerceIn(0, safeTotal)
                remainingSec to elapsedSec
            } else {
                val elapsedMs = (nowMillis - sessionStartedAtMillis).coerceAtLeast(0L)
                val elapsedSec = (elapsedMs / 1_000L).toInt().coerceAtLeast(0)
                safeTotal to elapsedSec
            }
        }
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
