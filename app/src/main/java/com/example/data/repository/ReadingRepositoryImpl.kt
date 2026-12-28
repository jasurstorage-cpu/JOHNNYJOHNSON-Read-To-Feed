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
import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.Reading
import com.example.domain.model.ReadingSummary
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.TopikLevel
import com.example.domain.model.UserProgress
import com.example.domain.repository.ReadingRepository
import com.example.ui.common.LocalDayUtil
import com.example.ui.common.ReadingMarkupCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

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
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
    private val onStudyStatsUpdated: (() -> Unit)? = null,
    private val onReadingGenerated: (suspend (Reading) -> Unit)? = null,
    private val onReadingDeleted: (suspend (readingId: String, deleteLinkedWords: Boolean) -> Unit)? = null
) : ReadingRepository {

    @Volatile
    private var lastStudySecondsRefreshAtMs: Long = 0L

    private val hotCache = object : LinkedHashMap<String, ReadingWithQuestions>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ReadingWithQuestions>?): Boolean {
            return size > MAX_HOT_CACHE_SIZE
        }
    }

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
            relation?.toDomain()?.also(::cacheReading) ?: run {
                removeCachedReading(readingId)
                null
            }
        }
    }

    override fun getCachedReading(readingId: String): ReadingWithQuestions? {
        if (readingId.isBlank()) return null
        return synchronized(hotCache) { hotCache[readingId] }
    }

    override fun cacheReading(aggregate: ReadingWithQuestions) {
        synchronized(hotCache) {
            hotCache[aggregate.reading.id] = aggregate
        }
    }

    override suspend fun preloadReading(readingId: String) {
        if (readingId.isBlank()) return
        val cached = getCachedReading(readingId)
        val aggregate = cached ?: withContext(Dispatchers.IO) {
            readingDao.getReadingWithQuestionsOnce(readingId)?.toDomain()
        }?.also(::cacheReading) ?: return
        // Pre-parse markup off the main thread so frame 1 of Reader/HistoryDetail is pure draw.
        if (ReadingMarkupCache.get(aggregate.reading.id, aggregate.reading.passage) == null) {
            withContext(Dispatchers.Default) {
                ReadingMarkupCache.getOrParse(
                    readingId = aggregate.reading.id,
                    passage = aggregate.reading.passage,
                    questions = aggregate.questions
                )
            }
        }
    }

    private fun removeCachedReading(readingId: String) {
        synchronized(hotCache) {
            hotCache.remove(readingId)
        }
        ReadingMarkupCache.remove(readingId)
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

        cacheReading(readingWithQuestions)
        onReadingGenerated?.invoke(readingWithQuestions.reading)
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
        val domainProgress = progressEntity.toDomain()
        synchronized(hotCache) {
            hotCache[readingId]?.let { existing ->
                hotCache[readingId] = existing.copy(userProgress = domainProgress)
            }
        }
    }

    override suspend fun updateQuestionExplanations(explanationsByQuestionId: Map<String, String>) {
        if (explanationsByQuestionId.isEmpty()) return
        runInTransaction {
            explanationsByQuestionId.forEach { (questionId, explanation) ->
                if (explanation.isNotBlank()) {
                    questionDao.updateExplanation(questionId, explanation.trim())
                }
            }
        }
        synchronized(hotCache) {
            for (id in hotCache.keys.toList()) {
                val agg = hotCache[id] ?: continue
                if (agg.questions.any { it.id in explanationsByQuestionId }) {
                    val updatedQuestions = agg.questions.map { q ->
                        val nextExp = explanationsByQuestionId[q.id]?.trim()
                        if (!nextExp.isNullOrBlank()) q.copy(explanation = nextExp) else q
                    }
                    hotCache[id] = agg.copy(questions = updatedQuestions)
                }
            }
        }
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

    override fun getQualifiedStudyDates(): Flow<List<String>> {
        return studyStatsDao?.observeQualifiedDates() ?: flowOf(emptyList())
    }

    override suspend fun ensureStudyStatsInitialized(timestampMillis: Long) {
        val weekId = LocalDayUtil.studyIsoWeekId(timestampMillis)
        studyStatsDao?.ensureInitialized(
            currentWeekId = weekId,
            nowMillis = timestampMillis
        )
        onStudyStatsUpdated?.invoke()
    }

    override suspend fun refreshStaleStudyStats(timestampMillis: Long) {
        val weekId = LocalDayUtil.studyIsoWeekId(timestampMillis)
        val todayDate = LocalDayUtil.studyDayDateString(timestampMillis)
        val yesterdayDate = LocalDayUtil.yesterdayStudyDayDateString(timestampMillis)
        studyStatsDao?.refreshStaleRollovers(
            currentWeekId = weekId,
            todayDate = todayDate,
            yesterdayDate = yesterdayDate,
            updatedAt = timestampMillis
        )
        onStudyStatsUpdated?.invoke()
    }

    override fun getStudyStats(): Flow<StudyStatsSnapshot> {
        return studyStatsDao?.observeStats()?.map { it?.toDomain() ?: StudyStatsSnapshot() }
            ?: flowOf(StudyStatsSnapshot())
    }

    override fun getTotalStudySeconds(): Flow<Long> {
        return studyStatsDao?.observeTotalStudySeconds() ?: flowOf(0L)
    }

    override suspend fun addStudySeconds(
        deltaSeconds: Long,
        timestampMillis: Long,
        readingId: String?
    ) {
        if (deltaSeconds <= 0L) return
        val weekId = LocalDayUtil.studyIsoWeekId(timestampMillis)
        val todayDate = LocalDayUtil.studyDayDateString(timestampMillis)
        val yesterdayDate = LocalDayUtil.yesterdayStudyDayDateString(timestampMillis)
        runInTransaction {
            studyStatsDao?.addStudySeconds(
                deltaSeconds = deltaSeconds,
                currentWeekId = weekId,
                todayDate = todayDate,
                yesterdayDate = yesterdayDate,
                updatedAt = timestampMillis
            )
            if (!readingId.isNullOrBlank()) {
                readingDao.addReadingStudySeconds(readingId, deltaSeconds)
            }
        }
        val now = System.currentTimeMillis()
        if (now - lastStudySecondsRefreshAtMs >= STUDY_SECONDS_WIDGET_DEBOUNCE_MS) {
            lastStudySecondsRefreshAtMs = now
            onStudyStatsUpdated?.invoke()
        }
    }

    override suspend fun completeArticleQuiz(
        readingId: String,
        sessionSeconds: Long,
        correctCount: Int,
        totalQuestions: Int,
        timestampMillis: Long
    ): QuizBonusEvent? {
        if (readingId.isBlank()) return null
        val statsDao = studyStatsDao ?: return null
        var emittedEvent: QuizBonusEvent? = null
        val currentWeekId = LocalDayUtil.studyIsoWeekId(timestampMillis)
        val todayDate = LocalDayUtil.studyDayDateString(timestampMillis)

        runInTransaction {
            if (readingDao.isQuizBonusClaimed(readingId) == true) return@runInTransaction

            val meta = readingDao.getReadingMeta(readingId) ?: return@runInTransaction
            val level = TopikLevel.fromDisplayName(meta.level)
            val passageLength = meta.passageLength
            val wordsSaved = vocabularyDao.getVocabularyCountForReadingOnce(readingId)

            val existingStats = statsDao.getStats()
            val rolledBack = StudyProgressCalculator.isClockRolledBack(
                nowMillis = timestampMillis,
                maxObservedEpochMillis = existingStats?.maxObservedEpochMillis ?: 0L
            )
            val isFirstBiteEligible = existingStats?.lastFirstBiteDate != todayDate
            val effectiveTopik3BonusesToday = if (existingStats?.lastTopik3BonusDate == todayDate) {
                existingStats.topik3BonusesToday.coerceAtLeast(0)
            } else {
                0
            }

            val reward = StudyProgressCalculator.calculateQuizReward(
                level = level,
                correctCount = correctCount,
                totalQuestions = totalQuestions,
                sessionSeconds = sessionSeconds,
                passageLength = passageLength,
                wordsSavedForReading = wordsSaved,
                isFirstBiteEligible = isFirstBiteEligible,
                topik3BonusesToday = effectiveTopik3BonusesToday,
                isClockRolledBack = rolledBack
            )

            if (!reward.passedAntiClickerGate) {
                // Do NOT mark quizBonusClaimed or count weekly stamps; prompt the user gently.
                emittedEvent = QuizBonusEvent(
                    readingId = readingId,
                    bonusCookies = 0,
                    isReviewBonus = false,
                    blockedByAntiClicker = true,
                    timestampMs = timestampMillis
                )
                return@runInTransaction
            }

            val newlyClaimed = readingDao.markQuizBonusClaimedIfUnclaimed(readingId) > 0
            if (!newlyClaimed) return@runInTransaction

            val passedGateScore = correctCount >= StudyProgressCalculator.LEVEL_GATE_MIN_SCORE
            val incLevel4Plus = passedGateScore && (level == TopikLevel.LEVEL_4 || level == TopikLevel.LEVEL_5_6)
            val incLevel56 = passedGateScore && level == TopikLevel.LEVEL_5_6

            val weeklySealAwarded = statsDao.awardQuizBonusAndArticle(
                bonusCookies = reward.totalCookies,
                incrementArticlesRead = true,
                currentWeekId = currentWeekId,
                newFirstBiteDate = if (reward.awardedFirstBite) todayDate else null,
                incrementTopik3BonusDate = if (reward.consumedTopik3BonusSlot) todayDate else null,
                recordValidWeeklyArticle = true,
                incrementLevel4Plus = incLevel4Plus,
                incrementLevel56 = incLevel56,
                isClockRolledBack = rolledBack,
                updatedAt = timestampMillis
            )

            val totalAwarded = reward.totalCookies +
                if (weeklySealAwarded) StudyProgressCalculator.WEEKLY_STAMP_SEAL_BONUS else 0
            if (totalAwarded > 0) {
                emittedEvent = QuizBonusEvent(
                    readingId = readingId,
                    bonusCookies = totalAwarded,
                    isReviewBonus = false,
                    blockedByAntiClicker = false,
                    weeklySealAwarded = weeklySealAwarded,
                    timestampMs = timestampMillis
                )
            }
        }
        if (emittedEvent != null && emittedEvent?.blockedByAntiClicker != true) {
            onStudyStatsUpdated?.invoke()
        }
        return emittedEvent
    }

    override suspend fun addReviewSeconds(
        readingId: String,
        deltaSeconds: Long,
        hasInteracted: Boolean,
        timestampMillis: Long
    ): QuizBonusEvent? {
        if (readingId.isBlank() || deltaSeconds <= 0L) return null
        val statsDao = studyStatsDao ?: return null
        var emittedEvent: QuizBonusEvent? = null
        val currentWeekId = LocalDayUtil.studyIsoWeekId(timestampMillis)

        runInTransaction {
            if (!readingDao.hasAnyExplanation(readingId)) return@runInTransaction

            readingDao.addReadingReviewSeconds(readingId, deltaSeconds)
            if (!hasInteracted) return@runInTransaction

            val existingStats = statsDao.getStats()
            val rolledBack = StudyProgressCalculator.isClockRolledBack(
                nowMillis = timestampMillis,
                maxObservedEpochMillis = existingStats?.maxObservedEpochMillis ?: 0L
            )
            if (rolledBack) return@runInTransaction

            val newlyClaimed = readingDao.claimReviewBonusIfEligible(
                id = readingId,
                minSeconds = StudyProgressCalculator.REVIEW_BONUS_MIN_SECONDS
            ) > 0
            if (!newlyClaimed) return@runInTransaction

            statsDao.awardQuizBonusAndArticle(
                bonusCookies = StudyProgressCalculator.REVIEW_BONUS_COOKIES,
                incrementArticlesRead = false,
                currentWeekId = currentWeekId,
                isClockRolledBack = false,
                updatedAt = timestampMillis
            )
            emittedEvent = QuizBonusEvent(
                readingId = readingId,
                bonusCookies = StudyProgressCalculator.REVIEW_BONUS_COOKIES,
                isReviewBonus = true,
                timestampMs = timestampMillis
            )
        }
        if (emittedEvent != null) {
            onStudyStatsUpdated?.invoke()
        }
        return emittedEvent
    }

    override suspend fun claimPerfectScoreReviewBonus(
        readingId: String,
        correctCount: Int,
        totalQuestions: Int,
        timestampMillis: Long
    ): QuizBonusEvent? {
        if (readingId.isBlank() || totalQuestions <= 0 || correctCount != totalQuestions) {
            return null
        }
        val statsDao = studyStatsDao ?: return null
        var emittedEvent: QuizBonusEvent? = null
        val currentWeekId = LocalDayUtil.studyIsoWeekId(timestampMillis)

        runInTransaction {
            val actualQuestionCount = questionDao.getQuestionCountForReadingOnce(readingId)
            if (actualQuestionCount <= 0 || correctCount != actualQuestionCount) {
                return@runInTransaction
            }
            val existingStats = statsDao.getStats()
            val rolledBack = StudyProgressCalculator.isClockRolledBack(
                nowMillis = timestampMillis,
                maxObservedEpochMillis = existingStats?.maxObservedEpochMillis ?: 0L
            )
            if (rolledBack) return@runInTransaction
            if (!readingDao.hasAnyExplanation(readingId)) return@runInTransaction
            val newlyClaimed = readingDao.claimReviewBonusNow(readingId) > 0
            if (!newlyClaimed) return@runInTransaction

            statsDao.awardQuizBonusAndArticle(
                bonusCookies = StudyProgressCalculator.REVIEW_BONUS_COOKIES,
                incrementArticlesRead = false,
                currentWeekId = currentWeekId,
                isClockRolledBack = false,
                updatedAt = timestampMillis
            )
            emittedEvent = QuizBonusEvent(
                readingId = readingId,
                bonusCookies = StudyProgressCalculator.REVIEW_BONUS_COOKIES,
                isReviewBonus = true,
                timestampMs = timestampMillis
            )
        }
        if (emittedEvent != null) {
            onStudyStatsUpdated?.invoke()
        }
        return emittedEvent
    }

    override suspend fun awardSpareCarrot(timestampMillis: Long) {
        val currentWeekId = LocalDayUtil.studyIsoWeekId(timestampMillis)
        studyStatsDao?.awardSpareCarrot(
            delta = 1,
            currentWeekId = currentWeekId,
            updatedAt = timestampMillis,
            idempotencyKey = StudyStatsDao.NEW_YEAR_2026_SPARE_CARROT_KEY
        )
        onStudyStatsUpdated?.invoke()
    }

    override suspend fun setReadingPinned(readingId: String, pinned: Boolean) {
        readingDao.setPinned(readingId, pinned)
        synchronized(hotCache) {
            hotCache[readingId]?.let { existing ->
                hotCache[readingId] = existing.copy(reading = existing.reading.copy(isPinned = pinned))
            }
        }
    }

    override suspend fun deleteReading(readingId: String, deleteLinkedWords: Boolean) {
        readingDao.deleteReadingWithOptions(
            id = readingId,
            deleteLinkedWords = deleteLinkedWords
        )
        if (deleteLinkedWords) {
            onReadingDeleted?.invoke(readingId, true)
        }
        removeCachedReading(readingId)
    }

    override suspend fun deleteReading(readingId: String) {
        deleteReading(readingId = readingId, deleteLinkedWords = false)
    }

    override fun getUnreadQueuedReadings(limit: Int): Flow<List<ReadingSummary>> {
        return readingDao.getUnreadQueuedReadings(
            excludedId = TopikSeedData.SAMPLE_READING_ID,
            limit = limit.coerceAtLeast(1)
        ).map { tuples -> tuples.map { it.toDomain() } }
    }

    override fun getUnreadQueuedCountFlow(): Flow<Int> {
        return readingDao.getUnreadQueuedCountFlow(TopikSeedData.SAMPLE_READING_ID)
    }

    override suspend fun getUnreadQueuedCount(): Int {
        return readingDao.getUnreadQueuedCount(TopikSeedData.SAMPLE_READING_ID)
    }

    companion object {
        internal const val STUDY_SECONDS_WIDGET_DEBOUNCE_MS = 10_000L
        internal const val MAX_HOT_CACHE_SIZE = 8
    }
}
