package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.VocabularyEntity
import kotlinx.coroutines.flow.Flow

data class VocabularyDedupKey(
    val sourceReadingId: String?,
    val word: String
)

@Dao
interface VocabularyDao {

    @Query("SELECT * FROM vocabulary ORDER BY updatedAt DESC")
    fun getAllVocabulary(): Flow<List<VocabularyEntity>>

    @Query(
        """
        SELECT * FROM vocabulary
        WHERE sourceReadingId = :readingId
        ORDER BY updatedAt DESC
        LIMIT :limit
        """
    )
    fun getVocabularyForReadingPaged(readingId: String, limit: Int): Flow<List<VocabularyEntity>>

    @Query("SELECT COUNT(*) FROM vocabulary WHERE sourceReadingId = :readingId")
    fun getVocabularyCountForReading(readingId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM vocabulary WHERE sourceReadingId = :readingId")
    suspend fun getVocabularyCountForReadingOnce(readingId: String): Int

    @Query(
        """
        SELECT * FROM vocabulary
        WHERE sourceReadingId IS NULL
           OR TRIM(sourceReadingId) = ''
           OR sourceReadingId NOT IN (SELECT id FROM readings)
        ORDER BY updatedAt DESC
        LIMIT :limit
        """
    )
    fun getUnlinkedVocabularyPaged(limit: Int): Flow<List<VocabularyEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM vocabulary
        WHERE sourceReadingId IS NULL
           OR TRIM(sourceReadingId) = ''
           OR sourceReadingId NOT IN (SELECT id FROM readings)
        """
    )
    fun getUnlinkedVocabularyCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM vocabulary
        WHERE sourceReadingId IS NULL
           OR TRIM(sourceReadingId) = ''
           OR sourceReadingId NOT IN (SELECT id FROM readings)
        ORDER BY updatedAt DESC
        """
    )
    fun getUnlinkedVocabularyAll(): Flow<List<VocabularyEntity>>

    /**
     * Highly optimized reactive query supporting independent filtering across
     * translationStatus, learningStatus, exportStatus, sourceReadingId, and textual search.
     */
    @Query("""
        SELECT * FROM vocabulary
        WHERE (:translationStatus IS NULL OR translationStatus = :translationStatus)
          AND (:learningStatus IS NULL OR learningStatus = :learningStatus)
          AND (:exportStatus IS NULL OR exportStatus = :exportStatus)
          AND (:sourceReadingId IS NULL OR sourceReadingId = :sourceReadingId)
          AND (
                :query = '' 
                OR word LIKE '%' || :query || '%' ESCAPE '\'
                OR translation LIKE '%' || :query || '%' ESCAPE '\'
                OR example LIKE '%' || :query || '%' ESCAPE '\'
              )
        ORDER BY updatedAt DESC
    """)
    fun getVocabularyFiltered(
        query: String = "",
        translationStatus: String? = null,
        learningStatus: String? = null,
        exportStatus: String? = null,
        sourceReadingId: String? = null
    ): Flow<List<VocabularyEntity>>

    @Query("""
        SELECT * FROM vocabulary 
        WHERE word LIKE '%' || :query || '%' ESCAPE '\'
           OR translation LIKE '%' || :query || '%' ESCAPE '\'
        ORDER BY updatedAt DESC
    """)
    fun searchVocabulary(query: String): Flow<List<VocabularyEntity>>

    @Query("SELECT * FROM vocabulary WHERE learningStatus = :status ORDER BY updatedAt DESC")
    fun getByLearningStatus(status: String): Flow<List<VocabularyEntity>>

    @Query("SELECT * FROM vocabulary WHERE translationStatus = :status ORDER BY updatedAt DESC")
    fun getByTranslationStatus(status: String): Flow<List<VocabularyEntity>>

    @Query("SELECT * FROM vocabulary WHERE exportStatus = 'NeedsExport' ORDER BY createdAt ASC")
    fun getPendingExportVocabulary(): Flow<List<VocabularyEntity>>

    @Query("SELECT * FROM vocabulary WHERE id = :id LIMIT 1")
    fun getById(id: String): Flow<VocabularyEntity?>

    @Query("UPDATE vocabulary SET learningStatus = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateLearningStatus(id: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE vocabulary SET exportStatus = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateExportStatus(id: String, status: String, updatedAt: Long = System.currentTimeMillis())

    /**
     * Batch-updates `exportStatus` for the supplied vocabulary [ids].
     * Callers must chunk [ids] to at most 500 items per invocation to stay safely under
     * SQLite's bind-parameter limit (handled by `VocabularyRepositoryImpl.updateExportStatusBatch`).
     */
    @Query("UPDATE vocabulary SET exportStatus = :status, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun updateExportStatusBatch(ids: List<String>, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("""
        UPDATE vocabulary 
        SET word = CASE WHEN :word != '' THEN :word ELSE word END,
            translation = :translation, 
            transcription = CASE WHEN :transcription != '' THEN :transcription ELSE transcription END,
            example = CASE WHEN :example != '' THEN :example ELSE example END,
            translationStatus = :status, 
            updatedAt = :updatedAt 
        WHERE id = :id
    """)
    suspend fun updateTranslation(
        id: String,
        translation: String,
        transcription: String = "",
        status: String,
        word: String = "",
        example: String = "",
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT EXISTS(SELECT 1 FROM vocabulary WHERE sourceReadingId = :readingId AND TRIM(word) = TRIM(:word))")
    suspend fun existsForReading(readingId: String, word: String): Boolean

    @Query("""
        UPDATE vocabulary
        SET translation = :translation,
            translationStatus = :status,
            updatedAt = :updatedAt
        WHERE id = :id
    """)
    suspend fun updateMeaning(
        id: String,
        translation: String,
        status: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE vocabulary
        SET word = :word,
            translation = :translation,
            translationStatus = :status,
            updatedAt = :updatedAt
        WHERE id = :id
    """)
    suspend fun updateWordAndMeaning(
        id: String,
        word: String,
        translation: String,
        status: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM vocabulary ORDER BY createdAt ASC")
    suspend fun getAllVocabularyOnce(): List<VocabularyEntity>

    @Query("SELECT sourceReadingId, word FROM vocabulary")
    suspend fun getAllVocabularyDedupKeysOnce(): List<VocabularyDedupKey>

    @Query("DELETE FROM vocabulary")
    suspend fun deleteAllVocabulary()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVocabulary(item: VocabularyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<VocabularyEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfAbsent(items: List<VocabularyEntity>)

    @Query("DELETE FROM vocabulary WHERE id = :id")
    suspend fun deleteVocabularyById(id: String)

    @Query("SELECT * FROM vocabulary WHERE sourceReadingId = :readingId")
    suspend fun getVocabularyByReadingIdOnce(readingId: String): List<VocabularyEntity>

    @Query("SELECT * FROM vocabulary WHERE id IN (:ids)")
    suspend fun getVocabularyByIdsOnce(ids: List<String>): List<VocabularyEntity>

    @Query("DELETE FROM vocabulary WHERE id IN (:ids)")
    suspend fun deleteVocabularyByIds(ids: List<String>)

    @Query("DELETE FROM vocabulary WHERE sourceReadingId = :readingId")
    suspend fun deleteVocabularyByReadingId(readingId: String)

    @Query("SELECT COUNT(*) FROM vocabulary")
    fun getVocabularyCount(): Flow<Int>
}
