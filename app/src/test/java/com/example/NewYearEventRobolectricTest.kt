package com.example

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.StudyTimeRecorder
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.remote.firebase.AdminRemoteGateway
import com.example.data.remote.firebase.AdminRepository
import com.example.data.remote.firebase.BanRecord
import com.example.data.remote.firebase.GlobalAnnouncementConfig
import com.example.data.remote.firebase.LeaderboardAuthManager
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.data.remote.firebase.MaintenanceConfig
import com.example.data.remote.firebase.NewYearEventConfig
import com.example.data.remote.firebase.UpdatePromptConfig
import com.example.data.remote.firebase.WeeklyChallengeConfig
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.ui.common.LocalDayUtil
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewYearEventRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @After
    fun cleanup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            dataStore.resetNewYearEventProgressForTest()
        }
    }

    @Test
    fun `passive reading seconds never increment New Year cookies while unblocked quiz completion does`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val nowMillis = 1_767_139_200_000L // 2025-12-31

        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            db.readingDao().insertReadings(
                listOf(
                    ReadingEntity(
                        id = "ny-reading-1",
                        title = "Winter Essay",
                        topic = "Culture",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "Korean passage text ".repeat(20),
                        createdAt = nowMillis
                    )
                )
            )
            val questions = (1..10).map { idx ->
                QuestionEntity(
                    id = "ny-q-$idx",
                    readingId = "ny-reading-1",
                    type = TopikQuestionType.MAIN_IDEA.name,
                    text = "Question $idx",
                    options = listOf("A", "B", "C", "D"),
                    correctAnswer = 0,
                    explanation = "",
                    evidence = "Korean passage text"
                )
            }
            db.questionDao().insertQuestions(questions)
            db.studyStatsDao().ensureInitialized(
                currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis),
                nowMillis = nowMillis
            )
        }

        val activeEvent = NewYearEventConfig(
            enabled = true,
            endDateIso = "2026-12-31",
            targetCookies = 250
        )

        var currentConfig = activeEvent
        val recorder = StudyTimeRecorder(
            readingRepository = readingRepo,
            ioDispatcher = Dispatchers.IO,
            clockMs = { nowMillis },
            onLegitimateBonusCookiesAwarded = { bonusCookies, ts ->
                val todayIso = LocalDayUtil.studyDayDateString(ts)
                if (currentConfig.isWithinEventWindow(todayIso)) {
                    dataStore.incrementNewYearEventCookies(bonusCookies)
                }
            }
        )

        runBlocking(Dispatchers.IO) {
            val beforeCookies = dataStore.newYearEventProgressFlow.first().cookies

            // Passive reading time: must award 0 event cookies even during an active event
            recorder.recordStudySecondsAsync(seconds = 200L, readingId = "ny-reading-1", timestampMillis = nowMillis)
            repeat(80) {
                if (readingRepo.getTotalStudySeconds().first() >= 200L) return@repeat
                delay(25L)
            }
            assertEquals(200L, readingRepo.getTotalStudySeconds().first())
            val afterPassive = dataStore.newYearEventProgressFlow.first().cookies
            assertEquals(beforeCookies, afterPassive)

            // Unblocked quiz completion: awards event cookies inside active window
            recorder.recordQuizCompletionAsync(
                readingId = "ny-reading-1",
                correctCount = 8,
                totalQuestions = 10,
                timestampMillis = nowMillis
            )
            repeat(100) {
                if (dataStore.newYearEventProgressFlow.first().cookies > beforeCookies) return@repeat
                delay(25L)
            }
            val afterQuiz = dataStore.newYearEventProgressFlow.first().cookies
            assertTrue("Expected positive quiz cookies added to New Year progress", afterQuiz > beforeCookies)

            // Expired/disabled event window: never increments further
            currentConfig = activeEvent.copy(enabled = false)
            readingRepo.updateQuestionExplanations(mapOf("ny-q-1" to "Detailed explanation"))
            recorder.claimPerfectScoreReviewBonusAsync(
                readingId = "ny-reading-1",
                correctCount = 10,
                totalQuestions = 10,
                timestampMillis = nowMillis
            )
            repeat(100) {
                if (recorder.latestQuizBonusEvent.value?.isReviewBonus == true) return@repeat
                delay(25L)
            }
            assertTrue(recorder.latestQuizBonusEvent.value?.isReviewBonus == true)
            val afterDisabled = dataStore.newYearEventProgressFlow.first().cookies
            assertEquals(afterQuiz, afterDisabled)
        }
    }

    @Test
    fun `spare carrot bonus from New Year claim is preserved above standard weekly cap`() {
        val result = StudyProgressCalculator.evaluateWeeklyRollover(
            lastResetWeekId = "2026-W01",
            currentWeekId = "2026-W01",
            weeklyCookies = 40,
            weeklyValidArticlesCount = 1,
            weeklySealClaimed = false,
            weeklyStreakCount = 4,
            spareCarrotsCount = 3
        )
        assertEquals(3, result.spareCarrotsCount)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun `HomeScreen shows New Year Event card and Claim awards Golden Ring plus Spare Carrot`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val nowMillis = System.currentTimeMillis()
        val gateway = FakeEventGateway(
            newYearEvent = NewYearEventConfig(
                enabled = true,
                endDateIso = LocalDayUtil.studyDayDateString(nowMillis),
                targetCookies = 250
            )
        )

        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runBlocking(Dispatchers.IO) {
                db.clearAllTables()
                dataStore.saveLanguage(AppLanguage.ENGLISH)
                dataStore.setHasSeenLeaderboardPrompt(true)
                dataStore.incrementNewYearEventCookies(260)
                db.studyStatsDao().upsert(
                    StudyStatsEntity(
                        id = StudyStatsEntity.SINGLETON_ID,
                        totalCookies = 265,
                        weeklyCookies = 250,
                        spareCarrotsCount = 2,
                        lastResetWeekId = LocalDayUtil.studyIsoWeekId(nowMillis),
                        updatedAt = nowMillis
                    )
                )
            }

            val adminRepo = AdminRepository(
                authManager = authManager,
                gateway = gateway,
                ioDispatcher = dispatcher,
                observeAuthImmediately = false
            )
            runBlocking { adminRepo.refreshAppConfig() }

            val homeVm = HomeViewModel(
                readingRepository = readingRepo,
                settingsDataStore = dataStore,
                adminRepository = adminRepo
            )

            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                    HomeScreen(
                        viewModel = homeVm,
                        onReadingClick = {},
                        onCreateClick = {},
                        onSavedClick = {},
                        onHistoryClick = {},
                        onSettingsClick = {},
                        onCookieJarClick = {},
                        onLeaderboardClick = {},
                        onAdminClick = {}
                    )
                }
            }

            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("home_ny_event_card").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("home_ny_event_progress", useUnmergedTree = true)
                .assertTextEquals("250 / 250")
            composeRule.onNodeWithTag("home_ny_event_claim_btn", useUnmergedTree = true)
                .assertIsDisplayed()
                .performClick()

            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("home_ny_event_unlocked_label").fetchSemanticsNodes().isNotEmpty()
            }

            runBlocking(Dispatchers.IO) {
                assertTrue(dataStore.newYearEventProgressFlow.first().unlocked)
                assertTrue(dataStore.getLeaderboardPreferences().newYear2026Unlocked)
                assertEquals(3, db.studyStatsDao().getStats()?.spareCarrotsCount)
                assertFalse(gateway.newYearEvent.endDateIso.isBlank())
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `claimNewYearEventReward leaves DataStore locked if Room fails and skips when event disabled`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runBlocking(Dispatchers.IO) {
                db.clearAllTables()
                dataStore.resetNewYearEventProgressForTest()
                dataStore.incrementNewYearEventCookies(260)
            }
            val adminRepo = AdminRepository(
                authManager = authManager,
                gateway = FakeEventGateway(newYearEvent = NewYearEventConfig(enabled = false, targetCookies = 250)),
                ioDispatcher = dispatcher,
                observeAuthImmediately = false
            )
            runBlocking { adminRepo.refreshAppConfig() }

            val readingRepo = TopikDataLocator.provideReadingRepository(context)
            val failingReadingRepo = object : com.example.domain.repository.ReadingRepository by readingRepo {
                override suspend fun awardSpareCarrot(timestampMillis: Long) {
                    error("Simulated Room failure")
                }
            }

            val vm = HomeViewModel(
                readingRepository = failingReadingRepo,
                settingsDataStore = dataStore,
                adminRepository = adminRepo
            )

            // Disabled event -> never claims
            vm.claimNewYearEventReward()
            runBlocking(Dispatchers.IO) {
                delay(50)
                assertFalse(dataStore.newYearEventProgressFlow.first().unlocked)
            }

            // Enable event, Room fails -> DataStore remains unlocked = false so user can retry
            adminRepo.seedStateForTest(
                isAdmin = false,
                config = com.example.data.remote.firebase.AppConfigBundle(
                    newYearEvent = NewYearEventConfig(enabled = true, targetCookies = 250)
                )
            )
            vm.claimNewYearEventReward()
            runBlocking(Dispatchers.IO) {
                delay(50)
                assertFalse(dataStore.newYearEventProgressFlow.first().unlocked)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `awardSpareCarrot is idempotent across retries for New Year 2026 reward`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val nowMillis = 1_767_139_200_000L

        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            db.studyStatsDao().upsert(
                StudyStatsEntity(
                    id = StudyStatsEntity.SINGLETON_ID,
                    totalCookies = 250,
                    weeklyCookies = 120,
                    spareCarrotsCount = 1,
                    lastResetWeekId = LocalDayUtil.studyIsoWeekId(nowMillis),
                    updatedAt = nowMillis
                )
            )

            readingRepo.awardSpareCarrot(nowMillis)
            readingRepo.awardSpareCarrot(nowMillis + 5_000L)

            assertEquals(2, db.studyStatsDao().getStats()?.spareCarrotsCount)
        }
    }
}

private class FakeEventGateway(
    override var newYearEvent: NewYearEventConfig = NewYearEventConfig()
) : NewYearGatewayDelegate()

private open class NewYearGatewayDelegate : AdminRemoteGateway {
    open var newYearEvent: NewYearEventConfig = NewYearEventConfig()
    override fun isAvailable(): Boolean = true
    override suspend fun isAdminDocumentPresent(uid: String): Boolean = false
    override suspend fun fetchAnnouncement(): GlobalAnnouncementConfig = GlobalAnnouncementConfig()
    override suspend fun fetchMaintenance(): MaintenanceConfig = MaintenanceConfig()
    override suspend fun fetchUpdatePrompt(): UpdatePromptConfig = UpdatePromptConfig()
    override suspend fun fetchWeeklyChallenge(): WeeklyChallengeConfig = WeeklyChallengeConfig()
    override suspend fun fetchNewYearEvent(): NewYearEventConfig = newYearEvent
    override suspend fun saveAnnouncement(config: GlobalAnnouncementConfig) {}
    override suspend fun saveMaintenance(config: MaintenanceConfig) {}
    override suspend fun saveUpdatePrompt(config: UpdatePromptConfig) {}
    override suspend fun saveWeeklyChallenge(config: WeeklyChallengeConfig) {}
    override suspend fun saveNewYearEvent(config: NewYearEventConfig) {
        newYearEvent = config
    }
    override suspend fun fetchLeaderboardEntries(currentWeekId: String): List<LeaderboardEntry> = emptyList()
    override suspend fun fetchBannedUsers(): List<BanRecord> = emptyList()
    override suspend fun updateReaderStats(uid: String, weeklyCookies: Int, totalCookies: Int, streakDays: Int, weekId: String, updatedAt: Long) {}
    override suspend fun clearReaderBio(uid: String, updatedAt: Long) {}
    override suspend fun resetReaderDisplayName(uid: String, defaultName: String, updatedAt: Long) {}
    override suspend fun deleteLeaderboardEntry(uid: String) {}
    override suspend fun banUser(record: BanRecord) {}
    override suspend fun unbanUser(uid: String) {}
}
