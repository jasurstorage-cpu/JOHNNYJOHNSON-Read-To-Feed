package com.example.ui.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.exam.ExamRepository
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExamResultsFilter {
    ALL,
    WRONG,
    FLAGGED
}

sealed interface ExamResultsUiState {
    data object Loading : ExamResultsUiState
    data object Error : ExamResultsUiState
    data class Success(
        val exam: ExamDocument,
        val attempt: ExamAttempt,
        val filter: ExamResultsFilter = ExamResultsFilter.ALL,
        val expandedQuestionNumbers: Set<Int> = emptySet()
    ) : ExamResultsUiState
}

class ExamResultsViewModel(
    private val examId: String,
    private val attemptId: String?,
    private val examRepository: ExamRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<ExamResultsUiState>(ExamResultsUiState.Loading)
    val uiState: StateFlow<ExamResultsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val exam = examRepository.loadExam(examId)
            val persistence = examRepository.ensurePersistenceLoaded()
            val attempt = if (!attemptId.isNullOrBlank()) {
                persistence.attemptsFor(examId).firstOrNull { it.attemptId == attemptId }
            } else {
                persistence.attemptsFor(examId).firstOrNull()
            }
            if (exam == null || attempt == null) {
                _uiState.value = ExamResultsUiState.Error
                return@launch
            }
            _uiState.value = ExamResultsUiState.Success(
                exam = exam,
                attempt = attempt
            )
        }
    }

    fun setFilter(filter: ExamResultsFilter) {
        _uiState.update { state ->
            (state as? ExamResultsUiState.Success)?.copy(filter = filter) ?: state
        }
    }

    fun toggleExpanded(questionNumber: Int) {
        _uiState.update { state ->
            val cur = state as? ExamResultsUiState.Success ?: return@update state
            val next = if (cur.expandedQuestionNumbers.contains(questionNumber)) {
                cur.expandedQuestionNumbers - questionNumber
            } else {
                cur.expandedQuestionNumbers + questionNumber
            }
            cur.copy(expandedQuestionNumbers = next)
        }
    }

    class Factory(
        private val examId: String,
        private val attemptId: String?,
        private val examRepository: ExamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExamResultsViewModel(
                examId = examId,
                attemptId = attemptId,
                examRepository = examRepository
            ) as T
        }
    }
}
