package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.FlashcardEntity
import com.example.data.local.entity.ReviewLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FlashcardDao {

    @Query("SELECT * FROM flashcards ORDER BY priorityBoost DESC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<FlashcardEntity>>

    @Query(
        """
        SELECT * FROM flashcards
        WHERE status = 'ACTIVE' AND dueEpochMs <= :nowEpochMs
        ORDER BY priorityBoost DESC, dueEpochMs ASC, createdAtEpochMs ASC
        """
    )
    fun observeDueActive(nowEpochMs: Long): Flow<List<FlashcardEntity>>

    @Query(
        """
        SELECT * FROM flashcards
        WHERE status = 'ACTIVE' AND dueEpochMs <= :nowEpochMs
        ORDER BY priorityBoost DESC, dueEpochMs ASC, createdAtEpochMs ASC
        """
    )
    suspend fun getDueActive(nowEpochMs: Long): List<FlashcardEntity>

    @Query(
        """
        SELECT COUNT(*) FROM flashcards
        WHERE status = 'ACTIVE' AND dueEpochMs <= :nowEpochMs
        """
    )
    fun observeDueActiveCount(nowEpochMs: Long): Flow<Int>

    @Query(
        """
        SELECT * FROM flashcards
        WHERE status = 'INBOX'
        ORDER BY seenCount DESC, priorityBoost DESC, createdAtEpochMs DESC
        """
    )
    fun observeInbox(): Flow<List<FlashcardEntity>>

    @Query("SELECT COUNT(*) FROM flashcards WHERE status = 'INBOX'")
    fun observeInboxCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM flashcards")
    suspend fun countAll(): Int

    @Query("SELECT * FROM flashcards WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FlashcardEntity?

    @Query("SELECT * FROM flashcards WHERE normalizedKey = :normalizedKey LIMIT 1")
    suspend fun getByNormalizedKey(normalizedKey: String): FlashcardEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFlashcard(entity: FlashcardEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<FlashcardEntity>): List<Long>

    @Update
    suspend fun updateFlashcard(entity: FlashcardEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReviewLog(log: ReviewLogEntity): Long

    @Query("SELECT * FROM review_logs WHERE id = :logId LIMIT 1")
    suspend fun getReviewLogById(logId: Long): ReviewLogEntity?

    @Query("SELECT * FROM review_logs ORDER BY reviewedAtEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatestReviewLog(): ReviewLogEntity?

    @Query("SELECT * FROM review_logs WHERE cardId = :cardId ORDER BY reviewedAtEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatestReviewLogForCard(cardId: Long): ReviewLogEntity?

    @Query("DELETE FROM review_logs WHERE id = :logId")
    suspend fun deleteReviewLogById(logId: Long)

    @Query("SELECT COUNT(*) FROM review_logs WHERE studyDayKey = :studyDayKey")
    fun observeReviewCountForStudyDay(studyDayKey: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM review_logs WHERE studyDayKey >= :startDayKey AND studyDayKey <= :endDayKey")
    suspend fun countReviewsInStudyDayRange(startDayKey: String, endDayKey: String): Int

    @Query("SELECT COUNT(DISTINCT cardId) FROM review_logs WHERE studyDayKey = :studyDayKey AND prevState = 'NEW'")
    suspend fun countNewCardsReviewedForStudyDay(studyDayKey: String): Int

    @Query("SELECT COUNT(DISTINCT cardId) FROM review_logs WHERE studyDayKey = :studyDayKey AND prevState = 'NEW'")
    fun observeNewCardsReviewedForStudyDay(studyDayKey: String): Flow<Int>

    @Query("SELECT * FROM flashcards WHERE status = 'ACTIVE'")
    suspend fun getAllActive(): List<FlashcardEntity>

    @Query("SELECT * FROM flashcards WHERE status = 'ACTIVE'")
    fun observeAllActive(): Flow<List<FlashcardEntity>>

    @Query("UPDATE flashcards SET note = :note, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :cardId")
    suspend fun updateCardNote(cardId: Long, note: String?, updatedAtEpochMs: Long)

    @Query("UPDATE flashcards SET status = 'ARCHIVED', updatedAtEpochMs = :updatedAtEpochMs WHERE id = :cardId")
    suspend fun archiveCardById(cardId: Long, updatedAtEpochMs: Long)

    @Query("SELECT * FROM flashcards ORDER BY id ASC")
    suspend fun getAllOnce(): List<FlashcardEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFlashcardIfAbsent(entity: FlashcardEntity): Long

    @Query("SELECT * FROM review_logs ORDER BY id ASC")
    suspend fun getAllReviewLogsOnce(): List<ReviewLogEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReviewLogsIgnore(logs: List<ReviewLogEntity>): List<Long>

    @Query("DELETE FROM flashcards WHERE id IN (:ids)")
    suspend fun deleteFlashcardsByIds(ids: List<Long>)
}
