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
    val nextScheduledTriggerAt: Long = 0L
)

data class ScheduledReminderSlot(
    val slotIndex: Int,
    val triggerAtMillis: Long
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
        val nextSlotTriggerAtMillis: Long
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

    fun computeScheduledSlots(
        current: ReminderPreferences,
        nowMillis: Long,
        completedToday: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ScheduledReminderSlot> {
        if (!current.enabled) return emptyList()
        val todayStudyDay = LocalDayUtil.studyDayEpochDay(nowMillis, timeZone)
        val slotMinutes = computeDailySlotMinutes(
            frequency = current.frequencyPerDay,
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
        timeZone: TimeZone = TimeZone.getDefault()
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
                timeZone = timeZone
            )
            return SlotEvaluationResult.SkipAndRescheduleTomorrow(
                updatedState = updatedPrefs.copy(
                    nextScheduledTriggerAt = tomorrowSlots.minOfOrNull { it.triggerAtMillis } ?: 0L
                ),
                tomorrowSlots = tomorrowSlots
            )
        }

        val slotMinutes = computeDailySlotMinutes(
            frequency = current.frequencyPerDay,
            startHour = current.windowStartHour,
            startMinute = current.windowStartMinute,
            endHour = current.windowEndHour,
            endMinute = current.windowEndMinute
        )
        if (slotIndex !in slotMinutes.indices) {
            // Stale slot after frequency reduction — do not spam, just cancel all and let sync keep valid slots.
            return SlotEvaluationResult.SkipAndRescheduleTomorrow(
                updatedState = current,
                tomorrowSlots = computeScheduledSlots(
                    current = current,
                    nowMillis = nowMillis,
                    completedToday = false,
                    timeZone = timeZone
                )
            )
        }

        val messageIndex = ((current.messageCursor % ROTATING_MESSAGE_COUNT) + ROTATING_MESSAGE_COUNT) %
            ROTATING_MESSAGE_COUNT
        val nextCursor = (messageIndex + 1) % ROTATING_MESSAGE_COUNT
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
            nextSlotTriggerAtMillis = nextSlotTrigger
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
