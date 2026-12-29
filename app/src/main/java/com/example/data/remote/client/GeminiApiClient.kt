package com.example.data.remote.client

import android.util.Log
import com.example.BuildConfig
import com.example.data.SharedJsonProvider
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionAnalysisDto
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.ai.Agent2SessionAnalysisResponse
import com.example.data.remote.ai.Agent2VocabularyDto
import com.example.data.remote.ai.Agent2VocabularyInput
import com.example.data.remote.ai.BlindSolveQuestionInput
import com.example.data.remote.ai.BlindSolveResponse
import com.example.data.remote.ai.PromptConstants
import com.example.data.remote.ai.TargetedQuestionRepairResponse
import com.example.data.remote.ai.TopikReadingValidator
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.dto.GeminiContent
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiGenerationConfig
import com.example.data.remote.dto.GeminiPart
import com.example.data.remote.dto.GeminiThinkingConfig
import com.example.domain.model.Question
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
 *
 * Includes local anti-spoiler/quality validation, bounded targeted repair, optional blind-solve
 * verification (without exposing the answer key), context- & language-aware LRU caching, delta-only
 * batching, concurrent in-flight deduplication, and `usageMetadata` token/latency telemetry.
 */
class GeminiApiClient(
    private val apiKeyDataStore: ApiKeyDataStore? = null,
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val validator: TopikReadingValidator = TopikReadingValidator(),
    private val customApiService: GeminiApiService? = null,
    private val fallbackDelayMs: Long = FALLBACK_DELAY_MS,
    private val enableBlindSolveValidation: Boolean = true,
    private val resultCache: AiResultCache = AiResultCache(),
    val telemetry: AiTelemetryTracker = AiTelemetryTracker(),
    private val inFlightDeduplicator: InFlightRequestDeduplicator = InFlightRequestDeduplicator()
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
     * Applies strict local validation, up to [MAX_REPAIR_ATTEMPTS] targeted defective-question
     * repair, optional blind-solve verification (up to [MAX_BLIND_SOLVE_CALLS]), and marker-safe
     * answer position balancing.
     */
    suspend fun generateTopikReading(
        topic: String,
        level: TopikLevel,
        onModelFallback: ((nextModel: String) -> Unit)? = null
    ): Result<Pair<ReadingWithQuestions, List<Vocabulary>>> = withContext(Dispatchers.IO) {
        val effectiveApiKey = resolveEffectiveApiKey()
            ?: return@withContext Result.failure(MissingApiKeyException())

        try {
            val userPrompt = PromptConstants.buildAgent1UserPrompt(topic, level)
            val baseRequest = GeminiGenerateRequest(
                contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = userPrompt)))),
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
            val startedNs = System.nanoTime()
            val (usedModel, response) = executeWithModelFallback(
                agentLabel = "Agent 1",
                models = AGENT_1_FALLBACK_MODELS,
                onModelFallback = onModelFallback
            ) { model, stripThinking ->
                val perModelRequest = requestWithModelThinking(baseRequest, model, stripThinking)
                apiService.generateContent(model, effectiveApiKey, perModelRequest) to
                    (perModelRequest.generationConfig?.thinkingConfig != null)
            }
            val latencyMs = elapsedMillis(startedNs)
            telemetry.record("Agent 1", usedModel, response.body()?.usageMetadata, latencyMs)
            Log.d(tag, "Agent 1 response received -> model=$usedModel, HTTP ${response.code()}, latency=${latencyMs}ms")

            if (!response.isSuccessful) {
                logHttpError("Agent 1", usedModel, response)
                return@withContext Result.failure(GeminiHttpException(response.code()))
            }

            val rawJsonText = response.body()?.firstAnswerText()
            if (rawJsonText.isNullOrBlank()) {
                Log.w(tag, "Agent 1 response text was empty (model=$usedModel).")
                return@withContext Result.failure(IllegalStateException("Empty response from Gemini API"))
            }

            val cleanedJson = validator.cleanJsonFences(rawJsonText)
            val detailedResult = validator.validateDetailed(cleanedJson, level, strictExamFormat = true)
            if (detailedResult.isFailure) {
                val error = detailedResult.exceptionOrNull()
                Log.w(tag, "Schema validation failed (model=$usedModel): ${error?.message}")
                return@withContext Result.failure(
                    error ?: IllegalStateException("Invalid JSON response from Gemini API")
                )
            }

            var aggregate = detailedResult.getOrThrow().readingWithQuestions
            var report = detailedResult.getOrThrow().report
            var repairAttemptsUsed = 0

            // Bounded targeted repair for blocking per-question anti-spoiler/marker errors
            if (report.hasHardErrors && repairAttemptsUsed < MAX_REPAIR_ATTEMPTS) {
                val defective = report.defectiveQuestionIndices
                if (defective.isNotEmpty() && defective.size <= MAX_REPAIRABLE_QUESTIONS) {
                    repairAttemptsUsed++
                    val reasons = report.hardErrors
                        .filter { it.questionIndex != null }
                        .groupBy { it.questionIndex!! }
                        .mapValues { (_, list) -> list.joinToString("; ") { it.message } }
                    val repaired = repairDefectiveQuestions(
                        effectiveApiKey = effectiveApiKey,
                        level = level,
                        aggregate = aggregate,
                        targetIndices = defective,
                        reasonsByIndex = reasons
                    )
                    if (repaired != null) {
                        aggregate = repaired
                        report = validator.validateQuality(aggregate, strictExamFormat = true)
                    }
                }
            }

            if (report.hasHardErrors) {
                val firstErr = report.hardErrors.first().message
                Log.w(tag, "Quality validation failed after repair: $firstErr")
                return@withContext Result.failure(IllegalArgumentException(firstErr))
            }

            // Optional blind-solve verification ONLY for semantically suspicious questions (answer key omitted)
            if (enableBlindSolveValidation && report.suspiciousQuestionIndices.isNotEmpty()) {
                val suspicious = report.suspiciousQuestionIndices
                val flaggedByBlindSolve = runBlindSolveValidation(
                    effectiveApiKey = effectiveApiKey,
                    aggregate = aggregate,
                    targetIndices = suspicious
                )
                if (flaggedByBlindSolve.isNotEmpty() && repairAttemptsUsed < MAX_REPAIR_ATTEMPTS) {
                    repairAttemptsUsed++
                    val repaired = repairDefectiveQuestions(
                        effectiveApiKey = effectiveApiKey,
                        level = level,
                        aggregate = aggregate,
                        targetIndices = flaggedByBlindSolve.keys,
                        reasonsByIndex = flaggedByBlindSolve
                    )
                    if (repaired != null) {
                        val recheck = validator.validateQuality(repaired, strictExamFormat = true)
                        if (!recheck.hasHardErrors) {
                            aggregate = repaired
                        }
                    }
                }
            }

            val balancedQuestions = validator.balanceCorrectAnswerPositions(aggregate.questions)
            Result.success(aggregate.copy(questions = balancedQuestions) to emptyList())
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
     * Accepts client-side pre-graded question data, optional original [passage] for grounded
     * explanations, and highlighted words. Uses context- & language-aware caching to request ONLY
     * missing items in one batch, deduplicates simultaneous identical in-flight calls, and always
     * enforces client-calculated [score], `questionId`, and `isCorrect`.
     */
    suspend fun analyzeSessionWithAgent2(
        score: Int,
        preGradedQuestions: List<Agent2QuestionInput>,
        highlightedWords: List<Pair<String, String>>,
        targetLanguage: AppLanguage = AppLanguage.ENGLISH,
        onModelFallback: ((nextModel: String) -> Unit)? = null,
        passage: String = "",
        forceRefresh: Boolean = false
    ): Result<Agent2SessionAnalysisResponse> = withContext(Dispatchers.IO) {
        val effectiveApiKey = resolveEffectiveApiKey()
            ?: return@withContext Result.failure(MissingApiKeyException())

        val normalizedVocab = highlightedWords.map { (word, contextSentence) ->
            Agent2VocabularyInput(term = word.trim(), contextSentence = contextSentence.trim())
        }
        val questionKeys = preGradedQuestions.map { q ->
            resultCache.explanationKey(targetLanguage, passage, q)
        }
        val vocabKeys = normalizedVocab.map { v ->
            resultCache.vocabularyKey(targetLanguage, v.term, v.contextSentence)
        }

        val cachedExplanations = mutableMapOf<Int, String>()
        val cachedVocab = mutableMapOf<Int, Agent2VocabularyDto>()
        var cacheHits = 0
        if (!forceRefresh) {
            preGradedQuestions.forEachIndexed { i, q ->
                val hit = resultCache.getExplanation(questionKeys[i])
                if (hit != null) {
                    cachedExplanations[q.questionId] = hit
                    cacheHits++
                }
            }
            normalizedVocab.forEachIndexed { i, _ ->
                val hit = resultCache.getVocabulary(vocabKeys[i])
                if (hit != null) {
                    cachedVocab[i] = hit
                    cacheHits++
                }
            }
        }

        val missingQuestions = preGradedQuestions.filter { it.questionId !in cachedExplanations }
        val missingVocabIndices = normalizedVocab.indices.filter { it !in cachedVocab }
        val hasAnyInput = preGradedQuestions.isNotEmpty() || normalizedVocab.isNotEmpty()

        if (hasAnyInput && missingQuestions.isEmpty() && missingVocabIndices.isEmpty()) {
            telemetry.record("Agent 2 (cache)", "cache", null, 0L, cacheHits = cacheHits)
            return@withContext Result.success(
                mergeAgent2Response(
                    clientScore = score,
                    allQuestions = preGradedQuestions,
                    explanationsById = cachedExplanations,
                    allVocabCount = normalizedVocab.size,
                    vocabByIndex = cachedVocab
                )
            )
        }

        val missingVocab = missingVocabIndices.map { normalizedVocab[it] }
        val dedupKey = buildAgent2DedupKey(targetLanguage, passage, missingQuestions, missingVocab)

        try {
            val networkResult = inFlightDeduplicator.runOrJoin(dedupKey) {
                executeAgent2BatchCall(
                    effectiveApiKey = effectiveApiKey,
                    score = score,
                    passage = passage,
                    questions = missingQuestions,
                    vocabInputs = missingVocab,
                    targetLanguage = targetLanguage,
                    cacheHits = cacheHits,
                    onModelFallback = onModelFallback
                )
            }

            if (networkResult.isFailure) {
                return@withContext Result.failure(networkResult.exceptionOrNull()!!)
            }

            val parsed = networkResult.getOrThrow()
            val mergedExplanations = cachedExplanations.toMutableMap()
            val returnedById = parsed.questionAnalyses.associateBy { it.questionId }
            missingQuestions.forEachIndexed { _, q ->
                val explanation = returnedById[q.questionId]?.explanation?.trim().orEmpty()
                if (explanation.isNotBlank()) {
                    mergedExplanations[q.questionId] = explanation
                    val originalIdx = preGradedQuestions.indexOfFirst { it.questionId == q.questionId }
                    if (originalIdx >= 0) {
                        resultCache.putExplanation(questionKeys[originalIdx], explanation)
                    }
                }
            }

            val mergedVocab = cachedVocab.toMutableMap()
            val returnedVocabByTerm = parsed.vocabularyList.associateBy { it.term.trim().lowercase() }
            val returnedVocabByCanonical = parsed.vocabularyList
                .filter { it.canonicalWord.isNotBlank() }
                .associateBy { it.canonicalWord.trim().lowercase() }
            missingVocabIndices.forEach { originalIdx ->
                val reqVocab = normalizedVocab[originalIdx]
                val lookupKey = reqVocab.term.lowercase()
                val dto = returnedVocabByTerm[lookupKey] ?: returnedVocabByCanonical[lookupKey]
                if (dto != null && dto.translation.isNotBlank()) {
                    mergedVocab[originalIdx] = dto
                    resultCache.putVocabulary(vocabKeys[originalIdx], dto)
                }
            }

            // Include any extra unmatched DTOs returned by the model while keeping order deterministic
            val extraDtos = parsed.vocabularyList.filter { dto ->
                val t = dto.term.trim().lowercase()
                val c = dto.canonicalWord.trim().lowercase()
                mergedVocab.values.none {
                    it.term.trim().lowercase() == t || (c.isNotBlank() && it.canonicalWord.trim().lowercase() == c)
                }
            }

            val finalResponse = mergeAgent2Response(
                clientScore = score,
                allQuestions = preGradedQuestions,
                explanationsById = mergedExplanations,
                allVocabCount = normalizedVocab.size,
                vocabByIndex = mergedVocab,
                extraVocab = extraDtos
            )
            Result.success(finalResponse)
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

    private suspend fun executeAgent2BatchCall(
        effectiveApiKey: String,
        score: Int,
        passage: String,
        questions: List<Agent2QuestionInput>,
        vocabInputs: List<Agent2VocabularyInput>,
        targetLanguage: AppLanguage,
        cacheHits: Int,
        onModelFallback: ((nextModel: String) -> Unit)?
    ): Result<Agent2SessionAnalysisResponse> {
        val jsonCodec = SharedJsonProvider.json
        val questionsJson = jsonCodec.encodeToString(ListSerializer(Agent2QuestionInput.serializer()), questions)
        val vocabJson = if (vocabInputs.isEmpty()) {
            "[]"
        } else {
            jsonCodec.encodeToString(ListSerializer(Agent2VocabularyInput.serializer()), vocabInputs)
        }
        val passageBlock = passage.trim().take(MAX_PASSAGE_CONTEXT_CHARS).let {
            if (it.isNotBlank()) "Original passage:\n$it\n\n" else ""
        }
        val userPrompt = buildString {
            append("Language: ${targetLanguage.nativeDisplayName} (${targetLanguage.tag})\n")
            append("Client score: $score\n\n")
            append(passageBlock)
            append("Questions:\n$questionsJson\n\n")
            append("Vocabulary:\n$vocabJson")
        }

        val baseRequest = GeminiGenerateRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = userPrompt)))),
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
            "Sending Agent 2 request -> chain=$AGENT_2_FALLBACK_MODELS, lang=${targetLanguage.tag}, q=${questions.size}, words=${vocabInputs.size}, cacheHits=$cacheHits"
        )
        val startedNs = System.nanoTime()
        val (usedModel, response) = executeWithModelFallback(
            agentLabel = "Agent 2",
            models = AGENT_2_FALLBACK_MODELS,
            onModelFallback = onModelFallback
        ) { model, stripThinking ->
            val perModelRequest = requestWithModelThinking(baseRequest, model, stripThinking)
            apiService.generateContent(model, effectiveApiKey, perModelRequest) to
                (perModelRequest.generationConfig?.thinkingConfig != null)
        }
        val latencyMs = elapsedMillis(startedNs)
        telemetry.record("Agent 2", usedModel, response.body()?.usageMetadata, latencyMs, cacheHits = cacheHits)
        Log.d(tag, "Agent 2 response received -> model=$usedModel, HTTP ${response.code()}, latency=${latencyMs}ms")

        if (!response.isSuccessful) {
            logHttpError("Agent 2", usedModel, response)
            return Result.failure(GeminiHttpException(response.code()))
        }

        val rawJsonText = response.body()?.firstAnswerText()
            ?: return Result.failure(IllegalStateException("Empty response from Gemini API"))
        val cleanedJson = validator.cleanJsonFences(rawJsonText)
        val parsed = jsonCodec.decodeFromString(Agent2SessionAnalysisResponse.serializer(), cleanedJson)
        return Result.success(parsed)
    }

    /**
     * Sends ONLY semantically suspicious questions plus the passage — strictly WITHOUT `correctAnswer` —
     * to Agent 2's fast model chain so the AI independently verifies answer uniqueness.
     * Returns a map of `questionIndex -> reason` for any disagreed or ambiguous questions.
     */
    private suspend fun runBlindSolveValidation(
        effectiveApiKey: String,
        aggregate: ReadingWithQuestions,
        targetIndices: Set<Int>
    ): Map<Int, String> {
        val jsonCodec = SharedJsonProvider.json
        val items = targetIndices.sorted().mapNotNull { idx ->
            val q = aggregate.questions.getOrNull(idx) ?: return@mapNotNull null
            BlindSolveQuestionInput(
                questionId = idx + 1,
                type = q.type.name,
                text = q.text,
                options = q.options
            )
        }
        if (items.isEmpty()) return emptyMap()

        val itemsJson = jsonCodec.encodeToString(ListSerializer(BlindSolveQuestionInput.serializer()), items)
        val userPrompt = "Passage:\n${aggregate.reading.passage}\n\nQuestions (no answer key):\n$itemsJson"
        val request = GeminiGenerateRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = userPrompt)))),
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = PromptConstants.buildBlindSolveSystemPrompt()))
            ),
            generationConfig = GeminiGenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.0,
                maxOutputTokens = 1024,
                thinkingConfig = GeminiThinkingConfig(thinkingLevel = AGENT_2_THINKING_LEVEL)
            )
        )

        return try {
            val startedNs = System.nanoTime()
            val (usedModel, response) = executeWithModelFallback(
                agentLabel = "BlindSolve",
                models = AGENT_2_FALLBACK_MODELS
            ) { model, stripThinking ->
                val perModelRequest = requestWithModelThinking(request, model, stripThinking)
                apiService.generateContent(model, effectiveApiKey, perModelRequest) to
                    (perModelRequest.generationConfig?.thinkingConfig != null)
            }
            telemetry.record("BlindSolve", usedModel, response.body()?.usageMetadata, elapsedMillis(startedNs))
            if (!response.isSuccessful) return emptyMap()
            val raw = response.body()?.firstAnswerText() ?: return emptyMap()
            val parsed = jsonCodec.decodeFromString(
                BlindSolveResponse.serializer(),
                validator.cleanJsonFences(raw)
            )
            val flagged = mutableMapOf<Int, String>()
            parsed.answers.forEach { ans ->
                val idx = ans.questionId - 1
                val original = aggregate.questions.getOrNull(idx) ?: return@forEach
                if (idx !in targetIndices) return@forEach
                val disagrees = ans.selectedIndex in 0..3 && ans.selectedIndex != original.correctAnswer
                if (ans.isAmbiguous || disagrees) {
                    val reason = ans.reason.ifBlank {
                        if (ans.isAmbiguous) "Marked ambiguous during blind verification"
                        else "Blind verification selected option ${ans.selectedIndex} instead of ${original.correctAnswer}"
                    }
                    flagged[idx] = reason
                }
            }
            flagged
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(tag, "Blind-solve verification skipped due to error: ${e.message}")
            emptyMap()
        }
    }

    /**
     * Regenerates ONLY the defective questions specified in [targetIndices] while keeping
     * the reading passage and all other valid questions intact.
     */
    private suspend fun repairDefectiveQuestions(
        effectiveApiKey: String,
        level: TopikLevel,
        aggregate: ReadingWithQuestions,
        targetIndices: Set<Int>,
        reasonsByIndex: Map<Int, String>
    ): ReadingWithQuestions? {
        val defectSpec = targetIndices.sorted().mapNotNull { idx ->
            val q = aggregate.questions.getOrNull(idx) ?: return@mapNotNull null
            "- ${q.type.name}: ${reasonsByIndex[idx] ?: "Quality defect"}"
        }.joinToString("\n")
        if (defectSpec.isBlank()) return null

        val userPrompt = buildString {
            append("Keep this passage unchanged:\n${aggregate.reading.passage}\n\n")
            append("Regenerate ONLY these defective question types:\n$defectSpec")
        }
        val request = GeminiGenerateRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = userPrompt)))),
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = PromptConstants.buildQuestionRepairSystemPrompt(level)))
            ),
            generationConfig = GeminiGenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.25,
                maxOutputTokens = AGENT_1_REPAIR_MAX_OUTPUT_TOKENS,
                thinkingConfig = GeminiThinkingConfig(thinkingLevel = AGENT_1_THINKING_LEVEL)
            )
        )

        return try {
            val startedNs = System.nanoTime()
            val (usedModel, response) = executeWithModelFallback(
                agentLabel = "Agent 1 Repair",
                models = AGENT_1_FALLBACK_MODELS
            ) { model, stripThinking ->
                val perModelRequest = requestWithModelThinking(request, model, stripThinking)
                apiService.generateContent(model, effectiveApiKey, perModelRequest) to
                    (perModelRequest.generationConfig?.thinkingConfig != null)
            }
            telemetry.record("Agent 1 Repair", usedModel, response.body()?.usageMetadata, elapsedMillis(startedNs))
            if (!response.isSuccessful) return null
            val raw = response.body()?.firstAnswerText() ?: return null
            val parsed = SharedJsonProvider.json.decodeFromString(
                TargetedQuestionRepairResponse.serializer(),
                validator.cleanJsonFences(raw)
            )
            if (parsed.questions.isEmpty()) return null

            val updated = aggregate.questions.toMutableList()
            var replacedAny = false
            parsed.questions.forEach { dto ->
                val targetIdx = targetIndices.firstOrNull { idx ->
                    updated[idx].type.name.equals(dto.type.trim(), ignoreCase = true)
                } ?: return@forEach
                val validated = validator.validateReplacementQuestion(
                    readingId = aggregate.reading.id,
                    index = targetIdx,
                    passage = aggregate.reading.passage,
                    qDto = dto,
                    expectedType = updated[targetIdx].type,
                    strictExamFormat = true
                )
                if (validated.isSuccess) {
                    updated[targetIdx] = validated.getOrThrow()
                    replacedAny = true
                }
            }
            if (replacedAny) aggregate.copy(questions = updated) else null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(tag, "Targeted question repair skipped due to error: ${e.message}")
            null
        }
    }

    private fun mergeAgent2Response(
        clientScore: Int,
        allQuestions: List<Agent2QuestionInput>,
        explanationsById: Map<Int, String>,
        allVocabCount: Int,
        vocabByIndex: Map<Int, Agent2VocabularyDto>,
        extraVocab: List<Agent2VocabularyDto> = emptyList()
    ): Agent2SessionAnalysisResponse {
        // Strictly preserve client-side score, questionId, and isCorrect.
        val analyses = allQuestions.mapNotNull { q ->
            val exp = explanationsById[q.questionId]?.trim().orEmpty()
            if (exp.isBlank()) null
            else Agent2QuestionAnalysisDto(
                questionId = q.questionId,
                isCorrect = q.isCorrect,
                explanation = exp
            )
        }
        val orderedVocab = (0 until allVocabCount).mapNotNull { vocabByIndex[it] } + extraVocab
        return Agent2SessionAnalysisResponse(
            score = clientScore,
            questionAnalyses = analyses,
            vocabularyList = orderedVocab
        )
    }

    private fun buildAgent2DedupKey(
        language: AppLanguage,
        passage: String,
        questions: List<Agent2QuestionInput>,
        vocab: List<Agent2VocabularyInput>
    ): String {
        val raw = buildString {
            append(language.tag).append('|')
            append(AiResultCache.sha256Short(AiResultCache.normalizeForKey(passage))).append('|')
            questions.forEach { q ->
                append(q.questionId).append(':').append(q.isCorrect).append(':')
                    .append(AiResultCache.normalizeForKey(q.questionText)).append(':')
                    .append(AiResultCache.normalizeForKey(q.userChoice)).append(';')
            }
            append('|')
            vocab.forEach { v ->
                append(AiResultCache.normalizeForKey(v.term)).append(':')
                    .append(AiResultCache.sha256Short(AiResultCache.normalizeForKey(v.contextSentence))).append(';')
            }
        }
        return "a2:${AiResultCache.sha256Short(raw)}"
    }

    private fun requestWithModelThinking(
        baseRequest: GeminiGenerateRequest,
        model: String,
        stripThinking: Boolean
    ): GeminiGenerateRequest {
        val modelThinkingConfig = if (stripThinking) {
            null
        } else {
            thinkingConfigForModel(model, baseRequest.generationConfig?.thinkingConfig)
        }
        return baseRequest.copy(
            generationConfig = baseRequest.generationConfig?.copy(thinkingConfig = modelThinkingConfig)
        )
    }

    private fun logHttpError(agentLabel: String, model: String, response: Response<GeminiGenerateResponse>) {
        if (BuildConfig.DEBUG) {
            val errorBody = response.errorBody()?.string().orEmpty().take(500)
            Log.e(tag, "$agentLabel API error model=$model HTTP ${response.code()}: $errorBody")
        } else {
            Log.e(tag, "$agentLabel API error model=$model HTTP ${response.code()}")
        }
    }

    private fun elapsedMillis(startedNs: Long): Long =
        ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)

    private suspend fun resolveEffectiveApiKey(): String? {
        val storedKey = apiKeyDataStore?.apiKeyFlow?.firstOrNull()?.trim().orEmpty()
        val effectiveApiKey = storedKey.ifBlank { apiKey.trim() }
        if (effectiveApiKey.isBlank() || effectiveApiKey == "MY_GEMINI_API_KEY" || effectiveApiKey == "PLACEHOLDER_KEY") {
            Log.w(tag, "Gemini API key is missing or placeholder.")
            return null
        }
        return effectiveApiKey
    }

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
                        Log.w(tag, "$agentLabel HTTP 400 with thinkingConfig on $model; retrying once without thinkingConfig")
                        continue
                    }
                    if (response.code() in FALLBACK_HTTP_CODES && hasNext) {
                        val nextModel = models[index + 1]
                        Log.w(tag, "$agentLabel HTTP ${response.code()} on $model; falling back to $nextModel")
                        onModelFallback?.invoke(nextModel)
                        if (response.code() != 404 && fallbackDelayMs > 0L) delay(fallbackDelayMs)
                        break
                    }
                    return model to response
                } catch (e: TimeoutCancellationException) {
                    if (hasNext) {
                        val nextModel = models[index + 1]
                        Log.w(tag, "$agentLabel TimeoutCancellationException on $model; falling back to $nextModel")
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
                        Log.w(tag, "$agentLabel SocketTimeoutException on $model; falling back to $nextModel")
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
        const val MAX_REPAIR_ATTEMPTS = 1
        const val MAX_BLIND_SOLVE_CALLS = 1
        private const val MAX_REPAIRABLE_QUESTIONS = 5
        private const val MAX_PASSAGE_CONTEXT_CHARS = 4000
        private const val AGENT_1_MAX_OUTPUT_TOKENS = 8192
        private const val AGENT_1_REPAIR_MAX_OUTPUT_TOKENS = 2048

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
