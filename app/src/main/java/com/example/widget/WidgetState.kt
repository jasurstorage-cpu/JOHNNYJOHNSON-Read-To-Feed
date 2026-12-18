package com.example.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.annotation.VisibleForTesting
import com.example.R
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.WeeklyCookieTarget
import com.example.ui.common.LocalDayUtil
import com.example.ui.theme.AppTheme
import com.example.ui.theme.paletteForTheme
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.TimeZone

object ReadToFeedWidgetContract {
    const val EXTRA_WIDGET_DESTINATION = "com.example.widget.EXTRA_WIDGET_DESTINATION"
    const val DESTINATION_HOME = "home"
    const val DESTINATION_CREATE_READING = "create_reading"
    const val ACTION_OPEN_HOME = "com.example.widget.ACTION_OPEN_HOME"
    const val ACTION_OPEN_CREATE_READING = "com.example.widget.ACTION_OPEN_CREATE_READING"

    fun destinationFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        val explicit = intent.getStringExtra(EXTRA_WIDGET_DESTINATION)
        if (explicit == DESTINATION_HOME || explicit == DESTINATION_CREATE_READING) {
            return explicit
        }
        return when (intent.action) {
            ACTION_OPEN_CREATE_READING -> DESTINATION_CREATE_READING
            ACTION_OPEN_HOME -> DESTINATION_HOME
            else -> null
        }
    }
}

data class ReadToFeedWidgetUiModel(
    val theme: AppTheme,
    val language: AppLanguage,
    val isFestiveEnabled: Boolean,
    val streakDays: Int,
    val totalCookies: Int,
    val weeklyCookies: Int,
    val weeklyTarget: Int,
    val weeklyProgressFraction: Float,
    val weeklyProgressPercent: Int,
    val bunnyStageNumber: Int,
    val todayDone: Boolean,
    val streakDaysLabel: String,
    val stageSubtitle: String,
    val wideCookiesLabel: String,
    val compactCookiesLabel: String,
    val compactStreakNumberLabel: String,
    val readButtonLabel: String,
    val brandHeaderLabel: String,
    val brandLatinLabel: String,
    val brandKoreanLabel: String,
    val ticketBrandHeaderLabel: String,
    val ticketSealText: String,
    val ticketStageLabel: String,
    val ticketReadCtaLabel: String,
    val ticketIndexLabel: String,
    val bunnyContentDescription: String,
    val ringContentDescription: String,
    val readButtonContentDescription: String
)

object ReadToFeedWidgetStateBuilder {

    suspend fun loadFromApp(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ReadToFeedWidgetUiModel {
        val appContext = context.applicationContext
        val dataStore = TopikDataLocator.provideSettingsDataStore(appContext)
        val db = TopikDataLocator.provideDatabase(appContext)

        val snapshot = runCatching {
            db.studyStatsDao().getStats()?.toDomain() ?: StudyStatsSnapshot()
        }.getOrDefault(StudyStatsSnapshot())

        val theme = runCatching { dataStore.appThemeFlow.first() }
            .getOrDefault(AppTheme.CRISP_CREAM)
        val language = runCatching { dataStore.languageFlow.first() }
            .getOrDefault(AppLanguage.ENGLISH)
        val weeklyTarget = runCatching { dataStore.weeklyCookieTargetFlow.first() }
            .getOrDefault(WeeklyCookieTarget.STANDARD)

        return buildModel(
            context = appContext,
            snapshot = snapshot,
            theme = theme,
            language = language,
            weeklyTarget = weeklyTarget.cookies,
            isFestiveEnabled = paletteForTheme(theme).isFestiveDecorEnabled,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
    }

    @VisibleForTesting
    fun buildModel(
        context: Context,
        snapshot: StudyStatsSnapshot,
        theme: AppTheme,
        language: AppLanguage,
        weeklyTarget: Int = StudyProgressCalculator.WEEKLY_COOKIE_TARGET,
        isFestiveEnabled: Boolean = paletteForTheme(theme).isFestiveDecorEnabled,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ReadToFeedWidgetUiModel {
        val summary = StudyProgressCalculator.calculate(
            snapshot = snapshot,
            nowMillis = nowMillis,
            timeZone = timeZone,
            weeklyTarget = weeklyTarget
        )

        val rolledBack = StudyProgressCalculator.isClockRolledBack(nowMillis, snapshot.maxObservedEpochMillis)
        val effectiveNow = if (rolledBack) snapshot.maxObservedEpochMillis else nowMillis
        val todayStudyDate = LocalDayUtil.studyDayDateString(effectiveNow, timeZone)
        val todayDone = snapshot.lastQualifiedStreakDate == todayStudyDate

        val localizedContext = createLocalizedContext(context, language)
        val res = localizedContext.resources

        val stageNumber = summary.stage.index + 1
        val streakDays = summary.currentStreakDays.coerceAtLeast(0)
        val totalCookies = summary.totalCookies.coerceAtLeast(0)
        val weeklyCookies = summary.weeklyCookies.coerceAtLeast(0)
        val safeTarget = summary.weeklyTarget.coerceAtLeast(1)
        val progressFraction = summary.weeklyProgress.coerceIn(0f, 1f)
        val progressPercent = (progressFraction * 100f).toInt().coerceIn(0, 100)

        val streakDaysLabel = res.getQuantityString(R.plurals.widget_streak_days, streakDays, streakDays)
        val stageSubtitle = if (todayDone) {
            res.getString(R.string.widget_stage_done, stageNumber)
        } else {
            res.getString(R.string.widget_stage_ready, stageNumber)
        }
        // Match plural form to the target denominator ("%1$d / %2$d cookies" / "91 / 150 печенек").
        val wideCookiesLabel = res.getQuantityString(
            R.plurals.widget_weekly_cookies_progress,
            safeTarget,
            weeklyCookies,
            safeTarget
        )
        val compactCookiesLabel = res.getString(
            R.string.widget_compact_cookies_ratio,
            weeklyCookies,
            safeTarget
        )

        return ReadToFeedWidgetUiModel(
            theme = theme,
            language = language,
            isFestiveEnabled = isFestiveEnabled && paletteForTheme(theme).isFestiveDecorEnabled,
            streakDays = streakDays,
            totalCookies = totalCookies,
            weeklyCookies = weeklyCookies,
            weeklyTarget = safeTarget,
            weeklyProgressFraction = progressFraction,
            weeklyProgressPercent = progressPercent,
            bunnyStageNumber = stageNumber,
            todayDone = todayDone,
            streakDaysLabel = streakDaysLabel,
            stageSubtitle = stageSubtitle,
            wideCookiesLabel = wideCookiesLabel,
            compactCookiesLabel = compactCookiesLabel,
            compactStreakNumberLabel = streakDays.toString(),
            readButtonLabel = res.getString(R.string.widget_read_cta),
            brandHeaderLabel = res.getString(R.string.widget_brand_header),
            brandLatinLabel = res.getString(R.string.widget_brand_latin),
            brandKoreanLabel = res.getString(R.string.widget_brand_korean),
            ticketBrandHeaderLabel = res.getString(R.string.widget_ticket_brand_header),
            ticketSealText = res.getString(R.string.widget_ticket_seal_text),
            ticketStageLabel = res.getString(R.string.widget_ticket_stage_label, stageNumber),
            ticketReadCtaLabel = res.getString(R.string.widget_ticket_read_cta),
            ticketIndexLabel = res.getString(R.string.widget_ticket_index, stageNumber, totalCookies),
            bunnyContentDescription = res.getString(R.string.widget_bunny_content_desc),
            ringContentDescription = res.getString(R.string.widget_ring_content_desc),
            readButtonContentDescription = res.getString(R.string.widget_read_button_desc)
        )
    }

    private fun createLocalizedContext(context: Context, language: AppLanguage): Context {
        val targetLocale = Locale.forLanguageTag(language.tag)
        val config = Configuration(context.resources.configuration).apply {
            setLocale(targetLocale)
        }
        return context.createConfigurationContext(config)
    }
}
