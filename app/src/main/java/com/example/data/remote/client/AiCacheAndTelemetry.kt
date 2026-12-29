package com.example.data.remote.client

import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionAnalysisDto
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.ai.Agent2VocabularyDto
import com.example.data.remote.dto.GeminiUsageMetadata
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest

/**
 * Per-call Gemini API telemetry captured from response `usageMetadata` and monotonic latency.
 */
data class AiCallMetrics(
    val agentLabel: String,
    val model: String,
    val promptTokens: Int,
    val outputTokens: Int,
    val thinkingTokens: Int,
    val totalTokens: Int,
    val latencyMs: Long,
    val cacheHits: Int = 0,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class AiUsageTotals(
    val callCount: Int = 0,
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val thinkingTokens: Int = 0,
    val totalTokens: Int = 0,
    val totalLatencyMs: Long = 0L,
    val totalCacheHits: Int = 0
)

/**
 * Thread-safe bounded telemetry store for tracking real Gemini token usage and latency.
 */
class AiTelemetryTracker(private val maxEntries: Int = 50) {
    private val lock = Any()
    private val entries = ArrayDeque<AiCallMetrics>()

    fun record(
        agentLabel: String,
        model: String,
        usage: GeminiUsageMetadata?,
        latencyMs: Long,
        cacheHits: Int = 0
    ): AiCallMetrics {
        val prompt = usage?.promptTokenCount ?: 0
        val output = usage?.candidatesTokenCount ?: 0
        val thinking = usage?.thoughtsTokenCount ?: 0
        val total = usage?.totalTokenCount?.takeIf { it > 0 } ?: (prompt + output + thinking)
        val metrics = AiCallMetrics(
            agentLabel = agentLabel,
            model = model,
            promptTokens = prompt,
            outputTokens = output,
            thinkingTokens = thinking,
            totalTokens = total,
            latencyMs = latencyMs.coerceAtLeast(0L),
            cacheHits = cacheHits.coerceAtLeast(0)
        )
        synchronized(lock) {
            if (entries.size >= maxEntries) {
                entries.removeFirst()
            }
            entries.addLast(metrics)
        }
        return metrics
    }

    fun recentCalls(): List<AiCallMetrics> = synchronized(lock) {
        entries.toList()
    }

    fun totals(): AiUsageTotals = synchronized(lock) {
        entries.fold(AiUsageTotals()) { acc, item ->
            AiUsageTotals(
                callCount = acc.callCount + 1,
                promptTokens = acc.promptTokens + item.promptTokens,
                outputTokens = acc.outputTokens + item.outputTokens,
                thinkingTokens = acc.thinkingTokens + item.thinkingTokens,
                totalTokens = acc.totalTokens + item.totalTokens,
                totalLatencyMs = acc.totalLatencyMs + item.latencyMs,
                totalCacheHits = acc.totalCacheHits + item.cacheHits
            )
        }
    }

    fun clear() = synchronized(lock) {
        entries.clear()
    }
}

/**
 * Thread-safe context-aware and language-aware LRU cache for Agent 2 explanations and vocabulary.
 * Prevents redundant API calls across retries, screen re-opens, and repeated vocabulary items.
 */
class AiResultCache(
    private val maxExplanations: Int = 160,
    private val maxVocabulary: Int = 320
) {
    private val lock = Any()
    private val explanationCache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > maxExplanations
        }
    }
    private val vocabularyCache = object : LinkedHashMap<String, Agent2VocabularyDto>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Agent2VocabularyDto>?): Boolean {
            return size > maxVocabulary
        }
    }

    fun explanationKey(
        language: AppLanguage,
        passage: String,
        question: Agent2QuestionInput
    ): String {
        val passageHash = sha256Short(normalizeForKey(passage))
        val payload = listOf(
            language.tag,
            passageHash,
            normalizeForKey(question.questionText),
            normalizeForKey(question.userChoice),
            normalizeForKey(question.correctOption),
            question.isCorrect.toString()
        ).joinToString("|")
        return "exp:${sha256Short(payload)}"
    }

    fun vocabularyKey(
        language: AppLanguage,
        term: String,
        contextSentence: String
    ): String {
        val payload = listOf(
            language.tag,
            normalizeForKey(term),
            sha256Short(normalizeForKey(contextSentence))
        ).joinToString("|")
        return "voc:${sha256Short(payload)}"
    }

    fun getExplanation(key: String): String? = synchronized(lock) {
        explanationCache[key]
    }

    fun putExplanation(key: String, explanation: String) {
        val cleaned = explanation.trim()
        if (cleaned.isBlank()) return
        synchronized(lock) {
            explanationCache[key] = cleaned
        }
    }

    fun getVocabulary(key: String): Agent2VocabularyDto? = synchronized(lock) {
        vocabularyCache[key]
    }

    fun putVocabulary(key: String, dto: Agent2VocabularyDto) {
        if (dto.translation.isBlank()) return
        synchronized(lock) {
            vocabularyCache[key] = dto
        }
    }

    fun clear() = synchronized(lock) {
        explanationCache.clear()
        vocabularyCache.clear()
    }

    fun buildExplanationDto(
        question: Agent2QuestionInput,
        explanation: String
    ): Agent2QuestionAnalysisDto = Agent2QuestionAnalysisDto(
        questionId = question.questionId,
        isCorrect = question.isCorrect,
        explanation = explanation
    )

    companion object {
        internal fun normalizeForKey(value: String): String {
            return value.trim().replace(Regex("\\s+"), " ").lowercase()
        }

        internal fun sha256Short(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(24)
            for (i in 0 until 12) {
                val byte = digest[i].toInt() and 0xFF
                sb.append(HEX_CHARS[byte ushr 4])
                sb.append(HEX_CHARS[byte and 0x0F])
            }
            return sb.toString()
        }

        private const val HEX_CHARS = "0123456789abcdef"
    }
}

/**
 * Deduplicates simultaneous identical in-flight network requests using coroutine [CompletableDeferred].
 * Only the first caller executes [block]; concurrent callers await its result without sending duplicate API requests.
 */
class InFlightRequestDeduplicator {
    private val mutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<Any?>>()

    @Suppress("UNCHECKED_CAST")
    suspend fun <T> runOrJoin(key: String, block: suspend () -> T): T {
        val existing: CompletableDeferred<Any?>?
        val created: CompletableDeferred<Any?>?
        mutex.withLock {
            val current = inFlight[key]
            if (current != null) {
                existing = current
                created = null
            } else {
                val deferred = CompletableDeferred<Any?>()
                inFlight[key] = deferred
                existing = null
                created = deferred
            }
        }
        if (existing != null) {
            return existing.await() as T
        }
        val ownDeferred = created!!
        return try {
            val result = block()
            ownDeferred.complete(result)
            result
        } catch (t: Throwable) {
            ownDeferred.completeExceptionally(t)
            throw t
        } finally {
            mutex.withLock {
                if (inFlight[key] === ownDeferred) {
                    inFlight.remove(key)
                }
            }
        }
    }
}
