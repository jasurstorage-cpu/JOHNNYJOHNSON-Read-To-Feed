package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.VisibleForTesting
import com.example.MainActivity
import com.example.R
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object ReadToFeedWidgetUpdater {

    private const val COLOR_CHARCOAL_PRIMARY_INK = 0xFFE8E0CC.toInt()
    private const val COLOR_CHARCOAL_SECONDARY_TEXT = 0xFF9E9587.toInt()
    private const val COLOR_CREAM_PRIMARY_INK = 0xFF2B2118.toInt()
    private const val COLOR_CREAM_SECONDARY_TEXT = 0xFF5C5248.toInt()
    private const val COLOR_CREAM_TEXT = 0xFFF4EFE6.toInt()
    private const val COLOR_DARK_TEXT = 0xFF1E1B18.toInt()
    private const val COLOR_GOLD = 0xFFC89D54.toInt()
    private const val COLOR_GOLD_DARK_MODE_ACCENT = 0xFF9C7434.toInt()
    private const val COLOR_FOREST_PINE = 0xFF355042.toInt()

    private const val REQ_CODE_WIDE_HOME = 4101
    private const val REQ_CODE_WIDE_CREATE = 4102
    private const val REQ_CODE_COMPACT_HOME = 4201

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val refreshMutex = Mutex()

    fun refreshAllAsync(context: Context) {
        val appContext = context.applicationContext
        refreshScope.launch {
            refreshAllNow(appContext)
        }
    }

    suspend fun refreshAllNow(context: Context) {
        val appContext = context.applicationContext
        refreshMutex.withLock {
            val manager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull() ?: return
            val wideIds = runCatching {
                manager.getAppWidgetIds(ComponentName(appContext, ReadToFeedWideWidgetProvider::class.java))
            }.getOrDefault(IntArray(0))
            val compactIds = runCatching {
                manager.getAppWidgetIds(ComponentName(appContext, ReadToFeedCompactWidgetProvider::class.java))
            }.getOrDefault(IntArray(0))

            if (wideIds.isEmpty() && compactIds.isEmpty()) return

            val model = ReadToFeedWidgetStateBuilder.loadFromApp(appContext)
            if (wideIds.isNotEmpty()) {
                val wideViews = buildWideRemoteViews(appContext, model)
                wideIds.forEach { widgetId ->
                    manager.updateAppWidget(widgetId, wideViews)
                }
            }
            if (compactIds.isNotEmpty()) {
                val compactViews = buildCompactRemoteViews(appContext, model)
                compactIds.forEach { widgetId ->
                    manager.updateAppWidget(widgetId, compactViews)
                }
            }
        }
    }

    suspend fun refreshWideNow(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        refreshMutex.withLock {
            val manager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull() ?: return
            val model = ReadToFeedWidgetStateBuilder.loadFromApp(appContext)
            val wideViews = buildWideRemoteViews(appContext, model)
            appWidgetIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, wideViews)
            }
        }
    }

    suspend fun refreshCompactNow(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        refreshMutex.withLock {
            val manager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull() ?: return
            val model = ReadToFeedWidgetStateBuilder.loadFromApp(appContext)
            val compactViews = buildCompactRemoteViews(appContext, model)
            appWidgetIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, compactViews)
            }
        }
    }

    @VisibleForTesting
    fun buildWideRemoteViews(
        context: Context,
        model: ReadToFeedWidgetUiModel
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_read_to_feed_wide)
        val isDark = model.theme == AppTheme.WARM_CHARCOAL

        views.setInt(
            R.id.widget_wide_root,
            "setBackgroundResource",
            if (isDark) R.drawable.bg_widget_card_dark else R.drawable.bg_widget_card_light
        )
        views.setInt(
            R.id.widget_wide_badge_ring,
            "setBackgroundResource",
            if (isDark) R.drawable.bg_widget_badge_dark else R.drawable.bg_widget_badge_light
        )
        views.setInt(
            R.id.widget_wide_read_button,
            "setBackgroundResource",
            if (isDark) R.drawable.bg_widget_read_btn_dark else R.drawable.bg_widget_read_btn_light
        )

        views.setInt(
            R.id.widget_wide_bunny,
            "setColorFilter",
            if (isDark) COLOR_CREAM_TEXT else COLOR_CREAM_PRIMARY_INK
        )
        views.setInt(
            R.id.widget_wide_flame,
            "setColorFilter",
            if (isDark) COLOR_GOLD else COLOR_GOLD_DARK_MODE_ACCENT
        )
        views.setInt(
            R.id.widget_wide_pine_sprig,
            "setColorFilter",
            if (isDark) COLOR_GOLD else COLOR_FOREST_PINE
        )

        views.setViewVisibility(
            R.id.widget_wide_pine_sprig,
            if (model.isFestiveEnabled) View.VISIBLE else View.GONE
        )
        views.setViewVisibility(
            R.id.widget_wide_corner_ribbon,
            if (!isDark && model.isFestiveEnabled) View.VISIBLE else View.GONE
        )

        views.setTextViewText(R.id.widget_wide_header, model.brandHeaderLabel)
        views.setTextColor(
            R.id.widget_wide_header,
            if (isDark) COLOR_CHARCOAL_SECONDARY_TEXT else COLOR_CREAM_SECONDARY_TEXT
        )

        views.setTextViewText(R.id.widget_wide_streak, model.streakDaysLabel)
        views.setTextColor(
            R.id.widget_wide_streak,
            if (isDark) COLOR_CHARCOAL_PRIMARY_INK else COLOR_CREAM_PRIMARY_INK
        )

        views.setTextViewText(R.id.widget_wide_subtitle, model.stageSubtitle)
        views.setTextColor(
            R.id.widget_wide_subtitle,
            if (isDark) COLOR_CHARCOAL_SECONDARY_TEXT else COLOR_CREAM_SECONDARY_TEXT
        )

        views.setViewVisibility(R.id.widget_wide_progress_dark, if (isDark) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_wide_progress_light, if (isDark) View.GONE else View.VISIBLE)
        val progressBarId = if (isDark) R.id.widget_wide_progress_dark else R.id.widget_wide_progress_light
        views.setProgressBar(progressBarId, 100, model.weeklyProgressPercent, false)

        views.setTextViewText(R.id.widget_wide_progress_label, model.wideCookiesLabel)
        views.setTextColor(
            R.id.widget_wide_progress_label,
            if (isDark) COLOR_CHARCOAL_SECONDARY_TEXT else COLOR_CREAM_SECONDARY_TEXT
        )

        views.setTextViewText(R.id.widget_wide_read_button, model.readButtonLabel)
        views.setTextColor(
            R.id.widget_wide_read_button,
            if (isDark) COLOR_DARK_TEXT else COLOR_CREAM_TEXT
        )

        views.setContentDescription(R.id.widget_wide_bunny, model.bunnyContentDescription)
        views.setContentDescription(R.id.widget_wide_read_touch_target, model.readButtonContentDescription)

        views.setOnClickPendingIntent(
            R.id.widget_wide_root,
            createLaunchPendingIntent(
                context = context,
                requestCode = REQ_CODE_WIDE_HOME,
                destination = ReadToFeedWidgetContract.DESTINATION_HOME,
                action = ReadToFeedWidgetContract.ACTION_OPEN_HOME
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_wide_read_touch_target,
            createLaunchPendingIntent(
                context = context,
                requestCode = REQ_CODE_WIDE_CREATE,
                destination = ReadToFeedWidgetContract.DESTINATION_CREATE_READING,
                action = ReadToFeedWidgetContract.ACTION_OPEN_CREATE_READING
            )
        )

        return views
    }

    @VisibleForTesting
    fun buildCompactRemoteViews(
        context: Context,
        model: ReadToFeedWidgetUiModel
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_read_to_feed_compact)
        val isDark = model.theme == AppTheme.WARM_CHARCOAL

        views.setInt(
            R.id.widget_compact_root,
            "setBackgroundResource",
            if (isDark) R.drawable.bg_widget_card_dark else R.drawable.bg_widget_card_light
        )

        views.setTextViewText(R.id.widget_compact_header_latin, model.brandLatinLabel)
        views.setTextViewText(R.id.widget_compact_header_korean, model.brandKoreanLabel)
        val headerTextColor = if (isDark) COLOR_CHARCOAL_SECONDARY_TEXT else COLOR_CREAM_SECONDARY_TEXT
        views.setTextColor(R.id.widget_compact_header_latin, headerTextColor)
        views.setTextColor(R.id.widget_compact_header_korean, headerTextColor)

        views.setInt(R.id.widget_compact_header_star, "setColorFilter", COLOR_GOLD)
        views.setViewVisibility(
            R.id.widget_compact_header_star,
            if (isDark && model.isFestiveEnabled) View.VISIBLE else View.GONE
        )

        val ringBitmap = WidgetRingBitmapRenderer.getOrCreateRingBitmap(
            theme = model.theme,
            progressFraction = model.weeklyProgressFraction,
            isFestiveEnabled = model.isFestiveEnabled
        )
        views.setImageViewBitmap(R.id.widget_compact_ring_image, ringBitmap)

        views.setInt(
            R.id.widget_compact_bunny,
            "setColorFilter",
            if (isDark) COLOR_CREAM_TEXT else COLOR_CREAM_PRIMARY_INK
        )

        views.setTextViewText(R.id.widget_compact_streak_number, model.compactStreakNumberLabel)
        views.setTextColor(
            R.id.widget_compact_streak_number,
            if (isDark) COLOR_CHARCOAL_PRIMARY_INK else COLOR_CREAM_PRIMARY_INK
        )

        views.setInt(
            R.id.widget_compact_flame,
            "setColorFilter",
            if (isDark) COLOR_GOLD else COLOR_GOLD_DARK_MODE_ACCENT
        )
        views.setInt(
            R.id.widget_compact_pine_sprig,
            "setColorFilter",
            COLOR_FOREST_PINE
        )
        views.setViewVisibility(
            R.id.widget_compact_pine_sprig,
            if (!isDark && model.isFestiveEnabled) View.VISIBLE else View.GONE
        )

        views.setTextViewText(R.id.widget_compact_cookies_label, model.compactCookiesLabel)
        views.setTextColor(
            R.id.widget_compact_cookies_label,
            if (isDark) COLOR_CHARCOAL_SECONDARY_TEXT else COLOR_CREAM_SECONDARY_TEXT
        )

        views.setContentDescription(R.id.widget_compact_ring_image, model.ringContentDescription)
        views.setContentDescription(R.id.widget_compact_bunny, model.bunnyContentDescription)

        views.setOnClickPendingIntent(
            R.id.widget_compact_root,
            createLaunchPendingIntent(
                context = context,
                requestCode = REQ_CODE_COMPACT_HOME,
                destination = ReadToFeedWidgetContract.DESTINATION_HOME,
                action = ReadToFeedWidgetContract.ACTION_OPEN_HOME
            )
        )

        return views
    }

    @VisibleForTesting
    fun createLaunchPendingIntent(
        context: Context,
        requestCode: Int,
        destination: String,
        action: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            this.action = action
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReadToFeedWidgetContract.EXTRA_WIDGET_DESTINATION, destination)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
