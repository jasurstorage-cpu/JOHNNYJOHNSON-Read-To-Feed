package com.example.ui.cookies

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CookieJarViewModel(
    readingRepository: ReadingRepository
) : ViewModel() {

    val uiState: StateFlow<StudyProgressSummary> = readingRepository.getStudyStats()
        .distinctUntilChanged()
        .map { snapshot -> StudyProgressCalculator.calculate(snapshot) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StudyProgressCalculator.calculate(StudyStatsSnapshot())
        )

    class Factory(
        private val readingRepository: ReadingRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CookieJarViewModel(readingRepository) as T
        }
    }
}
