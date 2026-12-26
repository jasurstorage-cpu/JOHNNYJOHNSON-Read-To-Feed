package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage
import com.example.data.local.dao.FlashcardDao
import com.example.data.local.dao.ReadingDao
import com.example.data.local.dao.StudyStatsDao
import com.example.data.local.dao.UserProgressDao
import com.example.data.remote.fallback.TopikSeedData
import com.example.data.repository.FlashcardRepository
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.flow.first
import java.util.TimeZone

class ReminderScheduler(
    private val context: Context,
    private val dataStore: ApiKeyDataStore,
    private val studyStatsDao: StudyStatsDao? = null,
    private val flashcardDao: FlashcardDao? = null,
    private val flashcardRepository: FlashcardRepository? = null,
    private val userProgressDao: UserProgressDao? = null,
    private val readingDao: ReadingDao? = null
) {
    private val appContext = context.applicationContext

    suspend fun setEnabled(enabled: Boolean) {
        val now = System.currentTimeMillis()
        val updated = dataStore.updateReminderPreferences { current ->
            current.copy(
                enabled = enabled,
                ignoredCount = 0,
                isPausedDueToInactivity = false,
                nextScheduledTriggerAt = 0L,
                scheduledDailySlotsSignature = "",
                nextFlashcardSlot0TriggerAt = 0L,
                nextFlashcardSlot1TriggerAt = 0L,
                nextStreakSaverTriggerAt = 0L,
                nextWeeklyRecapTriggerAt = 0L
            )
        }
        if (updated.enabled && NotificationHelper.hasNotificationPermission(appContext)) {
            NotificationHelper.ensureNotificationChannel(appContext, dataStore.getLanguage())
            val statsSnapshot = fetchStudyStatsSnapshot(now)
            syncAllAlarms(updated, now, statsSnapshot, forceReschedule = true)
        } else {
            cancelAllAlarms()
            if (!updated.enabled) {
                NotificationHelper.cancelAllNotifications(appContext)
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
            val statsSnapshot = fetchStudyStatsSnapshot(now)
            syncAllAlarms(updated, now, statsSnapshot, forceReschedule = false)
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
            val statsSnapshot = fetchStudyStatsSnapshot(now)
            syncAllAlarms(updated, now, statsSnapshot, forceReschedule = false)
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

        val statsSnapshot = fetchStudyStatsSnapshot(nowMillis)
        if (statsSnapshot.todaySeconds >= ReminderPolicy.DAILY_AUTO_STOP_SECONDS) {
            markCompletedForToday(nowMillis)
        }
    }

    /**
     * Immediately silences active reading/streak banners and remaining reminder alarms for today's
     * study day, and reschedules reading & streak-saver slots strictly for tomorrow.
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
            val statsSnapshot = fetchStudyStatsSnapshot(nowMillis)
            syncAllAlarms(updated, nowMillis, statsSnapshot, forceReschedule = false)
        } else {
            cancelAllAlarms()
        }
    }

    suspend fun syncLanguageChannel(language: AppLanguage) {
        NotificationHelper.ensureNotificationChannel(appContext, language)
    }

    suspend fun syncScheduleAfterSystemEvent(forceReschedule: Boolean = true) {
        NotificationHelper.ensureNotificationChannel(appContext, dataStore.getLanguage())
        val current = dataStore.getReminderPreferences()
        if (!current.enabled || !NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val now = System.currentTimeMillis()
        val statsSnapshot = fetchStudyStatsSnapshot(now)
        syncAllAlarms(current, now, statsSnapshot, forceReschedule = forceReschedule)
    }

    suspend fun handleSlotAlarmFired(slotIndex: Int) {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val now = System.currentTimeMillis()
        val language = dataStore.getLanguage()
        val statsSnapshot = fetchStudyStatsSnapshot(now)

        var messageIndexToSend: Int? = null
        var sendCooldownReminder = false
        var singleSlotNextTrigger: Long? = null
        var rescheduleAllTomorrowSlots: List<ScheduledReminderSlot>? = null
        var shouldCancelAll = false

        dataStore.updateReminderPreferences { current ->
            when (
                val result = ReminderPolicy.evaluateSlotAlarm(
                    current = current,
                    slotIndex = slotIndex,
                    todayStudySeconds = statsSnapshot.todaySeconds,
                    nowMillis = now,
                    lastStatsQualifiedStudyDay = statsSnapshot.lastQualifiedStreakDate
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
                    sendCooldownReminder = result.isCooldownReminder
                    singleSlotNextTrigger = result.nextSlotTriggerAtMillis
                    result.updatedState
                }
            }
        }

        if (shouldCancelAll) {
            cancelAllAlarms()
            NotificationHelper.cancelAllNotifications(appContext)
            return
        }

        val tomorrowSlots = rescheduleAllTomorrowSlots
        if (tomorrowSlots != null) {
            NotificationHelper.cancelActiveNotification(appContext)
            cancelDailySlotAlarms()
            tomorrowSlots.forEach { slot ->
                scheduleSlotAlarm(slot.slotIndex, slot.triggerAtMillis)
            }
            return
        }

        if (sendCooldownReminder) {
            NotificationHelper.showCooldownReminderNotification(appContext, language)
        } else {
            messageIndexToSend?.let { msgIdx ->
                NotificationHelper.showRotatingReminderNotification(appContext, language, msgIdx)
            }
        }

        singleSlotNextTrigger?.let { nextMillis ->
            scheduleSlotAlarm(slotIndex, nextMillis)
        }
    }

    suspend fun handleFlashcardAlarmFired(slotIndex: Int) {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val current = dataStore.getReminderPreferences()
        if (!current.enabled) {
            cancelAllAlarms()
            return
        }

        val now = System.currentTimeMillis()
        val language = dataStore.getLanguage()
        val todayKey = LocalDayUtil.studyDayDateString(now)
        val settings = dataStore.flashcardSettingsFlow.first()

        val queue = runCatching {
            flashcardRepository?.buildDailyQueue(
                dailyNewLimit = settings.dailyNewLimit,
                todayBonus = settings.effectiveBonusForDay(todayKey),
                nowEpochMs = now
            )
        }.getOrNull()

        val candidates = queue?.sessionCards
            ?.filter { it.headword.isNotBlank() }
            .orEmpty()
        val dueCount = queue?.sessionCards?.size ?: 0
        val chosenHeadword = if (candidates.isNotEmpty()) {
            candidates[((slotIndex % candidates.size) + candidates.size) % candidates.size].headword
        } else {
            null
        }

        var shouldSend = false
        var updatedPrefs = current
        dataStore.updateReminderPreferences { latest ->
            val allowed = ReminderPolicy.shouldSendFlashcardReminder(
                current = latest,
                slotIndex = slotIndex,
                dueCount = dueCount,
                headword = chosenHeadword,
                nowMillis = now
            )
            if (allowed) {
                shouldSend = true
                val prevCount = if (latest.flashcardNotifStudyDay == todayKey) {
                    latest.flashcardNotifSentCount.coerceAtLeast(0)
                } else {
                    0
                }
                latest.copy(
                    flashcardNotifStudyDay = todayKey,
                    flashcardNotifSentCount = prevCount + 1,
                    flashcardNotifLastSlotIndex = slotIndex
                ).also { updatedPrefs = it }
            } else {
                latest.also { updatedPrefs = it }
            }
        }

        if (shouldSend && !chosenHeadword.isNullOrBlank()) {
            NotificationHelper.showFlashcardReviewNotification(
                context = appContext,
                language = language,
                dueCount = dueCount,
                headword = chosenHeadword
            )
        }

        val nextSlots = ReminderPolicy.computeScheduledFlashcardSlots(updatedPrefs, now)
        syncFlashcardAlarms(updatedPrefs, nextSlots, forceReschedule = true)
    }

    suspend fun handleStreakSaverAlarmFired() {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val now = System.currentTimeMillis()
        val language = dataStore.getLanguage()
        val statsSnapshot = fetchStudyStatsSnapshot(now)
        val todayKey = LocalDayUtil.studyDayDateString(now)

        var shouldSend = false
        var updatedPrefs = dataStore.getReminderPreferences()
        if (!updatedPrefs.enabled) {
            cancelAllAlarms()
            return
        }

        dataStore.updateReminderPreferences { latest ->
            val allowed = ReminderPolicy.shouldSendStreakSaver(
                current = latest,
                validStreakDays = statsSnapshot.validStreakDays,
                todayStudySeconds = statsSnapshot.todaySeconds,
                nowMillis = now
            )
            if (allowed) {
                shouldSend = true
                latest.copy(lastStreakSaverStudyDay = todayKey).also { updatedPrefs = it }
            } else {
                latest.also { updatedPrefs = it }
            }
        }

        if (shouldSend && statsSnapshot.validStreakDays >= 1) {
            val targetReadingId = runCatching {
                readingDao?.getFirstUnreadQueuedReadingId(TopikSeedData.SAMPLE_READING_ID)
            }.getOrNull()
            NotificationHelper.showStreakSaverNotification(
                context = appContext,
                language = language,
                streakDays = statsSnapshot.validStreakDays,
                targetReadingId = targetReadingId
            )
        }

        val completedToday = ReminderPolicy.shouldSkipForToday(updatedPrefs, statsSnapshot.todaySeconds, now)
        val nextTrigger = ReminderPolicy.computeNextStreakSaverTriggerMillis(
            current = updatedPrefs,
            nowMillis = now,
            completedToday = completedToday
        )
        syncSingleAlarmIfNeeded(
            triggerAtMillis = nextTrigger,
            storedTriggerAtMillis = updatedPrefs.nextStreakSaverTriggerAt,
            createPendingIntent = ::buildStreakSaverPendingIntent,
            forceReschedule = true
        ) { saved ->
            dataStore.updateReminderPreferences { it.copy(nextStreakSaverTriggerAt = saved) }
        }
    }

    suspend fun handleWeeklyRecapAlarmFired() {
        if (!NotificationHelper.hasNotificationPermission(appContext)) {
            cancelAllAlarms()
            return
        }
        val now = System.currentTimeMillis()
        val language = dataStore.getLanguage()
        val weekRange = ReminderPolicy.computeStudyWeekRange(now)

        var shouldSend = false
        var updatedPrefs = dataStore.getReminderPreferences()
        if (!updatedPrefs.enabled) {
            cancelAllAlarms()
            return
        }

        dataStore.updateReminderPreferences { latest ->
            if (ReminderPolicy.shouldSendWeeklyRecap(latest, now)) {
                shouldSend = true
                latest.copy(lastWeeklyRecapWeekId = weekRange.weekId).also { updatedPrefs = it }
            } else {
                latest.also { updatedPrefs = it }
            }
        }

        if (shouldSend) {
            val stats = runCatching { studyStatsDao?.getStats() }.getOrNull()
            val weeklyCookies = if (stats != null && stats.lastResetWeekId == weekRange.weekId) {
                stats.weeklyCookies.coerceAtLeast(0)
            } else {
                0
            }
            val weeklyGoal = dataStore.getWeeklyCookieTarget().cookies
            val articlesDone = runCatching {
                userProgressDao?.countCompletedInRange(
                    startMillis = weekRange.startMillis,
                    endMillisExclusive = weekRange.endMillisExclusive
                )
            }.getOrNull() ?: if (stats != null && stats.lastResetWeekId == weekRange.weekId) {
                stats.weeklyValidArticlesCount.coerceAtLeast(0)
            } else {
                0
            }
            val cardsReviewed = runCatching {
                flashcardDao?.countReviewsInStudyDayRange(
                    startDayKey = weekRange.startDayKey,
                    endDayKey = weekRange.endDayKey
                )
            }.getOrNull() ?: 0

            NotificationHelper.showWeeklyRecapNotification(
                context = appContext,
                language = language,
                weeklyCookies = weeklyCookies,
                weeklyGoal = weeklyGoal,
                articlesDone = articlesDone,
                cardsReviewed = cardsReviewed
            )
        }

        val nextRecap = ReminderPolicy.computeNextSundayRecapMillis(updatedPrefs, now)
        syncSingleAlarmIfNeeded(
            triggerAtMillis = nextRecap,
            storedTriggerAtMillis = updatedPrefs.nextWeeklyRecapTriggerAt,
            createPendingIntent = ::buildWeeklyRecapPendingIntent,
            forceReschedule = true
        ) { saved ->
            dataStore.updateReminderPreferences { it.copy(nextWeeklyRecapTriggerAt = saved) }
        }
    }

    suspend fun notifyOfflineArticleReady(readingId: String, articleTitle: String) {
        if (readingId.isBlank()) return
        if (NotificationHelper.isAppInForeground()) return
        if (!NotificationHelper.hasNotificationPermission(appContext)) return

        var shouldSend = false
        dataStore.updateReminderPreferences { current ->
            if (!current.enabled || current.lastOfflineReadyReadingId == readingId) {
                current
            } else {
                shouldSend = true
                current.copy(lastOfflineReadyReadingId = readingId)
            }
        }
        if (!shouldSend) return

        val language = dataStore.getLanguage()
        NotificationHelper.showOfflineArticleReadyNotification(
            context = appContext,
            language = language,
            readingId = readingId,
            articleTitle = articleTitle
        )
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
        val statsSnapshot = fetchStudyStatsSnapshot(now)

        var messageIndexToSend: Int? = null
        var sendCooldownReminder = false
        dataStore.updateReminderPreferences { current ->
            if (!current.enabled || ReminderPolicy.shouldSkipForToday(current, statsSnapshot.todaySeconds, now)) {
                current
            } else if (ReminderPolicy.isCooldownActive(current, now, statsSnapshot.lastQualifiedStreakDate)) {
                sendCooldownReminder = true
                current
            } else {
                val safeCount = ReminderPolicy.ROTATING_MESSAGE_COUNT
                val index = ((current.messageCursor % safeCount) + safeCount) % safeCount
                messageIndexToSend = index
                current.copy(messageCursor = (index + 1) % safeCount)
            }
        }

        if (sendCooldownReminder) {
            NotificationHelper.showCooldownReminderNotification(appContext, language)
            return
        }
        val msgIdx = messageIndexToSend
        if (msgIdx == null) {
            NotificationHelper.cancelActiveNotification(appContext)
            return
        }
        NotificationHelper.showRotatingReminderNotification(appContext, language, msgIdx)
    }

    private suspend fun syncAllAlarms(
        prefs: ReminderPreferences,
        nowMillis: Long,
        statsSnapshot: StudyStatsReminderSnapshot,
        forceReschedule: Boolean
    ) {
        val completedToday = ReminderPolicy.shouldSkipForToday(prefs, statsSnapshot.todaySeconds, nowMillis)

        // 1. Daily reading (or 1x/day cooldown) slots
        val dailySlots = ReminderPolicy.computeScheduledSlots(
            current = prefs,
            nowMillis = nowMillis,
            completedToday = completedToday,
            lastStatsQualifiedStudyDay = statsSnapshot.lastQualifiedStreakDate
        )
        val dailySignature = ReminderPolicy.dailySlotsSignature(dailySlots)
        val dailyAlarmsExist = dailySlots.all { slot ->
            buildSlotPendingIntent(slot.slotIndex, createIfMissing = false) != null
        }
        if (forceReschedule || dailySignature != prefs.scheduledDailySlotsSignature || !dailyAlarmsExist) {
            cancelDailySlotAlarms()
            dailySlots.forEach { slot ->
                scheduleSlotAlarm(slot.slotIndex, slot.triggerAtMillis)
            }
            val nextTrigger = dailySlots.minOfOrNull { it.triggerAtMillis } ?: 0L
            dataStore.updateReminderPreferences { current ->
                current.copy(
                    nextScheduledTriggerAt = nextTrigger,
                    scheduledDailySlotsSignature = dailySignature
                )
            }
        }

        // 2. Flashcard review slots (up to 2x/day inside active window)
        val flashcardSlots = ReminderPolicy.computeScheduledFlashcardSlots(prefs, nowMillis)
        syncFlashcardAlarms(prefs, flashcardSlots, forceReschedule)

        // 3. Evening Streak Saver (21:00 clamped inside active window end - 30m)
        val streakSaverTrigger = ReminderPolicy.computeNextStreakSaverTriggerMillis(
            current = prefs,
            nowMillis = nowMillis,
            completedToday = completedToday
        )
        syncSingleAlarmIfNeeded(
            triggerAtMillis = streakSaverTrigger,
            storedTriggerAtMillis = prefs.nextStreakSaverTriggerAt,
            createPendingIntent = ::buildStreakSaverPendingIntent,
            forceReschedule = forceReschedule
        ) { saved ->
            dataStore.updateReminderPreferences { it.copy(nextStreakSaverTriggerAt = saved) }
        }

        // 4. Weekly Recap (Sunday 20:00)
        val weeklyRecapTrigger = ReminderPolicy.computeNextSundayRecapMillis(prefs, nowMillis)
        syncSingleAlarmIfNeeded(
            triggerAtMillis = weeklyRecapTrigger,
            storedTriggerAtMillis = prefs.nextWeeklyRecapTriggerAt,
            createPendingIntent = ::buildWeeklyRecapPendingIntent,
            forceReschedule = forceReschedule
        ) { saved ->
            dataStore.updateReminderPreferences { it.copy(nextWeeklyRecapTriggerAt = saved) }
        }
    }

    private suspend fun syncFlashcardAlarms(
        prefs: ReminderPreferences,
        slots: List<ScheduledReminderSlot>,
        forceReschedule: Boolean
    ) {
        val slot0Trigger = slots.firstOrNull { it.slotIndex == 0 }?.triggerAtMillis ?: 0L
        val slot1Trigger = slots.firstOrNull { it.slotIndex == 1 }?.triggerAtMillis ?: 0L

        var changed = false
        val newSlot0 = syncFlashcardSlotIfNeeded(
            slotIndex = 0,
            triggerAtMillis = slot0Trigger,
            storedTriggerAtMillis = prefs.nextFlashcardSlot0TriggerAt,
            forceReschedule = forceReschedule
        ) { changed = true }

        val newSlot1 = syncFlashcardSlotIfNeeded(
            slotIndex = 1,
            triggerAtMillis = slot1Trigger,
            storedTriggerAtMillis = prefs.nextFlashcardSlot1TriggerAt,
            forceReschedule = forceReschedule
        ) { changed = true }

        if (changed || newSlot0 != prefs.nextFlashcardSlot0TriggerAt || newSlot1 != prefs.nextFlashcardSlot1TriggerAt) {
            dataStore.updateReminderPreferences { current ->
                current.copy(
                    nextFlashcardSlot0TriggerAt = newSlot0,
                    nextFlashcardSlot1TriggerAt = newSlot1
                )
            }
        }
    }

    private fun syncFlashcardSlotIfNeeded(
        slotIndex: Int,
        triggerAtMillis: Long,
        storedTriggerAtMillis: Long,
        forceReschedule: Boolean,
        onRescheduled: () -> Unit
    ): Long {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return storedTriggerAtMillis
        if (triggerAtMillis <= 0L) {
            buildFlashcardPendingIntent(slotIndex, createIfMissing = false)?.let { pi ->
                alarmManager.cancel(pi)
                pi.cancel()
                onRescheduled()
            }
            return 0L
        }
        val existing = buildFlashcardPendingIntent(slotIndex, createIfMissing = false)
        if (!forceReschedule && existing != null && storedTriggerAtMillis == triggerAtMillis) {
            return storedTriggerAtMillis
        }
        val pendingIntent = buildFlashcardPendingIntent(slotIndex, createIfMissing = true) ?: return storedTriggerAtMillis
        scheduleRtcWakeup(alarmManager, triggerAtMillis, pendingIntent)
        onRescheduled()
        return triggerAtMillis
    }

    private suspend fun syncSingleAlarmIfNeeded(
        triggerAtMillis: Long,
        storedTriggerAtMillis: Long,
        createPendingIntent: (Boolean) -> PendingIntent?,
        forceReschedule: Boolean,
        persistTrigger: suspend (Long) -> Unit
    ) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        if (triggerAtMillis <= 0L) {
            createPendingIntent(false)?.let { pi ->
                alarmManager.cancel(pi)
                pi.cancel()
            }
            if (storedTriggerAtMillis != 0L) persistTrigger(0L)
            return
        }
        val existing = createPendingIntent(false)
        if (!forceReschedule && existing != null && storedTriggerAtMillis == triggerAtMillis) {
            return
        }
        val pendingIntent = createPendingIntent(true) ?: return
        scheduleRtcWakeup(alarmManager, triggerAtMillis, pendingIntent)
        if (storedTriggerAtMillis != triggerAtMillis) {
            persistTrigger(triggerAtMillis)
        }
    }

    private fun scheduleRtcWakeup(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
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

    private data class StudyStatsReminderSnapshot(
        val todaySeconds: Long = 0L,
        val validStreakDays: Int = 0,
        val lastQualifiedStreakDate: String = ""
    )

    private suspend fun fetchStudyStatsSnapshot(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): StudyStatsReminderSnapshot {
        val dao = studyStatsDao ?: return StudyStatsReminderSnapshot()
        val stats = runCatching { dao.getStats() }.getOrNull() ?: return StudyStatsReminderSnapshot()
        val todayDate = LocalDayUtil.studyDayDateString(nowMillis, timeZone)
        val yesterdayDate = LocalDayUtil.yesterdayStudyDayDateString(nowMillis, timeZone)
        val todaySeconds = if (stats.lastStreakDate == todayDate) {
            stats.todayActiveSeconds.coerceAtLeast(0L)
        } else {
            0L
        }
        val streakStillValid = stats.lastQualifiedStreakDate == todayDate ||
            stats.lastQualifiedStreakDate == yesterdayDate
        val validStreakDays = if (streakStillValid) stats.currentStreakDays.coerceAtLeast(0) else 0
        return StudyStatsReminderSnapshot(
            todaySeconds = todaySeconds,
            validStreakDays = validStreakDays,
            lastQualifiedStreakDate = stats.lastQualifiedStreakDate
        )
    }

    private suspend fun isDailyTargetCompletedToday(
        prefs: ReminderPreferences,
        nowMillis: Long
    ): Boolean {
        val todaySeconds = fetchStudyStatsSnapshot(nowMillis).todaySeconds
        return ReminderPolicy.shouldSkipForToday(prefs, todaySeconds, nowMillis)
    }

    private fun scheduleSlotAlarm(slotIndex: Int, triggerAtMillis: Long) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildSlotPendingIntent(slotIndex, createIfMissing = true) ?: return
        scheduleRtcWakeup(alarmManager, triggerAtMillis, pendingIntent)
    }

    private fun cancelDailySlotAlarms() {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        buildLegacyAlarmPendingIntent()?.let { legacy ->
            alarmManager.cancel(legacy)
            legacy.cancel()
        }
        for (slotIndex in 0 until ReminderPolicy.MAX_DAILY_SLOTS) {
            buildSlotPendingIntent(slotIndex, createIfMissing = false)?.let { pi ->
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun cancelAllAlarms() {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        cancelDailySlotAlarms()
        cancelSnoozeAlarm()
        for (slotIndex in 0 until ReminderPolicy.FLASHCARD_DAILY_MAX_SENDS) {
            buildFlashcardPendingIntent(slotIndex, createIfMissing = false)?.let { pi ->
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        buildStreakSaverPendingIntent(createIfMissing = false)?.let { pi ->
            alarmManager.cancel(pi)
            pi.cancel()
        }
        buildWeeklyRecapPendingIntent(createIfMissing = false)?.let { pi ->
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun scheduleSnoozeAlarm(triggerAtMillis: Long) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildSnoozePendingIntent(createIfMissing = true) ?: return
        scheduleRtcWakeup(alarmManager, triggerAtMillis, pendingIntent)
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
        return broadcastPendingIntent(REQUEST_CODE_SNOOZE, intent, createIfMissing)
    }

    private fun buildSlotPendingIntent(slotIndex: Int, createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_DAILY_REMINDER
            putExtra(DailyReminderReceiver.EXTRA_SLOT_INDEX, slotIndex)
        }
        return broadcastPendingIntent(REQUEST_CODE_SLOT_BASE + slotIndex, intent, createIfMissing)
    }

    private fun buildFlashcardPendingIntent(slotIndex: Int, createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_FLASHCARD_REMINDER
            putExtra(DailyReminderReceiver.EXTRA_SLOT_INDEX, slotIndex)
        }
        return broadcastPendingIntent(REQUEST_CODE_FLASHCARD_BASE + slotIndex, intent, createIfMissing)
    }

    private fun buildStreakSaverPendingIntent(createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_STREAK_SAVER
        }
        return broadcastPendingIntent(REQUEST_CODE_STREAK_SAVER, intent, createIfMissing)
    }

    private fun buildWeeklyRecapPendingIntent(createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, DailyReminderReceiver::class.java).apply {
            action = DailyReminderReceiver.ACTION_WEEKLY_RECAP
        }
        return broadcastPendingIntent(REQUEST_CODE_WEEKLY_RECAP, intent, createIfMissing)
    }

    private fun broadcastPendingIntent(
        requestCode: Int,
        intent: Intent,
        createIfMissing: Boolean
    ): PendingIntent? {
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(appContext, requestCode, intent, flags)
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
        private const val REQUEST_CODE_FLASHCARD_BASE = 4200
        private const val REQUEST_CODE_STREAK_SAVER = 4210
        private const val REQUEST_CODE_WEEKLY_RECAP = 4220
        private const val SNOOZE_DELAY_MS = 60L * 60L * 1000L
    }
}
