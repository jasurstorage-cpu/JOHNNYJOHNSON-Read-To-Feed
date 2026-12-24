package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage
import com.example.data.local.dao.StudyStatsDao
import com.example.ui.common.LocalDayUtil
import java.util.TimeZone

class ReminderScheduler(
    private val context: Context,
    private val dataStore: ApiKeyDataStore,
    private val studyStatsDao: StudyStatsDao? = null
) {
    private val appContext = context.applicationContext

    suspend fun setEnabled(enabled: Boolean) {
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            current.copy(
                enabled = enabled,
                ignoredCount = 0,
                isPausedDueToInactivity = false,
                nextScheduledTriggerAt = 0L
            )
        }
        if (updated.enabled && NotificationHelper.hasNotificationPermission(appContext)) {
            NotificationHelper.ensureNotificationChannel(appContext, dataStore.getLanguage())
            val completedToday = isDailyTargetCompletedToday(updated, now)
            scheduleAllSlots(updated, now, completedToday)
        } else {
            cancelAllAlarms()
            if (!updated.enabled) {
                NotificationHelper.cancelActiveNotification(appContext)
            }
        }
    }

    suspend fun setFrequency(frequency: Int) {
        val safeFrequency = ReminderPolicy.normalizeFrequency(frequency)
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            current.copy(frequencyPerDay = safeFrequency)
        }
        if (updated.enabled && NotificationHelper.hasNotificationPermission(appContext)) {
            val completedToday = isDailyTargetCompletedToday(updated, now)
            scheduleAllSlots(updated, now, completedToday)
        } else {
            cancelAllAlarms()
        }
    }

    suspend fun setActiveWindow(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ) {
        val (safeStart, safeEnd) = ReminderPolicy.normalizeWindow(
            startHour = startHour,
            startMinute = startMinute,
            endHour = endHour,
            endMinute = endMinute
        )
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            current.copy(
                windowStartHour = safeStart / 60,
                windowStartMinute = safeStart % 60,
                windowEndHour = safeEnd / 60,
                windowEndMinute = safeEnd % 60
            )
        }
        if (updated.enabled && NotificationHelper.hasNotificationPermission(appContext)) {
            val completedToday = isDailyTargetCompletedToday(updated, now)
            scheduleAllSlots(updated, now, completedToday)
        } else {
            cancelAllAlarms()
        }
    }

    suspend fun markPermissionRequested() {
        dataStore.updateReminderPreferences { current ->
            if (current.hasRequestedPermission) current else current.copy(hasRequestedPermission = true)
        }
    }

    /**
     * Kept for callers that open the reader. Does NOT suppress today's reminders until
     * the user reaches 5 minutes of reading time or completes a reading/exam session.
     */
    suspend fun recordReadingActivity() {
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            current.copy(
                ignoredCount = 0,
                isPausedDueToInactivity = false,
                lastReadingActivityAt = maxOf(current.lastReadingActivityAt, now)
            )
        }
        checkAndAutoStopIfThresholdReached(now, updated)
    }

    /**
     * Checks today's reading duration under the 04:00 AM study-day rule.
     * As soon as today's reading reaches >= 5 minutes (300s), cancels remaining alarms for today.
     */
    suspend fun checkAndAutoStopIfThresholdReached(
        nowMillis: Long = System.currentTimeMillis(),
        knownPrefs: ReminderPreferences? = null
    ) {
        val todayKey = LocalDayUtil.studyDayDateString(nowMillis)
        val prefs = knownPrefs ?: dataStore.getReminderPreferences()
        if (prefs.lastCompletedStudyDay == todayKey) return

        val todaySeconds = getTodayStudySeconds(nowMillis)
        if (todaySeconds >= ReminderPolicy.DAILY_AUTO_STOP_SECONDS) {
            markCompletedForToday(nowMillis)
        }
    }

    /**
     * Immediately silences active banner and remaining reminder alarms for today's study day,
     * and reschedules all slots strictly for tomorrow.
     */
    suspend fun markCompletedForToday(nowMillis: Long = System.currentTimeMillis()) {
        val todayKey = LocalDayUtil.studyDayDateString(nowMillis)
        val updated = dataStore.updateReminderPreferences { current ->
            current.copy(
                ignoredCount = 0,
                isPausedDueToInactivity = false,
                lastCompletedStudyDay = todayKey,
                lastReadingActivityAt = maxOf(current.lastReadingActivityAt, nowMillis)
            )
        }
        NotificationHelper.cancelActiveNotification(appContext)
        if (updated.enabled && NotificationHelper.hasNotificationPermission(appContext)) {
            scheduleAllSlots(updated, nowMillis, completedToday = true)
        } else {
            cancelAllAlarms()
        }
    }

    suspend fun syncLanguageChannel(language: AppLanguage) {
        NotificationHelper.ensureNotificationChannel(appContext, language)
    }

    suspend fun syncScheduleAfterSystemEvent() {
        NotificationHelper.ensureNotificationChannel(appContext, dataStore.getLanguage())
        val current = dataStore.getReminderPreferences()
        if (!current.enabled || !NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val now = System.currentTimeMillis()
        val completedToday = isDailyTargetCompletedToday(current, now)
        scheduleAllSlots(current, now, completedToday)
    }

    suspend fun handleSlotAlarmFired(slotIndex: Int) {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val now = System.currentTimeMillis()
        val language = dataStore.getLanguage()
        val todaySeconds = getTodayStudySeconds(now)

        var messageIndexToSend: Int? = null
        var singleSlotNextTrigger: Long? = null
        var rescheduleAllTomorrowSlots: List<ScheduledReminderSlot>? = null
        var shouldCancelAll = false

        dataStore.updateReminderPreferences { current ->
            when (
                val result = ReminderPolicy.evaluateSlotAlarm(
                    current = current,
                    slotIndex = slotIndex,
                    todayStudySeconds = todaySeconds,
                    nowMillis = now
                )
            ) {
                is SlotEvaluationResult.CancelAll -> {
                    shouldCancelAll = true
                    result.updatedState
                }
                is SlotEvaluationResult.SkipAndRescheduleTomorrow -> {
                    rescheduleAllTomorrowSlots = result.tomorrowSlots
                    result.updatedState
                }
                is SlotEvaluationResult.SendAndRescheduleSlot -> {
                    messageIndexToSend = result.messageIndex
                    singleSlotNextTrigger = result.nextSlotTriggerAtMillis
                    result.updatedState
                }
            }
        }

        if (shouldCancelAll) {
            cancelAllAlarms()
            NotificationHelper.cancelActiveNotification(appContext)
            return
        }

        val tomorrowSlots = rescheduleAllTomorrowSlots
        if (tomorrowSlots != null) {
            NotificationHelper.cancelActiveNotification(appContext)
            cancelAllAlarms()
            tomorrowSlots.forEach { slot ->
                scheduleSlotAlarm(slot.slotIndex, slot.triggerAtMillis)
            }
            return
        }

        messageIndexToSend?.let { msgIdx ->
            NotificationHelper.showRotatingReminderNotification(appContext, language, msgIdx)
        }

        singleSlotNextTrigger?.let { nextMillis ->
            scheduleSlotAlarm(slotIndex, nextMillis)
        }
    }

    suspend fun snoozeOneHour() {
        NotificationHelper.cancelActiveNotification(appContext)
        val now = System.currentTimeMillis()
        val current = dataStore.getReminderPreferences()
        if (!current.enabled || !NotificationHelper.hasNotificationPermission(appContext)) {
            cancelSnoozeAlarm()
            return
        }
        if (isDailyTargetCompletedToday(current, now)) {
            cancelSnoozeAlarm()
            return
        }
        scheduleSnoozeAlarm(now + SNOOZE_DELAY_MS)
    }

    suspend fun handleSnoozeAlarmFired() {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val now = System.currentTimeMillis()
        val language = dataStore.getLanguage()
        val todaySeconds = getTodayStudySeconds(now)

        var messageIndexToSend: Int? = null
        dataStore.updateReminderPreferences { current ->
            if (!current.enabled || ReminderPolicy.shouldSkipForToday(current, todaySeconds, now)) {
                current
            } else {
                val safeCount = ReminderPolicy.ROTATING_MESSAGE_COUNT
                val index = ((current.messageCursor % safeCount) + safeCount) % safeCount
                messageIndexToSend = index
                current.copy(messageCursor = (index + 1) % safeCount)
            }
        }

        val msgIdx = messageIndexToSend
        if (msgIdx == null) {
            NotificationHelper.cancelActiveNotification(appContext)
            return
        }
        NotificationHelper.showRotatingReminderNotification(appContext, language, msgIdx)
    }

    private suspend fun scheduleAllSlots(
        prefs: ReminderPreferences,
        nowMillis: Long,
        completedToday: Boolean
    ) {
        cancelAllAlarms()
        val slots = ReminderPolicy.computeScheduledSlots(
            current = prefs,
            nowMillis = nowMillis,
            completedToday = completedToday
        )
        slots.forEach { slot ->
            scheduleSlotAlarm(slot.slotIndex, slot.triggerAtMillis)
        }
        val nextTrigger = slots.minOfOrNull { it.triggerAtMillis } ?: 0L
        if (nextTrigger != prefs.nextScheduledTriggerAt) {
            dataStore.updateReminderPreferences { current ->
                current.copy(nextScheduledTriggerAt = nextTrigger)
            }
        }
    }

    private suspend fun isDailyTargetCompletedToday(
        prefs: ReminderPreferences,
        nowMillis: Long
    ): Boolean {
        val todaySeconds = getTodayStudySeconds(nowMillis)
        return ReminderPolicy.shouldSkipForToday(prefs, todaySeconds, nowMillis)
    }

    private suspend fun getTodayStudySeconds(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val dao = studyStatsDao ?: return 0L
        val stats = runCatching { dao.getStats() }.getOrNull() ?: return 0L
        val todayDate = LocalDayUtil.studyDayDateString(nowMillis, timeZone)
        return if (stats.lastStreakDate == todayDate) {
            stats.todayActiveSeconds.coerceAtLeast(0L)
        } else {
            0L
        }
    }

    private fun scheduleSlotAlarm(slotIndex: Int, triggerAtMillis: Long) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildSlotPendingIntent(slotIndex, createIfMissing = true) ?: return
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

    fun cancelAllAlarms() {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        // Cancel legacy single alarm if present.
        buildLegacyAlarmPendingIntent()?.let { legacy ->
            alarmManager.cancel(legacy)
            legacy.cancel()
        }
        // Cancel all multi-slot alarms.
        for (slotIndex in 0 until ReminderPolicy.MAX_DAILY_SLOTS) {
            buildSlotPendingIntent(slotIndex, createIfMissing = false)?.let { pi ->
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        cancelSnoozeAlarm()
    }

    private fun scheduleSnoozeAlarm(triggerAtMillis: Long) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildSnoozePendingIntent(createIfMissing = true) ?: return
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

    private fun cancelSnoozeAlarm() {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        buildSnoozePendingIntent(createIfMissing = false)?.let { pi ->
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildSnoozePendingIntent(createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_SNOOZE_FIRED
        }
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_SNOOZE,
            intent,
            flags
        )
    }

    private fun buildSlotPendingIntent(slotIndex: Int, createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_DAILY_REMINDER
            putExtra(DailyReminderReceiver.EXTRA_SLOT_INDEX, slotIndex)
        }
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_SLOT_BASE + slotIndex,
            intent,
            flags
        )
    }

    private fun buildLegacyAlarmPendingIntent(): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_DAILY_REMINDER
        }
        return PendingIntent.getBroadcast(
            appContext,
            LEGACY_REQUEST_CODE_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val LEGACY_REQUEST_CODE_ALARM = 4011
        private const val REQUEST_CODE_SLOT_BASE = 4100
        private const val REQUEST_CODE_SNOOZE = 4199
        private const val SNOOZE_DELAY_MS = 60L * 60L * 1000L
    }
}
