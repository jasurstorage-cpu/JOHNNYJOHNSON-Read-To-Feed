package com.example.ui.admin

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.TopikDataLocator
import com.example.data.remote.firebase.AdminDashboardSummary
import com.example.data.remote.firebase.AdminReaderRecord
import com.example.data.remote.firebase.AdminRepository
import com.example.data.remote.firebase.BanRecord
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.data.remote.firebase.NewYearEventConfig
import com.example.data.remote.firebase.UpdatePromptConfig
import com.example.data.remote.firebase.WeeklyChallengeConfig
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class AdminPanelUiState(
    val isAdmin: Boolean = false,
    val isLoading: Boolean = false,
    val isSavingAnnouncement: Boolean = false,
    val isSavingMaintenance: Boolean = false,
    val isSavingUpdate: Boolean = false,
    val isSavingChallenge: Boolean = false,
    val isSavingNewYearEvent: Boolean = false,
    val isModeratingReader: Boolean = false,
    val summary: AdminDashboardSummary = AdminDashboardSummary(),
    val allReaders: List<AdminReaderRecord> = emptyList(),
    val filteredReaders: List<AdminReaderRecord> = emptyList(),
    val searchQuery: String = "",
    val showBannedOnly: Boolean = false,
    val announcementEnabled: Boolean = false,
    val announcementEn: String = "",
    val announcementRu: String = "",
    val maintenanceEnabled: Boolean = false,
    val maintenanceEn: String = "",
    val maintenanceRu: String = "",
    val updateEnabled: Boolean = false,
    val updateMinVersionCodeText: String = "0",
    val updateDownloadUrl: String = "",
    val updateVersionError: Boolean = false,
    val updateUrlError: Boolean = false,
    val challengeTargetCookiesText: String = WeeklyChallengeConfig.DEFAULT_TARGET_COOKIES.toString(),
    val challengeTitleEn: String = "",
    val challengeTitleRu: String = "",
    val challengeTargetError: Boolean = false,
    val nyEventEnabled: Boolean = false,
    val nyEventEndDateIso: String = NewYearEventConfig.DEFAULT_END_DATE_ISO,
    val nyEventTargetCookiesText: String = NewYearEventConfig.DEFAULT_TARGET_COOKIES.toString(),
    val nyEventDateError: Boolean = false,
    val nyEventTargetError: Boolean = false,
    val selectedReader: AdminReaderRecord? = null,
    @param:StringRes val feedbackMessageRes: Int? = null,
    val feedbackDetail: String? = null,
    val feedbackIsError: Boolean = false
)

class AdminViewModel(
    private val adminRepository: AdminRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMillis: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AdminPanelUiState(isAdmin = adminRepository.isAdminFlow.value)
    )
    val uiState: StateFlow<AdminPanelUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            adminRepository.isAdminFlow.collectLatest { isAdmin ->
                _uiState.update { it.copy(isAdmin = isAdmin) }
                if (isAdmin) {
                    refreshDashboard()
                }
            }
        }
    }

    fun refreshDashboard() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val verified = adminRepository.verifyAdminStatus(forceRefresh = true)
                if (!verified) {
                    _uiState.update { it.copy(isAdmin = false) }
                    return@launch
                }
                val (config, moderationResult) = coroutineScope {
                    val configDeferred = async { adminRepository.refreshAppConfig() }
                    val modDeferred = async { adminRepository.fetchModerationDashboard() }
                    configDeferred.await() to modDeferred.await()
                }
                val dashboard = moderationResult.getOrNull()
                _uiState.update { current ->
                    val readers = dashboard?.readers ?: current.allReaders
                    val updatedSelected = current.selectedReader?.let { sel ->
                        readers.firstOrNull { it.uid == sel.uid }
                    }
                    current.copy(
                        isAdmin = true,
                        summary = dashboard?.summary ?: current.summary,
                        allReaders = readers,
                        filteredReaders = filterReaders(
                            readers = readers,
                            query = current.searchQuery,
                            bannedOnly = current.showBannedOnly
                        ),
                        selectedReader = updatedSelected,
                        announcementEnabled = config.announcement.enabled,
                        announcementEn = config.announcement.messageEn,
                        announcementRu = config.announcement.messageRu,
                        maintenanceEnabled = config.maintenance.enabled,
                        maintenanceEn = config.maintenance.messageEn,
                        maintenanceRu = config.maintenance.messageRu,
                        updateEnabled = config.update.enabled,
                        updateMinVersionCodeText = config.update.minVersionCode.toString(),
                        updateDownloadUrl = config.update.downloadUrl,
                        updateVersionError = false,
                        updateUrlError = false,
                        challengeTargetCookiesText = config.weeklyChallenge.effectiveTargetCookies().toString(),
                        challengeTitleEn = config.weeklyChallenge.titleEn,
                        challengeTitleRu = config.weeklyChallenge.titleRu,
                        challengeTargetError = false,
                        nyEventEnabled = config.newYearEvent.enabled,
                        nyEventEndDateIso = config.newYearEvent.normalizedEndDateIso(),
                        nyEventTargetCookiesText = config.newYearEvent.effectiveTargetCookies().toString(),
                        nyEventDateError = false,
                        nyEventTargetError = false,
                        feedbackMessageRes = if (moderationResult.isFailure) {
                            R.string.admin_feedback_error
                        } else {
                            current.feedbackMessageRes
                        },
                        feedbackDetail = moderationResult.exceptionOrNull()?.message,
                        feedbackIsError = moderationResult.isFailure
                    )
                }
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun onAnnouncementEnabledChange(enabled: Boolean) {
        _uiState.update { it.copy(announcementEnabled = enabled) }
    }

    fun onAnnouncementEnChange(value: String) {
        _uiState.update { it.copy(announcementEn = value) }
    }

    fun onAnnouncementRuChange(value: String) {
        _uiState.update { it.copy(announcementRu = value) }
    }

    fun publishAnnouncement() {
        val state = _uiState.value
        if (state.isSavingAnnouncement) return
        _uiState.update { it.copy(isSavingAnnouncement = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.publishAnnouncement(
                    enabled = state.announcementEnabled,
                    messageEn = state.announcementEn,
                    messageRu = state.announcementRu
                )
                result.onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            announcementEnabled = saved.enabled,
                            announcementEn = saved.messageEn,
                            announcementRu = saved.messageRu
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isSavingAnnouncement = false) }
            }
        }
    }

    fun onMaintenanceEnabledChange(enabled: Boolean) {
        _uiState.update { it.copy(maintenanceEnabled = enabled) }
    }

    fun onMaintenanceEnChange(value: String) {
        _uiState.update { it.copy(maintenanceEn = value) }
    }

    fun onMaintenanceRuChange(value: String) {
        _uiState.update { it.copy(maintenanceRu = value) }
    }

    fun saveMaintenance() {
        val state = _uiState.value
        if (state.isSavingMaintenance) return
        _uiState.update { it.copy(isSavingMaintenance = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.saveMaintenance(
                    enabled = state.maintenanceEnabled,
                    messageEn = state.maintenanceEn,
                    messageRu = state.maintenanceRu
                )
                result.onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            maintenanceEnabled = saved.enabled,
                            maintenanceEn = saved.messageEn,
                            maintenanceRu = saved.messageRu
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isSavingMaintenance = false) }
            }
        }
    }

    fun onUpdateEnabledChange(enabled: Boolean) {
        _uiState.update { it.copy(updateEnabled = enabled, updateUrlError = if (!enabled) false else it.updateUrlError) }
    }

    fun onUpdateMinVersionCodeChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(updateMinVersionCodeText = digitsOnly, updateVersionError = false) }
    }

    fun onUpdateDownloadUrlChange(value: String) {
        _uiState.update { it.copy(updateDownloadUrl = value, updateUrlError = false) }
    }

    fun saveUpdatePrompt() {
        val state = _uiState.value
        if (state.isSavingUpdate) return
        val minVersion = state.updateMinVersionCodeText.trim().toIntOrNull()
        if (minVersion == null || minVersion < 0 || (state.updateEnabled && minVersion == 0)) {
            _uiState.update {
                it.copy(
                    updateVersionError = true,
                    feedbackMessageRes = R.string.admin_feedback_invalid_number,
                    feedbackDetail = null,
                    feedbackIsError = true
                )
            }
            return
        }
        val trimmedUrl = state.updateDownloadUrl.trim()
        if (state.updateEnabled && !UpdatePromptConfig.isSafeHttpUrl(trimmedUrl)) {
            _uiState.update {
                it.copy(
                    updateUrlError = true,
                    feedbackMessageRes = R.string.admin_feedback_invalid_url,
                    feedbackDetail = null,
                    feedbackIsError = true
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isSavingUpdate = true,
                updateVersionError = false,
                updateUrlError = false,
                feedbackMessageRes = null,
                feedbackDetail = null
            )
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.saveUpdatePrompt(
                    enabled = state.updateEnabled,
                    minVersionCode = minVersion,
                    downloadUrl = trimmedUrl
                )
                result.onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            updateEnabled = saved.enabled,
                            updateMinVersionCodeText = saved.minVersionCode.toString(),
                            updateDownloadUrl = saved.downloadUrl
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isSavingUpdate = false) }
            }
        }
    }

    fun onChallengeTargetCookiesChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(5)
        _uiState.update { it.copy(challengeTargetCookiesText = digitsOnly, challengeTargetError = false) }
    }

    fun onChallengeTitleEnChange(value: String) {
        _uiState.update { it.copy(challengeTitleEn = value) }
    }

    fun onChallengeTitleRuChange(value: String) {
        _uiState.update { it.copy(challengeTitleRu = value) }
    }

    fun saveWeeklyChallenge() {
        val state = _uiState.value
        if (state.isSavingChallenge) return
        val parsedTarget = state.challengeTargetCookiesText.trim().toIntOrNull()
        if (
            parsedTarget == null ||
            parsedTarget < WeeklyChallengeConfig.MIN_TARGET_COOKIES ||
            parsedTarget > WeeklyChallengeConfig.MAX_TARGET_COOKIES
        ) {
            _uiState.update {
                it.copy(
                    challengeTargetError = true,
                    feedbackMessageRes = R.string.admin_feedback_invalid_number,
                    feedbackDetail = null,
                    feedbackIsError = true
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isSavingChallenge = true,
                challengeTargetError = false,
                feedbackMessageRes = null,
                feedbackDetail = null
            )
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.saveWeeklyChallenge(
                    targetCookies = parsedTarget,
                    titleEn = state.challengeTitleEn,
                    titleRu = state.challengeTitleRu
                )
                result.onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            challengeTargetCookiesText = saved.effectiveTargetCookies().toString(),
                            challengeTitleEn = saved.titleEn,
                            challengeTitleRu = saved.titleRu
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isSavingChallenge = false) }
            }
        }
    }

    fun onNewYearEventEnabledChange(enabled: Boolean) {
        _uiState.update { it.copy(nyEventEnabled = enabled) }
    }

    fun onNewYearEventEndDateChange(value: String) {
        val sanitized = value.filter { it.isDigit() || it == '-' }.take(10)
        _uiState.update { it.copy(nyEventEndDateIso = sanitized, nyEventDateError = false) }
    }

    fun onNewYearEventTargetCookiesChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(5)
        _uiState.update { it.copy(nyEventTargetCookiesText = digitsOnly, nyEventTargetError = false) }
    }

    fun saveNewYearEvent() {
        val state = _uiState.value
        if (state.isSavingNewYearEvent) return
        val trimmedDate = state.nyEventEndDateIso.trim()
        if (!NewYearEventConfig.isValidIsoDate(trimmedDate)) {
            _uiState.update {
                it.copy(
                    nyEventDateError = true,
                    feedbackMessageRes = R.string.admin_feedback_invalid_date,
                    feedbackDetail = null,
                    feedbackIsError = true
                )
            }
            return
        }
        val parsedTarget = state.nyEventTargetCookiesText.trim().toIntOrNull()
        if (
            parsedTarget == null ||
            parsedTarget < NewYearEventConfig.MIN_TARGET_COOKIES ||
            parsedTarget > NewYearEventConfig.MAX_TARGET_COOKIES
        ) {
            _uiState.update {
                it.copy(
                    nyEventTargetError = true,
                    feedbackMessageRes = R.string.admin_feedback_invalid_number,
                    feedbackDetail = null,
                    feedbackIsError = true
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isSavingNewYearEvent = true,
                nyEventDateError = false,
                nyEventTargetError = false,
                feedbackMessageRes = null,
                feedbackDetail = null
            )
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.saveNewYearEvent(
                    enabled = state.nyEventEnabled,
                    endDateIso = trimmedDate,
                    targetCookies = parsedTarget
                )
                result.onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            nyEventEnabled = saved.enabled,
                            nyEventEndDateIso = saved.normalizedEndDateIso(),
                            nyEventTargetCookiesText = saved.effectiveTargetCookies().toString()
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isSavingNewYearEvent = false) }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { current ->
            current.copy(
                searchQuery = query,
                filteredReaders = filterReaders(
                    readers = current.allReaders,
                    query = query,
                    bannedOnly = current.showBannedOnly
                )
            )
        }
    }

    fun onToggleShowBannedOnly() {
        _uiState.update { current ->
            val next = !current.showBannedOnly
            current.copy(
                showBannedOnly = next,
                filteredReaders = filterReaders(
                    readers = current.allReaders,
                    query = current.searchQuery,
                    bannedOnly = next
                )
            )
        }
    }

    fun openReaderModeration(record: AdminReaderRecord) {
        _uiState.update { it.copy(selectedReader = record) }
    }

    fun dismissReaderModeration() {
        _uiState.update { it.copy(selectedReader = null) }
    }

    fun updateReaderStatsFromInputs(
        uid: String,
        weeklyRaw: String,
        totalRaw: String,
        streakRaw: String
    ): Boolean {
        val weekly = weeklyRaw.trim().toIntOrNull()
        val total = totalRaw.trim().toIntOrNull()
        val streak = streakRaw.trim().toIntOrNull()
        if (weekly == null || total == null || streak == null || weekly < 0 || total < 0 || streak < 0) {
            _uiState.update {
                it.copy(
                    feedbackMessageRes = R.string.admin_feedback_invalid_number,
                    feedbackDetail = null,
                    feedbackIsError = true
                )
            }
            return false
        }
        updateReaderStats(
            uid = uid,
            weeklyCookies = weekly,
            totalCookies = total,
            streakDays = streak
        )
        return true
    }

    fun updateReaderStats(
        uid: String,
        weeklyCookies: Int,
        totalCookies: Int,
        streakDays: Int
    ) {
        if (_uiState.value.isModeratingReader) return
        _uiState.update { it.copy(isModeratingReader = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val safeWeekly = weeklyCookies.coerceAtLeast(0)
                val safeTotal = maxOf(totalCookies.coerceAtLeast(0), safeWeekly)
                val safeStreak = streakDays.coerceAtLeast(0)
                val result = adminRepository.updateReaderStats(
                    uid = uid,
                    weeklyCookies = safeWeekly,
                    totalCookies = safeTotal,
                    streakDays = safeStreak
                )
                if (result.isSuccess) {
                    val now = clockMillis()
                    val currentWeekId = LocalDayUtil.studyIsoWeekId(now)
                    transformReader(uid) { rec ->
                        rec.copy(
                            entry = rec.entry.copy(
                                weeklyCookies = safeWeekly,
                                totalCookies = safeTotal,
                                streakDays = safeStreak,
                                weekId = currentWeekId,
                                updatedAt = now
                            )
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isModeratingReader = false) }
            }
        }
    }

    fun clearReaderBio(uid: String) {
        if (_uiState.value.isModeratingReader) return
        _uiState.update { it.copy(isModeratingReader = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.clearReaderBio(uid)
                if (result.isSuccess) {
                    transformReader(uid) { rec ->
                        rec.copy(entry = rec.entry.copy(bio = "", updatedAt = clockMillis()))
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isModeratingReader = false) }
            }
        }
    }

    fun resetReaderDisplayName(uid: String) {
        if (_uiState.value.isModeratingReader) return
        _uiState.update { it.copy(isModeratingReader = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.resetReaderDisplayName(uid)
                if (result.isSuccess) {
                    transformReader(uid) { rec ->
                        rec.copy(
                            entry = rec.entry.copy(
                                displayName = LeaderboardEntry.DEFAULT_DISPLAY_NAME,
                                updatedAt = clockMillis()
                            )
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isModeratingReader = false) }
            }
        }
    }

    fun deleteReaderFromLeaderboard(uid: String) {
        if (_uiState.value.isModeratingReader) return
        _uiState.update { it.copy(isModeratingReader = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.deleteReaderFromLeaderboard(uid)
                if (result.isSuccess) {
                    _uiState.update { current ->
                        val updatedReaders = current.allReaders.filterNot { it.uid == uid && !it.isBanned }
                            .map { rec ->
                                if (rec.uid == uid) {
                                    rec.copy(
                                        entry = LeaderboardEntry(
                                            uid = uid,
                                            displayName = LeaderboardEntry.DEFAULT_DISPLAY_NAME
                                        )
                                    )
                                } else {
                                    rec
                                }
                            }
                        current.copy(
                            allReaders = updatedReaders,
                            filteredReaders = filterReaders(
                                readers = updatedReaders,
                                query = current.searchQuery,
                                bannedOnly = current.showBannedOnly
                            ),
                            selectedReader = null,
                            summary = recalculateSummary(updatedReaders)
                        )
                    }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isModeratingReader = false) }
            }
        }
    }

    fun banReader(uid: String, reason: String) {
        if (_uiState.value.isModeratingReader) return
        _uiState.update { it.copy(isModeratingReader = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.banUser(uid = uid, reason = reason)
                result.onSuccess { record: BanRecord ->
                    transformReader(uid) { rec -> rec.copy(banRecord = record) }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isModeratingReader = false) }
            }
        }
    }

    fun unbanReader(uid: String) {
        if (_uiState.value.isModeratingReader) return
        _uiState.update { it.copy(isModeratingReader = true, feedbackMessageRes = null, feedbackDetail = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val result = adminRepository.unbanUser(uid = uid)
                if (result.isSuccess) {
                    transformReader(uid) { rec -> rec.copy(banRecord = null) }
                }
                applyActionResult(result)
            } catch (te: TimeoutCancellationException) {
                setErrorFeedback(te.message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                setErrorFeedback(e.message)
            } finally {
                _uiState.update { it.copy(isModeratingReader = false) }
            }
        }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedbackMessageRes = null, feedbackDetail = null, feedbackIsError = false) }
    }

    private fun transformReader(
        uid: String,
        transform: (AdminReaderRecord) -> AdminReaderRecord
    ) {
        _uiState.update { current ->
            val updatedReaders = current.allReaders.map { rec ->
                if (rec.uid == uid) transform(rec) else rec
            }
            val updatedSelected = current.selectedReader?.let { sel ->
                if (sel.uid == uid) updatedReaders.firstOrNull { it.uid == uid } else sel
            }
            current.copy(
                allReaders = updatedReaders,
                filteredReaders = filterReaders(
                    readers = updatedReaders,
                    query = current.searchQuery,
                    bannedOnly = current.showBannedOnly
                ),
                selectedReader = updatedSelected,
                summary = recalculateSummary(updatedReaders)
            )
        }
    }

    private fun recalculateSummary(readers: List<AdminReaderRecord>): AdminDashboardSummary {
        val currentWeekId = LocalDayUtil.studyIsoWeekId(clockMillis())
        var active = 0
        var weeklyTotal = 0
        var totalCount = 0
        for (rec in readers) {
            if (rec.entry.updatedAt > 0L || rec.entry.totalCookies > 0 || rec.entry.weeklyCookies > 0) {
                totalCount += 1
            } else if (!rec.isBanned) {
                totalCount += 1
            }
            if (rec.entry.weekId == currentWeekId) {
                val cookies = rec.entry.weeklyCookies.coerceAtLeast(0)
                if (cookies > 0) active += 1
                weeklyTotal += cookies
            }
        }
        return AdminDashboardSummary(
            totalUsers = totalCount,
            activeThisWeek = active,
            totalWeeklyCookies = weeklyTotal
        )
    }

    private fun filterReaders(
        readers: List<AdminReaderRecord>,
        query: String,
        bannedOnly: Boolean
    ): List<AdminReaderRecord> {
        val needle = query.trim().lowercase()
        return readers.filter { rec ->
            val matchesBan = !bannedOnly || rec.isBanned
            val matchesQuery = needle.isEmpty() ||
                rec.entry.displayName.lowercase().contains(needle) ||
                rec.uid.lowercase().contains(needle)
            matchesBan && matchesQuery
        }
    }

    private fun applyActionResult(result: Result<*>) {
        if (result.isSuccess) {
            _uiState.update {
                it.copy(
                    feedbackMessageRes = R.string.admin_feedback_saved,
                    feedbackDetail = null,
                    feedbackIsError = false
                )
            }
        } else {
            setErrorFeedback(result.exceptionOrNull()?.message)
        }
    }

    private fun setErrorFeedback(detail: String?) {
        _uiState.update {
            it.copy(
                feedbackMessageRes = R.string.admin_feedback_error,
                feedbackDetail = detail?.take(120),
                feedbackIsError = true
            )
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            return AdminViewModel(
                adminRepository = TopikDataLocator.provideAdminRepository(appCtx)
            ) as T
        }
    }
}
