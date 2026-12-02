package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary

@Entity(
    tableName = "vocabulary",
    indices = [
        Index(value = ["translationStatus"]),
        Index(value = ["learningStatus"]),
        Index(value = ["exportStatus"]),
        Index(value = ["learningStatus", "translationStatus"]),
        Index(value = ["learningStatus", "exportStatus"]),
        Index(value = ["word"]),
        Index(value = ["sourceReadingId"])
    ]
)
data class VocabularyEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "word")
    val word: String,

    @ColumnInfo(name = "translation")
    val translation: String,

    @ColumnInfo(name = "transcription")
    val transcription: String,

    @ColumnInfo(name = "example")
    val example: String,

    @ColumnInfo(name = "exampleTranslation")
    val exampleTranslation: String,

    /**
     * Independent Status 1: NotTranslated | Translated
     */
    @ColumnInfo(name = "translationStatus")
    val translationStatus: String,

    /**
     * Independent Status 2: NotStarted | Learning | Learned
     */
    @ColumnInfo(name = "learningStatus")
    val learningStatus: String,

    /**
     * Independent Status 3: NeedsExport | Exported
     */
    @ColumnInfo(name = "exportStatus")
    val exportStatus: String,

    @ColumnInfo(name = "sourceReadingId")
    val sourceReadingId: String? = null,

    @ColumnInfo(name = "createdAt")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updatedAt")
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): Vocabulary {
        return Vocabulary(
            id = id,
            word = word,
            translation = translation,
            transcription = transcription,
            example = example,
            exampleTranslation = exampleTranslation,
            translationStatus = TranslationStatus.fromString(translationStatus),
            learningStatus = LearningStatus.fromString(learningStatus),
            exportStatus = ExportStatus.fromString(exportStatus),
            sourceReadingId = sourceReadingId,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    companion object {
        fun fromDomain(domain: Vocabulary): VocabularyEntity {
            return VocabularyEntity(
                id = domain.id,
                word = domain.word,
                translation = domain.translation,
                transcription = domain.transcription,
                example = domain.example,
                exampleTranslation = domain.exampleTranslation,
                translationStatus = domain.translationStatus.name,
                learningStatus = domain.learningStatus.name,
                exportStatus = domain.exportStatus.name,
                sourceReadingId = domain.sourceReadingId,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt
            )
        }
    }
}
