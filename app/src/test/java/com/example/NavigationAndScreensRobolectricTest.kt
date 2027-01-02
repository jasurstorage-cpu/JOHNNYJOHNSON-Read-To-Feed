package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.flow.first
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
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
class NavigationAndScreensRobolectricTest {

    private val preLaunchResetRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                val db = TopikDataLocator.provideDatabase(context)
                runBlocking(Dispatchers.IO) {
                    db.clearAllTables()
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.SYSTEM)
                    dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
                    dataStore.saveReducedMotion(false)
                    dataStore.saveWinterSnowEnabled(true)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.updateReminderPreferences { it.copy(enabled = false, ignoredCount = 0, isPausedDueToInactivity = false) }
                    dataStore.setOnboardingCompleted(true)
                    dataStore.setSampleSeeded(true)
                    dataStore.saveLeaderboardEnabled(true)
                    dataStore.setHasSeenLeaderboardPrompt(true)
                }
                base.evaluate()
            }
        }
    }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(preLaunchResetRule).around(composeRule)

    @After
    fun resetSettingsState() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val db = TopikDataLocator.provideDatabase(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            dataStore.saveApiKey("")
            dataStore.saveThemeMode(ThemeMode.SYSTEM)
            dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
            dataStore.saveReducedMotion(false)
            dataStore.saveWinterSnowEnabled(true)
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            dataStore.updateReminderPreferences { it.copy(enabled = false, ignoredCount = 0, isPausedDueToInactivity = false) }
            dataStore.setOnboardingCompleted(true)
            dataStore.setSampleSeeded(true)
            dataStore.saveLeaderboardEnabled(true)
            dataStore.setHasSeenLeaderboardPrompt(true)
        }
    }

    @Test
    fun openingSettingsViaHeaderAndFabAndTogglingAllControlsWorks() {
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            Thread.sleep(15L)
            composeRule.onAllNodesWithTag("home_rabbit_ring_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Default Crisp Cream: festive accents visible, snow & snowdrift disabled
        composeRule.onNodeWithTag("festive_rabbit_sparkle", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("festive_fab_sparkle", useUnmergedTree = true).assertIsDisplayed()
        org.junit.Assert.assertTrue(
            composeRule.onAllNodesWithTag("winter_snow_canvas", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        org.junit.Assert.assertTrue(
            composeRule.onAllNodesWithTag("warm_charcoal_snowdrift", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // 1. Open Bunny's Cookie Jar via top-right rabbit ring, then Settings from Cookie Jar
        composeRule.onNodeWithTag("home_rabbit_ring_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cookie_jar_title").assertIsDisplayed()
        composeRule.onNodeWithTag("cookie_jar_settings_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen_title").assertIsDisplayed()

        // 2. Switch between the 2 finalized themes (Crisp Cream, Warm Charcoal), Winter Snowfall & Reduced Motion
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        composeRule.onNodeWithTag("theme_selector_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Crisp Cream").assertIsDisplayed()
        composeRule.onNodeWithText("Warm Charcoal").assertIsDisplayed()
        org.junit.Assert.assertTrue(
            composeRule.onAllNodesWithTag("theme_option_WINTER_PAPER").fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithTag("theme_option_WARM_CHARCOAL").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onNodeWithTag("theme_option_WARM_CHARCOAL")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Selected]
        }
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            org.junit.Assert.assertEquals(AppTheme.WARM_CHARCOAL, dataStore.appThemeFlow.first())
        }
        // In Warm Charcoal with snow enabled and reducedMotion off, snow canvas, snowdrift, and static festive accents appear
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("winter_snow_canvas", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("warm_charcoal_snowdrift", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("festive_settings_header_star", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("winter_snow_row").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onNodeWithTag("winter_snow_status", useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("")
                .startsWith("Off")
        }
        composeRule.onNodeWithTag("winter_snow_row").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onNodeWithTag("winter_snow_status", useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("")
                .startsWith("On")
        }
        composeRule.onNodeWithTag("reduced_motion_row").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onNodeWithTag("winter_snow_status", useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("")
                .contains("Reduced Motion")
        }

        // 3. Switch language to Russian and verify localized heading, theme labels, and About screen
        composeRule.onNodeWithTag("language_option_ru").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onNodeWithTag("settings_screen_title")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("") == "Настройки"
        }
        composeRule.onNodeWithTag("theme_selector_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Кремовая бумага").assertIsDisplayed()
        composeRule.onNodeWithText("Тёплый уголь").assertIsDisplayed()

        // Open About screen in Russian, verify title & version card, then navigate back
        composeRule.onNodeWithTag("settings_about_row").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("about_screen_title").fetchSemanticsNodes().isNotEmpty()
        }
        org.junit.Assert.assertEquals(
            "О приложении",
            composeRule.onNodeWithTag("about_screen_title")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("")
        )
        composeRule.onNodeWithTag("about_identity_card").assertIsDisplayed()
        composeRule.onNodeWithTag("about_back_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("settings_screen_title").fetchSemanticsNodes().isNotEmpty()
        }

        // 4. Toggle Daily Notifications & open/confirm TimePicker
        composeRule.onNodeWithTag("daily_notifications_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_time_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("time_picker_confirm_btn").performClick()
        composeRule.waitForIdle()

        // 5. Enter & save API key
        composeRule.onNodeWithTag("settings_api_key_input").performScrollTo().performTextInput("test-key-123")
        composeRule.onNodeWithTag("save_api_key_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Switch back to English cleanly & verify About screen in English
        composeRule.onNodeWithTag("language_option_en").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onNodeWithTag("settings_screen_title")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("") == "Settings"
        }
        composeRule.onNodeWithTag("settings_about_row").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("about_screen_title").fetchSemanticsNodes().isNotEmpty()
        }
        org.junit.Assert.assertEquals(
            "About",
            composeRule.onNodeWithTag("about_screen_title")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("")
        )
        composeRule.onNodeWithTag("about_back_btn").performClick()
        composeRule.waitForIdle()

        // Reset back to Crisp Cream and confirm Home festive accents return & snow hides
        composeRule.onNodeWithTag("theme_option_CRISP_CREAM").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onNodeWithTag("theme_option_CRISP_CREAM")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Selected]
        }

        // 6. Navigate back through Cookie Jar to Home
        composeRule.onNodeWithTag("settings_back_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cookie_jar_back_btn").performClick()
        composeRule.waitForIdle()

        // 7. Also open Settings via Home FAB menu
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            Thread.sleep(15L)
            composeRule.onAllNodesWithTag("home_rabbit_ring_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("festive_rabbit_sparkle", useUnmergedTree = true).assertIsDisplayed()
        org.junit.Assert.assertTrue(
            composeRule.onAllNodesWithTag("winter_snow_canvas", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("home_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_option_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen_title").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_back_btn").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun navigatingAllMainScreensAndSeededFlowsDoesNotCrash() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val now = System.currentTimeMillis()
        val seededReadingId = "seeded-reading-1"
        val blankTitleReadingId = "seeded-reading-blank-title"

        runBlocking {
            db.readingDao().insertReadings(
                listOf(
                    ReadingEntity(
                        id = seededReadingId,
                        title = "디지털 시대의 독서 습관",
                        topic = "독서와 문화",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "요즘 사람들은 종이책보다 스마트폰으로 글을 자주 읽습니다.\n하지만 깊은 이해를 위해서는 천천히 읽는 연습이 필요합니다.",
                        createdAt = now
                    ),
                    ReadingEntity(
                        id = blankTitleReadingId,
                        title = "",
                        topic = "빈 제목 테스트",
                        level = TopikLevel.LEVEL_3.displayName,
                        passage = "이 글은 빈 제목 라우트 안전성을 확인하기 위한 테스트입니다.",
                        createdAt = now - 10_000L
                    )
                )
            )
            db.questionDao().insertQuestions(
                listOf(
                    QuestionEntity(
                        id = "seeded-q1",
                        readingId = seededReadingId,
                        type = TopikQuestionType.MAIN_IDEA.name,
                        text = "이 글의 중심 생각은 무엇입니까?",
                        options = listOf("천천히 읽기가 중요하다", "책은 필요 없다", "스마트폰만 써야 한다", "운동을 해야 한다"),
                        correctAnswer = 0,
                        explanation = "둘째 문장에서 깊은 이해를 위해 천천히 읽는 연습이 필요하다고 했습니다.",
                        evidence = "깊은 이해를 위해서는 천천히 읽는 연습이 필요합니다."
                    )
                )
            )
            db.vocabularyDao().insertAll(
                listOf(
                    VocabularyEntity(
                        id = "seeded-v1",
                        word = "습관",
                        translation = "привычка",
                        transcription = "seupgwan",
                        example = "독서 습관을 기르다.",
                        exampleTranslation = "",
                        translationStatus = TranslationStatus.Translated.name,
                        learningStatus = LearningStatus.NotStarted.name,
                        exportStatus = ExportStatus.NeedsExport.name,
                        sourceReadingId = seededReadingId,
                        createdAt = now,
                        updatedAt = now
                    ),
                    VocabularyEntity(
                        id = "seeded-v2",
                        word = "이해",
                        translation = "понимание",
                        transcription = "ihae",
                        example = "깊은 이해가 필요합니다.",
                        exampleTranslation = "",
                        translationStatus = TranslationStatus.Translated.name,
                        learningStatus = LearningStatus.NotStarted.name,
                        exportStatus = ExportStatus.NeedsExport.name,
                        sourceReadingId = blankTitleReadingId,
                        createdAt = now - 5_000L,
                        updatedAt = now - 5_000L
                    )
                )
            )
        }

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Reader -> Sheet -> Answer -> Session Review -> Vocab Bottom Sheet -> Done
        composeRule.onNodeWithTag("hero_reading_card").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("reader_passage_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("reader_passage_card").assertIsDisplayed()
        composeRule.onNodeWithTag("quiz_sheet_handle").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            Thread.sleep(10L)
            composeRule.onAllNodesWithTag("quiz_option_0").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quiz_option_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quiz_complete_session_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(2_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("vocab_sheet_fab").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("vocab_sheet_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("session_vocab_bottom_sheet").assertIsDisplayed()
        // First click on final_review_back_btn hits scrim (or dismisses sheet), second pops back to Home
        composeRule.onNodeWithTag("final_review_back_btn").performClick()
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithTag("final_review_back_btn").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("final_review_back_btn").performClick()
            composeRule.waitForIdle()
        }

        // 2. Saved Articles -> Article Vocabulary (both titled & blank-title readings)
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(200L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_option_saved").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved_articles_title").assertIsDisplayed()
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            Thread.sleep(15L)
            composeRule.onAllNodesWithTag("saved_vocab_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("saved_vocab_list")
            .performScrollToNode(hasTestTag("saved_article_card_$blankTitleReadingId"))
        composeRule.onNodeWithTag("saved_article_card_$blankTitleReadingId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_csv_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("article_vocab_back_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved_articles_back_btn").performClick()
        composeRule.waitForIdle()

        // 3. History -> History Detail -> Analysis Bottom Sheet -> Back
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(200L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_option_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_screen_title").assertIsDisplayed()
        composeRule.onNodeWithTag("history_item_$seededReadingId").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("view_quiz_analysis_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("view_quiz_analysis_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_assessment_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("history_detail_back_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_back_btn").performClick()
        composeRule.waitForIdle()

        // 4. Create Reading -> Expand formats -> Generate missing key -> Navigate to Settings -> Back
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(200L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_option_create").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_screen_title").assertIsDisplayed()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("create_missing_api_key_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("create_missing_api_key_card").assertIsDisplayed()
        org.junit.Assert.assertEquals(0, composeRule.onAllNodesWithTag("generate_reading_cta").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("go_to_settings_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen_title").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_back_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_screen_title").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun calendarFilterFiltersHistoryAndResetsOnRepeatTapOrResetButton() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val now = System.currentTimeMillis()
        val todayEpochDay = com.example.ui.common.LocalDayUtil.studyDayEpochDay(now)
        val twoDaysAgoEpochDay = todayEpochDay - 2L
        val oneDayAgoEpochDay = todayEpochDay - 1L

        val todayTimestamp = com.example.ui.common.LocalDayUtil.studyDayRangeMillis(todayEpochDay).second - 1_000L
        val twoDaysAgoTimestamp = com.example.ui.common.LocalDayUtil.studyDayRangeMillis(twoDaysAgoEpochDay).first + 3_600_000L

        val todayReadingId = "cal-filter-today"
        val olderReadingId = "cal-filter-two-days-ago"

        runBlocking {
            db.readingDao().insertReadings(
                listOf(
                    ReadingEntity(
                        id = todayReadingId,
                        title = "오늘의 독서",
                        topic = "오늘 주제",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "오늘 읽은 글입니다.",
                        createdAt = todayTimestamp
                    ),
                    ReadingEntity(
                        id = olderReadingId,
                        title = "이틀 전의 독서",
                        topic = "과거 주제",
                        level = TopikLevel.LEVEL_3.displayName,
                        passage = "이틀 전에 읽은 글입니다.",
                        createdAt = twoDaysAgoTimestamp
                    )
                )
            )
            db.studyStatsDao().insertQualifiedDays(
                listOf(
                    com.example.data.local.entity.QualifiedStudyDayEntity(
                        date = com.example.ui.common.LocalDayUtil.dateStringFromEpochDay(todayEpochDay)
                    ),
                    com.example.data.local.entity.QualifiedStudyDayEntity(
                        date = com.example.ui.common.LocalDayUtil.dateStringFromEpochDay(twoDaysAgoEpochDay)
                    )
                )
            )
        }

        try {
            // Unfiltered initially: today's reading is hero card and both active dots exist
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("calendar_day_active_$todayEpochDay", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("calendar_day_active_$twoDaysAgoEpochDay", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("hero_reading_card")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString(" ")
                .let { org.junit.Assert.assertTrue(it.contains("오늘의 독서")) }

            // Tap 2 days ago -> filters History to only olderReadingId
            composeRule.onNodeWithTag("calendar_day_$twoDaysAgoEpochDay").performScrollTo().performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("home_clear_date_filter_btn").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes()
                        .firstOrNull()
                        ?.config?.get(SemanticsProperties.Text)
                        ?.joinToString(" ")
                        ?.contains("이틀 전의 독서") == true
            }

            // Repeat tap on same day -> resets filter and shows today's reading at top again
            composeRule.onNodeWithTag("calendar_day_$twoDaysAgoEpochDay").performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("home_clear_date_filter_btn").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes()
                        .firstOrNull()
                        ?.config?.get(SemanticsProperties.Text)
                        ?.joinToString(" ")
                        ?.contains("오늘의 독서") == true
            }

            // Tap inactive day (1 day ago) -> shows concise empty state and reset button restores History
            composeRule.onNodeWithTag("calendar_day_$oneDayAgoEpochDay").performScrollTo().performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("home_empty_date_text").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("home_empty_reset_filter_btn").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("home_empty_reset_filter_btn").performScrollTo().performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("home_clear_date_filter_btn").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            runBlocking {
                db.readingDao().deleteReadingById(todayReadingId)
                db.readingDao().deleteReadingById(olderReadingId)
            }
        }
    }
}
