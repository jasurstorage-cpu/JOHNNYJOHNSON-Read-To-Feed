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

object NotificationHelper {
    const val CHANNEL_ID = "daily_reading_reminders"
    const val NOTIFICATION_ID = 1001
    const val EXTRA_OPEN_HOME = "com.example.notifications.EXTRA_OPEN_HOME"
    private const val REQUEST_CODE_ACTION_READ = 1002
    private const val REQUEST_CODE_ACTION_SNOOZE = 1003
    private const val NOTIFICATION_ACCENT_COLOR = 0xFFC89D54.toInt()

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
        val channelName = localized.getString(R.string.notif_channel_name)
        val channelDescription = localized.getString(R.string.notif_channel_description)

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            channelName,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = channelDescription
        }
        manager.createNotificationChannel(channel)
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

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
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

        return runCatching {
            // Reuses the same NOTIFICATION_ID so new reminders replace instead of stacking.
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelActiveNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }
}
