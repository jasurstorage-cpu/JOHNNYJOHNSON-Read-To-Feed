package com.example.domain.model

import androidx.compose.runtime.Immutable
import com.example.data.remote.fallback.TopikSeedData

/**
 * Lightweight summary projection of a TOPIK reading passage used by list screens
 * to avoid loading multi-paragraph passage bodies into memory.
 */
@Immutable
data class ReadingSummary(
    val id: String,
    val title: String,
    val topic: String,
    val level: TopikLevel,
    val snippet: String = "",
    val createdAt: Long,
    val answeredCount: Int = 0,
    val totalQuestions: Int = 0,
    val score: Int? = null,
    val isCompleted: Boolean = false,
    val studySeconds: Long = 0L,
    val isPinned: Boolean = false
) {
    val isSample: Boolean
        get() = TopikSeedData.isSampleReadingId(id)
}

@Immutable
data class SavedArticleSummary(
    val reading: ReadingSummary,
    val wordCount: Int
)
