package com.example.ui.leaderboard

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.TopikDataLocator
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.LeaderboardPreferences
import com.example.data.remote.firebase.AdminRepository
import com.example.data.remote.firebase.AppConfigBundle
import com.example.data.remote.firebase.LeaderboardAuthManager
import com.example.data.remote.firebase.LeaderboardAuthResult
import com.example.data.remote.firebase.LeaderboardAuthUser
import com.example.data.remote.firebase.LeaderboardBoardData
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.data.remote.firebase.MaintenanceConfig
import com.example.data.remote.firebase.WeeklyChallengeConfig
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.repository.ReadingRepository
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LeaderboardTab {
    THIS_WEEK,
    ALL_TIME
}

enum class LeaderboardNotice(
    @param:StringRes val messageRes: Int,
    val isError: Boolean = false
) {
    SIGN_IN_CANCELLED(R.string.leaderboard_notice_cancelled, isError = false),
    NO_GOOGLE_ACCOUNT(R.string.leaderboard_notice_no_account, isError = true),
    NOT_CONFIGURED(R.string.leaderboard_notice_not_configured, isError = true),
    AUTH_FAILED(R.string.leaderboard_notice_auth_error, isError = true),
    LOAD_FAILED(R.string.leaderboard_notice_load_error, isError = true),
    PROFILE_SAVED(R.string.leaderboard_profile_saved, isError = false),
    PROFILE_SAVE_SYNC_PENDING(R.string.leaderboard_notice_save_error, isError = true),
    SIGNED_OUT(R.string.leaderboard_notice_signed_out, isError = false)
}

@Immutable
data class LeaderboardUiState(
    val selectedTab: LeaderboardTab = LeaderboardTab.THIS_WEEK,
    val leaderboardEnabled: Boolean = true,
    val isFirebaseConfigured: Boolean = false,
    val currentUser: LeaderboardAuthUser? = null,
    val preferences: LeaderboardPreferences = LeaderboardPreferences(),
    val localSummary: StudyProgressSummary = StudyProgressCalculator.calculate(StudyStatsSnapshot()),
    val weeklyBoard: LeaderboardBoardData = LeaderboardBoardData(),
    val allTimeBoard: LeaderboardBoardData = LeaderboardBoardData(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isAuthInProgress: Boolean = false,
    val isSavingProfile: Boolean = false,
    val notice: LeaderboardNotice? = null,
    val noticeDetail: String? = null,
    val isAdmin: Boolean = false,
    val maintenanceConfig: MaintenanceConfig = MaintenanceConfig(),
    val weeklyChallenge: WeeklyChallengeConfig = WeeklyChallengeConfig()
) {
    val activeBoard: LeaderboardBoardData
        get() = when (selectedTab) {
            LeaderboardTab.THIS_WEEK -> weeklyBoard
            LeaderboardTab.ALL_TIME -> allTimeBoard
        }

    fun scoreForEntry(entry: LeaderboardEntry): Int = when (selectedTab) {
        LeaderboardTab.THIS_WEEK -> entry.weeklyCookies
        LeaderboardTab.ALL_TIME -> entry.totalCookies
    }

    fun resolveProfile(
        targetUid: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): LeaderboardProfileUiState {
        val currentUid = currentUser?.uid
        val isOwn = targetUid.isNullOrBlank() || (currentUid != null && targetUid == currentUid)

        if (isOwn) {
            val resolvedName = preferences.leaderboardDisplayName
                .ifBlank { currentUser?.displayName.orEmpty() }
                .ifBlank { LeaderboardEntry.DEFAULT_DISPLAY_NAME }
            val ownFromBoard = currentUid?.let { findEntryByUid(it) }
            val rank = currentUid?.let { findRankInActiveBoard(it) }
            val entry = LeaderboardEntry(
                uid = currentUid.orEmpty(),
                displayName = resolvedName,
                bio = preferences.leaderboardBio,
                avatarIcon = preferences.leaderboardAvatarIcon,
                avatarColor = preferences.leaderboardAvatarColor,
                weeklyCookies = localSummary.weeklyCookies.coerceAtLeast(0),
                totalCookies = localSummary.totalCookies.coerceAtLeast(0),
                streakDays = localSummary.currentStreakDays.coerceAtLeast(0),
                bunnyStage = (localSummary.stage.index + 1).coerceIn(1, 5),
                weekId = ownFromBoard?.weekId ?: LocalDayUtil.studyIsoWeekId(nowMillis),
                updatedAt = ownFromBoard?.updatedAt ?: 0L,
                newYear2026Unlocked = preferences.newYear2026Unlocked
            )
            return LeaderboardProfileUiState(
                entry = entry,
                rank = rank,
                isOwnProfile = true,
                isSignedIn = currentUser != null
            )
        }

        val resolvedEntry = findEntryByUid(targetUid!!)
        val resolvedRank = findRankInActiveBoard(targetUid)
        return LeaderboardProfileUiState(
            entry = resolvedEntry,
            rank = resolvedRank,
            isOwnProfile = false,
            isSignedIn = currentUser != null
        )
    }

    private fun findEntryByUid(uid: String): LeaderboardEntry? {
        return activeBoard.entries.firstOrNull { it.uid == uid }
            ?: activeBoard.ownEntry?.takeIf { it.uid == uid }
            ?: weeklyBoard.entries.firstOrNull { it.uid == uid }
            ?: weeklyBoard.ownEntry?.takeIf { it.uid == uid }
            ?: allTimeBoard.entries.firstOrNull { it.uid == uid }
            ?: allTimeBoard.ownEntry?.takeIf { it.uid == uid }
    }

    private fun findRankInActiveBoard(uid: String): Int? {
        val idx = activeBoard.entries.indexOfFirst { it.uid == uid }
        if (idx >= 0) {
            return LeaderboardRepository.competitionRankForIndex(
                entries = activeBoard.entries,
                targetIndex = idx,
                scoreSelector = { scoreForEntry(it).coerceAtLeast(0) }
            )
        }
        if (activeBoard.ownEntry?.uid == uid) return activeBoard.ownRank
        return null
    }
}

@Immutable
data class LeaderboardProfileUiState(
    val entry: LeaderboardEntry?,
    val rank: Int?,
    val isOwnProfile: Boolean,
    val isSignedIn: Boolean
)

private data class InternalControlsState(
    val selectedTab: LeaderboardTab = LeaderboardTab.THIS_WEEK,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isAuthInProgress: Boolean = false,
    val isSavingProfile: Boolean = false,
    val notice: LeaderboardNotice? = null,
    val noticeDetail: String? = null
)

class LeaderboardViewModel(
    private val leaderboardRepository: LeaderboardRepository,
    private val authManager: LeaderboardAuthManager,
    private val dataStore: ApiKeyDataStore,
    private val readingRepository: ReadingRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val adminRepository: AdminRepository? = null
) : ViewModel() {

    private val controlsState = MutableStateFlow(InternalControlsState())

    private var loadJob: Job? = null
    private var syncJob: Job? = null
    private var loadJobTab: LeaderboardTab? = null

    @Volatile
    private var loadGeneration: Long = 0L

    @Volatile
    private var weeklyLoadFailed: Boolean = false

    @Volatile
    private var allTimeLoadFailed: Boolean = false

    private val localSummaryFlow = readingRepository.getStudyStats()
        .distinctUntilChanged()

    private val baseDataFlow = combine(
        authManager.authStateFlow,
        dataStore.leaderboardPreferencesFlow,
        localSummaryFlow,
        leaderboardRepository.weeklyBoardFlow,
        leaderboardRepository.allTimeBoardFlow
    ) { authUser, prefs, snapshot, weeklyCache, allTimeCache ->
        BaseDataSnapshot(
            currentUser = authUser,
            preferences = prefs,
            snapshot = snapshot,
            weeklyBoard = weeklyCache ?: LeaderboardBoardData(),
            allTimeBoard = allTimeCache ?: LeaderboardBoardData()
        )
    }

    private val adminStateFlow = combine(
        adminRepository?.isAdminFlow ?: flowOf(false),
        adminRepository?.appConfigFlow ?: flowOf(AppConfigBundle())
    ) { isAdmin, config -> isAdmin to config }

    val uiState: StateFlow<LeaderboardUiState> = combine(
        baseDataFlow,
        controlsState,
        adminStateFlow
    ) { base, controls, (isAdmin, config) ->
        val summary = StudyProgressCalculator.calculate(
            snapshot = base.snapshot,
            nowMillis = clockMillis()
        )
        LeaderboardUiState(
            selectedTab = controls.selectedTab,
            leaderboardEnabled = base.preferences.leaderboardEnabled,
            isFirebaseConfigured = authManager.isFirebaseConfigured(),
            currentUser = base.currentUser,
            preferences = base.preferences,
            localSummary = summary,
            weeklyBoard = base.weeklyBoard,
            allTimeBoard = base.allTimeBoard,
            isLoading = controls.isLoading,
            isRefreshing = controls.isRefreshing,
            isAuthInProgress = controls.isAuthInProgress,
            isSavingProfile = controls.isSavingProfile,
            notice = controls.notice,
            noticeDetail = controls.noticeDetail,
            isAdmin = isAdmin,
            maintenanceConfig = config.maintenance,
            weeklyChallenge = config.weeklyChallenge
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LeaderboardUiState(
            isFirebaseConfigured = authManager.isFirebaseConfigured(),
            currentUser = authManager.currentUser(),
            isAdmin = adminRepository?.isAdminFlow?.value ?: false,
            maintenanceConfig = adminRepository?.appConfigFlow?.value?.maintenance ?: MaintenanceConfig(),
            weeklyChallenge = adminRepository?.appConfigFlow?.value?.weeklyChallenge ?: WeeklyChallengeConfig()
        )
    )

    init {
        loadBoards(forceRefresh = false)
    }

    fun selectTab(tab: LeaderboardTab) {
        if (controlsState.value.selectedTab == tab) return
        controlsState.update { it.copy(selectedTab = tab, notice = null, noticeDetail = null) }
        refreshIfStale()
    }

    fun refresh() {
        loadBoards(forceRefresh = true)
    }

    fun refreshIfStale(
        maxAgeMillis: Long = DEFAULT_REFRESH_MAX_AGE_MILLIS,
        forceRefresh: Boolean = false
    ) {
        adminRepository?.let { repo ->
            viewModelScope.launch(ioDispatcher) {
                repo.verifyAdminStatus(forceRefresh = forceRefresh)
                repo.refreshAppConfig()
            }
        }
        if (!uiState.value.leaderboardEnabled) return
        val controls = controlsState.value
        val activeTab = controls.selectedTab
        if (!forceRefresh && loadJob?.isActive == true && loadJobTab == activeTab) return

        val (cachedBoard, repoLastFetchedAt, tabLoadFailed) = when (activeTab) {
            LeaderboardTab.THIS_WEEK -> Triple(
                leaderboardRepository.weeklyBoardFlow.value,
                leaderboardRepository.lastWeeklyFetchedAtMillis(),
                weeklyLoadFailed
            )
            LeaderboardTab.ALL_TIME -> Triple(
                leaderboardRepository.allTimeBoardFlow.value,
                leaderboardRepository.lastAllTimeFetchedAtMillis(),
                allTimeLoadFailed
            )
        }
        val hasLoadError = tabLoadFailed || controls.notice == LeaderboardNotice.LOAD_FAILED
        val isCacheEmpty = cachedBoard == null || cachedBoard.entries.isEmpty()
        val lastFetchedAtMillis = maxOf(repoLastFetchedAt, cachedBoard?.fetchedAtMillis ?: 0L)
        val isStale = lastFetchedAtMillis <= 0L || (clockMillis() - lastFetchedAtMillis) >= maxAgeMillis

        if (forceRefresh || isCacheEmpty || hasLoadError || isStale) {
            loadBoards(forceRefresh = true, targetTab = activeTab)
        }
    }

    fun dismissNotice() {
        controlsState.update { it.copy(notice = null, noticeDetail = null) }
    }

    fun signIn(context: Context) {
        if (controlsState.value.isAuthInProgress) return
        val activityContext = context.findActivity() ?: context
        controlsState.update { it.copy(isAuthInProgress = true, notice = null, noticeDetail = null) }
        viewModelScope.launch {
            try {
                when (val result = authManager.signIn(activityContext)) {
                    is LeaderboardAuthResult.Success -> {
                        leaderboardRepository.clearCache()
                        weeklyLoadFailed = false
                        allTimeLoadFailed = false
                        if (uiState.value.leaderboardEnabled) {
                            leaderboardRepository.syncCurrentUserStats(force = true)
                        }
                        controlsState.update { it.copy(isAuthInProgress = false, notice = null, noticeDetail = null) }
                        loadBoards(forceRefresh = true)
                    }
                    LeaderboardAuthResult.Cancelled -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.SIGN_IN_CANCELLED,
                                noticeDetail = null
                            )
                        }
                    }
                    is LeaderboardAuthResult.NoAccountAvailable -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.NO_GOOGLE_ACCOUNT,
                                noticeDetail = sanitizeNoticeDetail(result.message)
                            )
                        }
                    }
                    is LeaderboardAuthResult.NotConfigured -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.NOT_CONFIGURED,
                                noticeDetail = sanitizeNoticeDetail(result.reason)
                            )
                        }
                    }
                    is LeaderboardAuthResult.Error -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.AUTH_FAILED,
                                noticeDetail = sanitizeNoticeDetail(result.message)
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                controlsState.update {
                    it.copy(
                        isAuthInProgress = false,
                        notice = LeaderboardNotice.AUTH_FAILED,
                        noticeDetail = formatThrowableDetail(e)
                    )
                }
            } finally {
                controlsState.update { it.copy(isAuthInProgress = false) }
            }
        }
    }

    fun switchAccount(context: Context) {
        if (controlsState.value.isAuthInProgress) return
        val activityContext = context.findActivity() ?: context
        controlsState.update { it.copy(isAuthInProgress = true, notice = null, noticeDetail = null) }
        viewModelScope.launch {
            try {
                when (val result = authManager.switchAccount(activityContext)) {
                    is LeaderboardAuthResult.Success -> {
                        leaderboardRepository.clearCache()
                        weeklyLoadFailed = false
                        allTimeLoadFailed = false
                        if (uiState.value.leaderboardEnabled) {
                            leaderboardRepository.syncCurrentUserStats(force = true)
                        }
                        controlsState.update { it.copy(isAuthInProgress = false, notice = null, noticeDetail = null) }
                        loadBoards(forceRefresh = true)
                    }
                    LeaderboardAuthResult.Cancelled -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.SIGN_IN_CANCELLED,
                                noticeDetail = null
                            )
                        }
                    }
                    is LeaderboardAuthResult.NoAccountAvailable -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.NO_GOOGLE_ACCOUNT,
                                noticeDetail = sanitizeNoticeDetail(result.message)
                            )
                        }
                    }
                    is LeaderboardAuthResult.NotConfigured -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.NOT_CONFIGURED,
                                noticeDetail = sanitizeNoticeDetail(result.reason)
                            )
                        }
                    }
                    is LeaderboardAuthResult.Error -> {
                        controlsState.update {
                            it.copy(
                                isAuthInProgress = false,
                                notice = LeaderboardNotice.AUTH_FAILED,
                                noticeDetail = sanitizeNoticeDetail(result.message)
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                controlsState.update {
                    it.copy(
                        isAuthInProgress = false,
                        notice = LeaderboardNotice.AUTH_FAILED,
                        noticeDetail = formatThrowableDetail(e)
                    )
                }
            } finally {
                controlsState.update { it.copy(isAuthInProgress = false) }
            }
        }
    }

    fun signOut() {
        if (controlsState.value.isAuthInProgress) return
        controlsState.update { it.copy(isAuthInProgress = true, notice = null, noticeDetail = null) }
        viewModelScope.launch {
            try {
                syncJob?.cancel()
                leaderboardRepository.clearCache()
                weeklyLoadFailed = false
                allTimeLoadFailed = false
                authManager.signOut()
                controlsState.update {
                    it.copy(
                        isAuthInProgress = false,
                        notice = LeaderboardNotice.SIGNED_OUT,
                        noticeDetail = null
                    )
                }
                loadBoards(forceRefresh = true)
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                controlsState.update { it.copy(isAuthInProgress = false) }
            }
        }
    }

    fun saveProfile(
        displayName: String,
        bio: String,
        avatarIcon: Int,
        avatarColor: Int
    ) {
        if (controlsState.value.isSavingProfile) return
        controlsState.update { it.copy(isSavingProfile = true, notice = null, noticeDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                dataStore.saveLeaderboardProfile(
                    displayName = displayName,
                    bio = bio,
                    avatarIcon = avatarIcon,
                    avatarColor = avatarColor
                )
                val prefs = dataStore.getLeaderboardPreferences()
                val syncResult = if (prefs.leaderboardEnabled && authManager.currentUser() != null) {
                    leaderboardRepository.syncCurrentUserStats(force = true)
                } else {
                    Result.success(false)
                }

                if (syncResult.isSuccess) {
                    if (prefs.leaderboardEnabled && leaderboardRepository.isFirestoreAvailable()) {
                        leaderboardRepository.fetchWeeklyLeaderboard(forceRefresh = true)
                        leaderboardRepository.fetchAllTimeLeaderboard(forceRefresh = true)
                    }
                    controlsState.update {
                        it.copy(
                            isSavingProfile = false,
                            notice = LeaderboardNotice.PROFILE_SAVED,
                            noticeDetail = null
                        )
                    }
                } else {
                    controlsState.update {
                        it.copy(
                            isSavingProfile = false,
                            notice = LeaderboardNotice.PROFILE_SAVE_SYNC_PENDING,
                            noticeDetail = formatThrowableDetail(syncResult.exceptionOrNull())
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                controlsState.update {
                    it.copy(
                        isSavingProfile = false,
                        notice = LeaderboardNotice.PROFILE_SAVE_SYNC_PENDING,
                        noticeDetail = formatThrowableDetail(e)
                    )
                }
            } finally {
                controlsState.update { it.copy(isSavingProfile = false) }
            }
        }
    }

    private fun loadBoards(
        forceRefresh: Boolean,
        targetTab: LeaderboardTab = controlsState.value.selectedTab
    ) {
        loadJob?.cancel()
        loadJobTab = targetTab
        val currentGeneration = ++loadGeneration
        loadJob = viewModelScope.launch(ioDispatcher) {
            try {
                val prefs = dataStore.getLeaderboardPreferences()
                if (!prefs.leaderboardEnabled) {
                    return@launch
                }

                leaderboardRepository.ensureDiskCacheLoaded()

                val activeEmpty = when (targetTab) {
                    LeaderboardTab.THIS_WEEK -> leaderboardRepository.weeklyBoardFlow.value?.entries.isNullOrEmpty()
                    LeaderboardTab.ALL_TIME -> leaderboardRepository.allTimeBoardFlow.value?.entries.isNullOrEmpty()
                }
                controlsState.update {
                    it.copy(
                        isLoading = activeEmpty,
                        isRefreshing = !activeEmpty && forceRefresh,
                        notice = if (forceRefresh) null else it.notice,
                        noticeDetail = if (forceRefresh) null else it.noticeDetail
                    )
                }

                val activeSyncJob = if (authManager.currentUser() != null) {
                    val existing = syncJob
                    if (existing != null && existing.isActive) {
                        existing
                    } else {
                        viewModelScope.launch(ioDispatcher) {
                            leaderboardRepository.syncCurrentUserStats(force = forceRefresh)
                        }.also { syncJob = it }
                    }
                } else {
                    null
                }

                val result = coroutineScope {
                    val configDeferred = adminRepository?.let { repo ->
                        async {
                            if (forceRefresh) {
                                repo.verifyAdminStatus(forceRefresh = true)
                                repo.refreshAppConfig()
                            } else {
                                repo.refreshAppConfig()
                            }
                        }
                    }
                    val fetchDeferred = async {
                        when (targetTab) {
                            LeaderboardTab.THIS_WEEK -> leaderboardRepository.fetchWeeklyLeaderboard(forceRefresh)
                            LeaderboardTab.ALL_TIME -> leaderboardRepository.fetchAllTimeLeaderboard(forceRefresh)
                        }
                    }
                    val fetchResult = fetchDeferred.await()
                    activeSyncJob?.join()
                    configDeferred?.await()
                    fetchResult
                }

                when (targetTab) {
                    LeaderboardTab.THIS_WEEK -> weeklyLoadFailed = result.isFailure
                    LeaderboardTab.ALL_TIME -> allTimeLoadFailed = result.isFailure
                }

                controlsState.update { current ->
                    current.copy(
                        notice = if (result.isFailure) LeaderboardNotice.LOAD_FAILED else current.notice,
                        noticeDetail = if (result.isFailure) {
                            formatThrowableDetail(result.exceptionOrNull())
                        } else {
                            current.noticeDetail
                        }
                    )
                }
            } finally {
                if (loadGeneration == currentGeneration) {
                    controlsState.update { it.copy(isLoading = false, isRefreshing = false) }
                }
            }
        }
    }

    private fun formatThrowableDetail(error: Throwable?): String? {
        if (error == null) return null
        val className = error::class.java.simpleName.takeIf { it.isNotBlank() } ?: "Error"
        val message = sanitizeNoticeDetail(error.localizedMessage ?: error.message)
        return sanitizeNoticeDetail(if (message != null) "$className: $message" else className)
    }

    private fun sanitizeNoticeDetail(raw: String?): String? {
        return raw
            ?.replace('\r', ' ')
            ?.replace('\n', ' ')
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(MAX_NOTICE_DETAIL_LENGTH)
    }

    companion object {
        const val DEFAULT_REFRESH_MAX_AGE_MILLIS = 60_000L
        private const val MAX_NOTICE_DETAIL_LENGTH = 160
    }

    private data class BaseDataSnapshot(
        val currentUser: LeaderboardAuthUser?,
        val preferences: LeaderboardPreferences,
        val snapshot: StudyStatsSnapshot,
        val weeklyBoard: LeaderboardBoardData,
        val allTimeBoard: LeaderboardBoardData
    )

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            return LeaderboardViewModel(
                leaderboardRepository = TopikDataLocator.provideLeaderboardRepository(appCtx),
                authManager = TopikDataLocator.provideLeaderboardAuthManager(appCtx),
                dataStore = TopikDataLocator.provideSettingsDataStore(appCtx),
                readingRepository = TopikDataLocator.provideReadingRepository(appCtx),
                adminRepository = TopikDataLocator.provideAdminRepository(appCtx)
            ) as T
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
