package com.example.data.remote.ai

import com.example.BuildConfig
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.client.GeminiHttpException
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.SocketTimeoutException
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
    private val modelName: String = GeminiApiClient.AGENT_2_MODEL,
    private val fallbackModels: List<String> = GeminiApiClient.AGENT_2_FALLBACK_MODELS,
    private val fallbackDelayMs: Long = GeminiApiClient.FALLBACK_DELAY_MS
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

            val modelChain = (listOf(modelName) + fallbackModels).distinct()
            var response: retrofit2.Response<com.example.data.remote.dto.GeminiGenerateResponse>? = null
            for (index in modelChain.indices) {
                val model = modelChain[index]
                val hasNext = index < modelChain.lastIndex
                try {
                    val attemptResponse = apiService.generateContent(
                        model = model,
                        apiKey = apiKey,
                        request = request
                    )
                    if (attemptResponse.code() in GeminiApiClient.TRANSIENT_HTTP_CODES && hasNext) {
                        if (fallbackDelayMs > 0L) delay(fallbackDelayMs)
                        continue
                    }
                    response = attemptResponse
                    break
                } catch (e: TimeoutCancellationException) {
                    if (hasNext) {
                        if (fallbackDelayMs > 0L) delay(fallbackDelayMs)
                        continue
                    }
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SocketTimeoutException) {
                    if (hasNext) {
                        if (fallbackDelayMs > 0L) delay(fallbackDelayMs)
                        continue
                    }
                    throw e
                }
            }

            val finalResponse = response
                ?: throw IllegalStateException("Empty response from Gemini API")

            if (!finalResponse.isSuccessful) {
                throw GeminiHttpException(finalResponse.code())
            }

            val rawJson = finalResponse.body()?.firstAnswerText()
                ?: throw IllegalStateException("Empty response from Gemini API")

            val cleaned = cleanJsonFences(rawJson)
            val dto = json.decodeFromString<GeneratedVocabularyPayload>(cleaned)
            val now = System.currentTimeMillis()

            Result.success(
                Vocabulary(
                    id = "vocab-${UUID.randomUUID()}",
                    word = dto.resolvedWord(word),
                    translation = dto.translation.trim(),
                    transcription = dto.transcription.trim(),
                    example = dto.example.trim().ifBlank { contextSentence.trim() },
                    exampleTranslation = dto.exampleTranslation.trim(),
                    translationStatus = TranslationStatus.Translated,
                    learningStatus = LearningStatus.NotStarted,
                    exportStatus = ExportStatus.NeedsExport,
                    sourceReadingId = sourceReadingId,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(e)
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
            You are a Korean-English lexicographer and TOPIK grammar expert.
            Analyze the highlighted Korean term inside the given contextSentence and return a single JSON object.

            Highlighted term: $word
            contextSentence: $contextSentence

            Rules:
            1. STRICT GROUNDING: First locate the exact highlighted term substring inside `contextSentence`. NEVER guess or invent a dictionary word that does not actually appear in `contextSentence` (e.g., if the user highlighted "여" inside "사용하여", do NOT guess "여전히").
            2. Detect whether the term is a "word" (noun/verb/adjective/adverb/phrase) or a "grammar" pattern (e.g., -아/여, -(이)나, -기 때문에, -에도 불구하고, -(으)ㄴ/는데, -(으)며, -기 마련이다).
            3. If only a partial syllable or grammatical ending attached to a word in `contextSentence` was highlighted (such as "여" inside "사용하여" or "나" inside "컴퓨터나"), identify whether the user intended the word (e.g., "사용하다") or the grammar pattern (e.g., "-아/여", "-(이)나"), return that exact clean dictionary/grammar form in `canonicalWord`, and translate strictly according to its role in `contextSentence`.
            4. If it is a word, strip conjugated endings, tense/politeness markers, and particles from the grounded token in `contextSentence` to return the clean dictionary base form (infinitive) in `canonicalWord` (e.g., "메모를 남길" -> "메모를 남기다", "먹었어요" -> "먹다", "공책만의" -> "공책").
            5. If it is a grammar pattern, keep the clean standard grammar citation form in `canonicalWord` and translate/explain its grammatical meaning accurately in context.
            6. Keep `word` as the original highlighted term unchanged.

            Respond ONLY with valid JSON matching:
            {
              "word": "$word",
              "canonicalWord": "clean dictionary base form or standard grammar form",
              "entryType": "word",
              "translation": "accurate contextual English translation",
              "transcription": "Revised Romanization of canonicalWord",
              "example": "clean Korean example sentence (reuse contextSentence if natural)",
              "exampleTranslation": "accurate English translation of the example sentence"
            }
        """.trimIndent()
    }
}
