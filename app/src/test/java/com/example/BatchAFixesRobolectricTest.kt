package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupPreferencesDto
import com.example.data.backup.ReadingBackupDto
import com.example.data.backup.StudyStatsBackupDto
import com.example.data.backup.VocabularyBackupDto
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.StudyTimeRecorder
import com.example.data.local.TopikDatabase
import com.example.data.local.dao.StudyStatsDao
import com.example.data.local.entity.ImportedBackupEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.dto.GeminiCandidate
import com.example.data.remote.dto.GeminiContentResponse
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiPartResponse
import com.example.data.remote.dto.GeminiThinkingConfig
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
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BatchAFixesRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: TopikDatabase
    private lateinit var dataStore: ApiKeyDataStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dataStore = ApiKeyDataStore(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `thinkingConfigForModel sends model-appropriate config and omits unsupported models`() {
        val gemini3 = GeminiApiClient.thinkingConfigForModel(
            "gemini-3.8-flash",
            GeminiThinkingConfig(thinkingLevel = "low")
        )
        assertEquals("low", gemini3?.thinkingLevel)
        assertNull(gemini3?.thinkingBudget)

        val gemini4 = GeminiApiClient.thinkingConfigForModel(
            "gemini-4-hydrogen",
            GeminiThinkingConfig(thinkingLevel = "minimal")
        )
        assertEquals("minimal", gemini4?.thinkingLevel)
        assertNull(gemini4?.thinkingBudget)

        assertNull(GeminiApiClient.thinkingConfigForModel("gemini-2.5-flash", GeminiThinkingConfig(thinkingLevel = "low")))
        assertNull(GeminiApiClient.thinkingConfigForModel("gemini-2.5-flash-lite", GeminiThinkingConfig(thinkingLevel = "low")))
        assertNull(GeminiApiClient.thinkingConfigForModel("gemini-2.0-flash", GeminiThinkingConfig(thinkingLevel = "low")))
        assertNull(GeminiApiClient.thinkingConfigForModel("unknown-model", GeminiThinkingConfig(thinkingLevel = "low")))
    }

    @Test
    fun `Agent 1 retries same model once without thinkingConfig on HTTP 400`() = runBlocking {
        val recordedThinking = mutableListOf<Pair<String, GeminiThinkingConfig?>>()
        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                recordedThinking.add(model to request.generationConfig?.thinkingConfig)
                return if (model == "gemini-3.8-flash" && request.generationConfig?.thinkingConfig != null) {
                    Response.error(
                        400,
                        "Unknown field thinkingConfig".toResponseBody("application/json".toMediaType())
                    )
                } else {
                    Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContentResponse(
                                        parts = listOf(GeminiPartResponse(text = "invalid-json"))
                                    )
                                )
                            )
                        )
                    )
                }
            }
        }

        val client = GeminiApiClient(
            apiKey = "test-key",
            customApiService = fakeService,
            fallbackDelayMs = 0L
        )
        client.generateTopikReading(topic = "문화", level = TopikLevel.LEVEL_3)

        assertEquals(2, recordedThinking.size)
        assertEquals("gemini-3.8-flash", recordedThinking[0].first)
        assertEquals("low", recordedThinking[0].second?.thinkingLevel)
        assertEquals("gemini-3.8-flash", recordedThinking[1].first)
        assertNull(recordedThinking[1].second)
    }

    @Test
    fun `StudyStatsDao rollback does not bump weeklyCookies or overwrite topik3BonusesToday`() = runBlocking {
        val dao = db.studyStatsDao()
        val futureEpoch = 1_800_000_000_000L
        val pastEpoch = futureEpoch - 86_400_000L * 2

        dao.upsert(
            StudyStatsEntity(
                id = StudyStatsEntity.SINGLETON_ID,
                totalCookies = 40,
                weeklyCookies = 15,
                lastResetWeekId = "2027-W02",
                lastTopik3BonusDate = "2027-01-15",
                topik3BonusesToday = 2,
                maxObservedEpochMillis = futureEpoch,
                updatedAt = futureEpoch
            )
        )

        dao.awardQuizBonusAndArticle(
            bonusCookies = 10,
            incrementArticlesRead = true,
            currentWeekId = "2027-W02",
            incrementTopik3BonusDate = "2027-01-13",
            isClockRolledBack = false,
            updatedAt = pastEpoch
        )

        val stats = dao.getStats()!!
        assertEquals(50, stats.totalCookies)
        assertEquals(15, stats.weeklyCookies)
        assertEquals(2, stats.topik3BonusesToday)
        assertEquals("2027-01-15", stats.lastTopik3BonusDate)
        assertEquals(futureEpoch, stats.maxObservedEpochMillis)
    }

    @Test
    fun `StudyStatsDao preserves +1 spare carrot cap when New Year 2026 reward is imported`() = runBlocking {
        val dao = db.studyStatsDao()
        val now = 1_767_225_600_000L
        val maxBase = StudyProgressCalculator.MAX_SPARE_CARROTS

        dao.upsert(
            StudyStatsEntity(
                id = StudyStatsEntity.SINGLETON_ID,
                totalCookies = 100,
                weeklyCookies = 20,
                weeklyValidArticlesCount = StudyProgressCalculator.WEEKLY_STAMP_TARGET - 1,
                weeklySealClaimed = false,
                weeklyStreakCount = StudyProgressCalculator.WEEKS_PER_SPARE_CARROT - 1,
                spareCarrotsCount = maxBase,
                lastResetWeekId = "2026-W01",
                maxObservedEpochMillis = now,
                updatedAt = now
            )
        )
        dao.awardSpareCarrot(
            delta = 1,
            currentWeekId = "2026-W01",
            updatedAt = now,
            idempotencyKey = StudyStatsDao.NEW_YEAR_2026_SPARE_CARROT_KEY
        )
        assertEquals(maxBase + 1, dao.getStats()!!.spareCarrotsCount)

        // Subsequent weekly seal reward must respect maxBase + 1 rather than clamping back to maxBase
        dao.awardQuizBonusAndArticle(
            bonusCookies = 5,
            incrementArticlesRead = true,
            currentWeekId = "2026-W01",
            recordValidWeeklyArticle = true,
            updatedAt = now + 1000L
        )
        assertEquals(maxBase + 1, dao.getStats()!!.spareCarrotsCount)
    }

    @Test
    fun `BackupManager rejects negative studyStats and dangling vocab sourceReadingId`() {
        val negativeStatsPayload = BackupPayload(
            backupVersion = BackupManager.CURRENT_BACKUP_VERSION,
            backupId = "bad-stats",
            exportedAt = 1_760_000_000_000L,
            studyStats = StudyStatsBackupDto(totalCookies = -5)
        )
        val negResult = runCatching { BackupManager.validatePayload(negativeStatsPayload) }
        assertTrue(negResult.isFailure)

        val danglingVocabPayload = BackupPayload(
            backupVersion = BackupManager.CURRENT_BACKUP_VERSION,
            backupId = "dangling-vocab",
            exportedAt = 1_760_000_000_000L,
            readings = listOf(
                ReadingBackupDto(
                    id = "r1",
                    title = "t",
                    topic = "topic",
                    level = TopikLevel.LEVEL_3.displayName,
                    passage = "한국어 글",
                    createdAt = 1_760_000_000_000L
                )
            ),
            vocabulary = listOf(
                VocabularyBackupDto(
                    id = "v1",
                    word = "단어",
                    translationStatus = "Pending",
                    learningStatus = "New",
                    exportStatus = "None",
                    sourceReadingId = "missing-reading-id"
                )
            )
        )
        val danglingResult = runCatching { BackupManager.validatePayload(danglingVocabPayload) }
        assertTrue(danglingResult.isFailure)

        // Null/blank sourceReadingId (unlinked word) remains valid
        val unlinkedVocabPayload = danglingVocabPayload.copy(
            vocabulary = listOf(
                danglingVocabPayload.vocabulary.first().copy(sourceReadingId = null)
            )
        )
        BackupManager.validatePayload(unlinkedVocabPayload)
    }

    @Test
    fun `BackupManager preserves event spare carrot on rollback merge and retries unapplied preferences`() = runBlocking {
        val manager = BackupManager(db, dataStore, Dispatchers.IO)
        val now = 1_767_225_600_000L
        val backupId = "event-carrot-backup"
        val maxBase = StudyProgressCalculator.MAX_SPARE_CARROTS

        val payload = BackupPayload(
            backupVersion = BackupManager.CURRENT_BACKUP_VERSION,
            backupId = backupId,
            exportedAt = now,
            studyStats = StudyStatsBackupDto(
                totalCookies = 120,
                spareCarrotsCount = maxBase + 1,
                lastResetWeekId = "2026-W01",
                maxObservedEpochMillis = now + 86_400_000L, // triggers backupRolledBack path
                updatedAt = now
            ),
            preferences = BackupPreferencesDto(
                appTheme = AppTheme.WARM_CHARCOAL.storageKey,
                language = "ru",
                newYear2026Unlocked = true
            )
        )

        val outcome = manager.restoreFromPayload(payload, nowMillis = now).getOrThrow()
        assertFalse(outcome.alreadyImported)
        assertEquals(maxBase + 1, db.studyStatsDao().getStats()!!.spareCarrotsCount)
        assertEquals(AppTheme.WARM_CHARCOAL, dataStore.appThemeFlow.first())

        // Simulate a prior import whose prefs were not yet marked applied
        val retryBackupId = "retry-prefs-backup"
        db.studyStatsDao().insertImportedBackupIfAbsent(
            ImportedBackupEntity(backupKey = retryBackupId, importedAt = now)
        )
        dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
        val retryPayload = payload.copy(
            backupId = retryBackupId,
            studyStats = StudyStatsBackupDto(totalCookies = 999, updatedAt = now),
            preferences = BackupPreferencesDto(
                appTheme = AppTheme.WARM_CHARCOAL.storageKey,
                language = "en",
                newYear2026Unlocked = false
            )
        )
        val retryOutcome = manager.restoreFromPayload(retryPayload, nowMillis = now).getOrThrow()
        assertTrue(retryOutcome.alreadyImported)
        // Stats were NOT double-counted/applied, while missing prefs were retried and restored
        assertEquals(120, db.studyStatsDao().getStats()!!.totalCookies)
        assertEquals(AppTheme.WARM_CHARCOAL, dataStore.appThemeFlow.first())
    }

    @Test
    fun `StudyTimeRecorder invokes bonus callback outside mutex and clears session seconds on exception`() = runBlocking {
        val callbackStarted = CompletableDeferred<Unit>()
        val releaseCallback = CompletableDeferred<Unit>()
        var failNextQuiz = false

        val fakeRepo = object : ReadingRepository {
            override fun getAllReadings(): Flow<List<Reading>> = emptyFlow()
            override fun getReadingSummaries(limit: Int): Flow<List<ReadingSummary>> = emptyFlow()
            override fun getReadingSummariesByDayRange(startMillis: Long, endMillis: Long): Flow<List<ReadingSummary>> = emptyFlow()
            override fun getReadingCountFlow(): Flow<Int> = flowOf(0)
            override suspend fun getReadingCount(): Int = 0
            override fun getSavedArticleSummaries(limit: Int): Flow<List<SavedArticleSummary>> = emptyFlow()
            override fun getSavedArticleCountFlow(): Flow<Int> = flowOf(0)
            override fun getReadingsByLevel(level: TopikLevel): Flow<List<Reading>> = emptyFlow()
            override fun getReadingWithQuestions(readingId: String): Flow<ReadingWithQuestions?> = flowOf(null)
            override suspend fun generateAndSaveReading(topic: String, level: TopikLevel): Result<ReadingWithQuestions> =
                Result.failure(UnsupportedOperationException())
            override suspend fun saveUserProgress(readingId: String, answers: Map<String, Int>, score: Int) {}
            override suspend fun updateQuestionExplanations(explanationsByQuestionId: Map<String, String>) {}
            override fun getUserProgress(readingId: String): Flow<UserProgress?> = flowOf(null)
            override fun getActivityTimestamps(): Flow<List<Long>> = flowOf(emptyList())
            override fun getQualifiedStudyDates(): Flow<List<String>> = flowOf(emptyList())
            override suspend fun refreshStaleStudyStats(timestampMillis: Long) {}
            override fun getStudyStats(): Flow<StudyStatsSnapshot> = flowOf(StudyStatsSnapshot())
            override fun getTotalStudySeconds(): Flow<Long> = flowOf(0L)
            override suspend fun addStudySeconds(deltaSeconds: Long, timestampMillis: Long, readingId: String?) {}
            override suspend fun completeArticleQuiz(
                readingId: String,
                sessionSeconds: Long,
                correctCount: Int,
                totalQuestions: Int,
                timestampMillis: Long
            ): QuizBonusEvent? {
                if (failNextQuiz) throw IllegalStateException("boom")
                return QuizBonusEvent(
                    readingId = readingId,
                    bonusCookies = 10,
                    blockedByAntiClicker = false,
                    timestampMs = timestampMillis
                )
            }
            override suspend fun deleteReading(readingId: String) {}
        }

        val recorder = StudyTimeRecorder(
            readingRepository = fakeRepo,
            ioDispatcher = Dispatchers.IO,
            onLegitimateBonusCookiesAwarded = { _, _ ->
                callbackStarted.complete(Unit)
                releaseCallback.await()
            }
        )

        // Part 1: Verify callback runs without holding mutex
        recorder.recordStudySecondsAsync(seconds = 120L, readingId = "r-1")
        withTimeout(2_000L) {
            while (recorder.getArticleSessionSeconds("r-1") < 120L) {
                delay(10L)
            }
        }
        recorder.recordQuizCompletionAsync(readingId = "r-1", correctCount = 8, totalQuestions = 10)
        withTimeout(2_000L) { callbackStarted.await() }
        // Session seconds were already cleared in finally even before callback completes
        assertEquals(0L, recorder.getArticleSessionSeconds("r-1"))
        // Another operation requiring the mutex completes while the bonus callback is still suspended
        recorder.recordStudySecondsAsync(seconds = 15L, readingId = "r-2")
        withTimeout(2_000L) {
            while (recorder.getArticleSessionSeconds("r-2") < 15L) {
                delay(10L)
            }
        }
        assertEquals(15L, recorder.getArticleSessionSeconds("r-2"))
        releaseCallback.complete(Unit)

        // Part 2: Verify exception still clears articleSessionSeconds
        failNextQuiz = true
        recorder.recordStudySecondsAsync(seconds = 60L, readingId = "r-err")
        withTimeout(2_000L) {
            while (recorder.getArticleSessionSeconds("r-err") < 60L) {
                delay(10L)
            }
        }
        recorder.recordQuizCompletionAsync(readingId = "r-err", correctCount = 5, totalQuestions = 10)
        withTimeout(2_000L) {
            while (recorder.getArticleSessionSeconds("r-err") != 0L) {
                delay(10L)
            }
        }
        assertEquals(0L, recorder.getArticleSessionSeconds("r-err"))
    }
}
