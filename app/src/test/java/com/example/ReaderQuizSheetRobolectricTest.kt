package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.data.remote.fallback.TopikSeedData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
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
class ReaderQuizSheetRobolectricTest {

    private val setupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                val db = TopikDataLocator.provideDatabase(context)
                runBlocking(Dispatchers.IO) {
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.SYSTEM)
                    dataStore.saveReducedMotion(true)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.updateReminderPreferences {
                        it.copy(enabled = false, ignoredCount = 0, isPausedDueToInactivity = false, lastReadingActivityAt = 0L)
                    }
                    dataStore.setOnboardingCompleted(true)
                    dataStore.setSampleSeeded(false)
                    dataStore.setHasSeenLeaderboardPrompt(true)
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
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    @Test
    fun quizSheetDisplaysSingleReactiveCounterAndPrevNextBelowCounterWith48dpTargets() {
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("hero_reading_card").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("quiz_sheet_handle").fetchSemanticsNodes().isNotEmpty()
        }

        // Single counter in collapsed state (no duplicate "Questions (0/10)")
        composeRule.onNodeWithTag("quiz_question_counter", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Question 1 of 10")
        assertTrue(
            composeRule.onAllNodesWithText("Questions (", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Expand sheet
        composeRule.onNodeWithTag("quiz_sheet_handle").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            Thread.sleep(10L)
            composeRule.onAllNodesWithTag("quiz_next_btn").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Prev and Next are below the counter and >= 48.dp touch targets
        val counterBounds = composeRule.onNodeWithTag("quiz_question_counter", useUnmergedTree = true)
            .getBoundsInRoot()
        val prevNode = composeRule.onNodeWithTag("quiz_prev_btn")
        val nextNode = composeRule.onNodeWithTag("quiz_next_btn")
        prevNode.assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        nextNode.assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        val prevBounds = prevNode.getBoundsInRoot()
        val nextBounds = nextNode.getBoundsInRoot()
        assertTrue(prevBounds.top >= counterBounds.bottom)
        assertTrue(nextBounds.top >= counterBounds.bottom)

        // Reactive counter updates on Next / Prev without duplication
        nextNode.performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            Thread.sleep(10L)
            composeRule.onAllNodesWithText("Question 2 of 10", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quiz_question_counter", useUnmergedTree = true)
            .assertTextEquals("Question 2 of 10")
        assertTrue(
            composeRule.onAllNodesWithText("Question 1 of 10", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        prevNode.performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            Thread.sleep(10L)
            composeRule.onAllNodesWithText("Question 1 of 10", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quiz_question_counter", useUnmergedTree = true)
            .assertTextEquals("Question 1 of 10")
    }
}
