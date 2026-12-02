package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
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
class OnboardingRobolectricTest {

    private val freshLaunchRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                runBlocking {
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.SYSTEM)
                    dataStore.saveReducedMotion(false)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.setOnboardingCompleted(false)
                }
                base.evaluate()
            }
        }
    }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(freshLaunchRule).around(composeRule)

    @After
    fun cleanup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        runBlocking {
            dataStore.saveApiKey("")
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            dataStore.setOnboardingCompleted(true)
        }
    }

    @Test
    fun freshLaunchRunsWelcomeLanguageApiKeyAndNavigatesToArticleGeneration() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)

        // Step 1: Welcome Screen (without flashing Home)
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("onboarding_welcome_title").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(composeRule.onAllNodesWithTag("home_title").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("onboarding_welcome_rabbit").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_start_btn").assertIsDisplayed().performClick()

        // Step 2: Language Selection Screen -> switch to Russian and verify live UI localization
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("onboarding_language_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("onboarding_language_ru").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onNodeWithTag("onboarding_language_title")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("") == "Выберите язык"
        }
        composeRule.onNodeWithTag("onboarding_language_continue_btn").performClick()

        // Step 3: API Key Screen with 4-step plain-language instructions
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("onboarding_api_key_instructions").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("onboarding_api_key_title").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_api_key_step_1").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_api_key_step_2").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_api_key_step_3").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_api_key_step_4").assertIsDisplayed()

        // Whitespace-only input shows inline hint instead of saving blank key
        composeRule.onNodeWithTag("onboarding_api_key_input").performScrollTo().performTextInput("   ")
        composeRule.onNodeWithTag("onboarding_api_key_save_btn").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("onboarding_api_key_empty_hint").fetchSemanticsNodes().isNotEmpty()
        }

        // Clear field and toggle visibility, then enter key with surrounding spaces and save
        composeRule.onNodeWithTag("onboarding_api_key_clear_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("onboarding_api_key_visibility_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("onboarding_api_key_input").performScrollTo().performTextInput("  onboarding-test-key  ")
        composeRule.onNodeWithTag("onboarding_api_key_save_btn").performScrollTo().performClick()

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("create_screen_title").fetchSemanticsNodes().isNotEmpty()
        }

        runBlocking {
            assertEquals("onboarding-test-key", dataStore.apiKeyFlow.first())
            assertEquals(AppLanguage.RUSSIAN, dataStore.languageFlow.first())
            assertTrue(dataStore.onboardingCompletedFlow.first())
        }

        // Pressing Back from Step 4 lands on Home (not completed onboarding)
        composeRule.onNodeWithTag("create_back_button").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_title").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun onboardingCanBeSkippedInApiKeyStepAndStillOpensArticleGeneration() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("onboarding_start_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("onboarding_start_btn").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("onboarding_language_continue_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("onboarding_language_continue_btn").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("onboarding_api_key_skip_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("onboarding_api_key_skip_btn").performScrollTo().performClick()

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("create_screen_title").fetchSemanticsNodes().isNotEmpty()
        }

        runBlocking {
            assertEquals("", dataStore.apiKeyFlow.first())
            assertTrue(dataStore.onboardingCompletedFlow.first())
        }
    }
}
