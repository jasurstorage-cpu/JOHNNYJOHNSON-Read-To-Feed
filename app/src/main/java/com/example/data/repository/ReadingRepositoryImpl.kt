package com.example.data.repository

import com.example.data.local.dao.QuestionDao
import com.example.data.local.dao.ReadingDao
import com.example.data.local.dao.StudyStatsDao
import com.example.data.local.dao.UserProgressDao
import com.example.data.local.dao.VocabularyDao
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.fallback.TopikSeedData
import com.example.domain.model.Reading
import com.example.domain.model.ReadingSummary
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.TopikLevel
import com.example.domain.model.UserProgress
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Offline-first implementation of [ReadingRepository].
 * Coordinates Room local persistence and Gemini AI generation.
 */
class ReadingRepositoryImpl(
    private val readingDao: ReadingDao,
    private val questionDao: QuestionDao,
    private val userProgressDao: UserProgressDao,
    private val vocabularyDao: VocabularyDao,
    private val geminiApiClient: GeminiApiClient,
    private val studyStatsDao: StudyStatsDao? = null,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() }
) : ReadingRepository {

    override fun getAllReadings(): Flow<List<Reading>> {
        return readingDao.getAllReadings().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getReadingSummaries(limit: Int): Flow<List<ReadingSummary>> {
        return readingDao.getReadingSummaries(limit).map { tuples ->
            tuples.map { it.toDomain() }
        }
    }

    override fun getReadingSummariesByDayRange(
        startMillis: Long,
        endMillis: Long
    ): Flow<List<ReadingSummary>> {
        return readingDao.getReadingSummariesByDayRange(startMillis, endMillis).map { tuples ->
            tuples.map { it.toDomain() }
        }
    }

    override fun getReadingCountFlow(): Flow<Int> = readingDao.getReadingCountFlow()

    override suspend fun getReadingCount(): Int = readingDao.getReadingCount()

    override fun getSavedArticleSummaries(limit: Int): Flow<List<SavedArticleSummary>> {
        return readingDao.getSavedArticleSummaries(limit).map { tuples ->
            tuples.map { it.toDomain() }
        }
    }

    override fun getSavedArticleCountFlow(): Flow<Int> = readingDao.getSavedArticleCountFlow()

    override fun getReadingsByLevel(level: TopikLevel): Flow<List<Reading>> {
        return readingDao.getReadingsByLevel(level.displayName).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getReadingWithQuestions(readingId: String): Flow<ReadingWithQuestions?> {
        return readingDao.getReadingWithQuestions(readingId).map { relation ->
            relation?.toDomain()
        }
    }

    override suspend fun generateAndSaveReading(
        topic: String,
        level: TopikLevel
    ): Result<ReadingWithQuestions> {
        val result = geminiApiClient.generateTopikReading(topic, level)
        if (result.isFailure) {
            return Result.failure(result.exceptionOrNull() ?: Exception("Failed to generate reading"))
        }

        val (readingWithQuestions, vocabularyList) = result.getOrThrow()

        runInTransaction {
            readingDao.insertReading(ReadingEntity.fromDomain(readingWithQuestions.reading))
            questionDao.insertQuestions(readingWithQuestions.questions.map { QuestionEntity.fromDomain(it) })
            if (vocabularyList.isNotEmpty()) {
                vocabularyDao.insertAll(vocabularyList.map { VocabularyEntity.fromDomain(it) })
            }
        }

        return Result.success(readingWithQuestions)
    }

    override suspend fun saveUserProgress(
        readingId: String,
        answers: Map<String, Int>,
        score: Int
    ) {
        val progressEntity = UserProgressEntity(
            readingId = readingId,
            answers = answers,
            score = score,
            completedAt = System.currentTimeMillis()
        )
        userProgressDao.insertOrUpdateProgress(progressEntity)
    }

    override fun getUserProgress(readingId: String): Flow<UserProgress?> {
        return userProgressDao.getProgressByReadingId(readingId).map { it?.toDomain() }
    }

    override fun getActivityTimestamps(): Flow<List<Long>> {
        return combine(
            readingDao.getRecentReadingTimestamps(TopikSeedData.SAMPLE_READING_ID),
            userProgressDao.getRecentCompletedTimestamps()
        ) { readingTimes, progressTimes ->
            readingTimes + progressTimes
        }
    }

    override fun getTotalStudySeconds(): Flow<Long> {
        return studyStatsDao?.observeTotalStudySeconds() ?: flowOf(0L)
    }

    override suspend fun addStudySeconds(deltaSeconds: Long) {
        if (deltaSeconds <= 0L) return
        studyStatsDao?.addStudySeconds(deltaSeconds = deltaSeconds)
    }

    override suspend fun deleteReading(readingId: String) {
        readingDao.deleteReadingById(readingId)
    }
}
