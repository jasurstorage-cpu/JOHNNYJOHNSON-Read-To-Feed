package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Domain aggregate holding a Reading passage along with its 10 TOPIK questions
 * and optional user progress.
 */
@Immutable
data class ReadingWithQuestions(
    val reading: Reading,
    val questions: List<Question>,
    val userProgress: UserProgress? = null
)
