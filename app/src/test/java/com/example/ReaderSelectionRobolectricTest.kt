package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.data.local.entity.ReadingEntity
import com.example.domain.model.TopikLevel
import kotlinx.coroutines.Dispatchers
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
class ReaderSelectionRobolectricTest {

    private val setupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Application>()
                val dataStore = TopikDataLocator.provideSettingsDataStore(context)
                val db = TopikDataLocator.provideDatabase(context)
                runBlocking(Dispatchers.IO) {
                    dataStore.saveApiKey("")
                    dataStore.saveThemeMode(ThemeMode.SYSTEM)
                    dataStore.saveReducedMotion(false)
                    dataStore.saveLanguage(AppLanguage.ENGLISH)
                    dataStore.updateReminderPreferences {
                        it.copy(enabled = false, ignoredCount = 0, isPausedDueToInactivity = false, lastReadingActivityAt = 0L)
                    }
                    dataStore.setOnboardingCompleted(true)
                    dataStore.setSampleSeeded(true)
                    dataStore.setHasSeenLeaderboardPrompt(true)
                    db.clearAllTables()
                    db.readingDao().insertReading(
                        ReadingEntity(
                            id = "char-select-reading",
                            title = "작업과 집중",
                            topic = "집중력",
                            level = TopikLevel.LEVEL_4.displayName,
                            passage = "작업을 천천히 진행합니다.",
                            createdAt = System.currentTimeMillis()
                        )
                    )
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
    fun tappingSingleKoreanSyllableHighlightsAndSavesExactFragmentWithoutWordSnapping() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("hero_reading_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("hero_reading_card").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("reader_paragraph_0").fetchSemanticsNodes().isNotEmpty()
        }

        val paragraphNode = composeRule.onNodeWithTag("reader_paragraph_0")
        val layoutResults = mutableListOf<TextLayoutResult>()
        paragraphNode.fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(layoutResults)
        val layout = layoutResults.first()
        val firstCharCenter = layout.getBoundingBox(0).center

        // Tap ONLY the first syllable '작' inside '작업을'
        paragraphNode.performTouchInput {
            click(Offset(firstCharCenter.x, firstCharCenter.y))
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("contextual_action_bubble").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("selection_handle_start").assertIsDisplayed()
        composeRule.onNodeWithTag("selection_handle_end").assertIsDisplayed()

        // Highlight '작' only and verify exact span style range [0, 1) (no word snapping to '작업을')
        composeRule.onNodeWithTag("bubble_action_highlight").performClick()
        composeRule.waitForIdle()

        val annotatedAfterHighlight = paragraphNode.fetchSemanticsNode().config[SemanticsProperties.Text].first()
        assertTrue(
            annotatedAfterHighlight.spanStyles.any { it.start == 0 && it.end == 1 }
        )

        // Re-fetch layout after SpanStyle split and tap second syllable '업' (index 1)
        val updatedLayoutResults = mutableListOf<TextLayoutResult>()
        paragraphNode.fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(updatedLayoutResults)
        val secondCharCenter = updatedLayoutResults.first().getBoundingBox(1).center
        paragraphNode.performTouchInput {
            click(Offset(secondCharCenter.x, secondCharCenter.y))
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("bubble_action_save").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("bubble_action_save").performClick()
        composeRule.waitForIdle()

        val savedWords = runBlocking(Dispatchers.IO) {
            db.vocabularyDao().getAllVocabulary().first()
        }
        assertEquals(1, savedWords.size)
        assertEquals("업", savedWords.first().word)
        assertEquals("작업을 천천히 진행합니다.", savedWords.first().example)
    }
}
