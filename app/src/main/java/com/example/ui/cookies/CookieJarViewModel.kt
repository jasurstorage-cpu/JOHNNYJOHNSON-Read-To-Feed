package com.example.ui.cookies

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.WeeklyCookieTarget
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CookieJarViewModel(
    private val readingRepository: ReadingRepository,
    weeklyTargetFlow: Flow<WeeklyCookieTarget> = flowOf(WeeklyCookieTarget.STANDARD)
) : ViewModel() {

    private val clockTickMillis = MutableStateFlow(System.currentTimeMillis())

    val uiState: StateFlow<StudyProgressSummary> = combine(
        readingRepository.getStudyStats().distinctUntilChanged(),
        clockTickMillis,
        weeklyTargetFlow.distinctUntilChanged()
    ) { snapshot, nowMillis, weeklyTarget ->
        StudyProgressCalculator.calculate(
            snapshot = snapshot,
            nowMillis = nowMillis,
            weeklyTarget = weeklyTarget.cookies
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StudyProgressCalculator.calculate(StudyStatsSnapshot())
        )

    init {
        refreshStaleStats()
    }

    fun refreshStaleStats(nowMillis: Long = System.currentTimeMillis()) {
        clockTickMillis.value = nowMillis
        viewModelScope.launch(Dispatchers.IO) {
            readingRepository.refreshStaleStudyStats(nowMillis)
        }
    }

    class Factory(
        private val readingRepository: ReadingRepository,
        private val weeklyTargetFlow: Flow<WeeklyCookieTarget> = flowOf(WeeklyCookieTarget.STANDARD)
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CookieJarViewModel(readingRepository, weeklyTargetFlow) as T
        }
    }
}
