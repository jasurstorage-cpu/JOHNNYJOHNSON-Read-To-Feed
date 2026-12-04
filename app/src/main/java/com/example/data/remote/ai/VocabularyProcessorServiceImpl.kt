package com.example.data.remote.ai

import com.example.BuildConfig
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.dto.GeminiContent
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerationConfig
import com.example.data.remote.dto.GeminiPart
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.service.VocabularyProcessorService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Pipeline #2 Implementation:
 * Lightweight asynchronous lexical processor using Gemini Flash Lite.
 * Returns a Room-ready [Vocabulary] with translation, romanization,
 * example translation, and initialized independent statuses.
 */
class VocabularyProcessorServiceImpl(
    private val apiService: GeminiApiService,
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    },
    private val modelName: String = "gemini-3.5-flash-lite"
) : VocabularyProcessorService {

    override suspend fun processWord(
        word: String,
        contextSentence: String,
        sourceReadingId: String?
    ): Result<Vocabulary> = withContext(Dispatchers.IO) {
        if (word.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Target word must not be blank"))
        }
        if (apiKey.isBlank() || apiKey == "PLACEHOLDER_KEY" || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured"))
        }

        try {
            val request = GeminiGenerateRequest(
                contents = listOf(
                    GeminiContent(
                        parts = listOf(
                            GeminiPart(text = buildLexicalPrompt(word.trim(), contextSentence.trim()))
                        )
                    )
                ),
                generationConfig = GeminiGenerationConfig(
                    responseMimeType = "application/json",
                    temperature = 0.2
                )
            )

            val response = apiService.generateContent(
                model = modelName,
                apiKey = apiKey,
                request = request
            )

            if (!response.isSuccessful) {
                throw IllegalStateException("Gemini API HTTP ${response.code()}")
            }

            val rawJson = response.body()?.firstAnswerText()
                ?: throw IllegalStateException("Empty response from Gemini API")

            val cleaned = cleanJsonFences(rawJson)
            val dto = json.decodeFromString<GeneratedVocabularyPayload>(cleaned)
            val now = System.currentTimeMillis()

            Result.success(
                Vocabulary(
                    id = "vocab-${UUID.randomUUID()}",
                    word = dto.word.ifBlank { word.trim() },
                    translation = dto.translation.trim(),
                    transcription = dto.transcription.trim(),
                    example = dto.example.ifBlank { contextSentence.trim() },
                    exampleTranslation = dto.exampleTranslation.trim(),
                    translationStatus = TranslationStatus.Translated,
                    learningStatus = LearningStatus.NotStarted,
                    exportStatus = ExportStatus.NeedsExport,
                    sourceReadingId = sourceReadingId,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun processWordsBatch(
        wordsWithContext: List<Pair<String, String>>,
        sourceReadingId: String?
    ): Flow<Result<Vocabulary>> = flow {
        for ((word, context) in wordsWithContext) {
            emit(processWord(word, context, sourceReadingId))
        }
    }.flowOn(Dispatchers.IO)

    private fun cleanJsonFences(raw: String): String {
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

    private fun buildLexicalPrompt(word: String, contextSentence: String): String {
        return """
            You are a Korean-English lexicographer.
            Analyze the Korean word in the given context sentence and return a single JSON object.

            Word: $word
            Context: $contextSentence

            Respond ONLY with valid JSON matching:
            {
              "word": "$word",
              "translation": "accurate English translation",
              "transcription": "Revised Romanization of Korean",
              "example": "$contextSentence",
              "exampleTranslation": "accurate English translation of the context sentence"
            }
        """.trimIndent()
    }
}
