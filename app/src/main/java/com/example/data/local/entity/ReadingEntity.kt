package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Reading
import com.example.domain.model.TopikLevel

@Entity(
    tableName = "readings",
    indices = [
        Index(value = ["level"]),
        Index(value = ["createdAt"]),
        Index(value = ["isPinned", "createdAt"])
    ]
)
data class ReadingEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "topic")
    val topic: String,

    @ColumnInfo(name = "level")
    val level: String,

    @ColumnInfo(name = "passage")
    val passage: String,

    @ColumnInfo(name = "createdAt")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "quizBonusClaimed", defaultValue = "0")
    val quizBonusClaimed: Boolean = false,

    @ColumnInfo(name = "studySeconds", defaultValue = "0")
    val studySeconds: Long = 0L,

    @ColumnInfo(name = "reviewBonusClaimed", defaultValue = "0")
    val reviewBonusClaimed: Boolean = false,

    @ColumnInfo(name = "reviewActiveSeconds", defaultValue = "0")
    val reviewActiveSeconds: Long = 0L,

    @ColumnInfo(name = "isPinned", defaultValue = "0")
    val isPinned: Boolean = false
) {
    fun toDomain(): Reading {
        return Reading(
            id = id,
            title = title,
            topic = topic,
            level = TopikLevel.fromDisplayName(level),
            passage = passage,
            createdAt = createdAt,
            quizBonusClaimed = quizBonusClaimed,
            studySeconds = studySeconds,
            reviewBonusClaimed = reviewBonusClaimed,
            reviewActiveSeconds = reviewActiveSeconds,
            isPinned = isPinned
        )
    }

    companion object {
        fun fromDomain(domain: Reading): ReadingEntity {
            return ReadingEntity(
                id = domain.id,
                title = domain.title,
                topic = domain.topic,
                level = domain.level.displayName,
                passage = domain.passage,
                createdAt = domain.createdAt,
                quizBonusClaimed = domain.quizBonusClaimed,
                studySeconds = domain.studySeconds,
                reviewBonusClaimed = domain.reviewBonusClaimed,
                reviewActiveSeconds = domain.reviewActiveSeconds,
                isPinned = domain.isPinned
            )
        }
    }
}
