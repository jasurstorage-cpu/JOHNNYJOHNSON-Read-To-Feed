package com.example.data.remote.ai

import android.util.Log
import com.example.BuildConfig
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.dto.GeminiContent
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerationConfig
import com.example.data.remote.dto.GeminiPart
import com.example.data.remote.fallback.TopikSeedData
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel
import com.example.domain.service.ReadingGenerationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pipeline #1 Implementation:
 * Calls Gemini Flash with strict JSON output mode, validates 10 TOPIK questions
 * via [TopikReadingValidator], and safely falls back to [TopikSeedData] on any failure.
 */
class ReadingGenerationServiceImpl(
    private val apiService: GeminiApiService,
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val validator: TopikReadingValidator = TopikReadingValidator(),
    private val modelName: String = "gemini-3.5-flash"
) : ReadingGenerationService {

    private val tag = "ReadingGenService"

    override suspend fun generateReading(
        topic: String,
        level: TopikLevel
    ): Result<ReadingWithQuestions> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || apiKey == "PLACEHOLDER_KEY" || apiKey == "MY_GEMINI_API_KEY") {
            Log.w(tag, "Gemini API key missing/placeholder. Returning local fallback cache.")
            return@withContext Result.success(
                TopikSeedData.createFallbackReadingWithQuestions(topic, level).first
            )
        }

        try {
            val request = GeminiGenerateRequest(
                contents = listOf(
                    GeminiContent(
                        parts = listOf(GeminiPart(text = buildReadingPrompt(topic, level)))
                    )
                ),
                systemInstruction = GeminiContent(
                    parts = listOf(GeminiPart(text = PromptConstants.buildAgent1SystemPrompt(level)))
                ),
                generationConfig = GeminiGenerationConfig(
                    responseMimeType = "application/json",
                    temperature = 0.35
                )
            )

            val response = apiService.generateContent(
                model = modelName,
                apiKey = apiKey,
                request = request
            )

            if (!response.isSuccessful) {
                Log.e(tag, "HTTP ${response.code()} from Gemini. Falling back to local cache.")
                return@withContext Result.success(
                    TopikSeedData.createFallbackReadingWithQuestions(topic, level).first
                )
            }

            val rawJson = response.body()
                ?.candidates?.firstOrNull()
                ?.content?.parts?.firstOrNull()
                ?.text

            if (rawJson.isNullOrBlank()) {
                Log.w(tag, "Empty Gemini response body. Falling back to local cache.")
                return@withContext Result.success(
                    TopikSeedData.createFallbackReadingWithQuestions(topic, level).first
                )
            }

            val validated = validator.parseAndValidate(rawJson, level)
            if (validated.isFailure) {
                Log.w(
                    tag,
                    "Validation failed (${validated.exceptionOrNull()?.message}). Falling back to local cache."
                )
                return@withContext Result.success(
                    TopikSeedData.createFallbackReadingWithQuestions(topic, level).first
                )
            }

            validated
        } catch (e: Exception) {
            Log.e(tag, "Network/parsing exception in ReadingGenerationService. Falling back.", e)
            Result.success(
                TopikSeedData.createFallbackReadingWithQuestions(topic, level).first
            )
        }
    }

    private fun buildReadingPrompt(topic: String, level: TopikLevel): String {
        return """
            You are an official TOPIK II examination author.
            Generate an original Korean reading passage and strictly 10 questions covering ALL 10 TOPIK reading categories.

            Topic: ${topic.ifBlank { "현대 사회와 기술 (Modern Society & Technology)" }}
            Level: ${level.displayName} (${level.topikTier})

            Requirements:
            1. Passage: 3 cohesive Korean paragraphs with markers [ ㉠ ], [ ㉡ ], [ ㉢ ] and underlined ㉣.
            2. Questions: Exactly 10 questions, one for each type:
               MAIN_IDEA, DETAIL_MATCH, SENTENCE_ORDERING, SENTENCE_INSERTION,
               GRAMMAR_AND_EXPRESSION, BLANK_INFERENCE, MOOD_AND_ATTITUDE,
               WRITER_PURPOSE, UNDERLINED_MEANING, LOGICAL_REASONING.
            3. Each question must have exactly 4 options and 0-based correctAnswer (0..3).

            Respond ONLY with valid JSON matching:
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
              ]
            }
        """.trimIndent()
    }
}
