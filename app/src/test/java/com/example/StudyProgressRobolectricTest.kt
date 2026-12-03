package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class StudyProgressRobolectricTest {

    private val setupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                val db = TopikDataLocator.provideDatabase(context)
                runBlocking(Dispatchers.IO) {
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.LIGHT)
                    dataStore.saveReducedMotion(false)
                    dataStore.saveWinterSnowEnabled(false)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.updateReminderPreferences {
                        it.copy(enabled = false, ignoredCount = 0, isPausedDueToInactivity = false, lastReadingActivityAt = 0L)
                    }
                    dataStore.setOnboardingCompleted(true)
                    dataStore.setSampleSeeded(false)
                    db.clearAllTables()
                    TopikDataLocator.provideSampleArticleSeeder(context).seedIfNeeded()
                }
                base.evaluate()
            }
        }
    }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(setupRule).around(composeRule)

    @After
    fun cleanup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            dataStore.saveThemeMode(ThemeMode.SYSTEM)
            dataStore.saveReducedMotion(false)
            dataStore.saveWinterSnowEnabled(true)
        }
    }

    @Test
    fun progressBarSitsBelowRabbitHeaderPersistsInRoomAndAnimatesOnReturn() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val repository = TopikDataLocator.provideReadingRepository(context)

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_study_progress_bar").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify placement: strictly below rabbit logo / top bar and above streak calendar
        val headerBounds = composeRule.onNodeWithTag("home_settings_button").getBoundsInRoot()
        val progressBounds = composeRule.onNodeWithTag("home_study_progress_bar").getBoundsInRoot()
        val calendarBounds = composeRule.onNodeWithTag("streak_calendar_row").getBoundsInRoot()
        assertTrue(progressBounds.top >= headerBounds.bottom)
        assertTrue(progressBounds.bottom <= calendarBounds.top)

        composeRule.onNodeWithTag("home_study_stage_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Stage 1 · Kit")
        composeRule.onNodeWithTag("home_study_progress_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("0m / 2h")

        val initialFillBounds = composeRule.onNodeWithTag("home_study_progress_fill", useUnmergedTree = true)
            .getBoundsInRoot()
        val initialFillWidth = initialFillBounds.right - initialFillBounds.left
        assertEquals(0f, initialFillWidth.value, 0.5f)

        // Visiting Settings does NOT count study time
        composeRule.onNodeWithTag("home_settings_button").performClick()
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2_000L, TimeUnit.MILLISECONDS)
        composeRule.onNodeWithTag("settings_back_btn").performClick()
        composeRule.waitForIdle()
        runBlocking {
            assertEquals(0L, repository.getTotalStudySeconds().first())
        }

        // Open sample article -> study progress accumulates in Room -> return to Home and animate
        composeRule.onNodeWithTag("hero_reading_card").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("reader_passage_card").fetchSemanticsNodes().isNotEmpty()
        }

        // Simulate accumulated 1h 30m study milestone progress persisted to Room
        runBlocking(Dispatchers.IO) {
            repository.addStudySeconds(5_400L)
            assertEquals(5_400L, repository.getTotalStudySeconds().first())
        }

        // Return to Home -> 120ms wait + 900ms smooth animation
        composeRule.onNodeWithTag("reader_back_button").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_study_progress_label", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_study_progress_label", useUnmergedTree = true)
            .assertTextEquals("1h 30m / 2h")

        // Advance frame clock past 120ms delay + 900ms tween animation
        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()

        val barWidth = progressBounds.right - progressBounds.left
        val updatedFillBounds = composeRule.onNodeWithTag("home_study_progress_fill", useUnmergedTree = true)
            .getBoundsInRoot()
        val updatedFillWidth = updatedFillBounds.right - updatedFillBounds.left
        assertTrue(
            "Expected fill width ($updatedFillWidth) to approach 75% of $barWidth",
            updatedFillWidth > barWidth * 0.65f
        )

        // Switching to Russian updates label formatting cleanly
        composeRule.onNodeWithTag("home_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("language_option_ru").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("settings_screen_title")
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(androidx.compose.ui.semantics.SemanticsProperties.Text)
                ?.joinToString("") == "Настройки"
        }
        composeRule.onNodeWithTag("settings_back_btn").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_study_progress_label", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(androidx.compose.ui.semantics.SemanticsProperties.Text)
                ?.joinToString("") == "1 ч 30 мин / 2 ч"
        }
    }
}
