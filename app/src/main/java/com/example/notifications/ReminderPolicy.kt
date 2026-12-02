package com.example.notifications

import java.util.Calendar
import java.util.TimeZone

data class ReminderPreferences(
    val enabled: Boolean = false,
    val hour: Int = ReminderPolicy.DEFAULT_HOUR,
    val minute: Int = ReminderPolicy.DEFAULT_MINUTE,
    val ignoredCount: Int = 0,
    val isPausedDueToInactivity: Boolean = false,
    val lastReadingActivityAt: Long = 0L,
    val lastReminderSentAt: Long = 0L,
    val nextScheduledTriggerAt: Long = 0L
)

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
    const val DEFAULT_HOUR = 20
    const val DEFAULT_MINUTE = 0
    const val PAUSE_THRESHOLD_IGNORED = 3
    private const val MIN_FUTURE_LEAD_MILLIS = 30_000L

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
        val first = Calendar.getInstance(timeZone).apply { timeInMillis = firstMillis }
        val second = Calendar.getInstance(timeZone).apply { timeInMillis = secondMillis }
        return first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
            first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)
    }
}
