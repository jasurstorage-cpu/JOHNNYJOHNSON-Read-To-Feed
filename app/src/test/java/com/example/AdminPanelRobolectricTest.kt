package com.example

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.remote.firebase.AdminRemoteGateway
import com.example.data.remote.firebase.AdminRepository
import com.example.data.remote.firebase.AppConfigBundle
import com.example.data.remote.firebase.BanRecord
import com.example.data.remote.firebase.GlobalAnnouncementConfig
import com.example.data.remote.firebase.LeaderboardAuthManager
import com.example.data.remote.firebase.LeaderboardAuthUser
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.data.remote.firebase.MaintenanceConfig
import com.example.data.remote.firebase.NewYearEventConfig
import com.example.data.remote.firebase.UpdatePromptConfig
import com.example.data.remote.firebase.WeeklyChallengeConfig
import com.example.ui.admin.AdminPanelScreen
import com.example.ui.admin.AdminViewModel
import com.example.ui.common.LocalDayUtil
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.leaderboard.LeaderboardScreen
import com.example.ui.leaderboard.LeaderboardViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AdminPanelRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `AdminRepository verifies Firestore admins doc, caches per uid, resets on signout or switch, and checks banned writes`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_1")
        }

        val testDispatcher = UnconfinedTestDispatcher()
        val repo = AdminRepository(
            authManager = authManager,
            gateway = gateway,
            ioDispatcher = testDispatcher,
            clockMillis = { 1_700_000_000_000L },
            observeAuthImmediately = true
        )

        runBlocking {
            // Signed out -> never admin
            authManager.seedUserForTest(null)
            delay(50)
            assertFalse(repo.verifyAdminStatus(forceRefresh = true))
            assertFalse(repo.isAdminFlow.value)

            // Non-admin user -> false
            authManager.seedUserForTest(LeaderboardAuthUser(uid = "regular_user", displayName = "Reader"))
            delay(50)
            assertFalse(repo.verifyAdminStatus(forceRefresh = true))
            assertFalse(repo.isAdminFlow.value)

            // Non-admin cannot invoke admin writes
            val blockedWrite = repo.publishAnnouncement(true, "Unauthorized", "")
            assertTrue(blockedWrite.isFailure)

            // Admin user -> true and cached per uid
            authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_1", displayName = "Admin"))
            delay(50)
            val lookupsBefore = gateway.adminCheckCalls
            assertTrue(repo.verifyAdminStatus(forceRefresh = false))
            assertTrue(repo.isAdminFlow.value)
            assertEquals(lookupsBefore, gateway.adminCheckCalls) // cached hit

            // Sign out -> resets immediately to false
            authManager.seedUserForTest(null)
            delay(50)
            assertFalse(repo.isAdminFlow.value)

            // Switching to non-admin uid clears prior admin state
            authManager.seedUserForTest(LeaderboardAuthUser(uid = "another_user"))
            delay(50)
            assertFalse(repo.isAdminFlow.value)
            assertFalse(repo.verifyAdminStatus())

            // Verification failure/error fails closed (returns false, never throws)
            gateway.throwOnAdminCheck = true
            authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_1"))
            delay(50)
            assertFalse(repo.verifyAdminStatus(forceRefresh = true))
            assertFalse(repo.isAdminFlow.value)
        }
    }

    @Test
    fun `UpdatePromptConfig URL validation rejects unsafe schemes`() {
        assertTrue(UpdatePromptConfig.isSafeHttpUrl("https://example.com/app.apk"))
        assertTrue(UpdatePromptConfig.isSafeHttpUrl("http://example.com/release"))
        assertFalse(UpdatePromptConfig.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(UpdatePromptConfig.isSafeHttpUrl("file:///sdcard/evil.apk"))
        assertFalse(UpdatePromptConfig.isSafeHttpUrl("intent://foo#Intent"))
        assertFalse(UpdatePromptConfig.isSafeHttpUrl(""))
        assertTrue(
            UpdatePromptConfig(
                enabled = true,
                minVersionCode = BuildConfig.VERSION_CODE + 1,
                downloadUrl = "https://example.com/update"
            ).shouldShowFor(BuildConfig.VERSION_CODE)
        )
        assertFalse(
            UpdatePromptConfig(
                enabled = true,
                minVersionCode = BuildConfig.VERSION_CODE,
                downloadUrl = "https://example.com/update"
            ).shouldShowFor(BuildConfig.VERSION_CODE)
        )
    }

    @Test
    fun `AdminViewModel moderation, search, filtering, and config updates work cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_1", displayName = "Admin"))

        val weekId = LocalDayUtil.studyIsoWeekId(1_700_000_000_000L)
        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_1")
            entries.add(
                LeaderboardEntry(
                    uid = "u_alice",
                    displayName = "Alice",
                    bio = "Reading daily",
                    weeklyCookies = 90,
                    totalCookies = 250,
                    streakDays = 5,
                    bunnyStage = 3,
                    weekId = weekId,
                    updatedAt = 100L
                )
            )
            entries.add(
                LeaderboardEntry(
                    uid = "u_bob",
                    displayName = "Bob",
                    bio = "Bad bio",
                    weeklyCookies = 30,
                    totalCookies = 80,
                    streakDays = 2,
                    bunnyStage = 1,
                    weekId = weekId,
                    updatedAt = 100L
                )
            )
        }

        val testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        try {
            val repo = AdminRepository(
                authManager = authManager,
                gateway = gateway,
                ioDispatcher = testDispatcher,
                clockMillis = { 1_700_000_000_000L },
                observeAuthImmediately = false
            )
            runBlocking { repo.verifyAdminStatus(forceRefresh = true) }

            val vm = AdminViewModel(
                adminRepository = repo,
                ioDispatcher = testDispatcher,
                clockMillis = { 1_700_000_000_000L }
            )
            vm.refreshDashboard()

            val loaded = vm.uiState.value
            assertTrue(loaded.isAdmin)
            assertEquals(2, loaded.summary.totalUsers)
            assertEquals(2, loaded.summary.activeThisWeek)
            assertEquals(120, loaded.summary.totalWeeklyCookies)
            assertEquals(2, loaded.filteredReaders.size)

            // Search by name / uid
            vm.onSearchQueryChange("u_bob")
            assertEquals(listOf("u_bob"), vm.uiState.value.filteredReaders.map { it.uid })
            vm.onSearchQueryChange("")

            // Moderate Bob: update stats, clear bio, reset name, ban, filter banned only
            vm.updateReaderStats("u_bob", weeklyCookies = 45, totalCookies = 95, streakDays = 3)
            vm.clearReaderBio("u_bob")
            vm.resetReaderDisplayName("u_bob")
            vm.banReader("u_bob", "Spam profile")

            val moderatedBob = vm.uiState.value.allReaders.first { it.uid == "u_bob" }
            assertEquals(45, moderatedBob.entry.weeklyCookies)
            assertEquals("", moderatedBob.entry.bio)
            assertEquals(LeaderboardEntry.DEFAULT_DISPLAY_NAME, moderatedBob.entry.displayName)
            assertTrue(moderatedBob.isBanned)
            assertEquals("Spam profile", moderatedBob.banRecord?.reason)

            vm.onToggleShowBannedOnly()
            assertEquals(listOf("u_bob"), vm.uiState.value.filteredReaders.map { it.uid })

            // Unban & delete Bob
            vm.unbanReader("u_bob")
            assertFalse(vm.uiState.value.allReaders.first { it.uid == "u_bob" }.isBanned)
            vm.onToggleShowBannedOnly()
            vm.deleteReaderFromLeaderboard("u_bob")
            assertNull(vm.uiState.value.allReaders.firstOrNull { it.uid == "u_bob" })

            // Update announcement & weekly challenge
            vm.onAnnouncementEnabledChange(true)
            vm.onAnnouncementEnChange("Holiday challenge starts today")
            vm.publishAnnouncement()
            assertTrue(repo.appConfigFlow.value.announcement.enabled)
            assertEquals("Holiday challenge starts today", gateway.announcement.messageEn)

            vm.onChallengeTargetCookiesChange("220")
            vm.onChallengeTitleEnChange("Winter Sprint")
            vm.saveWeeklyChallenge()
            assertEquals(220, repo.appConfigFlow.value.weeklyChallenge.targetCookies)
            assertEquals("Winter Sprint", gateway.weeklyChallenge.titleEn)

            // Reject invalid URL
            vm.onUpdateEnabledChange(true)
            vm.onUpdateMinVersionCodeChange((BuildConfig.VERSION_CODE + 1).toString())
            vm.onUpdateDownloadUrlChange("javascript:evil")
            vm.saveUpdatePrompt()
            assertEquals(R.string.admin_feedback_invalid_url, vm.uiState.value.feedbackMessageRes)
            assertTrue(vm.uiState.value.feedbackIsError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `HomeScreen hides admin icon for regular users, shows for admins, and dismisses announcement and update banners`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "regular_user", displayName = "Reader"))

        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_1")
            announcement = GlobalAnnouncementConfig(
                enabled = true,
                messageEn = "Welcome to Winter Sprint",
                updatedAt = 999L
            )
            updatePrompt = UpdatePromptConfig(
                enabled = true,
                minVersionCode = BuildConfig.VERSION_CODE + 1,
                downloadUrl = "https://example.com/readtofeed.apk"
            )
        }

        runBlocking(Dispatchers.IO) {
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            dataStore.setOnboardingCompleted(true)
            dataStore.saveLastSeenVersionCode(BuildConfig.VERSION_CODE)
            dataStore.setHasSeenLeaderboardPrompt(true)
            dataStore.saveDismissedAnnouncementSignature("")
            dataStore.saveDismissedUpdateSignature("")
            db.studyStatsDao().upsert(StudyStatsEntity(id = StudyStatsEntity.SINGLETON_ID, totalCookies = 10))
        }

        val adminRepo = AdminRepository(
            authManager = authManager,
            gateway = gateway,
            observeAuthImmediately = false
        )
        adminRepo.seedStateForTest(
            isAdmin = false,
            config = AppConfigBundle(
                announcement = gateway.announcement,
                update = gateway.updatePrompt
            )
        )

        val homeViewModel = HomeViewModel(
            readingRepository = readingRepo,
            settingsDataStore = dataStore,
            adminRepository = adminRepo,
            currentVersionCode = BuildConfig.VERSION_CODE
        )

        var adminClicked = 0
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onAdminClick = { adminClicked += 1 }
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("home_announcement_banner").fetchSemanticsNodes().isNotEmpty()
        }

        // Regular user MUST NOT see admin button
        assertTrue(composeRule.onAllNodesWithTag("home_admin_btn").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("home_announcement_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_update_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_update_action_btn").assertIsDisplayed()

        // Flip admin status to true -> admin button appears & triggers callback
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_1", displayName = "Admin"))
        adminRepo.seedStateForTest(isAdmin = true)
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("home_admin_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_admin_btn").assertIsDisplayed().performClick()
        assertEquals(1, adminClicked)

        // Dismiss announcement & update banners
        composeRule.onNodeWithTag("home_announcement_dismiss_btn").performClick()
        composeRule.onNodeWithTag("home_update_dismiss_btn").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("home_announcement_banner").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithTag("home_update_banner").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun `LeaderboardScreen shows Maintenance overlay to regular users, allows admin bypass, and uses dynamic Weekly Challenge`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(null)
        val leaderboardRepo = LeaderboardRepository(
            context = context,
            studyStatsDao = db.studyStatsDao(),
            dataStore = dataStore,
            authManager = authManager
        )
        runBlocking(Dispatchers.IO) {
            dataStore.saveLeaderboardEnabled(true)
            dataStore.saveLanguage(AppLanguage.ENGLISH)
        }

        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_1")
            maintenance = MaintenanceConfig(
                enabled = true,
                messageEn = "Scheduled server upgrade"
            )
            weeklyChallenge = WeeklyChallengeConfig(
                targetCookies = 250,
                titleEn = "Winter Sprint"
            )
        }

        val adminRepo = AdminRepository(
            authManager = authManager,
            gateway = gateway,
            observeAuthImmediately = false
        )
        adminRepo.seedStateForTest(
            isAdmin = false,
            config = AppConfigBundle(
                maintenance = gateway.maintenance,
                weeklyChallenge = gateway.weeklyChallenge
            )
        )

        val vm = LeaderboardViewModel(
            leaderboardRepository = leaderboardRepo,
            authManager = authManager,
            dataStore = dataStore,
            readingRepository = readingRepo,
            adminRepository = adminRepo
        )

        var backClicks = 0
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                LeaderboardScreen(
                    viewModel = vm,
                    onBackClick = { backClicks += 1 },
                    onMyProfileClick = {}
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("leaderboard_maintenance_overlay").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Scheduled server upgrade").assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_maintenance_back_btn").performClick()
        assertEquals(1, backClicks)

        // Admin bypass shows leaderboard + dynamic weekly challenge title and target
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_1", displayName = "Admin"))
        adminRepo.seedStateForTest(isAdmin = true)
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("leaderboard_admin_maintenance_bypass").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("leaderboard_challenge_title")
            .assertIsDisplayed()
            .assertTextContains("Winter Sprint")
        composeRule.onNodeWithText("250 cookies", substring = true, useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun `AdminPanelScreen renders summary, controls, search, and custom moderation modal`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_1", displayName = "Admin"))

        val weekId = LocalDayUtil.studyIsoWeekId(1_700_000_000_000L)
        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_1")
            entries.add(
                LeaderboardEntry(
                    uid = "u_minji",
                    displayName = "Minji",
                    bio = "Korean learner",
                    weeklyCookies = 110,
                    totalCookies = 310,
                    streakDays = 7,
                    bunnyStage = 4,
                    weekId = weekId,
                    updatedAt = 100L
                )
            )
        }
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val adminRepo = AdminRepository(
                authManager = authManager,
                gateway = gateway,
                ioDispatcher = dispatcher,
                clockMillis = { 1_700_000_000_000L },
                observeAuthImmediately = false
            )
            runBlocking { adminRepo.verifyAdminStatus(forceRefresh = true) }
            val vm = AdminViewModel(adminRepository = adminRepo, ioDispatcher = dispatcher)
            vm.refreshDashboard()

            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                    AdminPanelScreen(viewModel = vm, onBackClick = {})
                }
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_panel_title").assertIsDisplayed()
            composeRule.onNodeWithTag("admin_summary_card").assertIsDisplayed()

            composeRule.onNodeWithTag("admin_panel_list").performScrollToKey("u_minji")
            composeRule.onNodeWithTag("admin_reader_row_u_minji").assertIsDisplayed().performClick()
            composeRule.onNodeWithTag("admin_moderation_modal").assertIsDisplayed()

            composeRule.onNodeWithTag("admin_modal_ban_reason_input").performScrollTo().performTextReplacement("Abuse")
            composeRule.onNodeWithTag("admin_modal_ban_btn").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertNotNull(gateway.bans["u_minji"])

            composeRule.onNodeWithTag("admin_modal_close_btn").performClick()
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("admin_moderation_modal").fetchSemanticsNodes().isEmpty()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `apk size optimization keeps zero hardcoded admin UIDs and removes duplicate font files`() {
        val cwd = File(".").absoluteFile
        val appModuleDir = when {
            File(cwd, "src/main/java").exists() -> cwd
            File(cwd, "app/src/main/java").exists() -> File(cwd, "app")
            else -> cwd
        }
        val duplicateBitter = File(appModuleDir, "src/main/res/font/bitter.ttf")
        val duplicateDmSans = File(appModuleDir, "src/main/res/font/dm_sans.ttf")
        assertFalse("bitter.ttf should be removed", duplicateBitter.exists())
        assertFalse("dm_sans.ttf should be removed", duplicateDmSans.exists())

        val adminFiles = listOf(
            File(appModuleDir, "src/main/java/com/example/data/remote/firebase/AdminRepository.kt"),
            File(appModuleDir, "src/main/java/com/example/ui/admin/AdminViewModel.kt"),
            File(appModuleDir, "src/main/java/com/example/ui/admin/AdminPanelScreen.kt")
        )
        adminFiles.forEach { file ->
            assertTrue("${file.name} should exist", file.exists())
            val content = file.readText()
            assertFalse("No email literal in ${file.name}", content.contains("@gmail.com"))
            assertFalse("No password literal in ${file.name}", content.contains("password ="))
        }
    }
    @Test
    fun `AdminViewModel validates and saves New Year Event config`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_ny", displayName = "Admin"))

        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_ny")
        }
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val adminRepo = AdminRepository(
                authManager = authManager,
                gateway = gateway,
                ioDispatcher = dispatcher,
                observeAuthImmediately = false
            )
            runBlocking { adminRepo.verifyAdminStatus(forceRefresh = true) }
            val vm = AdminViewModel(adminRepository = adminRepo, ioDispatcher = dispatcher)
            vm.refreshDashboard()

            vm.onNewYearEventEnabledChange(true)
            vm.onNewYearEventEndDateChange("bad-date")
            vm.saveNewYearEvent()
            assertEquals(R.string.admin_feedback_invalid_date, vm.uiState.value.feedbackMessageRes)
            assertFalse(gateway.newYearEvent.enabled)

            vm.onNewYearEventEndDateChange("2026-12-31")
            vm.onNewYearEventTargetCookiesChange("300")
            vm.saveNewYearEvent()

            assertTrue(gateway.newYearEvent.enabled)
            assertEquals("2026-12-31", gateway.newYearEvent.endDateIso)
            assertEquals(300, gateway.newYearEvent.targetCookies)
            assertEquals(R.string.admin_feedback_saved, vm.uiState.value.feedbackMessageRes)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `AdminModels validates leap year February dates and clamps WeeklyChallenge upper bound`() {
        assertTrue(NewYearEventConfig.isValidIsoDate("2024-02-29"))
        assertFalse(NewYearEventConfig.isValidIsoDate("2026-02-29"))
        assertFalse(NewYearEventConfig.isValidIsoDate("2026-04-31"))
        assertEquals(
            WeeklyChallengeConfig.MAX_TARGET_COOKIES,
            WeeklyChallengeConfig(targetCookies = 25_000).effectiveTargetCookies()
        )
    }

    @Test
    fun `AdminRepository does not poison cache on transient errors, persists app_config cache, and validates numeric stats inputs`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_cache", displayName = "Admin"))

        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_cache")
            newYearEvent = NewYearEventConfig(enabled = true, endDateIso = "2026-12-31", targetCookies = 250)
        }
        val cacheFile = File(context.cacheDir, "test_app_config_cache_${System.nanoTime()}.json")
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val repo1 = AdminRepository(
                authManager = authManager,
                gateway = gateway,
                ioDispatcher = dispatcher,
                observeAuthImmediately = false,
                configCacheFile = cacheFile
            )
            runBlocking {
                assertTrue(repo1.verifyAdminStatus(forceRefresh = true))
                repo1.refreshAppConfig()
                assertTrue(repo1.appConfigFlow.value.newYearEvent.enabled)

                // Transient failure during forceRefresh keeps prior valid admin status instead of poisoning cache with false
                gateway.throwOnAdminCheck = true
                assertTrue(repo1.verifyAdminStatus(forceRefresh = true))
                assertTrue(repo1.isAdminFlow.value)
            }

            // Fresh instance with unavailable gateway immediately restores persisted app_config_cache.json
            val offlineGateway = object : AdminRemoteGateway by gateway {
                override fun isAvailable(): Boolean = false
            }
            val repo2 = AdminRepository(
                authManager = authManager,
                gateway = offlineGateway,
                ioDispatcher = dispatcher,
                observeAuthImmediately = false,
                configCacheFile = cacheFile
            )
            assertTrue(repo2.appConfigFlow.value.newYearEvent.enabled)
            assertEquals("2026-12-31", repo2.appConfigFlow.value.newYearEvent.endDateIso)

            val vm = AdminViewModel(adminRepository = repo1, ioDispatcher = dispatcher)
            assertFalse(vm.updateReaderStatsFromInputs("u_1", "", "100", "2"))
            assertEquals(R.string.admin_feedback_invalid_number, vm.uiState.value.feedbackMessageRes)
            assertTrue(vm.uiState.value.feedbackIsError)
        } finally {
            cacheFile.delete()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `AdminRepository invalidates leaderboard cache on moderation, clamps totalCookies, and AdminViewModel sets inline error flags`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_mod", displayName = "Admin"))

        var cacheInvalidations = 0
        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_mod")
            entries.add(
                LeaderboardEntry(
                    uid = "u_mod",
                    displayName = "Minho",
                    bio = "Bio",
                    weeklyCookies = 40,
                    totalCookies = 100,
                    streakDays = 3
                )
            )
        }
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val repo = AdminRepository(
                authManager = authManager,
                gateway = gateway,
                ioDispatcher = dispatcher,
                observeAuthImmediately = false,
                onLeaderboardMutated = { cacheInvalidations += 1 }
            )
            runBlocking {
                assertTrue(repo.verifyAdminStatus(forceRefresh = true))
                // Clamping: totalCookies (30) < weeklyCookies (80) -> clamped to 80
                assertTrue(repo.updateReaderStats("u_mod", weeklyCookies = 80, totalCookies = 30, streakDays = 4).isSuccess)
                assertEquals(80, gateway.entries.first { it.uid == "u_mod" }.totalCookies)
                assertEquals(1, cacheInvalidations)

                assertTrue(repo.banUser("u_mod", "Test ban").isSuccess)
                assertEquals(2, cacheInvalidations)

                assertTrue(repo.deleteReaderFromLeaderboard("u_mod").isSuccess)
                assertEquals(3, cacheInvalidations)
            }

            // Inline error flags in AdminViewModel
            val vm = AdminViewModel(adminRepository = repo, ioDispatcher = dispatcher)
            vm.onUpdateMinVersionCodeChange("")
            vm.saveUpdatePrompt()
            assertTrue(vm.uiState.value.updateVersionError)
            vm.onUpdateMinVersionCodeChange("1")
            assertFalse(vm.uiState.value.updateVersionError)

            vm.onUpdateEnabledChange(true)
            vm.onUpdateDownloadUrlChange("javascript:evil")
            vm.saveUpdatePrompt()
            assertTrue(vm.uiState.value.updateUrlError)

            vm.onChallengeTargetCookiesChange("0")
            vm.saveWeeklyChallenge()
            assertTrue(vm.uiState.value.challengeTargetError)

            vm.onNewYearEventEndDateChange("invalid")
            vm.saveNewYearEvent()
            assertTrue(vm.uiState.value.nyEventDateError)

            vm.onNewYearEventEndDateChange("2026-12-31")
            vm.onNewYearEventTargetCookiesChange("0")
            vm.saveNewYearEvent()
            assertTrue(vm.uiState.value.nyEventTargetError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun `AdminPanelScreen disables Clear Bio and Reset Name when already clean and displays inline field errors`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        authManager.seedUserForTest(LeaderboardAuthUser(uid = "admin_uid_ui", displayName = "Admin"))

        val weekId = LocalDayUtil.studyIsoWeekId(1_700_000_000_000L)
        val gateway = FakeAdminRemoteGateway().apply {
            adminUids.add("admin_uid_ui")
            entries.add(
                LeaderboardEntry(
                    uid = "u_clean",
                    displayName = LeaderboardEntry.DEFAULT_DISPLAY_NAME,
                    bio = "   ",
                    weeklyCookies = 20,
                    totalCookies = 50,
                    streakDays = 1,
                    bunnyStage = 1,
                    weekId = weekId,
                    newYear2026Unlocked = true,
                    updatedAt = 100L
                )
            )
        }
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val adminRepo = AdminRepository(
                authManager = authManager,
                gateway = gateway,
                ioDispatcher = dispatcher,
                clockMillis = { 1_700_000_000_000L },
                observeAuthImmediately = false
            )
            runBlocking { adminRepo.verifyAdminStatus(forceRefresh = true) }
            val vm = AdminViewModel(adminRepository = adminRepo, ioDispatcher = dispatcher)
            vm.refreshDashboard()

            // Trigger inline validation error on NY Event target
            vm.onNewYearEventTargetCookiesChange("0")
            vm.saveNewYearEvent()

            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                    AdminPanelScreen(viewModel = vm, onBackClick = {})
                }
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_panel_list").performScrollToKey("admin_ny_event")
            composeRule.onNodeWithTag("admin_ny_event_target_error", useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()

            composeRule.onNodeWithTag("admin_panel_list").performScrollToKey("u_clean")
            composeRule.onNodeWithTag("admin_reader_row_u_clean").performClick()
            composeRule.onNodeWithTag("admin_moderation_modal").assertIsDisplayed()
            composeRule.onNodeWithTag("admin_modal_clear_bio_btn").performScrollTo().assertIsNotEnabled()
            composeRule.onNodeWithTag("admin_modal_reset_name_btn").performScrollTo().assertIsNotEnabled()
            composeRule.onNodeWithTag("admin_modal_save_stats_btn").performScrollTo().assertIsEnabled()
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeAdminRemoteGateway : AdminRemoteGateway {
    val adminUids = mutableSetOf<String>()
    var throwOnAdminCheck = false
    var adminCheckCalls = 0
    var announcement = GlobalAnnouncementConfig()
    var maintenance = MaintenanceConfig()
    var updatePrompt = UpdatePromptConfig()
    var weeklyChallenge = WeeklyChallengeConfig()
    var newYearEvent = NewYearEventConfig()
    val entries = mutableListOf<LeaderboardEntry>()
    val bans = linkedMapOf<String, BanRecord>()

    override fun isAvailable(): Boolean = true

    override suspend fun isAdminDocumentPresent(uid: String): Boolean {
        adminCheckCalls += 1
        if (throwOnAdminCheck) error("Simulated Firestore permission error")
        return uid in adminUids
    }

    override suspend fun fetchAnnouncement(): GlobalAnnouncementConfig = announcement
    override suspend fun fetchMaintenance(): MaintenanceConfig = maintenance
    override suspend fun fetchUpdatePrompt(): UpdatePromptConfig = updatePrompt
    override suspend fun fetchWeeklyChallenge(): WeeklyChallengeConfig = weeklyChallenge
    override suspend fun fetchNewYearEvent(): NewYearEventConfig = newYearEvent

    override suspend fun saveAnnouncement(config: GlobalAnnouncementConfig) {
        announcement = config
    }

    override suspend fun saveMaintenance(config: MaintenanceConfig) {
        maintenance = config
    }

    override suspend fun saveUpdatePrompt(config: UpdatePromptConfig) {
        updatePrompt = config
    }

    override suspend fun saveWeeklyChallenge(config: WeeklyChallengeConfig) {
        weeklyChallenge = config
    }

    override suspend fun saveNewYearEvent(config: NewYearEventConfig) {
        newYearEvent = config
    }

    override suspend fun fetchLeaderboardEntries(currentWeekId: String): List<LeaderboardEntry> =
        entries.toList()

    override suspend fun fetchBannedUsers(): List<BanRecord> = bans.values.toList()

    override suspend fun updateReaderStats(
        uid: String,
        weeklyCookies: Int,
        totalCookies: Int,
        streakDays: Int,
        weekId: String,
        updatedAt: Long
    ) {
        val idx = entries.indexOfFirst { it.uid == uid }
        if (idx >= 0) {
            entries[idx] = entries[idx].copy(
                weeklyCookies = weeklyCookies,
                totalCookies = totalCookies,
                streakDays = streakDays,
                weekId = weekId,
                updatedAt = updatedAt
            )
        }
    }

    override suspend fun clearReaderBio(uid: String, updatedAt: Long) {
        val idx = entries.indexOfFirst { it.uid == uid }
        if (idx >= 0) {
            entries[idx] = entries[idx].copy(bio = "", updatedAt = updatedAt)
        }
    }

    override suspend fun resetReaderDisplayName(uid: String, defaultName: String, updatedAt: Long) {
        val idx = entries.indexOfFirst { it.uid == uid }
        if (idx >= 0) {
            entries[idx] = entries[idx].copy(displayName = defaultName, updatedAt = updatedAt)
        }
    }

    override suspend fun deleteLeaderboardEntry(uid: String) {
        entries.removeAll { it.uid == uid }
    }

    override suspend fun banUser(record: BanRecord) {
        bans[record.uid] = record
    }

    override suspend fun unbanUser(uid: String) {
        bans.remove(uid)
    }
}
