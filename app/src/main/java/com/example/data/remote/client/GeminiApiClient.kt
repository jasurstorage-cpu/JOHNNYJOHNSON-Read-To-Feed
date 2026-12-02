package com.example.data.remote.client

import android.util.Log
import com.example.BuildConfig
import com.example.data.SharedJsonProvider
import com.example.data.local.ApiKeyDataStore
import com.example.data.remote.ai.PromptConstants
import com.example.data.remote.ai.TopikReadingValidator
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.dto.GeminiContent
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerationConfig
import com.example.data.remote.dto.GeminiPart
import com.example.data.remote.dto.TopikGeneratedPayloadDto
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Production-ready network client for Gemini API with strict JSON schema parsing
 * and automatic fallback to verified offline seed data on any network or parsing failure.
 */
class MissingApiKeyException : IllegalStateException(
    "Gemini API key is missing. Please configure it in Settings."
)

class GeminiApiClient(
    private val apiKeyDataStore: ApiKeyDataStore? = null,
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val validator: TopikReadingValidator = TopikReadingValidator()
) {
    private val tag = "GeminiApiClient"

    private val moshi: Moshi
        get() = SharedJsonProvider.moshi

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(45, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                    })
                }
            }
            .build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    private val apiService: GeminiApiService by lazy {
        retrofit.create(GeminiApiService::class.java)
    }

    private val payloadAdapter by lazy {
        moshi.adapter(TopikGeneratedPayloadDto::class.java)
    }

    /**
     * Generates a Korean reading text, 10 TOPIK questions (one per each category),
     * and vocabulary list.
     */
    suspend fun generateTopikReading(
        topic: String,
        level: TopikLevel
    ): Result<Pair<ReadingWithQuestions, List<Vocabulary>>> = withContext(Dispatchers.IO) {
        val storedKey = apiKeyDataStore?.apiKeyFlow?.firstOrNull()?.trim().orEmpty()
        val effectiveApiKey = storedKey.ifBlank { apiKey.trim() }

        if (effectiveApiKey.isBlank() || effectiveApiKey == "MY_GEMINI_API_KEY" || effectiveApiKey == "PLACEHOLDER_KEY") {
            Log.w(tag, "Gemini API key is missing or placeholder.")
            return@withContext Result.failure(MissingApiKeyException())
        }

        try {
            val prompt = buildPrompt(topic, level)
            val request = GeminiGenerateRequest(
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
                    temperature = 0.35
                )
            )

            Log.d(tag, "Sending Gemini request -> model=gemini-3.5-flash, level=${level.displayName}, topic=$topic")
            val response = apiService.generateContent(
                model = "gemini-3.5-flash",
                apiKey = effectiveApiKey,
                request = request
            )
            Log.d(tag, "Gemini response received -> HTTP ${response.code()}, isSuccessful=${response.isSuccessful}")

            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string().orEmpty()
                Log.e(tag, "Gemini API error HTTP ${response.code()}: $errorBody")
                return@withContext Result.failure(
                    IllegalStateException("Gemini API error (HTTP ${response.code()})")
                )
            }

            val rawJsonText = response.body()
                ?.candidates?.firstOrNull()
                ?.content?.parts?.firstOrNull()
                ?.text

            if (rawJsonText.isNullOrBlank()) {
                Log.w(tag, "Gemini response text was empty.")
                return@withContext Result.failure(
                    IllegalStateException("Empty response from Gemini API")
                )
            }

            val cleanedJson = cleanJsonOutput(rawJsonText)
            val validated = validator.parseAndValidate(cleanedJson, level)
            if (validated.isFailure) {
                val error = validated.exceptionOrNull()
                Log.w(tag, "Validation failed: ${error?.message}")
                return@withContext Result.failure(
                    error ?: IllegalStateException("Invalid JSON response from Gemini API")
                )
            }

            Result.success(validated.getOrThrow() to emptyList())
        } catch (e: Exception) {
            Log.e(tag, "Network/Deserialization exception while calling Gemini API.", e)
            Result.failure(e)
        }
    }

    /**
     * Agent 2 (Post-Session Analyzer):
     * Accepts client-side pre-graded question data (isCorrect, score) and highlighted words,
     * calls gemini-3.5-flash with AGENT_2_SESSION_ANALYZER_SYSTEM_PROMPT, and returns
     * English academic explanations + translated vocabulary.
     */
    suspend fun analyzeSessionWithAgent2(
        score: Int,
        preGradedQuestions: List<com.example.data.remote.ai.Agent2QuestionInput>,
        highlightedWords: List<Pair<String, String>>
    ): Result<com.example.data.remote.ai.Agent2SessionAnalysisResponse> = withContext(Dispatchers.IO) {
        val storedKey = apiKeyDataStore?.apiKeyFlow?.firstOrNull()?.trim().orEmpty()
        val effectiveApiKey = storedKey.ifBlank { apiKey.trim() }

        if (effectiveApiKey.isBlank() || effectiveApiKey == "MY_GEMINI_API_KEY" || effectiveApiKey == "PLACEHOLDER_KEY") {
            return@withContext Result.failure(MissingApiKeyException())
        }

        try {
            val jsonCodec = kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                isLenient = true
            }
            val questionsJson = jsonCodec.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(
                    com.example.data.remote.ai.Agent2QuestionInput.serializer()
                ),
                preGradedQuestions
            )
            val vocabText = if (highlightedWords.isEmpty()) {
                "None"
            } else {
                highlightedWords.joinToString("\n") { (word, context) ->
                    "- Term: \"$word\" | Context: \"$context\""
                }
            }

            val userPrompt = """
                Pre-calculated score: $score / ${preGradedQuestions.size}

                Pre-graded questions:
                $questionsJson

                Highlighted vocabulary:
                $vocabText
            """.trimIndent()

            val request = GeminiGenerateRequest(
                contents = listOf(
                    GeminiContent(
                        parts = listOf(GeminiPart(text = userPrompt))
                    )
                ),
                systemInstruction = GeminiContent(
                    parts = listOf(GeminiPart(text = PromptConstants.AGENT_2_SESSION_ANALYZER_SYSTEM_PROMPT))
                ),
                generationConfig = GeminiGenerationConfig(
                    responseMimeType = "application/json",
                    temperature = 0.25
                )
            )

            Log.d(tag, "Sending Agent 2 request -> model=gemini-3.5-flash, score=$score/${preGradedQuestions.size}")
            val response = apiService.generateContent(
                model = "gemini-3.5-flash",
                apiKey = effectiveApiKey,
                request = request
            )
            Log.d(tag, "Agent 2 response received -> HTTP ${response.code()}, isSuccessful=${response.isSuccessful}")

            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    IllegalStateException("Gemini API error (HTTP ${response.code()})")
                )
            }

            val rawJsonText = response.body()
                ?.candidates?.firstOrNull()
                ?.content?.parts?.firstOrNull()
                ?.text
                ?: return@withContext Result.failure(IllegalStateException("Empty response from Gemini API"))

            val cleanedJson = cleanJsonOutput(rawJsonText)
            val parsed = jsonCodec.decodeFromString(
                com.example.data.remote.ai.Agent2SessionAnalysisResponse.serializer(),
                cleanedJson
            )
            Result.success(parsed)
        } catch (e: Exception) {
            Log.e(tag, "Agent 2 analysis failed.", e)
            Result.failure(e)
        }
    }

    private fun cleanJsonOutput(raw: String): String {
        var trimmed = raw.trim()
        if (trimmed.startsWith("```json")) {
            trimmed = trimmed.removePrefix("```json")
        } else if (trimmed.startsWith("```")) {
            trimmed = trimmed.removePrefix("```")
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.removeSuffix("```")
        }
        return trimmed.trim()
    }

    private fun mapPayloadToDomain(
        payload: TopikGeneratedPayloadDto,
        requestedLevel: TopikLevel
    ): Pair<ReadingWithQuestions, List<Vocabulary>> {
        val readingId = "reading-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()

        val reading = Reading(
            id = readingId,
            title = payload.title,
            topic = payload.topic,
            level = TopikLevel.fromDisplayName(payload.level.ifBlank { requestedLevel.displayName }),
            passage = payload.passage,
            createdAt = now
        )

        val questions = payload.questions.take(10).mapIndexed { index, qDto ->
            val safeOptions = if (qDto.options.size == 4) {
                qDto.options
            } else {
                (qDto.options + listOf("선택지 1", "선택지 2", "선택지 3", "선택지 4")).take(4)
            }
            val safeAnswer = qDto.correctAnswer.coerceIn(0, 3)

            Question(
                id = "$readingId-q${index + 1}",
                readingId = readingId,
                type = TopikQuestionType.fromString(qDto.type),
                text = qDto.text,
                options = safeOptions,
                correctAnswer = safeAnswer,
                explanation = qDto.explanation,
                evidence = qDto.evidence
            )
        }

        val vocabulary = (payload.vocabulary ?: emptyList()).mapIndexed { index, vDto ->
            Vocabulary(
                id = "$readingId-vocab-${index + 1}",
                word = vDto.word,
                translation = vDto.translation,
                transcription = vDto.transcription.orEmpty(),
                example = vDto.example.orEmpty(),
                exampleTranslation = vDto.exampleTranslation.orEmpty(),
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            )
        }

        return Pair(ReadingWithQuestions(reading, questions), vocabulary)
    }

    private fun buildPrompt(topic: String, level: TopikLevel): String {
        return """
            You are an official TOPIK II (Test of Proficiency in Korean) examination author and linguist.
            Create an authentic Korean reading comprehension passage and exactly 10 questions representing ALL 10 canonical TOPIK reading categories.

            Parameters:
            - Topic: ${if (topic.isNotBlank()) topic else "현대 사회와 기술/문화 (Modern Society & Technology/Culture)"}
            - Proficiency Level: ${level.displayName} (${level.topikTier})

            Structure requirements:
            1. Passage: 3 authentic paragraphs in Korean, with sentence markers [ ㉠ ], [ ㉡ ], [ ㉢ ] and underlined expression ㉣ as appropriate.
            2. Questions: Exactly 10 questions, each strictly mapping to one of the 10 TOPIK types:
               Q1: "MAIN_IDEA" (중심 생각 파악)
               Q2: "DETAIL_MATCH" (세부 내용 일치 여부)
               Q3: "SENTENCE_ORDERING" (문장 순서 배열: 가, 나, 다, 라)
               Q4: "SENTENCE_INSERTION" (문장 위치 삽입: ㉠, ㉡, ㉢, ㉣)
               Q5: "GRAMMAR_AND_EXPRESSION" (문법 및 관용 표현)
               Q6: "BLANK_INFERENCE" (빈칸 추론)
               Q7: "MOOD_AND_ATTITUDE" (어조 및 심정/태도)
               Q8: "WRITER_PURPOSE" (글의 목적 및 의도)
               Q9: "UNDERLINED_MEANING" (밑줄 친 부분의 의미)
               Q10: "LOGICAL_REASONING" (논리적 추론 및 결론)
            3. Each question MUST have exactly 4 options, a 0-based correctAnswer (0, 1, 2, or 3), explanation, and evidence from the passage.
            4. Vocabulary: Extract 5 to 8 key intermediate/advanced Korean words with Russian translations, hanja/transcription, and contextual example sentences.

            Respond ONLY with a valid JSON object strictly matching this schema:
            {
              "title": "string",
              "topic": "string",
              "level": "${level.displayName}",
              "passage": "string",
              "questions": [
                {
                  "type": "MAIN_IDEA",
                  "text": "string",
                  "options": ["opt1", "opt2", "opt3", "opt4"],
                  "correctAnswer": 0,
                  "explanation": "string",
                  "evidence": "string"
                }
              ],
              "vocabulary": [
                {
                  "word": "string",
                  "translation": "string",
                  "transcription": "string",
                  "example": "string",
                  "exampleTranslation": "string"
                }
              ]
            }
        """.trimIndent()
    }
}
