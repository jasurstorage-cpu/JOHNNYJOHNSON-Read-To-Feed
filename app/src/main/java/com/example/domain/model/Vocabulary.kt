package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Domain model representing a vocabulary entry extracted from a TOPIK reading or added manually.
 * Notice that translationStatus, learningStatus, and exportStatus are three independent dimensions.
 */
@Immutable
data class Vocabulary(
    val id: String,
    val word: String,
    val translation: String,
    val transcription: String,
    val example: String,
    val exampleTranslation: String,
    val translationStatus: TranslationStatus = TranslationStatus.NotTranslated,
    val learningStatus: LearningStatus = LearningStatus.NotStarted,
    val exportStatus: ExportStatus = ExportStatus.NeedsExport,
    val sourceReadingId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
