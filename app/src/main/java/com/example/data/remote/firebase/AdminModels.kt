package com.example.data.remote.firebase

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.example.data.local.AppLanguage
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class GlobalAnnouncementConfig(
    val enabled: Boolean = false,
    val messageEn: String = "",
    val messageRu: String = "",
    val updatedAt: Long = 0L
) {
    fun messageFor(language: AppLanguage): String = when (language) {
        AppLanguage.RUSSIAN -> messageRu.trim().ifBlank { messageEn.trim() }
        AppLanguage.ENGLISH -> messageEn.trim().ifBlank { messageRu.trim() }
    }

    fun dismissalSignature(): String =
        "$updatedAt|${messageEn.trim()}|${messageRu.trim()}"
}

@Immutable
@Serializable
data class MaintenanceConfig(
    val enabled: Boolean = false,
    val messageEn: String = "",
    val messageRu: String = "",
    val updatedAt: Long = 0L
) {
    fun messageFor(language: AppLanguage): String = when (language) {
        AppLanguage.RUSSIAN -> messageRu.trim().ifBlank { messageEn.trim() }
        AppLanguage.ENGLISH -> messageEn.trim().ifBlank { messageRu.trim() }
    }
}

@Immutable
@Serializable
data class UpdatePromptConfig(
    val enabled: Boolean = false,
    val minVersionCode: Int = 0,
    val downloadUrl: String = "",
    val updatedAt: Long = 0L
) {
    fun shouldShowFor(currentVersionCode: Int): Boolean {
        return enabled && minVersionCode > currentVersionCode && isSafeHttpUrl(downloadUrl)
    }

    fun dismissalSignature(): String =
        "$minVersionCode|${downloadUrl.trim()}"

    companion object {
        fun isSafeHttpUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return false
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            return (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        }
    }
}

@Immutable
@Serializable
data class WeeklyChallengeConfig(
    val targetCookies: Int = DEFAULT_TARGET_COOKIES,
    val titleEn: String = "",
    val titleRu: String = "",
    val updatedAt: Long = 0L
) {
    fun effectiveTargetCookies(): Int = targetCookies.coerceIn(MIN_TARGET_COOKIES, MAX_TARGET_COOKIES)

    fun titleFor(language: AppLanguage): String = when (language) {
        AppLanguage.RUSSIAN -> titleRu.trim().ifBlank { titleEn.trim() }
        AppLanguage.ENGLISH -> titleEn.trim().ifBlank { titleRu.trim() }
    }

    companion object {
        const val DEFAULT_TARGET_COOKIES = 150
        const val MIN_TARGET_COOKIES = 10
        const val MAX_TARGET_COOKIES = 10_000
    }
}

@Immutable
@Serializable
data class NewYearEventConfig(
    val enabled: Boolean = false,
    val endDateIso: String = DEFAULT_END_DATE_ISO,
    val targetCookies: Int = DEFAULT_TARGET_COOKIES,
    val updatedAt: Long = 0L
) {
    fun effectiveTargetCookies(): Int = targetCookies.coerceIn(MIN_TARGET_COOKIES, MAX_TARGET_COOKIES)

    fun normalizedEndDateIso(): String =
        endDateIso.trim().takeIf { isValidIsoDate(it) } ?: DEFAULT_END_DATE_ISO

    fun isWithinEventWindow(todayIso: String): Boolean {
        if (!enabled) return false
        val normalizedToday = todayIso.trim()
        if (!isValidIsoDate(normalizedToday)) return false
        return normalizedToday <= normalizedEndDateIso()
    }

    companion object {
        const val DEFAULT_END_DATE_ISO = "2026-12-31"
        const val DEFAULT_TARGET_COOKIES = 250
        const val MIN_TARGET_COOKIES = 10
        const val MAX_TARGET_COOKIES = 10_000

        private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

        fun isValidIsoDate(raw: String): Boolean {
            val trimmed = raw.trim()
            if (!ISO_DATE_REGEX.matches(trimmed)) return false
            val year = trimmed.substring(0, 4).toIntOrNull() ?: return false
            val month = trimmed.substring(5, 7).toIntOrNull() ?: return false
            val day = trimmed.substring(8, 10).toIntOrNull() ?: return false
            if (year < 1 || month !in 1..12) return false
            val isLeapYear = (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
            val maxDay = when (month) {
                2 -> if (isLeapYear) 29 else 28
                4, 6, 9, 11 -> 30
                else -> 31
            }
            return day in 1..maxDay
        }
    }
}

@Immutable
@Serializable
data class AppConfigBundle(
    val announcement: GlobalAnnouncementConfig = GlobalAnnouncementConfig(),
    val maintenance: MaintenanceConfig = MaintenanceConfig(),
    val update: UpdatePromptConfig = UpdatePromptConfig(),
    val weeklyChallenge: WeeklyChallengeConfig = WeeklyChallengeConfig(),
    val newYearEvent: NewYearEventConfig = NewYearEventConfig()
)

@Immutable
@Serializable
data class BanRecord(
    val uid: String = "",
    val reason: String = "",
    val bannedAt: Long = 0L
)

@Immutable
data class AdminReaderRecord(
    val entry: LeaderboardEntry,
    val banRecord: BanRecord? = null
) {
    val uid: String get() = entry.uid
    val isBanned: Boolean get() = banRecord != null
}

@Immutable
data class AdminDashboardSummary(
    val totalUsers: Int = 0,
    val activeThisWeek: Int = 0,
    val totalWeeklyCookies: Int = 0
)

@Immutable
data class AdminModerationDashboard(
    val summary: AdminDashboardSummary = AdminDashboardSummary(),
    val readers: List<AdminReaderRecord> = emptyList()
)
