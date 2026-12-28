package com.example.data.remote.client

import android.util.Log
import com.example.BuildConfig
import com.example.data.SharedJsonProvider
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.ai.Agent2SessionAnalysisResponse
import com.example.data.remote.ai.Agent2VocabularyInput
import com.example.data.remote.ai.PromptConstants
import com.example.data.remote.ai.TopikReadingValidator
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.dto.GeminiContent
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiGenerationConfig
import com.example.data.remote.dto.GeminiPart
import com.example.data.remote.dto.GeminiThinkingConfig
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel
import com.example.domain.model.Vocabulary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Converter
import retrofit2.Response
import retrofit2.Retrofit
import java.lang.reflect.Type
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class MissingApiKeyException : IllegalStateException(
    "Gemini API key is missing. Please configure it in Settings."
)

class GeminiHttpException(
    val statusCode: Int,
    message: String = "Gemini API error (HTTP $statusCode)"
) : IllegalStateException(message)

/**
 * Network client for the 2-Agent Gemini architecture with automatic multi-model fallback:
 * - Agent 1 (`gemini-3.8-flash` -> `gemini-4-hydrogen` -> `gemini-3.5-flash-lite`, `thinkingLevel = "low"`, 8192 max tokens): TOPIK reading + 10 questions
 * - Agent 2 (`gemini-3.5-flash-lite` -> `gemini-3.1-flash-lite` -> `gemini-3.8-flash`, `thinkingLevel = "minimal"`): post-quiz academic explanations + batch word translations
 */
class GeminiApiClient(
    private val apiKeyDataStore: ApiKeyDataStore? = null,
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val validator: TopikReadingValidator = TopikReadingValidator(),
    private val customApiService: GeminiApiService? = null,
    private val fallbackDelayMs: Long = FALLBACK_DELAY_MS
) {
    private val tag = "GeminiApiClient"

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .addDebugHttpLogging()
            .build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(KotlinxJsonConverterFactory(SharedJsonProvider.json))
            .build()
    }

    private val apiService: GeminiApiService by lazy {
        customApiService ?: retrofit.create(GeminiApiService::class.java)
    }

    /**
     * Agent 1: Generates a Korean reading passage (600-900 chars) and 10 TOPIK questions.
     */
    suspend fun generateTopikReading(
        topic: String,
        level: TopikLevel,
        onModelFallback: ((nextModel: String) -> Unit)? = null
    ): Result<Pair<ReadingWithQuestions, List<Vocabulary>>> = withContext(Dispatchers.IO) {
        val effectiveApiKey = resolveEffectiveApiKey()
            ?: return@withContext Result.failure(MissingApiKeyException())

        try {
            val prompt = buildPrompt(topic, level)
            val baseRequest = GeminiGenerateRequest(
                contents = listOf(
                    GeminiContent(
                        parts = listOf(GeminiPart(text = prompt))
                    )
                ),
                systemInstruction = GeminiContent(
                    parts = listOf(GeminiPart(text = PromptConstants.buildAgent1SystemPrompt(level, topic)))
                ),
                generationConfig = GeminiGenerationConfig(
                    responseMimeType = "application/json",
                    temperature = 0.35,
                    maxOutputTokens = AGENT_1_MAX_OUTPUT_TOKENS,
                    thinkingConfig = GeminiThinkingConfig(thinkingLevel = AGENT_1_THINKING_LEVEL)
                )
            )

            Log.d(tag, "Sending Agent 1 request -> chain=$AGENT_1_FALLBACK_MODELS, level=${level.displayName}, topic=$topic")
            val (usedModel, response) = executeWithModelFallback(
                agentLabel = "Agent 1",
                models = AGENT_1_FALLBACK_MODELS,
                onModelFallback = onModelFallback
            ) { model, stripThinking ->
                val modelThinkingConfig = if (stripThinking) {
                    null
                } else {
                    thinkingConfigForModel(model, baseRequest.generationConfig?.thinkingConfig)
                }
                val perModelRequest = baseRequest.copy(
                    generationConfig = baseRequest.generationConfig?.copy(
                        thinkingConfig = modelThinkingConfig
                    )
                )
                val hadThinking = modelThinkingConfig != null
                apiService.generateContent(
                    model = model,
                    apiKey = effectiveApiKey,
                    request = perModelRequest
                ) to hadThinking
            }
            Log.d(tag, "Agent 1 response received -> model=$usedModel, HTTP ${response.code()}, isSuccessful=${response.isSuccessful}")

            if (!response.isSuccessful) {
                if (BuildConfig.DEBUG) {
                    val errorBody = response.errorBody()?.string().orEmpty().take(500)
                    Log.e(tag, "Agent 1 API error model=$usedModel HTTP ${response.code()}: $errorBody")
                } else {
                    Log.e(tag, "Agent 1 API error model=$usedModel HTTP ${response.code()}")
                }
                return@withContext Result.failure(GeminiHttpException(response.code()))
            }

            val rawJsonText = response.body()?.firstAnswerText()
            if (rawJsonText.isNullOrBlank()) {
                Log.w(tag, "Agent 1 response text was empty (model=$usedModel).")
                return@withContext Result.failure(
                    IllegalStateException("Empty response from Gemini API")
                )
            }

            val cleanedJson = validator.cleanJsonFences(rawJsonText)
            val validated = validator.parseAndValidate(cleanedJson, level)
            if (validated.isFailure) {
                val error = validated.exceptionOrNull()
                Log.w(tag, "Validation failed (model=$usedModel): ${error?.message}")
                return@withContext Result.failure(
                    error ?: IllegalStateException("Invalid JSON response from Gemini API")
                )
            }

            Result.success(validated.getOrThrow() to emptyList())
        } catch (e: TimeoutCancellationException) {
            Log.e(tag, "All Agent 1 fallback models timed out.", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Network/Deserialization exception while calling Agent 1.", e)
            Result.failure(e)
        }
    }

    /**
     * Agent 2 (Post-Session Analyzer):
     * Accepts client-side pre-graded question data (isCorrect, score) and highlighted words,
     * calls `gemini-3.5-flash-lite` once in a single batch, and returns concise explanations
     * in [targetLanguage] plus batch-translated vocabulary.
     */
    suspend fun analyzeSessionWithAgent2(
        score: Int,
        preGradedQuestions: List<Agent2QuestionInput>,
        highlightedWords: List<Pair<String, String>>,
        targetLanguage: AppLanguage = AppLanguage.ENGLISH,
        onModelFallback: ((nextModel: String) -> Unit)? = null
    ): Result<Agent2SessionAnalysisResponse> = withContext(Dispatchers.IO) {
        val effectiveApiKey = resolveEffectiveApiKey()
            ?: return@withContext Result.failure(MissingApiKeyException())

        try {
            val jsonCodec = SharedJsonProvider.json
            val questionsJson = jsonCodec.encodeToString(
                ListSerializer(Agent2QuestionInput.serializer()),
                preGradedQuestions
            )
            val vocabText = if (highlightedWords.isEmpty()) {
                "[]"
            } else {
                val vocabInputs = highlightedWords.map { (word, contextSentence) ->
                    Agent2VocabularyInput(
                        term = word.trim(),
                        contextSentence = contextSentence.trim()
                    )
                }
                jsonCodec.encodeToString(
                    ListSerializer(Agent2VocabularyInput.serializer()),
                    vocabInputs
                )
            }

            val userPrompt = """
                Target explanation & translation language: ${targetLanguage.nativeDisplayName} (${targetLanguage.tag})
                Pre-calculated score: $score / ${preGradedQuestions.size}

                Pre-graded questions:
                $questionsJson

                Highlighted vocabulary (for each item, locate exact `term` inside its `contextSentence`; never invent words absent from `contextSentence`):
                $vocabText
            """.trimIndent()

            val request = GeminiGenerateRequest(
                contents = listOf(
                    GeminiContent(
                        parts = listOf(GeminiPart(text = userPrompt))
                    )
                ),
                systemInstruction = GeminiContent(
                    parts = listOf(GeminiPart(text = PromptConstants.buildAgent2SystemPrompt(targetLanguage)))
                ),
                generationConfig = GeminiGenerationConfig(
                    responseMimeType = "application/json",
                    temperature = 0.25,
                    thinkingConfig = GeminiThinkingConfig(thinkingLevel = AGENT_2_THINKING_LEVEL)
                )
            )

            Log.d(
                tag,
                "Sending Agent 2 request -> chain=$AGENT_2_FALLBACK_MODELS, lang=${targetLanguage.tag}, score=$score/${preGradedQuestions.size}, words=${highlightedWords.size}"
            )
            val (usedModel, response) = executeWithModelFallback(
                agentLabel = "Agent 2",
                models = AGENT_2_FALLBACK_MODELS,
                onModelFallback = onModelFallback
            ) { model, stripThinking ->
                val modelThinkingConfig = if (stripThinking) {
                    null
                } else {
                    thinkingConfigForModel(model, request.generationConfig?.thinkingConfig)
                }
                val perModelRequest = request.copy(
                    generationConfig = request.generationConfig?.copy(
                        thinkingConfig = modelThinkingConfig
                    )
                )
                val hadThinking = modelThinkingConfig != null
                apiService.generateContent(
                    model = model,
                    apiKey = effectiveApiKey,
                    request = perModelRequest
                ) to hadThinking
            }
            Log.d(tag, "Agent 2 response received -> model=$usedModel, HTTP ${response.code()}, isSuccessful=${response.isSuccessful}")

            if (!response.isSuccessful) {
                if (BuildConfig.DEBUG) {
                    val errorBody = response.errorBody()?.string().orEmpty().take(500)
                    Log.e(tag, "Agent 2 API error model=$usedModel HTTP ${response.code()}: $errorBody")
                } else {
                    Log.e(tag, "Agent 2 API error model=$usedModel HTTP ${response.code()}")
                }
                return@withContext Result.failure(GeminiHttpException(response.code()))
            }

            val rawJsonText = response.body()?.firstAnswerText()
                ?: return@withContext Result.failure(IllegalStateException("Empty response from Gemini API"))

            val cleanedJson = validator.cleanJsonFences(rawJsonText)
            val parsed = jsonCodec.decodeFromString(
                Agent2SessionAnalysisResponse.serializer(),
                cleanedJson
            )
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(tag, "All Agent 2 fallback models timed out.", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Agent 2 analysis failed.", e)
            Result.failure(e)
        }
    }

    private suspend fun resolveEffectiveApiKey(): String? {
        val storedKey = apiKeyDataStore?.apiKeyFlow?.firstOrNull()?.trim().orEmpty()
        val effectiveApiKey = storedKey.ifBlank { apiKey.trim() }
        if (effectiveApiKey.isBlank() || effectiveApiKey == "MY_GEMINI_API_KEY" || effectiveApiKey == "PLACEHOLDER_KEY") {
            Log.w(tag, "Gemini API key is missing or placeholder.")
            return null
        }
        return effectiveApiKey
    }

    /**
     * Tries each model in [models] sequentially. On transient failures (HTTP 404, 429, 500, 502,
     * 503, 504, [SocketTimeoutException], or [TimeoutCancellationException]), waits [fallbackDelayMs]
     * and advances to the next fallback model. Non-timeout [CancellationException] is always
     * rethrown immediately.
     */
    private suspend fun executeWithModelFallback(
        agentLabel: String,
        models: List<String>,
        onModelFallback: ((nextModel: String) -> Unit)? = null,
        block: suspend (model: String, stripThinking: Boolean) -> Pair<Response<GeminiGenerateResponse>, Boolean>
    ): Pair<String, Response<GeminiGenerateResponse>> {
        require(models.isNotEmpty()) { "Fallback model chain must not be empty" }
        var stripThinkingForRetry = false
        for (index in models.indices) {
            val model = models[index]
            val hasNext = index < models.lastIndex
            var retriedSameModelWithoutThinking = false
            while (true) {
                try {
                    val (response, sentWithThinking) = block(
                        model,
                        stripThinkingForRetry || retriedSameModelWithoutThinking
                    )
                    if (response.code() == 400 && sentWithThinking && !retriedSameModelWithoutThinking) {
                        retriedSameModelWithoutThinking = true
                        Log.w(
                            tag,
                            "$agentLabel HTTP 400 with thinkingConfig on $model; retrying once without thinkingConfig"
                        )
                        continue
                    }
                    if (response.code() in FALLBACK_HTTP_CODES && hasNext) {
                        val nextModel = models[index + 1]
                        Log.w(
                            tag,
                            "$agentLabel HTTP ${response.code()} on $model; falling back to $nextModel"
                        )
                        onModelFallback?.invoke(nextModel)
                        if (response.code() != 404 && fallbackDelayMs > 0L) {
                            delay(fallbackDelayMs)
                        }
                        break
                    }
                    return model to response
                } catch (e: TimeoutCancellationException) {
                    if (hasNext) {
                        val nextModel = models[index + 1]
                        Log.w(
                            tag,
                            "$agentLabel TimeoutCancellationException on $model; falling back to $nextModel after ${fallbackDelayMs}ms"
                        )
                        onModelFallback?.invoke(nextModel)
                        if (fallbackDelayMs > 0L) delay(fallbackDelayMs)
                        break
                    }
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SocketTimeoutException) {
                    if (hasNext) {
                        val nextModel = models[index + 1]
                        Log.w(
                            tag,
                            "$agentLabel SocketTimeoutException on $model; falling back to $nextModel after ${fallbackDelayMs}ms"
                        )
                        onModelFallback?.invoke(nextModel)
                        if (fallbackDelayMs > 0L) delay(fallbackDelayMs)
                        break
                    }
                    throw e
                }
            }
        }
        error("Unreachable fallback loop state for $agentLabel")
    }

    private fun buildPrompt(topic: String, level: TopikLevel): String {
        val topicLine = if (topic.isNotBlank()) {
            topic.trim()
        } else {
            "현대 사회와 기술/문화 (Modern Society & Technology/Culture)"
        }
        return """
            Create an authentic Korean TOPIK II Reading (읽기) passage and exactly 10 official-style questions representing ALL 10 canonical TOPIK reading categories.

            Parameters:
            - Topic: $topicLine
            - Proficiency Level: ${level.displayName} (${level.topikTier})

            Structure requirements:
            1. Passage: 600 to 900 Korean characters organized into 3 to 4 cohesive formal paragraphs (`-는다/한다`).
               - Include ALL 4 markers `[ ㉠ ]`, `[ ㉡ ]`, `[ ㉢ ]`, `[ ㉣ ]` cleanly inside the passage for `SENTENCE_INSERTION`.
               - Wrap the `UNDERLINED_MEANING` figurative target phrase in `<u>...</u>`.
               - Replace the `GRAMMAR_AND_EXPRESSION` connector/word with `[ ㉮ ]` and the `BLANK_INFERENCE` conceptual phrase with `[ ㉯ ]` — NEVER leave the correct answer printed next to `[ ㉮ ]` or `[ ㉯ ]` in the passage or question!
            2. Questions: Exactly 10 questions, each strictly mapping to one of the 10 TOPIK types in order:
               Q1: "MAIN_IDEA" (중심 생각 파악 — concise summary thesis, distinct from attitude & purpose)
               Q2: "DETAIL_MATCH" (세부 내용 파악 — paraphrased facts with subtle distractor shifts)
               Q3: "SENTENCE_ORDERING" (문장 순서 배열: 가, 나, 다, 라 — use cohesive reference chains `이/그/이러한`, not obvious connectors alone)
               Q4: "SENTENCE_INSERTION" (문장 위치 삽입: `["㉠", "㉡", "㉢", "㉣"]` — fits seamlessly before AND after the correct marker)
               Q5: "GRAMMAR_AND_EXPRESSION" (문법 및 관용 표현 — include short context sentence with `[ ㉮ ]` in `text`; NO answer spoiler)
               Q6: "BLANK_INFERENCE" (빈칸 추론 — include short context sentence with `[ ㉯ ]` in `text`; NO answer spoiler)
               Q7: "MOOD_AND_ATTITUDE" (어조 및 심정/태도 — near-synonymous academic stance verbs: 비판/우려/강조/전망)
               Q8: "WRITER_PURPOSE" (글의 목적 및 의도 — communicative purpose `~을/를 알리기/제안하기/분석하기 위해`)
               Q9: "UNDERLINED_MEANING" (밑줄 친 부분의 의미 — 4 plausible figurative interpretations, no literal jokes)
               Q10: "LOGICAL_REASONING" (논리적 추론 — `이 글의 내용으로 알 수 있는 것은 무엇입니까?`, requires synthesizing facts from the passage)
            3. Distractor discipline: Ban extreme giveaway words (`반드시`, `오직`, `법적으로 금지`, `~만을`, literal joke readings). Use plausible, same-length, same-register Korean options with subtle logical shifts.
            4. Each question MUST have non-blank Korean `text`, exactly 4 distinct non-blank Korean `options`, a 0-based `correctAnswer` (0..3), and a brief direct spoiler-safe `evidence` quote from the passage.
            5. Do NOT include long `explanation`s or a `vocabulary` list (those are handled separately after the quiz).

            Respond ONLY with a valid JSON object strictly matching this schema:
            {
              "title": "string",
              "topic": "$topicLine",
              "level": "${level.displayName}",
              "passage": "string",
              "questions": [
                {
                  "type": "MAIN_IDEA",
                  "text": "string",
                  "options": ["opt1", "opt2", "opt3", "opt4"],
                  "correctAnswer": 0,
                  "evidence": "string"
                }
              ]
            }
        """.trimIndent()
    }

    companion object {
        const val AGENT_1_MODEL = "gemini-3.8-flash"
        const val AGENT_2_MODEL = "gemini-3.5-flash-lite"
        val AGENT_1_FALLBACK_MODELS: List<String> = listOf(
            "gemini-3.8-flash",
            "gemini-4-hydrogen",
            "gemini-3.5-flash-lite"
        )
        val AGENT_2_FALLBACK_MODELS: List<String> = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.8-flash"
        )
        val TRANSIENT_HTTP_CODES: Set<Int> = setOf(429, 503)
        val FALLBACK_HTTP_CODES: Set<Int> = setOf(404, 429, 500, 502, 503, 504)
        const val FALLBACK_DELAY_MS = 1000L
        const val AGENT_1_THINKING_LEVEL = "low"
        const val AGENT_2_THINKING_LEVEL = "minimal"
        private const val AGENT_1_MAX_OUTPUT_TOKENS = 8192

        /**
         * Returns a model-compatible [GeminiThinkingConfig] using native `thinkingLevel`
         * for Gemini 3 and Gemini 4 models, or `null` for unsupported/unknown models.
         */
        internal fun thinkingConfigForModel(
            model: String,
            baseConfig: GeminiThinkingConfig? = null
        ): GeminiThinkingConfig? {
            val normalized = model.trim().lowercase()
            return when {
                normalized.startsWith("gemini-3") || normalized.startsWith("gemini-4") ->
                    GeminiThinkingConfig(
                        thinkingLevel = baseConfig?.thinkingLevel?.takeIf { it.isNotBlank() }
                            ?: AGENT_1_THINKING_LEVEL
                    )
                else -> null
            }
        }
    }
}

private class KotlinxJsonConverterFactory(
    private val json: Json
) : Converter.Factory() {
    override fun responseBodyConverter(
        type: Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<ResponseBody, *> {
        val serializer = json.serializersModule.serializer(type)
        return Converter<ResponseBody, Any?> { body ->
            body.use { json.decodeFromString(serializer, it.string()) }
        }
    }

    override fun requestBodyConverter(
        type: Type,
        parameterAnnotations: Array<out Annotation>,
        methodAnnotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<*, RequestBody> {
        val serializer = json.serializersModule.serializer(type)
        val mediaType = JSON_MEDIA_TYPE
        return Converter<Any, RequestBody> { value ->
            json.encodeToString(serializer, value).toRequestBody(mediaType)
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
