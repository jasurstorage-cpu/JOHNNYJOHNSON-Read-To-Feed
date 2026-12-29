package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppLanguage
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {
    const val CHANNEL_ID = "daily_reading_reminders"
    const val CHANNEL_FLASHCARDS_ID = "flashcard_reviews"
    const val CHANNEL_OFFLINE_READY_ID = "offline_articles_ready"
    const val CHANNEL_WEEKLY_RECAP_ID = "weekly_recap"

    const val NOTIFICATION_ID = 1001
    const val NOTIFICATION_ID_FLASHCARDS = 1004
    const val NOTIFICATION_ID_STREAK_SAVER = 1005
    const val NOTIFICATION_ID_OFFLINE_READY = 1006
    const val NOTIFICATION_ID_WEEKLY_RECAP = 1007

    const val EXTRA_OPEN_HOME = "com.example.notifications.EXTRA_OPEN_HOME"
    const val EXTRA_OPEN_HOME_TAB = "com.example.notifications.EXTRA_OPEN_HOME_TAB"
    const val EXTRA_OPEN_HOME_TAB_TO_READ = "TO_READ"
    const val EXTRA_OPEN_FLASHCARDS = "com.example.notifications.EXTRA_OPEN_FLASHCARDS"
    const val EXTRA_OPEN_READING_ID = "com.example.notifications.EXTRA_OPEN_READING_ID"

    private const val REQUEST_CODE_ACTION_READ = 1002
    private const val REQUEST_CODE_ACTION_SNOOZE = 1003
    private const val REQUEST_CODE_STREAK_READ = 1012
    private const val NOTIFICATION_ACCENT_COLOR = 0xFFC89D54.toInt()

    private val foregroundActivities = AtomicInteger(0)

    fun onAppStarted() {
        foregroundActivities.incrementAndGet()
    }

    fun onAppStopped() {
        foregroundActivities.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    fun isAppInForeground(): Boolean = foregroundActivities.get() > 0

    private val ROTATING_PAIR_RES: List<Pair<Int, Int>> = listOf(
        R.string.notif_title_rotate_1 to R.string.notif_body_rotate_1,
        R.string.notif_title_rotate_2 to R.string.notif_body_rotate_2,
        R.string.notif_title_rotate_3 to R.string.notif_body_rotate_3,
        R.string.notif_title_rotate_4 to R.string.notif_body_rotate_4,
        R.string.notif_title_rotate_5 to R.string.notif_body_rotate_5,
        R.string.notif_title_rotate_6 to R.string.notif_body_rotate_6,
        R.string.notif_title_rotate_7 to R.string.notif_body_rotate_7
    )

    fun hasRuntimeNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areSystemNotificationsEnabled(context: Context): Boolean {
        return runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }
            .getOrDefault(true)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return hasRuntimeNotificationPermission(context) && areSystemNotificationsEnabled(context)
    }

    fun localizedContext(context: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.tag)
        val config = Configuration(context.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return context.createConfigurationContext(config)
    }

    fun ensureNotificationChannel(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val localized = localizedContext(context, language)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_ID,
                localized.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = localized.getString(R.string.notif_channel_description)
            },
            NotificationChannel(
                CHANNEL_FLASHCARDS_ID,
                localized.getString(R.string.notif_channel_flashcards_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = localized.getString(R.string.notif_channel_flashcards_description)
            },
            NotificationChannel(
                CHANNEL_OFFLINE_READY_ID,
                localized.getString(R.string.notif_channel_offline_ready_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = localized.getString(R.string.notif_channel_offline_ready_description)
            },
            NotificationChannel(
                CHANNEL_WEEKLY_RECAP_ID,
                localized.getString(R.string.notif_channel_weekly_recap_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = localized.getString(R.string.notif_channel_weekly_recap_description)
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun showRotatingReminderNotification(
        context: Context,
        language: AppLanguage,
        messageIndex: Int
    ): Boolean {
        val safeIndex = ((messageIndex % ROTATING_PAIR_RES.size) + ROTATING_PAIR_RES.size) %
            ROTATING_PAIR_RES.size
        val (titleRes, bodyRes) = ROTATING_PAIR_RES[safeIndex]
        return postSingleBanner(
            context = context,
            language = language,
            titleRes = titleRes,
            bodyRes = bodyRes
        )
    }

    fun showCooldownReminderNotification(
        context: Context,
        language: AppLanguage
    ): Boolean {
        return postSingleBanner(
            context = context,
            language = language,
            titleRes = R.string.notif_cooldown_title,
            bodyRes = R.string.notif_cooldown_body
        )
    }

    fun showReminderNotification(
        context: Context,
        language: AppLanguage,
        tier: ReminderMessageTier
    ): Boolean {
        val (titleRes, bodyRes) = when (tier) {
            ReminderMessageTier.FRIENDLY_START ->
                R.string.notif_title_friendly to R.string.notif_body_friendly_start
            ReminderMessageTier.GENTLE_NUDGE ->
                R.string.notif_title_gentle to R.string.notif_body_gentle_nudge
            ReminderMessageTier.SOFT_CHECK_IN ->
                R.string.notif_title_soft to R.string.notif_body_soft_checkin
            ReminderMessageTier.FINAL_PAUSE ->
                R.string.notif_title_paused to R.string.notif_body_final_pause
        }
        return postSingleBanner(context, language, titleRes, bodyRes)
    }

    fun showFlashcardReviewNotification(
        context: Context,
        language: AppLanguage,
        dueCount: Int,
        headword: String
    ): Boolean {
        if (dueCount <= 0 || headword.isBlank()) return false
        if (!hasNotificationPermission(context)) return false

        ensureNotificationChannel(context, language)
        val localized = localizedContext(context, language)
        val title = localized.resources.getQuantityString(
            R.plurals.notif_flashcards_title,
            dueCount,
            dueCount
        )
        val body = localized.getString(R.string.notif_flashcards_body, headword.trim())

        val launchIntent = baseLaunchIntent(context).apply {
            putExtra(EXTRA_OPEN_FLASHCARDS, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_FLASHCARDS,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_FLASHCARDS_ID)
            .setSmallIcon(R.drawable.ic_notif_bunny)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .build()

        return notifySafely(context, NOTIFICATION_ID_FLASHCARDS, notification)
    }

    fun showStreakSaverNotification(
        context: Context,
        language: AppLanguage,
        streakDays: Int,
        targetReadingId: String? = null
    ): Boolean {
        if (streakDays < 1) return false
        if (!hasNotificationPermission(context)) return false

        ensureNotificationChannel(context, language)
        val localized = localizedContext(context, language)
        val title = localized.getString(R.string.notif_streak_saver_title, streakDays)
        val body = localized.getString(R.string.notif_streak_saver_body)

        val launchIntent = baseLaunchIntent(context).apply {
            if (!targetReadingId.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_READING_ID, targetReadingId)
            } else {
                putExtra(EXTRA_OPEN_HOME, true)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_STREAK_SAVER,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val readActionIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_STREAK_READ,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_bunny)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .addAction(0, localized.getString(R.string.notif_action_read), readActionIntent)
            .build()

        return notifySafely(context, NOTIFICATION_ID_STREAK_SAVER, notification)
    }

    fun showOfflineArticleReadyNotification(
        context: Context,
        language: AppLanguage,
        readingId: String,
        articleTitle: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false

        ensureNotificationChannel(context, language)
        val localized = localizedContext(context, language)
        val safeTitle = articleTitle.trim().ifBlank { localized.getString(R.string.home_to_read_tab_title) }
        val title = localized.getString(R.string.notif_offline_ready_title)
        val body = localized.getString(R.string.notif_offline_ready_body, safeTitle)

        val launchIntent = baseLaunchIntent(context).apply {
            if (readingId.isNotBlank()) {
                putExtra(EXTRA_OPEN_READING_ID, readingId)
            }
            putExtra(EXTRA_OPEN_HOME_TAB, EXTRA_OPEN_HOME_TAB_TO_READ)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_OFFLINE_READY,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_OFFLINE_READY_ID)
            .setSmallIcon(R.drawable.ic_notif_bunny)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .build()

        return notifySafely(context, NOTIFICATION_ID_OFFLINE_READY, notification)
    }

    fun showWeeklyRecapNotification(
        context: Context,
        language: AppLanguage,
        weeklyCookies: Int,
        weeklyGoal: Int,
        articlesDone: Int,
        cardsReviewed: Int
    ): Boolean {
        if (!hasNotificationPermission(context)) return false

        ensureNotificationChannel(context, language)
        val localized = localizedContext(context, language)
        val title = localized.getString(R.string.notif_weekly_recap_title)
        val body = localized.getString(
            R.string.notif_weekly_recap_body,
            weeklyCookies.coerceAtLeast(0),
            weeklyGoal.coerceAtLeast(1),
            articlesDone.coerceAtLeast(0),
            cardsReviewed.coerceAtLeast(0)
        )

        val launchIntent = baseLaunchIntent(context).apply {
            putExtra(EXTRA_OPEN_HOME, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_WEEKLY_RECAP,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_WEEKLY_RECAP_ID)
            .setSmallIcon(R.drawable.ic_notif_bunny)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .build()

        return notifySafely(context, NOTIFICATION_ID_WEEKLY_RECAP, notification)
    }

    private fun postSingleBanner(
        context: Context,
        language: AppLanguage,
        titleRes: Int,
        bodyRes: Int
    ): Boolean {
        if (!hasNotificationPermission(context)) return false

        ensureNotificationChannel(context, language)
        val localized = localizedContext(context, language)
        val title = localized.getString(titleRes)
        val body = localized.getString(bodyRes)

        val launchIntent = baseLaunchIntent(context).apply {
            putExtra(EXTRA_OPEN_HOME, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val readActionIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_ACTION_READ,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeBroadcastIntent = Intent(context, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_SNOOZE_REMINDER
        }
        val snoozeActionIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_ACTION_SNOOZE,
            snoozeBroadcastIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_bunny)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .addAction(0, localized.getString(R.string.notif_action_read), readActionIntent)
            .addAction(0, localized.getString(R.string.notif_action_snooze_1h), snoozeActionIntent)
            .build()

        // Reuses the same NOTIFICATION_ID so new reminders replace instead of stacking.
        return notifySafely(context, NOTIFICATION_ID, notification)
    }

    private fun baseLaunchIntent(context: Context): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    }

    private fun notifySafely(
        context: Context,
        notificationId: Int,
        notification: android.app.Notification
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelActiveNotification(context: Context) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel(NOTIFICATION_ID)
            manager.cancel(NOTIFICATION_ID_STREAK_SAVER)
        }
    }

    fun cancelAllNotifications(context: Context) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel(NOTIFICATION_ID)
            manager.cancel(NOTIFICATION_ID_FLASHCARDS)
            manager.cancel(NOTIFICATION_ID_STREAK_SAVER)
            manager.cancel(NOTIFICATION_ID_OFFLINE_READY)
            manager.cancel(NOTIFICATION_ID_WEEKLY_RECAP)
        }
    }
}
