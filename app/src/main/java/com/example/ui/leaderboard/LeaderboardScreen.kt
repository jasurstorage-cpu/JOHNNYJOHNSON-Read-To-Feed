package com.example.ui.leaderboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift

@Composable
fun LeaderboardScreen(
    viewModel: LeaderboardViewModel,
    onBackClick: () -> Unit,
    onMyProfileClick: () -> Unit,
    onUserClick: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    BackHandler(onBack = onBackClick)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.background)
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
            LeaderboardTopBar(
                avatarIcon = uiState.preferences.leaderboardAvatarIcon,
                avatarColor = uiState.preferences.leaderboardAvatarColor,
                isRefreshing = uiState.isRefreshing,
                onBackClick = onBackClick,
                onRefreshClick = viewModel::refresh,
                onMyProfileClick = onMyProfileClick
            )
            ReedDivider(color = ReedTheme.colors.cardBorder)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                if (!uiState.leaderboardEnabled) {
                    EditorialInfoBanner(
                        title = stringResource(R.string.leaderboard_disabled_notice),
                        body = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("leaderboard_disabled_banner")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                } else if (uiState.currentUser == null) {
                    SignedOutLeaderboardBanner(
                        isSigningIn = uiState.isAuthInProgress,
                        onSignInClick = { viewModel.signIn(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("leaderboard_signed_out_banner")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                uiState.notice?.let { notice ->
                    NoticeStrip(
                        notice = notice,
                        noticeDetail = uiState.noticeDetail,
                        onDismiss = viewModel::dismissNotice,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                LeaderboardTabRow(
                    selectedTab = uiState.selectedTab,
                    onSelectTab = viewModel::selectTab,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                val board = uiState.activeBoard
                val entries = board.entries
                val currentUid = uiState.currentUser?.uid

                when {
                    uiState.isLoading && entries.isEmpty() -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            ReedCircularProgressIndicator(
                                color = ReedTheme.colors.accentDark,
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("leaderboard_loading_indicator")
                            )
                        }
                    }

                    entries.isEmpty() -> {
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(top = 12.dp)
                        ) {
                            EditorialInfoBanner(
                                title = stringResource(R.string.leaderboard_empty_title),
                                body = stringResource(R.string.leaderboard_empty_body),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("leaderboard_empty_state")
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("leaderboard_list")
                        ) {
                            itemsIndexed(
                                items = entries,
                                key = { _, entry -> entry.uid },
                                contentType = { _, _ -> "leaderboard_row" }
                            ) { index, entry ->
                                val rank = index + 1
                                val isCurrentUser = currentUid != null && entry.uid == currentUid
                                LeaderboardRow(
                                    rankLabel = "$rank.",
                                    entry = entry,
                                    score = uiState.scoreForEntry(entry),
                                    isCurrentUser = isCurrentUser,
                                    onClick = { onUserClick(entry.uid) },
                                    modifier = Modifier.testTag("leaderboard_row_${entry.uid}")
                                )
                            }

                            val ownEntry = board.ownEntry
                            if (currentUid != null && ownEntry != null && board.ownRank == null) {
                                item(
                                    key = "own_outside_top_30_${ownEntry.uid}",
                                    contentType = "leaderboard_row"
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        ReedText(
                                            text = "⋯",
                                            style = ReedTheme.typography.titleMedium,
                                            color = ReedTheme.colors.textSecondary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        LeaderboardRow(
                                            rankLabel = stringResource(R.string.leaderboard_rank_outside),
                                            entry = ownEntry,
                                            score = uiState.scoreForEntry(ownEntry),
                                            isCurrentUser = true,
                                            onClick = { onUserClick(ownEntry.uid) },
                                            modifier = Modifier.testTag("leaderboard_own_outside_row")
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

@Composable
private fun LeaderboardTopBar(
    avatarIcon: Int,
    avatarColor: Int,
    isRefreshing: Boolean,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onMyProfileClick: () -> Unit
) {
    val myProfileDesc = stringResource(R.string.leaderboard_my_profile_desc)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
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
            style = ReedTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp
            ),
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
                    size = 34.dp
                )
            }
        }
    }
}

@Composable
private fun SignedOutLeaderboardBanner(
    isSigningIn: Boolean,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        shape = RoundedCornerShape(16.dp),
        color = ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReedText(
                text = stringResource(R.string.leaderboard_banner_local_title),
                style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = ReedTheme.colors.textPrimary
            )
            ReedText(
                text = stringResource(R.string.leaderboard_banner_local_body),
                style = ReedTheme.typography.bodySmall,
                color = ReedTheme.colors.textSecondary
            )
            ReedButton(
                onClick = onSignInClick,
                enabled = !isSigningIn,
                shape = CircleShape,
                containerColor = ReedTheme.colors.accentDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("leaderboard_banner_signin_btn")
            ) {
                if (isSigningIn) {
                    ReedCircularProgressIndicator(
                        color = ReedTheme.colors.onAccentDark,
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
                    color = ReedTheme.colors.onAccentDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LeaderboardTabRow(
    selectedTab: LeaderboardTab,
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
            onClick = { onSelectTab(LeaderboardTab.THIS_WEEK) },
            modifier = Modifier
                .weight(1f)
                .testTag("leaderboard_tab_weekly")
        )
        LeaderboardPillTab(
            label = stringResource(R.string.leaderboard_tab_all_time),
            isSelected = selectedTab == LeaderboardTab.ALL_TIME,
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isSelected) ReedTheme.colors.accentDark else ReedTheme.colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) ReedTheme.colors.accentDark else ReedTheme.colors.cardBorder
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics { selected = isSelected }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            ReedText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isSelected) ReedTheme.colors.onAccentDark else ReedTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LeaderboardRow(
    rankLabel: String,
    entry: LeaderboardEntry,
    score: Int,
    isCurrentUser: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrentUser) ReedTheme.colors.surfaceSoft else ReedTheme.colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrentUser) ReedTheme.colors.accentDark else ReedTheme.colors.cardBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedText(
                text = rankLabel,
                style = ReedTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = if (isCurrentUser) ReedTheme.colors.textPrimary else ReedTheme.colors.textSecondary,
                modifier = Modifier.widthIn(min = 32.dp)
            )

            Spacer(modifier = Modifier.width(8.dp))

            LeaderboardAvatarBadge(
                iconIndex = entry.avatarIcon,
                colorIndex = entry.avatarColor,
                size = 34.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                ReedText(
                    text = entry.displayName,
                    style = ReedTheme.typography.bodyLarge.copy(
                        fontWeight = if (isCurrentUser) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = ReedTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isCurrentUser) {
                    ReedSurface(
                        shape = CircleShape,
                        color = ReedTheme.colors.accentDark
                    ) {
                        ReedText(
                            text = stringResource(R.string.leaderboard_you_badge),
                            style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ReedTheme.colors.onAccentDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            ReedText(
                text = stringResource(R.string.leaderboard_cookies_unit, score),
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = ReedTheme.colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EditorialInfoBanner(
    title: String,
    body: String?,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        shape = RoundedCornerShape(16.dp),
        color = ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ReedText(
                text = title,
                style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = ReedTheme.colors.textPrimary
            )
            if (!body.isNullOrBlank()) {
                ReedText(
                    text = body,
                    style = ReedTheme.typography.bodySmall,
                    color = ReedTheme.colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun NoticeStrip(
    notice: LeaderboardNotice,
    noticeDetail: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        shape = RoundedCornerShape(12.dp),
        color = if (notice.isError) ReedTheme.colors.surfaceSoft else ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = modifier.testTag("leaderboard_notice_strip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                ReedText(
                    text = stringResource(notice.messageRes),
                    style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = ReedTheme.colors.textPrimary
                )
                if (!noticeDetail.isNullOrBlank()) {
                    ReedText(
                        text = noticeDetail,
                        style = ReedTheme.typography.labelSmall,
                        color = ReedTheme.colors.textSecondary,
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
                    tint = ReedTheme.colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
