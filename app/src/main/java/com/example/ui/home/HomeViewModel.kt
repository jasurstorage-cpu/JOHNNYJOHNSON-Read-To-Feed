package com.example.ui.home

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.NewYearEventProgress
import com.example.data.local.SampleArticleSeeder
import com.example.data.remote.firebase.AdminRepository
import com.example.data.remote.firebase.AppConfigBundle
import com.example.data.remote.firebase.GlobalAnnouncementConfig
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.data.remote.firebase.NewYearEventConfig
import com.example.data.remote.firebase.UpdatePromptConfig
import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.ReadingSummary
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.TopikLevel
import com.example.domain.model.WeeklyCookieTarget
import com.example.domain.repository.ReadingRepository
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
data class HomeNewYearEventUiState(
    val visible: Boolean = false,
    val cookies: Int = 0,
    val targetCookies: Int = NewYearEventConfig.DEFAULT_TARGET_COOKIES,
    val endDateIso: String = NewYearEventConfig.DEFAULT_END_DATE_ISO,
    val unlocked: Boolean = false,
    val isClaiming: Boolean = false
) {
    val canClaim: Boolean
        get() = visible && !unlocked && cookies >= targetCookies

    val progressFraction: Float
        get() = if (targetCookies <= 0) 0f else (cookies.toFloat() / targetCookies.toFloat()).coerceIn(0f, 1f)
}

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
        val isAdmin: Boolean = false,
        val activeAnnouncement: GlobalAnnouncementConfig? = null,
        val activeUpdatePrompt: UpdatePromptConfig? = null,
        val newYearEvent: HomeNewYearEventUiState = HomeNewYearEventUiState(),
        val unreadQueueCount: Int = 0,
        val nextQueuedReading: ReadingSummary? = null,
        val queuedReadings: List<ReadingSummary> = emptyList(),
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
    private val onConsumeQuizBonus: (Long) -> Unit = {},
    private val adminRepository: AdminRepository? = null,
    private val leaderboardRepository: LeaderboardRepository? = null,
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val clockMs: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private companion object {
        const val PAGE_SIZE = 15
        const val CALENDAR_PAST_DAYS = 21
        const val CALENDAR_FUTURE_DAYS = 3
    }

    private val isGenerating = MutableStateFlow(false)
    private val pageLimit = MutableStateFlow(PAGE_SIZE)
    private val selectedDate = MutableStateFlow<Long?>(null)
    private val clockTickMillis = MutableStateFlow(clockMs())
    private val localDismissedAnnouncementSig = MutableStateFlow("")
    private val localDismissedUpdateSig = MutableStateFlow("")
    private val isClaimingNewYearReward = MutableStateFlow(false)

    private var lastDisplayedBaseline: StudyAnimationBaseline? = null
    private var lastWarmedIds: Set<String> = emptySet()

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
                val (startMillis, endMillis) = LocalDayUtil.studyDayRangeMillis(date)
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
            onboardingCompleted && lastSeenVersionCode < currentVersionCode
        }.distinctUntilChanged()
    } else {
        flowOf(false)
    }

    private val leaderboardEnabledFlow: Flow<Boolean> =
        settingsDataStore?.leaderboardEnabledFlow?.distinctUntilChanged() ?: flowOf(true)

    private val hasSeenLeaderboardPromptFlow: Flow<Boolean> =
        settingsDataStore?.hasSeenLeaderboardPromptFlow?.distinctUntilChanged() ?: flowOf(true)

    private val isAdminFlow: Flow<Boolean> =
        adminRepository?.isAdminFlow ?: flowOf(false)

    private val appConfigFlow: Flow<AppConfigBundle> =
        adminRepository?.appConfigFlow ?: flowOf(AppConfigBundle())

    private val dismissedAnnouncementFlow: Flow<String> =
        settingsDataStore?.dismissedAnnouncementSignatureFlow?.distinctUntilChanged()
            ?: localDismissedAnnouncementSig

    private val dismissedUpdateFlow: Flow<String> =
        settingsDataStore?.dismissedUpdateSignatureFlow?.distinctUntilChanged()
            ?: localDismissedUpdateSig

    private val newYearProgressFlow: Flow<NewYearEventProgress> =
        settingsDataStore?.newYearEventProgressFlow?.distinctUntilChanged()
            ?: flowOf(NewYearEventProgress())

    private val newYearEventStateFlow: Flow<HomeNewYearEventUiState> = combine(
        appConfigFlow,
        newYearProgressFlow,
        isClaimingNewYearReward,
        clockTickMillis
    ) { config, progress, isClaiming, nowMillis ->
        val nyConfig = config.newYearEvent
        val todayIso = LocalDayUtil.studyDayDateString(nowMillis)
        val target = nyConfig.effectiveTargetCookies()
        val withinWindow = nyConfig.isWithinEventWindow(todayIso)
        val visible = nyConfig.enabled && (withinWindow || progress.unlocked || progress.cookies >= target)
        HomeNewYearEventUiState(
            visible = visible,
            cookies = progress.cookies,
            targetCookies = target,
            endDateIso = nyConfig.normalizedEndDateIso(),
            unlocked = progress.unlocked,
            isClaiming = isClaiming
        )
    }.distinctUntilChanged()

    private val offlineQueueFlow: Flow<OfflineQueueOverlay> = combine(
        readingRepository.getUnreadQueuedCountFlow().distinctUntilChanged(),
        readingRepository.getUnreadQueuedReadings().distinctUntilChanged()
    ) { count, queuedList ->
        OfflineQueueOverlay(
            count = count.coerceAtLeast(0),
            nextReading = queuedList.firstOrNull(),
            queuedReadings = queuedList
        )
    }.distinctUntilChanged()

    private val adminOverlayFlow: Flow<AdminHomeOverlay> = combine(
        isAdminFlow,
        appConfigFlow,
        dismissedAnnouncementFlow,
        dismissedUpdateFlow,
        newYearEventStateFlow
    ) { isAdmin, config, dismissedAnnSig, dismissedUpdSig, nyEventState ->
        val announcement = config.announcement.takeIf { ann ->
            ann.enabled &&
                (ann.messageEn.isNotBlank() || ann.messageRu.isNotBlank()) &&
                ann.dismissalSignature() != dismissedAnnSig
        }
        val updatePrompt = config.update.takeIf { upd ->
            upd.shouldShowFor(currentVersionCode) &&
                upd.dismissalSignature() != dismissedUpdSig
        }
        AdminHomeOverlay(
            isAdmin = isAdmin,
            announcement = announcement,
            updatePrompt = updatePrompt,
            newYearEvent = nyEventState
        )
    }.distinctUntilChanged()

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
            hasSeenLeaderboardPromptFlow,
            adminOverlayFlow,
            offlineQueueFlow,
            clockTickMillis
        ) { enabled, seen, adminOverlay, queueOverlay, nowMillis ->
            Quintuple(enabled, seen, adminOverlay, queueOverlay, nowMillis)
        }
    ) { (readings, totalCount, activeDates, showWhatsNew), (currentSelectedDate, generating, studySummary, bonusEvent), (leaderboardEnabled, hasSeenPrompt, adminOverlay, queueOverlay, nowMillis) ->
        val calendarSnapshot = buildCalendarSnapshot(
            activeDates = activeDates,
            selectedDate = currentSelectedDate,
            todayTimestampMillis = nowMillis
        )

        val warmCandidates = buildList {
            readings.take(5).forEach { add(it.id) }
            queueOverlay.nextReading?.id?.let { add(it) }
        }
        warmReadingsIfNeeded(warmCandidates)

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
            isAdmin = adminOverlay.isAdmin,
            activeAnnouncement = adminOverlay.announcement,
            activeUpdatePrompt = adminOverlay.updatePrompt,
            newYearEvent = adminOverlay.newYearEvent,
            unreadQueueCount = queueOverlay.count,
            nextQueuedReading = queueOverlay.nextReading,
            queuedReadings = queueOverlay.queuedReadings,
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

    fun refreshStaleStats(nowMillis: Long = clockMs()) {
        clockTickMillis.value = nowMillis
        viewModelScope.launch(Dispatchers.IO) {
            readingRepository.refreshStaleStudyStats(nowMillis)
        }
        adminRepository?.let { repo ->
            viewModelScope.launch(Dispatchers.IO) {
                coroutineScope {
                    async { repo.verifyAdminStatus(forceRefresh = false) }
                    async { repo.refreshAppConfig() }
                }
            }
        }
    }

    private fun warmReadingsIfNeeded(ids: List<String>) {
        val targetIds = ids.filter { it.isNotBlank() }.distinct().toSet()
        if (targetIds.isEmpty() || targetIds == lastWarmedIds) return
        val toWarm = targetIds - lastWarmedIds
        lastWarmedIds = targetIds
        if (toWarm.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            toWarm.forEach { id ->
                runCatching { readingRepository.preloadReading(id) }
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

    fun consumeQuizBonus(timestampMs: Long) {
        onConsumeQuizBonus(timestampMs)
    }

    fun dismissWhatsNew() {
        val store = settingsDataStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            store.saveLastSeenVersionCode(currentVersionCode)
        }
    }

    fun markLeaderboardPromptSeen() {
        val store = settingsDataStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            store.setHasSeenLeaderboardPrompt(true)
        }
    }

    fun dismissAnnouncement(announcement: GlobalAnnouncementConfig) {
        val signature = announcement.dismissalSignature()
        localDismissedAnnouncementSig.value = signature
        val store = settingsDataStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            store.saveDismissedAnnouncementSignature(signature)
        }
    }

    fun dismissUpdatePrompt(updatePrompt: UpdatePromptConfig) {
        val signature = updatePrompt.dismissalSignature()
        localDismissedUpdateSig.value = signature
        val store = settingsDataStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            store.saveDismissedUpdateSignature(signature)
        }
    }

    fun claimNewYearEventReward() {
        if (isClaimingNewYearReward.value) return
        val store = settingsDataStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            isClaimingNewYearReward.value = true
            try {
                val nowMillis = clockMs()
                val todayIso = LocalDayUtil.studyDayDateString(nowMillis)
                val nyConfig = adminRepository?.appConfigFlow?.value?.newYearEvent
                if (nyConfig == null || !nyConfig.enabled || !nyConfig.isWithinEventWindow(todayIso)) return@launch
                val progress = store.newYearEventProgressFlow.first()
                val target = nyConfig.effectiveTargetCookies()
                if (!progress.unlocked && progress.cookies >= target) {
                    readingRepository.awardSpareCarrot(nowMillis)
                    store.unlockNewYear2026Status()
                    leaderboardRepository?.syncQuietly(force = true)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("HomeViewModel", "Failed claiming New Year reward: ${e.message}")
            } finally {
                isClaimingNewYearReward.value = false
            }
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

    private data class AdminHomeOverlay(
        val isAdmin: Boolean,
        val announcement: GlobalAnnouncementConfig?,
        val updatePrompt: UpdatePromptConfig?,
        val newYearEvent: HomeNewYearEventUiState
    )

    private data class OfflineQueueOverlay(
        val count: Int = 0,
        val nextReading: ReadingSummary? = null,
        val queuedReadings: List<ReadingSummary> = emptyList()
    )

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    private data class Quintuple<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    private data class CalendarSnapshot(
        val days: List<StreakCalendarDay>,
        val todayIndex: Int,
        val inspectedDayIsActive: Boolean,
        val inspectedDayIsToday: Boolean
    )

    private fun buildCalendarSnapshot(
        activeDates: Set<Long>,
        selectedDate: Long?,
        todayTimestampMillis: Long
    ): CalendarSnapshot {
        val todayEpochDay = LocalDayUtil.epochDayFromTimestamp(todayTimestampMillis)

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
        private val onConsumeQuizBonus: (Long) -> Unit = {},
        private val adminRepository: AdminRepository? = null,
        private val leaderboardRepository: LeaderboardRepository? = null,
        private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
        private val clockMs: () -> Long = System::currentTimeMillis
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                readingRepository = readingRepository,
                sampleArticleSeeder = sampleArticleSeeder,
                settingsDataStore = settingsDataStore,
                quizBonusEventsFlow = quizBonusEventsFlow,
                onConsumeQuizBonus = onConsumeQuizBonus,
                adminRepository = adminRepository,
                leaderboardRepository = leaderboardRepository,
                currentVersionCode = currentVersionCode,
                clockMs = clockMs
            ) as T
        }
    }
}
