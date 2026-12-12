package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.backup.BackupManager
import com.example.data.local.LeaderboardPreferences
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.remote.firebase.LeaderboardAuthManager
import com.example.data.remote.firebase.LeaderboardAuthResult
import com.example.data.remote.firebase.LeaderboardBoardData
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.ui.common.LocalDayUtil
import com.example.ui.leaderboard.LeaderboardViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LeaderboardPart1RobolectricTest {

    @Test
    fun `leaderboard preferences default, sanitize, clamp, never clobber custom name, and stay excluded from BackupManager`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val backupManager = BackupManager(db, dataStore)

        runBlocking {
            val modelDefaults = LeaderboardPreferences()
            assertTrue(modelDefaults.leaderboardEnabled)
            assertFalse(modelDefaults.hasSeenLeaderboardPrompt)
            assertEquals("", modelDefaults.leaderboardDisplayName)
            assertEquals("", modelDefaults.leaderboardBio)
            assertEquals(0, modelDefaults.leaderboardAvatarIcon)
            assertEquals(0, modelDefaults.leaderboardAvatarColor)

            dataStore.saveLeaderboardEnabled(true)
            dataStore.setHasSeenLeaderboardPrompt(false)
            dataStore.saveLeaderboardProfile("", "", 0, 0)

            val defaults = dataStore.getLeaderboardPreferences()
            assertTrue(defaults.leaderboardEnabled)
            assertFalse(defaults.hasSeenLeaderboardPrompt)
            assertEquals("", defaults.leaderboardDisplayName)
            assertEquals("", defaults.leaderboardBio)
            assertEquals(0, defaults.leaderboardAvatarIcon)
            assertEquals(0, defaults.leaderboardAvatarColor)

            // Save oversized / multiline / out-of-range values
            dataStore.saveLeaderboardEnabled(false)
            dataStore.setHasSeenLeaderboardPrompt(true)
            val longName = "  Custom\nReader Name Exceeding Thirty Two Chars  "
            val longBio = "  First line\nSecond line " + "x".repeat(90)
            dataStore.saveLeaderboardProfile(
                displayName = longName,
                bio = longBio,
                avatarIcon = 99,
                avatarColor = -3
            )

            val saved = dataStore.getLeaderboardPreferences()
            assertFalse(saved.leaderboardEnabled)
            assertTrue(saved.hasSeenLeaderboardPrompt)
            assertTrue(saved.leaderboardDisplayName.length <= LeaderboardPreferences.MAX_DISPLAY_NAME_LENGTH)
            assertFalse(saved.leaderboardDisplayName.contains('\n'))
            assertTrue(saved.leaderboardDisplayName.startsWith("Custom Reader Name"))
            assertTrue(saved.leaderboardBio.length <= LeaderboardPreferences.MAX_BIO_LENGTH)
            assertFalse(saved.leaderboardBio.contains('\n'))
            assertEquals(5, saved.leaderboardAvatarIcon)
            assertEquals(0, saved.leaderboardAvatarColor)

            // Never overwrite custom leaderboardDisplayName with Google displayName
            dataStore.seedLeaderboardDisplayNameIfBlank("Google Account Name")
            assertEquals(saved.leaderboardDisplayName, dataStore.getLeaderboardPreferences().leaderboardDisplayName)

            // BackupManager must NEVER export leaderboard preferences
            val exportedJson = backupManager.exportToJson().getOrThrow()
            assertFalse(exportedJson.contains("leaderboardEnabled"))
            assertFalse(exportedJson.contains("leaderboardDisplayName"))
            assertFalse(exportedJson.contains("leaderboardBio"))
            assertFalse(exportedJson.contains("hasSeenLeaderboardPrompt"))
            assertFalse(exportedJson.contains("leaderboardAvatarIcon"))
            assertFalse(exportedJson.contains("leaderboardAvatarColor"))
        }
    }

    @Test
    fun `authManager and repository guard missing google-services json cleanly without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val repo = LeaderboardRepository(
            context = context,
            studyStatsDao = db.studyStatsDao(),
            dataStore = dataStore,
            authManager = authManager
        )

        runBlocking {
            db.studyStatsDao().upsert(
                StudyStatsEntity(
                    id = StudyStatsEntity.SINGLETON_ID,
                    totalCookies = 42,
                    weeklyCookies = 15,
                    updatedAt = 1_700_000_000_000L
                )
            )

            // Without google-services.json in unit test env:
            assertFalse(authManager.isFirebaseConfigured())
            assertFalse(authManager.hasGoogleSignInClientId())
            assertNull(authManager.currentUser())
            assertNull(authManager.currentUserId())
            assertEquals(
                LeaderboardAuthResult.NotConfigured("FirebaseApp not initialized"),
                authManager.signIn(context)
            )
            assertEquals(
                LeaderboardAuthResult.NotConfigured("FirebaseApp not initialized"),
                authManager.switchAccount(context)
            )

            // Sign out must succeed without modifying local Room study progress
            authManager.signOut()
            assertEquals(42, db.studyStatsDao().getStats()!!.totalCookies)

            // Repository methods safely no-op when unconfigured or disabled
            assertFalse(repo.isFirestoreAvailable())
            assertEquals(false, repo.syncCurrentUserStats().getOrThrow())
            assertTrue(repo.fetchWeeklyLeaderboard().getOrThrow().entries.isEmpty())
            assertTrue(repo.fetchAllTimeLeaderboard().getOrThrow().entries.isEmpty())

            dataStore.saveLeaderboardEnabled(false)
            assertEquals(false, repo.syncCurrentUserStats(force = true).getOrThrow())
            assertTrue(repo.fetchWeeklyLeaderboard(forceRefresh = true).getOrThrow().entries.isEmpty())
            assertTrue(repo.fetchAllTimeLeaderboard(forceRefresh = true).getOrThrow().entries.isEmpty())
        }
    }

    @Test
    fun `buildUploadPayload enforces Monday 04_00 study week rollover guard, stage 1-5 range, and fallback name`() {
        val utc = TimeZone.getTimeZone("UTC")
        // Monday Dec 7, 2026 02:30 UTC (before 04:00 AM boundary -> still previous study week 2026-W49)
        val monday0230 = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, 7, 2, 30, 0)
        }.timeInMillis
        val weekBeforeBoundary = LocalDayUtil.studyIsoWeekId(monday0230, utc)

        // Monday Dec 7, 2026 04:05 UTC (past 04:00 AM boundary -> new study week 2026-W50)
        val monday0405 = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, 7, 4, 5, 0)
        }.timeInMillis
        val newWeekId = LocalDayUtil.studyIsoWeekId(monday0405, utc)
        assertTrue(weekBeforeBoundary != newWeekId)

        val statsFromLastWeek = StudyStatsEntity(
            id = StudyStatsEntity.SINGLETON_ID,
            totalCookies = 120,
            weeklyCookies = 65,
            currentStreakDays = 4,
            lastQualifiedStreakDate = LocalDayUtil.studyDayDateString(monday0405, utc),
            lastResetWeekId = weekBeforeBoundary,
            completedLevel4PlusCount = 3,
            updatedAt = monday0230
        )

        // Rollover guard: lastResetWeekId != newWeekId -> weeklyCookies uploaded MUST be 0
        val rolledOverPayload = LeaderboardRepository.buildUploadPayload(
            uid = "user-123",
            prefs = LeaderboardPreferences(
                leaderboardDisplayName = "",
                leaderboardBio = "TOPIK 4 learner",
                leaderboardAvatarIcon = 2,
                leaderboardAvatarColor = 4
            ),
            fallbackAuthDisplayName = "",
            stats = statsFromLastWeek,
            nowMillis = monday0405,
            timeZone = utc
        )
        assertEquals("user-123", rolledOverPayload.uid)
        assertEquals(LeaderboardEntry.DEFAULT_DISPLAY_NAME, rolledOverPayload.displayName)
        assertEquals("TOPIK 4 learner", rolledOverPayload.bio)
        assertEquals(2, rolledOverPayload.avatarIcon)
        assertEquals(4, rolledOverPayload.avatarColor)
        assertEquals(0, rolledOverPayload.weeklyCookies)
        assertEquals(120, rolledOverPayload.totalCookies)
        assertEquals(4, rolledOverPayload.streakDays)
        assertEquals(3, rolledOverPayload.bunnyStage) // 120 cookies -> stage index 2 -> bunnyStage 3 (1..5)
        assertEquals(newWeekId, rolledOverPayload.weekId)

        // Same study week: weeklyCookies uploaded normally & custom displayName wins over auth displayName
        val sameWeekStats = statsFromLastWeek.copy(lastResetWeekId = newWeekId)
        val activeWeekPayload = LeaderboardRepository.buildUploadPayload(
            uid = "user-123",
            prefs = LeaderboardPreferences(leaderboardDisplayName = "Custom Bunny"),
            fallbackAuthDisplayName = "Google Name",
            stats = sameWeekStats,
            nowMillis = monday0405,
            timeZone = utc
        )
        assertEquals("Custom Bunny", activeWeekPayload.displayName)
        assertEquals(65, activeWeekPayload.weeklyCookies)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `refreshIfStale respects leaderboardEnabled, staleness threshold, and preserves cached entries`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        var nowMs = 1_700_000_000_000L
        val testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        try {
            val repo = LeaderboardRepository(
                context = context,
                studyStatsDao = db.studyStatsDao(),
                dataStore = dataStore,
                authManager = authManager,
                ioDispatcher = testDispatcher,
                clockMillis = { nowMs }
            )

            runBlocking {
                dataStore.saveLeaderboardEnabled(true)
                assertEquals(0L, repo.lastWeeklyFetchedAtMillis())
                assertEquals(0L, repo.lastAllTimeFetchedAtMillis())

                val viewModel = LeaderboardViewModel(
                    leaderboardRepository = repo,
                    authManager = authManager,
                    dataStore = dataStore,
                    readingRepository = readingRepo,
                    ioDispatcher = testDispatcher,
                    clockMillis = { nowMs }
                )

                val seededEntry = LeaderboardEntry(
                    uid = "user-seeded",
                    displayName = "Seeded Reader",
                    weeklyCookies = 45,
                    totalCookies = 120
                )
                val seededBoard = LeaderboardBoardData(
                    entries = listOf(seededEntry),
                    weekId = LocalDayUtil.studyIsoWeekId(nowMs),
                    fetchedAtMillis = nowMs
                )
                repo.seedBoardCacheForTest(
                    weekly = seededBoard,
                    allTime = seededBoard,
                    weeklyFetchedAtMillis = nowMs,
                    allTimeFetchedAtMillis = nowMs
                )
                assertEquals(nowMs, repo.lastWeeklyFetchedAtMillis())
                assertEquals(nowMs, repo.lastAllTimeFetchedAtMillis())

                // Fresh cache (< 60s): refreshIfStale should be a no-op
                nowMs += 30_000L
                viewModel.refreshIfStale(maxAgeMillis = 60_000L)
                assertFalse(viewModel.uiState.value.isRefreshing)

                // Stale cache (>= 60s): refreshIfStale runs quietly without clearing cached entries
                nowMs += 35_000L
                viewModel.refreshIfStale(maxAgeMillis = 60_000L)
                assertEquals(1, repo.weeklyBoardFlow.value?.entries?.size)
                assertFalse(viewModel.uiState.value.isRefreshing)

                // Disabled leaderboard: refreshIfStale does nothing
                dataStore.saveLeaderboardEnabled(false)
                withTimeout(3_000L) {
                    viewModel.uiState.first { !it.leaderboardEnabled }
                }
                viewModel.refreshIfStale(maxAgeMillis = 60_000L)
                assertFalse(viewModel.uiState.value.isRefreshing)

                // clearCache resets per-tab timestamps
                repo.clearCache()
                assertEquals(0L, repo.lastWeeklyFetchedAtMillis())
                assertEquals(0L, repo.lastAllTimeFetchedAtMillis())
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `disk cache persists across instances, ignores stale weekly weekId, and timeout returns Result failure`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val testDispatcher = UnconfinedTestDispatcher()
        var nowMs = 1_700_000_000_000L

        runBlocking {
            val writerRepo = LeaderboardRepository(
                context = context,
                studyStatsDao = db.studyStatsDao(),
                dataStore = dataStore,
                authManager = authManager,
                ioDispatcher = testDispatcher,
                clockMillis = { nowMs }
            )
            val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMs)
            val weeklyEntry = LeaderboardEntry(
                uid = "u-weekly",
                displayName = "Weekly Star",
                weeklyCookies = 88,
                totalCookies = 210,
                weekId = currentWeekId
            )
            val allTimeEntry = LeaderboardEntry(
                uid = "u-alltime",
                displayName = "Legend Reader",
                weeklyCookies = 12,
                totalCookies = 999,
                weekId = currentWeekId
            )
            writerRepo.seedBoardCacheForTest(
                weekly = LeaderboardBoardData(
                    entries = listOf(weeklyEntry),
                    weekId = currentWeekId,
                    fetchedAtMillis = nowMs
                ),
                allTime = LeaderboardBoardData(
                    entries = listOf(allTimeEntry),
                    weekId = currentWeekId,
                    fetchedAtMillis = nowMs
                ),
                weeklyFetchedAtMillis = nowMs,
                allTimeFetchedAtMillis = nowMs,
                persistToDisk = true
            )

            val cacheFile = File(context.filesDir, LeaderboardRepository.CACHE_FILE_NAME)
            assertTrue(cacheFile.exists())

            // New repository instance on same week loads both weekly and all-time immediately
            val readerSameWeek = LeaderboardRepository(
                context = context,
                studyStatsDao = db.studyStatsDao(),
                dataStore = dataStore,
                authManager = authManager,
                ioDispatcher = testDispatcher,
                clockMillis = { nowMs }
            )
            assertEquals("Weekly Star", readerSameWeek.weeklyBoardFlow.value?.entries?.first()?.displayName)
            assertEquals("Legend Reader", readerSameWeek.allTimeBoardFlow.value?.entries?.first()?.displayName)
            assertEquals(nowMs, readerSameWeek.lastWeeklyFetchedAtMillis())
            assertEquals(nowMs, readerSameWeek.lastAllTimeFetchedAtMillis())

            // Advancing by 14 days changes studyIsoWeekId -> stale weekly is ignored, allTime still loads
            val twoWeeksLater = nowMs + 14L * 24L * 60L * 60L * 1000L
            val readerNextWeek = LeaderboardRepository(
                context = context,
                studyStatsDao = db.studyStatsDao(),
                dataStore = dataStore,
                authManager = authManager,
                ioDispatcher = testDispatcher,
                clockMillis = { twoWeeksLater }
            )
            assertNull(readerNextWeek.weeklyBoardFlow.value)
            assertEquals(0L, readerNextWeek.lastWeeklyFetchedAtMillis())
            assertEquals("Legend Reader", readerNextWeek.allTimeBoardFlow.value?.entries?.first()?.displayName)

            // Timeout returns Result.failure(TimeoutCancellationException), external CancellationException propagates
            val timedOutResult = readerNextWeek.runWithFirestoreTimeout(timeoutMillis = 25L) {
                delay(500L)
                "never"
            }
            assertTrue(timedOutResult.isFailure)
            assertTrue(timedOutResult.exceptionOrNull() is TimeoutCancellationException)

            var externalCancelRethrown = false
            try {
                readerNextWeek.runWithFirestoreTimeout(timeoutMillis = 1_000L) {
                    throw CancellationException("external cancel")
                }
            } catch (_: CancellationException) {
                externalCancelRethrown = true
            }
            assertTrue(externalCancelRethrown)

            // clearCache deletes cache file
            readerNextWeek.clearCache()
            assertFalse(cacheFile.exists())
        }
    }
}
