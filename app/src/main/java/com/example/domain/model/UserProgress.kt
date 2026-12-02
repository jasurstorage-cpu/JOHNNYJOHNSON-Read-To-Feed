package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Domain model representing a user's test attempt on a reading passage.
 * [answers] maps questionId to the 0-based selected option index (0..3).
 */
@Immutable
data class UserProgress(
    val readingId: String,
    val answers: Map<String, Int>,
    val score: Int,
    val completedAt: Long = System.currentTimeMillis()
)
