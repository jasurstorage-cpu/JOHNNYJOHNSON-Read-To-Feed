package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
class LeaderboardPart3RobolectricTest {

    private val setupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                runBlocking(Dispatchers.IO) {
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.DARK)
                    dataStore.saveAppTheme(AppTheme.WARM_CHARCOAL)
                    dataStore.saveReducedMotion(false)
                    dataStore.saveWinterSnowEnabled(true)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.saveLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    dataStore.setOnboardingCompleted(true)
                    dataStore.setSampleSeeded(true)
                    dataStore.saveLeaderboardEnabled(true)
                    dataStore.setHasSeenLeaderboardPrompt(false)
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
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        runBlocking(Dispatchers.IO) {
            dataStore.saveLeaderboardEnabled(true)
            dataStore.setHasSeenLeaderboardPrompt(false)
            dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
            dataStore.saveThemeMode(ThemeMode.SYSTEM)
        }
    }

    @Test
    fun firstLaunchPromptDismissesNavigationToLeaderboardAndProfileWorksAndSettingsToggleHidesEntries() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)

        // 1. First-launch onboarding modal renders cleanly above Home when not seen yet
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("leaderboard_prompt_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("leaderboard_prompt_title").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_prompt_signin_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_prompt_not_now_btn").performScrollTo().assertIsDisplayed()

        // Tapping "Not now" persists hasSeenLeaderboardPrompt = true and dismisses modal
        composeRule.onNodeWithTag("leaderboard_prompt_not_now_btn").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("leaderboard_prompt_dialog").fetchSemanticsNodes().isEmpty()
        }
        val persistedSeen = runBlocking { dataStore.hasSeenLeaderboardPromptFlow.first() }
        assertTrue(persistedSeen)

        // 2. Home trophy button appears beside the rabbit ring and navigates to LeaderboardScreen
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_leaderboard_btn").assertIsDisplayed().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("leaderboard_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("leaderboard_title").assertIsDisplayed()

        // Snow overlay is suppressed on LeaderboardScreen even in Warm Charcoal + snow enabled
        assertTrue(
            composeRule.onAllNodesWithTag("winter_snow_canvas", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // 3. Tapping My Profile navigates to LeaderboardProfileScreen, and Back returns cleanly
        composeRule.onNodeWithTag("leaderboard_my_profile_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("profile_screen_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_screen_title").assertIsDisplayed()

        composeRule.onNodeWithTag("profile_back_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("leaderboard_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("leaderboard_back_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("home_rabbit_ring_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // 4. Bunny's Cookie Jar shows compact Leaderboard entry button and opens LeaderboardScreen
        composeRule.onNodeWithTag("home_rabbit_ring_button").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("cookie_jar_leaderboard_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cookie_jar_leaderboard_btn").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("leaderboard_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("leaderboard_back_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("cookie_jar_settings_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // 5. Open Settings from Cookie Jar, inspect Leaderboard & Account section, and toggle OFF
        composeRule.onNodeWithTag("cookie_jar_settings_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("settings_leaderboard_section").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_leaderboard_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_leaderboard_account_status")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Signed out", substring = true)
        composeRule.onNodeWithTag("settings_leaderboard_signin_btn").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("leaderboard_enabled_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Navigate back to Cookie Jar and Home — both Leaderboard buttons are now hidden
        composeRule.onNodeWithTag("settings_back_btn").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("cookie_jar_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("cookie_jar_leaderboard_btn").fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithTag("cookie_jar_back_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("home_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("home_leaderboard_btn").fetchSemanticsNodes().isEmpty()
        )
    }
}
