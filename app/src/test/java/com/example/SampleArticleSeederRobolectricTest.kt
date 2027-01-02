package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.data.remote.fallback.TopikSeedData
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SampleArticleSeederRobolectricTest {

    private val freshSeedRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                val db = TopikDataLocator.provideDatabase(context)
                runBlocking(Dispatchers.IO) {
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.SYSTEM)
                    dataStore.saveReducedMotion(false)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.updateReminderPreferences { it.copy(enabled = false, ignoredCount = 0, isPausedDueToInactivity = false, lastReadingActivityAt = 0L) }
                    dataStore.setOnboardingCompleted(true)
                    dataStore.setSampleSeeded(false)
                    dataStore.setHasSeenLeaderboardPrompt(true)
                    db.clearAllTables()
                }
                base.evaluate()
            }
        }
    }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(freshSeedRule).around(composeRule)

    @After
    fun cleanup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        runBlocking {
            db.readingDao().deleteReadingById(TopikSeedData.SAMPLE_READING_ID)
            dataStore.updateReminderPreferences { it.copy(lastReadingActivityAt = 0L) }
            dataStore.setSampleSeeded(true)
        }
    }

    @Test
    fun sampleArticleSeedsOnceShowsBadgeHighlightsTodayCountsStreakAndNeverResurrectsAfterDelete() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val repository = TopikDataLocator.provideReadingRepository(context)
        val seeder = TopikDataLocator.provideSampleArticleSeeder(context)
        val todayEpochDay = LocalDayUtil.epochDayFromTimestamp(System.currentTimeMillis())

        // 1. Unopened Sample article shows honest Ready to start status, 0 days streak, and no premature active dot
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag(
                    "home_sample_badge_${TopikSeedData.SAMPLE_READING_ID}",
                    useUnmergedTree = true
                ).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Read To Feed").assertIsDisplayed()
        composeRule.onNodeWithText("0 days").assertIsDisplayed()
        composeRule.onNodeWithText("Ready to start").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("calendar_day_active_$todayEpochDay", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("천천히 읽기와 깊은 사고의 힘").assertIsDisplayed()

        // 2. Filtering calendar to today still displays Sample article
        composeRule.onNodeWithTag("calendar_day_$todayEpochDay").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_clear_date_filter_btn").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
        }

        // 3. Opening Sample article & tapping one option alone does NOT earn a qualified dot (requires 5 min / 300s active reading)
        composeRule.onNodeWithTag("hero_reading_card").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("reader_passage_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("reader_sample_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("quiz_sheet_handle").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            Thread.sleep(10L)
            composeRule.onAllNodesWithTag("quiz_option_1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quiz_option_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_back_button").performClick()
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("calendar_day_active_$todayEpochDay", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithText("0 days", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Ready to start", useUnmergedTree = true).assertIsDisplayed()

        // Reaching 5 minutes (300s) of active reading activates today's calendar dot and 1-day streak
        runBlocking {
            repository.addStudySeconds(300L)
        }
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("calendar_day_active_$todayEpochDay", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("1 day", useUnmergedTree = true).assertIsDisplayed()

        // 4. Subsequent seedIfNeeded() never duplicates & deleting sample never resurrects it
        runBlocking {
            assertTrue(dataStore.isSampleSeeded())
            assertFalse(seeder.seedIfNeeded())
            assertEquals(1, repository.getReadingCount())

            repository.deleteReading(TopikSeedData.SAMPLE_READING_ID)
            assertEquals(0, repository.getReadingCount())
            assertFalse(seeder.seedIfNeeded())
            assertEquals(0, repository.getReadingCount())
        }
    }
}
