package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "review_logs",
    indices = [
        Index(value = ["cardId"]),
        Index(value = ["studyDayKey"]),
        Index(value = ["reviewedAtEpochMs"])
    ]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val cardId: Long,
    val rating: Int,
    val reviewedAtEpochMs: Long,
    val studyDayKey: String,
    // Full prior card snapshot for exact persistent Undo
    val prevState: String,
    val prevStabilityLong: Double,
    val prevStabilityShort: Double,
    val prevDifficulty: Double,
    val prevReps: Int,
    val prevLapses: Int,
    val prevLastReviewEpochMs: Long?,
    val prevDueEpochMs: Long,
    val prevIsLeech: Boolean
)
