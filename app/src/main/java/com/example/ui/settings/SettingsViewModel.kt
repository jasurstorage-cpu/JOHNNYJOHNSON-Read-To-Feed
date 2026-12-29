package com.example.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage
import com.example.data.local.FlashcardStudySettings
import com.example.data.local.ReaderTextSize
import com.example.data.local.ThemeMode
import com.example.domain.model.WeeklyCookieTarget
import com.example.notifications.ReminderPreferences
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

enum class OnboardingGateState {
    LOADING,
    REQUIRED,
    COMPLETED
}

enum class BackupFeedback {
    EXPORT_SUCCESS,
    EXPORT_ERROR,
    INVALID_BACKUP_FILE,
    RESTORE_SUCCESS,
    RESTORE_ALREADY_IMPORTED,
    RESTORE_ERROR
}

@Immutable
data class BackupUiState(
    val isBusy: Boolean = false,
    val pendingRestorePayload: BackupPayload? = null,
    val feedback: BackupFeedback? = null
)

class SettingsViewModel(
    private val dataStore: ApiKeyDataStore,
    private val defaultReducedMotion: Boolean = false,
    private val reminderScheduler: ReminderScheduler? = null,
    private val backupManager: BackupManager? = null,
    private val onEnsureStudyStatsInitialized: (suspend () -> Unit)? = null
) : ViewModel() {

    val onboardingGateState: StateFlow<OnboardingGateState> = dataStore.onboardingCompletedFlow
        .map { completed ->
            if (completed) OnboardingGateState.COMPLETED else OnboardingGateState.REQUIRED
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = OnboardingGateState.LOADING
        )

    val savedApiKey: StateFlow<String> = dataStore.apiKeyFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ""
    )

    val appTheme: StateFlow<AppTheme> = dataStore.appThemeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppTheme.CRISP_CREAM
    )

    val isStartupReady: StateFlow<Boolean> = combine(
        dataStore.onboardingCompletedFlow,
        dataStore.appThemeFlow,
        dataStore.languageFlow,
        dataStore.reducedMotionOverrideFlow,
        dataStore.winterSnowEnabledFlow
    ) { _, _, _, _, _ ->
        true
    }.catch {
        emit(true)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false
    )

    val themeMode: StateFlow<ThemeMode> = dataStore.themeModeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ThemeMode.SYSTEM
    )

    val reducedMotion: StateFlow<Boolean> = dataStore.reducedMotionOverrideFlow
        .map { override -> override ?: defaultReducedMotion }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = defaultReducedMotion
        )

    val winterSnowEnabled: StateFlow<Boolean> = dataStore.winterSnowEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    val appLanguage: StateFlow<AppLanguage> = dataStore.languageFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppLanguage.ENGLISH
    )

    val readerTextSize: StateFlow<ReaderTextSize> = dataStore.readerTextSizeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReaderTextSize.MEDIUM
    )

    val weeklyCookieTarget: StateFlow<WeeklyCookieTarget> = dataStore.weeklyCookieTargetFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WeeklyCookieTarget.STANDARD
    )

    val reminderPreferences: StateFlow<ReminderPreferences> = dataStore.reminderPreferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReminderPreferences()
    )

    val reminderPreferencesOrNull: StateFlow<ReminderPreferences?> = dataStore.reminderPreferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val leaderboardEnabled: StateFlow<Boolean> = dataStore.leaderboardEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true
    )

    val flashcardSettings: StateFlow<FlashcardStudySettings> = dataStore.flashcardSettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FlashcardStudySettings()
    )

    private val _showSavedFeedback = MutableStateFlow(false)
    val showSavedFeedback: StateFlow<Boolean> = _showSavedFeedback.asStateFlow()

    private val _apiKeySaveError = MutableStateFlow(false)
    val apiKeySaveError: StateFlow<Boolean> = _apiKeySaveError.asStateFlow()

    private val _backupUiState = MutableStateFlow(BackupUiState())
    val backupUiState: StateFlow<BackupUiState> = _backupUiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { dataStore.migrateLegacyApiKeyIfNeeded() }
        }
    }

    fun saveApiKey(apiKey: String) {
        viewModelScope.launch {
            _apiKeySaveError.value = false
            val result = dataStore.saveApiKey(apiKey)
            _showSavedFeedback.value = result.isSuccess
            _apiKeySaveError.value = result.isFailure
        }
    }

    fun completeOnboarding(apiKey: String? = null, onCompleted: () -> Unit) {
        viewModelScope.launch {
            _apiKeySaveError.value = false
            val result = try {
                dataStore.completeOnboarding(apiKey)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (result.isFailure) {
                _apiKeySaveError.value = true
                return@launch
            }
            runCatching { onEnsureStudyStatsInitialized?.invoke() }
            onCompleted()
        }
    }

    fun clearSavedFeedback() {
        _showSavedFeedback.value = false
        _apiKeySaveError.value = false
    }

    fun setAppTheme(theme: AppTheme) {
        viewModelScope.launch {
            dataStore.saveAppTheme(theme)
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.saveThemeMode(if (enabled) ThemeMode.DARK else ThemeMode.LIGHT)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            dataStore.saveThemeMode(mode)
        }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.saveReducedMotion(enabled)
        }
    }

    fun setWinterSnowEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.saveWinterSnowEnabled(enabled)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            dataStore.saveLanguage(language)
            reminderScheduler?.syncLanguageChannel(language)
        }
    }

    fun setReaderTextSize(size: ReaderTextSize) {
        viewModelScope.launch {
            dataStore.saveReaderTextSize(size)
        }
    }

    fun setWeeklyCookieTarget(target: WeeklyCookieTarget) {
        viewModelScope.launch {
            dataStore.saveWeeklyCookieTarget(target)
        }
    }

    fun setLeaderboardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.saveLeaderboardEnabled(enabled)
        }
    }

    fun setFlashcardDailyNewLimit(limit: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            dataStore.saveFlashcardDailyNewLimit(limit)
        }
    }

    fun setFlashcardDesiredRetention(retention: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            dataStore.saveFlashcardDesiredRetention(retention)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            reminderScheduler?.setEnabled(enabled)
        }
    }

    fun setReminderFrequency(frequency: Int) {
        viewModelScope.launch {
            reminderScheduler?.setFrequency(frequency)
        }
    }

    fun setReminderActiveWindow(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ) {
        viewModelScope.launch {
            reminderScheduler?.setActiveWindow(startHour, startMinute, endHour, endMinute)
        }
    }

    fun markNotificationPermissionRequested() {
        viewModelScope.launch {
            reminderScheduler?.markPermissionRequested()
        }
    }

    fun syncReminders() {
        viewModelScope.launch {
            reminderScheduler?.syncScheduleAfterSystemEvent()
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            val prefs = reminderPreferences.value
            reminderScheduler?.setActiveWindow(
                startHour = hour,
                startMinute = minute,
                endHour = prefs.windowEndHour,
                endMinute = prefs.windowEndMinute
            )
        }
    }

    fun exportBackup(openStream: () -> OutputStream?) {
        val manager = backupManager ?: run {
            _backupUiState.update { it.copy(isBusy = false, feedback = BackupFeedback.EXPORT_ERROR) }
            return
        }
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true, feedback = null) }
            var success = false
            try {
                val result = withContext(Dispatchers.IO) {
                    val outputStream = openStream() ?: error("Unable to open backup output stream")
                    outputStream.use { stream ->
                        manager.exportToStream(stream)
                    }
                }
                success = result.isSuccess
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                success = false
            } finally {
                _backupUiState.update {
                    it.copy(
                        isBusy = false,
                        feedback = if (success) BackupFeedback.EXPORT_SUCCESS else BackupFeedback.EXPORT_ERROR
                    )
                }
            }
        }
    }

    fun prepareRestoreFromStream(openStream: () -> InputStream?) {
        val manager = backupManager ?: run {
            _backupUiState.update { it.copy(isBusy = false, feedback = BackupFeedback.RESTORE_ERROR) }
            return
        }
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true, feedback = null, pendingRestorePayload = null) }
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val inputStream = openStream() ?: error("Unable to open backup input stream")
                    inputStream.use { stream ->
                        manager.parseAndValidateStream(stream)
                    }
                }
                if (parsed.isSuccess) {
                    _backupUiState.update {
                        it.copy(
                            pendingRestorePayload = parsed.getOrThrow(),
                            feedback = null
                        )
                    }
                } else {
                    _backupUiState.update {
                        it.copy(
                            pendingRestorePayload = null,
                            feedback = BackupFeedback.INVALID_BACKUP_FILE
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _backupUiState.update {
                    it.copy(
                        pendingRestorePayload = null,
                        feedback = BackupFeedback.INVALID_BACKUP_FILE
                    )
                }
            } finally {
                _backupUiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun reportExportResult(success: Boolean) {
        _backupUiState.update {
            it.copy(
                isBusy = false,
                feedback = if (success) BackupFeedback.EXPORT_SUCCESS else BackupFeedback.EXPORT_ERROR
            )
        }
    }

    fun clearBackupBusy() {
        _backupUiState.update { it.copy(isBusy = false) }
    }

    fun reportRestoreReadError() {
        _backupUiState.update {
            it.copy(
                isBusy = false,
                pendingRestorePayload = null,
                feedback = BackupFeedback.INVALID_BACKUP_FILE
            )
        }
    }

    fun cancelPendingRestore() {
        _backupUiState.update { it.copy(pendingRestorePayload = null) }
    }

    fun confirmPendingRestore() {
        val manager = backupManager ?: return
        val payload = _backupUiState.value.pendingRestorePayload ?: return
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true, pendingRestorePayload = null, feedback = null) }
            try {
                val result = manager.restoreFromPayload(payload)
                if (result.isSuccess) {
                    runCatching {
                        reminderScheduler?.syncLanguageChannel(dataStore.getLanguage())
                        reminderScheduler?.syncScheduleAfterSystemEvent()
                    }
                }
                val feedback = if (result.isSuccess) {
                    if (result.getOrThrow().alreadyImported) {
                        BackupFeedback.RESTORE_ALREADY_IMPORTED
                    } else {
                        BackupFeedback.RESTORE_SUCCESS
                    }
                } else {
                    BackupFeedback.RESTORE_ERROR
                }
                _backupUiState.update {
                    it.copy(
                        pendingRestorePayload = null,
                        feedback = feedback
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _backupUiState.update {
                    it.copy(
                        pendingRestorePayload = null,
                        feedback = BackupFeedback.RESTORE_ERROR
                    )
                }
            } finally {
                _backupUiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun clearBackupFeedback() {
        _backupUiState.update { it.copy(feedback = null) }
    }

    class Factory(
        private val dataStore: ApiKeyDataStore,
        private val defaultReducedMotion: Boolean = false,
        private val reminderScheduler: ReminderScheduler? = null,
        private val backupManager: BackupManager? = null,
        private val onEnsureStudyStatsInitialized: (suspend () -> Unit)? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                dataStore = dataStore,
                defaultReducedMotion = defaultReducedMotion,
                reminderScheduler = reminderScheduler,
                backupManager = backupManager,
                onEnsureStudyStatsInitialized = onEnsureStudyStatsInitialized
            ) as T
        }
    }
}
