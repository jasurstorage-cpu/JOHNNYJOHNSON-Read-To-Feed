package com.example

import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.ai.VocabularyProcessorServiceImpl
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.client.GeminiHttpException
import com.example.data.remote.dto.GeminiCandidate
import com.example.data.remote.dto.GeminiContentResponse
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiPartResponse
import com.example.domain.model.TopikLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GeminiModelFallbackTest {

    private fun successResponse(jsonText: String): Response<GeminiGenerateResponse> =
        Response.success(
            GeminiGenerateResponse(
                candidates = listOf(
                    GeminiCandidate(
                        content = GeminiContentResponse(
                            parts = listOf(GeminiPartResponse(text = jsonText, thought = false))
                        )
                    )
                )
            )
        )

    private val agent2ValidJson = """
        {
          "score": 1,
          "questionAnalyses": [
            {"questionId": 1, "isCorrect": true, "explanation": "Correct."}
          ],
          "vocabularyList": [
            {"term": "사용하여", "canonicalWord": "사용하다", "entryType": "word", "partOfSpeech": "verb", "translation": "to use", "transcription": "sayonghada", "example": "컴퓨터를 사용하여."}
          ]
        }
    """.trimIndent()

    @Test
    fun `Agent 2 falls back sequentially on SocketTimeoutException and HTTP 503`() = runBlocking {
        val triedModels = mutableListOf<String>()
        val switchedTo = mutableListOf<String>()
        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                triedModels.add(model)
                return when (model) {
                    "gemini-3.5-flash-lite" -> throw SocketTimeoutException("read timeout")
                    "gemini-3.1-flash-lite" -> Response.error(503, "Busy".toResponseBody("text/plain".toMediaType()))
                    "gemini-3.6-flash" -> successResponse(agent2ValidJson)
                    else -> error("Unexpected model $model")
                }
            }
        }

        val client = GeminiApiClient(
            apiKey = "test-key",
            customApiService = fakeService,
            fallbackDelayMs = 0L
        )
        val result = client.analyzeSessionWithAgent2(
            score = 1,
            preGradedQuestions = listOf(Agent2QuestionInput(1, "Q", "A", "A", true)),
            highlightedWords = listOf("사용하여" to "컴퓨터를 사용하여."),
            targetLanguage = AppLanguage.ENGLISH,
            onModelFallback = { switchedTo.add(it) }
        )

        assertTrue(result.isSuccess)
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.6-flash"),
            triedModels
        )
        assertEquals(listOf("gemini-3.1-flash-lite", "gemini-3.6-flash"), switchedTo)
    }

    @Test
    fun `Agent 1 returns failure only after exhausting all fallback models`() = runBlocking {
        val triedModels = mutableListOf<String>()
        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                triedModels.add(model)
                return when (model) {
                    "gemini-3.8-flash" -> Response.error(503, "Busy".toResponseBody("text/plain".toMediaType()))
                    "gemini-3.6-flash" -> Response.error(429, "Rate".toResponseBody("text/plain".toMediaType()))
                    "gemini-3.5-flash-lite" -> Response.error(503, "Still busy".toResponseBody("text/plain".toMediaType()))
                    else -> error("Unexpected model $model")
                }
            }
        }

        val client = GeminiApiClient(
            apiKey = "test-key",
            customApiService = fakeService,
            fallbackDelayMs = 0L
        )
        val result = client.generateTopikReading("환경", TopikLevel.LEVEL_4)

        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue(ex is GeminiHttpException && ex.statusCode == 503)
        assertEquals(
            listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite"),
            triedModels
        )
    }

    @Test
    fun `TimeoutCancellationException triggers fallback while CancellationException rethrows immediately`() = runBlocking {
        val timeoutModels = mutableListOf<String>()
        val timeoutService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                timeoutModels.add(model)
                if (model == "gemini-3.5-flash-lite") {
                    withTimeout(1L) { delay(50L) }
                }
                return successResponse(agent2ValidJson)
            }
        }

        val timeoutClient = GeminiApiClient(
            apiKey = "test-key",
            customApiService = timeoutService,
            fallbackDelayMs = 0L
        )
        val timeoutResult = timeoutClient.analyzeSessionWithAgent2(
            score = 1,
            preGradedQuestions = listOf(Agent2QuestionInput(1, "Q", "A", "A", true)),
            highlightedWords = emptyList()
        )
        assertTrue(timeoutResult.isSuccess)
        assertEquals(listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite"), timeoutModels)

        val cancelledModels = mutableListOf<String>()
        val cancelService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                cancelledModels.add(model)
                throw CancellationException("user cancelled")
            }
        }
        val cancelClient = GeminiApiClient(
            apiKey = "test-key",
            customApiService = cancelService,
            fallbackDelayMs = 0L
        )
        try {
            cancelClient.analyzeSessionWithAgent2(
                score = 1,
                preGradedQuestions = emptyList(),
                highlightedWords = emptyList()
            )
            fail("Expected CancellationException to be rethrown")
        } catch (_: CancellationException) {
            assertEquals(listOf("gemini-3.5-flash-lite"), cancelledModels)
        }
    }

    @Test
    fun `VocabularyProcessorServiceImpl falls back across Agent 2 model chain`() = runBlocking {
        val triedModels = mutableListOf<String>()
        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                triedModels.add(model)
                return when (model) {
                    "gemini-3.5-flash-lite" -> Response.error(503, "Busy".toResponseBody("text/plain".toMediaType()))
                    "gemini-3.1-flash-lite" -> Response.error(429, "Quota".toResponseBody("text/plain".toMediaType()))
                    "gemini-3.6-flash" -> successResponse(
                        """
                        {
                          "word": "사용하여",
                          "canonicalWord": "사용하다",
                          "entryType": "word",
                          "translation": "to use",
                          "transcription": "sayonghada",
                          "example": "컴퓨터를 사용하여",
                          "exampleTranslation": "using a computer"
                        }
                        """.trimIndent()
                    )
                    else -> error("Unexpected model $model")
                }
            }
        }

        val processor = VocabularyProcessorServiceImpl(
            apiService = fakeService,
            apiKey = "test-key",
            fallbackDelayMs = 0L
        )
        val result = processor.processWord("사용하여", "컴퓨터를 사용하여", "r-1")

        assertTrue(result.isSuccess)
        assertEquals("사용하다", result.getOrThrow().word)
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.6-flash"),
            triedModels
        )
    }
}
