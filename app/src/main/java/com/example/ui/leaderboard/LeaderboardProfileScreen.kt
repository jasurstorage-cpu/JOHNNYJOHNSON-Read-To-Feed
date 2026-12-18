package com.example.ui.leaderboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.LeaderboardPreferences
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.ui.theme.FestiveTinyStar
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.festiveGoldTextColor

@Composable
fun LeaderboardProfileScreen(
    viewModel: LeaderboardViewModel,
    targetUid: String? = null,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profileState = remember(uiState, targetUid) {
        uiState.resolveProfile(targetUid)
    }
    val entry = profileState.entry
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var draftName by remember(
        profileState.isOwnProfile,
        uiState.currentUser?.uid,
        uiState.preferences.leaderboardDisplayName
    ) {
        mutableStateOf(
            uiState.preferences.leaderboardDisplayName
                .ifBlank { uiState.currentUser?.displayName.orEmpty() }
                .take(LeaderboardPreferences.MAX_DISPLAY_NAME_LENGTH)
        )
    }
    var draftBio by remember(
        profileState.isOwnProfile,
        uiState.currentUser?.uid,
        uiState.preferences.leaderboardBio
    ) {
        mutableStateOf(
            uiState.preferences.leaderboardBio
                .take(LeaderboardPreferences.MAX_BIO_LENGTH)
        )
    }
    var draftIcon by remember(
        profileState.isOwnProfile,
        uiState.currentUser?.uid,
        uiState.preferences.leaderboardAvatarIcon
    ) {
        mutableIntStateOf(uiState.preferences.leaderboardAvatarIcon)
    }
    var draftColor by remember(
        profileState.isOwnProfile,
        uiState.currentUser?.uid,
        uiState.preferences.leaderboardAvatarColor
    ) {
        mutableIntStateOf(uiState.preferences.leaderboardAvatarColor)
    }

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
            ProfileTopBar(
                isOwnProfile = profileState.isOwnProfile,
                onBackClick = onBackClick
            )
            ReedDivider(color = ReedTheme.colors.cardBorder)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (entry != null) {
                        val previewIcon = if (profileState.isOwnProfile && profileState.isSignedIn) {
                            draftIcon
                        } else {
                            entry.avatarIcon
                        }
                        val previewColor = if (profileState.isOwnProfile && profileState.isSignedIn) {
                            draftColor
                        } else {
                            entry.avatarColor
                        }
                        val previewName = if (profileState.isOwnProfile && profileState.isSignedIn) {
                            LeaderboardPreferences.sanitizeDisplayName(draftName)
                                .ifBlank { entry.displayName }
                        } else {
                            entry.displayName
                        }
                        val previewBio = if (profileState.isOwnProfile && profileState.isSignedIn) {
                            LeaderboardPreferences.sanitizeBio(draftBio)
                        } else {
                            entry.bio
                        }

                        val previewHasGoldenRing = if (profileState.isOwnProfile) {
                            uiState.preferences.newYear2026Unlocked || entry.newYear2026Unlocked
                        } else {
                            entry.newYear2026Unlocked
                        }

                        ProfileHeroHeader(
                            displayName = previewName,
                            bio = previewBio,
                            rank = profileState.rank,
                            avatarIcon = previewIcon,
                            avatarColor = previewColor,
                            hasGoldenRing = previewHasGoldenRing
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        ProfileStatsGrid(entry = entry)

                        if (profileState.isOwnProfile) {
                            uiState.notice?.let { notice ->
                                Spacer(modifier = Modifier.height(14.dp))
                                ProfileNoticeStrip(
                                    notice = notice,
                                    noticeDetail = uiState.noticeDetail,
                                    onDismiss = viewModel::dismissNotice
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            if (!profileState.isSignedIn) {
                                ProfileSignedOutCard(
                                    isSigningIn = uiState.isAuthInProgress,
                                    onSignInClick = { viewModel.signIn(context) }
                                )
                            } else {
                                InlineEditProfileCard(
                                    displayName = draftName,
                                    bio = draftBio,
                                    selectedIcon = draftIcon,
                                    selectedColor = draftColor,
                                    isSaving = uiState.isSavingProfile,
                                    onDisplayNameChange = { raw ->
                                        draftName = raw
                                            .replace('\r', ' ')
                                            .replace('\n', ' ')
                                            .take(LeaderboardPreferences.MAX_DISPLAY_NAME_LENGTH)
                                    },
                                    onBioChange = { raw ->
                                        draftBio = raw
                                            .replace('\r', ' ')
                                            .replace('\n', ' ')
                                            .take(LeaderboardPreferences.MAX_BIO_LENGTH)
                                    },
                                    onSelectIcon = { draftIcon = it },
                                    onSelectColor = { draftColor = it },
                                    onSaveClick = {
                                        focusManager.clearFocus()
                                        viewModel.saveProfile(
                                            displayName = draftName,
                                            bio = draftBio,
                                            avatarIcon = draftIcon,
                                            avatarColor = draftColor
                                        )
                                    }
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                AccountActionsSection(
                                    isBusy = uiState.isAuthInProgress,
                                    onSwitchAccountClick = { viewModel.switchAccount(context) },
                                    onSignOutClick = viewModel::signOut
                                )
                            }
                        }
                    } else {
                        ReedSurface(
                            shape = RoundedCornerShape(16.dp),
                            color = ReedTheme.colors.surface,
                            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ReedText(
                                text = stringResource(R.string.leaderboard_empty_title),
                                style = ReedTheme.typography.bodyMedium,
                                color = ReedTheme.colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ProfileTopBar(
    isOwnProfile: Boolean,
    onBackClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReedIconButton(
            onClick = onBackClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("profile_back_btn")
        ) {
            ReedIcon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = ReedTheme.colors.textPrimary
            )
        }

        ReedText(
            text = stringResource(
                if (isOwnProfile) R.string.leaderboard_own_profile_title else R.string.leaderboard_profile_title
            ),
            style = ReedTheme.typography.headlineSmall.copy(
                fontSize = 22.sp
            ),
            color = ReedTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .testTag("profile_screen_title")
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp)
        ) {
            FestiveTinyStar(
                color = ReedTheme.colors.textPrimary,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun ProfileHeroHeader(
    displayName: String,
    bio: String,
    rank: Int?,
    avatarIcon: Int,
    avatarColor: Int,
    hasGoldenRing: Boolean = false
) {
    val rankText = if (rank != null && rank in 1..30) {
        stringResource(R.string.leaderboard_rank_badge, rank)
    } else {
        stringResource(R.string.leaderboard_rank_outside)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        LeaderboardAvatarBadge(
            iconIndex = avatarIcon,
            colorIndex = avatarColor,
            size = 92.dp,
            hasGoldenRing = hasGoldenRing,
            contentDescription = displayName,
            modifier = Modifier.testTag("profile_avatar_badge")
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Line 1: displayName + rank badge (#1..#30 or 30+)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            ReedText(
                text = displayName,
                style = ReedTheme.typography.headlineSmall,
                color = ReedTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .testTag("profile_display_name")
            )
            if (hasGoldenRing) {
                Spacer(modifier = Modifier.width(6.dp))
                val gold = festiveGoldColor()
                val badgeDesc = stringResource(R.string.leaderboard_ny_badge_desc)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, gold.copy(alpha = 0.65f), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                        .semantics { contentDescription = badgeDesc }
                        .testTag("profile_pioneer_badge")
                ) {
                    ReedText(
                        text = "✦",
                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = festiveGoldTextColor(),
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            ReedSurface(
                shape = CircleShape,
                color = ReedTheme.colors.surfaceSoft,
                border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                modifier = Modifier.testTag("profile_rank_badge")
            ) {
                ReedText(
                    text = rankText,
                    style = ReedTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Line 2: bio description (up to 80 chars)
        if (bio.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            ReedText(
                text = bio,
                style = ReedTheme.typography.bodyMedium,
                color = ReedTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_bio_text")
            )
        }
    }
}

@Composable
private fun ProfileStatsGrid(entry: LeaderboardEntry) {
    val streakFormatted = pluralStringResource(
        R.plurals.home_streak_days,
        entry.streakDays,
        entry.streakDays
    )
    val stageFormatted = stringResource(
        R.string.leaderboard_stage_value,
        entry.bunnyStage.coerceIn(1, 5)
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ProfileStatCard(
                label = stringResource(R.string.leaderboard_stat_this_week),
                value = entry.weeklyCookies.toString(),
                testTag = "profile_stat_weekly",
                modifier = Modifier.weight(1f)
            )
            ProfileStatCard(
                label = stringResource(R.string.leaderboard_stat_total_cookies),
                value = entry.totalCookies.toString(),
                testTag = "profile_stat_total",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ProfileStatCard(
                label = stringResource(R.string.leaderboard_stat_streak),
                value = streakFormatted,
                testTag = "profile_stat_streak",
                modifier = Modifier.weight(1f)
            )
            ProfileStatCard(
                label = stringResource(R.string.leaderboard_stat_bunny_stage),
                value = stageFormatted,
                testTag = "profile_stat_stage",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ProfileStatCard(
    label: String,
    value: String,
    testTag: String,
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
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            ReedText(
                text = label,
                style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = ReedTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            ReedText(
                text = value,
                style = ReedTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = ReedTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

@Composable
private fun ProfileSignedOutCard(
    isSigningIn: Boolean,
    onSignInClick: () -> Unit
) {
    ReedSurface(
        shape = RoundedCornerShape(16.dp),
        color = ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_signed_out_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ReedText(
                text = stringResource(R.string.leaderboard_signed_out_card_title),
                style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = ReedTheme.colors.textPrimary
            )
            ReedText(
                text = stringResource(R.string.leaderboard_signed_out_card_body),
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
                    .testTag("profile_signin_btn")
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
                    color = ReedTheme.colors.onAccentDark
                )
            }
        }
    }
}

@Composable
private fun InlineEditProfileCard(
    displayName: String,
    bio: String,
    selectedIcon: Int,
    selectedColor: Int,
    isSaving: Boolean,
    onDisplayNameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onSelectIcon: (Int) -> Unit,
    onSelectColor: (Int) -> Unit,
    onSaveClick: () -> Unit
) {
    val focusManager = LocalFocusManager.current

    ReedSurface(
        shape = RoundedCornerShape(16.dp),
        color = ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_edit_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ReedText(
                text = stringResource(R.string.leaderboard_edit_profile_title),
                style = ReedTheme.typography.labelMedium.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReedTheme.colors.textSecondary
            )

            // Display Name (max 32)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ReedText(
                        text = stringResource(R.string.leaderboard_display_name_label),
                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ReedTheme.colors.textPrimary
                    )
                    ReedText(
                        text = stringResource(
                            R.string.leaderboard_char_counter,
                            displayName.length,
                            LeaderboardPreferences.MAX_DISPLAY_NAME_LENGTH
                        ),
                        style = ReedTheme.typography.labelSmall,
                        color = ReedTheme.colors.textSecondary
                    )
                }
                ReedTextField(
                    value = displayName,
                    onValueChange = onDisplayNameChange,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    containerColor = ReedTheme.colors.background,
                    unfocusedBorderColor = ReedTheme.colors.cardBorder,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    placeholder = {
                        ReedText(
                            text = stringResource(R.string.leaderboard_display_name_placeholder),
                            style = ReedTheme.typography.bodyLarge,
                            color = ReedTheme.colors.textSecondary
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )
            }

            // Bio (max 80, single-line)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ReedText(
                        text = stringResource(R.string.leaderboard_bio_label),
                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ReedTheme.colors.textPrimary
                    )
                    ReedText(
                        text = stringResource(
                            R.string.leaderboard_char_counter,
                            bio.length,
                            LeaderboardPreferences.MAX_BIO_LENGTH
                        ),
                        style = ReedTheme.typography.labelSmall,
                        color = ReedTheme.colors.textSecondary
                    )
                }
                ReedTextField(
                    value = bio,
                    onValueChange = onBioChange,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    containerColor = ReedTheme.colors.background,
                    unfocusedBorderColor = ReedTheme.colors.cardBorder,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    placeholder = {
                        ReedText(
                            text = stringResource(R.string.leaderboard_bio_placeholder),
                            style = ReedTheme.typography.bodyLarge,
                            color = ReedTheme.colors.textSecondary
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_bio_input")
                )
            }

            // 3x2 Icon Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReedText(
                    text = stringResource(R.string.leaderboard_pick_icon),
                    style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ReedTheme.colors.textPrimary
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (rowIndex in 0..1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (colIndex in 0..2) {
                                val iconSpec = LeaderboardAvatarIcons[rowIndex * 3 + colIndex]
                                val isSelected = selectedIcon == iconSpec.index
                                val emblemDesc = stringResource(iconSpec.descriptionRes)
                                ReedSurface(
                                    onClick = { onSelectIcon(iconSpec.index) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        ReedTheme.colors.surfaceSoft
                                    } else {
                                        ReedTheme.colors.background
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            ReedTheme.colors.accentDark
                                        } else {
                                            ReedTheme.colors.cardBorder
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 56.dp)
                                        .semantics {
                                            contentDescription = emblemDesc
                                            selected = isSelected
                                        }
                                        .testTag("profile_icon_option_${iconSpec.index}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                    ) {
                                        LeaderboardAvatarBadge(
                                            iconIndex = iconSpec.index,
                                            colorIndex = selectedColor,
                                            size = 40.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6 Circular Color Swatches
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReedText(
                    text = stringResource(R.string.leaderboard_pick_color),
                    style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ReedTheme.colors.textPrimary
                )
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LeaderboardAvatarColors.forEach { colorSpec ->
                        val isSelected = selectedColor == colorSpec.index
                        val colorName = stringResource(colorSpec.nameRes)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.RadioButton) {
                                    onSelectColor(colorSpec.index)
                                }
                                .semantics {
                                    contentDescription = colorName
                                    selected = isSelected
                                }
                                .testTag("profile_color_option_${colorSpec.index}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .then(
                                        if (isSelected) {
                                            Modifier
                                                .border(2.dp, ReedTheme.colors.accentDark, CircleShape)
                                                .padding(3.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .background(colorSpec.color, CircleShape)
                            ) {
                                if (isSelected) {
                                    ReedIcon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = LeaderboardEmblemInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ReedButton(
                onClick = onSaveClick,
                enabled = !isSaving,
                shape = CircleShape,
                containerColor = ReedTheme.colors.accentDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("profile_save_btn")
            ) {
                if (isSaving) {
                    ReedCircularProgressIndicator(
                        color = ReedTheme.colors.onAccentDark,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                ReedText(
                    text = stringResource(
                        if (isSaving) R.string.leaderboard_saving_profile else R.string.leaderboard_save_profile
                    ),
                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = ReedTheme.colors.onAccentDark
                )
            }
        }
    }
}

@Composable
private fun AccountActionsSection(
    isBusy: Boolean,
    onSwitchAccountClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        ReedButton(
            onClick = onSwitchAccountClick,
            enabled = !isBusy,
            shape = CircleShape,
            containerColor = ReedTheme.colors.surface,
            border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("profile_switch_account_btn")
        ) {
            ReedText(
                text = stringResource(R.string.leaderboard_switch_account),
                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = ReedTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        ReedButton(
            onClick = onSignOutClick,
            enabled = !isBusy,
            shape = CircleShape,
            containerColor = ReedTheme.colors.surface,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("profile_sign_out_btn")
        ) {
            ReedText(
                text = stringResource(R.string.leaderboard_sign_out),
                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = ReedTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProfileNoticeStrip(
    notice: LeaderboardNotice,
    noticeDetail: String?,
    onDismiss: () -> Unit
) {
    ReedSurface(
        shape = RoundedCornerShape(12.dp),
        color = if (notice.isError) ReedTheme.colors.surfaceSoft else ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_notice_strip")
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
                        modifier = Modifier.testTag("profile_notice_detail")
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
