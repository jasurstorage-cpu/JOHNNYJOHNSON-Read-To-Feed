package com.example.domain.repository

import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.Reading
import com.example.domain.model.ReadingSummary
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.TopikLevel
import com.example.domain.model.UserProgress
import kotlinx.coroutines.flow.Flow

/**
 * Clean domain repository for TOPIK Reading passages, questions, and test results.
 */
interface ReadingRepository {
    /**
     * Emits all saved reading passages ordered by creation date descending.
     */
    fun getAllReadings(): Flow<List<Reading>>

    /**
     * Emits lightweight reading summaries up to [limit] ordered by creation date descending.
     */
    fun getReadingSummaries(limit: Int): Flow<List<ReadingSummary>>

    /**
     * Emits lightweight reading summaries created or completed within [startMillis, endMillis).
     */
    fun getReadingSummariesByDayRange(startMillis: Long, endMillis: Long): Flow<List<ReadingSummary>>

    /**
     * Emits total reading count for pagination state.
     */
    fun getReadingCountFlow(): Flow<Int>

    /**
     * Returns total count of stored readings as a one-shot suspend query.
     */
    suspend fun getReadingCount(): Int

    /**
     * Emits lightweight saved-article summaries joined with vocabulary word counts up to [limit].
     */
    fun getSavedArticleSummaries(limit: Int): Flow<List<SavedArticleSummary>>

    /**
     * Emits total count of distinct articles containing saved vocabulary.
     */
    fun getSavedArticleCountFlow(): Flow<Int>

    /**
     * Emits reading passages filtered by target TOPIK level.
     */
    fun getReadingsByLevel(level: TopikLevel): Flow<List<Reading>>

    /**
     * Emits a single reading with its 10 questions and optional user test attempt.
     */
    fun getReadingWithQuestions(readingId: String): Flow<ReadingWithQuestions?>

    /**
     * Generates a new Korean reading passage and 10 TOPIK questions via Gemini API.
     * Automatically persists into local Room database and returns the generated domain aggregate.
     */
    suspend fun generateAndSaveReading(topic: String, level: TopikLevel): Result<ReadingWithQuestions>

    /**
     * Records the user's answers and score for a completed reading test.
     */
    suspend fun saveUserProgress(readingId: String, answers: Map<String, Int>, score: Int)

    /**
     * Emits progress for a specific reading test.
     */
    fun getUserProgress(readingId: String): Flow<UserProgress?>

    /**
     * Emits combined activity timestamps from readings and completed quiz sessions
     * for computing the streak calendar without loading full entities.
     */
    fun getActivityTimestamps(): Flow<List<Long>>

    /**
     * Emits full Room study stats snapshot (cookies, time, streak, weekly goal, articles read).
     */
    fun getStudyStats(): Flow<StudyStatsSnapshot>

    /**
     * Emits cumulative active study time in seconds across all reading and quiz/review sessions.
     */
    fun getTotalStudySeconds(): Flow<Long>

    /**
     * Atomically increments persisted active study time, converts pending seconds into cookies,
     * handles Monday local ISO-week rollover, and updates the 5-minute daily streak.
     */
    suspend fun addStudySeconds(deltaSeconds: Long, timestampMillis: Long = System.currentTimeMillis())

    /**
     * Evaluates quiz accuracy bonus on first completion of [readingId] (`!quizBonusClaimed`),
     * increments `articlesReadCount` once per unique article, awards bonus cookies cleanly,
     * and returns a [QuizBonusEvent] when bonus cookies > 0.
     */
    suspend fun completeArticleQuiz(
        readingId: String,
        sessionSeconds: Long,
        correctCount: Int,
        totalQuestions: Int,
        timestampMillis: Long = System.currentTimeMillis()
    ): QuizBonusEvent?

    /**
     * Deletes a reading and cascaded questions.
     */
    suspend fun deleteReading(readingId: String)
}
