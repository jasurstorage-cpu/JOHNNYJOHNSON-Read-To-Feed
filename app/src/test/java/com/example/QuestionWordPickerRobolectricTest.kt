package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.TopikDatabase
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.repository.ReadingRepositoryImpl
import com.example.data.repository.VocabularyRepositoryImpl
import com.example.domain.model.Question
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.repository.VocabularyFilter
import com.example.ui.common.extractQuestionWordTokens
import com.example.ui.history.HistoryDetailUiState
import com.example.ui.history.HistoryDetailViewModel
import com.example.ui.reader.ReaderQuizScreen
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
    fun `extractQuestionWordTokens strips markup and exam markers and keeps exact context`() {
        val question = Question(
            id = "q-1",
            readingId = "r-1",
            type = TopikQuestionType.GRAMMAR_AND_EXPRESSION,
            text = "다음 [ ㉮ ]에 들어갈 <u>적절한</u> 연결어는? (가) 환경 보호",
            options = listOf("그러나", "환경 정책을", "㉠ 따라서", "심각한 문제"),
            correctAnswer = 0,
            explanation = "",
            evidence = ""
        )

        val (stemTokens, optionTokens) = extractQuestionWordTokens(question)
        val stemWords = stemTokens.map { it.word }
        val optionWords = optionTokens.map { it.word }

        assertTrue(stemWords.contains("적절한"))
        assertTrue(stemWords.contains("연결어는"))
        assertTrue(stemWords.contains("환경"))
        assertFalse(stemWords.any { it.contains("㉮") || it == "가" })

        val contextForStem = stemTokens.first { it.word == "적절한" }.contextSentence
        assertEquals("다음 [ ㉮ ]에 들어갈 적절한 연결어는? (가) 환경 보호", contextForStem)

        // Deduplicated across stem & options ("환경" already in stem)
        assertFalse(optionWords.contains("환경"))
        assertTrue(optionWords.contains("그러나"))
        assertTrue(optionWords.contains("정책을"))
        assertEquals("환경 정책을", optionTokens.first { it.word == "정책을" }.contextSentence)
        assertFalse(optionWords.any { it.contains("㉠") })
    }

    @Test
    fun `ReaderQuizScreen saves question words silently without breaking option selection`() {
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

            // Single tap on option still selects answer
            composeRule.onNodeWithTag("quiz_option_0").performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                val state = readerVm.uiState.value as? com.example.ui.reader.ReaderUiState.Success
                state?.selectedAnswers?.get("q-w1") == 0
            }

            // Open Save Word picker and tap a word from an option
            composeRule.onNodeWithTag("quiz_save_word_btn").performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("question_word_picker_dialog").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.mainClock.advanceTimeBy(400L)
            composeRule.mainClock.autoAdvance = false
            composeRule.onNodeWithTag("question_word_chip_opt_확충").performClick()
            composeRule.mainClock.advanceTimeBy(200L)
            composeRule.onNodeWithTag("question_word_saved_badge").assertIsDisplayed()
            composeRule.mainClock.autoAdvance = true

            // Verify duplicate tap does not insert duplicate rows and saved entry is NotTranslated
            composeRule.onNodeWithTag("question_word_chip_opt_확충").performClick()
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                runBlocking {
                    vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = "r-qword")).first().isNotEmpty()
                }
            }
            runBlocking {
                val saved = vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = "r-qword")).first()
                assertEquals(1, saved.size)
                assertEquals("확충", saved.first().word)
                assertEquals("녹지 확충", saved.first().example)
                assertEquals(TranslationStatus.NotTranslated, saved.first().translationStatus)
                assertEquals("", saved.first().translation)
            }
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

            reviewVm.saveWordFromQuestion("발전", "기술 발전")
            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                reviewVm.uiState.value.sessionVocabulary.isNotEmpty()
            }
            val updatedReview = reviewVm.uiState.value
            assertTrue(updatedReview.canRetryAnalysis)
            assertEquals("발전", updatedReview.sessionVocabulary.first().word)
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
