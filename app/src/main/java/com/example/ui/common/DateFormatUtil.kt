package com.example.ui.common

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Thread-safe cached date formatter to avoid allocating SimpleDateFormat
 * inside LazyColumn item composables during fast scrolling.
 */
object DateFormatUtil {
    private val formattersByTag = object : ThreadLocal<MutableMap<String, SimpleDateFormat>>() {
        override fun initialValue(): MutableMap<String, SimpleDateFormat> = HashMap(4)
    }

    private val shortDayFormattersByTag = object : ThreadLocal<MutableMap<String, SimpleDateFormat>>() {
        override fun initialValue(): MutableMap<String, SimpleDateFormat> = HashMap(4)
    }

    private val isoParsersByTz = object : ThreadLocal<MutableMap<String, SimpleDateFormat>>() {
        override fun initialValue(): MutableMap<String, SimpleDateFormat> = HashMap(2)
    }

    fun formatEditorialDate(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        val cache = formattersByTag.get() ?: return ""
        val key = locale.language.ifEmpty { "en" }
        val formatter = cache.getOrPut(key) {
            val pattern = if (key.equals("ru", ignoreCase = true)) "d MMM yyyy" else "MMM d, yyyy"
            SimpleDateFormat(pattern, locale)
        }
        return formatter.format(Date(timestamp))
    }

    fun formatIsoDateEditorial(isoDate: String, locale: Locale = Locale.getDefault()): String {
        val trimmed = isoDate.trim()
        if (trimmed.length != 10) return isoDate
        val tz = TimeZone.getDefault()
        val parser = isoParsersByTz.get()?.getOrPut(tz.id) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = tz
            }
        } ?: return isoDate
        val position = ParsePosition(0)
        val parsed = parser.parse(trimmed, position)
        if (parsed == null || position.index != trimmed.length || position.errorIndex != -1) {
            return isoDate
        }
        return formatEditorialDate(parsed.time, locale).ifBlank { isoDate }
    }

    fun formatShortEpochDay(
        epochDay: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cache = shortDayFormattersByTag.get() ?: return ""
        val lang = locale.language.ifEmpty { "en" }
        val key = "${lang}_${timeZone.id}"
        val formatter = cache.getOrPut(key) {
            val pattern = if (lang.equals("ru", ignoreCase = true)) "d MMM" else "MMM d"
            SimpleDateFormat(pattern, locale).apply {
                this.timeZone = timeZone
            }
        }
        val (dayStartMillis, _) = LocalDayUtil.dayRangeMillis(epochDay, timeZone)
        return formatter.format(Date(dayStartMillis))
    }
}
