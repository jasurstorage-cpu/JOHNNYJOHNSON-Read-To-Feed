package com.example.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.data.local.ReaderTextSize
import com.example.domain.model.WeeklyCookieTarget
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

private enum class TvSettingsCategory {
    APPEARANCE,
    READING,
    FLASHCARDS,
    API_KEY,
    LEADERBOARD,
    DATA
}

/**
 * Two-pane 10-foot Android TV Settings screen.
 * All interactive controls work purely with D-pad/OK/Back and gracefully note mobile-only features.
 */
@Composable
fun TvSettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onAboutClick: () -> Unit,
    isLeaderboardSignedIn: Boolean = false,
    onLeaderboardSignInClick: (android.content.Context) -> Unit = {},
    onLeaderboardSignOutClick: () -> Unit = {}
) {
    val appTheme by viewModel.appTheme.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val readerTextSize by viewModel.readerTextSize.collectAsStateWithLifecycle()
    val reducedMotion by viewModel.reducedMotion.collectAsStateWithLifecycle()
    val winterSnowEnabled by viewModel.winterSnowEnabled.collectAsStateWithLifecycle()
    val weeklyTarget by viewModel.weeklyCookieTarget.collectAsStateWithLifecycle()
    val leaderboardEnabled by viewModel.leaderboardEnabled.collectAsStateWithLifecycle()
    val flashcardSettings by viewModel.flashcardSettings.collectAsStateWithLifecycle()
    val savedApiKey by viewModel.savedApiKey.collectAsStateWithLifecycle()
    val apiKeySaveError by viewModel.apiKeySaveError.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf(TvSettingsCategory.APPEARANCE) }
    var showApiKeyDialog by remember { mutableStateOf(false) }

    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val context = LocalContext.current
    val firstCatFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstCatFocus.requestFocus() }
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_settings_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_nav_settings),
            subtitle = stringResource(R.string.tv_tv_edition_info),
            onBackClick = onBackClick
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Left Categories Pane
            Column(
                modifier = Modifier
                    .weight(0.32f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val categories = listOf(
                    TvSettingsCategory.APPEARANCE to R.string.tv_settings_cat_appearance,
                    TvSettingsCategory.READING to R.string.tv_settings_cat_reading,
                    TvSettingsCategory.FLASHCARDS to R.string.tv_settings_cat_flashcards,
                    TvSettingsCategory.API_KEY to R.string.tv_settings_cat_api,
                    TvSettingsCategory.LEADERBOARD to R.string.tv_settings_cat_leaderboard,
                    TvSettingsCategory.DATA to R.string.tv_settings_cat_data
                )
                categories.forEachIndexed { idx, (cat, labelRes) ->
                    val isSelected = selectedCategory == cat
                    TvFocusableCard(
                        onClick = { selectedCategory = cat },
                        selected = isSelected,
                        shape = RoundedCornerShape(12.dp),
                        containerColor = tvPalette.panelSurface,
                        selectedContainerColor = tvPalette.focusSurface,
                        focusRequester = if (idx == 0) firstCatFocus else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("tv_settings_cat_${cat.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReedText(
                                text = stringResource(labelRes),
                                style = ReedTheme.typography.titleSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) tvPalette.gold else colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Right Controls Pane
            Column(
                modifier = Modifier
                    .weight(0.68f)
                    .fillMaxHeight()
                    .background(tvPalette.panelSurface, RoundedCornerShape(metrics.cardRadius))
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(metrics.cardRadius))
                    .verticalScroll(rememberScrollState())
                    .padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                when (selectedCategory) {
                    TvSettingsCategory.APPEARANCE -> {
                        TvSettingsSectionHeader(stringResource(R.string.settings_theme_title))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvChip(
                                label = stringResource(R.string.settings_theme_warm_charcoal),
                                selected = appTheme == AppTheme.WARM_CHARCOAL,
                                onClick = { viewModel.setAppTheme(AppTheme.WARM_CHARCOAL) },
                                modifier = Modifier.testTag("tv_theme_dark_btn")
                            )
                            TvChip(
                                label = stringResource(R.string.settings_theme_crisp_cream),
                                selected = appTheme == AppTheme.CRISP_CREAM,
                                onClick = { viewModel.setAppTheme(AppTheme.CRISP_CREAM) },
                                modifier = Modifier.testTag("tv_theme_light_btn")
                            )
                        }
                        TvSettingsSectionHeader(stringResource(R.string.settings_language_title))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvChip(
                                label = "English",
                                selected = appLanguage == AppLanguage.ENGLISH,
                                onClick = { viewModel.setLanguage(AppLanguage.ENGLISH) },
                                modifier = Modifier.testTag("tv_lang_en_btn")
                            )
                            TvChip(
                                label = "Русский",
                                selected = appLanguage == AppLanguage.RUSSIAN,
                                onClick = { viewModel.setLanguage(AppLanguage.RUSSIAN) },
                                modifier = Modifier.testTag("tv_lang_ru_btn")
                            )
                        }
                        TvSettingsSectionHeader(stringResource(R.string.settings_reduced_motion))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvChip(
                                label = if (reducedMotion) {
                                    stringResource(R.string.settings_reduced_motion_on)
                                } else {
                                    stringResource(R.string.settings_reduced_motion_off)
                                },
                                selected = reducedMotion,
                                onClick = { viewModel.setReducedMotion(!reducedMotion) }
                            )
                            TvChip(
                                label = if (winterSnowEnabled) {
                                    stringResource(R.string.settings_winter_snow_on)
                                } else {
                                    stringResource(R.string.settings_winter_snow_off)
                                },
                                selected = winterSnowEnabled,
                                onClick = { viewModel.setWinterSnowEnabled(!winterSnowEnabled) }
                            )
                        }
                    }

                    TvSettingsCategory.READING -> {
                        TvSettingsSectionHeader(stringResource(R.string.settings_reader_text_size_title))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ReaderTextSize.entries.forEach { size ->
                                TvChip(
                                    label = size.shortLabel,
                                    selected = readerTextSize == size,
                                    onClick = { viewModel.setReaderTextSize(size) }
                                )
                            }
                        }
                        TvSettingsSectionHeader(stringResource(R.string.settings_weekly_goal_title))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            WeeklyCookieTarget.entries.forEach { target ->
                                TvChip(
                                    label = "${target.cookies}",
                                    selected = weeklyTarget == target,
                                    onClick = { viewModel.setWeeklyCookieTarget(target) }
                                )
                            }
                        }
                        TvSettingsSectionHeader(stringResource(R.string.settings_notifications_section))
                        ReedText(
                            text = stringResource(R.string.tv_feature_tv_notif_note),
                            style = ReedTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }

                    TvSettingsCategory.FLASHCARDS -> {
                        TvSettingsSectionHeader("Daily New Cards Limit")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(5, 10, 15, 20, 30).forEach { limit ->
                                TvChip(
                                    label = limit.toString(),
                                    selected = flashcardSettings.dailyNewLimit == limit,
                                    onClick = { viewModel.setFlashcardDailyNewLimit(limit) }
                                )
                            }
                        }
                        TvSettingsSectionHeader("Target Retention")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(0.85, 0.90, 0.95).forEach { ret ->
                                TvChip(
                                    label = "${(ret * 100).toInt()}%",
                                    selected = kotlin.math.abs(flashcardSettings.desiredRetention - ret) < 0.005,
                                    onClick = { viewModel.setFlashcardDesiredRetention(ret) }
                                )
                            }
                        }
                    }

                    TvSettingsCategory.API_KEY -> {
                        TvSettingsSectionHeader(stringResource(R.string.tv_settings_cat_api))
                        ReedText(
                            text = if (savedApiKey.isNotBlank()) {
                                stringResource(R.string.tv_api_key_status_set)
                            } else {
                                stringResource(R.string.tv_api_key_status_missing)
                            },
                            style = ReedTheme.typography.titleMedium,
                            color = if (savedApiKey.isNotBlank()) tvPalette.correct else tvPalette.gold
                        )
                        ReedText(
                            text = stringResource(R.string.tv_api_key_dialog_hint),
                            style = ReedTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        if (apiKeySaveError) {
                            ReedText(
                                text = stringResource(R.string.settings_api_key_save_error),
                                style = ReedTheme.typography.bodyMedium,
                                color = tvPalette.wrong
                            )
                        }
                        TvActionButton(
                            label = stringResource(R.string.tv_edit_api_key),
                            onClick = { showApiKeyDialog = true },
                            modifier = Modifier.testTag("tv_edit_api_key_btn")
                        )
                    }

                    TvSettingsCategory.LEADERBOARD -> {
                        TvSettingsSectionHeader(stringResource(R.string.settings_leaderboard_toggle_title))
                        TvChip(
                            label = if (leaderboardEnabled) {
                                stringResource(R.string.settings_leaderboard_toggle_on)
                            } else {
                                stringResource(R.string.settings_leaderboard_toggle_off)
                            },
                            selected = leaderboardEnabled,
                            onClick = { viewModel.setLeaderboardEnabled(!leaderboardEnabled) }
                        )
                        ReedText(
                            text = stringResource(R.string.tv_leaderboard_tv_note),
                            style = ReedTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        if (isLeaderboardSignedIn) {
                            TvActionButton(
                                label = stringResource(R.string.leaderboard_sign_out),
                                isPrimary = false,
                                onClick = onLeaderboardSignOutClick
                            )
                        } else {
                            TvActionButton(
                                label = stringResource(R.string.leaderboard_banner_local_title),
                                isPrimary = false,
                                onClick = { onLeaderboardSignInClick(context) }
                            )
                        }
                    }

                    TvSettingsCategory.DATA -> {
                        TvSettingsSectionHeader(stringResource(R.string.settings_backup_section))
                        ReedText(
                            text = stringResource(R.string.tv_feature_tv_backup_note),
                            style = ReedTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TvActionButton(
                            label = stringResource(R.string.about_title),
                            isPrimary = false,
                            onClick = onAboutClick
                        )
                    }
                }
            }
        }
    }

    if (showApiKeyDialog) {
        TvTextInputDialog(
            title = stringResource(R.string.tv_settings_cat_api),
            subtitle = stringResource(R.string.tv_api_key_dialog_hint),
            initialValue = "",
            placeholder = "AIza...",
            isSecret = true,
            confirmLabel = stringResource(R.string.common_save),
            allowEmpty = true,
            onConfirm = { newKey ->
                viewModel.saveApiKey(newKey)
                showApiKeyDialog = false
            },
            onDismiss = { showApiKeyDialog = false }
        )
    }
}

@Composable
private fun TvSettingsSectionHeader(text: String) {
    ReedText(
        text = text,
        style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = rememberTvPalette().gold
    )
}
