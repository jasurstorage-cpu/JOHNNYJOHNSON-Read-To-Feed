package com.example.notifications

import com.example.ui.common.LocalDayUtil
import java.util.Calendar
import java.util.TimeZone

data class ReminderPreferences(
    val enabled: Boolean = ReminderPolicy.DEFAULT_ENABLED,
    val hour: Int = ReminderPolicy.DEFAULT_HOUR,
    val minute: Int = ReminderPolicy.DEFAULT_MINUTE,
    val frequencyPerDay: Int = ReminderPolicy.DEFAULT_FREQUENCY,
    val windowStartHour: Int = ReminderPolicy.DEFAULT_WINDOW_START_HOUR,
    val windowStartMinute: Int = ReminderPolicy.DEFAULT_WINDOW_START_MINUTE,
    val windowEndHour: Int = ReminderPolicy.DEFAULT_WINDOW_END_HOUR,
    val windowEndMinute: Int = ReminderPolicy.DEFAULT_WINDOW_END_MINUTE,
    val hasRequestedPermission: Boolean = false,
    val messageCursor: Int = 0,
    val lastCompletedStudyDay: String = "",
    val ignoredCount: Int = 0,
    val isPausedDueToInactivity: Boolean = false,
    val lastReadingActivityAt: Long = 0L,
    val lastReminderSentAt: Long = 0L,
    val nextScheduledTriggerAt: Long = 0L,
    val flashcardNotifStudyDay: String = "",
    val flashcardNotifSentCount: Int = 0,
    val flashcardNotifLastSlotIndex: Int = -1,
    val lastStreakSaverStudyDay: String = "",
    val lastWeeklyRecapWeekId: String = "",
    val lastOfflineReadyReadingId: String = "",
    val scheduledDailySlotsSignature: String = "",
    val nextFlashcardSlot0TriggerAt: Long = 0L,
    val nextFlashcardSlot1TriggerAt: Long = 0L,
    val nextStreakSaverTriggerAt: Long = 0L,
    val nextWeeklyRecapTriggerAt: Long = 0L
)

data class ScheduledReminderSlot(
    val slotIndex: Int,
    val triggerAtMillis: Long
)

data class StudyWeekRange(
    val weekId: String,
    val startDayKey: String,
    val endDayKey: String,
    val startMillis: Long,
    val endMillisExclusive: Long
)

sealed interface SlotEvaluationResult {
    data class CancelAll(val updatedState: ReminderPreferences) : SlotEvaluationResult

    data class SkipAndRescheduleTomorrow(
        val updatedState: ReminderPreferences,
        val tomorrowSlots: List<ScheduledReminderSlot>
    ) : SlotEvaluationResult

    data class SendAndRescheduleSlot(
        val messageIndex: Int,
        val updatedState: ReminderPreferences,
        val nextSlotTriggerAtMillis: Long,
        val isCooldownReminder: Boolean = false
    ) : SlotEvaluationResult
}

enum class ReminderMessageTier {
    FRIENDLY_START,
    GENTLE_NUDGE,
    SOFT_CHECK_IN,
    FINAL_PAUSE
}

sealed interface AlarmEvaluationResult {
    data class Cancel(val updatedState: ReminderPreferences) : AlarmEvaluationResult

    data class SkipAndReschedule(
        val updatedState: ReminderPreferences,
        val nextTriggerAtMillis: Long
    ) : AlarmEvaluationResult

    data class SendAndUpdate(
        val tier: ReminderMessageTier,
        val updatedState: ReminderPreferences,
        val nextTriggerAtMillis: Long?
    ) : AlarmEvaluationResult
}

object ReminderPolicy {
    const val DEFAULT_ENABLED = true
    const val DEFAULT_FREQUENCY = 5
    const val DEFAULT_WINDOW_START_HOUR = 9
    const val DEFAULT_WINDOW_START_MINUTE = 30
    const val DEFAULT_WINDOW_END_HOUR = 21
    const val DEFAULT_WINDOW_END_MINUTE = 30
    const val DEFAULT_HOUR = 20
    const val DEFAULT_MINUTE = 0
    const val MAX_DAILY_SLOTS = 7
    const val FLASHCARD_DAILY_MAX_SENDS = 2
    const val COOLDOWN_INACTIVE_DAYS = 3L
    const val STREAK_SAVER_DEFAULT_HOUR = 21
    const val STREAK_SAVER_DEFAULT_MINUTE = 0
    const val STREAK_SAVER_END_OFFSET_MINUTES = 30
    const val WEEKLY_RECAP_HOUR = 20
    const val WEEKLY_RECAP_MINUTE = 0
    const val ROTATING_MESSAGE_COUNT = 7
    const val DAILY_AUTO_STOP_SECONDS = 300L
    const val MIN_WINDOW_SPAN_MINUTES = 60
    const val PAUSE_THRESHOLD_IGNORED = 3
    private const val MINUTES_PER_DAY = 24 * 60
    private const val MIN_FUTURE_LEAD_MILLIS = 30_000L

    val ALLOWED_FREQUENCIES: List<Int> = listOf(1, 3, 5, 7)

    fun normalizeFrequency(frequency: Int): Int {
        return if (frequency in ALLOWED_FREQUENCIES) frequency else DEFAULT_FREQUENCY
    }

    fun normalizeWindow(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Pair<Int, Int> {
        val start = (startHour.coerceIn(0, 23) * 60) + startMinute.coerceIn(0, 59)
        var end = (endHour.coerceIn(0, 23) * 60) + endMinute.coerceIn(0, 59)
        if (end <= start) {
            end = (start + MIN_WINDOW_SPAN_MINUTES).coerceAtMost(MINUTES_PER_DAY - 1)
        }
        return start to end
    }

    fun computeDailySlotMinutes(
        frequency: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): List<Int> {
        val safeFreq = normalizeFrequency(frequency)
        val start = (startHour.coerceIn(0, 23) * 60) + startMinute.coerceIn(0, 59)
        val end = (endHour.coerceIn(0, 23) * 60) + endMinute.coerceIn(0, 59)
        val span = when {
            end > start -> end - start
            end < start -> (end + MINUTES_PER_DAY) - start
            else -> 0
        }
        if (safeFreq == 1 || span == 0) {
            return listOf((start + span / 2) % MINUTES_PER_DAY)
        }
        return (0 until safeFreq).map { index ->
            (start + (span * index) / (safeFreq - 1)) % MINUTES_PER_DAY
        }
    }

    fun shouldSkipForToday(
        current: ReminderPreferences,
        todayStudySeconds: Long,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val todayKey = LocalDayUtil.studyDayDateString(nowMillis, timeZone)
        return todayStudySeconds >= DAILY_AUTO_STOP_SECONDS ||
            current.lastCompletedStudyDay == todayKey
    }

    fun daysSinceLastRead(
        current: ReminderPreferences,
        nowMillis: Long,
        lastStatsQualifiedStudyDay: String = "",
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val candidates = buildList {
            if (current.lastReadingActivityAt > 0L) {
                add(LocalDayUtil.studyDayEpochDay(current.lastReadingActivityAt, timeZone))
            }
            LocalDayUtil.epochDayFromDateString(current.lastCompletedStudyDay)?.let(::add)
            LocalDayUtil.epochDayFromDateString(lastStatsQualifiedStudyDay)?.let(::add)
        }
        val latestReadDay = candidates.maxOrNull() ?: return null
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        return (todayStudyDay - latestReadDay).coerceAtLeast(0L)
    }

    fun isCooldownActive(
        current: ReminderPreferences,
        nowMillis: Long,
        lastStatsQualifiedStudyDay: String = "",
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val inactiveDays = daysSinceLastRead(current, nowMillis, lastStatsQualifiedStudyDay, timeZone)
            ?: return false
        return inactiveDays >= COOLDOWN_INACTIVE_DAYS
    }

    fun dailySlotsSignature(slots: List<ScheduledReminderSlot>): String {
        return slots.sortedBy { it.slotIndex }.joinToString(",") { "${it.slotIndex}:${it.triggerAtMillis}" }
    }

    fun computeFlashcardSlotMinutes(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): List<Int> {
        val start = (startHour.coerceIn(0, 23) * 60) + startMinute.coerceIn(0, 59)
        val end = (endHour.coerceIn(0, 23) * 60) + endMinute.coerceIn(0, 59)
        val span = when {
            end > start -> end - start
            end < start -> (end + MINUTES_PER_DAY) - start
            else -> 0
        }
        if (span < 2) {
            return listOf((start + span / 2) % MINUTES_PER_DAY)
        }
        val first = (start + span / 3) % MINUTES_PER_DAY
        val second = (start + (span * 2) / 3) % MINUTES_PER_DAY
        return if (first == second) listOf(first) else listOf(first, second)
    }

    fun computeScheduledFlashcardSlots(
        current: ReminderPreferences,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ScheduledReminderSlot> {
        if (!current.enabled) return emptyList()
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        val todayKey = LocalDayUtil.dateStringFromEpochDay(todayStudyDay)
        val sentCountToday = if (current.flashcardNotifStudyDay == todayKey) {
            current.flashcardNotifSentCount.coerceAtLeast(0)
        } else {
            0
        }
        val lastSlotToday = if (current.flashcardNotifStudyDay == todayKey) {
            current.flashcardNotifLastSlotIndex
        } else {
            -1
        }
        val slotMinutes = computeFlashcardSlotMinutes(
            startHour = current.windowStartHour,
            startMinute = current.windowStartMinute,
            endHour = current.windowEndHour,
            endMinute = current.windowEndMinute
        )
        return slotMinutes.mapIndexed { index, minutesOfDay ->
            val todayTrigger = slotMillisForStudyDay(todayStudyDay, minutesOfDay, timeZone)
            val alreadyUsedToday = sentCountToday >= FLASHCARD_DAILY_MAX_SENDS || lastSlotToday == index
            val trigger = if (alreadyUsedToday || todayTrigger <= nowMillis + MIN_FUTURE_LEAD_MILLIS) {
                slotMillisForStudyDay(todayStudyDay + 1L, minutesOfDay, timeZone)
            } else {
                todayTrigger
            }
            ScheduledReminderSlot(slotIndex = index, triggerAtMillis = trigger)
        }
    }

    fun shouldSendFlashcardReminder(
        current: ReminderPreferences,
        slotIndex: Int,
        dueCount: Int,
        headword: String?,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!current.enabled) return false
        if (dueCount <= 0 || headword.isNullOrBlank()) return false
        val todayKey = LocalDayUtil.studyDayDateString(nowMillis, timeZone)
        if (current.flashcardNotifStudyDay == todayKey) {
            if (current.flashcardNotifSentCount >= FLASHCARD_DAILY_MAX_SENDS) return false
            if (current.flashcardNotifLastSlotIndex == slotIndex) return false
        }
        return true
    }

    fun computeStreakSaverMinutes(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Int {
        val start = (startHour.coerceIn(0, 23) * 60) + startMinute.coerceIn(0, 59)
        val end = (endHour.coerceIn(0, 23) * 60) + endMinute.coerceIn(0, 59)
        val span = when {
            end > start -> end - start
            end < start -> (end + MINUTES_PER_DAY) - start
            else -> 0
        }
        val latestOffset = (span - STREAK_SAVER_END_OFFSET_MINUTES).coerceAtLeast(0)
        val defaultMinutes = STREAK_SAVER_DEFAULT_HOUR * 60 + STREAK_SAVER_DEFAULT_MINUTE
        val defaultOffset = (defaultMinutes - start + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val chosenOffset = if (defaultOffset <= span) {
            minOf(defaultOffset, latestOffset)
        } else {
            latestOffset
        }
        return (start + chosenOffset) % MINUTES_PER_DAY
    }

    fun computeNextStreakSaverTriggerMillis(
        current: ReminderPreferences,
        nowMillis: Long,
        completedToday: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (!current.enabled) return 0L
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        val todayKey = LocalDayUtil.dateStringFromEpochDay(todayStudyDay)
        val alreadySentToday = current.lastStreakSaverStudyDay == todayKey
        val targetMinutes = computeStreakSaverMinutes(
            startHour = current.windowStartHour,
            startMinute = current.windowStartMinute,
            endHour = current.windowEndHour,
            endMinute = current.windowEndMinute
        )
        val todayTrigger = slotMillisForStudyDay(todayStudyDay, targetMinutes, timeZone)
        return if (completedToday || alreadySentToday || todayTrigger <= nowMillis + MIN_FUTURE_LEAD_MILLIS) {
            slotMillisForStudyDay(todayStudyDay + 1L, targetMinutes, timeZone)
        } else {
            todayTrigger
        }
    }

    fun shouldSendStreakSaver(
        current: ReminderPreferences,
        validStreakDays: Int,
        todayStudySeconds: Long,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!current.enabled) return false
        if (validStreakDays < 1) return false
        if (shouldSkipForToday(current, todayStudySeconds, nowMillis, timeZone)) return false
        val todayKey = LocalDayUtil.studyDayDateString(nowMillis, timeZone)
        return current.lastStreakSaverStudyDay != todayKey
    }

    fun computeStudyWeekRange(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): StudyWeekRange {
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        val dayMeta = LocalDayUtil.dayMetadata(todayStudyDay)
        val daysSinceMonday = if (dayMeta.dayOfWeek == Calendar.SUNDAY) {
            6L
        } else {
            (dayMeta.dayOfWeek - Calendar.MONDAY).toLong()
        }
        val mondayStudyDay = todayStudyDay - daysSinceMonday
        val sundayStudyDay = mondayStudyDay + 6L
        val startMillis = LocalDayUtil.studyDayRangeMillis(mondayStudyDay, timeZone).first
        val endMillisExclusive = LocalDayUtil.studyDayRangeMillis(sundayStudyDay, timeZone).second
        return StudyWeekRange(
            weekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone),
            startDayKey = LocalDayUtil.dateStringFromEpochDay(mondayStudyDay),
            endDayKey = LocalDayUtil.dateStringFromEpochDay(sundayStudyDay),
            startMillis = startMillis,
            endMillisExclusive = endMillisExclusive
        )
    }

    fun computeNextSundayRecapMillis(
        current: ReminderPreferences,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (!current.enabled) return 0L
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
        val dayMeta = LocalDayUtil.dayMetadata(todayStudyDay)
        val daysUntilSunday = if (dayMeta.dayOfWeek == Calendar.SUNDAY) {
            0L
        } else {
            (Calendar.SUNDAY + 7 - dayMeta.dayOfWeek).toLong() % 7L
        }
        val thisSundayStudyDay = todayStudyDay + daysUntilSunday
        val recapMinutes = WEEKLY_RECAP_HOUR * 60 + WEEKLY_RECAP_MINUTE
        val thisSundayTrigger = slotMillisForStudyDay(thisSundayStudyDay, recapMinutes, timeZone)
        val alreadySentThisWeek = current.lastWeeklyRecapWeekId == currentWeekId
        return if (!alreadySentThisWeek && thisSundayTrigger > nowMillis + MIN_FUTURE_LEAD_MILLIS) {
            thisSundayTrigger
        } else {
            slotMillisForStudyDay(thisSundayStudyDay + 7L, recapMinutes, timeZone)
        }
    }

    fun shouldSendWeeklyRecap(
        current: ReminderPreferences,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!current.enabled) return false
        val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
        return current.lastWeeklyRecapWeekId != currentWeekId
    }

    fun computeScheduledSlots(
        current: ReminderPreferences,
        nowMillis: Long,
        completedToday: Boolean,
        timeZone: TimeZone = TimeZone.getDefault(),
        lastStatsQualifiedStudyDay: String = ""
    ): List<ScheduledReminderSlot> {
        if (!current.enabled) return emptyList()
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        val effectiveFrequency = if (isCooldownActive(current, nowMillis, lastStatsQualifiedStudyDay, timeZone)) {
            1
        } else {
            current.frequencyPerDay
        }
        val slotMinutes = computeDailySlotMinutes(
            frequency = effectiveFrequency,
            startHour = current.windowStartHour,
            startMinute = current.windowStartMinute,
            endHour = current.windowEndHour,
            endMinute = current.windowEndMinute
        )
        return slotMinutes.mapIndexed { index, minutesOfDay ->
            val todayTrigger = slotMillisForStudyDay(todayStudyDay, minutesOfDay, timeZone)
            val trigger = if (completedToday || todayTrigger <= nowMillis + MIN_FUTURE_LEAD_MILLIS) {
                slotMillisForStudyDay(todayStudyDay + 1L, minutesOfDay, timeZone)
            } else {
                todayTrigger
            }
            ScheduledReminderSlot(slotIndex = index, triggerAtMillis = trigger)
        }
    }

    fun evaluateSlotAlarm(
        current: ReminderPreferences,
        slotIndex: Int,
        todayStudySeconds: Long,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        lastStatsQualifiedStudyDay: String = ""
    ): SlotEvaluationResult {
        if (!current.enabled) {
            return SlotEvaluationResult.CancelAll(
                current.copy(nextScheduledTriggerAt = 0L)
            )
        }
        val todayKey = LocalDayUtil.studyDayDateString(nowMillis, timeZone)
        val completedToday = shouldSkipForToday(current, todayStudySeconds, nowMillis, timeZone)
        if (completedToday) {
            val updatedDay = if (todayStudySeconds >= DAILY_AUTO_STOP_SECONDS) {
                todayKey
            } else {
                current.lastCompletedStudyDay
            }
            val updatedPrefs = current.copy(
                lastCompletedStudyDay = updatedDay,
                ignoredCount = 0,
                isPausedDueToInactivity = false
            )
            val tomorrowSlots = computeScheduledSlots(
                current = updatedPrefs,
                nowMillis = nowMillis,
                completedToday = true,
                timeZone = timeZone,
                lastStatsQualifiedStudyDay = lastStatsQualifiedStudyDay
            )
            return SlotEvaluationResult.SkipAndRescheduleTomorrow(
                updatedState = updatedPrefs.copy(
                    nextScheduledTriggerAt = tomorrowSlots.minOfOrNull { it.triggerAtMillis } ?: 0L,
                    scheduledDailySlotsSignature = dailySlotsSignature(tomorrowSlots)
                ),
                tomorrowSlots = tomorrowSlots
            )
        }

        val cooldownActive = isCooldownActive(current, nowMillis, lastStatsQualifiedStudyDay, timeZone)
        val effectiveFrequency = if (cooldownActive) 1 else current.frequencyPerDay
        val slotMinutes = computeDailySlotMinutes(
            frequency = effectiveFrequency,
            startHour = current.windowStartHour,
            startMinute = current.windowStartMinute,
            endHour = current.windowEndHour,
            endMinute = current.windowEndMinute
        )
        if (slotIndex !in slotMinutes.indices) {
            // Stale slot after frequency reduction or cooldown throttle — do not spam.
            val nextSlots = computeScheduledSlots(
                current = current,
                nowMillis = nowMillis,
                completedToday = false,
                timeZone = timeZone,
                lastStatsQualifiedStudyDay = lastStatsQualifiedStudyDay
            )
            return SlotEvaluationResult.SkipAndRescheduleTomorrow(
                updatedState = current.copy(
                    nextScheduledTriggerAt = nextSlots.minOfOrNull { it.triggerAtMillis } ?: 0L,
                    scheduledDailySlotsSignature = dailySlotsSignature(nextSlots)
                ),
                tomorrowSlots = nextSlots
            )
        }

        val messageIndex = ((current.messageCursor % ROTATING_MESSAGE_COUNT) + ROTATING_MESSAGE_COUNT) %
            ROTATING_MESSAGE_COUNT
        val nextCursor = if (cooldownActive) current.messageCursor else (messageIndex + 1) % ROTATING_MESSAGE_COUNT
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        val nextSlotTrigger = slotMillisForStudyDay(
            studyEpochDay = todayStudyDay + 1L,
            minutesOfDay = slotMinutes[slotIndex],
            timeZone = timeZone
        )
        val updatedState = current.copy(
            messageCursor = nextCursor,
            lastReminderSentAt = nowMillis,
            nextScheduledTriggerAt = nextSlotTrigger
        )
        return SlotEvaluationResult.SendAndRescheduleSlot(
            messageIndex = messageIndex,
            updatedState = updatedState,
            nextSlotTriggerAtMillis = nextSlotTrigger,
            isCooldownReminder = cooldownActive
        )
    }

    fun slotMillisForStudyDay(
        studyEpochDay: Long,
        minutesOfDay: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val safeMinutes = ((minutesOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val hour = safeMinutes / 60
        val minute = safeMinutes % 60
        val calendarEpochDay = if (hour < LocalDayUtil.STUDY_DAY_OFFSET_HOURS) {
            studyEpochDay + 1L
        } else {
            studyEpochDay
        }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = calendarEpochDay * LocalDayUtil.MILLIS_PER_DAY
        }
        return Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun currentIntervalDays(ignoredCount: Int): Int {
        return when {
            ignoredCount <= 0 -> 1
            ignoredCount == 1 -> 2
            else -> 3
        }
    }

    fun onNotificationsEnabled(
        current: ReminderPreferences,
        enabled: Boolean,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ReminderPreferences {
        if (!enabled) {
            return current.copy(
                enabled = false,
                ignoredCount = 0,
                isPausedDueToInactivity = false,
                nextScheduledTriggerAt = 0L
            )
        }
        val readToday = isSameCalendarDay(current.lastReadingActivityAt, nowMillis, timeZone)
        val nextTrigger = computeNextSlotMillis(
            nowMillis = nowMillis,
            hour = current.hour,
            minute = current.minute,
            minDaysAhead = if (readToday) 1 else 0,
            timeZone = timeZone
        )
        return current.copy(
            enabled = true,
            ignoredCount = 0,
            isPausedDueToInactivity = false,
            nextScheduledTriggerAt = nextTrigger
        )
    }

    fun onPreferredTimeChanged(
        current: ReminderPreferences,
        hour: Int,
        minute: Int,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ReminderPreferences {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)
        if (!current.enabled) {
            return current.copy(
                hour = clampedHour,
                minute = clampedMinute,
                nextScheduledTriggerAt = 0L
            )
        }
        if (current.isPausedDueToInactivity) {
            return current.copy(
                hour = clampedHour,
                minute = clampedMinute,
                nextScheduledTriggerAt = 0L
            )
        }
        val readToday = isSameCalendarDay(current.lastReadingActivityAt, nowMillis, timeZone)
        val nextTrigger = computeNextSlotMillis(
            nowMillis = nowMillis,
            hour = clampedHour,
            minute = clampedMinute,
            minDaysAhead = if (readToday) 1 else 0,
            timeZone = timeZone
        )
        return current.copy(
            hour = clampedHour,
            minute = clampedMinute,
            nextScheduledTriggerAt = nextTrigger
        )
    }

    fun onReadingActivityRecorded(
        current: ReminderPreferences,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ReminderPreferences {
        val nextTrigger = if (current.enabled) {
            computeNextSlotMillis(
                nowMillis = nowMillis,
                hour = current.hour,
                minute = current.minute,
                minDaysAhead = 1,
                timeZone = timeZone
            )
        } else {
            0L
        }
        return current.copy(
            ignoredCount = 0,
            isPausedDueToInactivity = false,
            lastReadingActivityAt = maxOf(current.lastReadingActivityAt, nowMillis),
            nextScheduledTriggerAt = nextTrigger
        )
    }

    fun evaluateAlarmTrigger(
        current: ReminderPreferences,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): AlarmEvaluationResult {
        if (!current.enabled || current.isPausedDueToInactivity) {
            return AlarmEvaluationResult.Cancel(
                current.copy(nextScheduledTriggerAt = 0L)
            )
        }

        val readToday = isSameCalendarDay(current.lastReadingActivityAt, nowMillis, timeZone)
        val readSinceLastReminder =
            current.lastReminderSentAt > 0L && current.lastReadingActivityAt > current.lastReminderSentAt

        if (readToday || readSinceLastReminder) {
            val nextTrigger = computeNextSlotMillis(
                nowMillis = nowMillis,
                hour = current.hour,
                minute = current.minute,
                minDaysAhead = 1,
                timeZone = timeZone
            )
            return AlarmEvaluationResult.SkipAndReschedule(
                updatedState = current.copy(
                    ignoredCount = 0,
                    isPausedDueToInactivity = false,
                    nextScheduledTriggerAt = nextTrigger
                ),
                nextTriggerAtMillis = nextTrigger
            )
        }

        if (current.ignoredCount >= PAUSE_THRESHOLD_IGNORED) {
            val pausedState = current.copy(
                isPausedDueToInactivity = true,
                lastReminderSentAt = nowMillis,
                nextScheduledTriggerAt = 0L
            )
            return AlarmEvaluationResult.SendAndUpdate(
                tier = ReminderMessageTier.FINAL_PAUSE,
                updatedState = pausedState,
                nextTriggerAtMillis = null
            )
        }

        val tier = when (current.ignoredCount) {
            0 -> ReminderMessageTier.FRIENDLY_START
            1 -> ReminderMessageTier.GENTLE_NUDGE
            else -> ReminderMessageTier.SOFT_CHECK_IN
        }
        val daysUntilNext = currentIntervalDays(current.ignoredCount)
        val nextTrigger = computeNextSlotMillis(
            nowMillis = nowMillis,
            hour = current.hour,
            minute = current.minute,
            minDaysAhead = daysUntilNext,
            timeZone = timeZone
        )
        val updatedState = current.copy(
            ignoredCount = current.ignoredCount + 1,
            isPausedDueToInactivity = false,
            lastReminderSentAt = nowMillis,
            nextScheduledTriggerAt = nextTrigger
        )
        return AlarmEvaluationResult.SendAndUpdate(
            tier = tier,
            updatedState = updatedState,
            nextTriggerAtMillis = nextTrigger
        )
    }

    fun computeSyncTriggerMillis(
        current: ReminderPreferences,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (!current.enabled || current.isPausedDueToInactivity) return null
        if (current.nextScheduledTriggerAt > nowMillis + MIN_FUTURE_LEAD_MILLIS) {
            return current.nextScheduledTriggerAt
        }
        val minDaysAhead = if (current.ignoredCount > 0) {
            currentIntervalDays((current.ignoredCount - 1).coerceAtLeast(0))
        } else if (isSameCalendarDay(current.lastReadingActivityAt, nowMillis, timeZone)) {
            1
        } else {
            0
        }
        return computeNextSlotMillis(
            nowMillis = nowMillis,
            hour = current.hour,
            minute = current.minute,
            minDaysAhead = minDaysAhead,
            timeZone = timeZone
        )
    }

    fun computeNextSlotMillis(
        nowMillis: Long,
        hour: Int,
        minute: Int,
        minDaysAhead: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (minDaysAhead > 0) {
                add(Calendar.DAY_OF_YEAR, minDaysAhead)
            }
        }
        while (cal.timeInMillis <= nowMillis + MIN_FUTURE_LEAD_MILLIS) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun isSameCalendarDay(
        firstMillis: Long,
        secondMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (firstMillis <= 0L || secondMillis <= 0L) return false
        return LocalDayUtil.studyDayEpochDay(firstMillis, timeZone) ==
            LocalDayUtil.studyDayEpochDay(secondMillis, timeZone)
    }
}
