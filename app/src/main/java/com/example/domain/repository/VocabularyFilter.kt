package com.example.domain.repository

import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TranslationStatus

/**
 * Filter criteria for querying vocabulary with independent status dimensions.
 */
data class VocabularyFilter(
    val searchQuery: String = "",
    val translationStatus: TranslationStatus? = null,
    val learningStatus: LearningStatus? = null,
    val exportStatus: ExportStatus? = null,
    val sourceReadingId: String? = null
)
