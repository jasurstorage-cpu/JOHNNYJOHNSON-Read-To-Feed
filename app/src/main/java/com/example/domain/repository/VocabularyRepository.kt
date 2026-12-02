package com.example.domain.repository

import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import kotlinx.coroutines.flow.Flow

/**
 * Domain repository for managing Korean vocabulary with independent status dimensions.
 */
interface VocabularyRepository {
    /**
     * Emits vocabulary matching multi-dimensional filters and search query.
     */
    fun getVocabulary(filter: VocabularyFilter = VocabularyFilter()): Flow<List<Vocabulary>>

    /**
     * Emits paginated vocabulary entries belonging to [readingId] up to [limit].
     */
    fun getVocabularyForReading(readingId: String, limit: Int): Flow<List<Vocabulary>>

    /**
     * Emits total vocabulary count for [readingId] for pagination state.
     */
    fun getVocabularyCountForReading(readingId: String): Flow<Int>

    /**
     * Quick search across Korean word, translation, and example sentences.
     */
    fun searchVocabulary(query: String): Flow<List<Vocabulary>>

    /**
     * Emits vocabulary requiring export to Anki/Quizlet/CSV.
     */
    fun getPendingExportVocabulary(): Flow<List<Vocabulary>>

    /**
     * Updates student learning progress (NotStarted -> Learning -> Learned).
     */
    suspend fun updateLearningStatus(id: String, status: LearningStatus)

    /**
     * Updates sync/export status (NeedsExport -> Exported).
     */
    suspend fun updateExportStatus(id: String, status: ExportStatus)

    /**
     * Updates translation and transcription, updating translationStatus independently.
     */
    suspend fun updateTranslation(
        id: String,
        translation: String,
        transcription: String = "",
        status: TranslationStatus = TranslationStatus.Translated
    )

    /**
     * Inserts or updates a single vocabulary item.
     */
    suspend fun saveVocabulary(vocabulary: Vocabulary)

    /**
     * Batch inserts multiple vocabulary items (e.g. after reading generation).
     */
    suspend fun saveAll(items: List<Vocabulary>)

    /**
     * Deletes a vocabulary item by ID.
     */
    suspend fun deleteVocabulary(id: String)
}
