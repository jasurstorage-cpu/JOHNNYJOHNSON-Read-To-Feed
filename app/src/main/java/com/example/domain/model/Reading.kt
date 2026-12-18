package com.example.domain.model

import androidx.compose.runtime.Immutable
import com.example.data.remote.fallback.TopikSeedData

/**
 * Domain model representing a TOPIK reading passage.
 */
@Immutable
data class Reading(
    val id: String,
    val title: String,
    val topic: String,
    val level: TopikLevel,
    val passage: String,
    val createdAt: Long = System.currentTimeMillis(),
    val quizBonusClaimed: Boolean = false,
    val studySeconds: Long = 0L,
    val reviewBonusClaimed: Boolean = false,
    val reviewActiveSeconds: Long = 0L,
    val isPinned: Boolean = false
) {
    val isSample: Boolean
        get() = TopikSeedData.isSampleReadingId(id)
}
