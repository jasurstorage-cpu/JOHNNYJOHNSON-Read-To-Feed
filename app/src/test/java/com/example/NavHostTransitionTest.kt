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
        val repo = TopikDataLocator.provideReadingRepository(composeRule.activity.applicationContext)
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodes(hasTestTag("hero_reading_card")).fetchSemanticsNodes().isNotEmpty() &&
                repo.getCachedReading(com.example.data.remote.fallback.TopikSeedData.SAMPLE_READING_ID) != null
        }
        composeRule.waitForIdle()

        val homeStartX = composeRule.onAllNodes(hasTestTag("home_title"))
            .fetchSemanticsNodes().single().positionInRoot.x

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("hero_reading_card").performClick()

        val pushHomeXs = mutableListOf<Float>()
        val pushReaderXs = mutableListOf<Float>()
        var sawPassageCardOnFirstReaderFrame = false
        repeat(24) {
            composeRule.mainClock.advanceTimeBy(16L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodes(hasTestTag("home_title")).fetchSemanticsNodes().firstOrNull()?.let {
                pushHomeXs.add(it.positionInRoot.x)
            }
            val passageCard = composeRule.onAllNodes(hasTestTag("reader_passage_card")).fetchSemanticsNodes().firstOrNull()
            if (passageCard != null && pushReaderXs.isEmpty()) {
                sawPassageCardOnFirstReaderFrame = true
            }
            composeRule.onAllNodes(hasTestTag("quiz_sheet_handle")).fetchSemanticsNodes().firstOrNull()?.let {
                pushReaderXs.add(it.positionInRoot.x)
            }
        }

        assertTrue(
            "Expected reader_passage_card to already be rendered on the very first Reader frame (no spinner flash)",
            sawPassageCardOnFirstReaderFrame
        )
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

    @Test
    fun readingMarkupCache_evictsLeastRecentlyUsedAndInvalidatesOnPassageChange() {
        com.example.ui.common.ReadingMarkupCache.clear()
        val first = com.example.ui.common.ReadingMarkupCache.getOrParse(
            readingId = "r_0",
            passage = "<b>안녕</b>하세요\n둘째 문장"
        )
        assertTrue(first.paragraphs.size == 2)
        assertTrue(first.paragraphs[0].text == "안녕하세요")
        assertTrue(first.paragraphs[0].spanStyles.isNotEmpty())

        for (i in 1..8) {
            com.example.ui.common.ReadingMarkupCache.getOrParse("r_$i", "문장 $i")
        }
        // Bounded at 8 entries -> oldest entry (r_0) must have been evicted
        org.junit.Assert.assertNull(com.example.ui.common.ReadingMarkupCache.get("r_0", "<b>안녕</b>하세요\n둘째 문장"))
        org.junit.Assert.assertNotNull(com.example.ui.common.ReadingMarkupCache.get("r_8", "문장 8"))
        // Mismatched passage key must miss
        org.junit.Assert.assertNull(com.example.ui.common.ReadingMarkupCache.get("r_8", "변경된 문장"))
    }
}
