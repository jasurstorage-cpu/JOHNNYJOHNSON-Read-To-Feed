package com.example.domain.service

import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel

/**
 * Pipeline #1: Content Generator Contract.
 * Generates an original Korean reading passage for a given topic and TOPIK level,
 * along with strictly 10 questions covering all 10 canonical TOPIK reading categories.
 */
interface ReadingGenerationService {
    suspend fun generateReading(
        topic: String,
        level: TopikLevel
    ): Result<ReadingWithQuestions>
}
