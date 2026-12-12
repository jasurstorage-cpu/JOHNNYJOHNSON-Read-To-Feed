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
    fun effectiveTargetCookies(): Int = targetCookies.coerceAtLeast(MIN_TARGET_COOKIES)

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
data class AppConfigBundle(
    val announcement: GlobalAnnouncementConfig = GlobalAnnouncementConfig(),
    val maintenance: MaintenanceConfig = MaintenanceConfig(),
    val update: UpdatePromptConfig = UpdatePromptConfig(),
    val weeklyChallenge: WeeklyChallengeConfig = WeeklyChallengeConfig()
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
