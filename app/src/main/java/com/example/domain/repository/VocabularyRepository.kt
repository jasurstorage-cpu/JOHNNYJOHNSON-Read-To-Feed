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
     * Batch updates sync/export status for multiple vocabulary entries in a single query.
     */
    suspend fun updateExportStatusBatch(ids: List<String>, status: ExportStatus)

    /**
     * Updates translation, transcription, and optionally normalized base word and example sentence,
     * updating translationStatus independently without touching article highlights.
     */
    suspend fun updateTranslation(
        id: String,
        translation: String,
        transcription: String = "",
        status: TranslationStatus = TranslationStatus.Translated,
        word: String = "",
        example: String = ""
    )

    /**
     * Updates only the user-editable translation/meaning for [id], keeping Korean word and context untouched.
     */
    suspend fun updateMeaning(
        id: String,
        translation: String,
        status: TranslationStatus = TranslationStatus.Translated
    )

    /**
     * Updates both Korean word and translation/meaning for [id] without modifying article passages or highlights.
     */
    suspend fun updateWordAndMeaning(
        id: String,
        word: String,
        translation: String,
        status: TranslationStatus = TranslationStatus.Translated
    )

    /**
     * Returns true if [word] (trimmed) is already saved for [readingId].
     */
    suspend fun existsForReading(readingId: String, word: String): Boolean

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

    companion object {
        const val UNLINKED_GROUP_ID = "__unlinked_general__"
    }
}
