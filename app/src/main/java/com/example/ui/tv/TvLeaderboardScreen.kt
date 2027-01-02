package com.example.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.ui.leaderboard.LeaderboardAvatarBadge
import com.example.ui.leaderboard.LeaderboardTab
import com.example.ui.leaderboard.LeaderboardViewModel
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Two-column 10-foot Android TV Leaderboard screen.
 * Strictly reuses LeaderboardViewModel, Firebase data, and exact existing competition ranking rules.
 */
@Composable
fun TvLeaderboardScreen(
    viewModel: LeaderboardViewModel,
    onBackClick: () -> Unit,
    onMyProfileClick: () -> Unit,
    onProfileClick: (uid: String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tvPalette = rememberTvPalette()
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.refreshIfStale()
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_leaderboard_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_nav_leaderboard),
            onBackClick = onBackClick,
            trailing = {
                TvActionButton(
                    label = stringResource(R.string.tv_refresh),
                    isPrimary = false,
                    height = 42.dp,
                    onClick = viewModel::refresh
                )
                TvActionButton(
                    label = stringResource(R.string.leaderboard_my_profile_desc),
                    isPrimary = true,
                    height = 42.dp,
                    onClick = onMyProfileClick
                )
            }
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Left control sidebar
            Column(
                modifier = Modifier
                    .weight(0.32f)
                    .fillMaxHeight()
                    .background(tvPalette.panelSurface, RoundedCornerShape(metrics.cardRadius))
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(metrics.cardRadius))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TvChip(
                    label = stringResource(R.string.leaderboard_pulse_rank_weekly).substringBefore(" "),
                    selected = state.selectedTab == LeaderboardTab.THIS_WEEK,
                    onClick = { viewModel.selectTab(LeaderboardTab.THIS_WEEK) },
                    modifier = Modifier.fillMaxWidth()
                )
                TvChip(
                    label = stringResource(R.string.leaderboard_pulse_all_time),
                    selected = state.selectedTab == LeaderboardTab.ALL_TIME,
                    onClick = { viewModel.selectTab(LeaderboardTab.ALL_TIME) },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                val ownRank = state.activeBoard.ownRank
                TvStatTile(
                    label = stringResource(R.string.tv_cookies_label),
                    value = if (state.selectedTab == LeaderboardTab.THIS_WEEK) {
                        state.localSummary.weeklyCookies.toString()
                    } else {
                        state.localSummary.totalCookies.toString()
                    },
                    sublabel = ownRank?.let { "#$it" }
                )

                if (state.currentUser == null) {
                    ReedText(
                        text = stringResource(R.string.tv_leaderboard_tv_note),
                        style = ReedTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    TvActionButton(
                        label = stringResource(R.string.leaderboard_banner_local_title),
                        isPrimary = false,
                        enabled = !state.isAuthInProgress,
                        onClick = { viewModel.signIn(context) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                state.notice?.let { notice ->
                    ReedText(
                        text = stringResource(notice.messageRes),
                        style = ReedTheme.typography.bodySmall,
                        color = if (notice.isError) tvPalette.wrong else tvPalette.correct
                    )
                }
            }

            // Right ranked entries
            Box(
                modifier = Modifier
                    .weight(0.68f)
                    .fillMaxHeight()
            ) {
                val entries = state.activeBoard.entries
                when {
                    !state.leaderboardEnabled -> {
                        TvEmptyPanel(
                            title = stringResource(R.string.tv_nav_leaderboard),
                            message = stringResource(R.string.leaderboard_disabled_notice)
                        )
                    }
                    state.isLoading && entries.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ReedCircularProgressIndicator(color = tvPalette.gold, strokeWidth = 3.dp)
                        }
                    }
                    entries.isEmpty() -> {
                        TvEmptyPanel(
                            title = stringResource(R.string.leaderboard_empty_title),
                            message = stringResource(R.string.leaderboard_empty_body)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(entries, key = { _, e -> e.uid }) { idx, entry ->
                                val rank = LeaderboardRepository.competitionRankForIndex(
                                    entries = entries,
                                    targetIndex = idx,
                                    scoreSelector = { state.scoreForEntry(it).coerceAtLeast(0) }
                                )
                                val isSelf = state.currentUser?.uid == entry.uid
                                TvFocusableCard(
                                    onClick = {
                                        if (isSelf) onMyProfileClick() else onProfileClick(entry.uid)
                                    },
                                    selected = isSelf,
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = tvPalette.panelSurface,
                                    selectedContainerColor = tvPalette.focusSurface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        ReedText(
                                            text = rank?.let { "#$it" } ?: "—",
                                            style = ReedTheme.typography.titleMedium.copy(
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (rank != null && rank <= 3) tvPalette.gold else colors.textSecondary
                                        )
                                        LeaderboardAvatarBadge(
                                            iconIndex = entry.avatarIcon,
                                            colorIndex = entry.avatarColor,
                                            size = 44.dp,
                                            hasGoldenRing = entry.newYear2026Unlocked
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            ReedText(
                                                text = entry.displayName,
                                                style = ReedTheme.typography.titleSmall.copy(
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (entry.bio.isNotBlank()) {
                                                ReedText(
                                                    text = entry.bio,
                                                    style = ReedTheme.typography.bodySmall,
                                                    color = colors.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        ReedText(
                                            text = "${state.scoreForEntry(entry)}",
                                            style = ReedTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = tvPalette.gold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated 10-foot Android TV Leaderboard Profile view.
 */
@Composable
fun TvLeaderboardProfileScreen(
    viewModel: LeaderboardViewModel,
    targetUid: String?,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profile = state.resolveProfile(targetUid)
    val tvPalette = rememberTvPalette()
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_leaderboard_profile_screen")
    ) {
        TvTopBar(
            title = profile.entry?.displayName ?: stringResource(R.string.leaderboard_my_profile_desc),
            onBackClick = onBackClick
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(metrics.safeHorizontal),
            contentAlignment = Alignment.Center
        ) {
            val entry = profile.entry
            if (entry == null) {
                TvEmptyPanel(
                    title = stringResource(R.string.leaderboard_empty_title),
                    message = "",
                    actionLabel = stringResource(R.string.common_back),
                    onAction = onBackClick
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .background(tvPalette.panelSurface, RoundedCornerShape(20.dp))
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(20.dp))
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LeaderboardAvatarBadge(
                        iconIndex = entry.avatarIcon,
                        colorIndex = entry.avatarColor,
                        size = 76.dp,
                        hasGoldenRing = entry.newYear2026Unlocked
                    )
                    ReedText(
                        text = entry.displayName,
                        style = ReedTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                    if (entry.bio.isNotBlank()) {
                        ReedText(
                            text = entry.bio,
                            style = ReedTheme.typography.bodyLarge,
                            color = colors.textSecondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        TvStatTile(
                            label = stringResource(R.string.tv_cookies_label),
                            value = entry.totalCookies.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        TvStatTile(
                            label = stringResource(R.string.tv_streak_label),
                            value = "${entry.streakDays}d",
                            modifier = Modifier.weight(1f)
                        )
                        TvStatTile(
                            label = stringResource(R.string.tv_nav_leaderboard),
                            value = profile.rank?.let { "#$it" } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
