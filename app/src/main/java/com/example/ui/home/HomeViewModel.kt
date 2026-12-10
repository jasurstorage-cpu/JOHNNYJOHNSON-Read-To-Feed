package com.example.ui.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.SampleArticleSeeder
import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.ReadingSummary
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.TopikLevel
import com.example.domain.model.WeeklyCookieTarget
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
data class StudyAnimationBaseline(
    val stageIndex: Int,
    val stageProgress: Float,
    val weeklyProgress: Float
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
        val studyProgress: StudyProgressSummary = StudyProgressCalculator.calculate(StudyStatsSnapshot()),
        val pendingQuizBonus: QuizBonusEvent? = null,
        val showWhatsNewDialog: Boolean = false,
        val leaderboardEnabled: Boolean = true,
        val hasSeenLeaderboardPrompt: Boolean = true,
        val hasMore: Boolean = false,
        val isGenerating: Boolean = false
    ) : HomeUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val readingRepository: ReadingRepository,
    private val sampleArticleSeeder: SampleArticleSeeder? = null,
    private val settingsDataStore: ApiKeyDataStore? = null,
    quizBonusEventsFlow: Flow<QuizBonusEvent?> = flowOf(null),
    private val onConsumeQuizBonus: (Long) -> Unit = {}
) : ViewModel() {

    private companion object {
        const val PAGE_SIZE = 15
        const val CALENDAR_PAST_DAYS = 21
        const val CALENDAR_FUTURE_DAYS = 3
    }

    private val isGenerating = MutableStateFlow(false)
    private val pageLimit = MutableStateFlow(PAGE_SIZE)
    private val selectedDate = MutableStateFlow<Long?>(null)
    private val clockTickMillis = MutableStateFlow(System.currentTimeMillis())

    private var lastDisplayedBaseline: StudyAnimationBaseline? = null

    private val activeDatesFlow: Flow<Set<Long>> = combine(
        readingRepository.getQualifiedStudyDates(),
        readingRepository.getStudyStats()
    ) { qualifiedDates, stats ->
        val days = HashSet<Long>(qualifiedDates.size + 1)
        for (dateStr in qualifiedDates) {
            LocalDayUtil.epochDayFromDateString(dateStr)?.let(days::add)
        }
        if (stats.lastQualifiedStreakDate.isNotBlank()) {
            LocalDayUtil.epochDayFromDateString(stats.lastQualifiedStreakDate)?.let(days::add)
        }
        days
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

    private val weeklyTargetFlow: Flow<WeeklyCookieTarget> =
        settingsDataStore?.weeklyCookieTargetFlow ?: flowOf(WeeklyCookieTarget.STANDARD)

    private val studyProgressFlow: Flow<StudyProgressSummary> = combine(
        readingRepository.getStudyStats().distinctUntilChanged(),
        clockTickMillis,
        weeklyTargetFlow.distinctUntilChanged()
    ) { snapshot, nowMillis, weeklyTarget ->
        StudyProgressCalculator.calculate(
            snapshot = snapshot,
            nowMillis = nowMillis,
            weeklyTarget = weeklyTarget.cookies
        )
    }.distinctUntilChanged()

    private val showWhatsNewFlow: Flow<Boolean> = if (settingsDataStore != null) {
        combine(
            settingsDataStore.onboardingCompletedFlow,
            settingsDataStore.lastSeenVersionCodeFlow
        ) { onboardingCompleted, lastSeenVersionCode ->
            onboardingCompleted && lastSeenVersionCode < BuildConfig.VERSION_CODE
        }.distinctUntilChanged()
    } else {
        flowOf(false)
    }

    private val leaderboardEnabledFlow: Flow<Boolean> =
        settingsDataStore?.leaderboardEnabledFlow?.distinctUntilChanged() ?: flowOf(true)

    private val hasSeenLeaderboardPromptFlow: Flow<Boolean> =
        settingsDataStore?.hasSeenLeaderboardPromptFlow?.distinctUntilChanged() ?: flowOf(true)

    val uiState: StateFlow<HomeUiState> = combine(
        combine(
            readingsFlow,
            readingRepository.getReadingCountFlow(),
            activeDatesFlow,
            showWhatsNewFlow
        ) { readings, totalCount, activeDates, showWhatsNew ->
            Quadruple(readings, totalCount, activeDates, showWhatsNew)
        },
        combine(
            selectedDate,
            isGenerating,
            studyProgressFlow,
            quizBonusEventsFlow
        ) { currentSelectedDate, generating, studySummary, bonusEvent ->
            Quadruple(currentSelectedDate, generating, studySummary, bonusEvent)
        },
        combine(
            leaderboardEnabledFlow,
            hasSeenLeaderboardPromptFlow
        ) { enabled, seen -> enabled to seen }
    ) { (readings, totalCount, activeDates, showWhatsNew), (currentSelectedDate, generating, studySummary, bonusEvent), (leaderboardEnabled, hasSeenPrompt) ->
        val calendarSnapshot = buildCalendarSnapshot(
            activeDates = activeDates,
            selectedDate = currentSelectedDate
        )

        HomeUiState.Success(
            historyReadings = readings,
            calendarDays = calendarSnapshot.days,
            activeDates = activeDates,
            selectedDate = currentSelectedDate,
            streakDays = studySummary.currentStreakDays,
            todayCalendarIndex = calendarSnapshot.todayIndex,
            inspectedDayIsActive = calendarSnapshot.inspectedDayIsActive,
            inspectedDayIsToday = calendarSnapshot.inspectedDayIsToday,
            studyProgress = studySummary,
            pendingQuizBonus = bonusEvent,
            showWhatsNewDialog = showWhatsNew,
            leaderboardEnabled = leaderboardEnabled,
            hasSeenLeaderboardPrompt = hasSeenPrompt,
            hasMore = currentSelectedDate == null && readings.size < totalCount,
            isGenerating = generating
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState.Loading
    )

    init {
        refreshStaleStats()
        sampleArticleSeeder?.let { seeder ->
            viewModelScope.launch(Dispatchers.IO) {
                seeder.seedIfNeeded()
            }
        }
    }

    fun refreshStaleStats(nowMillis: Long = System.currentTimeMillis()) {
        clockTickMillis.value = nowMillis
        viewModelScope.launch(Dispatchers.IO) {
            readingRepository.refreshStaleStudyStats(nowMillis)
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

    fun consumeQuizBonus(timestampMs: Long) {
        onConsumeQuizBonus(timestampMs)
    }

    fun dismissWhatsNew() {
        val store = settingsDataStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            store.saveLastSeenVersionCode(BuildConfig.VERSION_CODE)
        }
    }

    fun markLeaderboardPromptSeen() {
        val store = settingsDataStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            store.setHasSeenLeaderboardPrompt(true)
        }
    }

    fun getReturnAnimationBaseline(summary: StudyProgressSummary): StudyAnimationBaseline {
        return lastDisplayedBaseline ?: StudyAnimationBaseline(
            stageIndex = summary.stage.index,
            stageProgress = summary.stageProgress,
            weeklyProgress = summary.weeklyProgress
        )
    }

    fun recordDisplayedStudyProgress(
        stageIndex: Int,
        stageProgress: Float,
        weeklyProgress: Float
    ) {
        lastDisplayedBaseline = StudyAnimationBaseline(
            stageIndex = stageIndex,
            stageProgress = stageProgress.coerceIn(0f, 1f),
            weeklyProgress = weeklyProgress.coerceIn(0f, 1f)
        )
    }

    fun generateNewReading(topic: String, level: TopikLevel) {
        if (isGenerating.value) return
        viewModelScope.launch {
            isGenerating.value = true
            try {
                readingRepository.generateAndSaveReading(topic, level)
            } finally {
                isGenerating.value = false
            }
        }
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    private data class CalendarSnapshot(
        val days: List<StreakCalendarDay>,
        val todayIndex: Int,
        val inspectedDayIsActive: Boolean,
        val inspectedDayIsToday: Boolean
    )

    private fun buildCalendarSnapshot(
        activeDates: Set<Long>,
        selectedDate: Long?
    ): CalendarSnapshot {
        val todayEpochDay = LocalDayUtil.epochDayFromTimestamp(System.currentTimeMillis())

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
            todayIndex = CALENDAR_PAST_DAYS,
            inspectedDayIsActive = inspectedDay in activeDates,
            inspectedDayIsToday = inspectedDay == todayEpochDay
        )
    }

    class Factory(
        private val readingRepository: ReadingRepository,
        private val sampleArticleSeeder: SampleArticleSeeder? = null,
        private val settingsDataStore: ApiKeyDataStore? = null,
        private val quizBonusEventsFlow: Flow<QuizBonusEvent?> = flowOf(null),
        private val onConsumeQuizBonus: (Long) -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                readingRepository = readingRepository,
                sampleArticleSeeder = sampleArticleSeeder,
                settingsDataStore = settingsDataStore,
                quizBonusEventsFlow = quizBonusEventsFlow,
                onConsumeQuizBonus = onConsumeQuizBonus
            ) as T
        }
    }
}
