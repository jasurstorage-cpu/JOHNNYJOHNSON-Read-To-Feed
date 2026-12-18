package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage

class ReminderScheduler(
    private val context: Context,
    private val dataStore: ApiKeyDataStore
) {
    private val appContext = context.applicationContext

    suspend fun setEnabled(enabled: Boolean) {
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            ReminderPolicy.onNotificationsEnabled(current, enabled, now)
        }
        if (updated.enabled && updated.nextScheduledTriggerAt > 0L) {
            NotificationHelper.ensureNotificationChannel(appContext, dataStore.getLanguage())
            scheduleAlarm(updated.nextScheduledTriggerAt)
        } else {
            cancelAlarm()
            NotificationHelper.cancelActiveNotification(appContext)
        }
    }

    suspend fun setPreferredTime(hour: Int, minute: Int) {
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            ReminderPolicy.onPreferredTimeChanged(current, hour, minute, now)
        }
        if (updated.enabled && !updated.isPausedDueToInactivity && updated.nextScheduledTriggerAt > 0L) {
            scheduleAlarm(updated.nextScheduledTriggerAt)
        } else {
            cancelAlarm()
        }
    }

    suspend fun recordReadingActivity() {
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            ReminderPolicy.onReadingActivityRecorded(current, now)
        }
        NotificationHelper.cancelActiveNotification(appContext)
        if (updated.enabled && updated.nextScheduledTriggerAt > 0L) {
            scheduleAlarm(updated.nextScheduledTriggerAt)
        } else {
            cancelAlarm()
        }
    }

    suspend fun syncLanguageChannel(language: AppLanguage) {
        NotificationHelper.ensureNotificationChannel(appContext, language)
    }

    suspend fun syncScheduleAfterSystemEvent() {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAlarm()
            dataStore.updateReminderPreferences { prefs ->
                prefs.copy(enabled = false, nextScheduledTriggerAt = 0L)
            }
            return
        }
        val now = System.currentTimeMillis()
        val current = dataStore.getReminderPreferences()
        val triggerAt = ReminderPolicy.computeSyncTriggerMillis(current, now)
        if (triggerAt != null) {
            if (triggerAt != current.nextScheduledTriggerAt) {
                dataStore.updateReminderPreferences { prefs ->
                    prefs.copy(nextScheduledTriggerAt = triggerAt)
                }
            }
            scheduleAlarm(triggerAt)
        } else {
            cancelAlarm()
        }
    }

    suspend fun handleAlarmFired() {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAlarm()
            dataStore.updateReminderPreferences { prefs ->
                prefs.copy(enabled = false, nextScheduledTriggerAt = 0L)
            }
            return
        }
        val now = System.currentTimeMillis()
        val language = dataStore.getLanguage()
        var pendingTier: ReminderMessageTier? = null
        var nextTrigger: Long? = null

        dataStore.updateReminderPreferences { current ->
            when (val result = ReminderPolicy.evaluateAlarmTrigger(current, now)) {
                is AlarmEvaluationResult.Cancel -> {
                    pendingTier = null
                    nextTrigger = null
                    result.updatedState
                }
                is AlarmEvaluationResult.SkipAndReschedule -> {
                    pendingTier = null
                    nextTrigger = result.nextTriggerAtMillis
                    result.updatedState
                }
                is AlarmEvaluationResult.SendAndUpdate -> {
                    pendingTier = result.tier
                    nextTrigger = result.nextTriggerAtMillis
                    result.updatedState
                }
            }
        }

        pendingTier?.let { tier ->
            NotificationHelper.showReminderNotification(appContext, language, tier)
        }

        val next = nextTrigger
        if (next != null && next > 0L) {
            scheduleAlarm(next)
        } else {
            cancelAlarm()
        }
    }

    fun scheduleAlarm(triggerAtMillis: Long) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildAlarmPendingIntent(createIfMissing = true) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelAlarm() {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildAlarmPendingIntent(createIfMissing = false) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildAlarmPendingIntent(createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_DAILY_REMINDER
        }
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(appContext, REQUEST_CODE_ALARM, intent, flags)
    }

    companion object {
        private const val REQUEST_CODE_ALARM = 4011
    }
}
