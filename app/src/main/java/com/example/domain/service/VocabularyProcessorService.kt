package com.example.domain.service

import com.example.domain.model.Vocabulary
import kotlinx.coroutines.flow.Flow

/**
 * Pipeline #2: Lexical Processor Contract.
 * Lightweight asynchronous service invoked on word tap or batch term extraction.
 * Produces a Room-ready [Vocabulary] model with English translation, romanization,
 * example translation, and initialized independent statuses.
 */
interface VocabularyProcessorService {
    suspend fun processWord(
        word: String,
        contextSentence: String,
        sourceReadingId: String? = null
    ): Result<Vocabulary>

    fun processWordsBatch(
        wordsWithContext: List<Pair<String, String>>,
        sourceReadingId: String? = null
    ): Flow<Result<Vocabulary>>
}
