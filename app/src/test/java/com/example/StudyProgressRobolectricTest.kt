package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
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
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
            dataStore.saveLanguage(AppLanguage.ENGLISH)
        }
    }

    @Test
    fun homeRingWeeklyGoalCookieJarStreakAndLocalizationWorkEndToEnd() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val repository = TopikDataLocator.provideReadingRepository(context)
        val db = TopikDataLocator.provideDatabase(context)

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("weekly_goal_card").fetchSemanticsNodes().isNotEmpty()
        }

        // Old horizontal stage bar under header is removed; top-right rabbit ring & Weekly Goal below calendar exist
        assertTrue(composeRule.onAllNodesWithTag("home_study_stage_label").fetchSemanticsNodes().isEmpty())
        val ringBounds = composeRule.onNodeWithTag("home_rabbit_ring_button").getBoundsInRoot()
        val calendarBounds = composeRule.onNodeWithTag("streak_calendar_row").getBoundsInRoot()
        val weeklyBounds = composeRule.onNodeWithTag("weekly_goal_card").getBoundsInRoot()
        assertTrue(calendarBounds.top >= ringBounds.bottom - 4.dpValue())
        assertTrue(weeklyBounds.top >= calendarBounds.bottom)

        composeRule.onNodeWithTag("weekly_goal_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("WEEKLY GOAL")
        composeRule.onNodeWithTag("home_study_progress_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("0 / 300 cookies")
        composeRule.onNodeWithTag("weekly_goal_percent", useUnmergedTree = true)
            .assertTextEquals("0%")
        composeRule.onNodeWithTag("home_mission_status", useUnmergedTree = true)
            .assertTextEquals("Ready to start")
        composeRule.onNodeWithTag("streak_days_badge", useUnmergedTree = true)
            .assertIsDisplayed()

        // Visiting Cookie Jar & Settings does NOT count study time
        composeRule.onNodeWithTag("home_rabbit_ring_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cookie_jar_title").assertIsDisplayed().assertTextEquals("Bunny's Cookie Jar")
        composeRule.onNodeWithTag("cookie_jar_stage_label").assertTextEquals("Stage 1 · Paper Kit")
        composeRule.onNodeWithTag("cookie_jar_stage_progress_label").assertTextEquals("0 / 120 cookies")
        composeRule.onNodeWithTag("stat_total_cookies").assertTextEquals("0")
        composeRule.onNodeWithTag("stat_study_time").assertTextEquals("0m")
        composeRule.onNodeWithTag("stat_articles_read").assertTextEquals("0")
        composeRule.onNodeWithTag("stat_best_streak").assertTextEquals("0 days")
        composeRule.onNodeWithTag("cookie_jar_stage_ladder").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cookie_jar_how_it_works").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 min active reading = 1 cookie (90s idle pause)").assertIsDisplayed()
        composeRule.onNodeWithText("9–10/10 quiz = ×1.5 · 5–8/10 = ×1.2 (once per article)").assertIsDisplayed()
        composeRule.onNodeWithText("5 min/day keeps your streak · Weekly goal resets Monday").assertIsDisplayed()

        composeRule.onNodeWithTag("cookie_jar_settings_btn").performClick()
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1_500L, TimeUnit.MILLISECONDS)
        composeRule.onNodeWithTag("settings_back_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cookie_jar_back_btn").performClick()
        composeRule.waitForIdle()

        runBlocking(Dispatchers.IO) {
            assertEquals(0L, repository.getTotalStudySeconds().first())
        }

        // Seed a reading with 10 questions to test active time, pendingSeconds carryover, 5-min streak, and one-time quiz bonus
        val readingId = "cookie-study-reading-1"
        val now = System.currentTimeMillis()
        runBlocking(Dispatchers.IO) {
            db.readingDao().insertReadings(
                listOf(
                    ReadingEntity(
                        id = readingId,
                        title = "독서와 집중",
                        topic = "집중력",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "매일 꾸준히 글을 읽으면 이해력이 자랍니다.",
                        createdAt = now
                    )
                )
            )
            db.questionDao().insertQuestions(
                (1..10).map { idx ->
                    QuestionEntity(
                        id = "$readingId-q$idx",
                        readingId = readingId,
                        type = TopikQuestionType.MAIN_IDEA.name,
                        text = "질문 $idx",
                        options = listOf("정답", "오답1", "오답2", "오답3"),
                        correctAnswer = 0,
                        explanation = "해설 $idx",
                        evidence = "이해력이 자랍니다."
                    )
                }
            )

            // Short session remainder (< 60s): 25s adds 0 cookies now, keeps 25s pending
            repository.addStudySeconds(25L, now)
            val afterShort = repository.getStudyStats().first()
            assertEquals(25L, afterShort.totalStudySeconds)
            assertEquals(25L, afterShort.pendingSeconds)
            assertEquals(0, afterShort.totalCookies)
            assertEquals(0, afterShort.currentStreakDays)

            // Add 300s -> combined pending = 325s -> 5 cookies earned, 25s carried over, >= 300s today qualifies 1-day streak
            repository.addStudySeconds(300L, now)
            val afterFiveMin = repository.getStudyStats().first()
            assertEquals(325L, afterFiveMin.totalStudySeconds)
            assertEquals(25L, afterFiveMin.pendingSeconds)
            assertEquals(5, afterFiveMin.totalCookies)
            assertEquals(5, afterFiveMin.weeklyCookies)
            assertEquals(1, afterFiveMin.currentStreakDays)
            assertEquals(1, afterFiveMin.bestStreakDays)

            // First quiz completion (9/10 over 240s -> +2 bonus cookies x1.5, articlesReadCount = 1)
            val bonusEvent = repository.completeArticleQuiz(
                readingId = readingId,
                sessionSeconds = 240L,
                correctCount = 9,
                totalQuestions = 10,
                timestampMillis = now
            )
            assertEquals(2, bonusEvent?.bonusCookies)
            assertEquals(1.5f, bonusEvent?.multiplier ?: 0f, 0.0001f)

            // Re-completing the same article grants NO second bonus and NO duplicate articlesReadCount
            val secondBonus = repository.completeArticleQuiz(
                readingId = readingId,
                sessionSeconds = 600L,
                correctCount = 10,
                totalQuestions = 10,
                timestampMillis = now
            )
            assertNull(secondBonus)

            val afterQuiz = repository.getStudyStats().first()
            assertEquals(7, afterQuiz.totalCookies)
            assertEquals(7, afterQuiz.weeklyCookies)
            assertEquals(1, afterQuiz.articlesReadCount)
        }

        // Verify Home reflects updated Weekly Goal, streak pill, and animated bar fill
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_study_progress_label", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(SemanticsProperties.Text)
                ?.joinToString("") == "7 / 300 cookies"
        }
        composeRule.onNodeWithTag("weekly_goal_percent", useUnmergedTree = true)
            .assertTextEquals("2%")
        composeRule.onNodeWithTag("home_mission_status", useUnmergedTree = true)
            .assertTextEquals("In progress")
        composeRule.onNodeWithText("1 day", useUnmergedTree = true)
            .assertIsDisplayed()

        // Emit a real quiz bonus event via StudyTimeRecorder on a second reading and verify transient "+1 (×1.5)" badge
        val secondReadingId = "cookie-study-reading-2"
        runBlocking(Dispatchers.IO) {
            db.readingDao().insertReadings(
                listOf(
                    ReadingEntity(
                        id = secondReadingId,
                        title = "두 번째 독서",
                        topic = "언어",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "꾸준한 연습이 중요합니다.",
                        createdAt = now + 1_000L
                    )
                )
            )
            val recorder = TopikDataLocator.provideStudyTimeRecorder(context)
            recorder.recordStudySecondsAsync(seconds = 60L, readingId = secondReadingId)
            recorder.recordQuizCompletionAsync(readingId = secondReadingId, correctCount = 9, totalQuestions = 10)
        }
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(10L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("weekly_bonus_badge", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("+1 (×1.5)", useUnmergedTree = true).assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()

        // Tap Weekly Goal card -> opens Bunny's Cookie Jar with updated stats (7 + 1 + 1 = 9 cookies, 2 articles, 6m)
        composeRule.onNodeWithTag("weekly_goal_card").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("stat_total_cookies").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("stat_total_cookies").assertTextEquals("9")
        composeRule.onNodeWithTag("stat_study_time").assertTextEquals("6m")
        composeRule.onNodeWithTag("stat_articles_read").assertTextEquals("2")
        composeRule.onNodeWithTag("stat_best_streak").assertTextEquals("1 day")

        // Switch to Russian and check both Cookie Jar and Home localization
        composeRule.onNodeWithTag("cookie_jar_settings_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("language_option_ru").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("settings_screen_title")
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(SemanticsProperties.Text)
                ?.joinToString("") == "Настройки"
        }
        composeRule.onNodeWithTag("settings_back_btn").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("cookie_jar_title")
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(SemanticsProperties.Text)
                ?.joinToString("") == "Баночка с печеньем"
        }
        composeRule.onNodeWithTag("cookie_jar_stage_label").assertTextEquals("Этап 1 · Бумажный малыш")
        composeRule.onNodeWithTag("cookie_jar_how_it_works").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 мин активного чтения = 1 печенька (пауза через 90 сек)").assertIsDisplayed()
        composeRule.onNodeWithText("9–10/10 в тесте = ×1.5 · 5–8/10 = ×1.2 (раз на статью)").assertIsDisplayed()
        composeRule.onNodeWithText("5 мин/день для серии · Цель недели обновляется в пн").assertIsDisplayed()

        composeRule.onNodeWithTag("cookie_jar_back_btn").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_study_progress_label", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(SemanticsProperties.Text)
                ?.joinToString("") == "9 / 300 печенек"
        }
        composeRule.onNodeWithTag("weekly_goal_label", useUnmergedTree = true)
            .assertTextEquals("ЦЕЛЬ НА НЕДЕЛЮ")
    }

    private fun Int.dpValue() = androidx.compose.ui.unit.Dp(this.toFloat())
}
