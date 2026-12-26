package com.example

import com.example.notifications.ReminderPolicy
import com.example.notifications.ReminderPreferences
import com.example.notifications.SlotEvaluationResult
import com.example.ui.common.LocalDayUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SmartNotificationsPolicyTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `flashcard slots are scheduled twice daily inside active window and capped at 2 per study day`() {
        val slots = ReminderPolicy.computeFlashcardSlotMinutes(9, 30, 21, 30)
        assertEquals(listOf(13 * 60 + 30, 17 * 60 + 30), slots)

        val nowAt10 = utcMillis(2026, Calendar.DECEMBER, 26, 10, 0)
        val todayKey = LocalDayUtil.studyDayDateString(nowAt10, utc)

        val enabled = ReminderPreferences(enabled = true)
        assertFalse(ReminderPolicy.shouldSendFlashcardReminder(enabled, 0, dueCount = 0, headword = "기여하다", nowMillis = nowAt10, timeZone = utc))
        assertFalse(ReminderPolicy.shouldSendFlashcardReminder(enabled, 0, dueCount = 5, headword = "   ", nowMillis = nowAt10, timeZone = utc))
        assertTrue(ReminderPolicy.shouldSendFlashcardReminder(enabled, 0, dueCount = 5, headword = "기여하다", nowMillis = nowAt10, timeZone = utc))

        val afterSlot0 = enabled.copy(
            flashcardNotifStudyDay = todayKey,
            flashcardNotifSentCount = 1,
            flashcardNotifLastSlotIndex = 0
        )
        assertFalse(ReminderPolicy.shouldSendFlashcardReminder(afterSlot0, 0, dueCount = 5, headword = "기여하다", nowMillis = nowAt10, timeZone = utc))
        assertTrue(ReminderPolicy.shouldSendFlashcardReminder(afterSlot0, 1, dueCount = 5, headword = "기여하다", nowMillis = nowAt10, timeZone = utc))

        val afterSlot1 = afterSlot0.copy(
            flashcardNotifSentCount = 2,
            flashcardNotifLastSlotIndex = 1
        )
        assertFalse(ReminderPolicy.shouldSendFlashcardReminder(afterSlot1, 0, dueCount = 5, headword = "기여하다", nowMillis = nowAt10, timeZone = utc))
        assertFalse(ReminderPolicy.shouldSendFlashcardReminder(afterSlot1, 1, dueCount = 5, headword = "기여하다", nowMillis = nowAt10, timeZone = utc))

        // Next study day (after 04:00 AM rollover) resets allowance cleanly.
        val nextDayAt10 = utcMillis(2026, Calendar.DECEMBER, 27, 10, 0)
        assertTrue(ReminderPolicy.shouldSendFlashcardReminder(afterSlot1, 0, dueCount = 3, headword = "분석", nowMillis = nextDayAt10, timeZone = utc))
    }

    @Test
    fun `streak saver clamps to active window end minus 30 minutes and stays silent when streak is 0 or goal met`() {
        assertEquals(21 * 60, ReminderPolicy.computeStreakSaverMinutes(9, 30, 21, 30))
        assertEquals(18 * 60 + 30, ReminderPolicy.computeStreakSaverMinutes(9, 0, 19, 0))
        assertEquals(21 * 60, ReminderPolicy.computeStreakSaverMinutes(8, 0, 23, 0))

        val evening = utcMillis(2026, Calendar.DECEMBER, 26, 21, 0)
        val todayKey = LocalDayUtil.studyDayDateString(evening, utc)
        val prefs = ReminderPreferences(enabled = true)

        assertFalse(ReminderPolicy.shouldSendStreakSaver(prefs, validStreakDays = 0, todayStudySeconds = 0L, nowMillis = evening, timeZone = utc))
        assertFalse(ReminderPolicy.shouldSendStreakSaver(prefs, validStreakDays = 4, todayStudySeconds = 300L, nowMillis = evening, timeZone = utc))
        assertTrue(ReminderPolicy.shouldSendStreakSaver(prefs, validStreakDays = 4, todayStudySeconds = 299L, nowMillis = evening, timeZone = utc))

        val alreadySent = prefs.copy(lastStreakSaverStudyDay = todayKey)
        assertFalse(ReminderPolicy.shouldSendStreakSaver(alreadySent, validStreakDays = 4, todayStudySeconds = 0L, nowMillis = evening, timeZone = utc))
    }

    @Test
    fun `weekly recap targets Sunday 20_00 and deduplicates per ISO study week`() {
        // Saturday Dec 26, 2026 10:00 UTC -> Sunday Dec 27, 2026 20:00 UTC
        val saturday = utcMillis(2026, Calendar.DECEMBER, 26, 10, 0)
        val expectedSunday = utcMillis(2026, Calendar.DECEMBER, 27, 20, 0)
        val prefs = ReminderPreferences(enabled = true)
        assertEquals(expectedSunday, ReminderPolicy.computeNextSundayRecapMillis(prefs, saturday, utc))
        assertTrue(ReminderPolicy.shouldSendWeeklyRecap(prefs, expectedSunday, utc))

        val weekRange = ReminderPolicy.computeStudyWeekRange(expectedSunday, utc)
        assertEquals("2026-12-21", weekRange.startDayKey)
        assertEquals("2026-12-27", weekRange.endDayKey)

        val sentThisWeek = prefs.copy(lastWeeklyRecapWeekId = weekRange.weekId)
        assertFalse(ReminderPolicy.shouldSendWeeklyRecap(sentThisWeek, expectedSunday, utc))
        val expectedNextSunday = utcMillis(2027, Calendar.JANUARY, 3, 20, 0)
        assertEquals(expectedNextSunday, ReminderPolicy.computeNextSundayRecapMillis(sentThisWeek, expectedSunday, utc))
    }

    @Test
    fun `smart cooldown throttles to 1 gentle midday reminder after 3 inactive days and resumes on read`() {
        val now = utcMillis(2026, Calendar.DECEMBER, 26, 10, 0)
        val brandNew = ReminderPreferences(enabled = true, frequencyPerDay = 5)
        assertNull(ReminderPolicy.daysSinceLastRead(brandNew, now, timeZone = utc))
        assertFalse(ReminderPolicy.isCooldownActive(brandNew, now, timeZone = utc))
        assertEquals(5, ReminderPolicy.computeScheduledSlots(brandNew, now, completedToday = false, timeZone = utc).size)

        val twoDaysInactive = brandNew.copy(
            lastCompletedStudyDay = "2026-12-24"
        )
        assertEquals(2L, ReminderPolicy.daysSinceLastRead(twoDaysInactive, now, timeZone = utc))
        assertFalse(ReminderPolicy.isCooldownActive(twoDaysInactive, now, timeZone = utc))
        assertEquals(5, ReminderPolicy.computeScheduledSlots(twoDaysInactive, now, completedToday = false, timeZone = utc).size)

        val threeDaysInactive = brandNew.copy(
            lastCompletedStudyDay = "2026-12-23"
        )
        assertEquals(3L, ReminderPolicy.daysSinceLastRead(threeDaysInactive, now, timeZone = utc))
        assertTrue(ReminderPolicy.isCooldownActive(threeDaysInactive, now, timeZone = utc))

        val cooldownSlots = ReminderPolicy.computeScheduledSlots(threeDaysInactive, now, completedToday = false, timeZone = utc)
        assertEquals(1, cooldownSlots.size)
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 26, 15, 30), cooldownSlots.first().triggerAtMillis)

        val eval0 = ReminderPolicy.evaluateSlotAlarm(threeDaysInactive, slotIndex = 0, todayStudySeconds = 0L, nowMillis = now, timeZone = utc)
        assertTrue(eval0 is SlotEvaluationResult.SendAndRescheduleSlot)
        assertTrue((eval0 as SlotEvaluationResult.SendAndRescheduleSlot).isCooldownReminder)

        // Stale extra slot from before cooldown skips silently.
        val eval2 = ReminderPolicy.evaluateSlotAlarm(threeDaysInactive, slotIndex = 2, todayStudySeconds = 0L, nowMillis = now, timeZone = utc)
        assertTrue(eval2 is SlotEvaluationResult.SkipAndRescheduleTomorrow)

        // Master toggle off disables all smart notifications.
        val disabled = threeDaysInactive.copy(enabled = false)
        assertTrue(ReminderPolicy.computeScheduledSlots(disabled, now, completedToday = false, timeZone = utc).isEmpty())
        assertTrue(ReminderPolicy.computeScheduledFlashcardSlots(disabled, now, timeZone = utc).isEmpty())
        assertEquals(0L, ReminderPolicy.computeNextStreakSaverTriggerMillis(disabled, now, completedToday = false, timeZone = utc))
        assertEquals(0L, ReminderPolicy.computeNextSundayRecapMillis(disabled, now, timeZone = utc))
        assertFalse(ReminderPolicy.shouldSendFlashcardReminder(disabled, 0, dueCount = 5, headword = "기여하다", nowMillis = now, timeZone = utc))
        assertFalse(ReminderPolicy.shouldSendStreakSaver(disabled, validStreakDays = 5, todayStudySeconds = 0L, nowMillis = now, timeZone = utc))
        assertFalse(ReminderPolicy.shouldSendWeeklyRecap(disabled, now, timeZone = utc))
    }
}
