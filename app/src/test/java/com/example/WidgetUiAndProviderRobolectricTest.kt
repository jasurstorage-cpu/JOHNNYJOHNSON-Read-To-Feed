package com.example

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.entity.StudyStatsEntity
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.WeeklyCookieTarget
import com.example.ui.theme.AppTheme
import com.example.widget.ReadToFeedCompactWidgetProvider
import com.example.widget.ReadToFeedWideWidgetProvider
import com.example.widget.ReadToFeedWidgetContract
import com.example.widget.ReadToFeedWidgetStateBuilder
import com.example.widget.ReadToFeedWidgetUpdater
import com.example.widget.WidgetRingBitmapRenderer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetUiAndProviderRobolectricTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var appContext: Application

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        val dataStore = TopikDataLocator.provideSettingsDataStore(appContext)
        val db = TopikDataLocator.provideDatabase(appContext)
        runBlocking {
            dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            dataStore.saveWeeklyCookieTarget(WeeklyCookieTarget.STANDARD)
            dataStore.setOnboardingCompleted(true)
            dataStore.setSampleSeeded(true)
            dataStore.setHasSeenLeaderboardPrompt(true)
            db.studyStatsDao().deleteAllStats()
        }
    }

    @After
    fun tearDown() {
        val dataStore = TopikDataLocator.provideSettingsDataStore(appContext)
        val db = TopikDataLocator.provideDatabase(appContext)
        runBlocking {
            dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            dataStore.saveWeeklyCookieTarget(WeeklyCookieTarget.STANDARD)
            dataStore.setOnboardingCompleted(true)
            dataStore.setSampleSeeded(true)
            db.studyStatsDao().deleteAllStats()
        }
    }

    @Test
    fun widgetModel_respects04amStudyDayBoundaryAndLocalizations() {
        val tz = TimeZone.getTimeZone("Asia/Seoul")
        // 2026-06-15 03:30 Asia/Seoul -> study day is 2026-06-14
        val beforeBoundaryMillis = calendarMillis(tz, 2026, Calendar.JUNE, 15, 3, 30)
        // 2026-06-15 04:05 Asia/Seoul -> study day becomes 2026-06-15
        val afterBoundaryMillis = calendarMillis(tz, 2026, Calendar.JUNE, 15, 4, 5)

        val snapshot = StudyStatsSnapshot(
            totalCookies = 140,
            weeklyCookies = 91,
            currentStreakDays = 12,
            lastQualifiedStreakDate = "2026-06-14",
            lastResetWeekId = "2026-W25",
            maxObservedEpochMillis = beforeBoundaryMillis
        )

        val doneModelEn = ReadToFeedWidgetStateBuilder.buildModel(
            context = appContext,
            snapshot = snapshot,
            theme = AppTheme.WARM_CHARCOAL,
            language = AppLanguage.ENGLISH,
            weeklyTarget = WeeklyCookieTarget.STANDARD.cookies,
            isFestiveEnabled = true,
            nowMillis = beforeBoundaryMillis,
            timeZone = tz
        )
        assertTrue(doneModelEn.todayDone)
        assertEquals(140, doneModelEn.totalCookies)
        assertEquals("12 days", doneModelEn.streakDaysLabel)
        assertEquals("Stage 3 · Today: done", doneModelEn.stageSubtitle)
        assertEquals("91 / 150 cookies", doneModelEn.wideCookiesLabel)
        assertEquals("91/150", doneModelEn.compactCookiesLabel)
        assertEquals(60, doneModelEn.weeklyProgressPercent)
        assertEquals("Read", doneModelEn.readButtonLabel)
        assertEquals("READ TO FEED · 독서", doneModelEn.ticketBrandHeaderLabel)
        assertEquals("읽\n기", doneModelEn.ticketSealText)
        assertEquals("STAGE 3", doneModelEn.ticketStageLabel)
        assertEquals("Read →", doneModelEn.ticketReadCtaLabel)
        assertEquals("STG 03 // 140", doneModelEn.ticketIndexLabel)

        val readyModelRu = ReadToFeedWidgetStateBuilder.buildModel(
            context = appContext,
            snapshot = snapshot,
            theme = AppTheme.CRISP_CREAM,
            language = AppLanguage.RUSSIAN,
            weeklyTarget = WeeklyCookieTarget.STANDARD.cookies,
            isFestiveEnabled = true,
            nowMillis = afterBoundaryMillis,
            timeZone = tz
        )
        assertFalse(readyModelRu.todayDone)
        assertEquals("12 дней", readyModelRu.streakDaysLabel)
        assertEquals("Этап 3 · Готово к чтению", readyModelRu.stageSubtitle)
        assertEquals("91 / 150 печенек", readyModelRu.wideCookiesLabel)
        assertEquals("91/150", readyModelRu.compactCookiesLabel)
        assertEquals("Читать", readyModelRu.readButtonLabel)
        assertEquals("ЭТАП 3", readyModelRu.ticketStageLabel)
        assertEquals("Читать →", readyModelRu.ticketReadCtaLabel)
        assertEquals("STG 03 // 140", readyModelRu.ticketIndexLabel)
    }

    @Test
    fun wideRemoteViews_bindsVintageTicketLayoutAndPendingIntents() {
        val snapshot = StudyStatsSnapshot(
            totalCookies = 140,
            weeklyCookies = 91,
            currentStreakDays = 12,
            lastQualifiedStreakDate = "2026-06-15",
            lastResetWeekId = "2026-W25"
        )
        val tz = TimeZone.getTimeZone("UTC")
        val nowMillis = calendarMillis(tz, 2026, Calendar.JUNE, 15, 12, 0)

        // 1. Warm Charcoal app theme -> fixed two-tone Vintage Library Ticket (EN)
        val darkModel = ReadToFeedWidgetStateBuilder.buildModel(
            context = appContext,
            snapshot = snapshot,
            theme = AppTheme.WARM_CHARCOAL,
            language = AppLanguage.ENGLISH,
            weeklyTarget = 150,
            isFestiveEnabled = true,
            nowMillis = nowMillis,
            timeZone = tz
        )
        val darkView = ReadToFeedWidgetUpdater.buildWideRemoteViews(appContext, darkModel)
            .apply(appContext, FrameLayout(appContext))
        assertEquals(
            "READ TO FEED · 독서",
            darkView.findViewById<TextView>(R.id.widget_wide_header).text.toString()
        )
        assertEquals(
            "STAGE 3",
            darkView.findViewById<TextView>(R.id.widget_wide_stage_badge).text.toString()
        )
        assertEquals(
            "읽\n기",
            darkView.findViewById<TextView>(R.id.widget_wide_seal).text.toString()
        )
        assertEquals(
            View.VISIBLE,
            darkView.findViewById<ImageView>(R.id.widget_wide_seam).visibility
        )
        assertEquals(
            "12 days",
            darkView.findViewById<TextView>(R.id.widget_wide_streak).text.toString()
        )
        assertEquals(
            255,
            darkView.findViewById<ImageView>(R.id.widget_wide_flame).imageAlpha
        )
        assertEquals(
            "Read →",
            darkView.findViewById<TextView>(R.id.widget_wide_read_button).text.toString()
        )
        assertEquals(
            "91 / 150 cookies",
            darkView.findViewById<TextView>(R.id.widget_wide_progress_label).text.toString()
        )
        assertEquals(
            "STG 03 // 140",
            darkView.findViewById<TextView>(R.id.widget_wide_ticket_index).text.toString()
        )
        assertEquals(
            60,
            darkView.findViewById<ProgressBar>(R.id.widget_wide_progress).progress
        )

        // 2. Crisp Cream app theme + Russian + 0-day streak dims flame alpha cleanly
        val zeroStreakModelRu = ReadToFeedWidgetStateBuilder.buildModel(
            context = appContext,
            snapshot = snapshot.copy(currentStreakDays = 0),
            theme = AppTheme.CRISP_CREAM,
            language = AppLanguage.RUSSIAN,
            weeklyTarget = 150,
            isFestiveEnabled = false,
            nowMillis = nowMillis,
            timeZone = tz
        )
        val lightRuView = ReadToFeedWidgetUpdater.buildWideRemoteViews(appContext, zeroStreakModelRu)
            .apply(appContext, FrameLayout(appContext))
        assertEquals(
            "ЭТАП 3",
            lightRuView.findViewById<TextView>(R.id.widget_wide_stage_badge).text.toString()
        )
        assertEquals(
            "0 дней",
            lightRuView.findViewById<TextView>(R.id.widget_wide_streak).text.toString()
        )
        assertEquals(
            89,
            lightRuView.findViewById<ImageView>(R.id.widget_wide_flame).imageAlpha
        )
        assertEquals(
            "Читать →",
            lightRuView.findViewById<TextView>(R.id.widget_wide_read_button).text.toString()
        )
        assertEquals(
            "91 / 150 печенек",
            lightRuView.findViewById<TextView>(R.id.widget_wide_progress_label).text.toString()
        )

        // 3. Verify PendingIntents carry distinct destinations
        val createPi = ReadToFeedWidgetUpdater.createLaunchPendingIntent(
            context = appContext,
            requestCode = 4102,
            destination = ReadToFeedWidgetContract.DESTINATION_CREATE_READING,
            action = ReadToFeedWidgetContract.ACTION_OPEN_CREATE_READING
        )
        val homePi = ReadToFeedWidgetUpdater.createLaunchPendingIntent(
            context = appContext,
            requestCode = 4101,
            destination = ReadToFeedWidgetContract.DESTINATION_HOME,
            action = ReadToFeedWidgetContract.ACTION_OPEN_HOME
        )
        assertEquals(
            ReadToFeedWidgetContract.DESTINATION_CREATE_READING,
            ReadToFeedWidgetContract.destinationFromIntent(Shadows.shadowOf(createPi).savedIntent)
        )
        assertEquals(
            ReadToFeedWidgetContract.DESTINATION_HOME,
            ReadToFeedWidgetContract.destinationFromIntent(Shadows.shadowOf(homePi).savedIntent)
        )
    }

    @Test
    fun compactRemoteViews_andRingBitmapRenderer_workForBothThemesAndFestiveStates() {
        val snapshot = StudyStatsSnapshot(
            totalCookies = 140,
            weeklyCookies = 91,
            currentStreakDays = 12,
            lastQualifiedStreakDate = "2026-06-15",
            lastResetWeekId = "2026-W25"
        )
        val tz = TimeZone.getTimeZone("UTC")
        val nowMillis = calendarMillis(tz, 2026, Calendar.JUNE, 15, 12, 0)

        val darkFirst = WidgetRingBitmapRenderer.getOrCreateRingBitmap(
            theme = AppTheme.WARM_CHARCOAL,
            progressFraction = 0.60f,
            isFestiveEnabled = true
        )
        val darkSecond = WidgetRingBitmapRenderer.getOrCreateRingBitmap(
            theme = AppTheme.WARM_CHARCOAL,
            progressFraction = 0.60f,
            isFestiveEnabled = true
        )
        assertSame(darkFirst, darkSecond)
        assertEquals(WidgetRingBitmapRenderer.RING_BITMAP_SIZE_PX, darkFirst.width)
        assertEquals(WidgetRingBitmapRenderer.RING_BITMAP_SIZE_PX, darkFirst.height)

        // Dark + festive
        val darkModel = ReadToFeedWidgetStateBuilder.buildModel(
            context = appContext,
            snapshot = snapshot,
            theme = AppTheme.WARM_CHARCOAL,
            language = AppLanguage.ENGLISH,
            weeklyTarget = 150,
            isFestiveEnabled = true,
            nowMillis = nowMillis,
            timeZone = tz
        )
        val darkView = ReadToFeedWidgetUpdater.buildCompactRemoteViews(appContext, darkModel)
            .apply(appContext, FrameLayout(appContext))
        assertEquals(
            "12",
            darkView.findViewById<TextView>(R.id.widget_compact_streak_number).text.toString()
        )
        assertEquals(
            "91/150",
            darkView.findViewById<TextView>(R.id.widget_compact_cookies_label).text.toString()
        )
        assertEquals(
            View.VISIBLE,
            darkView.findViewById<ImageView>(R.id.widget_compact_header_star).visibility
        )
        assertEquals(
            View.GONE,
            darkView.findViewById<ImageView>(R.id.widget_compact_pine_sprig).visibility
        )
        val ringDrawable = darkView.findViewById<ImageView>(R.id.widget_compact_ring_image).drawable
        assertTrue(ringDrawable is BitmapDrawable && ringDrawable.bitmap != null)

        // Light + festive
        val lightModel = darkModel.copy(theme = AppTheme.CRISP_CREAM)
        val lightView = ReadToFeedWidgetUpdater.buildCompactRemoteViews(appContext, lightModel)
            .apply(appContext, FrameLayout(appContext))
        assertEquals(
            View.GONE,
            lightView.findViewById<ImageView>(R.id.widget_compact_header_star).visibility
        )
        assertEquals(
            View.VISIBLE,
            lightView.findViewById<ImageView>(R.id.widget_compact_pine_sprig).visibility
        )

        // Plain (festive off)
        val plainLightView = ReadToFeedWidgetUpdater.buildCompactRemoteViews(
            appContext,
            lightModel.copy(isFestiveEnabled = false)
        ).apply(appContext, FrameLayout(appContext))
        assertEquals(
            View.GONE,
            plainLightView.findViewById<ImageView>(R.id.widget_compact_pine_sprig).visibility
        )
    }

    @Test
    fun appWidgetProviders_areRegisteredAndBindToBoundWidgetIds() = runBlocking {
        val db = TopikDataLocator.provideDatabase(appContext)
        val nowMillis = System.currentTimeMillis()
        db.studyStatsDao().upsert(
            StudyStatsEntity(
                id = StudyStatsEntity.SINGLETON_ID,
                totalCookies = 120,
                weeklyCookies = 45,
                currentStreakDays = 4,
                lastResetWeekId = com.example.ui.common.LocalDayUtil.studyIsoWeekId(nowMillis),
                maxObservedEpochMillis = nowMillis
            )
        )

        val manager = AppWidgetManager.getInstance(appContext)
        val shadowManager = Shadows.shadowOf(manager)
        val wideId = shadowManager.createWidget(ReadToFeedWideWidgetProvider::class.java, R.layout.widget_read_to_feed_wide)
        val compactId = shadowManager.createWidget(ReadToFeedCompactWidgetProvider::class.java, R.layout.widget_read_to_feed_compact)

        ReadToFeedWidgetUpdater.refreshAllNow(appContext)

        val wideBoundView = shadowManager.getViewFor(wideId)
        val compactBoundView = shadowManager.getViewFor(compactId)
        assertNotNull(wideBoundView)
        assertNotNull(compactBoundView)
        assertEquals(
            "45 / 150 cookies",
            wideBoundView.findViewById<TextView>(R.id.widget_wide_progress_label).text.toString()
        )
        assertEquals(
            "45/150",
            compactBoundView.findViewById<TextView>(R.id.widget_compact_cookies_label).text.toString()
        )

        // Verify manifest receivers are resolvable by PackageManager
        val wideInfo = appContext.packageManager.getReceiverInfo(
            ComponentName(appContext, ReadToFeedWideWidgetProvider::class.java),
            0
        )
        val compactInfo = appContext.packageManager.getReceiverInfo(
            ComponentName(appContext, ReadToFeedCompactWidgetProvider::class.java),
            0
        )
        assertNotNull(wideInfo)
        assertNotNull(compactInfo)
    }

    @Test
    fun mainActivity_widgetReadIntentOpensCreateReadingWhenOnboarded_andRespectsOnboardingGate() {
        val dataStore = TopikDataLocator.provideSettingsDataStore(appContext)

        // 1. Onboarded user tapping Read button -> lands on Create Reading screen (with Back returning to Home)
        runBlocking { dataStore.setOnboardingCompleted(true) }
        val createIntent = Intent(appContext, MainActivity::class.java).apply {
            action = ReadToFeedWidgetContract.ACTION_OPEN_CREATE_READING
            putExtra(
                ReadToFeedWidgetContract.EXTRA_WIDGET_DESTINATION,
                ReadToFeedWidgetContract.DESTINATION_CREATE_READING
            )
        }
        ActivityScenario.launch<MainActivity>(createIntent).use {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("create_screen_title").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("create_screen_title").assertIsDisplayed()
            composeRule.onNodeWithTag("create_back_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_rabbit_ring_button").assertIsDisplayed()
        }

        // 2. Warm singleTop onNewIntent: HOME pops Create Reading back to Home, then CREATE_READING re-opens Create Reading
        val homeIntent = Intent(appContext, MainActivity::class.java).apply {
            action = ReadToFeedWidgetContract.ACTION_OPEN_HOME
            putExtra(
                ReadToFeedWidgetContract.EXTRA_WIDGET_DESTINATION,
                ReadToFeedWidgetContract.DESTINATION_HOME
            )
        }
        runBlocking { dataStore.setOnboardingCompleted(true) }
        ActivityScenario.launch<MainActivity>(homeIntent).use { scenario ->
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("home_rabbit_ring_button").fetchSemanticsNodes().isNotEmpty()
            }
            val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            scenario.onActivity { activity ->
                instrumentation.callActivityOnNewIntent(activity, createIntent)
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("create_screen_title").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("create_screen_title").assertIsDisplayed()

            scenario.onActivity { activity ->
                instrumentation.callActivityOnNewIntent(activity, homeIntent)
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("home_rabbit_ring_button").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("home_rabbit_ring_button").assertIsDisplayed()
        }

        // 3. Non-onboarded user tapping Read button -> stays gated on OnboardingWelcomeScreen
        runBlocking { dataStore.setOnboardingCompleted(false) }
        ActivityScenario.launch<MainActivity>(createIntent).use {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("onboarding_welcome_title").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("onboarding_welcome_title").assertIsDisplayed()
            assertTrue(
                composeRule.onAllNodesWithTag("create_screen_title").fetchSemanticsNodes().isEmpty()
            )
        }
    }

    private fun calendarMillis(
        timeZone: TimeZone,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
