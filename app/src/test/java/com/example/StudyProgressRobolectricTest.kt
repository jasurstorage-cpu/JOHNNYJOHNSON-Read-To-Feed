package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.domain.model.RabbitGrowthStage
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.ui.cookies.stageDrawableRes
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
                    dataStore.saveLeaderboardEnabled(true)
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

        composeRule.onNodeWithTag("festive_top_garland", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("festive_stamp_26", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Old horizontal stage bar under header is removed; top-right rabbit ring & Weekly Goal below calendar exist
        assertTrue(composeRule.onAllNodesWithTag("home_study_stage_label").fetchSemanticsNodes().isEmpty())
        val ringBounds = composeRule.onNodeWithTag("home_rabbit_ring_button").getBoundsInRoot()
        val leaderboardBounds = composeRule.onNodeWithTag("home_leaderboard_btn").getBoundsInRoot()
        val sparkleBounds = composeRule.onNodeWithTag("festive_rabbit_sparkle", useUnmergedTree = true).getBoundsInRoot()
        assertTrue((leaderboardBounds.right - leaderboardBounds.left) >= 48.dp)
        assertTrue((leaderboardBounds.bottom - leaderboardBounds.top) >= 48.dp)
        assertTrue(sparkleBounds.left >= leaderboardBounds.right)
        val calendarBounds = composeRule.onNodeWithTag("streak_calendar_row").getBoundsInRoot()
        val weeklyBounds = composeRule.onNodeWithTag("weekly_goal_card").getBoundsInRoot()
        assertTrue(calendarBounds.top >= ringBounds.bottom - 4.dpValue())
        assertTrue(weeklyBounds.top >= calendarBounds.bottom)

        composeRule.onNodeWithTag("weekly_goal_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("WEEKLY GOAL")
        composeRule.onNodeWithTag("home_study_progress_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("0 / 150 cookies")
        composeRule.onNodeWithTag("weekly_goal_percent", useUnmergedTree = true)
            .assertTextEquals("0%")
        composeRule.onNodeWithTag("home_mission_status", useUnmergedTree = true)
            .assertTextEquals("Ready to start")
        composeRule.onNodeWithTag("streak_days_badge", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("weekly_stamps_row", useUnmergedTree = true)
            .assertIsDisplayed()

        // Visiting Cookie Jar & Settings does NOT count study time; fresh user starts with +5 Welcome Bite
        composeRule.onNodeWithTag("home_rabbit_ring_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cookie_jar_title").assertIsDisplayed().assertTextEquals("Bunny's Cookie Jar")
        composeRule.onNodeWithTag("cookie_jar_leaderboard_btn").assertIsDisplayed()
        val lbBtnBounds = composeRule.onNodeWithTag("cookie_jar_leaderboard_btn").getBoundsInRoot()
        val lbLabelBounds = composeRule.onNodeWithText("Leaderboard", useUnmergedTree = true).getBoundsInRoot()
        val btnCenterX = (lbBtnBounds.left.value + lbBtnBounds.right.value) / 2f
        val labelCenterX = (lbLabelBounds.left.value + lbLabelBounds.right.value) / 2f
        assertTrue("Leaderboard text should sit slightly right of icon around button center", labelCenterX > btnCenterX - 6f)
        composeRule.onNodeWithTag("cookie_jar_stage_illustration_1").assertIsDisplayed()
        composeRule.onNodeWithTag("cookie_jar_stage_label").assertTextEquals("Stage 1 · Paper Kit")
        composeRule.onNodeWithTag("cookie_jar_stage_progress_label").assertTextEquals("5 / 25 cookies")
        composeRule.onNodeWithTag("stat_total_cookies").assertTextEquals("5")
        composeRule.onNodeWithTag("stat_study_time").assertTextEquals("0m")
        composeRule.onNodeWithTag("stat_articles_read").assertTextEquals("0")
        composeRule.onNodeWithTag("stat_best_streak").assertTextEquals("0 days")
        composeRule.onNodeWithTag("cookie_jar_stage_ladder").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cookie_jar_how_it_works").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Effort + Accuracy: +3/+5/+7 base and +1/+2/+3 cookies per right answer (TOPIK 3 / 4 / 5–6)").assertIsDisplayed()
        composeRule.onNodeWithText("Bonuses: Mastery (8–10/10), Exam Pace (7+/10), Vocab (+1–2), First Bite (+5/day)").assertIsDisplayed()
        composeRule.onNodeWithText("AI Review: +3 cookies once per article (20s+ active review or 10/10 score)").assertIsDisplayed()
        composeRule.onNodeWithText("Weekly stamps: 3 articles/week = +5 cookies · Every 2 weeks earns a Spare Carrot (max 2)").assertIsDisplayed()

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

        // Seed a reading with 10 questions to test active time, 5-min streak, anti-clicker gate, and Golden Hybrid quiz bonus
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

            // Passive reading time tracks totalStudySeconds and 5-min streak, yields 0 passive cookies (Welcome Bite = 5)
            repository.addStudySeconds(25L, now)
            val afterShort = repository.getStudyStats().first()
            assertEquals(25L, afterShort.totalStudySeconds)
            assertEquals(5, afterShort.totalCookies)
            assertEquals(0, afterShort.currentStreakDays)

            // Add 300s -> 325s total, >= 300s today qualifies 1-day streak, still 0 passive cookies
            repository.addStudySeconds(300L, now)
            val afterFiveMin = repository.getStudyStats().first()
            assertEquals(325L, afterFiveMin.totalStudySeconds)
            assertEquals(5, afterFiveMin.totalCookies)
            assertEquals(0, afterFiveMin.weeklyCookies)
            assertEquals(1, afterFiveMin.currentStreakDays)
            assertEquals(1, afterFiveMin.bestStreakDays)

            // Anti-clicker gate: < 90s awards 0 cookies and does NOT claim quizBonusClaimed
            val blockedEvent = repository.completeArticleQuiz(
                readingId = readingId,
                sessionSeconds = 60L,
                correctCount = 9,
                totalQuestions = 10,
                timestampMillis = now
            )
            assertEquals(true, blockedEvent?.blockedByAntiClicker)
            assertEquals(0, blockedEvent?.bonusCookies)

            // Valid quiz completion (TOPIK 4, 9/10 over 240s -> 5 effort + 18 accuracy + 6 mastery + 4 pace + 5 First Bite = 38)
            val bonusEvent = repository.completeArticleQuiz(
                readingId = readingId,
                sessionSeconds = 240L,
                correctCount = 9,
                totalQuestions = 10,
                timestampMillis = now
            )
            assertEquals(38, bonusEvent?.bonusCookies)

            // Re-completing the same article grants NO second bonus and NO duplicate articlesReadCount
            val secondBonus = repository.completeArticleQuiz(
                readingId = readingId,
                sessionSeconds = 600L,
                correctCount = 10,
                totalQuestions = 10,
                timestampMillis = now
            )
            assertNull(secondBonus)

            // Review bonus anti-cheat: 25s WITHOUT interaction -> null; +1s WITH interaction -> +3; repeat -> null
            val reviewNoInteraction = repository.addReviewSeconds(readingId, 25L, hasInteracted = false, timestampMillis = now)
            assertNull(reviewNoInteraction)
            val reviewClaimed = repository.addReviewSeconds(readingId, 1L, hasInteracted = true, timestampMillis = now)
            assertEquals(3, reviewClaimed?.bonusCookies)
            assertEquals(true, reviewClaimed?.isReviewBonus)
            val reviewDuplicate = repository.addReviewSeconds(readingId, 30L, hasInteracted = true, timestampMillis = now)
            assertNull(reviewDuplicate)

            val afterQuiz = repository.getStudyStats().first()
            assertEquals(46, afterQuiz.totalCookies) // 5 Welcome Bite + 38 + 3
            assertEquals(41, afterQuiz.weeklyCookies)
            assertEquals(1, afterQuiz.articlesReadCount)
            assertEquals(1, afterQuiz.weeklyValidArticlesCount)
        }

        // Verify Home reflects updated Weekly Goal, streak pill, and animated bar fill
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_study_progress_label", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(SemanticsProperties.Text)
                ?.joinToString("") == "41 / 150 cookies"
        }
        composeRule.onNodeWithTag("weekly_goal_percent", useUnmergedTree = true)
            .assertTextEquals("27%")
        composeRule.onNodeWithTag("home_mission_status", useUnmergedTree = true)
            .assertTextEquals("In progress")
        composeRule.onNodeWithText("1 day", useUnmergedTree = true)
            .assertIsDisplayed()

        // Second reading without explanations: review bonus must NOT fire even after 90s with interaction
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
            assertNull(repository.addReviewSeconds(secondReadingId, 90L, hasInteracted = true, timestampMillis = now + 1_000L))
            val recorder = TopikDataLocator.provideStudyTimeRecorder(context)
            recorder.recordStudySecondsAsync(seconds = 120L, readingId = secondReadingId)
            // Same study day (First Bite already claimed): TOPIK 4 9/10 over 120s -> 5 + 18 + 6 + 4 = +33 cookies
            recorder.recordQuizCompletionAsync(readingId = secondReadingId, correctCount = 9, totalQuestions = 10)
        }
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(10L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("weekly_bonus_badge", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("+33", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("+33", useUnmergedTree = true).assertExists()

        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()

        // Tap Weekly Goal card -> opens Bunny's Cookie Jar with updated stats (46 + 33 = 79 cookies, 2 articles, 7m)
        composeRule.onNodeWithTag("weekly_goal_card").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("stat_total_cookies").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("stat_total_cookies").assertTextEquals("79")
        composeRule.onNodeWithTag("stat_study_time").assertTextEquals("7m")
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
        composeRule.onNodeWithTag("cookie_jar_stage_illustration_2").assertIsDisplayed()
        composeRule.onNodeWithTag("cookie_jar_stage_label").assertTextEquals("Этап 2 · Чернильный прыгун")
        composeRule.onNodeWithTag("cookie_jar_how_it_works").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("База и точность: +3/+5/+7 и +1/+2/+3 печеньки за верный ответ (TOPIK 3 / 4 / 5–6)").assertIsDisplayed()
        composeRule.onNodeWithText("Бонусы: мастерство (8–10/10), темп (7+/10), словарь (+1–2), 1-я статья дня (+5)").assertIsDisplayed()
        composeRule.onNodeWithText("Разбор ИИ: +3 печеньки за статью (от 20 с активного разбора или 10/10)").assertIsDisplayed()
        composeRule.onNodeWithText("Штампы недели: 3 статьи = +5 печенек · Каждые 2 недели — запасная морковка (до 2)").assertIsDisplayed()

        composeRule.onNodeWithTag("cookie_jar_back_btn").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_study_progress_label", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .firstOrNull()
                ?.config
                ?.get(SemanticsProperties.Text)
                ?.joinToString("") == "74 / 150 печенек"
        }
        composeRule.onNodeWithTag("weekly_goal_label", useUnmergedTree = true)
            .assertTextEquals("ЦЕЛЬ НА НЕДЕЛЮ")
    }

    @Test
    fun allFiveRabbitGrowthStagesMapToDistinctVectorDrawables() {
        val drawables = RabbitGrowthStage.entries.map { stageDrawableRes(it) }
        assertEquals(
            listOf(
                R.drawable.ic_bunny_stage_1,
                R.drawable.ic_bunny_stage_2,
                R.drawable.ic_bunny_stage_3,
                R.drawable.ic_bunny_stage_4,
                R.drawable.ic_bunny_stage_5
            ),
            drawables
        )
    }

    private fun Int.dpValue() = androidx.compose.ui.unit.Dp(this.toFloat())
}
