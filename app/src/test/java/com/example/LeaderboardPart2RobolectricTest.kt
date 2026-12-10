package com.example

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.AppLanguage
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.remote.firebase.LeaderboardAuthManager
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.ui.leaderboard.LeaderboardAvatarBadge
import com.example.ui.leaderboard.LeaderboardAvatarColors
import com.example.ui.leaderboard.LeaderboardAvatarIcons
import com.example.ui.leaderboard.LeaderboardProfileScreen
import com.example.ui.leaderboard.LeaderboardScreen
import com.example.ui.leaderboard.LeaderboardViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
                    onMyProfileClick = { myProfileClicks += 1 },
                    onUserClick = {}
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
}
