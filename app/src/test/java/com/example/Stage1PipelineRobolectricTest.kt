package com.example

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.TopikDatabase
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.dto.GeminiCandidate
import com.example.data.remote.dto.GeminiContentResponse
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiPartResponse
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.repository.VocabularyFilter
import com.example.ui.create.CreateReadingError
import com.example.ui.create.CreateReadingViewModel
import com.example.ui.reader.ReaderUiState
import com.example.ui.reader.ReaderViewModel
import com.example.ui.review.SessionReviewViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import retrofit2.Response
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Stage1PipelineRobolectricTest {

    @After
    fun cleanupDatabase() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    @Test
    fun `MIGRATION_2_3 backfills totalCookies and pendingSeconds from totalStudySeconds`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `readings` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `topic` TEXT NOT NULL,
                        `level` TEXT NOT NULL,
                        `passage` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `isSample` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_stats` (
                        `id` INTEGER NOT NULL,
                        `totalStudySeconds` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        try {
            val db = helper.writableDatabase
            val values = ContentValues().apply {
                put("id", 1)
                put("totalStudySeconds", 195L) // 3 full minutes (cookies) + 15 pending seconds
                put("updatedAt", 1_700_000_000_000L)
            }
            db.insert("study_stats", SQLiteDatabase.CONFLICT_REPLACE, values)

            TopikDatabase.MIGRATION_2_3.migrate(db)

            db.query("SELECT totalStudySeconds, totalCookies, pendingSeconds FROM study_stats WHERE id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(195L, cursor.getLong(0))
                assertEquals(3, cursor.getInt(1))
                assertEquals(15L, cursor.getLong(2))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `GeminiApiClient uses 2-agent models, skips thought parts, retries HTTP 503 once, and uses header key`() = runBlocking {
        val capturedCalls = mutableListOf<Triple<String, String, GeminiGenerateRequest>>()
        var agent1Attempt = 0
        val validAgent1Payload = """
            {
              "title": "도시의 녹지 공간",
              "topic": "환경",
              "level": "4급",
              "passage": "현대 도시에서 공원은 매우 중요하다.",
              "questions": [${
            TopikQuestionType.entries.joinToString(",") { type ->
                """
                {
                  "type": "${type.name}",
                  "text": "질문 ${type.name}",
                  "options": ["선택1", "선택2", "선택3", "선택4"],
                  "correctAnswer": 0,
                  "evidence": "공원"
                }
                """.trimIndent()
            }
        }]
            }
        """.trimIndent()

        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                capturedCalls.add(Triple(model, apiKey, request))
                val isAgent1 = request.generationConfig?.maxOutputTokens == 8192
                return if (isAgent1) {
                    agent1Attempt++
                    if (model == "gemini-2.5-flash") {
                        Response.error(503, "Busy".toResponseBody("text/plain".toMediaType()))
                    } else {
                        Response.success(
                            GeminiGenerateResponse(
                                candidates = listOf(
                                    GeminiCandidate(
                                        content = GeminiContentResponse(
                                            parts = listOf(
                                                GeminiPartResponse(text = "Thinking...", thought = true),
                                                GeminiPartResponse(text = validAgent1Payload, thought = false)
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    }
                } else {
                    Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContentResponse(
                                        parts = listOf(
                                            GeminiPartResponse(text = "Thinking...", thought = true),
                                            GeminiPartResponse(
                                                text = """
                                                {
                                                  "score": 1,
                                                  "questionAnalyses": [
                                                    {"questionId": 1, "isCorrect": true, "explanation": "Правильный вариант подтверждается текстом."}
                                                  ],
                                                  "vocabularyList": [
                                                    {"term": "녹지", "partOfSpeech": "сущ.", "translation": "зелёная зона", "transcription": "nokji", "example": "도시의 녹지"}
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
        }

        val client = GeminiApiClient(
            apiKeyDataStore = null,
            apiKey = "test-header-key",
            customApiService = fakeService,
            fallbackDelayMs = 0L
        )

        val agent1Result = client.generateTopikReading("환경", TopikLevel.LEVEL_4)
        assertTrue(agent1Result.isSuccess)
        assertEquals(2, agent1Attempt) // 1 transient 503 on primary + fallback to gemini-2.5-flash-lite
        val firstCall = capturedCalls[0]
        val secondCall = capturedCalls[1]
        assertEquals("gemini-2.5-flash", firstCall.first)
        assertEquals("gemini-2.5-flash-lite", secondCall.first)
        assertEquals("test-header-key", firstCall.second)
        assertEquals(8192, firstCall.third.generationConfig?.maxOutputTokens)
        assertEquals(null, firstCall.third.generationConfig?.thinkingConfig?.thinkingLevel)
        assertEquals(1024, firstCall.third.generationConfig?.thinkingConfig?.thinkingBudget)

        val agent2Result = client.analyzeSessionWithAgent2(
            score = 1,
            preGradedQuestions = listOf(
                com.example.data.remote.ai.Agent2QuestionInput(1, "질문", "선택1", "선택1", true)
            ),
            highlightedWords = listOf("녹지" to "도시의 녹지"),
            targetLanguage = AppLanguage.RUSSIAN
        )
        assertTrue(agent2Result.isSuccess)
        val agent2Call = capturedCalls.last()
        assertEquals("gemini-2.5-flash-lite", agent2Call.first)
        assertEquals("test-header-key", agent2Call.second)
        assertEquals("зелёная зона", agent2Result.getOrThrow().vocabularyList.first().translation)
    }

    @Test
    fun `ReaderViewModel preserves previously saved Room answers when adding new answers`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)
        val readingId = "reader-merge-test"

        db.readingDao().insertReading(
            ReadingEntity(
                id = readingId,
                title = "테스트 글",
                topic = "테스트",
                level = TopikLevel.LEVEL_4.displayName,
                passage = "본문 문장입니다.",
                createdAt = 1_000L
            )
        )
        db.questionDao().insertQuestions(
            listOf(
                QuestionEntity(
                    id = "$readingId-q1",
                    readingId = readingId,
                    type = TopikQuestionType.MAIN_IDEA.name,
                    text = "질문 1",
                    options = listOf("1", "2", "3", "4"),
                    correctAnswer = 0,
                    explanation = "",
                    evidence = "근거"
                ),
                QuestionEntity(
                    id = "$readingId-q2",
                    readingId = readingId,
                    type = TopikQuestionType.DETAIL_MATCH.name,
                    text = "질문 2",
                    options = listOf("1", "2", "3", "4"),
                    correctAnswer = 2,
                    explanation = "",
                    evidence = "근거"
                )
            )
        )
        db.userProgressDao().insertOrUpdateProgress(
            UserProgressEntity(
                readingId = readingId,
                answers = mapOf("$readingId-q1" to 0),
                score = 1,
                completedAt = 2_000L
            )
        )

        val vm = ReaderViewModel(
            readingId = readingId,
            readingRepository = readingRepo,
            vocabularyRepository = vocabRepo
        )
        val collectorJob = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            vm.uiState.collect { }
        }
        try {
            repeat(60) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                if (vm.uiState.value is ReaderUiState.Success) return@repeat
                delay(25L)
            }
            val readyState = vm.uiState.value as ReaderUiState.Success
            assertEquals(mapOf("$readingId-q1" to 0), readyState.selectedAnswers)

            vm.selectAnswer("$readingId-q2", 2)
            var saved: Map<String, Int> = emptyMap()
            repeat(60) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                saved = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    db.userProgressDao().getProgressByReadingId(readingId).first()?.answers.orEmpty()
                }
                if (saved.size == 2) return@repeat
                delay(25L)
            }
            assertEquals(mapOf("$readingId-q1" to 0, "$readingId-q2" to 2), saved)
            val finalScore = kotlinx.coroutines.withContext(Dispatchers.IO) {
                db.userProgressDao().getProgressByReadingId(readingId).first()?.score
            }
            assertEquals(2, finalScore)
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun `CreateReadingViewModel clears errors on level select, maps timeout, and cancels in-flight job`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)

        var shouldTimeout = true
        val stubService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                if (shouldTimeout) {
                    throw SocketTimeoutException("timeout")
                }
                delay(5_000L)
                return Response.error(500, "unused".toResponseBody("text/plain".toMediaType()))
            }
        }
        // Test timeout mapping directly via a client failing twice with SocketTimeoutException
        val client = GeminiApiClient(
            apiKey = "valid-test-key",
            customApiService = stubService
        )
        val repo = com.example.data.repository.ReadingRepositoryImpl(
            readingDao = db.readingDao(),
            questionDao = db.questionDao(),
            userProgressDao = db.userProgressDao(),
            vocabularyDao = db.vocabularyDao(),
            geminiApiClient = client,
            studyStatsDao = db.studyStatsDao()
        )

        val vm = CreateReadingViewModel(readingRepository = repo)
        vm.generateReading { }
        repeat(80) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            if (!vm.uiState.value.isGenerating && vm.uiState.value.error != null) return@repeat
            delay(50L)
        }
        assertEquals(CreateReadingError.Timeout, vm.uiState.value.error)

        // Level selection clears error
        vm.onLevelSelected(TopikLevel.LEVEL_5_6)
        assertNull(vm.uiState.value.error)
        assertEquals(TopikLevel.LEVEL_5_6, vm.uiState.value.selectedLevel)

        // Cancelling resets isGenerating immediately without leaving stale error
        shouldTimeout = false
        vm.generateReading { }
        repeat(10) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(20L, TimeUnit.MILLISECONDS)
            if (vm.uiState.value.isGenerating) return@repeat
            delay(10L)
        }
        assertTrue(vm.uiState.value.isGenerating)
        vm.cancelGeneration()
        assertFalse(vm.uiState.value.isGenerating)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `SessionReviewViewModel runs Agent 2 batch once, persists explanations & vocab updates, and supports offline retry`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)
        val readingId = "review-batch-test"

        db.readingDao().insertReading(
            ReadingEntity(
                id = readingId,
                title = "세션 테스트",
                topic = "테스트",
                level = TopikLevel.LEVEL_4.displayName,
                passage = "한국어 지문입니다.",
                createdAt = 1_000L
            )
        )
        db.questionDao().insertQuestions(
            listOf(
                QuestionEntity(
                    id = "$readingId-q1",
                    readingId = readingId,
                    type = TopikQuestionType.MAIN_IDEA.name,
                    text = "질문 1",
                    options = listOf("정답", "오답1", "오답2", "오답3"),
                    correctAnswer = 0,
                    explanation = "",
                    evidence = "근거"
                )
            )
        )
        db.userProgressDao().insertOrUpdateProgress(
            UserProgressEntity(
                readingId = readingId,
                answers = mapOf("$readingId-q1" to 0),
                score = 1,
                completedAt = 2_000L
            )
        )
        vocabRepo.saveVocabulary(
            com.example.domain.model.Vocabulary(
                id = "vocab-single-row",
                word = "지문",
                translation = "",
                transcription = "",
                example = "한국어 지문입니다.",
                exampleTranslation = "",
                translationStatus = TranslationStatus.NotTranslated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )

        var failNetwork = true
        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                if (failNetwork) {
                    return Response.error(500, "Offline".toResponseBody("text/plain".toMediaType()))
                }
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
                                                {"questionId": 1, "isCorrect": true, "explanation": "First option directly matches the passage."}
                                              ],
                                              "vocabularyList": [
                                                {"term": "지문", "partOfSpeech": "noun", "translation": "reading passage", "transcription": "jimun", "example": "한국어 지문입니다."}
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

        val client = GeminiApiClient(apiKey = "valid-test-key", customApiService = fakeService)
        val vm = SessionReviewViewModel(
            readingId = readingId,
            readingRepository = readingRepo,
            vocabularyRepository = vocabRepo,
            geminiApiClient = client,
            languageFlow = flowOf(AppLanguage.ENGLISH)
        )

        // 1. Offline/failure still surfaces score immediately and sets canRetryAnalysis = true
        repeat(40) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            val s = vm.uiState.value
            if (!s.isInitialLoading && !s.isAnalyzingSession && s.canRetryAnalysis) return@repeat
            delay(25L)
        }
        val offlineState = vm.uiState.value
        assertEquals(1, offlineState.correctCount)
        assertTrue(offlineState.canRetryAnalysis)

        // 2. Retry once online -> persists explanation and updates existing vocab row without duplicating
        failNetwork = false
        vm.retrySessionAnalysis()
        repeat(40) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            val s = vm.uiState.value
            if (!s.isAnalyzingSession && !s.canRetryAnalysis && s.questions.firstOrNull()?.explanation?.isNotBlank() == true) {
                return@repeat
            }
            delay(25L)
        }
        val onlineState = vm.uiState.value
        assertFalse(onlineState.canRetryAnalysis)
        assertEquals("First option directly matches the passage.", onlineState.questions.first().explanation)

        val persistedQuestion = db.questionDao().getQuestionsByReadingId(readingId).first().first()
        assertEquals("First option directly matches the passage.", persistedQuestion.explanation)

        val persistedVocab = vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = readingId)).first()
        assertEquals(1, persistedVocab.size) // No duplicate rows created!
        assertEquals("vocab-single-row", persistedVocab.first().id)
        assertEquals("reading passage", persistedVocab.first().translation)
        assertEquals("jimun", persistedVocab.first().transcription)
        assertEquals(TranslationStatus.Translated, persistedVocab.first().translationStatus)
    }
}
