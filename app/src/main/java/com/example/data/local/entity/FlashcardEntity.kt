package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "flashcards",
    indices = [
        Index(value = ["normalizedKey"], unique = true),
        Index(value = ["status", "priorityBoost", "dueEpochMs"])
    ]
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val headword: String,
    val normalizedKey: String,
    val pronunciation: String? = null,
    val hanja: String? = null,
    val levelTag: String? = null,
    val meaningRu: String = "",
    val meaningEn: String = "",
    val status: String = STATUS_INBOX,
    val seenCount: Int = 1,
    val sourceArticleIdsJson: String = "[]",
    val examplesJson: String = "[]",
    val note: String? = null,
    val isLeech: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val priorityBoost: Int = 0,
    // FSRS-7 state columns (ready for Part 3)
    val cardState: String = STATE_NEW,
    val stabilityLong: Double = 0.0,
    val stabilityShort: Double = 0.0,
    val difficulty: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewEpochMs: Long? = null,
    val dueEpochMs: Long = 0L
) {
    companion object {
        const val STATUS_INBOX = "INBOX"
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ARCHIVED = "ARCHIVED"

        const val STATE_NEW = "NEW"
        const val STATE_LEARNING = "LEARNING"
        const val STATE_REVIEW = "REVIEW"
        const val STATE_RELEARNING = "RELEARNING"
    }
}
