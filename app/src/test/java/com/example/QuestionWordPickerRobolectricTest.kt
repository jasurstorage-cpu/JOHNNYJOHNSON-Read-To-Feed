package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.TopikDatabase
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.repository.ReadingRepositoryImpl
import com.example.data.repository.VocabularyRepositoryImpl
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.repository.VocabularyFilter
import com.example.ui.common.annotateSavedWords
import com.example.ui.common.findInitialQuestionSelectionRange
import com.example.ui.history.HistoryDetailUiState
import com.example.ui.history.HistoryDetailViewModel
import com.example.ui.reader.ReaderQuizScreen
import com.example.ui.reader.ReaderUiState
import com.example.ui.reader.ReaderViewModel
import com.example.ui.review.SessionReviewViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h915dp")
class QuestionWordPickerRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `findInitialQuestionSelectionRange skips exam markers and annotateSavedWords highlights exact spans`() {
        val sentence = "다음 [ ㉮ ]에 들어갈 가장 알맞은 연결어는?"
        val range = findInitialQuestionSelectionRange(sentence)
        assertNotNull(range)
        assertEquals("다음", sentence.substring(range!!))

        val option = "㉠ 헌혈을 통해 역할을 다한다"
        val optionRange = findInitialQuestionSelectionRange(option)
        assertNotNull(optionRange)
        assertEquals("헌혈을", option.substring(optionRange!!))

        val highlighted = annotateSavedWords(
            parsed = AnnotatedString("가장 알맞은 헌혈 역할"),
            savedWords = setOf("가장 알맞은", "헌혈"),
            highlightBg = Color.Yellow
        )
        assertEquals(2, highlighted.spanStyles.size)
        assertEquals("가장 알맞은", highlighted.text.substring(highlighted.spanStyles[0].start, highlighted.spanStyles[0].end))
        assertEquals("헌혈", highlighted.text.substring(highlighted.spanStyles[1].start, highlighted.spanStyles[1].end))
    }

    @Test
    fun `ReaderQuizScreen long-press opens inline selection bar without breaking single-tap option selection`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val readingRepo = ReadingRepositoryImpl(
                readingDao = db.readingDao(),
                questionDao = db.questionDao(),
                userProgressDao = db.userProgressDao(),
                vocabularyDao = db.vocabularyDao(),
                geminiApiClient = TopikDataLocator.provideGeminiApiClient(context),
                studyStatsDao = db.studyStatsDao()
            )
            val vocabRepo = VocabularyRepositoryImpl(db.vocabularyDao())

            runBlocking {
                db.readingDao().insertReading(
                    ReadingEntity(
                        id = "r-qword",
                        title = "도시 환경",
                        topic = "환경",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "도시 녹지는 중요하다.",
                        createdAt = 1_000L
                    )
                )
                db.questionDao().insertQuestions(
                    listOf(
                        QuestionEntity(
                            id = "q-w1",
                            readingId = "r-qword",
                            type = TopikQuestionType.MAIN_IDEA.name,
                            text = "이 글의 중심 생각으로 알맞은 것은?",
                            options = listOf("녹지 확충", "교통 체증", "에너지 절약", "인구 감소"),
                            correctAnswer = 0,
                            explanation = "",
                            evidence = "도시 녹지는 중요하다."
                        )
                    )
                )
            }

            val readerVm = ReaderViewModel(
                readingId = "r-qword",
                readingRepository = readingRepo,
                vocabularyRepository = vocabRepo
            )
            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM) {
                    ReaderQuizScreen(
                        viewModel = readerVm,
                        onBackClick = {}
                    )
                }
            }

            // Expand quiz bottom sheet
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("quiz_sheet_handle").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("quiz_sheet_handle").performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("quiz_option_0").fetchSemanticsNodes().isNotEmpty()
            }

            // Old bookmark-plus icon button is completely removed
            assertTrue(composeRule.onAllNodesWithTag("quiz_save_word_btn").fetchSemanticsNodes().isEmpty())

            // Single tap on option still selects answer immediately
            composeRule.onNodeWithTag("quiz_option_0").performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                val state = readerVm.uiState.value as? ReaderUiState.Success
                state?.selectedAnswers?.get("q-w1") == 0
            }

            // Long-press on an answer option opens the compact inline selection bar
            composeRule.onNodeWithTag("quiz_option_0").performTouchInput { longClick() }
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("question_selection_bar").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("question_selection_handle_start").assertIsDisplayed()
            composeRule.onNodeWithTag("question_selection_handle_end").assertIsDisplayed()
            composeRule.onNodeWithTag("question_selection_save_btn").performClick()

            // Verify word is saved as NotTranslated with exact option sentence and toast shown
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("reader_word_save_feedback").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                runBlocking {
                    vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = "r-qword")).first().isNotEmpty()
                }
            }
            runBlocking {
                val saved = vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = "r-qword")).first()
                assertEquals(1, saved.size)
                assertEquals("녹지", saved.first().word)
                assertEquals("녹지 확충", saved.first().example)
                assertEquals(TranslationStatus.NotTranslated, saved.first().translationStatus)
                assertEquals("", saved.first().translation)
            }

            // Long-press on the question stem also opens the inline selection bar
            composeRule.onNodeWithTag("quiz_question_stem").performTouchInput { longClick() }
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("question_selection_bar").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("question_selection_close_btn").performClick()
        } finally {
            db.close()
        }
    }

    @Test
    fun `SessionReview and HistoryDetail detect newly saved question words for Agent 2 analysis`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val readingRepo = ReadingRepositoryImpl(
                readingDao = db.readingDao(),
                questionDao = db.questionDao(),
                userProgressDao = db.userProgressDao(),
                vocabularyDao = db.vocabularyDao(),
                geminiApiClient = TopikDataLocator.provideGeminiApiClient(context),
                studyStatsDao = db.studyStatsDao()
            )
            val vocabRepo = VocabularyRepositoryImpl(db.vocabularyDao())

            runBlocking {
                db.readingDao().insertReading(
                    ReadingEntity(
                        id = "r-analyzed",
                        title = "과학 기술",
                        topic = "과학",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "본문",
                        createdAt = 1_000L
                    )
                )
                db.questionDao().insertQuestions(
                    listOf(
                        QuestionEntity(
                            id = "q-a1",
                            readingId = "r-analyzed",
                            type = TopikQuestionType.MAIN_IDEA.name,
                            text = "중심 생각은?",
                            options = listOf("기술 발전", "문제 해결", "비용 증가", "시간 단축"),
                            correctAnswer = 0,
                            explanation = "이미 해설이 있습니다.",
                            evidence = "본문"
                        )
                    )
                )
            }

            // SessionReviewViewModel saves word and enables retry
            val reviewVm = SessionReviewViewModel(
                readingId = "r-analyzed",
                readingRepository = readingRepo,
                vocabularyRepository = vocabRepo,
                geminiApiClient = null
            )
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                !reviewVm.uiState.value.isInitialLoading
            }
            assertFalse(reviewVm.uiState.value.canRetryAnalysis)

            reviewVm.saveWordFromQuestion("기술 발전", "기술 발전")
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                reviewVm.uiState.value.sessionVocabulary.isNotEmpty()
            }
            val updatedReview = reviewVm.uiState.value
            assertTrue(updatedReview.canRetryAnalysis)
            assertEquals("기술 발전", updatedReview.sessionVocabulary.first().word)
            assertEquals("기술 발전", updatedReview.sessionVocabulary.first().example)
            assertEquals(TranslationStatus.NotTranslated, updatedReview.sessionVocabulary.first().translationStatus)

            // HistoryDetailViewModel flips needsAgent2Analysis = true even when explanations already exist
            val historyVm = HistoryDetailViewModel(
                readingId = "r-analyzed",
                readingRepository = readingRepo,
                vocabularyRepository = vocabRepo,
                geminiApiClient = null
            )
            val collectorJob = CoroutineScope(Dispatchers.Unconfined).launch {
                historyVm.uiState.collect {}
            }
            try {
                composeRule.waitUntil(5_000L) {
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                    val state = historyVm.uiState.value as? HistoryDetailUiState.Ready
                    state != null && state.savedVocabulary.isNotEmpty()
                }
                val readyState = historyVm.uiState.value as HistoryDetailUiState.Ready
                assertTrue(readyState.needsAgent2Analysis)
            } finally {
                collectorJob.cancel()
            }
        } finally {
            db.close()
        }
    }
}
