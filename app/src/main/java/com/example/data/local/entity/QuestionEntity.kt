package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Question
import com.example.domain.model.TopikQuestionType

@Entity(
    tableName = "questions",
    foreignKeys = [
        ForeignKey(
            entity = ReadingEntity::class,
            parentColumns = ["id"],
            childColumns = ["readingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["readingId"]),
        Index(value = ["type"])
    ]
)
data class QuestionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "readingId")
    val readingId: String,

    @ColumnInfo(name = "type")
    val type: String,

    @ColumnInfo(name = "text")
    val text: String,

    @ColumnInfo(name = "options")
    val options: List<String>,

    @ColumnInfo(name = "correctAnswer")
    val correctAnswer: Int,

    @ColumnInfo(name = "explanation")
    val explanation: String,

    @ColumnInfo(name = "evidence")
    val evidence: String
) {
    fun toDomain(): Question {
        return Question(
            id = id,
            readingId = readingId,
            type = TopikQuestionType.fromString(type),
            text = text,
            options = options,
            correctAnswer = correctAnswer,
            explanation = explanation,
            evidence = evidence
        )
    }

    companion object {
        fun fromDomain(domain: Question): QuestionEntity {
            return QuestionEntity(
                id = domain.id,
                readingId = domain.readingId,
                type = domain.type.name,
                text = domain.text,
                options = domain.options,
                correctAnswer = domain.correctAnswer,
                explanation = domain.explanation,
                evidence = domain.evidence
            )
        }
    }
}
