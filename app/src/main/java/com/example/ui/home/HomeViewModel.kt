package com.example.ui.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.SampleArticleSeeder
import com.example.domain.model.ReadingSummary
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.domain.model.TopikLevel
import com.example.domain.repository.ReadingRepository
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class StreakCalendarDay(
    val epochDay: Long,
    val dayOfWeek: Int,
    val dayOfMonth: Int,
    val isToday: Boolean,
    val isActive: Boolean,
    val isSelected: Boolean
)

@Immutable
sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(
        val historyReadings: List<ReadingSummary>,
        val calendarDays: List<StreakCalendarDay> = emptyList(),
        val activeDates: Set<Long> = emptySet(),
        val selectedDate: Long? = null,
        val streakDays: Int = 0,
        val todayCalendarIndex: Int = 0,
        val inspectedDayIsActive: Boolean = false,
        val inspectedDayIsToday: Boolean = true,
        val studyProgress: StudyProgressSummary = StudyProgressCalculator.calculate(0L),
        val hasMore: Boolean = false,
        val isGenerating: Boolean = false
    ) : HomeUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val readingRepository: ReadingRepository,
    private val sampleArticleSeeder: SampleArticleSeeder? = null,
    private val settingsDataStore: ApiKeyDataStore? = null
) : ViewModel() {

    private companion object {
        const val PAGE_SIZE = 15
        const val CALENDAR_PAST_DAYS = 21
        const val CALENDAR_FUTURE_DAYS = 3
    }

    private val isGenerating = MutableStateFlow(false)
    private val pageLimit = MutableStateFlow(PAGE_SIZE)
    private val selectedDate = MutableStateFlow<Long?>(null)

    private var lastDisplayedStageIndex: Int? = null
    private var lastDisplayedProgress: Float? = null

    private val activeSessionTimestampsFlow: Flow<List<Long>> = settingsDataStore
        ?.reminderPreferencesFlow
        ?.map { prefs ->
            if (prefs.lastReadingActivityAt > 0L) listOf(prefs.lastReadingActivityAt) else emptyList()
        }
        ?.distinctUntilChanged()
        ?: flowOf(emptyList())

    private val activeDatesFlow: Flow<Set<Long>> = combine(
        readingRepository.getActivityTimestamps(),
        activeSessionTimestampsFlow
    ) { repoTimestamps, sessionTimestamps ->
        LocalDayUtil.activeEpochDays(repoTimestamps + sessionTimestamps)
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()

    private val readingsFlow: Flow<List<ReadingSummary>> = combine(
        selectedDate,
        pageLimit
    ) { date, limit -> date to limit }
        .flatMapLatest { (date, limit) ->
            if (date == null) {
                readingRepository.getReadingSummaries(limit)
            } else {
                val (startMillis, endMillis) = LocalDayUtil.dayRangeMillis(date)
                readingRepository.getReadingSummariesByDayRange(startMillis, endMillis)
            }
        }

    private val studyProgressFlow: Flow<StudyProgressSummary> = readingRepository.getTotalStudySeconds()
        .distinctUntilChanged()
        .map { totalSeconds -> StudyProgressCalculator.calculate(totalSeconds) }

    val uiState: StateFlow<HomeUiState> = combine(
        combine(
            readingsFlow,
            readingRepository.getReadingCountFlow(),
            activeDatesFlow
        ) { readings, totalCount, activeDates ->
            Triple(readings, totalCount, activeDates)
        },
        combine(
            selectedDate,
            isGenerating,
            studyProgressFlow
        ) { currentSelectedDate, generating, studySummary ->
            Triple(currentSelectedDate, generating, studySummary)
        }
    ) { (readings, totalCount, activeDates), (currentSelectedDate, generating, studySummary) ->
        val calendarSnapshot = buildCalendarSnapshot(
            activeDates = activeDates,
            selectedDate = currentSelectedDate
        )

        HomeUiState.Success(
            historyReadings = readings,
            calendarDays = calendarSnapshot.days,
            activeDates = activeDates,
            selectedDate = currentSelectedDate,
            streakDays = calendarSnapshot.streakDays,
            todayCalendarIndex = calendarSnapshot.todayIndex,
            inspectedDayIsActive = calendarSnapshot.inspectedDayIsActive,
            inspectedDayIsToday = calendarSnapshot.inspectedDayIsToday,
            studyProgress = studySummary,
            hasMore = currentSelectedDate == null && readings.size < totalCount,
            isGenerating = generating
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState.Loading
    )

    init {
        sampleArticleSeeder?.let { seeder ->
            viewModelScope.launch(Dispatchers.IO) {
                seeder.seedIfNeeded()
            }
        }
    }

    fun selectDate(epochDay: Long) {
        selectedDate.update { current ->
            if (current == epochDay) null else epochDay
        }
    }

    fun clearDateFilter() {
        selectedDate.value = null
    }

    fun loadNextPage() {
        if (selectedDate.value != null) return
        pageLimit.update { current -> current + PAGE_SIZE }
    }

    fun getReturnAnimationStartProgress(
        currentStageIndex: Int,
        currentProgress: Float
    ): Float {
        val prevStage = lastDisplayedStageIndex ?: return currentProgress
        val prevProgress = lastDisplayedProgress ?: return currentProgress
        return when {
            currentStageIndex > prevStage -> 0f
            currentStageIndex == prevStage && currentProgress >= prevProgress -> prevProgress
            else -> currentProgress
        }
    }

    fun recordDisplayedStudyProgress(stageIndex: Int, progress: Float) {
        lastDisplayedStageIndex = stageIndex
        lastDisplayedProgress = progress.coerceIn(0f, 1f)
    }

    fun generateNewReading(topic: String, level: TopikLevel) {
        if (isGenerating.value) return
        viewModelScope.launch {
            isGenerating.value = true
            readingRepository.generateAndSaveReading(topic, level)
            isGenerating.value = false
        }
    }

    private data class CalendarSnapshot(
        val days: List<StreakCalendarDay>,
        val streakDays: Int,
        val todayIndex: Int,
        val inspectedDayIsActive: Boolean,
        val inspectedDayIsToday: Boolean
    )

    private fun buildCalendarSnapshot(
        activeDates: Set<Long>,
        selectedDate: Long?
    ): CalendarSnapshot {
        val todayEpochDay = LocalDayUtil.epochDayFromTimestamp(System.currentTimeMillis())
        val streak = LocalDayUtil.computeStreakDays(
            activeEpochDays = activeDates,
            todayEpochDay = todayEpochDay
        )

        val totalDays = CALENDAR_PAST_DAYS + CALENDAR_FUTURE_DAYS + 1
        val days = ArrayList<StreakCalendarDay>(totalDays)
        for (offset in -CALENDAR_PAST_DAYS..CALENDAR_FUTURE_DAYS) {
            val epochDay = todayEpochDay + offset
            val meta = LocalDayUtil.dayMetadata(epochDay)
            days.add(
                StreakCalendarDay(
                    epochDay = epochDay,
                    dayOfWeek = meta.dayOfWeek,
                    dayOfMonth = meta.dayOfMonth,
                    isToday = epochDay == todayEpochDay,
                    isActive = epochDay in activeDates,
                    isSelected = selectedDate != null && epochDay == selectedDate
                )
            )
        }

        val inspectedDay = selectedDate ?: todayEpochDay
        return CalendarSnapshot(
            days = days,
            streakDays = streak,
            todayIndex = CALENDAR_PAST_DAYS,
            inspectedDayIsActive = inspectedDay in activeDates,
            inspectedDayIsToday = inspectedDay == todayEpochDay
        )
    }

    class Factory(
        private val readingRepository: ReadingRepository,
        private val sampleArticleSeeder: SampleArticleSeeder? = null,
        private val settingsDataStore: ApiKeyDataStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(readingRepository, sampleArticleSeeder, settingsDataStore) as T
        }
    }
}
