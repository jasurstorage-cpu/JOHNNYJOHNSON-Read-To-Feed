package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.TopikDataLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DailyReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val scheduler = TopikDataLocator.provideReminderScheduler(appContext)
        val slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, 0)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_DAILY_REMINDER -> scheduler.handleSlotAlarmFired(slotIndex)
                    ACTION_FLASHCARD_REMINDER -> scheduler.handleFlashcardAlarmFired(slotIndex)
                    ACTION_STREAK_SAVER -> scheduler.handleStreakSaverAlarmFired()
                    ACTION_WEEKLY_RECAP -> scheduler.handleWeeklyRecapAlarmFired()
                    ACTION_SNOOZE_REMINDER -> scheduler.snoozeOneHour()
                    ACTION_SNOOZE_FIRED -> scheduler.handleSnoozeAlarmFired()
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_DATE_CHANGED -> scheduler.syncScheduleAfterSystemEvent(forceReschedule = true)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DAILY_REMINDER = "com.example.notifications.ACTION_DAILY_REMINDER"
        const val ACTION_FLASHCARD_REMINDER = "com.example.notifications.ACTION_FLASHCARD_REMINDER"
        const val ACTION_STREAK_SAVER = "com.example.notifications.ACTION_STREAK_SAVER"
        const val ACTION_WEEKLY_RECAP = "com.example.notifications.ACTION_WEEKLY_RECAP"
        const val ACTION_SNOOZE_REMINDER = "com.example.notifications.ACTION_SNOOZE_REMINDER"
        const val ACTION_SNOOZE_FIRED = "com.example.notifications.ACTION_SNOOZE_FIRED"
        const val EXTRA_SLOT_INDEX = "com.example.notifications.EXTRA_SLOT_INDEX"
    }
}
