package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.Reading
import com.example.domain.model.ReadingSummary
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.TopikLevel
import com.example.domain.model.UserProgress
import com.example.domain.repository.ReadingRepository
import com.example.ui.home.HomeUiState
import com.example.ui.home.HomeViewModel
import com.example.ui.onboarding.OnboardingApiKeyScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedLinearProgressIndicator
import com.example.ui.theme.ReedSwitch
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.paletteForTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UiAndViewModelFixesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun reedComponentsEnforceMinimum48dpTouchTargetsAndDistinctProgressTrack() {
        val cream = paletteForTheme(AppTheme.CRISP_CREAM)
        assertNotEquals(cream.borderStrong, cream.progressTrack)

        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                Column {
                    ReedButton(
                        onClick = {},
                        modifier = Modifier.testTag("test_reed_button")
                    ) {
                        ReedText(
                            text = "Save",
                            style = ReedTheme.typography.labelLarge,
                            color = ReedTheme.colors.onAccentDark
                        )
                    }
                    ReedTextButton(
                        onClick = {},
                        modifier = Modifier.testTag("test_reed_text_button")
                    ) {
                        ReedText(
                            text = "Cancel",
                            style = ReedTheme.typography.labelLarge,
                            color = ReedTheme.colors.textPrimary
                        )
                    }
                    ReedSwitch(
                        checked = true,
                        onCheckedChange = {},
                        modifier = Modifier.testTag("test_reed_switch")
                    )
                    ReedLinearProgressIndicator(progress = { 0.5f })
                }
            }
        }

        composeRule.onNodeWithTag("test_reed_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("test_reed_text_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("test_reed_switch")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(52.dp)
    }

    @Test
    fun homeViewModelUsesInjectedVersionCodeAndClock() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        runBlocking(Dispatchers.IO) {
            dataStore.setOnboardingCompleted(true)
            dataStore.saveLastSeenVersionCode(50)
        }

        var currentClockMs = 1_735_689_600_000L // 2025-01-01T00:00:00Z
        var lastStatsRefreshNow: Long? = null

        val fakeRepo = object : ReadingRepository {
            override fun getAllReadings(): Flow<List<Reading>> = flowOf(emptyList())
            override fun getReadingSummaries(limit: Int): Flow<List<ReadingSummary>> = flowOf(emptyList())
            override fun getReadingSummariesByDayRange(startMillis: Long, endMillis: Long): Flow<List<ReadingSummary>> = flowOf(emptyList())
            override fun getReadingCountFlow(): Flow<Int> = flowOf(0)
            override suspend fun getReadingCount(): Int = 0
            override fun getSavedArticleSummaries(limit: Int): Flow<List<SavedArticleSummary>> = flowOf(emptyList())
            override fun getSavedArticleCountFlow(): Flow<Int> = flowOf(0)
            override fun getReadingsByLevel(level: TopikLevel): Flow<List<Reading>> = flowOf(emptyList())
            override fun getReadingWithQuestions(readingId: String): Flow<ReadingWithQuestions?> = flowOf(null)
            override suspend fun generateAndSaveReading(topic: String, level: TopikLevel): Result<ReadingWithQuestions> =
                Result.failure(IllegalStateException("Unused"))
            override suspend fun saveUserProgress(readingId: String, answers: Map<String, Int>, score: Int) {}
            override suspend fun updateQuestionExplanations(explanationsByQuestionId: Map<String, String>) {}
            override fun getUserProgress(readingId: String): Flow<UserProgress?> = flowOf(null)
            override fun getActivityTimestamps(): Flow<List<Long>> = flowOf(emptyList())
            override fun getQualifiedStudyDates(): Flow<List<String>> = flowOf(emptyList())
            override suspend fun refreshStaleStudyStats(timestampMillis: Long) {
                lastStatsRefreshNow = timestampMillis
            }
            override fun getStudyStats(): Flow<StudyStatsSnapshot> = flowOf(StudyStatsSnapshot())
            override fun getTotalStudySeconds(): Flow<Long> = flowOf(0L)
            override suspend fun addStudySeconds(deltaSeconds: Long, timestampMillis: Long, readingId: String?) {}
            override suspend fun completeArticleQuiz(
                readingId: String,
                sessionSeconds: Long,
                correctCount: Int,
                totalQuestions: Int,
                timestampMillis: Long
            ): QuizBonusEvent? = null
            override suspend fun deleteReading(readingId: String) {}
        }

        val vm = HomeViewModel(
            readingRepository = fakeRepo,
            settingsDataStore = dataStore,
            currentVersionCode = 99,
            clockMs = { currentClockMs }
        )

        var latestState: HomeUiState? = null
        val collectJob = kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).launch {
            vm.uiState.collect { latestState = it }
        }
        try {
            val deadline = System.currentTimeMillis() + 5_000L
            while (latestState !is HomeUiState.Success && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(20L, TimeUnit.MILLISECONDS)
            }
            val initialState = latestState as HomeUiState.Success
            assertEquals(1_735_689_600_000L, lastStatsRefreshNow)
            assertTrue(initialState.showWhatsNewDialog)

            val injectedTodayEpoch = com.example.ui.common.LocalDayUtil.epochDayFromTimestamp(currentClockMs)
            val todayDay = initialState.calendarDays.first { it.isToday }
            assertEquals(injectedTodayEpoch, todayDay.epochDay)

            vm.dismissWhatsNew()
            val dismissDeadline = System.currentTimeMillis() + 5_000L
            while ((latestState as? HomeUiState.Success)?.showWhatsNewDialog != false &&
                System.currentTimeMillis() < dismissDeadline
            ) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(20L, TimeUnit.MILLISECONDS)
            }
            val clearedState = latestState as HomeUiState.Success
            assertFalse(clearedState.showWhatsNewDialog)
            runBlocking(Dispatchers.IO) {
                assertEquals(99, dataStore.lastSeenVersionCodeFlow.first())
            }

            currentClockMs += 86_400_000L
            vm.refreshStaleStats()
            val expectedRefreshMs = 1_735_689_600_000L + 86_400_000L
            val refreshDeadline = System.currentTimeMillis() + 5_000L
            while (lastStatsRefreshNow != expectedRefreshMs && System.currentTimeMillis() < refreshDeadline) {
                Thread.sleep(20L)
            }
            assertEquals(expectedRefreshMs, lastStatsRefreshNow)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun onboardingApiKeyScreenUnlocksButtonsIfNavigationDoesNotOccur() {
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                OnboardingApiKeyScreen(
                    initialApiKey = "",
                    onBackClick = {},
                    onSaveAndContinue = {},
                    onSkipClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_api_key_skip_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("onboarding_api_key_skip_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("onboarding_api_key_save_btn").assertIsNotEnabled()

        composeRule.mainClock.advanceTimeBy(3_100L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("onboarding_api_key_skip_btn").assertIsEnabled()
        composeRule.onNodeWithTag("onboarding_api_key_save_btn").assertIsEnabled()
    }

    @Test
    fun settingsApiKeySectionPreservesUnsavedUserEditsWhenSavedKeyReemits() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val backupManager = TopikDataLocator.provideBackupManager(context)
        val reminderScheduler = TopikDataLocator.provideReminderScheduler(context)
        runBlocking(Dispatchers.IO) {
            dataStore.saveApiKey("initial-key")
        }
        val settingsViewModel = SettingsViewModel(
            dataStore = dataStore,
            backupManager = backupManager,
            reminderScheduler = reminderScheduler
        )

        composeRule.setContent {
            MyApplicationTheme(
                appTheme = AppTheme.CRISP_CREAM,
                reducedMotion = true,
                appLanguage = AppLanguage.ENGLISH
            ) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onBackClick = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Show API key").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onNodeWithTag("settings_api_key_input")
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
                .text == "initial-key"
        }

        composeRule.onNodeWithTag("settings_api_key_input").performScrollTo().performTextInput("-draft")
        composeRule.waitForIdle()

        // Simulate background DataStore emission changing savedKey while user is editing
        runBlocking(Dispatchers.IO) {
            dataStore.saveApiKey("background-emit")
        }
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            runBlocking(Dispatchers.IO) { dataStore.apiKeyFlow.first() == "background-emit" }
        }
        composeRule.waitForIdle()

        val editableText = composeRule.onNodeWithTag("settings_api_key_input")
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
        assertTrue("Expected draft edit to be preserved, got: $editableText", editableText.contains("-draft"))

        runBlocking(Dispatchers.IO) {
            dataStore.saveApiKey("")
        }
    }
}
