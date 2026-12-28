package com.example.ui.common

import android.os.Build
import java.time.Instant
import java.time.temporal.WeekFields
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Lightweight, minSdk-24-compatible local-timezone day & ISO-week utilities.
 * Uses a single canonical epoch-day representation across Room DB active-date tracking,
 * 5-minute daily streak rules, Monday ISO-week cookie resets, calendar rendering, and History filtering.
 */
object LocalDayUtil {
    const val MILLIS_PER_DAY = 86_400_000L
    const val STUDY_DAY_OFFSET_HOURS = 4
    const val STUDY_DAY_OFFSET_MS = STUDY_DAY_OFFSET_HOURS * 3_600_000L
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

    /**
     * Returns the study epoch day using a 04:00 AM local-time rollover boundary
     * (`LocalDateTime.minusHours(4).toLocalDate()`), so late-night reading past midnight
     * still counts toward the same study day.
     */
    fun studyDayEpochDay(
        timestampMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return Instant.ofEpochMilli(timestampMillis)
                .atZone(timeZone.toZoneId())
                .toLocalDateTime()
                .minusHours(STUDY_DAY_OFFSET_HOURS.toLong())
                .toLocalDate()
                .toEpochDay()
        }
        return epochDayFromTimestamp(timestampMillis - STUDY_DAY_OFFSET_MS, timeZone)
    }

    fun studyDayDateString(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String = dateStringFromEpochDay(studyDayEpochDay(timestampMillis, timeZone))

    fun yesterdayStudyDayDateString(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String = dateStringFromEpochDay(studyDayEpochDay(timestampMillis, timeZone) - 1L)

    fun localDateString(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String = dateStringFromEpochDay(epochDayFromTimestamp(timestampMillis, timeZone))

    fun yesterdayDateString(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String = dateStringFromEpochDay(epochDayFromTimestamp(timestampMillis, timeZone) - 1L)

    fun dateStringFromEpochDay(epochDay: Long): String {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        val year = utcCal.get(Calendar.YEAR)
        val month = utcCal.get(Calendar.MONTH) + 1
        val day = utcCal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    fun epochDayFromDateString(dateStr: String): Long? {
        val parts = dateStr.split('-')
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            isLenient = false
            clear()
            set(year, month - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return try {
            floorDiv(utcCal.timeInMillis, MILLIS_PER_DAY)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * Computes the ISO-8601 week identifier (e.g. "2026-W49") strictly in [timeZone] (local device TZ).
     */
    fun localIsoWeekId(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val localDate = Instant.ofEpochMilli(timestampMillis)
                .atZone(timeZone.toZoneId())
                .toLocalDate()
            val weekFields = WeekFields.ISO
            val isoYear = localDate.get(weekFields.weekBasedYear())
            val isoWeek = localDate.get(weekFields.weekOfWeekBasedYear())
            return String.format(Locale.US, "%04d-W%02d", isoYear, isoWeek)
        }

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMillis
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
        }
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        // Shift to Thursday of the same ISO week to determine the ISO week-based year safely
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val isoDow = if (dayOfWeek == Calendar.SUNDAY) 7 else dayOfWeek - Calendar.MONDAY + 1
        cal.add(Calendar.DAY_OF_MONTH, 4 - isoDow)
        val isoYear = cal.get(Calendar.YEAR)
        return String.format(Locale.US, "%04d-W%02d", isoYear, week)
    }

    /**
     * Computes the ISO-8601 week identifier using the 04:00 AM local study-day boundary,
     * so Monday 00:00–03:59 still counts toward Sunday's study week.
     */
    fun studyIsoWeekId(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val studyDay = studyDayEpochDay(timestampMillis, timeZone)
        val utcNoonMillis = studyDay * MILLIS_PER_DAY + 12L * 3_600_000L
        return localIsoWeekId(utcNoonMillis, TimeZone.getTimeZone("UTC"))
    }

    /**
     * Returns the signed number of ISO weeks between [fromWeekId] and [toWeekId] (`"YYYY-Www"`).
     * Returns `null` if either string cannot be parsed.
     */
    fun isoWeeksBetween(fromWeekId: String, toWeekId: String): Int? {
        val startMonday = mondayEpochDayOfIsoWeek(fromWeekId) ?: return null
        val endMonday = mondayEpochDayOfIsoWeek(toWeekId) ?: return null
        return ((endMonday - startMonday) / 7L).toInt()
    }

    private fun mondayEpochDayOfIsoWeek(weekId: String): Long? {
        val parts = weekId.split("-W")
        if (parts.size != 2) return null
        val year = parts[0].toIntOrNull() ?: return null
        val week = parts[1].toIntOrNull() ?: return null
        if (week !in 1..53) return null
        return try {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                isLenient = false
                clear()
                firstDayOfWeek = Calendar.MONDAY
                minimalDaysInFirstWeek = 4
                setWeekDate(year, week, Calendar.MONDAY)
            }
            floorDiv(cal.timeInMillis, MILLIS_PER_DAY)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun activeEpochDays(
        timestamps: Iterable<Long>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Set<Long> {
        val result = HashSet<Long>()
        for (ts in timestamps) {
            result.add(studyDayEpochDay(ts, timeZone))
        }
        return result
    }

    fun dayRangeMillis(
        epochDay: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> = dayRangeMillisWithStartHour(
        epochDay = epochDay,
        startHour = 0,
        timeZone = timeZone
    )

    /**
     * Returns `[startMillis, endMillisExclusive)` for a study day aligned to the 04:00 AM
     * local-time rollover boundary, matching [studyDayEpochDay] and [activeEpochDays].
     */
    fun studyDayRangeMillis(
        studyEpochDay: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> = dayRangeMillisWithStartHour(
        epochDay = studyEpochDay,
        startHour = STUDY_DAY_OFFSET_HOURS,
        timeZone = timeZone
    )

    private fun dayRangeMillisWithStartHour(
        epochDay: Long,
        startHour: Int,
        timeZone: TimeZone
    ): Pair<Long, Long> {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        val localCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, startHour)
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
