package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Domain model representing a TOPIK reading question with exactly 4 options.
 */
@Immutable
data class Question(
    val id: String,
    val readingId: String,
    val type: TopikQuestionType,
    val text: String,
    val options: List<String>,
    val correctAnswer: Int,
    val explanation: String,
    val evidence: String
) {
    init {
        require(options.size == 4) {
            "TOPIK questions strictly require exactly 4 options, found ${options.size}"
        }
        require(correctAnswer in 0..3) {
            "correctAnswer must be a 0-based index between 0 and 3, found $correctAnswer"
        }
    }
}
