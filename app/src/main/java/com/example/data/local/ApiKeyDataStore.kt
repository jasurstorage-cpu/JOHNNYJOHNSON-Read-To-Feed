package com.example.data.local

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import com.example.domain.model.WeeklyCookieTarget
import com.example.notifications.ReminderPolicy
import com.example.notifications.ReminderPreferences
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.settingsDataStore by preferencesDataStore(
    name = "topik_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

private object ApiKeyCipher {
    private const val TAG = "ApiKeyCipher"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "topik_gemini_api_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PREFIX_V1 = "v1:"
    private const val UNIT_TEST_KEY_FILE = "topik_api_key_test_master.bin"

    private val lock = Any()

    fun encrypt(context: Context, plainText: String): String {
        val trimmed = plainText.trim()
        if (trimmed.isEmpty()) return ""
        val key = getOrCreateSecretKey(context.applicationContext)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(GCM_IV_BYTES + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, GCM_IV_BYTES)
        System.arraycopy(cipherBytes, 0, combined, GCM_IV_BYTES, cipherBytes.size)
        return PREFIX_V1 + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(context: Context, stored: String): String {
        if (stored.isBlank() || !stored.startsWith(PREFIX_V1)) return ""
        return try {
            val encoded = stored.removePrefix(PREFIX_V1)
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_BYTES) return ""
            val iv = combined.copyOfRange(0, GCM_IV_BYTES)
            val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
            val key = getOrCreateSecretKey(context.applicationContext)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Failed decrypting stored API key: ${e.message}")
            ""
        }
    }

    private fun getOrCreateSecretKey(appContext: Context): SecretKey {
        synchronized(lock) {
            return try {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
                keyStore.load(null)
                val existing = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
                if (existing != null) return existing
                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            } catch (e: Exception) {
                if (isUnitTestEnvironment()) {
                    getOrCreateUnitTestKey(appContext)
                } else {
                    throw IllegalStateException("AndroidKeyStore AES key unavailable", e)
                }
            }
        }
    }

    private fun isUnitTestEnvironment(): Boolean {
        return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    }

    private fun getOrCreateUnitTestKey(appContext: Context): SecretKey {
        val dir = appContext.noBackupFilesDir ?: appContext.filesDir
        if (!dir.exists()) dir.mkdirs()
        val keyFile = File(dir, UNIT_TEST_KEY_FILE)
        val raw = if (keyFile.exists() && keyFile.length() == 32L) {
            keyFile.readBytes()
        } else {
            ByteArray(32).also { bytes ->
                SecureRandom().nextBytes(bytes)
                keyFile.writeBytes(bytes)
            }
        }
        return SecretKeySpec(raw, "AES")
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppLanguage(val tag: String, val nativeDisplayName: String) {
    ENGLISH("en", "English"),
    RUSSIAN("ru", "Русский");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            return entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: ENGLISH
        }
    }
}

enum class ReaderTextSize(
    val storageKey: String,
    val shortLabel: String,
    val fontSizeSp: Float,
    val lineHeightSp: Float
) {
    SMALL("small", "S", 16f, 26f),
    MEDIUM("medium", "M", 19f, 30f),
    LARGE("large", "L", 22f, 35f);

    companion object {
        fun fromStorageKey(key: String?): ReaderTextSize {
            return entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: MEDIUM
        }
    }
}

@Immutable
data class LeaderboardPreferences(
    val leaderboardEnabled: Boolean = true,
    val hasSeenLeaderboardPrompt: Boolean = false,
    val leaderboardDisplayName: String = "",
    val leaderboardBio: String = "",
    val leaderboardAvatarIcon: Int = 0,
    val leaderboardAvatarColor: Int = 0,
    val newYear2026Unlocked: Boolean = false
) {
    companion object {
        const val MAX_DISPLAY_NAME_LENGTH = 32
        const val MAX_BIO_LENGTH = 80
        const val MIN_AVATAR_INDEX = 0
        const val MAX_AVATAR_INDEX = 5

        fun sanitizeDisplayName(raw: String): String {
            return raw
                .replace('\r', ' ')
                .replace('\n', ' ')
                .trim()
                .take(MAX_DISPLAY_NAME_LENGTH)
        }

        fun sanitizeBio(raw: String): String {
            return raw
                .replace('\r', ' ')
                .replace('\n', ' ')
                .trim()
                .take(MAX_BIO_LENGTH)
        }

        fun clampAvatarIndex(index: Int): Int = index.coerceIn(MIN_AVATAR_INDEX, MAX_AVATAR_INDEX)
    }
}

@Immutable
data class NewYearEventProgress(
    val cookies: Int = 0,
    val unlocked: Boolean = false
)

@Immutable
data class FlashcardStudySettings(
    val dailyNewLimit: Int = DEFAULT_DAILY_NEW_LIMIT,
    val desiredRetention: Double = DEFAULT_DESIRED_RETENTION,
    val bonusNewCount: Int = 0,
    val bonusStudyDayKey: String = ""
) {
    fun effectiveBonusForDay(studyDayKey: String): Int =
        if (bonusStudyDayKey == studyDayKey) bonusNewCount.coerceAtLeast(0) else 0

    companion object {
        const val DEFAULT_DAILY_NEW_LIMIT = 25
        const val UNLIMITED_NEW_LIMIT = -1
        const val DEFAULT_DESIRED_RETENTION = 0.85
        const val HIGH_DESIRED_RETENTION = 0.90
        val NEW_LIMIT_OPTIONS = listOf(15, 25, 35, UNLIMITED_NEW_LIMIT)
        val RETENTION_OPTIONS = listOf(DEFAULT_DESIRED_RETENTION, HIGH_DESIRED_RETENTION)

        fun normalizeNewLimit(raw: Int?): Int = when (raw) {
            15, 25, 35, UNLIMITED_NEW_LIMIT -> raw
            else -> DEFAULT_DAILY_NEW_LIMIT
        }

        fun normalizeRetention(raw: Double?): Double = when {
            raw != null && raw >= 0.875 -> HIGH_DESIRED_RETENTION
            else -> DEFAULT_DESIRED_RETENTION
        }
    }
}

class ApiKeyDataStore(private val context: Context) {

    private val geminiApiKeyPref = stringPreferencesKey("gemini_api_key")
    private val encryptedGeminiApiKeyPref = stringPreferencesKey("gemini_api_key_enc")
    private val apiKeyMigrationMutex = Mutex()
    private val appThemePref = stringPreferencesKey("app_theme")
    private val themeModePref = stringPreferencesKey("theme_mode")
    private val reducedMotionPref = booleanPreferencesKey("reduced_motion")
    private val winterSnowEnabledPref = booleanPreferencesKey("winter_snow_enabled")
    private val languagePref = stringPreferencesKey("app_language")
    private val readerTextSizePref = stringPreferencesKey("reader_text_size")
    private val weeklyCookieTargetPref = intPreferencesKey("weekly_cookie_target")
    private val importedBackupIdsPref = stringSetPreferencesKey("imported_backup_ids")
    private val appliedBackupPrefsIdsPref = stringSetPreferencesKey("applied_backup_prefs_ids")
    private val onboardingCompletedPref = booleanPreferencesKey("onboarding_completed")
    private val lastSeenVersionCodePref = intPreferencesKey("last_seen_version_code")
    private val isSampleSeededPref = booleanPreferencesKey("is_sample_seeded")

    private val notificationsEnabledPref = booleanPreferencesKey("notifications_enabled")
    private val reminderHourPref = intPreferencesKey("reminder_hour")
    private val reminderMinutePref = intPreferencesKey("reminder_minute")
    private val reminderFrequencyPref = intPreferencesKey("reminder_frequency_per_day")
    private val reminderWindowStartHourPref = intPreferencesKey("reminder_window_start_hour")
    private val reminderWindowStartMinutePref = intPreferencesKey("reminder_window_start_minute")
    private val reminderWindowEndHourPref = intPreferencesKey("reminder_window_end_hour")
    private val reminderWindowEndMinutePref = intPreferencesKey("reminder_window_end_minute")
    private val reminderPermissionRequestedPref = booleanPreferencesKey("reminder_permission_requested")
    private val reminderMessageCursorPref = intPreferencesKey("reminder_message_cursor")
    private val reminderLastCompletedStudyDayPref = stringPreferencesKey("reminder_last_completed_study_day")
    private val reminderIgnoredCountPref = intPreferencesKey("reminder_ignored_count")
    private val reminderPausedPref = booleanPreferencesKey("reminder_paused")
    private val lastReadingActivityAtPref = longPreferencesKey("last_reading_activity_at")
    private val lastReminderSentAtPref = longPreferencesKey("last_reminder_sent_at")
    private val nextReminderTriggerAtPref = longPreferencesKey("next_reminder_trigger_at")
    private val flashcardNotifStudyDayPref = stringPreferencesKey("notif_flashcard_study_day")
    private val flashcardNotifSentCountPref = intPreferencesKey("notif_flashcard_sent_count")
    private val flashcardNotifLastSlotIndexPref = intPreferencesKey("notif_flashcard_last_slot_index")
    private val lastStreakSaverStudyDayPref = stringPreferencesKey("notif_last_streak_saver_study_day")
    private val lastWeeklyRecapWeekIdPref = stringPreferencesKey("notif_last_weekly_recap_week_id")
    private val lastOfflineReadyReadingIdPref = stringPreferencesKey("notif_last_offline_ready_reading_id")
    private val scheduledDailySlotsSignaturePref = stringPreferencesKey("notif_scheduled_daily_slots_signature")
    private val nextFlashcardSlot0TriggerAtPref = longPreferencesKey("notif_next_flashcard_slot0_trigger_at")
    private val nextFlashcardSlot1TriggerAtPref = longPreferencesKey("notif_next_flashcard_slot1_trigger_at")
    private val nextStreakSaverTriggerAtPref = longPreferencesKey("notif_next_streak_saver_trigger_at")
    private val nextWeeklyRecapTriggerAtPref = longPreferencesKey("notif_next_weekly_recap_trigger_at")

    private val leaderboardEnabledPref = booleanPreferencesKey("leaderboard_enabled")
    private val hasSeenLeaderboardPromptPref = booleanPreferencesKey("has_seen_leaderboard_prompt")
    private val leaderboardDisplayNamePref = stringPreferencesKey("leaderboard_display_name")
    private val leaderboardBioPref = stringPreferencesKey("leaderboard_bio")
    private val leaderboardAvatarIconPref = intPreferencesKey("leaderboard_avatar_icon")
    private val leaderboardAvatarColorPref = intPreferencesKey("leaderboard_avatar_color")
    private val dismissedAnnouncementSignaturePref = stringPreferencesKey("dismissed_announcement_signature")
    private val dismissedUpdateSignaturePref = stringPreferencesKey("dismissed_update_signature")
    private val newYearEventCookiesPref = intPreferencesKey("new_year_event_cookies")
    private val newYear2026UnlockedPref = booleanPreferencesKey("new_year_2026_unlocked")
    private val flashcardRightHandedPref = booleanPreferencesKey("flashcard_right_handed")
    private val flashcardDailyNewLimitPref = intPreferencesKey("flashcard_daily_new_limit")
    private val flashcardDesiredRetentionPref = doublePreferencesKey("flashcard_desired_retention")
    private val flashcardBonusNewCountPref = intPreferencesKey("flashcard_bonus_new_count")
    private val flashcardBonusStudyDayKeyPref = stringPreferencesKey("flashcard_bonus_study_day_key")

    val apiKeyFlow: Flow<String> = context.settingsDataStore.data
        .map { prefs ->
            val encrypted = prefs[encryptedGeminiApiKeyPref]
            if (!encrypted.isNullOrBlank()) {
                ApiKeyCipher.decrypt(context, encrypted)
            } else {
                prefs[geminiApiKeyPref]?.trim().orEmpty()
            }
        }
        .distinctUntilChanged()

    val appThemeFlow: Flow<AppTheme> = context.settingsDataStore.data.map { prefs ->
        val rawTheme = prefs[appThemePref]
        if (rawTheme != null) {
            AppTheme.fromStorageKey(rawTheme)
        } else {
            when (prefs[themeModePref]) {
                ThemeMode.DARK.name -> AppTheme.WARM_CHARCOAL
                else -> AppTheme.CRISP_CREAM
            }
        }
    }

    val themeModeFlow: Flow<ThemeMode> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[themeModePref]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    val reducedMotionOverrideFlow: Flow<Boolean?> = context.settingsDataStore.data.map { prefs ->
        prefs[reducedMotionPref]
    }

    val winterSnowEnabledFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[winterSnowEnabledPref] ?: true
    }

    val languageFlow: Flow<AppLanguage> = context.settingsDataStore.data.map { prefs ->
        AppLanguage.fromTag(prefs[languagePref])
    }

    val readerTextSizeFlow: Flow<ReaderTextSize> = context.settingsDataStore.data.map { prefs ->
        ReaderTextSize.fromStorageKey(prefs[readerTextSizePref])
    }

    val weeklyCookieTargetFlow: Flow<WeeklyCookieTarget> = context.settingsDataStore.data.map { prefs ->
        WeeklyCookieTarget.fromCookies(prefs[weeklyCookieTargetPref])
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[onboardingCompletedPref] ?: false
    }

    val lastSeenVersionCodeFlow: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[lastSeenVersionCodePref] ?: 0
    }

    val isSampleSeededFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[isSampleSeededPref] ?: false
    }

    val reminderPreferencesFlow: Flow<ReminderPreferences> = context.settingsDataStore.data.map { prefs ->
        extractReminderPreferences(prefs)
    }

    val leaderboardPreferencesFlow: Flow<LeaderboardPreferences> = context.settingsDataStore.data.map { prefs ->
        extractLeaderboardPreferences(prefs)
    }

    val leaderboardEnabledFlow: Flow<Boolean> = leaderboardPreferencesFlow.map { it.leaderboardEnabled }

    val hasSeenLeaderboardPromptFlow: Flow<Boolean> = leaderboardPreferencesFlow.map { it.hasSeenLeaderboardPrompt }

    val dismissedAnnouncementSignatureFlow: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[dismissedAnnouncementSignaturePref].orEmpty()
    }

    val dismissedUpdateSignatureFlow: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[dismissedUpdateSignaturePref].orEmpty()
    }

    val newYearEventProgressFlow: Flow<NewYearEventProgress> = context.settingsDataStore.data.map { prefs ->
        NewYearEventProgress(
            cookies = (prefs[newYearEventCookiesPref] ?: 0).coerceAtLeast(0),
            unlocked = prefs[newYear2026UnlockedPref] ?: false
        )
    }

    val flashcardRightHandedFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[flashcardRightHandedPref] ?: true
    }

    val flashcardSettingsFlow: Flow<FlashcardStudySettings> = context.settingsDataStore.data.map { prefs ->
        FlashcardStudySettings(
            dailyNewLimit = FlashcardStudySettings.normalizeNewLimit(prefs[flashcardDailyNewLimitPref]),
            desiredRetention = FlashcardStudySettings.normalizeRetention(prefs[flashcardDesiredRetentionPref]),
            bonusNewCount = (prefs[flashcardBonusNewCountPref] ?: 0).coerceAtLeast(0),
            bonusStudyDayKey = prefs[flashcardBonusStudyDayKeyPref].orEmpty()
        )
    }

    suspend fun getLanguage(): AppLanguage = languageFlow.first()

    suspend fun isSampleSeeded(): Boolean = isSampleSeededFlow.first()

    suspend fun getReminderPreferences(): ReminderPreferences = reminderPreferencesFlow.first()

    suspend fun getLeaderboardPreferences(): LeaderboardPreferences = leaderboardPreferencesFlow.first()

    suspend fun saveApiKey(apiKey: String): Result<Unit> {
        val trimmed = apiKey.trim()
        val encrypted = if (trimmed.isEmpty()) {
            ""
        } else {
            try {
                ApiKeyCipher.encrypt(context, trimmed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ApiKeyDataStore", "Failed to encrypt API key; refusing plaintext storage: ${e.message}")
                return Result.failure(e)
            }
        }
        return try {
            context.settingsDataStore.edit { prefs ->
                prefs.remove(geminiApiKeyPref)
                if (encrypted.isEmpty()) {
                    prefs.remove(encryptedGeminiApiKeyPref)
                } else {
                    prefs[encryptedGeminiApiKeyPref] = encrypted
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ApiKeyDataStore", "Failed saving API key: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun completeOnboarding(apiKey: String? = null): Result<Unit> {
        val trimmed = apiKey?.trim().orEmpty()
        val encrypted = if (trimmed.isEmpty()) {
            ""
        } else {
            try {
                ApiKeyCipher.encrypt(context, trimmed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ApiKeyDataStore", "Failed to encrypt API key during onboarding (${e.javaClass.simpleName})")
                return Result.failure(e)
            }
        }
        return try {
            context.settingsDataStore.edit { prefs ->
                if (apiKey != null) {
                    prefs.remove(geminiApiKeyPref)
                    if (encrypted.isNotEmpty()) {
                        prefs[encryptedGeminiApiKeyPref] = encrypted
                    } else {
                        prefs.remove(encryptedGeminiApiKeyPref)
                    }
                }
                prefs[onboardingCompletedPref] = true
                prefs[lastSeenVersionCodePref] = BuildConfig.VERSION_CODE
            }
            com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ApiKeyDataStore", "Failed completing onboarding (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    suspend fun migrateLegacyApiKeyIfNeeded(): String? {
        return apiKeyMigrationMutex.withLock {
            var resolvedCipher: String? = null
            var encryptionFailed = false
            context.settingsDataStore.edit { prefs ->
                val existingCipher = prefs[encryptedGeminiApiKeyPref]
                if (!existingCipher.isNullOrBlank()) {
                    resolvedCipher = existingCipher
                    prefs.remove(geminiApiKeyPref)
                    return@edit
                }
                val legacy = prefs[geminiApiKeyPref]?.trim().orEmpty()
                if (legacy.isNotEmpty()) {
                    val encrypted = try {
                        ApiKeyCipher.encrypt(context, legacy)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("ApiKeyDataStore", "Legacy API key encryption failed: ${e.message}")
                        encryptionFailed = true
                        ""
                    }
                    if (encrypted.isNotEmpty()) {
                        prefs[encryptedGeminiApiKeyPref] = encrypted
                        resolvedCipher = encrypted
                        prefs.remove(geminiApiKeyPref)
                    }
                } else {
                    prefs.remove(geminiApiKeyPref)
                }
            }
            if (encryptionFailed) null else resolvedCipher
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[onboardingCompletedPref] = completed
            if (completed && prefs[lastSeenVersionCodePref] == null) {
                prefs[lastSeenVersionCodePref] = BuildConfig.VERSION_CODE
            }
        }
        com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
    }

    suspend fun saveLastSeenVersionCode(versionCode: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[lastSeenVersionCodePref] = versionCode.coerceAtLeast(0)
        }
    }

    suspend fun setSampleSeeded(seeded: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[isSampleSeededPref] = seeded
        }
    }

    suspend fun saveAppTheme(theme: AppTheme) {
        context.settingsDataStore.edit { prefs ->
            prefs[appThemePref] = theme.storageKey
            prefs[themeModePref] = if (theme.isDark) ThemeMode.DARK.name else ThemeMode.LIGHT.name
        }
        com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
    }

    suspend fun saveThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[themeModePref] = mode.name
            prefs[appThemePref] = when (mode) {
                ThemeMode.DARK -> AppTheme.WARM_CHARCOAL.storageKey
                ThemeMode.LIGHT, ThemeMode.SYSTEM -> AppTheme.CRISP_CREAM.storageKey
            }
        }
        com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
    }

    suspend fun saveReducedMotion(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[reducedMotionPref] = enabled
        }
    }

    suspend fun saveWinterSnowEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[winterSnowEnabledPref] = enabled
        }
    }

    suspend fun saveLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { prefs ->
            prefs[languagePref] = language.tag
        }
        com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
    }

    suspend fun saveReaderTextSize(size: ReaderTextSize) {
        context.settingsDataStore.edit { prefs ->
            prefs[readerTextSizePref] = size.storageKey
        }
    }

    suspend fun saveWeeklyCookieTarget(target: WeeklyCookieTarget) {
        context.settingsDataStore.edit { prefs ->
            prefs[weeklyCookieTargetPref] = target.cookies
        }
        com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
    }

    suspend fun saveFlashcardRightHanded(rightHanded: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[flashcardRightHandedPref] = rightHanded
        }
    }

    suspend fun saveFlashcardDailyNewLimit(limit: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[flashcardDailyNewLimitPref] = FlashcardStudySettings.normalizeNewLimit(limit)
        }
    }

    suspend fun saveFlashcardDesiredRetention(retention: Double) {
        context.settingsDataStore.edit { prefs ->
            prefs[flashcardDesiredRetentionPref] = FlashcardStudySettings.normalizeRetention(retention)
        }
    }

    suspend fun addFlashcardBonusNewForToday(delta: Int, studyDayKey: String) {
        if (delta <= 0) return
        context.settingsDataStore.edit { prefs ->
            val storedDay = prefs[flashcardBonusStudyDayKeyPref].orEmpty()
            val baseBonus = if (storedDay == studyDayKey) {
                (prefs[flashcardBonusNewCountPref] ?: 0).coerceAtLeast(0)
            } else {
                0
            }
            prefs[flashcardBonusStudyDayKeyPref] = studyDayKey
            prefs[flashcardBonusNewCountPref] = baseBonus + delta
        }
    }

    suspend fun saveLeaderboardEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[leaderboardEnabledPref] = enabled
        }
    }

    suspend fun setHasSeenLeaderboardPrompt(seen: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[hasSeenLeaderboardPromptPref] = seen
        }
    }

    suspend fun saveDismissedAnnouncementSignature(signature: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[dismissedAnnouncementSignaturePref] = signature
        }
    }

    suspend fun saveDismissedUpdateSignature(signature: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[dismissedUpdateSignaturePref] = signature
        }
    }

    suspend fun incrementNewYearEventCookies(delta: Int) {
        if (delta <= 0) return
        context.settingsDataStore.edit { prefs ->
            val current = (prefs[newYearEventCookiesPref] ?: 0).coerceAtLeast(0)
            prefs[newYearEventCookiesPref] = current + delta
        }
    }

    suspend fun unlockNewYear2026Status() {
        context.settingsDataStore.edit { prefs ->
            prefs[newYear2026UnlockedPref] = true
        }
    }

    internal suspend fun resetNewYearEventProgressForTest() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(newYear2026UnlockedPref)
            prefs.remove(newYearEventCookiesPref)
        }
    }

    internal suspend fun hasPlaintextApiKeyStoredForTest(): Boolean {
        return context.settingsDataStore.data.first().contains(geminiApiKeyPref)
    }

    internal suspend fun encryptedApiKeyStoredValueForTest(): String? {
        return context.settingsDataStore.data.first()[encryptedGeminiApiKeyPref]
    }

    internal suspend fun seedLegacyPlaintextApiKeyForTest(rawKey: String) {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(encryptedGeminiApiKeyPref)
            prefs[geminiApiKeyPref] = rawKey
        }
    }

    suspend fun saveLeaderboardDisplayName(name: String) {
        val sanitized = LeaderboardPreferences.sanitizeDisplayName(name)
        context.settingsDataStore.edit { prefs ->
            prefs[leaderboardDisplayNamePref] = sanitized
        }
    }

    suspend fun seedLeaderboardDisplayNameIfBlank(name: String) {
        val sanitized = LeaderboardPreferences.sanitizeDisplayName(name)
        if (sanitized.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            if (prefs[leaderboardDisplayNamePref].isNullOrBlank()) {
                prefs[leaderboardDisplayNamePref] = sanitized
            }
        }
    }

    suspend fun saveLeaderboardBio(bio: String) {
        val sanitized = LeaderboardPreferences.sanitizeBio(bio)
        context.settingsDataStore.edit { prefs ->
            prefs[leaderboardBioPref] = sanitized
        }
    }

    suspend fun saveLeaderboardAvatarIcon(iconIndex: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[leaderboardAvatarIconPref] = LeaderboardPreferences.clampAvatarIndex(iconIndex)
        }
    }

    suspend fun saveLeaderboardAvatarColor(colorIndex: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[leaderboardAvatarColorPref] = LeaderboardPreferences.clampAvatarIndex(colorIndex)
        }
    }

    suspend fun saveLeaderboardProfile(
        displayName: String,
        bio: String,
        avatarIcon: Int,
        avatarColor: Int
    ) {
        val sanitizedName = LeaderboardPreferences.sanitizeDisplayName(displayName)
        val sanitizedBio = LeaderboardPreferences.sanitizeBio(bio)
        val clampedIcon = LeaderboardPreferences.clampAvatarIndex(avatarIcon)
        val clampedColor = LeaderboardPreferences.clampAvatarIndex(avatarColor)
        context.settingsDataStore.edit { prefs ->
            prefs[leaderboardDisplayNamePref] = sanitizedName
            prefs[leaderboardBioPref] = sanitizedBio
            prefs[leaderboardAvatarIconPref] = clampedIcon
            prefs[leaderboardAvatarColorPref] = clampedColor
        }
    }

    /**
     * Read-only legacy bridge for backups imported before Room v8 moved deduplication
     * into the atomic `imported_backups` table.
     */
    suspend fun isBackupAlreadyImported(backupKey: String): Boolean {
        if (backupKey.isBlank()) return false
        val prefs = context.settingsDataStore.data.first()
        return backupKey in (prefs[importedBackupIdsPref] ?: emptySet())
    }

    suspend fun updateReminderPreferences(
        transform: (ReminderPreferences) -> ReminderPreferences
    ): ReminderPreferences {
        var result = ReminderPreferences()
        context.settingsDataStore.edit { prefs ->
            val current = extractReminderPreferences(prefs)
            val updated = transform(current)
            prefs[notificationsEnabledPref] = updated.enabled
            prefs[reminderHourPref] = updated.hour.coerceIn(0, 23)
            prefs[reminderMinutePref] = updated.minute.coerceIn(0, 59)
            prefs[reminderFrequencyPref] = ReminderPolicy.normalizeFrequency(updated.frequencyPerDay)
            prefs[reminderWindowStartHourPref] = updated.windowStartHour.coerceIn(0, 23)
            prefs[reminderWindowStartMinutePref] = updated.windowStartMinute.coerceIn(0, 59)
            prefs[reminderWindowEndHourPref] = updated.windowEndHour.coerceIn(0, 23)
            prefs[reminderWindowEndMinutePref] = updated.windowEndMinute.coerceIn(0, 59)
            prefs[reminderPermissionRequestedPref] = updated.hasRequestedPermission
            prefs[reminderMessageCursorPref] = updated.messageCursor.coerceAtLeast(0)
            prefs[reminderLastCompletedStudyDayPref] = updated.lastCompletedStudyDay
            prefs[reminderIgnoredCountPref] = updated.ignoredCount.coerceAtLeast(0)
            prefs[reminderPausedPref] = updated.isPausedDueToInactivity
            prefs[lastReadingActivityAtPref] = updated.lastReadingActivityAt
            prefs[lastReminderSentAtPref] = updated.lastReminderSentAt
            prefs[nextReminderTriggerAtPref] = updated.nextScheduledTriggerAt
            prefs[flashcardNotifStudyDayPref] = updated.flashcardNotifStudyDay
            prefs[flashcardNotifSentCountPref] = updated.flashcardNotifSentCount.coerceAtLeast(0)
            prefs[flashcardNotifLastSlotIndexPref] = updated.flashcardNotifLastSlotIndex
            prefs[lastStreakSaverStudyDayPref] = updated.lastStreakSaverStudyDay
            prefs[lastWeeklyRecapWeekIdPref] = updated.lastWeeklyRecapWeekId
            prefs[lastOfflineReadyReadingIdPref] = updated.lastOfflineReadyReadingId
            prefs[scheduledDailySlotsSignaturePref] = updated.scheduledDailySlotsSignature
            prefs[nextFlashcardSlot0TriggerAtPref] = updated.nextFlashcardSlot0TriggerAt.coerceAtLeast(0L)
            prefs[nextFlashcardSlot1TriggerAtPref] = updated.nextFlashcardSlot1TriggerAt.coerceAtLeast(0L)
            prefs[nextStreakSaverTriggerAtPref] = updated.nextStreakSaverTriggerAt.coerceAtLeast(0L)
            prefs[nextWeeklyRecapTriggerAtPref] = updated.nextWeeklyRecapTriggerAt.coerceAtLeast(0L)
            result = updated
        }
        return result
    }

    suspend fun getWeeklyCookieTarget(): WeeklyCookieTarget = weeklyCookieTargetFlow.first()

    /**
     * Exports non-sensitive user preferences for local JSON backup.
     * NEVER reads or exports `gemini_api_key`.
     */
    suspend fun exportNonSensitivePreferences(): com.example.data.backup.BackupPreferencesDto {
        val prefs = context.settingsDataStore.data.first()
        val rawTheme = prefs[appThemePref]
        val resolvedTheme = if (rawTheme != null) {
            AppTheme.fromStorageKey(rawTheme)
        } else {
            when (prefs[themeModePref]) {
                ThemeMode.DARK.name -> AppTheme.WARM_CHARCOAL
                else -> AppTheme.CRISP_CREAM
            }
        }
        val reminder = extractReminderPreferences(prefs)
        return com.example.data.backup.BackupPreferencesDto(
            appTheme = resolvedTheme.storageKey,
            language = AppLanguage.fromTag(prefs[languagePref]).tag,
            readerTextSize = ReaderTextSize.fromStorageKey(prefs[readerTextSizePref]).storageKey,
            weeklyCookieTarget = WeeklyCookieTarget.fromCookies(prefs[weeklyCookieTargetPref]).cookies,
            reducedMotion = prefs[reducedMotionPref],
            winterSnowEnabled = prefs[winterSnowEnabledPref] ?: true,
            notificationsEnabled = reminder.enabled,
            reminderHour = reminder.hour,
            reminderMinute = reminder.minute,
            reminderFrequencyPerDay = reminder.frequencyPerDay,
            reminderWindowStartHour = reminder.windowStartHour,
            reminderWindowStartMinute = reminder.windowStartMinute,
            reminderWindowEndHour = reminder.windowEndHour,
            reminderWindowEndMinute = reminder.windowEndMinute,
            reminderIgnoredCount = reminder.ignoredCount,
            reminderPaused = reminder.isPausedDueToInactivity,
            lastReadingActivityAt = reminder.lastReadingActivityAt,
            lastReminderSentAt = reminder.lastReminderSentAt,
            nextReminderTriggerAt = reminder.nextScheduledTriggerAt,
            newYearEventCookies = (prefs[newYearEventCookiesPref] ?: 0).coerceAtLeast(0),
            newYear2026Unlocked = prefs[newYear2026UnlockedPref] ?: false,
            flashcardRightHanded = prefs[flashcardRightHandedPref] ?: true,
            flashcardDailyNewLimit = FlashcardStudySettings.normalizeNewLimit(prefs[flashcardDailyNewLimitPref]),
            flashcardDesiredRetention = FlashcardStudySettings.normalizeRetention(prefs[flashcardDesiredRetentionPref]),
            flashcardBonusNewCount = (prefs[flashcardBonusNewCountPref] ?: 0).coerceAtLeast(0),
            flashcardBonusStudyDayKey = prefs[flashcardBonusStudyDayKeyPref].orEmpty()
        )
    }

    suspend fun isBackupPreferencesApplied(backupKey: String): Boolean {
        if (backupKey.isBlank()) return false
        val prefs = context.settingsDataStore.data.first()
        return backupKey in (prefs[appliedBackupPrefsIdsPref] ?: emptySet())
    }

    /**
     * Restores non-sensitive user preferences from a validated backup payload.
     * Existing `gemini_api_key` and onboarding completion state are NEVER modified.
     */
    suspend fun restoreNonSensitivePreferences(
        snapshot: com.example.data.backup.BackupPreferencesDto,
        appliedBackupKey: String? = null
    ) {
        val resolvedTheme = AppTheme.fromStorageKey(snapshot.appTheme)
        val resolvedLanguage = AppLanguage.fromTag(snapshot.language)
        val resolvedTextSize = ReaderTextSize.fromStorageKey(snapshot.readerTextSize)
        val resolvedWeeklyTarget = WeeklyCookieTarget.fromCookies(snapshot.weeklyCookieTarget)
        context.settingsDataStore.edit { prefs ->
            prefs[appThemePref] = resolvedTheme.storageKey
            prefs[themeModePref] = if (resolvedTheme.isDark) ThemeMode.DARK.name else ThemeMode.LIGHT.name
            prefs[languagePref] = resolvedLanguage.tag
            prefs[readerTextSizePref] = resolvedTextSize.storageKey
            prefs[weeklyCookieTargetPref] = resolvedWeeklyTarget.cookies
            if (snapshot.reducedMotion != null) {
                prefs[reducedMotionPref] = snapshot.reducedMotion
            } else {
                prefs.remove(reducedMotionPref)
            }
            prefs[winterSnowEnabledPref] = snapshot.winterSnowEnabled
            prefs[notificationsEnabledPref] = snapshot.notificationsEnabled
            prefs[reminderHourPref] = snapshot.reminderHour.coerceIn(0, 23)
            prefs[reminderMinutePref] = snapshot.reminderMinute.coerceIn(0, 59)
            prefs[reminderFrequencyPref] = ReminderPolicy.normalizeFrequency(snapshot.reminderFrequencyPerDay)
            prefs[reminderWindowStartHourPref] = snapshot.reminderWindowStartHour.coerceIn(0, 23)
            prefs[reminderWindowStartMinutePref] = snapshot.reminderWindowStartMinute.coerceIn(0, 59)
            prefs[reminderWindowEndHourPref] = snapshot.reminderWindowEndHour.coerceIn(0, 23)
            prefs[reminderWindowEndMinutePref] = snapshot.reminderWindowEndMinute.coerceIn(0, 59)
            prefs[reminderIgnoredCountPref] = snapshot.reminderIgnoredCount.coerceAtLeast(0)
            prefs[reminderPausedPref] = snapshot.reminderPaused
            prefs[lastReadingActivityAtPref] = snapshot.lastReadingActivityAt.coerceAtLeast(0L)
            prefs[lastReminderSentAtPref] = snapshot.lastReminderSentAt.coerceAtLeast(0L)
            prefs[nextReminderTriggerAtPref] = snapshot.nextReminderTriggerAt.coerceAtLeast(0L)
            prefs[newYearEventCookiesPref] = maxOf(
                (prefs[newYearEventCookiesPref] ?: 0).coerceAtLeast(0),
                snapshot.newYearEventCookies.coerceAtLeast(0)
            )
            prefs[newYear2026UnlockedPref] =
                (prefs[newYear2026UnlockedPref] ?: false) || snapshot.newYear2026Unlocked
            prefs[flashcardRightHandedPref] = snapshot.flashcardRightHanded
            prefs[flashcardDailyNewLimitPref] = FlashcardStudySettings.normalizeNewLimit(snapshot.flashcardDailyNewLimit)
            prefs[flashcardDesiredRetentionPref] = FlashcardStudySettings.normalizeRetention(snapshot.flashcardDesiredRetention)
            prefs[flashcardBonusNewCountPref] = snapshot.flashcardBonusNewCount.coerceAtLeast(0)
            prefs[flashcardBonusStudyDayKeyPref] = snapshot.flashcardBonusStudyDayKey
            if (!appliedBackupKey.isNullOrBlank()) {
                val existing = prefs[appliedBackupPrefsIdsPref] ?: emptySet()
                prefs[appliedBackupPrefsIdsPref] = existing + appliedBackupKey
            }
        }
        com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
    }

    fun requestWidgetRefresh() {
        com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(context)
    }

    private fun extractReminderPreferences(prefs: Preferences): ReminderPreferences {
        return ReminderPreferences(
            enabled = prefs[notificationsEnabledPref] ?: ReminderPolicy.DEFAULT_ENABLED,
            hour = (prefs[reminderHourPref] ?: ReminderPolicy.DEFAULT_HOUR).coerceIn(0, 23),
            minute = (prefs[reminderMinutePref] ?: ReminderPolicy.DEFAULT_MINUTE).coerceIn(0, 59),
            frequencyPerDay = ReminderPolicy.normalizeFrequency(
                prefs[reminderFrequencyPref] ?: ReminderPolicy.DEFAULT_FREQUENCY
            ),
            windowStartHour = (prefs[reminderWindowStartHourPref] ?: ReminderPolicy.DEFAULT_WINDOW_START_HOUR).coerceIn(0, 23),
            windowStartMinute = (prefs[reminderWindowStartMinutePref] ?: ReminderPolicy.DEFAULT_WINDOW_START_MINUTE).coerceIn(0, 59),
            windowEndHour = (prefs[reminderWindowEndHourPref] ?: ReminderPolicy.DEFAULT_WINDOW_END_HOUR).coerceIn(0, 23),
            windowEndMinute = (prefs[reminderWindowEndMinutePref] ?: ReminderPolicy.DEFAULT_WINDOW_END_MINUTE).coerceIn(0, 59),
            hasRequestedPermission = prefs[reminderPermissionRequestedPref] ?: false,
            messageCursor = (prefs[reminderMessageCursorPref] ?: 0).coerceAtLeast(0),
            lastCompletedStudyDay = prefs[reminderLastCompletedStudyDayPref].orEmpty(),
            ignoredCount = (prefs[reminderIgnoredCountPref] ?: 0).coerceAtLeast(0),
            isPausedDueToInactivity = prefs[reminderPausedPref] ?: false,
            lastReadingActivityAt = prefs[lastReadingActivityAtPref] ?: 0L,
            lastReminderSentAt = prefs[lastReminderSentAtPref] ?: 0L,
            nextScheduledTriggerAt = prefs[nextReminderTriggerAtPref] ?: 0L,
            flashcardNotifStudyDay = prefs[flashcardNotifStudyDayPref].orEmpty(),
            flashcardNotifSentCount = (prefs[flashcardNotifSentCountPref] ?: 0).coerceAtLeast(0),
            flashcardNotifLastSlotIndex = prefs[flashcardNotifLastSlotIndexPref] ?: -1,
            lastStreakSaverStudyDay = prefs[lastStreakSaverStudyDayPref].orEmpty(),
            lastWeeklyRecapWeekId = prefs[lastWeeklyRecapWeekIdPref].orEmpty(),
            lastOfflineReadyReadingId = prefs[lastOfflineReadyReadingIdPref].orEmpty(),
            scheduledDailySlotsSignature = prefs[scheduledDailySlotsSignaturePref].orEmpty(),
            nextFlashcardSlot0TriggerAt = prefs[nextFlashcardSlot0TriggerAtPref] ?: 0L,
            nextFlashcardSlot1TriggerAt = prefs[nextFlashcardSlot1TriggerAtPref] ?: 0L,
            nextStreakSaverTriggerAt = prefs[nextStreakSaverTriggerAtPref] ?: 0L,
            nextWeeklyRecapTriggerAt = prefs[nextWeeklyRecapTriggerAtPref] ?: 0L
        )
    }

    private fun extractLeaderboardPreferences(prefs: Preferences): LeaderboardPreferences {
        return LeaderboardPreferences(
            leaderboardEnabled = prefs[leaderboardEnabledPref] ?: true,
            hasSeenLeaderboardPrompt = prefs[hasSeenLeaderboardPromptPref] ?: false,
            leaderboardDisplayName = LeaderboardPreferences.sanitizeDisplayName(
                prefs[leaderboardDisplayNamePref].orEmpty()
            ),
            leaderboardBio = LeaderboardPreferences.sanitizeBio(
                prefs[leaderboardBioPref].orEmpty()
            ),
            leaderboardAvatarIcon = LeaderboardPreferences.clampAvatarIndex(
                prefs[leaderboardAvatarIconPref] ?: 0
            ),
            leaderboardAvatarColor = LeaderboardPreferences.clampAvatarIndex(
                prefs[leaderboardAvatarColorPref] ?: 0
            ),
            newYear2026Unlocked = prefs[newYear2026UnlockedPref] ?: false
        )
    }
}
