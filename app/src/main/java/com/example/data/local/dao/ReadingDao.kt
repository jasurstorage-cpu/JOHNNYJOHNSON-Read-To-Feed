package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.ReadingWithQuestionsRelation
import com.example.domain.model.ReadingSummary
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.TopikLevel
import kotlinx.coroutines.flow.Flow

data class ReadingMergeMeta(
    val id: String,
    val quizBonusClaimed: Boolean = false,
    val studySeconds: Long = 0L
)

data class ReadingSummaryTuple(
    val id: String,
    val title: String,
    val topic: String,
    val level: String,
    val snippet: String,
    val createdAt: Long,
    val quizBonusClaimed: Boolean = false,
    val studySeconds: Long = 0L,
    val answers: Map<String, Int>? = null,
    val progressScore: Int? = null,
    val totalQuestions: Int = 0,
    val isPinned: Boolean = false
) {
    fun toDomain(): ReadingSummary {
        val answered = answers?.size ?: 0
        val completed = quizBonusClaimed || (totalQuestions > 0 && answered >= totalQuestions)
        return ReadingSummary(
            id = id,
            title = title,
            topic = topic,
            level = TopikLevel.fromDisplayName(level),
            snippet = snippet,
            createdAt = createdAt,
            answeredCount = answered,
            totalQuestions = totalQuestions,
            score = if (completed) progressScore ?: 0 else null,
            isCompleted = completed,
            studySeconds = studySeconds.coerceAtLeast(0L),
            isPinned = isPinned
        )
    }
}

data class SavedArticleSummaryTuple(
    val id: String,
    val title: String,
    val topic: String,
    val level: String,
    val snippet: String,
    val createdAt: Long,
    val wordCount: Int,
    val isPinned: Boolean = false
) {
    fun toDomain(): SavedArticleSummary = SavedArticleSummary(
        reading = ReadingSummary(
            id = id,
            title = title,
            topic = topic,
            level = TopikLevel.fromDisplayName(level),
            snippet = snippet,
            createdAt = createdAt,
            isPinned = isPinned
        ),
        wordCount = wordCount
    )
}

data class ReadingQuizMeta(
    val level: String,
    val passageLength: Int
)

@Dao
interface ReadingDao {

    @Query("SELECT * FROM readings ORDER BY isPinned DESC, createdAt DESC")
    fun getAllReadings(): Flow<List<ReadingEntity>>

    @Query(
        """
        SELECT
            r.id,
            r.title,
            r.topic,
            r.level,
            SUBSTR(r.passage, 1, 140) AS snippet,
            r.createdAt,
            r.quizBonusClaimed,
            r.studySeconds,
            p.answers AS answers,
            p.score AS progressScore,
            (SELECT COUNT(*) FROM questions q WHERE q.readingId = r.id) AS totalQuestions,
            r.isPinned
        FROM readings r
        LEFT JOIN user_progress p ON p.readingId = r.id
        ORDER BY r.isPinned DESC, r.createdAt DESC
        LIMIT :limit
        """
    )
    fun getReadingSummaries(limit: Int): Flow<List<ReadingSummaryTuple>>

    @Query("SELECT COUNT(*) FROM readings")
    fun getReadingCountFlow(): Flow<Int>

    @Query(
        """
        SELECT r.id, r.title, r.topic, r.level, SUBSTR(r.passage, 1, 140) AS snippet, r.createdAt, COUNT(v.id) AS wordCount, r.isPinned
        FROM readings r
        INNER JOIN vocabulary v ON v.sourceReadingId = r.id
        GROUP BY r.id
        ORDER BY r.isPinned DESC, r.createdAt DESC
        LIMIT :limit
        """
    )
    fun getSavedArticleSummaries(limit: Int): Flow<List<SavedArticleSummaryTuple>>

    @Query(
        """
        SELECT COUNT(DISTINCT r.id)
        FROM readings r
        INNER JOIN vocabulary v ON v.sourceReadingId = r.id
        """
    )
    fun getSavedArticleCountFlow(): Flow<Int>

    @Query("SELECT * FROM readings WHERE level = :level ORDER BY isPinned DESC, createdAt DESC")
    fun getReadingsByLevel(level: String): Flow<List<ReadingEntity>>

    @Query("SELECT * FROM readings WHERE id = :id LIMIT 1")
    fun getReadingById(id: String): Flow<ReadingEntity?>

    @Transaction
    @Query("SELECT * FROM readings WHERE id = :id LIMIT 1")
    fun getReadingWithQuestions(id: String): Flow<ReadingWithQuestionsRelation?>

    @Transaction
    @Query("SELECT * FROM readings WHERE id = :id LIMIT 1")
    suspend fun getReadingWithQuestionsOnce(id: String): ReadingWithQuestionsRelation?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReading(reading: ReadingEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReadingIfAbsent(reading: ReadingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadings(readings: List<ReadingEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReadingsIfAbsent(readings: List<ReadingEntity>): List<Long>

    @Query("UPDATE readings SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM user_progress WHERE readingId = :readingId")
    suspend fun deleteUserProgressForReading(readingId: String)

    @Query("DELETE FROM questions WHERE readingId = :readingId")
    suspend fun deleteQuestionsForReading(readingId: String)

    @Query("DELETE FROM vocabulary WHERE sourceReadingId = :readingId")
    suspend fun deleteVocabularyForReading(readingId: String)

    @Query("UPDATE vocabulary SET sourceReadingId = NULL WHERE sourceReadingId = :readingId")
    suspend fun unlinkVocabularyForReading(readingId: String)

    @Query("DELETE FROM readings WHERE id = :id")
    suspend fun deleteReadingRowById(id: String)

    @Transaction
    suspend fun deleteReadingWithOptions(id: String, deleteLinkedWords: Boolean) {
        deleteUserProgressForReading(id)
        deleteQuestionsForReading(id)
        if (deleteLinkedWords) {
            deleteVocabularyForReading(id)
        } else {
            unlinkVocabularyForReading(id)
        }
        deleteReadingRowById(id)
    }

    @Transaction
    suspend fun deleteReadingById(id: String) {
        deleteReadingWithOptions(id = id, deleteLinkedWords = false)
    }

    @Query("SELECT COUNT(*) FROM readings")
    suspend fun getReadingCount(): Int

    @Query(
        """
        SELECT
            r.id,
            r.title,
            r.topic,
            r.level,
            SUBSTR(r.passage, 1, 140) AS snippet,
            r.createdAt,
            r.quizBonusClaimed,
            r.studySeconds,
            p.answers AS answers,
            p.score AS progressScore,
            (SELECT COUNT(*) FROM questions q WHERE q.readingId = r.id) AS totalQuestions,
            r.isPinned
        FROM readings r
        LEFT JOIN user_progress p ON p.readingId = r.id
        WHERE (r.createdAt >= :startMillis AND r.createdAt < :endMillis)
           OR (p.completedAt >= :startMillis AND p.completedAt < :endMillis)
        ORDER BY r.isPinned DESC, r.createdAt DESC
        """
    )
    fun getReadingSummariesByDayRange(startMillis: Long, endMillis: Long): Flow<List<ReadingSummaryTuple>>

    @Query("SELECT level FROM readings WHERE id = :id LIMIT 1")
    suspend fun getReadingLevel(id: String): String?

    @Query("SELECT level, LENGTH(passage) AS passageLength FROM readings WHERE id = :id LIMIT 1")
    suspend fun getReadingMeta(id: String): ReadingQuizMeta?

    @Query("UPDATE readings SET studySeconds = studySeconds + :deltaSeconds WHERE id = :id")
    suspend fun addReadingStudySeconds(id: String, deltaSeconds: Long)

    @Query("UPDATE readings SET reviewActiveSeconds = reviewActiveSeconds + :deltaSeconds WHERE id = :id")
    suspend fun addReadingReviewSeconds(id: String, deltaSeconds: Long)

    @Query("UPDATE readings SET reviewBonusClaimed = 1 WHERE id = :id AND reviewBonusClaimed = 0 AND reviewActiveSeconds >= :minSeconds")
    suspend fun claimReviewBonusIfEligible(id: String, minSeconds: Long): Int

    @Query("UPDATE readings SET reviewBonusClaimed = 1 WHERE id = :id AND reviewBonusClaimed = 0")
    suspend fun claimReviewBonusNow(id: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM questions WHERE readingId = :readingId AND TRIM(explanation) != '')")
    suspend fun hasAnyExplanation(readingId: String): Boolean

    @Query("UPDATE readings SET quizBonusClaimed = 1 WHERE id = :id AND quizBonusClaimed = 0")
    suspend fun markQuizBonusClaimedIfUnclaimed(id: String): Int

    @Query("SELECT quizBonusClaimed FROM readings WHERE id = :id LIMIT 1")
    suspend fun isQuizBonusClaimed(id: String): Boolean?

    @Query("SELECT createdAt FROM readings WHERE id != :excludedId ORDER BY createdAt DESC")
    fun getRecentReadingTimestamps(excludedId: String): Flow<List<Long>>

    @Query(
        """
        SELECT
            r.id,
            r.title,
            r.topic,
            r.level,
            SUBSTR(r.passage, 1, 140) AS snippet,
            r.createdAt,
            r.quizBonusClaimed,
            r.studySeconds,
            p.answers AS answers,
            p.score AS progressScore,
            (SELECT COUNT(*) FROM questions q WHERE q.readingId = r.id) AS totalQuestions,
            r.isPinned
        FROM readings r
        LEFT JOIN user_progress p ON p.readingId = r.id
        WHERE r.quizBonusClaimed = 0 AND r.id != :excludedId
        ORDER BY r.isPinned DESC, r.createdAt ASC
        LIMIT :limit
        """
    )
    fun getUnreadQueuedReadings(excludedId: String, limit: Int): Flow<List<ReadingSummaryTuple>>

    @Query("SELECT COUNT(*) FROM readings WHERE quizBonusClaimed = 0 AND id != :excludedId")
    fun getUnreadQueuedCountFlow(excludedId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM readings WHERE quizBonusClaimed = 0 AND id != :excludedId")
    suspend fun getUnreadQueuedCount(excludedId: String): Int

    @Query(
        """
        SELECT id FROM readings
        WHERE quizBonusClaimed = 0 AND id != :excludedId
        ORDER BY isPinned DESC, createdAt ASC
        LIMIT 1
        """
    )
    suspend fun getFirstUnreadQueuedReadingId(excludedId: String): String?

    @Query("SELECT * FROM readings ORDER BY createdAt ASC")
    suspend fun getAllReadingsOnce(): List<ReadingEntity>

    @Query("SELECT id, quizBonusClaimed, studySeconds FROM readings")
    suspend fun getAllReadingMergeMetasOnce(): List<ReadingMergeMeta>

    @Query("DELETE FROM readings")
    suspend fun deleteAllReadings()
}
