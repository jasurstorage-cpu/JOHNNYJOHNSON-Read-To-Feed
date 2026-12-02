package com.example.ui.common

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

    fun formatEditorialDate(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        val cache = formattersByTag.get() ?: return ""
        val key = locale.language.ifEmpty { "en" }
        val formatter = cache.getOrPut(key) {
            val pattern = if (key.equals("ru", ignoreCase = true)) "d MMM yyyy" else "MMM d, yyyy"
            SimpleDateFormat(pattern, locale)
        }
        return formatter.format(Date(timestamp))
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
