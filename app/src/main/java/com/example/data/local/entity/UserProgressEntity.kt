package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.UserProgress

@Entity(
    tableName = "user_progress",
    foreignKeys = [
        ForeignKey(
            entity = ReadingEntity::class,
            parentColumns = ["id"],
            childColumns = ["readingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["completedAt"])
    ]
)
data class UserProgressEntity(
    @PrimaryKey
    @ColumnInfo(name = "readingId")
    val readingId: String,

    @ColumnInfo(name = "answers")
    val answers: Map<String, Int>,

    @ColumnInfo(name = "score")
    val score: Int,

    @ColumnInfo(name = "completedAt")
    val completedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): UserProgress {
        return UserProgress(
            readingId = readingId,
            answers = answers,
            score = score,
            completedAt = completedAt
        )
    }

    companion object {
        fun fromDomain(domain: UserProgress): UserProgressEntity {
            return UserProgressEntity(
                readingId = domain.readingId,
                answers = domain.answers,
                score = domain.score,
                completedAt = domain.completedAt
            )
        }
    }
}
