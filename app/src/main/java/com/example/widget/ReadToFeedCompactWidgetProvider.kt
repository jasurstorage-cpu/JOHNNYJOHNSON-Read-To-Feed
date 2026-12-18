package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReadToFeedCompactWidgetProvider : AppWidgetProvider() {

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
                ReadToFeedWidgetUpdater.refreshCompactNow(appContext, idsCopy)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
        val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    }
}
