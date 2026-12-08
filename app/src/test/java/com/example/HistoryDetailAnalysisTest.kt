package com.example

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.dto.GeminiCandidate
import com.example.data.remote.dto.GeminiContentResponse
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiPartResponse
import com.example.domain.model.TopikLevel
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.ui.history.HistoryAnalysisError
import com.example.ui.history.HistoryDetailUiState
import com.example.ui.history.HistoryDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import retrofit2.Response
import java.util.UUID
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryDetailAnalysisTest {

    private fun awaitUiState(
        viewModel: HistoryDetailViewModel,
        maxSteps: Int = 80,
        predicate: (HistoryDetailUiState) -> Boolean
    ): HistoryDetailUiState {
        repeat(maxSteps) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            val current = viewModel.uiState.value
            if (predicate(current)) return current
            Thread.sleep(25L)
        }
        return viewModel.uiState.value
    }

    @Test
    fun `on-demand Agent 2 runs once, persists explanations and vocabulary, and blocks second run`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)
        val readingId = "hist-ondemand-${UUID.randomUUID()}"

        db.readingDao().insertReading(
            ReadingEntity(
                id = readingId,
                title = "오프라인 글",
                level = TopikLevel.LEVEL_4.name,
                topic = "기술",
                passage = "컴퓨터를 사용하여 문서를 작성한다.",
                createdAt = System.currentTimeMillis()
            )
        )
        db.questionDao().insertQuestions(
            listOf(
                QuestionEntity(
                    id = "$readingId-q1",
                    readingId = readingId,
                    type = "MAIN_IDEA",
                    text = "이 글의 중심 생각은?",
                    options = listOf("선택1", "선택2", "선택3", "선택4"),
                    correctAnswer = 0,
                    explanation = "",
                    evidence = "컴퓨터를 사용하여"
                )
            )
        )
        db.userProgressDao().insertOrUpdateProgress(
            UserProgressEntity(
                readingId = readingId,
                answers = mapOf("$readingId-q1" to 0),
                score = 1,
                completedAt = System.currentTimeMillis()
            )
        )
        vocabRepo.saveVocabulary(
            Vocabulary(
                id = "$readingId-v1",
                word = "사용하여",
                translation = "",
                transcription = "",
                example = "컴퓨터를 사용하여 문서를 작성한다.",
                exampleTranslation = "",
                translationStatus = TranslationStatus.NotTranslated,
                sourceReadingId = readingId
            )
        )

        var apiCalls = 0
        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                apiCalls++
                return Response.success(
                    GeminiGenerateResponse(
                        candidates = listOf(
                            GeminiCandidate(
                                content = GeminiContentResponse(
                                    parts = listOf(
                                        GeminiPartResponse(
                                            text = """
                                            {
                                              "score": 1,
                                              "questionAnalyses": [
                                                {"questionId": 1, "isCorrect": true, "explanation": "Верный ответ подтверждён текстом."}
                                              ],
                                              "vocabularyList": [
                                                {
                                                  "term": "사용하여",
                                                  "canonicalWord": "사용하다",
                                                  "entryType": "word",
                                                  "partOfSpeech": "глагол",
                                                  "translation": "использовать",
                                                  "transcription": "sayonghada",
                                                  "example": "컴퓨터를 사용하여 문서를 작성한다."
                                                }
                                              ]
                                            }
                                            """.trimIndent(),
                                            thought = false
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            }
        }

        val viewModel = HistoryDetailViewModel(
            readingId = readingId,
            readingRepository = readingRepo,
            vocabularyRepository = vocabRepo,
            geminiApiClient = GeminiApiClient(
                apiKey = "test-key",
                customApiService = fakeService,
                fallbackDelayMs = 0L
            ),
            languageFlow = flowOf(AppLanguage.RUSSIAN)
        )

        val collectorJob = launch(Dispatchers.Default) { viewModel.uiState.collect {} }
        try {
            val initial = awaitUiState(viewModel) { it is HistoryDetailUiState.Ready } as HistoryDetailUiState.Ready
            assertTrue(initial.needsAgent2Analysis)

            viewModel.runOnDemandAgent2Analysis()

            val analyzed = awaitUiState(viewModel) {
                it is HistoryDetailUiState.Ready &&
                    !it.needsAgent2Analysis &&
                    !it.isAnalyzing &&
                    it.savedVocabulary.firstOrNull()?.word == "사용하다"
            } as HistoryDetailUiState.Ready

            assertEquals(1, apiCalls)
            assertFalse(analyzed.needsAgent2Analysis)
            assertEquals("Верный ответ подтверждён текстом.", analyzed.questions.first().explanation)
            assertEquals("사용하다", analyzed.savedVocabulary.first().word)
            assertEquals("использовать", analyzed.savedVocabulary.first().translation)

            // Second call must be strictly blocked by one-time guard
            viewModel.runOnDemandAgent2Analysis()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(150L, TimeUnit.MILLISECONDS)
            Thread.sleep(50L)
            assertEquals(1, apiCalls)
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun `on-demand Agent 2 surfaces busy error when all fallback models fail`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)
        val readingId = "hist-busy-${UUID.randomUUID()}"

        db.readingDao().insertReading(
            ReadingEntity(
                id = readingId,
                title = "오프라인 글 2",
                level = TopikLevel.LEVEL_3.name,
                topic = "문화",
                passage = "테스트 지문.",
                createdAt = System.currentTimeMillis()
            )
        )
        db.questionDao().insertQuestions(
            listOf(
                QuestionEntity(
                    id = "$readingId-q1",
                    readingId = readingId,
                    type = "MAIN_IDEA",
                    text = "질문?",
                    options = listOf("1", "2", "3", "4"),
                    correctAnswer = 0,
                    explanation = "",
                    evidence = ""
                )
            )
        )

        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> =
                Response.error(503, "Busy".toResponseBody("text/plain".toMediaType()))
        }

        val viewModel = HistoryDetailViewModel(
            readingId = readingId,
            readingRepository = readingRepo,
            vocabularyRepository = vocabRepo,
            geminiApiClient = GeminiApiClient(
                apiKey = "test-key",
                customApiService = fakeService,
                fallbackDelayMs = 0L
            )
        )

        val collectorJob = launch(Dispatchers.Default) { viewModel.uiState.collect {} }
        try {
            awaitUiState(viewModel) { it is HistoryDetailUiState.Ready }

            viewModel.runOnDemandAgent2Analysis()

            val errored = awaitUiState(viewModel) {
                it is HistoryDetailUiState.Ready && it.analysisError != null && !it.isAnalyzing
            } as HistoryDetailUiState.Ready

            assertTrue(errored.needsAgent2Analysis)
            assertEquals(HistoryAnalysisError.BUSY, errored.analysisError)
        } finally {
            collectorJob.cancel()
        }
    }
}
