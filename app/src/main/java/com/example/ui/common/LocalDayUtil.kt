package com.example.ui.common

import java.util.Calendar
import java.util.TimeZone

/**
 * Lightweight, minSdk-24-compatible local-timezone day utilities.
 * Uses a single canonical epoch-day representation across Room DB active-date tracking,
 * streak calculation, calendar rendering, and History date filtering.
 */
object LocalDayUtil {
    const val MILLIS_PER_DAY = 86_400_000L
    private const val MAX_STREAK_LOOKBACK_DAYS = 365

    data class DayMetadata(
        val dayOfWeek: Int,
        val dayOfMonth: Int
    )

    fun epochDayFromTimestamp(
        timestampMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val localMillis = timestampMillis + timeZone.getOffset(timestampMillis)
        return floorDiv(localMillis, MILLIS_PER_DAY)
    }

    fun activeEpochDays(
        timestamps: Iterable<Long>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Set<Long> {
        val result = HashSet<Long>()
        for (ts in timestamps) {
            result.add(epochDayFromTimestamp(ts, timeZone))
        }
        return result
    }

    fun dayRangeMillis(
        epochDay: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        val localCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMillis = localCal.timeInMillis
        localCal.add(Calendar.DAY_OF_MONTH, 1)
        val endMillisExclusive = localCal.timeInMillis
        return startMillis to endMillisExclusive
    }

    fun dayMetadata(epochDay: Long): DayMetadata {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        return DayMetadata(
            dayOfWeek = utcCal.get(Calendar.DAY_OF_WEEK),
            dayOfMonth = utcCal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun computeStreakDays(
        activeEpochDays: Set<Long>,
        todayEpochDay: Long
    ): Int {
        if (activeEpochDays.isEmpty()) return 0
        var cursor = when {
            todayEpochDay in activeEpochDays -> todayEpochDay
            (todayEpochDay - 1L) in activeEpochDays -> todayEpochDay - 1L
            else -> return 0
        }
        var streak = 0
        while (streak < MAX_STREAK_LOOKBACK_DAYS && cursor in activeEpochDays) {
            streak++
            cursor--
        }
        return streak
    }

    private fun floorDiv(x: Long, y: Long): Long {
        var r = x / y
        if ((x xor y) < 0L && r * y != x) {
            r--
        }
        return r
    }
}
