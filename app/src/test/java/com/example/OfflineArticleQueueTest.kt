package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.TopikDatabase
import com.example.data.local.entity.ReadingEntity
import com.example.data.remote.fallback.TopikSeedData
import com.example.domain.model.OfflinePackTopics
import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.Reading
import com.example.domain.model.ReadingSummary
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.TopikLevel
import com.example.domain.model.UserProgress
import com.example.domain.repository.ReadingRepository
import com.example.ui.create.CreateReadingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OfflineArticleQueueTest {

    private lateinit var db: TopikDatabase
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `OfflinePackTopics returns distinct Korean topics and keeps user topic first`() {
        val topics = OfflinePackTopics.selectTopics(
            level = TopikLevel.LEVEL_4,
            count = 5,
            userTopic = "도시 농업과 공동체",
            recentTopics = setOf("현대 사회와 기술 발전", "도시 녹지와 환경 보호"),
            shuffle = false
        )
        assertEquals(5, topics.size)
        assertEquals(5, topics.distinct().size)
        assertEquals("도시 농업과 공동체", topics.first())
        assertFalse(topics.contains("현대 사회와 기술 발전"))
    }

    @Test
    fun `ReadingDao unread queue excludes sample reading and completed articles in FIFO order`() = runBlocking {
        val dao = db.readingDao()
        dao.insertReadings(
            listOf(
                ReadingEntity(
                    id = TopikSeedData.SAMPLE_READING_ID,
                    title = "Sample",
                    topic = "샘플",
                    level = TopikLevel.LEVEL_3.displayName,
                    passage = "샘플 지문",
                    createdAt = 100L,
                    quizBonusClaimed = false
                ),
                ReadingEntity(
                    id = "r_done",
                    title = "Done Article",
                    topic = "완료",
                    level = TopikLevel.LEVEL_4.displayName,
                    passage = "완료된 지문",
                    createdAt = 200L,
                    quizBonusClaimed = true
                ),
                ReadingEntity(
                    id = "r_old_unread",
                    title = "Old Unread",
                    topic = "첫번째",
                    level = TopikLevel.LEVEL_4.displayName,
                    passage = "읽지 않은 지문 1",
                    createdAt = 300L,
                    quizBonusClaimed = false
                ),
                ReadingEntity(
                    id = "r_new_unread",
                    title = "New Unread",
                    topic = "두번째",
                    level = TopikLevel.LEVEL_5_6.displayName,
                    passage = "읽지 않은 지문 2",
                    createdAt = 400L,
                    quizBonusClaimed = false
                )
            )
        )

        assertEquals(2, dao.getUnreadQueuedCount(TopikSeedData.SAMPLE_READING_ID))
        val queued = dao.getUnreadQueuedReadings(TopikSeedData.SAMPLE_READING_ID, limit = 5).first()
        assertEquals(listOf("r_old_unread", "r_new_unread"), queued.map { it.id })
    }

    @Test
    fun `CreateReadingViewModel enforces max queue cap of 5 and clamps selected pack size`() = runTest {
        val repo = FakeQueueReadingRepository(initialQueued = 3)
        val vm = CreateReadingViewModel(readingRepository = repo, shuffleTopics = false)
        advanceUntilIdle()

        assertEquals(3, vm.uiState.value.offlineQueueCount)
        assertEquals(2, vm.uiState.value.remainingQueueSlots)
        assertTrue(vm.uiState.value.isPackSizeEnabled(1))
        assertFalse(vm.uiState.value.isPackSizeEnabled(3))
        assertFalse(vm.uiState.value.isPackSizeEnabled(5))

        vm.onPackSizeSelected(3)
        assertEquals(1, vm.uiState.value.selectedPackSize)

        repo.setQueuedCount(5)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isQueueFull)
        vm.generateReading {}
        advanceUntilIdle()
        assertEquals(0, repo.generatedTopics.size)
    }

    @Test
    fun `Metered connection prompts confirmation before generating multi-article pack`() = runTest {
        val repo = FakeQueueReadingRepository(initialQueued = 0)
        val vm = CreateReadingViewModel(
            readingRepository = repo,
            isMeteredConnection = { true },
            shuffleTopics = false
        )
        advanceUntilIdle()

        vm.onPackSizeSelected(3)
        vm.generateReading {}
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showMeteredConfirmDialog)
        assertEquals(0, repo.generatedTopics.size)

        vm.confirmMeteredGeneration()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showMeteredConfirmDialog)
        assertEquals(3, repo.generatedTopics.size)
        assertEquals(3, repo.generatedTopics.distinct().size)
        assertEquals(0, repo.cookiesAwarded)
        val summary = vm.uiState.value.batchSummary
        assertNotNull(summary)
        assertEquals(3, summary?.savedCount)
        assertEquals(3, summary?.requestedCount)
    }

    @Test
    fun `Sequential batch saves earlier articles when item 3 fails`() = runTest {
        val repo = FakeQueueReadingRepository(initialQueued = 0, failOnCallIndex = 3)
        val vm = CreateReadingViewModel(readingRepository = repo, shuffleTopics = false)
        advanceUntilIdle()

        vm.onPackSizeSelected(3)
        vm.generateReading {}
        advanceUntilIdle()

        assertEquals(3, repo.generatedTopics.size)
        assertEquals(2, repo.savedIds.size)
        assertEquals(0, repo.cookiesAwarded)
        val summary = vm.uiState.value.batchSummary
        assertNotNull(summary)
        assertEquals(2, summary?.savedCount)
        assertEquals(3, summary?.requestedCount)
        assertEquals(repo.savedIds.first(), summary?.firstCreatedId)
        assertNull(summary?.wasCancelled?.takeIf { it })
        assertNotNull(summary?.lastError)
    }

    private class FakeQueueReadingRepository(
        initialQueued: Int,
        private val failOnCallIndex: Int? = null
    ) : ReadingRepository {
        private val queuedFlow = MutableStateFlow(initialQueued)
        val generatedTopics = mutableListOf<String>()
        val savedIds = mutableListOf<String>()
        var cookiesAwarded = 0

        fun setQueuedCount(count: Int) {
            queuedFlow.value = count
        }

        override fun getUnreadQueuedCountFlow(): Flow<Int> = queuedFlow
        override suspend fun getUnreadQueuedCount(): Int = queuedFlow.value
        override fun getReadingSummaries(limit: Int): Flow<List<ReadingSummary>> = flowOf(emptyList())

        override suspend fun generateAndSaveReading(
            topic: String,
            level: TopikLevel
        ): Result<ReadingWithQuestions> {
            generatedTopics.add(topic)
            val idx = generatedTopics.size
            if (failOnCallIndex != null && idx == failOnCallIndex) {
                return Result.failure(IOException("Network dropped"))
            }
            val id = "gen_$idx"
            savedIds.add(id)
            queuedFlow.value += 1
            val reading = Reading(
                id = id,
                title = "Title $idx",
                topic = topic,
                level = level,
                passage = "Korean passage $idx",
                createdAt = 1_000L + idx
            )
            return Result.success(ReadingWithQuestions(reading = reading, questions = emptyList()))
        }

        override fun getAllReadings(): Flow<List<Reading>> = flowOf(emptyList())
        override fun getReadingSummariesByDayRange(startMillis: Long, endMillis: Long): Flow<List<ReadingSummary>> = flowOf(emptyList())
        override fun getReadingCountFlow(): Flow<Int> = flowOf(0)
        override suspend fun getReadingCount(): Int = 0
        override fun getSavedArticleSummaries(limit: Int) = flowOf(emptyList<com.example.domain.model.SavedArticleSummary>())
        override fun getSavedArticleCountFlow(): Flow<Int> = flowOf(0)
        override fun getReadingsByLevel(level: TopikLevel): Flow<List<Reading>> = flowOf(emptyList())
        override fun getReadingWithQuestions(readingId: String): Flow<ReadingWithQuestions?> = flowOf(null)
        override suspend fun saveUserProgress(readingId: String, answers: Map<String, Int>, score: Int) {}
        override suspend fun updateQuestionExplanations(explanationsByQuestionId: Map<String, String>) {}
        override fun getUserProgress(readingId: String): Flow<UserProgress?> = flowOf(null)
        override fun getActivityTimestamps(): Flow<List<Long>> = flowOf(emptyList())
        override fun getQualifiedStudyDates(): Flow<List<String>> = flowOf(emptyList())
        override suspend fun refreshStaleStudyStats(timestampMillis: Long) {}
        override fun getStudyStats(): Flow<StudyStatsSnapshot> = flowOf(StudyStatsSnapshot())
        override fun getTotalStudySeconds(): Flow<Long> = flowOf(0L)
        override suspend fun addStudySeconds(deltaSeconds: Long, timestampMillis: Long, readingId: String?) {}
        override suspend fun completeArticleQuiz(readingId: String, sessionSeconds: Long, correctCount: Int, totalQuestions: Int, timestampMillis: Long): QuizBonusEvent? {
            cookiesAwarded += 10
            return null
        }
        override suspend fun deleteReading(readingId: String) {}
    }
}
