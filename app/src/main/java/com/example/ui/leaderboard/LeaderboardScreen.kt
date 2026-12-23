package com.example.ui.leaderboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.ui.common.LocalDayUtil
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedPalette
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.ReedTypography
import com.example.ui.theme.FestiveGoldCrispCreamText
import com.example.ui.theme.FestiveGoldWarmCharcoal
import com.example.ui.theme.WarmCharcoalBottomSnowdrift
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.festiveGoldTextColor
import com.example.ui.theme.isNewYearDecorEnabled
import com.example.ui.theme.reedPressScale
import java.util.Calendar
import java.util.TimeZone

internal const val WEEKLY_COOKIE_GOAL = 150
private const val FOOTER_MAX_EXCLUSIVE_READERS = 5
private val RankOchreAccentLight = Color(0xFF8C5E1A)
private val RankOchreAccentDark = Color(0xFFD8A85C)
private val RankSageAccentLight = Color(0xFF3F5E46)
private val RankSageAccentDark = Color(0xFF8DB094)
private val BannerShape = RoundedCornerShape(12.dp)

@Immutable
internal data class WeeklyResetCountdown(
    val days: Int,
    val hours: Int,
    val minutes: Int
)

@Immutable
internal data class LeaderboardRowUiModel(
    val entry: LeaderboardEntry,
    val competitionRank: Int?,
    val rankLabel: String,
    val isTopThree: Boolean,
    val tiedWithRank: Int?,
    val metaLine: String,
    val score: Int,
    val scoreLabel: String,
    val isCurrentUser: Boolean,
    val isOutsideTop30: Boolean
)

@Immutable
private data class LeaderboardRowStyles(
    val rankTopStyle: TextStyle,
    val rankRegularStyle: TextStyle,
    val nameRegularStyle: TextStyle,
    val nameCurrentStyle: TextStyle,
    val youBadgeStyle: TextStyle,
    val metaStyle: TextStyle,
    val scoreStyle: TextStyle
)

@Composable
private fun rememberLeaderboardRowStyles(
    typography: ReedTypography,
    colors: ReedPalette
): LeaderboardRowStyles = remember(typography, colors) {
    val serifFamily = typography.titleMedium.fontFamily
    LeaderboardRowStyles(
        rankTopStyle = typography.titleMedium.copy(
            fontFamily = serifFamily,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum"
        ),
        rankRegularStyle = typography.bodyMedium.copy(
            fontFamily = serifFamily,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
            color = colors.textSecondary
        ),
        nameRegularStyle = typography.bodyMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        ),
        nameCurrentStyle = typography.bodyMedium.copy(
            fontWeight = FontWeight.Bold,
            color = if (colors.isDark) FestiveGoldWarmCharcoal else FestiveGoldCrispCreamText
        ),
        youBadgeStyle = typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            color = colors.onAccentDark
        ),
        metaStyle = typography.bodySmall.copy(
            color = colors.textSecondary
        ),
        scoreStyle = typography.labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
            color = colors.textPrimary
        )
    )
}

@Composable
fun LeaderboardScreen(
    viewModel: LeaderboardViewModel,
    onBackClick: () -> Unit,
    onMyProfileClick: () -> Unit,
    onReadToFeedClick: () -> Unit = onBackClick,
    clockMillis: () -> Long = System::currentTimeMillis
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = context.resources
    val appLanguage = LocalAppLanguage.current
    val colors = ReedTheme.colors
    val typography = ReedTheme.typography
    val rowHairline = colors.textPrimary.copy(alpha = 0.10f)
    val tabHairline = colors.textPrimary.copy(alpha = 0.16f)
    val currentUserTint = colors.textPrimary.copy(alpha = 0.045f)
    val rankFirstColor = if (colors.isDark) LeaderboardEmblemInk else colors.textPrimary
    val youBadgeText = stringResource(R.string.leaderboard_you_badge)
    val rowStyles = rememberLeaderboardRowStyles(typography, colors)

    var inspectedRow by remember { mutableStateOf<LeaderboardRowUiModel?>(null) }

    BackHandler(onBack = onBackClick)

    LaunchedEffect(Unit) {
        viewModel.refreshIfStale()
    }

    val board = uiState.activeBoard
    val entries = board.entries
    val currentUid = uiState.currentUser?.uid
    val selectedTab = uiState.selectedTab

    val ownStreakDays = uiState.localSummary.currentStreakDays.coerceAtLeast(0)
    val rowModels = remember(entries, selectedTab, currentUid, ownStreakDays, appLanguage, resources) {
        val syncedEntries = if (currentUid != null) {
            entries.map { entry ->
                if (entry.uid == currentUid) entry.copy(streakDays = ownStreakDays) else entry
            }
        } else {
            entries
        }
        buildLeaderboardRowModels(
            entries = syncedEntries,
            selectedTab = selectedTab,
            currentUid = currentUid,
            resources = resources
        )
    }

    val ownOutsideEntry = if (currentUid != null && board.ownRank == null) board.ownEntry else null
    val ownOutsideRow = remember(ownOutsideEntry, selectedTab, ownStreakDays, appLanguage, resources) {
        ownOutsideEntry?.let { entry ->
            buildOutsideTop30RowModel(
                entry = entry.copy(streakDays = ownStreakDays),
                selectedTab = selectedTab,
                resources = resources
            )
        }
    }

    val ownRowInList = remember(rowModels) { rowModels.firstOrNull { it.isCurrentUser } }
    val ownCompetitionRank = ownRowInList?.competitionRank ?: if (currentUid != null) board.ownRank else null
    val hasOwnOutsideRank = currentUid != null && ownOutsideEntry != null && ownCompetitionRank == null
    val ownWeeklyCookies = remember(currentUid, uiState.weeklyBoard, uiState.localSummary.weeklyCookies) {
        val boardEntry = if (currentUid != null) {
            uiState.weeklyBoard.entries.firstOrNull { it.uid == currentUid }
                ?: uiState.weeklyBoard.ownEntry?.takeIf { it.uid == currentUid }
        } else {
            null
        }
        (boardEntry?.weeklyCookies ?: uiState.localSummary.weeklyCookies).coerceAtLeast(0)
    }
    val ownTotalCookies = remember(currentUid, uiState.allTimeBoard, uiState.localSummary.totalCookies) {
        val boardEntry = if (currentUid != null) {
            uiState.allTimeBoard.entries.firstOrNull { it.uid == currentUid }
                ?: uiState.allTimeBoard.ownEntry?.takeIf { it.uid == currentUid }
        } else {
            null
        }
        (boardEntry?.totalCookies ?: uiState.localSummary.totalCookies).coerceAtLeast(0)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var countdownNowMillis by remember { mutableLongStateOf(clockMillis()) }
    DisposableEffect(lifecycleOwner, selectedTab, clockMillis) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && selectedTab == LeaderboardTab.THIS_WEEK) {
                countdownNowMillis = clockMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(selectedTab, clockMillis) {
        if (selectedTab != LeaderboardTab.THIS_WEEK) return@LaunchedEffect
        countdownNowMillis = clockMillis()
        while (true) {
            val now = clockMillis()
            val delayToNextMinute = (60_000L - (now % 60_000L)).coerceAtLeast(1_000L)
            delay(delayToNextMinute)
            countdownNowMillis = clockMillis()
        }
    }

    val countdownText = remember(countdownNowMillis, selectedTab, appLanguage, resources) {
        formatWeeklyResetCountdown(
            countdown = computeWeeklyResetCountdown(countdownNowMillis),
            resources = resources
        )
    }

    val readersCountLabel = pluralStringResource(
        R.plurals.leaderboard_readers_count,
        entries.size,
        entries.size
    )

    val pulseLeftText = when (selectedTab) {
        LeaderboardTab.THIS_WEEK -> when {
            ownCompetitionRank != null -> stringResource(
                R.string.leaderboard_pulse_rank_weekly,
                ownCompetitionRank,
                entries.size,
                countdownText
            )
            hasOwnOutsideRank -> stringResource(
                R.string.leaderboard_pulse_rank_outside_weekly,
                countdownText
            )
            entries.isNotEmpty() -> stringResource(
                R.string.leaderboard_pulse_readers_weekly,
                readersCountLabel,
                countdownText
            )
            else -> stringResource(R.string.leaderboard_pulse_reset_only, countdownText)
        }
        LeaderboardTab.ALL_TIME -> stringResource(R.string.leaderboard_pulse_all_time, readersCountLabel)
    }

    val weeklyGoalTarget = uiState.weeklyChallenge.effectiveTargetCookies()
    val challengeTitle = uiState.weeklyChallenge.titleFor(appLanguage).takeIf { it.isNotBlank() }

    val pulseRightText = when (selectedTab) {
        LeaderboardTab.THIS_WEEK -> stringResource(
            R.string.leaderboard_pulse_goal_progress,
            ownWeeklyCookies,
            weeklyGoalTarget
        )
        LeaderboardTab.ALL_TIME -> when {
            ownCompetitionRank != null -> stringResource(R.string.leaderboard_rank_badge, ownCompetitionRank)
            hasOwnOutsideRank -> stringResource(R.string.leaderboard_rank_outside)
            else -> null
        }
    }

    val weeklyGoalFraction = (ownWeeklyCookies.toFloat() / weeklyGoalTarget.toFloat()).coerceIn(0f, 1f)

    val activeInspectedRow = remember(inspectedRow, rowModels, ownOutsideRow) {
        val current = inspectedRow ?: return@remember null
        rowModels.firstOrNull { it.entry.uid == current.entry.uid }
            ?: ownOutsideRow?.takeIf { it.entry.uid == current.entry.uid }
            ?: current
    }

    val footerStatusText = remember(
        selectedTab,
        entries,
        currentUid,
        ownCompetitionRank,
        ownWeeklyCookies,
        ownTotalCookies,
        weeklyGoalTarget,
        appLanguage,
        resources
    ) {
        if (selectedTab == LeaderboardTab.ALL_TIME) {
            val leaderTotal = entries.firstOrNull()?.totalCookies ?: 0
            when {
                currentUid != null && ownCompetitionRank == 1 ->
                    resources.getString(R.string.leaderboard_footer_all_time_leading, ownTotalCookies)
                currentUid != null && leaderTotal > ownTotalCookies ->
                    resources.getString(
                        R.string.leaderboard_footer_all_time_chasing,
                        leaderTotal - ownTotalCookies,
                        ownTotalCookies
                    )
                else ->
                    resources.getString(R.string.leaderboard_footer_all_time_encourage, ownTotalCookies)
            }
        } else {
            val remaining = (weeklyGoalTarget - ownWeeklyCookies).coerceAtLeast(0)
            val leaderWeekly = entries.firstOrNull()?.weeklyCookies ?: 0
            when {
                ownWeeklyCookies >= weeklyGoalTarget ->
                    resources.getString(R.string.leaderboard_footer_goal_reached, ownWeeklyCookies)
                currentUid != null && ownCompetitionRank == 1 ->
                    resources.getString(R.string.leaderboard_footer_leading, remaining)
                currentUid != null && leaderWeekly > ownWeeklyCookies ->
                    resources.getString(R.string.leaderboard_footer_chasing, leaderWeekly - ownWeeklyCookies, remaining)
                else ->
                    resources.getString(R.string.leaderboard_footer_encourage, remaining)
            }
        }
    }

    val inviteChooserTitle = stringResource(R.string.leaderboard_invite_chooser_title)
    val inviteShareMessage = stringResource(R.string.leaderboard_invite_share_message)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        WarmCharcoalBottomSnowdrift(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(110.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FestiveTopGarland()
            LeaderboardTopBar(
                avatarIcon = uiState.preferences.leaderboardAvatarIcon,
                avatarColor = uiState.preferences.leaderboardAvatarColor,
                hasGoldenRing = uiState.preferences.newYear2026Unlocked,
                isRefreshing = uiState.isRefreshing,
                onBackClick = onBackClick,
                onRefreshClick = viewModel::refresh,
                onMyProfileClick = onMyProfileClick
            )
            ReedDivider(color = rowHairline)

            if (uiState.maintenanceConfig.enabled && !uiState.isAdmin) {
                val maintenanceMessage = uiState.maintenanceConfig.messageFor(appLanguage)
                    .ifBlank { stringResource(R.string.leaderboard_maintenance_default_body) }
                LeaderboardMaintenanceOverlay(
                    message = maintenanceMessage,
                    borderColor = rowHairline,
                    onBackClick = onBackClick,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                )
            } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Spacer(modifier = Modifier.height(12.dp))

                    if (uiState.maintenanceConfig.enabled && uiState.isAdmin) {
                        EditorialInfoBanner(
                            title = stringResource(R.string.leaderboard_maintenance_admin_bypass),
                            body = null,
                            borderColor = rowHairline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("leaderboard_admin_maintenance_bypass")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (!uiState.leaderboardEnabled) {
                        EditorialInfoBanner(
                            title = stringResource(R.string.leaderboard_disabled_notice),
                            body = null,
                            borderColor = rowHairline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("leaderboard_disabled_banner")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    } else if (uiState.currentUser == null) {
                        SignedOutLeaderboardBanner(
                            isSigningIn = uiState.isAuthInProgress,
                            borderColor = rowHairline,
                            onSignInClick = { viewModel.signIn(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("leaderboard_signed_out_banner")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    uiState.notice?.let { notice ->
                        NoticeStrip(
                            notice = notice,
                            noticeDetail = uiState.noticeDetail,
                            borderColor = rowHairline,
                            onDismiss = viewModel::dismissNotice,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    LeaderboardTabRow(
                        selectedTab = selectedTab,
                        unselectedBorderColor = tabHairline,
                        onSelectTab = viewModel::selectTab,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                WeeklyPulseStrip(
                    leftLabel = pulseLeftText,
                    rightLabel = pulseRightText,
                    challengeTitle = if (selectedTab == LeaderboardTab.THIS_WEEK) challengeTitle else null,
                    showProgress = selectedTab == LeaderboardTab.THIS_WEEK,
                    progressFraction = weeklyGoalFraction,
                    hairlineColor = rowHairline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("leaderboard_pulse_strip")
                )

                when {
                    uiState.isLoading && rowModels.isEmpty() -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            ReedCircularProgressIndicator(
                                color = colors.accentDark,
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("leaderboard_loading_indicator")
                            )
                        }
                    }

                    rowModels.isEmpty() -> {
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 20.dp, vertical = 18.dp)
                        ) {
                            EditorialInfoBanner(
                                title = stringResource(R.string.leaderboard_empty_title),
                                body = stringResource(R.string.leaderboard_empty_body),
                                borderColor = rowHairline,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("leaderboard_empty_state")
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 28.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("leaderboard_list")
                        ) {
                            items(
                                items = rowModels,
                                key = { row -> row.entry.uid },
                                contentType = { "leaderboard_row" }
                            ) { row ->
                                LeaderboardRow(
                                    row = row,
                                    styles = rowStyles,
                                    youBadgeText = youBadgeText,
                                    hairlineColor = rowHairline,
                                    currentUserTint = currentUserTint,
                                    rankFirstColor = rankFirstColor,
                                    youBadgeBg = colors.accentDark,
                                    onClick = { inspectedRow = row },
                                    modifier = Modifier.testTag("leaderboard_row_${row.entry.uid}")
                                )
                            }

                            if (ownOutsideRow != null) {
                                item(
                                    key = "own_outside_top_30_${ownOutsideRow.entry.uid}",
                                    contentType = "leaderboard_outside_row"
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .drawBehind {
                                                    val stroke = 1.dp.toPx()
                                                    drawLine(
                                                        color = rowHairline,
                                                        start = Offset(0f, size.height - stroke / 2f),
                                                        end = Offset(size.width, size.height - stroke / 2f),
                                                        strokeWidth = stroke
                                                    )
                                                }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            ReedText(
                                                text = "⋯",
                                                style = typography.titleSmall,
                                                color = colors.textSecondary,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        LeaderboardRow(
                                            row = ownOutsideRow,
                                            styles = rowStyles,
                                            youBadgeText = youBadgeText,
                                            hairlineColor = rowHairline,
                                            currentUserTint = currentUserTint,
                                            rankFirstColor = rankFirstColor,
                                            youBadgeBg = colors.accentDark,
                                            onClick = { inspectedRow = ownOutsideRow },
                                            modifier = Modifier.testTag("leaderboard_own_outside_row")
                                        )
                                    }
                                }
                            }

                            if (rowModels.size < FOOTER_MAX_EXCLUSIVE_READERS) {
                                item(
                                    key = "leaderboard_editorial_footer",
                                    contentType = "leaderboard_footer"
                                ) {
                                    EditorialFooterCard(
                                        statusLine = footerStatusText,
                                        borderColor = rowHairline,
                                        onInviteClick = {
                                            shareLeaderboardInvite(
                                                context = context,
                                                chooserTitle = inviteChooserTitle,
                                                shareMessage = inviteShareMessage
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 18.dp)
                                            .testTag("leaderboard_footer_card")
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        if (activeInspectedRow != null) {
            val myBunnyStage = (uiState.localSummary.stage.index + 1).coerceIn(1, 5)
            val myAvatarIcon = uiState.preferences.leaderboardAvatarIcon
            val myAvatarColor = uiState.preferences.leaderboardAvatarColor
            val myHasGoldenRing = uiState.preferences.newYear2026Unlocked
            val rivalrySheetState = remember(
                activeInspectedRow,
                selectedTab,
                ownWeeklyCookies,
                ownTotalCookies,
                myBunnyStage,
                myAvatarIcon,
                myAvatarColor,
                myHasGoldenRing,
                appLanguage,
                resources
            ) {
                buildReaderRivalrySheetUiState(
                    entry = activeInspectedRow.entry,
                    rank = activeInspectedRow.competitionRank,
                    isCurrentUser = activeInspectedRow.isCurrentUser,
                    myWeeklyCookies = ownWeeklyCookies,
                    myBunnyStage = myBunnyStage,
                    myAvatarColor = myAvatarColor,
                    resources = resources,
                    myHasGoldenRing = myHasGoldenRing,
                    selectedTab = selectedTab,
                    myTotalCookies = ownTotalCookies,
                    myAvatarIcon = myAvatarIcon
                )
            }
            ReaderRivalryBottomSheet(
                state = rivalrySheetState,
                onDismiss = { inspectedRow = null },
                onReadToFeedClick = {
                    inspectedRow = null
                    onReadToFeedClick()
                }
            )
        }
    }
}

@Composable
private fun LeaderboardTopBar(
    avatarIcon: Int,
    avatarColor: Int,
    hasGoldenRing: Boolean,
    isRefreshing: Boolean,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onMyProfileClick: () -> Unit
) {
    val myProfileDesc = stringResource(R.string.leaderboard_my_profile_desc)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
    ) {
        ReedIconButton(
            onClick = onBackClick,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(48.dp)
                .testTag("leaderboard_back_btn")
        ) {
            ReedIcon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = ReedTheme.colors.textPrimary
            )
        }

        ReedText(
            text = stringResource(R.string.leaderboard_title),
            style = ReedTheme.typography.headlineSmall,
            color = ReedTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp)
                .testTag("leaderboard_title")
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            ReedIconButton(
                onClick = onRefreshClick,
                enabled = !isRefreshing,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("leaderboard_refresh_btn")
            ) {
                if (isRefreshing) {
                    ReedCircularProgressIndicator(
                        color = ReedTheme.colors.textPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    ReedIcon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.leaderboard_refresh_desc),
                        tint = ReedTheme.colors.textPrimary
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onMyProfileClick)
                    .semantics { contentDescription = myProfileDesc }
                    .testTag("leaderboard_my_profile_btn")
            ) {
                LeaderboardAvatarBadge(
                    iconIndex = avatarIcon,
                    colorIndex = avatarColor,
                    size = 34.dp,
                    hasGoldenRing = hasGoldenRing
                )
            }
        }
    }
}

@Composable
private fun LeaderboardTabRow(
    selectedTab: LeaderboardTab,
    unselectedBorderColor: Color,
    onSelectTab: (LeaderboardTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        LeaderboardPillTab(
            label = stringResource(R.string.leaderboard_tab_weekly),
            isSelected = selectedTab == LeaderboardTab.THIS_WEEK,
            unselectedBorderColor = unselectedBorderColor,
            onClick = { onSelectTab(LeaderboardTab.THIS_WEEK) },
            modifier = Modifier
                .weight(1f)
                .testTag("leaderboard_tab_weekly")
        )
        LeaderboardPillTab(
            label = stringResource(R.string.leaderboard_tab_all_time),
            isSelected = selectedTab == LeaderboardTab.ALL_TIME,
            unselectedBorderColor = unselectedBorderColor,
            onClick = { onSelectTab(LeaderboardTab.ALL_TIME) },
            modifier = Modifier
                .weight(1f)
                .testTag("leaderboard_tab_all_time")
        )
    }
}

@Composable
private fun LeaderboardPillTab(
    label: String,
    isSelected: Boolean,
    unselectedBorderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
    val tabSpec = androidx.compose.animation.core.tween<Color>(
        durationMillis = if (reducedMotion) 0 else com.example.ui.theme.ReedMotionDuration.TAB,
        easing = com.example.ui.theme.EditorialEaseOut
    )
    val bgColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (isSelected) colors.accentDark else Color.Transparent,
        animationSpec = tabSpec,
        label = "leaderboard_tab_bg"
    )
    val borderColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (isSelected) colors.accentDark else unselectedBorderColor,
        animationSpec = tabSpec,
        label = "leaderboard_tab_border"
    )
    val labelColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (isSelected) colors.onAccentDark else colors.textSecondary,
        animationSpec = tabSpec,
        label = "leaderboard_tab_label"
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .reedPressScale(interactionSource = interactionSource, pressedScale = 0.95f)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics { selected = isSelected }
            .padding(horizontal = 14.dp)
    ) {
        ReedText(
            text = label,
            style = ReedTheme.typography.labelMedium.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun WeeklyPulseStrip(
    leftLabel: String,
    rightLabel: String?,
    challengeTitle: String?,
    showProgress: Boolean,
    progressFraction: Float,
    hairlineColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Column(
        modifier = modifier
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawLine(
                    color = hairlineColor,
                    start = Offset(0f, size.height - stroke / 2f),
                    end = Offset(size.width, size.height - stroke / 2f),
                    strokeWidth = stroke
                )
            }
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        if (!challengeTitle.isNullOrBlank()) {
            ReedText(
                text = challengeTitle,
                style = ReedTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .testTag("leaderboard_challenge_title")
            )
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            ReedText(
                text = leftLabel,
                style = ReedTheme.typography.bodySmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!rightLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(10.dp))
                ReedText(
                    text = rightLabel,
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textPrimary,
                    maxLines = 1
                )
            }
        }

        if (showProgress) {
            Spacer(modifier = Modifier.height(8.dp))
            val fillColor = if (isNewYearDecorEnabled()) festiveGoldColor() else colors.progressFill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(colors.textPrimary.copy(alpha = 0.12f))
                    .testTag("leaderboard_weekly_progress_track")
            ) {
                if (progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(fillColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardMaintenanceOverlay(
    message: String,
    borderColor: Color,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(24.dp)
            .testTag("leaderboard_maintenance_overlay")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(BannerShape)
                .background(colors.surface)
                .border(1.dp, borderColor, BannerShape)
                .padding(horizontal = 22.dp, vertical = 26.dp)
        ) {
            ReedIcon(
                imageVector = ReedIcons.Maintenance,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(30.dp)
            )
            ReedText(
                text = stringResource(R.string.leaderboard_maintenance_title),
                style = ReedTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            ReedText(
                text = message,
                style = ReedTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            ReedButton(
                onClick = onBackClick,
                shape = CircleShape,
                containerColor = colors.accentDark,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("leaderboard_maintenance_back_btn")
            ) {
                ReedText(
                    text = stringResource(R.string.leaderboard_maintenance_back),
                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onAccentDark
                )
            }
        }
    }
}

@Composable
private fun LeaderboardRow(
    row: LeaderboardRowUiModel,
    styles: LeaderboardRowStyles,
    youBadgeText: String,
    hairlineColor: Color,
    currentUserTint: Color,
    rankFirstColor: Color,
    youBadgeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = ReedTheme.colors.isDark
    val accentStripeColor = when (row.competitionRank) {
        1 -> rankFirstColor
        2 -> if (isDark) RankOchreAccentDark else RankOchreAccentLight
        3 -> if (isDark) RankSageAccentDark else RankSageAccentLight
        else -> Color.Unspecified
    }
    val hasAccentStripe = accentStripeColor != Color.Unspecified

    val rowInteractionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .reedPressScale(interactionSource = rowInteractionSource, pressedScale = 0.985f)
            .drawBehind {
                if (row.isCurrentUser) {
                    drawRect(color = currentUserTint)
                }
                if (hasAccentStripe) {
                    drawRect(
                        color = accentStripeColor,
                        topLeft = Offset.Zero,
                        size = Size(3.dp.toPx(), size.height)
                    )
                }
                val stroke = 1.dp.toPx()
                drawLine(
                    color = hairlineColor,
                    start = Offset(0f, size.height - stroke / 2f),
                    end = Offset(size.width, size.height - stroke / 2f),
                    strokeWidth = stroke
                )
            }
            .clickable(
                interactionSource = rowInteractionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        ReedText(
            text = row.rankLabel,
            style = if (row.isTopThree) styles.rankTopStyle else styles.rankRegularStyle,
            color = if (hasAccentStripe) accentStripeColor else styles.rankRegularStyle.color,
            maxLines = 1,
            modifier = Modifier.defaultMinSize(minWidth = 44.dp)
        )

        Spacer(modifier = Modifier.width(6.dp))

        LeaderboardAvatarBadge(
            iconIndex = row.entry.avatarIcon,
            colorIndex = row.entry.avatarColor,
            size = 34.dp,
            hasGoldenRing = row.entry.newYear2026Unlocked
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReedText(
                    text = row.entry.displayName,
                    style = if (row.isCurrentUser) styles.nameCurrentStyle else styles.nameRegularStyle,
                    color = if (row.isCurrentUser) styles.nameCurrentStyle.color else styles.nameRegularStyle.color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (row.entry.newYear2026Unlocked) {
                    val gold = festiveGoldColor()
                    val badgeDesc = stringResource(R.string.leaderboard_ny_badge_desc)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, gold.copy(alpha = 0.65f), CircleShape)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                            .semantics { contentDescription = badgeDesc }
                            .testTag("leaderboard_row_pioneer_${row.entry.uid}")
                    ) {
                        ReedText(
                            text = "✦",
                            style = styles.youBadgeStyle,
                            color = festiveGoldTextColor(),
                            maxLines = 1
                        )
                    }
                }
                if (row.isCurrentUser) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(youBadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        ReedText(
                            text = youBadgeText,
                            style = styles.youBadgeStyle,
                            color = styles.youBadgeStyle.color,
                            maxLines = 1
                        )
                    }
                }
            }

            ReedText(
                text = row.metaLine,
                style = styles.metaStyle,
                color = styles.metaStyle.color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        ReedText(
            text = row.scoreLabel,
            style = styles.scoreStyle,
            color = styles.scoreStyle.color,
            maxLines = 1
        )
    }
}

@Composable
private fun EditorialFooterCard(
    statusLine: String,
    borderColor: Color,
    onInviteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Column(
        modifier = modifier
            .clip(BannerShape)
            .background(colors.surface)
            .border(1.dp, borderColor, BannerShape)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
    ) {
        ReedText(
            text = statusLine,
            style = ReedTheme.typography.bodySmall.copy(
                fontFeatureSettings = "tnum"
            ),
            color = colors.textSecondary
        )
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(role = Role.Button, onClick = onInviteClick)
                .testTag("leaderboard_invite_cta")
        ) {
            ReedText(
                text = stringResource(R.string.leaderboard_invite_cta),
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SignedOutLeaderboardBanner(
    isSigningIn: Boolean,
    borderColor: Color,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(BannerShape)
            .background(colors.surface)
            .border(1.dp, borderColor, BannerShape)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        ReedText(
            text = stringResource(R.string.leaderboard_banner_local_title),
            style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        ReedText(
            text = stringResource(R.string.leaderboard_banner_local_body),
            style = ReedTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(CircleShape)
                .background(if (isSigningIn) colors.accentDark.copy(alpha = 0.72f) else colors.accentDark)
                .clickable(enabled = !isSigningIn, role = Role.Button, onClick = onSignInClick)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("leaderboard_banner_signin_btn")
        ) {
            if (isSigningIn) {
                ReedCircularProgressIndicator(
                    color = colors.onAccentDark,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            ReedText(
                text = stringResource(
                    if (isSigningIn) R.string.leaderboard_signing_in else R.string.leaderboard_sign_in_google
                ),
                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onAccentDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EditorialInfoBanner(
    title: String,
    body: String?,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(BannerShape)
            .background(colors.surface)
            .border(1.dp, borderColor, BannerShape)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        ReedText(
            text = title,
            style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary
        )
        if (!body.isNullOrBlank()) {
            ReedText(
                text = body,
                style = ReedTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun NoticeStrip(
    notice: LeaderboardNotice,
    noticeDetail: String?,
    borderColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(BannerShape)
            .background(if (notice.isError) colors.surfaceSoft else colors.surface)
            .border(1.dp, borderColor, BannerShape)
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("leaderboard_notice_strip")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            ReedText(
                text = stringResource(notice.messageRes),
                style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
            if (!noticeDetail.isNullOrBlank()) {
                ReedText(
                    text = noticeDetail,
                    style = ReedTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("leaderboard_notice_detail")
                )
            }
        }
        ReedIconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp)
        ) {
            ReedIcon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.common_close),
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

internal fun computeWeeklyResetCountdown(
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault()
): WeeklyResetCountdown {
    val target = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, LocalDayUtil.STUDY_DAY_OFFSET_HOURS)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY || timeInMillis <= nowMillis) {
            add(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val diffMillis = (target.timeInMillis - nowMillis).coerceAtLeast(0L)
    val totalMinutes = ((diffMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val minutes = totalMinutes % 60
    return WeeklyResetCountdown(days = days, hours = hours, minutes = minutes)
}

internal fun formatWeeklyResetCountdown(
    countdown: WeeklyResetCountdown,
    resources: Resources
): String = when {
    countdown.days > 0 -> resources.getString(
        R.string.leaderboard_reset_days_hours,
        countdown.days,
        countdown.hours
    )
    countdown.hours > 0 -> resources.getString(
        R.string.leaderboard_reset_hours_minutes,
        countdown.hours,
        countdown.minutes
    )
    else -> resources.getString(
        R.string.leaderboard_reset_minutes,
        countdown.minutes.coerceAtLeast(1)
    )
}

internal fun buildLeaderboardRowModels(
    entries: List<LeaderboardEntry>,
    selectedTab: LeaderboardTab,
    currentUid: String?,
    resources: Resources
): List<LeaderboardRowUiModel> {
    if (entries.isEmpty()) return emptyList()
    val indicesByScore = HashMap<Int, MutableList<Int>>(entries.size)
    entries.forEachIndexed { index, entry ->
        val score = entryScore(entry, selectedTab)
        indicesByScore.getOrPut(score) { ArrayList(2) }.add(index)
    }
    return entries.map { entry ->
        val score = entryScore(entry, selectedTab)
        val group = indicesByScore.getValue(score)
        val competitionRank = group.first() + 1
        val tiedWithRank = if (group.size > 1) competitionRank else null
        val isTopThree = competitionRank in 1..3
        val rankLabel = if (isTopThree) "0$competitionRank" else competitionRank.toString()
        LeaderboardRowUiModel(
            entry = entry,
            competitionRank = competitionRank,
            rankLabel = rankLabel,
            isTopThree = isTopThree,
            tiedWithRank = tiedWithRank,
            metaLine = formatRowMetaLine(entry, tiedWithRank, resources),
            score = score,
            scoreLabel = resources.getQuantityString(R.plurals.leaderboard_cookies_unit, score, score),
            isCurrentUser = currentUid != null && entry.uid == currentUid,
            isOutsideTop30 = false
        )
    }
}

private fun buildOutsideTop30RowModel(
    entry: LeaderboardEntry,
    selectedTab: LeaderboardTab,
    resources: Resources
): LeaderboardRowUiModel {
    val score = entryScore(entry, selectedTab)
    return LeaderboardRowUiModel(
        entry = entry,
        competitionRank = null,
        rankLabel = resources.getString(R.string.leaderboard_rank_outside),
        isTopThree = false,
        tiedWithRank = null,
        metaLine = formatRowMetaLine(entry, tiedWithRank = null, resources = resources),
        score = score,
        scoreLabel = resources.getQuantityString(R.plurals.leaderboard_cookies_unit, score, score),
        isCurrentUser = true,
        isOutsideTop30 = true
    )
}

private fun entryScore(entry: LeaderboardEntry, tab: LeaderboardTab): Int = when (tab) {
    LeaderboardTab.THIS_WEEK -> entry.weeklyCookies.coerceAtLeast(0)
    LeaderboardTab.ALL_TIME -> entry.totalCookies.coerceAtLeast(0)
}

private fun formatRowMetaLine(
    entry: LeaderboardEntry,
    tiedWithRank: Int?,
    resources: Resources
): String {
    val base = resources.getString(
        R.string.leaderboard_row_meta,
        entry.bunnyStage.coerceIn(1, 5),
        entry.streakDays.coerceAtLeast(0)
    )
    return when {
        tiedWithRank != null -> "$base · ${resources.getString(R.string.leaderboard_row_tied_with, tiedWithRank)}"
        entry.bio.isNotBlank() -> "$base · ${entry.bio.trim()}"
        else -> base
    }
}

private fun shareLeaderboardInvite(
    context: Context,
    chooserTitle: String,
    shareMessage: String
) {
    runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareMessage)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }
}
