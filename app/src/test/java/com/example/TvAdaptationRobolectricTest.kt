package com.example

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Looper
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.data.local.entity.FlashcardEntity
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.ui.theme.AppTheme
import com.example.ui.tv.TvFocusRegistry
import com.example.ui.tv.TvSupport
import com.example.ui.tv.extractKoreanTokensForTv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land")
class TvAdaptationRobolectricTest {

    private val preLaunchTvRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val pmShadow = shadowOf(context.packageManager)
                pmShadow.setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
                pmShadow.setSystemFeature(PackageManager.FEATURE_TOUCHSCREEN, false)
                val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
                shadowOf(uiModeManager).currentModeType = Configuration.UI_MODE_TYPE_TELEVISION

                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                val db = TopikDataLocator.provideDatabase(context)
                runBlocking(Dispatchers.IO) {
                    db.clearAllTables()
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.SYSTEM)
                    dataStore.saveAppTheme(AppTheme.WARM_CHARCOAL)
                    dataStore.saveReducedMotion(false)
                    dataStore.saveWinterSnowEnabled(true)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.updateReminderPreferences {
                        it.copy(enabled = false, ignoredCount = 0, isPausedDueToInactivity = false)
                    }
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
    val ruleChain: RuleChain = RuleChain.outerRule(preLaunchTvRule).around(composeRule)

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pmShadow = shadowOf(context.packageManager)
        pmShadow.setSystemFeature(PackageManager.FEATURE_LEANBACK, false)
        pmShadow.setSystemFeature(PackageManager.FEATURE_TOUCHSCREEN, true)
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        shadowOf(uiModeManager).currentModeType = Configuration.UI_MODE_TYPE_NORMAL

        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val db = TopikDataLocator.provideDatabase(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            dataStore.saveApiKey("")
            dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            dataStore.setOnboardingCompleted(true)
            dataStore.setSampleSeeded(true)
        }
    }

    @Test
    fun tvDetection_respectsLeanbackFeatureAndUiMode() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pmShadow = shadowOf(context.packageManager)
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        val uiShadow = shadowOf(uiModeManager)

        // Currently configured as TV in rule
        assertTrue(TvSupport.isAndroidTv(context))
        assertFalse(TvSupport.hasTouchscreen(context))

        // Switch off TV mode and Leanback -> phone
        uiShadow.currentModeType = Configuration.UI_MODE_TYPE_NORMAL
        pmShadow.setSystemFeature(PackageManager.FEATURE_LEANBACK, false)
        assertFalse(TvSupport.isAndroidTv(context))

        // Leanback feature alone still detects TV
        pmShadow.setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
        assertTrue(TvSupport.isAndroidTv(context))

        // Restore TV UI mode
        uiShadow.currentModeType = Configuration.UI_MODE_TYPE_TELEVISION
        assertTrue(TvSupport.isAndroidTv(context))
    }

    @Test
    fun tvManifest_declaresLeanbackBannerAndOptionalHardware() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pm = context.packageManager

        val appInfo = pm.getApplicationInfo(context.packageName, 0)
        assertNotEquals("TV banner must be configured on <application>", 0, appInfo.banner)

        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            setPackage(context.packageName)
        }
        val resolved = pm.queryIntentActivities(leanbackIntent, 0)
        assertTrue(
            "MainActivity must advertise LEANBACK_LAUNCHER",
            resolved.any { it.activityInfo.name == MainActivity::class.java.name }
        )

        val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_CONFIGURATIONS)
        val features = pkgInfo.reqFeatures.orEmpty().associateBy { it.name }
        val touchscreen = features[PackageManager.FEATURE_TOUCHSCREEN]
        val leanback = features[PackageManager.FEATURE_LEANBACK]
        assertNotNull("touchscreen feature must be declared", touchscreen)
        assertEquals(0, touchscreen!!.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED)
        assertNotNull("leanback feature must be declared", leanback)
        assertEquals(0, leanback!!.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED)
    }

    @Test
    fun tvFocusRegistry_savesRestoresAndClearsPerScreen() {
        val registry = TvFocusRegistry()
        registry.save("tv_home", "reading_42")
        registry.save("tv_history", "reading_9")
        assertEquals("reading_42", registry.get("tv_home"))
        assertEquals("reading_9", registry.get("tv_history"))

        registry.clear("tv_home")
        assertNull(registry.get("tv_home"))
        assertEquals("reading_9", registry.get("tv_history"))

        registry.clearAll()
        assertNull(registry.get("tv_history"))
    }

    @Test
    fun extractKoreanTokensForTv_deduplicatesAndIgnoresNonKorean() {
        val passage = "<p>한국어 공부는 정말 재미있습니다. 한국어 문법도 함께 공부합니다! Hello 2027.</p>"
        val tokens = extractKoreanTokensForTv(passage, maxTokens = 20)
        val words = tokens.map { it.first }
        assertTrue("Expected 한국어 in $words", words.contains("한국어"))
        assertTrue("Expected 공부합니다 in $words", words.contains("공부합니다"))
        assertEquals("Tokens must be deduplicated", words.distinct().size, words.size)
        assertFalse("Should skip Latin words", words.any { it.contains("Hello") })
        assertFalse("Should skip HTML tags", words.any { it.contains("p") })
    }

    @Test
    fun mainActivity_onTv_locksLandscapeAndOpensTvHomeAndExamsHub() {
        waitForTag("tv_home_screen")
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            composeRule.activity.requestedOrientation
        )
        composeRule.onNodeWithTag("tv_home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_rail_exams").assertIsDisplayed()

        // Navigate to Exams hub via rail
        composeRule.onNodeWithTag("tv_rail_exams").performClick()
        waitForTag("tv_exams_hub")
        composeRule.onNodeWithTag("tv_exams_hub").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_exam_card_topik2_91_reading").assertIsDisplayed()

        // Open exam mode dialog and start Free Practice side-by-side
        composeRule.onNodeWithTag("tv_exam_card_topik2_91_reading").performClick()
        waitForTag("tv_exam_free_btn")
        composeRule.onNodeWithTag("tv_exam_free_btn").performClick()
        waitForTag("tv_exam_session_screen")
        composeRule.onNodeWithTag("tv_exam_passage_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_exam_option_0").assertIsDisplayed()

        // Open OMR modal via remote action button
        composeRule.onNodeWithTag("tv_exam_omr_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.exam_omr_title)).assertIsDisplayed()
    }

    @Test
    fun tvReaderQuizScreen_showsSideBySideSelectsOptionAndOpensSaveWordDialog() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingId = "tv_test_reading_1"
        runBlocking(Dispatchers.IO) {
            db.readingDao().insertReading(
                ReadingEntity(
                    id = readingId,
                    title = "서울의 공공 도서관 변화",
                    topic = "서울의 도서관",
                    level = TopikLevel.LEVEL_4.name,
                    passage = "최근 서울의 공공 도서관은 단순히 책을 빌리는 공간을 넘어 지역 주민이 모여 문화 활동을 즐기는 열린 공간으로 변화하고 있다.",
                    createdAt = System.currentTimeMillis()
                )
            )
            db.questionDao().insertQuestions(
                listOf(
                    QuestionEntity(
                        id = "tv_test_q_1",
                        readingId = readingId,
                        type = TopikQuestionType.MAIN_IDEA.name,
                        text = "이 글의 중심 내용으로 알맞은 것을 고르십시오.",
                        options = listOf(
                            "도서관이 지역 문화 공간으로 변하고 있다",
                            "도서관의 대출 기간이 짧아졌다",
                            "종이책 판매량이 크게 늘었다",
                            "서울의 도서관 수가 줄었다"
                        ),
                        correctAnswer = 0,
                        explanation = "The passage explains how libraries are turning into cultural community spaces.",
                        evidence = "지역 주민이 모여 문화 활동을 즐기는 열린 공간으로 변화하고 있다"
                    )
                )
            )
        }

        waitForTag("tv_reading_card_$readingId")
        composeRule.onNodeWithTag("tv_reading_card_$readingId").performClick()

        waitForTag("tv_reader_screen")
        composeRule.onNodeWithTag("tv_reader_passage_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_reader_question_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_reader_option_0").assertIsDisplayed()

        composeRule.onNodeWithTag("tv_reader_option_0").performClick()
        composeRule.waitForIdle()

        // Open remote-friendly Save Word dialog (replaces touch text selection)
        composeRule.onNodeWithTag("tv_reader_save_word_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.tv_save_word)).assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun tvFlashcards_flipWithDpadOkAndShowsFourFsrsRatings() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val now = System.currentTimeMillis()
        runBlocking(Dispatchers.IO) {
            db.flashcardDao().insertFlashcard(
                FlashcardEntity(
                    headword = "변화",
                    normalizedKey = "변화",
                    levelTag = "TOPIK 4",
                    meaningEn = "change, transformation",
                    meaningRu = "изменение",
                    status = FlashcardEntity.STATUS_ACTIVE,
                    cardState = FlashcardEntity.STATE_NEW,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    dueEpochMs = now - 10_000L
                )
            )
        }

        waitForTag("tv_rail_flashcards")
        composeRule.onNodeWithTag("tv_rail_flashcards").performClick()
        waitForTag("tv_flashcard_review_screen")
        waitForTag("tv_flashcard_surface")

        // Flip using D-pad OK / DirectionCenter
        composeRule.onNodeWithTag("tv_flashcard_surface").performKeyInput {
            pressKey(Key.DirectionCenter)
        }
        waitForTag("tv_rate_good")
        composeRule.onNodeWithTag("tv_rate_again").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_rate_hard").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_rate_good").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_rate_easy").assertIsDisplayed()
    }

    @Test
    fun tvSettings_switchesThemeLanguageAndOpensApiKeyDialogWithoutTouch() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)

        waitForTag("tv_rail_settings")
        composeRule.onNodeWithTag("tv_rail_settings").performClick()
        waitForTag("tv_settings_screen")

        // Toggle theme to Crisp Cream light
        composeRule.onNodeWithTag("tv_theme_light_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) { dataStore.appThemeFlow.first() == AppTheme.CRISP_CREAM }
        }

        // Switch language to Russian
        composeRule.onNodeWithTag("tv_lang_ru_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) { dataStore.languageFlow.first() == AppLanguage.RUSSIAN }
        }

        // Open API key category and dialog
        composeRule.onNodeWithTag("tv_settings_cat_api_key").performClick()
        waitForTag("tv_edit_api_key_btn")
        composeRule.onNodeWithTag("tv_edit_api_key_btn").performClick()
        waitForTag("tv_text_input_field")
        composeRule.onNodeWithTag("tv_text_input_confirm").assertIsDisplayed()
    }

    @Test
    fun tvLeaderboard_rendersGracefullyWhenSignedOut() {
        waitForTag("tv_rail_leaderboard")
        composeRule.onNodeWithTag("tv_rail_leaderboard").performClick()
        waitForTag("tv_leaderboard_screen")
        composeRule.onNodeWithTag("tv_leaderboard_screen").assertIsDisplayed()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.tv_leaderboard_tv_note)
        ).assertIsDisplayed()
    }

    private fun waitForTag(tag: String, timeoutMillis: Long = 10_000L) {
        composeRule.waitUntil(timeoutMillis = timeoutMillis) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15L)
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
