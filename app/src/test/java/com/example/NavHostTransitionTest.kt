package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class NavHostTransitionTest {

    private val setupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                val db = TopikDataLocator.provideDatabase(context)
                runBlocking(Dispatchers.IO) {
                    // Simulate a device with persisted `reduced_motion = true` in DataStore
                    dataStore.saveReducedMotion(true)
                    dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
                    dataStore.saveThemeMode(ThemeMode.LIGHT)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.setOnboardingCompleted(true)
                    dataStore.setSampleSeeded(false)
                    dataStore.saveLeaderboardEnabled(false)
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

    @Test
    fun homeToReaderAndBack_alwaysPlaysHorizontalSlideFrames_evenWhenReducedMotionPersisted() {
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodes(hasTestTag("hero_reading_card")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        val homeStartX = composeRule.onAllNodes(hasTestTag("home_title"))
            .fetchSemanticsNodes().single().positionInRoot.x

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("hero_reading_card").performClick()

        val pushHomeXs = mutableListOf<Float>()
        val pushReaderXs = mutableListOf<Float>()
        repeat(24) {
            composeRule.mainClock.advanceTimeBy(16L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodes(hasTestTag("home_title")).fetchSemanticsNodes().firstOrNull()?.let {
                pushHomeXs.add(it.positionInRoot.x)
            }
            composeRule.onAllNodes(hasTestTag("quiz_sheet_handle")).fetchSemanticsNodes().firstOrNull()?.let {
                pushReaderXs.add(it.positionInRoot.x)
            }
        }

        assertTrue(
            "Expected intermediate parallax X positions on HOME during push, got $pushHomeXs (start=$homeStartX)",
            pushHomeXs.any { it < homeStartX - 5f && it > homeStartX - 95f }
        )
        assertTrue(
            "Expected intermediate slide-in X positions on READER during push, got $pushReaderXs",
            pushReaderXs.any { it > 5f && it < 395f }
        )

        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false

        // Trigger back press (Reader back button / system back)
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        val popHomeXs = mutableListOf<Float>()
        val popReaderXs = mutableListOf<Float>()
        repeat(24) {
            composeRule.mainClock.advanceTimeBy(16L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodes(hasTestTag("home_title")).fetchSemanticsNodes().firstOrNull()?.let {
                popHomeXs.add(it.positionInRoot.x)
            }
            composeRule.onAllNodes(hasTestTag("quiz_sheet_handle")).fetchSemanticsNodes().firstOrNull()?.let {
                popReaderXs.add(it.positionInRoot.x)
            }
        }

        assertTrue(
            "Expected intermediate parallax return X positions on HOME during pop, got $popHomeXs",
            popHomeXs.any { it < homeStartX - 5f && it > homeStartX - 95f }
        )
        assertTrue(
            "Expected intermediate slide-out X positions on READER during pop, got $popReaderXs",
            popReaderXs.any { it > 5f && it < 395f }
        )
    }
}
