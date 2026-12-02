package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation
import com.example.domain.model.ReadingWithQuestions

data class ReadingWithQuestionsRelation(
    @Embedded
    val reading: ReadingEntity,

    @Relation(
        parentColumn = "id",
        entityColumn = "readingId"
    )
    val questions: List<QuestionEntity>,

    @Relation(
        parentColumn = "id",
        entityColumn = "readingId"
    )
    val progress: UserProgressEntity? = null
) {
    fun toDomain(): ReadingWithQuestions {
        return ReadingWithQuestions(
            reading = reading.toDomain(),
            questions = questions.map { it.toDomain() },
            userProgress = progress?.toDomain()
        )
    }
}
