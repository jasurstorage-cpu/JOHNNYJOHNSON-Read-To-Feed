package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.notifications.ReminderPreferences
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class OnboardingGateState {
    LOADING,
    REQUIRED,
    COMPLETED
}

class SettingsViewModel(
    private val dataStore: ApiKeyDataStore,
    private val defaultReducedMotion: Boolean = false,
    private val reminderScheduler: ReminderScheduler? = null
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
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppTheme.CRISP_CREAM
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
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = defaultReducedMotion
        )

    val winterSnowEnabled: StateFlow<Boolean> = dataStore.winterSnowEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true
    )

    val appLanguage: StateFlow<AppLanguage> = dataStore.languageFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppLanguage.ENGLISH
    )

    val reminderPreferences: StateFlow<ReminderPreferences> = dataStore.reminderPreferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReminderPreferences()
    )

    private val _showSavedFeedback = MutableStateFlow(false)
    val showSavedFeedback: StateFlow<Boolean> = _showSavedFeedback.asStateFlow()

    fun saveApiKey(apiKey: String) {
        viewModelScope.launch {
            dataStore.saveApiKey(apiKey)
            _showSavedFeedback.value = true
        }
    }

    fun completeOnboarding(apiKey: String? = null, onCompleted: () -> Unit) {
        viewModelScope.launch {
            dataStore.completeOnboarding(apiKey)
            onCompleted()
        }
    }

    fun clearSavedFeedback() {
        _showSavedFeedback.value = false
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

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            reminderScheduler?.setEnabled(enabled)
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            reminderScheduler?.setPreferredTime(hour, minute)
        }
    }

    class Factory(
        private val dataStore: ApiKeyDataStore,
        private val defaultReducedMotion: Boolean = false,
        private val reminderScheduler: ReminderScheduler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(dataStore, defaultReducedMotion, reminderScheduler) as T
        }
    }
}
