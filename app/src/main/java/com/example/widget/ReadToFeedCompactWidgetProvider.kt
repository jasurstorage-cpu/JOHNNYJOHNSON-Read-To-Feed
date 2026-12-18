package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class ReadToFeedCompactWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> {
                val appContext = context.applicationContext
                val manager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull() ?: return
                val ids = manager.getAppWidgetIds(ComponentName(appContext, ReadToFeedCompactWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    onUpdate(appContext, manager, ids)
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val idsCopy = appWidgetIds.copyOf()
        widgetScope.launch {
            try {
                withTimeout(GO_ASYNC_TIMEOUT_MS) {
                    ReadToFeedWidgetUpdater.refreshCompactNow(appContext, idsCopy)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val GO_ASYNC_TIMEOUT_MS = 8_000L
        val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
        val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    }
}
