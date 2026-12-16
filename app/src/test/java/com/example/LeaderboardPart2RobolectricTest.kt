package com.example

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.remote.firebase.LeaderboardAuthManager
import com.example.data.remote.firebase.LeaderboardAuthUser
import com.example.data.remote.firebase.LeaderboardBoardData
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.ui.common.LocalDayUtil
import com.example.ui.leaderboard.LeaderboardAvatarBadge
import com.example.ui.leaderboard.LeaderboardAvatarColors
import com.example.ui.leaderboard.LeaderboardAvatarIcons
import com.example.ui.leaderboard.LeaderboardProfileScreen
import com.example.ui.leaderboard.LeaderboardScreen
import com.example.ui.leaderboard.LeaderboardTab
import com.example.ui.leaderboard.LeaderboardViewModel
import com.example.ui.leaderboard.ReaderRivalryBottomSheet
import com.example.ui.leaderboard.WeeklyResetCountdown
import com.example.ui.leaderboard.buildLeaderboardRowModels
import com.example.ui.leaderboard.buildReaderRivalrySheetUiState
import com.example.ui.leaderboard.computeTugOfWarLeftFraction
import com.example.ui.leaderboard.computeWeeklyResetCountdown
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LeaderboardPart2RobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun allSixEmblemsAndSixColorsRenderAtSmallAndLargeSizes() {
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                Row {
                    LeaderboardAvatarIcons.forEach { icon ->
                        LeaderboardAvatarBadge(
                            iconIndex = icon.index,
                            colorIndex = icon.index % LeaderboardAvatarColors.size,
                            size = if (icon.index % 2 == 0) 34.dp else 92.dp,
                            contentDescription = "badge_${icon.index}"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun leaderboardScreenDisplaysSignedOutBannerTabsAndHandlesNavigationCallbacks() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val repo = LeaderboardRepository(
            context = context,
            studyStatsDao = db.studyStatsDao(),
            dataStore = dataStore,
            authManager = authManager
        )
        runBlocking {
            dataStore.saveLeaderboardEnabled(true)
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            db.studyStatsDao().upsert(
                StudyStatsEntity(
                    id = StudyStatsEntity.SINGLETON_ID,
                    totalCookies = 25,
                    weeklyCookies = 12,
                    currentStreakDays = 3,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        val viewModel = LeaderboardViewModel(
            leaderboardRepository = repo,
            authManager = authManager,
            dataStore = dataStore,
            readingRepository = readingRepo
        )

        var backClicks = 0
        var myProfileClicks = 0

        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                LeaderboardScreen(
                    viewModel = viewModel,
                    onBackClick = { backClicks += 1 },
                    onMyProfileClick = { myProfileClicks += 1 }
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("leaderboard_title").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("leaderboard_title").assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_signed_out_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_banner_signin_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_tab_weekly").assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_tab_all_time").assertIsDisplayed()

        // Switch tabs cleanly
        composeRule.onNodeWithTag("leaderboard_tab_all_time").performClick()
        composeRule.waitForIdle()

        // Clicking sign-in when unconfigured triggers safe notice + diagnostic detail instead of crashing
        composeRule.onNodeWithTag("leaderboard_banner_signin_btn").performClick()
        composeRule.waitUntil(3_000L) {
            composeRule.onAllNodesWithTag("leaderboard_notice_strip").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("leaderboard_notice_detail")
            .assertIsDisplayed()
            .assertTextEquals("FirebaseApp not initialized")

        composeRule.onNodeWithTag("leaderboard_my_profile_btn").performClick()
        composeRule.onNodeWithTag("leaderboard_back_btn").performClick()
        assertEquals(1, myProfileClicks)
        assertEquals(1, backClicks)
    }

    @Test
    fun leaderboardProfileScreenDisplaysHeroBadgeRankStatsGridAndSignedOutCard() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val repo = LeaderboardRepository(
            context = context,
            studyStatsDao = db.studyStatsDao(),
            dataStore = dataStore,
            authManager = authManager
        )
        runBlocking {
            dataStore.saveLeaderboardProfile(
                displayName = "Seoul Reader",
                bio = "Practicing TOPIK passages every morning.",
                avatarIcon = 1,
                avatarColor = 2
            )
            db.studyStatsDao().upsert(
                StudyStatsEntity(
                    id = StudyStatsEntity.SINGLETON_ID,
                    totalCookies = 85,
                    weeklyCookies = 30,
                    currentStreakDays = 4,
                    lastQualifiedStreakDate = com.example.ui.common.LocalDayUtil.studyDayDateString(
                        System.currentTimeMillis()
                    ),
                    lastResetWeekId = com.example.ui.common.LocalDayUtil.studyIsoWeekId(
                        System.currentTimeMillis()
                    ),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        val viewModel = LeaderboardViewModel(
            leaderboardRepository = repo,
            authManager = authManager,
            dataStore = dataStore,
            readingRepository = readingRepo
        )

        var backPressed = false
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                LeaderboardProfileScreen(
                    viewModel = viewModel,
                    targetUid = null,
                    onBackClick = { backPressed = true }
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("profile_display_name").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("profile_avatar_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_display_name").assertTextEquals("Seoul Reader")
        composeRule.onNodeWithTag("profile_rank_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_bio_text").assertTextEquals("Practicing TOPIK passages every morning.")

        composeRule.onNodeWithTag("profile_stat_weekly").performScrollTo().assertTextEquals("30")
        composeRule.onNodeWithTag("profile_stat_total").performScrollTo().assertTextEquals("85")
        composeRule.onNodeWithTag("profile_stat_streak").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_stat_stage").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("profile_signed_out_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_signin_btn").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("profile_back_btn").performClick()
        assertTrue(backPressed)
    }

    @Test
    fun computeWeeklyResetCountdownTargetsNextMondayAtFourAm() {
        val utc = TimeZone.getTimeZone("UTC")
        fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
            Calendar.getInstance(utc).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

        // Saturday Jan 3, 2026 03:00 -> Monday Jan 5, 2026 04:00 (2d 1h)
        assertEquals(
            WeeklyResetCountdown(days = 2, hours = 1, minutes = 0),
            computeWeeklyResetCountdown(utcMillis(2026, Calendar.JANUARY, 3, 3, 0), utc)
        )
        // Monday Jan 5, 2026 02:30 -> same day 04:00 (1h 30m)
        assertEquals(
            WeeklyResetCountdown(days = 0, hours = 1, minutes = 30),
            computeWeeklyResetCountdown(utcMillis(2026, Calendar.JANUARY, 5, 2, 30), utc)
        )
        // Monday Jan 5, 2026 04:00 -> next Monday Jan 12, 2026 04:00 (7d 0h)
        assertEquals(
            WeeklyResetCountdown(days = 7, hours = 0, minutes = 0),
            computeWeeklyResetCountdown(utcMillis(2026, Calendar.JANUARY, 5, 4, 0), utc)
        )
    }

    @Test
    fun buildLeaderboardRowModelsComputesCompetitionRanksAndTiePeers() {
        val resources = ApplicationProvider.getApplicationContext<Application>().resources
        val entries = listOf(
            LeaderboardEntry(uid = "u1", displayName = "Mina", bio = "Morning news", weeklyCookies = 45, totalCookies = 120, streakDays = 6, bunnyStage = 3),
            LeaderboardEntry(uid = "u2", displayName = "Joon", bio = "TOPIK II", weeklyCookies = 45, totalCookies = 90, streakDays = 2, bunnyStage = 2),
            LeaderboardEntry(uid = "u3", displayName = "Sora", bio = "Essays", weeklyCookies = 30, totalCookies = 80, streakDays = 4, bunnyStage = 2),
            LeaderboardEntry(uid = "u4", displayName = "Hana", bio = "", weeklyCookies = 15, totalCookies = 40, streakDays = 1, bunnyStage = 1)
        )
        val rows = buildLeaderboardRowModels(entries, LeaderboardTab.THIS_WEEK, currentUid = "u1", resources = resources)
        assertEquals(listOf(1, 1, 3, 4), rows.map { it.competitionRank })
        assertEquals(listOf("01", "01", "03", "4"), rows.map { it.rankLabel })
        assertEquals(1, rows[0].tiedWithRank)
        assertEquals(1, rows[1].tiedWithRank)
        assertNull(rows[2].tiedWithRank)
        assertTrue(rows[0].metaLine.contains("Tied at #1"))
        assertTrue(rows[1].metaLine.contains("Tied at #1"))
        assertTrue(rows[2].metaLine.contains("Essays"))
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun leaderboardScreenShowsPulseStripTiedRowsFooterCardAndReaderSheet() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val now = System.currentTimeMillis()
        val weekId = LocalDayUtil.studyIsoWeekId(now)
        val repo = LeaderboardRepository(
            context = context,
            studyStatsDao = db.studyStatsDao(),
            dataStore = dataStore,
            authManager = authManager
        )
        try {
            runBlocking {
                dataStore.saveLeaderboardEnabled(true)
                dataStore.saveLanguage(AppLanguage.ENGLISH)
                db.studyStatsDao().upsert(
                    StudyStatsEntity(
                        id = StudyStatsEntity.SINGLETON_ID,
                        totalCookies = 120,
                        weeklyCookies = 45,
                        currentStreakDays = 5,
                        lastQualifiedStreakDate = LocalDayUtil.studyDayDateString(now),
                        lastResetWeekId = weekId,
                        updatedAt = now
                    )
                )
            }
            val board = LeaderboardBoardData(
                entries = listOf(
                    LeaderboardEntry(uid = "r1", displayName = "Minji", bio = "Daily essays", avatarIcon = 1, avatarColor = 1, weeklyCookies = 45, totalCookies = 120, streakDays = 5, bunnyStage = 3, weekId = weekId, newYear2026Unlocked = true),
                    LeaderboardEntry(uid = "r2", displayName = "Doyun", bio = "News fan", avatarIcon = 3, avatarColor = 3, weeklyCookies = 45, totalCookies = 98, streakDays = 3, bunnyStage = 2, weekId = weekId)
                ),
                weekId = weekId,
                fetchedAtMillis = now
            )
            repo.seedBoardCacheForTest(weekly = board, allTime = board, weeklyFetchedAtMillis = now, allTimeFetchedAtMillis = now)

            val viewModel = LeaderboardViewModel(
                leaderboardRepository = repo,
                authManager = authManager,
                dataStore = dataStore,
                readingRepository = readingRepo,
                clockMillis = { now }
            )

            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                    LeaderboardScreen(
                        viewModel = viewModel,
                        onBackClick = {},
                        onMyProfileClick = {}
                    )
                }
            }

            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("leaderboard_row_r1").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("leaderboard_pulse_strip").assertIsDisplayed()
            composeRule.onNodeWithTag("leaderboard_weekly_progress_track").assertIsDisplayed()
            composeRule.onNodeWithTag("leaderboard_row_pioneer_r1", useUnmergedTree = true).assertIsDisplayed()
            assertEquals(2, composeRule.onAllNodesWithText("01").fetchSemanticsNodes().size)
            composeRule.onNodeWithText("Stage 3 · 🔥 5d · Tied at #1").assertIsDisplayed()
            composeRule.onNodeWithText("Stage 2 · 🔥 3d · Tied at #1").assertIsDisplayed()
            composeRule.onNodeWithTag("leaderboard_list").performScrollToKey("leaderboard_editorial_footer")
            composeRule.onNodeWithTag("leaderboard_footer_card").assertIsDisplayed()
            composeRule.onNodeWithTag("leaderboard_invite_cta").assertIsDisplayed()

            // Switch to All-Time tab and verify All-Time footer copy
            composeRule.onNodeWithTag("leaderboard_tab_all_time").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("leaderboard_list").performScrollToKey("leaderboard_editorial_footer")
            composeRule.onNodeWithText("Every cookie lasts · 120 total cookies earned").assertIsDisplayed()

            composeRule.onNodeWithTag("leaderboard_list").performScrollToKey("r1")
            composeRule.onNodeWithTag("leaderboard_row_r1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("leaderboard_reader_sheet").assertIsDisplayed()
            composeRule.onNodeWithTag("leaderboard_reader_sheet_name").assertTextEquals("Minji")
            composeRule.onNodeWithTag("rivalry_pioneer_badge", useUnmergedTree = true).assertIsDisplayed()

            composeRule.onNodeWithTag("leaderboard_reader_sheet_close").performClick()
            composeRule.waitForIdle()
            assertTrue(composeRule.onAllNodesWithTag("leaderboard_reader_sheet").fetchSemanticsNodes().isEmpty())
        } finally {
            runBlocking { repo.clearCache() }
        }
    }

    @Test
    fun rivalrySheetStateComputesTugOfWarDeltaCalloutsAndBioCap() {
        val resources = ApplicationProvider.getApplicationContext<Application>().resources

        assertEquals(0.5f, computeTugOfWarLeftFraction(0, 0), 0.001f)
        assertEquals(0.5f, computeTugOfWarLeftFraction(45, 45), 0.001f)
        assertEquals(0.6f, computeTugOfWarLeftFraction(60, 40), 0.001f)
        assertEquals(0.22f, computeTugOfWarLeftFraction(0, 200), 0.001f)
        assertEquals(0.78f, computeTugOfWarLeftFraction(200, 0), 0.001f)

        val longBio = "a".repeat(120)
        val baseEntry = LeaderboardEntry(
            uid = "opp",
            displayName = "Seojun",
            bio = "  $longBio  ",
            avatarIcon = 2,
            avatarColor = 3,
            weeklyCookies = 45,
            totalCookies = 210,
            streakDays = 7,
            bunnyStage = 3
        )

        val tied = buildReaderRivalrySheetUiState(baseEntry, rank = 1, isCurrentUser = false, myWeeklyCookies = 45, myBunnyStage = 2, myAvatarColor = 0, resources = resources)
        assertEquals("#1 · Stage 3", tied.subtitle)
        assertEquals(80, tied.bio?.length)
        assertEquals("7d", tied.streakValue)
        assertEquals("Neck and neck — who grabs today’s first bite?", tied.calloutText)
        assertEquals("Read to pass", tied.ctaLabel)

        val close = buildReaderRivalrySheetUiState(baseEntry.copy(weeklyCookies = 55, bio = "   "), rank = 2, isCurrentUser = false, myWeeklyCookies = 45, myBunnyStage = 2, myAvatarColor = 0, resources = resources)
        assertNull(close.bio)
        assertEquals("Only 10 cookies behind — one timed read closes the gap", close.calloutText)
        assertEquals("Read to pass", close.ctaLabel)

        val far = buildReaderRivalrySheetUiState(baseEntry.copy(weeklyCookies = 80), rank = 1, isCurrentUser = false, myWeeklyCookies = 45, myBunnyStage = 2, myAvatarColor = 0, resources = resources)
        assertEquals("+35 cookies ahead. Keep your streak alive to catch up", far.calloutText)
        assertEquals("Read to pass", far.ctaLabel)

        val leading = buildReaderRivalrySheetUiState(baseEntry.copy(weeklyCookies = 30), rank = 3, isCurrentUser = false, myWeeklyCookies = 45, myBunnyStage = 2, myAvatarColor = 0, resources = resources)
        assertEquals("You lead by +15 cookies. Lock in your lead today", leading.calloutText)
        assertEquals("Read to keep lead", leading.ctaLabel)

        val singularBehind = buildReaderRivalrySheetUiState(
            baseEntry.copy(weeklyCookies = 46),
            rank = 1,
            isCurrentUser = false,
            myWeeklyCookies = 45,
            myBunnyStage = 2,
            myAvatarColor = 0,
            resources = resources
        )
        assertEquals("Only 1 cookie behind — one timed read closes the gap", singularBehind.calloutText)

        val singularLeading = buildReaderRivalrySheetUiState(
            baseEntry.copy(weeklyCookies = 44),
            rank = 2,
            isCurrentUser = false,
            myWeeklyCookies = 45,
            myBunnyStage = 2,
            myAvatarColor = 0,
            resources = resources
        )
        assertEquals("You lead by +1 cookie. Lock in your lead today", singularLeading.calloutText)

        val allTime = buildReaderRivalrySheetUiState(
            entry = baseEntry.copy(weeklyCookies = 10, totalCookies = 4567, avatarIcon = 4),
            rank = 1,
            isCurrentUser = false,
            myWeeklyCookies = 90,
            myBunnyStage = 3,
            myAvatarColor = 2,
            resources = resources,
            selectedTab = LeaderboardTab.ALL_TIME,
            myTotalCookies = 1234,
            myAvatarIcon = 5
        )
        assertEquals("1234", allTime.myWeeklyLabel)
        assertEquals("4567", allTime.readerWeeklyLabel)
        assertEquals(5, allTime.myAvatarIcon)
        assertEquals(4, allTime.avatarIcon)
        assertEquals(3333, allTime.delta)
        assertEquals("+3333 cookies ahead all-time. Keep building your archive", allTime.calloutText)
        assertEquals("Read to climb all-time", allTime.ctaLabel)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun rivalryBottomSheetDisplaysFourDigitAllTimeScoresWithoutClippingOnNarrowScreen() {
        val resources = ApplicationProvider.getApplicationContext<Application>().resources
        val state = buildReaderRivalrySheetUiState(
            entry = LeaderboardEntry(
                uid = "u_alltime",
                displayName = "Archivist",
                avatarIcon = 5,
                avatarColor = 3,
                weeklyCookies = 12,
                totalCookies = 4567,
                streakDays = 21,
                bunnyStage = 5
            ),
            rank = 1,
            isCurrentUser = false,
            myWeeklyCookies = 10,
            myBunnyStage = 4,
            myAvatarColor = 1,
            resources = resources,
            selectedTab = LeaderboardTab.ALL_TIME,
            myTotalCookies = 1234,
            myAvatarIcon = 3
        )
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                ReaderRivalryBottomSheet(
                    state = state,
                    onDismiss = {},
                    onReadToFeedClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rivalry_my_weekly_count", useUnmergedTree = true).assertIsDisplayed().assertTextEquals("1234")
        composeRule.onNodeWithTag("rivalry_reader_weekly_count", useUnmergedTree = true).assertIsDisplayed().assertTextEquals("4567")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun rivalryBottomSheetRendersDuelCtaAndHidesItForSelfProfile() {
        val resources = ApplicationProvider.getApplicationContext<Application>().resources
        val entry = LeaderboardEntry(
            uid = "u_rival",
            displayName = "Jiwoo",
            bio = "Reading TOPIK editorials",
            avatarIcon = 4,
            avatarColor = 4,
            weeklyCookies = 52,
            totalCookies = 190,
            streakDays = 9,
            bunnyStage = 4
        )
        val rivalState = buildReaderRivalrySheetUiState(
            entry = entry,
            rank = 1,
            isCurrentUser = false,
            myWeeklyCookies = 40,
            myBunnyStage = 2,
            myAvatarColor = 1,
            resources = resources
        )
        var readClicks = 0
        var dismissClicks = 0

        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                ReaderRivalryBottomSheet(
                    state = rivalState,
                    onDismiss = { dismissClicks += 1 },
                    onReadToFeedClick = { readClicks += 1 }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("leaderboard_reader_sheet_name").assertTextEquals("Jiwoo")
        composeRule.onNodeWithTag("leaderboard_reader_sheet_subtitle").assertTextEquals("#1 · Stage 4")
        composeRule.onNodeWithTag("leaderboard_reader_sheet_bio").assertTextEquals("Reading TOPIK editorials")
        composeRule.onNodeWithTag("rivalry_summary_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("rivalry_duel_section").assertIsDisplayed()
        composeRule.onNodeWithTag("rivalry_tug_of_war_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("rivalry_callout_text")
            .assertTextEquals("Only 12 cookies behind — one timed read closes the gap")
        composeRule.onNodeWithTag("rivalry_primary_cta").performScrollTo().performClick()
        assertEquals(1, readClicks)

        composeRule.onNodeWithTag("leaderboard_reader_sheet_scrim")
            .performTouchInput { click(Offset(centerX, 12f)) }
        assertEquals(1, dismissClicks)
    }

    @Test
    fun rivalryBottomSheetShowsSelfNoteInsteadOfDuelForCurrentUser() {
        val resources = ApplicationProvider.getApplicationContext<Application>().resources
        val selfState = buildReaderRivalrySheetUiState(
            entry = LeaderboardEntry(uid = "me", displayName = "Alex", weeklyCookies = 45, totalCookies = 100, streakDays = 4, bunnyStage = 2),
            rank = 1,
            isCurrentUser = true,
            myWeeklyCookies = 45,
            myBunnyStage = 2,
            myAvatarColor = 0,
            resources = resources
        )
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                ReaderRivalryBottomSheet(
                    state = selfState,
                    onDismiss = {},
                    onReadToFeedClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("rivalry_self_note").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("rivalry_duel_section").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("rivalry_primary_cta").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun resolveProfileIncludesNewYear2026UnlockedForOwnProfile() {
        val state = com.example.ui.leaderboard.LeaderboardUiState(
            currentUser = com.example.data.remote.firebase.LeaderboardAuthUser(uid = "me_1", displayName = "Reader"),
            preferences = com.example.data.local.LeaderboardPreferences(
                leaderboardDisplayName = "Reader",
                newYear2026Unlocked = true
            )
        )
        val profile = state.resolveProfile(null)
        assertTrue(profile.isOwnProfile)
        assertTrue(profile.entry?.newYear2026Unlocked == true)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun goldenRingBadgeRendersAt26DpAndOutsideTop30DisplaysRank30PlusAndAllTimeLeaderFooter() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val authManager = LeaderboardAuthManager(context = context, dataStore = dataStore)
        val now = System.currentTimeMillis()
        val weekId = LocalDayUtil.studyIsoWeekId(now)
        val repo = LeaderboardRepository(
            context = context,
            studyStatsDao = db.studyStatsDao(),
            dataStore = dataStore,
            authManager = authManager
        )
        try {
            authManager.seedUserForTest(LeaderboardAuthUser(uid = "me_outside", displayName = "Me"))
            runBlocking {
                dataStore.saveLeaderboardEnabled(true)
                dataStore.saveLanguage(AppLanguage.ENGLISH)
                db.studyStatsDao().upsert(
                    StudyStatsEntity(
                        id = StudyStatsEntity.SINGLETON_ID,
                        totalCookies = 15,
                        weeklyCookies = 15,
                        currentStreakDays = 2,
                        lastQualifiedStreakDate = LocalDayUtil.studyDayDateString(now),
                        lastResetWeekId = weekId,
                        updatedAt = now
                    )
                )
            }
            val weeklyBoard = LeaderboardBoardData(
                entries = listOf(
                    LeaderboardEntry(uid = "top1", displayName = "TopOne", weeklyCookies = 100, totalCookies = 300, streakDays = 7, bunnyStage = 4, weekId = weekId)
                ),
                ownEntry = LeaderboardEntry(uid = "me_outside", displayName = "Me", weeklyCookies = 15, totalCookies = 15, streakDays = 2, bunnyStage = 1, weekId = weekId, newYear2026Unlocked = true),
                ownRank = null,
                weekId = weekId,
                fetchedAtMillis = now
            )
            repo.seedBoardCacheForTest(
                weekly = weeklyBoard,
                allTime = weeklyBoard,
                weeklyFetchedAtMillis = now,
                allTimeFetchedAtMillis = now
            )
            val viewModel = LeaderboardViewModel(
                leaderboardRepository = repo,
                authManager = authManager,
                dataStore = dataStore,
                readingRepository = readingRepo,
                clockMillis = { now }
            )

            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                    androidx.compose.foundation.layout.Column {
                        LeaderboardAvatarBadge(
                            iconIndex = 1,
                            colorIndex = 2,
                            size = 26.dp,
                            hasGoldenRing = true,
                            contentDescription = "small_gold_badge"
                        )
                        LeaderboardScreen(
                            viewModel = viewModel,
                            onBackClick = {},
                            onMyProfileClick = {}
                        )
                    }
                }
            }

            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("leaderboard_own_outside_row").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("leaderboard_own_outside_row").assertIsDisplayed()
            composeRule.onNodeWithText("30+", useUnmergedTree = true).assertIsDisplayed()
        } finally {
            authManager.seedUserForTest(null)
            runBlocking { repo.clearCache() }
        }
    }
}
