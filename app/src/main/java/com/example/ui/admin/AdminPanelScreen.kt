package com.example.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.firebase.AdminDashboardSummary
import com.example.data.remote.firebase.AdminReaderRecord
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.ui.leaderboard.LeaderboardAvatarBadge
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedSwitch
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift

private val AdminCardShape = RoundedCornerShape(14.dp)
private val AdminInputShape = RoundedCornerShape(10.dp)
private val AdminAlertShape = RoundedCornerShape(16.dp)

@Composable
@ReadOnlyComposable
private fun adminDangerColor(): Color {
    return if (ReedTheme.colors.isDark) Color(0xFFF27A6E) else Color(0xFFA62C22)
}

@Composable
@ReadOnlyComposable
private fun adminOnDangerColor(): Color {
    return if (ReedTheme.colors.isDark) ReedTheme.colors.onAccentDark else Color.White
}

@Composable
fun AdminPanelScreen(
    viewModel: AdminViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = ReedTheme.colors
    val hairline = colors.textPrimary.copy(alpha = 0.14f)

    BackHandler {
        if (uiState.selectedReader != null) {
            viewModel.dismissReaderModeration()
        } else {
            onBackClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        WarmCharcoalBottomSnowdrift(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(96.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FestiveTopGarland()
            AdminTopBar(
                isLoading = uiState.isLoading,
                onBackClick = onBackClick,
                onRefreshClick = viewModel::refreshDashboard
            )
            ReedDivider(color = hairline)

            uiState.feedbackMessageRes?.let { msgRes ->
                AdminFeedbackStrip(
                    message = stringResource(msgRes),
                    detail = uiState.feedbackDetail,
                    isError = uiState.feedbackIsError,
                    borderColor = hairline,
                    onDismiss = viewModel::dismissFeedback,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 600.dp)
                    .testTag("admin_panel_list")
            ) {
                item(key = "admin_summary", contentType = "admin_summary") {
                    AdminSummaryCard(
                        summary = uiState.summary,
                        borderColor = hairline
                    )
                }

                item(key = "admin_announcement", contentType = "admin_section_card") {
                    AdminEditorialCard(
                        title = stringResource(R.string.admin_announcement_section),
                        borderColor = hairline,
                        modifier = Modifier.testTag("admin_announcement_card")
                    ) {
                        AdminToggleRow(
                            label = stringResource(R.string.admin_enabled_toggle),
                            checked = uiState.announcementEnabled,
                            onCheckedChange = viewModel::onAnnouncementEnabledChange,
                            switchTag = "admin_announcement_toggle"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_message_en_label),
                            value = uiState.announcementEn,
                            onValueChange = viewModel::onAnnouncementEnChange,
                            placeholder = stringResource(R.string.admin_message_en_placeholder),
                            inputTag = "admin_announcement_en_input"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_message_ru_label),
                            value = uiState.announcementRu,
                            onValueChange = viewModel::onAnnouncementRuChange,
                            placeholder = stringResource(R.string.admin_message_ru_placeholder),
                            inputTag = "admin_announcement_ru_input"
                        )
                        AdminActionButton(
                            label = stringResource(R.string.admin_publish_announcement),
                            isBusy = uiState.isSavingAnnouncement,
                            onClick = viewModel::publishAnnouncement,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_announcement_publish_btn")
                        )
                    }
                }

                item(key = "admin_maintenance", contentType = "admin_section_card") {
                    AdminEditorialCard(
                        title = stringResource(R.string.admin_maintenance_section),
                        borderColor = hairline,
                        modifier = Modifier.testTag("admin_maintenance_card")
                    ) {
                        AdminToggleRow(
                            label = stringResource(R.string.admin_enabled_toggle),
                            checked = uiState.maintenanceEnabled,
                            onCheckedChange = viewModel::onMaintenanceEnabledChange,
                            switchTag = "admin_maintenance_toggle"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_message_en_label),
                            value = uiState.maintenanceEn,
                            onValueChange = viewModel::onMaintenanceEnChange,
                            placeholder = stringResource(R.string.admin_maintenance_en_placeholder),
                            inputTag = "admin_maintenance_en_input"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_message_ru_label),
                            value = uiState.maintenanceRu,
                            onValueChange = viewModel::onMaintenanceRuChange,
                            placeholder = stringResource(R.string.admin_maintenance_ru_placeholder),
                            inputTag = "admin_maintenance_ru_input"
                        )
                        AdminActionButton(
                            label = stringResource(R.string.admin_save_maintenance),
                            isBusy = uiState.isSavingMaintenance,
                            onClick = viewModel::saveMaintenance,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_maintenance_save_btn")
                        )
                    }
                }

                item(key = "admin_update", contentType = "admin_section_card") {
                    AdminEditorialCard(
                        title = stringResource(R.string.admin_update_section),
                        borderColor = hairline,
                        modifier = Modifier.testTag("admin_update_card")
                    ) {
                        AdminToggleRow(
                            label = stringResource(R.string.admin_enabled_toggle),
                            checked = uiState.updateEnabled,
                            onCheckedChange = viewModel::onUpdateEnabledChange,
                            switchTag = "admin_update_toggle"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_update_min_version_label, BuildConfig.VERSION_CODE),
                            value = uiState.updateMinVersionCodeText,
                            onValueChange = viewModel::onUpdateMinVersionCodeChange,
                            placeholder = BuildConfig.VERSION_CODE.toString(),
                            singleLine = true,
                            keyboardType = KeyboardType.Number,
                            errorText = if (uiState.updateVersionError) {
                                stringResource(R.string.admin_feedback_invalid_number)
                            } else {
                                null
                            },
                            errorTag = "admin_update_version_error",
                            inputTag = "admin_update_version_input"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_update_url_label),
                            value = uiState.updateDownloadUrl,
                            onValueChange = viewModel::onUpdateDownloadUrlChange,
                            placeholder = stringResource(R.string.admin_update_url_placeholder),
                            singleLine = true,
                            keyboardType = KeyboardType.Uri,
                            errorText = if (uiState.updateUrlError) {
                                stringResource(R.string.admin_feedback_invalid_url)
                            } else {
                                null
                            },
                            errorTag = "admin_update_url_error",
                            inputTag = "admin_update_url_input"
                        )
                        AdminActionButton(
                            label = stringResource(R.string.admin_save_update),
                            isBusy = uiState.isSavingUpdate,
                            onClick = viewModel::saveUpdatePrompt,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_update_save_btn")
                        )
                    }
                }

                item(key = "admin_challenge", contentType = "admin_section_card") {
                    AdminEditorialCard(
                        title = stringResource(R.string.admin_challenge_section),
                        borderColor = hairline,
                        modifier = Modifier.testTag("admin_challenge_card")
                    ) {
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_challenge_target_label),
                            value = uiState.challengeTargetCookiesText,
                            onValueChange = viewModel::onChallengeTargetCookiesChange,
                            placeholder = "150",
                            singleLine = true,
                            keyboardType = KeyboardType.Number,
                            errorText = if (uiState.challengeTargetError) {
                                stringResource(R.string.admin_feedback_invalid_number)
                            } else {
                                null
                            },
                            errorTag = "admin_challenge_target_error",
                            inputTag = "admin_challenge_target_input"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_challenge_title_en_label),
                            value = uiState.challengeTitleEn,
                            onValueChange = viewModel::onChallengeTitleEnChange,
                            placeholder = stringResource(R.string.admin_challenge_title_en_placeholder),
                            singleLine = true,
                            inputTag = "admin_challenge_title_en_input"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_challenge_title_ru_label),
                            value = uiState.challengeTitleRu,
                            onValueChange = viewModel::onChallengeTitleRuChange,
                            placeholder = stringResource(R.string.admin_challenge_title_ru_placeholder),
                            singleLine = true,
                            inputTag = "admin_challenge_title_ru_input"
                        )
                        AdminActionButton(
                            label = stringResource(R.string.admin_save_challenge),
                            isBusy = uiState.isSavingChallenge,
                            onClick = viewModel::saveWeeklyChallenge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_challenge_save_btn")
                        )
                    }
                }

                item(key = "admin_ny_event", contentType = "admin_section_card") {
                    AdminEditorialCard(
                        title = stringResource(R.string.admin_ny_event_section),
                        borderColor = hairline,
                        modifier = Modifier.testTag("admin_ny_event_card")
                    ) {
                        AdminToggleRow(
                            label = stringResource(R.string.admin_enabled_toggle),
                            checked = uiState.nyEventEnabled,
                            onCheckedChange = viewModel::onNewYearEventEnabledChange,
                            switchTag = "admin_ny_event_toggle"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_ny_event_end_date_label),
                            value = uiState.nyEventEndDateIso,
                            onValueChange = viewModel::onNewYearEventEndDateChange,
                            placeholder = stringResource(R.string.admin_ny_event_end_date_placeholder),
                            singleLine = true,
                            errorText = if (uiState.nyEventDateError) {
                                stringResource(R.string.admin_feedback_invalid_date)
                            } else {
                                null
                            },
                            errorTag = "admin_ny_event_date_error",
                            inputTag = "admin_ny_event_end_date_input"
                        )
                        AdminLabeledInput(
                            label = stringResource(R.string.admin_ny_event_target_label),
                            value = uiState.nyEventTargetCookiesText,
                            onValueChange = viewModel::onNewYearEventTargetCookiesChange,
                            placeholder = "250",
                            singleLine = true,
                            keyboardType = KeyboardType.Number,
                            errorText = if (uiState.nyEventTargetError) {
                                stringResource(R.string.admin_feedback_invalid_number)
                            } else {
                                null
                            },
                            errorTag = "admin_ny_event_target_error",
                            inputTag = "admin_ny_event_target_input"
                        )
                        AdminActionButton(
                            label = stringResource(R.string.admin_ny_event_save),
                            isBusy = uiState.isSavingNewYearEvent,
                            onClick = viewModel::saveNewYearEvent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_ny_event_save_btn")
                        )
                    }
                }

                item(key = "admin_moderation_header", contentType = "admin_moderation_header") {
                    AdminEditorialCard(
                        title = stringResource(R.string.admin_moderation_section),
                        borderColor = hairline,
                        modifier = Modifier.testTag("admin_moderation_card")
                    ) {
                        ReedTextField(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::onSearchQueryChange,
                            singleLine = true,
                            shape = AdminInputShape,
                            textStyle = ReedTheme.typography.bodyMedium,
                            placeholder = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ReedIcon(
                                        imageVector = ReedIcons.Search,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    ReedText(
                                        text = stringResource(R.string.admin_search_placeholder),
                                        style = ReedTheme.typography.bodyMedium,
                                        color = colors.textSecondary
                                    )
                                }
                            },
                            trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                                {
                                    ReedIconButton(
                                        onClick = { viewModel.onSearchQueryChange("") },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        ReedIcon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.admin_search_clear),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_search_input")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (uiState.showBannedOnly) {
                                            Modifier.background(colors.accentDark)
                                        } else {
                                            Modifier.border(1.dp, hairline, CircleShape)
                                        }
                                    )
                                    .clickable(
                                        role = Role.Button,
                                        onClick = viewModel::onToggleShowBannedOnly
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("admin_banned_filter_pill")
                            ) {
                                ReedText(
                                    text = stringResource(R.string.admin_filter_banned_only),
                                    style = ReedTheme.typography.labelMedium.copy(
                                        fontWeight = if (uiState.showBannedOnly) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (uiState.showBannedOnly) colors.onAccentDark else colors.textSecondary
                                )
                            }

                            ReedText(
                                text = "${uiState.filteredReaders.size}/${uiState.allReaders.size}",
                                style = ReedTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                if (uiState.filteredReaders.isEmpty()) {
                    item(key = "admin_readers_empty", contentType = "admin_empty_state") {
                        ReedSurface(
                            shape = AdminCardShape,
                            color = colors.surface,
                            border = BorderStroke(1.dp, hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_readers_empty")
                        ) {
                            ReedText(
                                text = stringResource(R.string.admin_readers_empty),
                                style = ReedTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = uiState.filteredReaders,
                        key = { it.uid },
                        contentType = { "admin_reader_row" }
                    ) { reader ->
                        AdminReaderRow(
                            record = reader,
                            borderColor = hairline,
                            onClick = { viewModel.openReaderModeration(reader) }
                        )
                    }
                }
            }
        }

        uiState.selectedReader?.let { selected ->
            ReaderModerationModal(
                record = selected,
                isModerating = uiState.isModeratingReader,
                borderColor = colors.textPrimary.copy(alpha = 0.25f),
                onDismiss = viewModel::dismissReaderModeration,
                onSaveStats = { weeklyRaw, totalRaw, streakRaw ->
                    viewModel.updateReaderStatsFromInputs(selected.uid, weeklyRaw, totalRaw, streakRaw)
                },
                onClearBio = { viewModel.clearReaderBio(selected.uid) },
                onResetName = { viewModel.resetReaderDisplayName(selected.uid) },
                onBanUser = { reason -> viewModel.banReader(selected.uid, reason) },
                onUnbanUser = { viewModel.unbanReader(selected.uid) },
                onDeleteEntry = { viewModel.deleteReaderFromLeaderboard(selected.uid) }
            )
        }
    }
}

@Composable
private fun AdminTopBar(
    isLoading: Boolean,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    val colors = ReedTheme.colors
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
                .testTag("admin_back_btn")
        ) {
            ReedIcon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = colors.textPrimary
            )
        }

        ReedText(
            text = stringResource(R.string.admin_panel_title),
            style = ReedTheme.typography.headlineSmall.copy(fontSize = 21.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp)
                .testTag("admin_panel_title")
        )

        ReedIconButton(
            onClick = onRefreshClick,
            enabled = !isLoading,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(48.dp)
                .testTag("admin_refresh_btn")
        ) {
            if (isLoading) {
                ReedCircularProgressIndicator(
                    color = colors.textPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                ReedIcon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.admin_refresh_desc),
                    tint = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun AdminFeedbackStrip(
    message: String,
    detail: String?,
    isError: Boolean,
    borderColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    val dangerColor = adminDangerColor()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(AdminCardShape)
            .background(if (isError) colors.surfaceSoft else colors.surface)
            .border(1.dp, if (isError) dangerColor.copy(alpha = 0.55f) else borderColor, AdminCardShape)
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("admin_feedback_banner")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            ReedText(
                text = message,
                style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isError) dangerColor else colors.textPrimary
            )
            if (!detail.isNullOrBlank()) {
                ReedText(
                    text = detail,
                    style = ReedTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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

@Composable
private fun AdminSummaryCard(
    summary: AdminDashboardSummary,
    borderColor: Color
) {
    AdminEditorialCard(
        title = stringResource(R.string.admin_summary_title),
        borderColor = borderColor,
        modifier = Modifier.testTag("admin_summary_card")
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AdminSummaryMetric(
                label = stringResource(R.string.admin_summary_total_users),
                value = summary.totalUsers.toString(),
                borderColor = borderColor,
                modifier = Modifier.weight(1f)
            )
            AdminSummaryMetric(
                label = stringResource(R.string.admin_summary_active_week),
                value = summary.activeThisWeek.toString(),
                borderColor = borderColor,
                modifier = Modifier.weight(1f)
            )
            AdminSummaryMetric(
                label = stringResource(R.string.admin_summary_weekly_cookies),
                value = summary.totalWeeklyCookies.toString(),
                borderColor = borderColor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AdminSummaryMetric(
    label: String,
    value: String,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(AdminInputShape)
            .background(colors.background)
            .border(1.dp, borderColor, AdminInputShape)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        ReedText(
            text = value,
            style = ReedTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = colors.textPrimary,
            maxLines = 1
        )
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AdminEditorialCard(
    title: String,
    borderColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = ReedTheme.colors
    ReedSurface(
        shape = AdminCardShape,
        color = colors.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            ReedText(
                text = title,
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = colors.textSecondary
            )
            content()
        }
    }
}

@Composable
private fun AdminToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        ReedText(
            text = label,
            style = ReedTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = ReedTheme.colors.textPrimary
        )
        ReedSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@Composable
private fun AdminLabeledInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    inputTag: String,
    singleLine: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    errorText: String? = null,
    errorTag: String? = null
) {
    val colors = ReedTheme.colors
    val dangerColor = adminDangerColor()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        ReedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 2,
            maxLines = if (singleLine) 1 else 4,
            shape = AdminInputShape,
            textStyle = ReedTheme.typography.bodyMedium,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            placeholder = {
                ReedText(
                    text = placeholder,
                    style = ReedTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!errorText.isNullOrBlank()) {
                        Modifier.border(1.dp, dangerColor, AdminInputShape)
                    } else {
                        Modifier
                    }
                )
                .testTag(inputTag)
        )
        if (!errorText.isNullOrBlank()) {
            ReedText(
                text = errorText,
                style = ReedTheme.typography.labelMedium,
                color = dangerColor,
                modifier = if (errorTag != null) Modifier.testTag(errorTag) else Modifier
            )
        }
    }
}

@Composable
private fun AdminActionButton(
    label: String,
    isBusy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    ReedButton(
        onClick = onClick,
        enabled = !isBusy,
        shape = CircleShape,
        containerColor = colors.accentDark,
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        if (isBusy) {
            ReedCircularProgressIndicator(
                color = colors.onAccentDark,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        ReedText(
            text = label,
            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onAccentDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AdminReaderRow(
    record: AdminReaderRecord,
    borderColor: Color,
    onClick: () -> Unit
) {
    val colors = ReedTheme.colors
    val dangerColor = adminDangerColor()
    val onDangerColor = adminOnDangerColor()
    ReedSurface(
        onClick = onClick,
        shape = AdminCardShape,
        color = colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (record.isBanned) dangerColor.copy(alpha = 0.55f) else borderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .testTag("admin_reader_row_${record.uid}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            LeaderboardAvatarBadge(
                iconIndex = record.entry.avatarIcon,
                colorIndex = record.entry.avatarColor,
                size = 38.dp,
                hasGoldenRing = record.entry.newYear2026Unlocked
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReedText(
                        text = record.entry.displayName,
                        style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (record.isBanned) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(dangerColor)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                .testTag("admin_reader_banned_badge_${record.uid}")
                        ) {
                            ReedText(
                                text = stringResource(R.string.admin_reader_banned_badge),
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = onDangerColor,
                                maxLines = 1
                            )
                        }
                    }
                }
                ReedText(
                    text = record.uid,
                    style = ReedTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ReedText(
                    text = stringResource(
                        R.string.admin_reader_row_stats,
                        record.entry.weeklyCookies,
                        record.entry.totalCookies,
                        record.entry.streakDays
                    ),
                    style = ReedTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ReaderModerationModal(
    record: AdminReaderRecord,
    isModerating: Boolean,
    borderColor: Color,
    onDismiss: () -> Unit,
    onSaveStats: (weeklyRaw: String, totalRaw: String, streakRaw: String) -> Boolean,
    onClearBio: () -> Unit,
    onResetName: () -> Unit,
    onBanUser: (reason: String) -> Unit,
    onUnbanUser: () -> Unit,
    onDeleteEntry: () -> Unit
) {
    val colors = ReedTheme.colors
    val hairline = colors.textPrimary.copy(alpha = 0.14f)
    val dangerColor = adminDangerColor()
    val onDangerColor = adminOnDangerColor()
    val canClearBio = !isModerating && record.entry.bio.isNotBlank()
    val canResetName = !isModerating && record.entry.displayName != LeaderboardEntry.DEFAULT_DISPLAY_NAME

    var weeklyText by remember(record.uid, record.entry.weeklyCookies) {
        mutableStateOf(record.entry.weeklyCookies.toString())
    }
    var totalText by remember(record.uid, record.entry.totalCookies) {
        mutableStateOf(record.entry.totalCookies.toString())
    }
    var streakText by remember(record.uid, record.entry.streakDays) {
        mutableStateOf(record.entry.streakDays.toString())
    }
    var statsValidationError by remember(record.uid) { mutableStateOf(false) }
    var banReasonText by remember(record.uid) {
        mutableStateOf(record.banRecord?.reason.orEmpty())
    }
    var confirmingDelete by remember(record.uid) { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.60f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(20.dp)
            .imePadding()
    ) {
        ReedSurface(
            shape = AdminAlertShape,
            color = colors.sheetBackground,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("admin_moderation_modal")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ReedText(
                        text = stringResource(R.string.admin_modal_title),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = colors.textSecondary
                    )
                    ReedIconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_modal_close_btn")
                    ) {
                        ReedIcon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LeaderboardAvatarBadge(
                        iconIndex = record.entry.avatarIcon,
                        colorIndex = record.entry.avatarColor,
                        size = 44.dp,
                        hasGoldenRing = record.entry.newYear2026Unlocked
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        ReedText(
                            text = record.entry.displayName,
                            style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ReedText(
                            text = record.uid,
                            style = ReedTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (record.entry.bio.isNotBlank()) {
                    ReedText(
                        text = record.entry.bio,
                        style = ReedTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AdminInputShape)
                            .background(colors.surface)
                            .border(1.dp, hairline, AdminInputShape)
                            .padding(10.dp)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AdminNumberStatField(
                        label = stringResource(R.string.admin_modal_weekly_label),
                        value = weeklyText,
                        onValueChange = {
                            weeklyText = it.filter { ch -> ch.isDigit() }.take(6)
                            statsValidationError = false
                        },
                        tag = "admin_modal_weekly_input",
                        modifier = Modifier.weight(1f)
                    )
                    AdminNumberStatField(
                        label = stringResource(R.string.admin_modal_total_label),
                        value = totalText,
                        onValueChange = {
                            totalText = it.filter { ch -> ch.isDigit() }.take(7)
                            statsValidationError = false
                        },
                        tag = "admin_modal_total_input",
                        modifier = Modifier.weight(1f)
                    )
                    AdminNumberStatField(
                        label = stringResource(R.string.admin_modal_streak_label),
                        value = streakText,
                        onValueChange = {
                            streakText = it.filter { ch -> ch.isDigit() }.take(4)
                            statsValidationError = false
                        },
                        tag = "admin_modal_streak_input",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (statsValidationError) {
                    ReedText(
                        text = stringResource(R.string.admin_feedback_invalid_number),
                        style = ReedTheme.typography.labelMedium,
                        color = dangerColor,
                        modifier = Modifier.testTag("admin_modal_stats_error")
                    )
                }

                AdminActionButton(
                    label = stringResource(R.string.admin_modal_save_stats),
                    isBusy = isModerating,
                    onClick = {
                        val valid = onSaveStats(weeklyText, totalText, streakText)
                        statsValidationError = !valid
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_modal_save_stats_btn")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ReedButton(
                        onClick = onClearBio,
                        enabled = canClearBio,
                        shape = CircleShape,
                        containerColor = colors.surface,
                        border = BorderStroke(1.dp, if (canClearBio) hairline else hairline.copy(alpha = 0.08f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_modal_clear_bio_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.admin_modal_clear_bio),
                            style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (canClearBio) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    ReedButton(
                        onClick = onResetName,
                        enabled = canResetName,
                        shape = CircleShape,
                        containerColor = colors.surface,
                        border = BorderStroke(1.dp, if (canResetName) hairline else hairline.copy(alpha = 0.08f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_modal_reset_name_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.admin_modal_reset_name),
                            style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (canResetName) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                ReedDivider(color = hairline)

                if (record.isBanned) {
                    if (!record.banRecord?.reason.isNullOrBlank()) {
                        ReedText(
                            text = record.banRecord?.reason.orEmpty(),
                            style = ReedTheme.typography.bodySmall,
                            color = dangerColor
                        )
                    }
                    ReedButton(
                        onClick = onUnbanUser,
                        enabled = !isModerating,
                        shape = CircleShape,
                        containerColor = colors.surface,
                        border = BorderStroke(1.dp, colors.accentDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_modal_unban_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.admin_modal_unban_user),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    AdminLabeledInput(
                        label = stringResource(R.string.admin_modal_ban_reason_label),
                        value = banReasonText,
                        onValueChange = { banReasonText = it },
                        placeholder = stringResource(R.string.admin_modal_ban_reason_placeholder),
                        singleLine = true,
                        inputTag = "admin_modal_ban_reason_input"
                    )
                    ReedButton(
                        onClick = { onBanUser(banReasonText) },
                        enabled = !isModerating,
                        shape = CircleShape,
                        containerColor = dangerColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_modal_ban_btn")
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.Block,
                            contentDescription = null,
                            tint = onDangerColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        ReedText(
                            text = stringResource(R.string.admin_modal_ban_user),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = onDangerColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!confirmingDelete) {
                    ReedButton(
                        onClick = { confirmingDelete = true },
                        enabled = !isModerating,
                        shape = CircleShape,
                        containerColor = colors.surface,
                        border = BorderStroke(1.dp, dangerColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_modal_delete_btn")
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.DeleteOutline,
                            contentDescription = null,
                            tint = dangerColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        ReedText(
                            text = stringResource(R.string.admin_modal_delete_entry),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = dangerColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AdminInputShape)
                            .background(colors.surface)
                            .border(1.dp, dangerColor.copy(alpha = 0.55f), AdminInputShape)
                            .padding(12.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.admin_modal_delete_confirm_prompt),
                            style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = dangerColor
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ReedTextButton(
                                onClick = { confirmingDelete = false },
                                enabled = !isModerating,
                                modifier = Modifier.weight(1f)
                            ) {
                                ReedText(
                                    text = stringResource(R.string.common_cancel),
                                    style = ReedTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }
                            ReedButton(
                                onClick = onDeleteEntry,
                                enabled = !isModerating,
                                shape = CircleShape,
                                containerColor = dangerColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("admin_modal_delete_confirm_btn")
                            ) {
                                ReedText(
                                    text = stringResource(R.string.admin_modal_delete_confirm_action),
                                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = onDangerColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminNumberStatField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ReedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            shape = AdminInputShape,
            textStyle = ReedTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}
