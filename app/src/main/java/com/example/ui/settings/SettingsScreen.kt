package com.example.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.outlined.Info
import com.example.ui.theme.ReedIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.data.local.FlashcardStudySettings
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderPolicy
import com.example.data.remote.firebase.LeaderboardAuthUser
import com.example.ui.leaderboard.LeaderboardNotice
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FestiveTinyStar
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedSwitch
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift
import com.example.ui.theme.reedMinTouchTarget
import com.example.data.backup.BackupManager
import java.text.DateFormat as JavaDateFormat
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onAboutClick: () -> Unit = {},
    leaderboardAuthUser: LeaderboardAuthUser? = null,
    isLeaderboardAuthInProgress: Boolean = false,
    leaderboardNotice: LeaderboardNotice? = null,
    leaderboardNoticeDetail: String? = null,
    onLeaderboardSignInClick: (Context) -> Unit = {},
    onLeaderboardSwitchAccountClick: (Context) -> Unit = {},
    onLeaderboardSignOutClick: () -> Unit = {},
    onDismissLeaderboardNotice: () -> Unit = {}
) {
    val context = LocalContext.current
    val savedKey by viewModel.savedApiKey.collectAsStateWithLifecycle()
    val appTheme by viewModel.appTheme.collectAsStateWithLifecycle()
    val isReducedMotion by viewModel.reducedMotion.collectAsStateWithLifecycle()
    val isWinterSnowEnabled by viewModel.winterSnowEnabled.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val readerTextSize by viewModel.readerTextSize.collectAsStateWithLifecycle()
    val weeklyCookieTarget by viewModel.weeklyCookieTarget.collectAsStateWithLifecycle()
    val reminderPrefs by viewModel.reminderPreferences.collectAsStateWithLifecycle()
    val isLeaderboardEnabled by viewModel.leaderboardEnabled.collectAsStateWithLifecycle()
    val flashcardSettings by viewModel.flashcardSettings.collectAsStateWithLifecycle()
    val showSavedFeedback by viewModel.showSavedFeedback.collectAsStateWithLifecycle()
    val apiKeySaveError by viewModel.apiKeySaveError.collectAsStateWithLifecycle()
    val backupUiState by viewModel.backupUiState.collectAsStateWithLifecycle()
    var flashcardSettingsExpanded by rememberSaveable { mutableStateOf(false) }

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var showPermissionDeniedHint by remember { mutableStateOf(false) }
    var timePickerMode by remember { mutableStateOf<Int?>(null) } // 0 = start, 1 = end
    var triedRuntimePromptFromButton by remember { mutableStateOf(false) }

    val openSystemNotificationSettings: () -> Unit = {
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val notificationIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            detailsIntent
        }
        runCatching {
            context.startActivity(notificationIntent)
        }.onFailure {
            runCatching { context.startActivity(detailsIntent) }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            viewModel.exportBackup {
                runCatching {
                    resolver.openOutputStream(uri, "wt")
                }.getOrNull() ?: resolver.openOutputStream(uri)
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            viewModel.prepareRestoreFromStream {
                resolver.openInputStream(uri)
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted && NotificationHelper.areSystemNotificationsEnabled(context)
        if (hasNotificationPermission) {
            showPermissionDeniedHint = false
            triedRuntimePromptFromButton = false
            viewModel.setNotificationsEnabled(true)
        } else {
            showPermissionDeniedHint = true
            if (triedRuntimePromptFromButton) {
                triedRuntimePromptFromButton = false
                openSystemNotificationSettings()
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val grantedNow = NotificationHelper.hasNotificationPermission(context)
        hasNotificationPermission = grantedNow
        if (grantedNow) {
            showPermissionDeniedHint = false
            viewModel.syncReminders()
        }
    }

    val toggleNotifications: (Boolean) -> Unit = { wantEnabled ->
        if (!wantEnabled) {
            showPermissionDeniedHint = false
            viewModel.setNotificationsEnabled(false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasRuntimeNotificationPermission(context)
        ) {
            triedRuntimePromptFromButton = false
            viewModel.markNotificationPermissionRequested()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!NotificationHelper.areSystemNotificationsEnabled(context)) {
            hasNotificationPermission = false
            showPermissionDeniedHint = true
        } else {
            hasNotificationPermission = true
            showPermissionDeniedHint = false
            viewModel.setNotificationsEnabled(true)
        }
    }

    val is24HourFormat = DateFormat.is24HourFormat(context)
    val amFallback = stringResource(R.string.settings_time_am)
    val pmFallback = stringResource(R.string.settings_time_pm)
    val formatClock: (Int, Int) -> String = { hour24Raw, minuteRaw ->
        val hour24 = hour24Raw.coerceIn(0, 23)
        val minute = minuteRaw.coerceIn(0, 59)
        if (is24HourFormat) {
            String.format(Locale.US, "%02d:%02d", hour24, minute)
        } else {
            val displayHour = when (val h = hour24 % 12) {
                0 -> 12
                else -> h
            }
            val amPmStrings = DateFormatSymbols.getInstance(Locale.forLanguageTag(appLanguage.tag)).amPmStrings
            val suffix = if (hour24 < 12) amPmStrings.getOrElse(0) { amFallback } else amPmStrings.getOrElse(1) { pmFallback }
            String.format(Locale.US, "%d:%02d %s", displayHour, minute, suffix)
        }
    }
    val formattedStartTime = remember(reminderPrefs.windowStartHour, reminderPrefs.windowStartMinute, appLanguage, is24HourFormat, amFallback, pmFallback) {
        formatClock(reminderPrefs.windowStartHour, reminderPrefs.windowStartMinute)
    }
    val formattedEndTime = remember(reminderPrefs.windowEndHour, reminderPrefs.windowEndMinute, appLanguage, is24HourFormat, amFallback, pmFallback) {
        formatClock(reminderPrefs.windowEndHour, reminderPrefs.windowEndMinute)
    }
    val formattedWindowRange = "$formattedStartTime – $formattedEndTime"

    BackHandler {
        if (backupUiState.pendingRestorePayload != null) {
            viewModel.cancelPendingRestore()
        } else {
            onBackClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.background)
    ) {
        WarmCharcoalBottomSnowdrift(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .height(110.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            FestiveTopGarland()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedIconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_back_btn")
                ) {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back),
                        tint = ReedTheme.colors.textPrimary
                    )
                }

                FestiveTinyStar(
                    color = ReedTheme.colors.textPrimary,
                    tag = "festive_settings_header_star",
                    modifier = Modifier
                        .padding(end = 14.dp)
                        .size(16.dp)
                )
            }

        ReedText(
            text = stringResource(R.string.settings_title),
            style = ReedTheme.typography.headlineLarge.copy(
                fontSize = 32.sp,
                letterSpacing = (-0.8).sp
            ),
            color = ReedTheme.colors.textPrimary,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 4.dp)
                .testTag("settings_screen_title")
        )

        Spacer(modifier = Modifier.height(12.dp))
        ReedDivider(color = ReedTheme.colors.cardBorder)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1) APPEARANCE & LANGUAGE
            SettingsSectionGroup(
                title = stringResource(R.string.settings_appearance_language_section)
            ) {
                // Theme selector
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("theme_selector_card")
                ) {
                    ReedText(
                        text = stringResource(R.string.settings_theme_title),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = stringResource(R.string.settings_theme_subtitle),
                        style = ReedTheme.typography.bodySmall,
                        color = ReedTheme.colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppTheme.entries.forEach { preset ->
                            val isSelected = appTheme == preset
                            val label = stringResource(themeLabelRes(preset))
                            ReedSurface(
                                onClick = { viewModel.setAppTheme(preset) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    ReedTheme.colors.background
                                } else {
                                    ReedTheme.colors.surface
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        ReedTheme.colors.borderStrong
                                    } else {
                                        ReedTheme.colors.cardBorder
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .reedMinTouchTarget()
                                    .semantics { selected = isSelected }
                                    .testTag("theme_option_${preset.storageKey}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 11.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(preset.swatchColor, CircleShape)
                                            .border(
                                                width = 1.dp,
                                                color = if (isSelected) {
                                                    ReedTheme.colors.borderStrong
                                                } else {
                                                    ReedTheme.colors.cardBorder
                                                },
                                                shape = CircleShape
                                            )
                                    )

                                    ReedText(
                                        text = label,
                                        style = ReedTheme.typography.labelLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            lineHeight = 16.sp
                                        ),
                                        color = if (isSelected) {
                                            ReedTheme.colors.textPrimary
                                        } else {
                                            ReedTheme.colors.textSecondary
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                ReedDivider(
                    color = ReedTheme.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Language selector
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("languages_section")
                ) {
                    ReedText(
                        text = stringResource(R.string.settings_language_title),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = stringResource(R.string.settings_language_subtitle),
                        style = ReedTheme.typography.bodySmall,
                        color = ReedTheme.colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppLanguage.entries.forEach { language ->
                            val isSelected = appLanguage == language
                            ReedSurface(
                                onClick = { viewModel.setLanguage(language) },
                                shape = CircleShape,
                                color = if (isSelected) {
                                    ReedTheme.colors.accentDark
                                } else {
                                    ReedTheme.colors.background
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, ReedTheme.colors.borderStrong)
                                } else {
                                    BorderStroke(1.dp, ReedTheme.colors.cardBorder)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .reedMinTouchTarget()
                                    .testTag("language_option_${language.tag}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isSelected) {
                                        ReedIcon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = ReedTheme.colors.onAccentDark,
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .size(16.dp)
                                        )
                                    }
                                    ReedText(
                                        text = language.nativeDisplayName,
                                        style = ReedTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (isSelected) {
                                            ReedTheme.colors.onAccentDark
                                        } else {
                                            ReedTheme.colors.textPrimary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                ReedDivider(
                    color = ReedTheme.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Reader Text Size selector (S / M / L)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_reader_text_size_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.settings_reader_text_size_title),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ReedText(
                            text = stringResource(R.string.settings_reader_text_size_subtitle),
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.example.data.local.ReaderTextSize.entries.forEach { sizeOption ->
                            val isSelected = readerTextSize == sizeOption
                            ReedSurface(
                                onClick = { viewModel.setReaderTextSize(sizeOption) },
                                shape = CircleShape,
                                color = if (isSelected) {
                                    ReedTheme.colors.accentDark
                                } else {
                                    ReedTheme.colors.background
                                },
                                border = if (isSelected) {
                                    null
                                } else {
                                    BorderStroke(1.dp, ReedTheme.colors.cardBorder)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .reedMinTouchTarget()
                                    .testTag("settings_text_size_${sizeOption.shortLabel}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    ReedText(
                                        text = sizeOption.shortLabel,
                                        style = ReedTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isSelected) {
                                            ReedTheme.colors.onAccentDark
                                        } else {
                                            ReedTheme.colors.textPrimary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                ReedDivider(
                    color = ReedTheme.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Weekly Cookie Goal selector (60 / 150 / 350)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_weekly_goal_row")
                ) {
                    ReedText(
                        text = stringResource(R.string.settings_weekly_goal_title),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = stringResource(R.string.settings_weekly_goal_subtitle),
                        style = ReedTheme.typography.bodySmall,
                        color = ReedTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        com.example.domain.model.WeeklyCookieTarget.entries.forEach { targetOption ->
                            val isSelected = weeklyCookieTarget == targetOption
                            val labelRes = when (targetOption) {
                                com.example.domain.model.WeeklyCookieTarget.LIGHT -> R.string.settings_weekly_goal_light
                                com.example.domain.model.WeeklyCookieTarget.STANDARD -> R.string.settings_weekly_goal_standard
                                com.example.domain.model.WeeklyCookieTarget.INTENSIVE -> R.string.settings_weekly_goal_intensive
                            }
                            ReedSurface(
                                onClick = { viewModel.setWeeklyCookieTarget(targetOption) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    ReedTheme.colors.accentDark
                                } else {
                                    ReedTheme.colors.background
                                },
                                border = if (isSelected) {
                                    null
                                } else {
                                    BorderStroke(1.dp, ReedTheme.colors.cardBorder)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .reedMinTouchTarget()
                                    .testTag("weekly_target_${targetOption.cookies}")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    ReedText(
                                        text = targetOption.cookies.toString(),
                                        style = ReedTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isSelected) {
                                            ReedTheme.colors.onAccentDark
                                        } else {
                                            ReedTheme.colors.textPrimary
                                        }
                                    )
                                    ReedText(
                                        text = stringResource(labelRes),
                                        style = ReedTheme.typography.labelSmall,
                                        color = if (isSelected) {
                                            ReedTheme.colors.onAccentDark.copy(alpha = 0.85f)
                                        } else {
                                            ReedTheme.colors.textSecondary
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                ReedDivider(
                    color = ReedTheme.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Winter Snow toggle
                val isSnowToggleInteractive = appTheme == AppTheme.WARM_CHARCOAL
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .reedMinTouchTarget()
                        .clickable(enabled = isSnowToggleInteractive) {
                            viewModel.setWinterSnowEnabled(!isWinterSnowEnabled)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("winter_snow_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 16.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.settings_winter_snow),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (isSnowToggleInteractive) {
                                ReedTheme.colors.textPrimary
                            } else {
                                ReedTheme.colors.textSecondary
                            }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val snowSubtitle = when {
                            !isSnowToggleInteractive ->
                                stringResource(R.string.settings_winter_snow_charcoal_only)
                            isReducedMotion && isWinterSnowEnabled ->
                                stringResource(R.string.settings_winter_snow_paused_motion)
                            isWinterSnowEnabled ->
                                stringResource(R.string.settings_winter_snow_on)
                            else ->
                                stringResource(R.string.settings_winter_snow_off)
                        }
                        ReedText(
                            text = snowSubtitle,
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textSecondary,
                            modifier = Modifier.testTag("winter_snow_status")
                        )
                    }

                    ReedSwitch(
                        checked = isSnowToggleInteractive && isWinterSnowEnabled,
                        enabled = isSnowToggleInteractive,
                        onCheckedChange = { enabled ->
                            viewModel.setWinterSnowEnabled(enabled)
                        },
                        checkedThumbColor = ReedTheme.colors.onAccentDark,
                        checkedTrackColor = ReedTheme.colors.accentDark,
                        checkedBorderColor = ReedTheme.colors.accentDark,
                        uncheckedThumbColor = ReedTheme.colors.textSecondary,
                        uncheckedTrackColor = ReedTheme.colors.background,
                        uncheckedBorderColor = ReedTheme.colors.textSecondary,
                        modifier = Modifier.testTag("winter_snow_switch")
                    )
                }

                ReedDivider(
                    color = ReedTheme.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Reduced Motion toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .reedMinTouchTarget()
                        .clickable { viewModel.setReducedMotion(!isReducedMotion) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("reduced_motion_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 16.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.settings_reduced_motion),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ReedText(
                            text = if (isReducedMotion) {
                                stringResource(R.string.settings_reduced_motion_on)
                            } else {
                                stringResource(R.string.settings_reduced_motion_off)
                            },
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textSecondary
                        )
                    }

                    ReedSwitch(
                        checked = isReducedMotion,
                        onCheckedChange = { enabled ->
                            viewModel.setReducedMotion(enabled)
                        },
                        checkedThumbColor = ReedTheme.colors.onAccentDark,
                        checkedTrackColor = ReedTheme.colors.accentDark,
                        checkedBorderColor = ReedTheme.colors.accentDark,
                        uncheckedThumbColor = ReedTheme.colors.textSecondary,
                        uncheckedTrackColor = ReedTheme.colors.background,
                        uncheckedBorderColor = ReedTheme.colors.textSecondary,
                        modifier = Modifier.testTag("reduced_motion_switch")
                    )
                }
            }

            // 2) NOTIFICATIONS
            SettingsSectionGroup(
                title = stringResource(R.string.settings_notifications_section),
                headerTestTag = "notifications_section"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .reedMinTouchTarget()
                        .clickable { toggleNotifications(!reminderPrefs.enabled) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("daily_notifications_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 16.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.settings_daily_reminders_title),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val reminderStatusText = when {
                            !reminderPrefs.enabled ->
                                stringResource(R.string.settings_daily_reminders_off)
                            !hasNotificationPermission ->
                                stringResource(R.string.settings_daily_reminders_permission_required)
                            else ->
                                stringResource(
                                    R.string.settings_daily_reminders_active,
                                    ReminderPolicy.normalizeFrequency(reminderPrefs.frequencyPerDay),
                                    formattedWindowRange
                                )
                        }
                        ReedText(
                            text = reminderStatusText,
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textSecondary,
                            modifier = Modifier.testTag("daily_notifications_status")
                        )
                    }

                    ReedSwitch(
                        checked = reminderPrefs.enabled,
                        onCheckedChange = toggleNotifications,
                        checkedThumbColor = ReedTheme.colors.onAccentDark,
                        checkedTrackColor = ReedTheme.colors.accentDark,
                        checkedBorderColor = ReedTheme.colors.accentDark,
                        uncheckedThumbColor = ReedTheme.colors.textSecondary,
                        uncheckedTrackColor = ReedTheme.colors.background,
                        uncheckedBorderColor = ReedTheme.colors.textSecondary,
                        modifier = Modifier.testTag("daily_notifications_switch")
                    )
                }

                if (!hasNotificationPermission || showPermissionDeniedHint) {
                    ReedDivider(
                        color = ReedTheme.colors.cardBorder,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.settings_permission_denied_hint),
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        ReedTextButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasRuntimeNotificationPermission(context)
                                ) {
                                    triedRuntimePromptFromButton = true
                                    viewModel.markNotificationPermissionRequested()
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openSystemNotificationSettings()
                                }
                            },
                            modifier = Modifier
                                .reedMinTouchTarget()
                                .testTag("open_notification_settings_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.settings_open_app_settings),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.accentDark
                            )
                        }
                    }
                }

                ReedDivider(
                    color = ReedTheme.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Frequency selector row: 1 / 3 / 5 / 7 per day
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = stringResource(R.string.settings_reminder_frequency_title),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary
                        )
                        ReedText(
                            text = stringResource(R.string.settings_reminder_frequency_unit),
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val activeFreq = ReminderPolicy.normalizeFrequency(reminderPrefs.frequencyPerDay)
                        ReminderPolicy.ALLOWED_FREQUENCIES.forEach { freq ->
                            val selected = activeFreq == freq
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { viewModel.setReminderFrequency(freq) }
                                    )
                                    .testTag("reminder_frequency_pill_$freq")
                            ) {
                                ReedSurface(
                                    shape = CircleShape,
                                    color = if (selected) ReedTheme.colors.accentDark else ReedTheme.colors.background,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) ReedTheme.colors.accentDark else ReedTheme.colors.cardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        ReedText(
                                            text = freq.toString(),
                                            style = ReedTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (selected) {
                                                ReedTheme.colors.onAccentDark
                                            } else {
                                                ReedTheme.colors.textPrimary
                                            },
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ReedDivider(
                    color = ReedTheme.colors.cardBorder,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Active window row: 09:30 – 21:30
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { timePickerMode = 0 }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("notification_time_row")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReedIcon(
                                imageVector = ReedIcons.Schedule,
                                contentDescription = null,
                                tint = ReedTheme.colors.textSecondary,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .size(20.dp)
                            )
                            Column {
                                ReedText(
                                    text = stringResource(R.string.settings_reminder_window_title),
                                    style = ReedTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ReedTheme.colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                ReedText(
                                    text = stringResource(R.string.settings_reminder_window_subtitle),
                                    style = ReedTheme.typography.bodySmall,
                                    color = ReedTheme.colors.textSecondary
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .reedMinTouchTarget()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { timePickerMode = 0 }
                                    )
                                    .testTag("notification_window_start_btn")
                            ) {
                                ReedSurface(
                                    shape = CircleShape,
                                    color = ReedTheme.colors.background,
                                    border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = 12.dp)
                                    ) {
                                        ReedText(
                                            text = formattedStartTime,
                                            style = ReedTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = ReedTheme.colors.textPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.testTag("notification_time_value")
                                        )
                                    }
                                }
                            }
                            ReedText(
                                text = "–",
                                style = ReedTheme.typography.bodyMedium,
                                color = ReedTheme.colors.textSecondary
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .reedMinTouchTarget()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { timePickerMode = 1 }
                                    )
                                    .testTag("notification_window_end_btn")
                            ) {
                                ReedSurface(
                                    shape = CircleShape,
                                    color = ReedTheme.colors.background,
                                    border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = 12.dp)
                                    ) {
                                        ReedText(
                                            text = formattedEndTime,
                                            style = ReedTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = ReedTheme.colors.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    ReedText(
                        text = stringResource(R.string.settings_reminder_autostop_note),
                        style = ReedTheme.typography.bodySmall,
                        color = ReedTheme.colors.textSecondary,
                        modifier = Modifier.testTag("reminder_autostop_note")
                    )
                }
            }

            // 3) AI CONFIGURATION
            ApiKeySection(
                savedKey = savedKey,
                showSavedFeedback = showSavedFeedback,
                saveError = apiKeySaveError,
                onClearSavedFeedback = viewModel::clearSavedFeedback,
                onSaveApiKey = viewModel::saveApiKey
            )

            // 4) DATA & BACKUP
            SettingsSectionGroup(
                title = stringResource(R.string.settings_backup_section),
                headerTestTag = "settings_backup_section"
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.settings_backup_description),
                        style = ReedTheme.typography.bodySmall,
                        color = ReedTheme.colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReedButton(
                            onClick = {
                                viewModel.clearBackupFeedback()
                                val launched = runCatching {
                                    exportBackupLauncher.launch(BackupManager.defaultBackupFileName())
                                }
                                if (launched.isFailure) {
                                    viewModel.reportExportResult(success = false)
                                }
                            },
                            enabled = !backupUiState.isBusy,
                            shape = CircleShape,
                            containerColor = ReedTheme.colors.accentDark,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("backup_export_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReedIcon(
                                    imageVector = ReedIcons.FileDownload,
                                    contentDescription = null,
                                    tint = ReedTheme.colors.onAccentDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                ReedText(
                                    text = stringResource(R.string.settings_backup_export_short),
                                    style = ReedTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ReedTheme.colors.onAccentDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        ReedSurface(
                            onClick = {
                                viewModel.clearBackupFeedback()
                                val launched = runCatching {
                                    restoreBackupLauncher.launch(arrayOf("application/json"))
                                }
                                if (launched.isFailure) {
                                    viewModel.reportRestoreReadError()
                                }
                            },
                            enabled = !backupUiState.isBusy,
                            shape = CircleShape,
                            color = ReedTheme.colors.background,
                            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("backup_restore_btn")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                ReedIcon(
                                    imageVector = ReedIcons.FileUpload,
                                    contentDescription = null,
                                    tint = ReedTheme.colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                ReedText(
                                    text = stringResource(R.string.settings_backup_restore_action),
                                    style = ReedTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ReedTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val feedback = backupUiState.feedback
                    if (feedback != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ReedSurface(
                            shape = RoundedCornerShape(12.dp),
                            color = ReedTheme.colors.background,
                            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_feedback_banner")
                        ) {
                            ReedText(
                                text = when (feedback) {
                                    BackupFeedback.EXPORT_SUCCESS -> stringResource(R.string.settings_backup_export_success)
                                    BackupFeedback.EXPORT_ERROR -> stringResource(R.string.settings_backup_export_error)
                                    BackupFeedback.INVALID_BACKUP_FILE -> stringResource(R.string.settings_backup_invalid_file)
                                    BackupFeedback.RESTORE_SUCCESS -> stringResource(R.string.settings_backup_restore_success)
                                    BackupFeedback.RESTORE_ALREADY_IMPORTED -> stringResource(R.string.settings_backup_restore_already_imported)
                                    BackupFeedback.RESTORE_ERROR -> stringResource(R.string.settings_backup_restore_error)
                                },
                                style = ReedTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = ReedTheme.colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // 5) LEADERBOARD & ACCOUNT
            LeaderboardAccountSection(
                isLeaderboardEnabled = isLeaderboardEnabled,
                onToggleLeaderboard = viewModel::setLeaderboardEnabled,
                authUser = leaderboardAuthUser,
                isAuthInProgress = isLeaderboardAuthInProgress,
                notice = leaderboardNotice,
                noticeDetail = leaderboardNoticeDetail,
                onSignInClick = { onLeaderboardSignInClick(context) },
                onSwitchAccountClick = { onLeaderboardSwitchAccountClick(context) },
                onSignOutClick = onLeaderboardSignOutClick,
                onDismissNotice = onDismissLeaderboardNotice
            )

            // 6) ABOUT
            SettingsSectionGroup(
                title = stringResource(R.string.settings_about_section)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .reedMinTouchTarget()
                        .clickable(onClick = onAboutClick)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_about_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        ReedIcon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = ReedTheme.colors.textPrimary,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .size(20.dp)
                        )
                        Column {
                            ReedText(
                                text = stringResource(R.string.settings_about_title),
                                style = ReedTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            ReedText(
                                text = stringResource(R.string.settings_about_subtitle),
                                style = ReedTheme.typography.bodySmall,
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                    }

                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.settings_about_title),
                        tint = ReedTheme.colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 7) FLASHCARDS (quiet, collapsed by default)
            FlashcardsSettingsSection(
                settings = flashcardSettings,
                expanded = flashcardSettingsExpanded,
                onToggleExpanded = { flashcardSettingsExpanded = !flashcardSettingsExpanded },
                onSelectDailyNewLimit = viewModel::setFlashcardDailyNewLimit,
                onSelectDesiredRetention = viewModel::setFlashcardDesiredRetention
            )
        }
    }

    if (backupUiState.pendingRestorePayload != null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(ReedTheme.colors.scrim)
                .pointerInput(Unit) { detectTapGestures { viewModel.cancelPendingRestore() } }
                .padding(horizontal = 24.dp)
                .testTag("restore_confirm_backdrop")
        ) {
            ReedSurface(
                shape = RoundedCornerShape(16.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .testTag("restore_confirm_modal")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.settings_backup_restore_confirm_title),
                        style = ReedTheme.typography.labelSmall.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = ReedTheme.colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ReedText(
                        text = stringResource(R.string.settings_backup_restore_confirm_message),
                        style = ReedTheme.typography.bodyMedium,
                        color = ReedTheme.colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReedSurface(
                            onClick = { viewModel.cancelPendingRestore() },
                            shape = CircleShape,
                            color = ReedTheme.colors.background,
                            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .reedMinTouchTarget()
                                .testTag("restore_confirm_cancel_btn")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            ) {
                                ReedText(
                                    text = stringResource(R.string.common_cancel),
                                    style = ReedTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ReedTheme.colors.textPrimary
                                )
                            }
                        }

                        ReedButton(
                            onClick = { viewModel.confirmPendingRestore() },
                            shape = CircleShape,
                            containerColor = ReedTheme.colors.accentDark,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("restore_confirm_proceed_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.settings_backup_restore_action),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.onAccentDark
                            )
                        }
                    }
                }
            }
        }
    }
    }

    val activePickerMode = timePickerMode
    if (activePickerMode != null) {
        val isStartPicker = activePickerMode == 0
        val initialHour = if (isStartPicker) reminderPrefs.windowStartHour else reminderPrefs.windowEndHour
        val initialMinute = if (isStartPicker) reminderPrefs.windowStartMinute else reminderPrefs.windowEndMinute
        val is24Hour = DateFormat.is24HourFormat(context)
        var selectedHour by remember(activePickerMode, initialHour) {
            mutableIntStateOf(initialHour.coerceIn(0, 23))
        }
        var selectedMinute by remember(activePickerMode, initialMinute) {
            mutableIntStateOf(initialMinute.coerceIn(0, 59))
        }
        val amPmLabels = remember(appLanguage) {
            DateFormatSymbols.getInstance(Locale.forLanguageTag(appLanguage.tag)).amPmStrings
        }

        Dialog(
            onDismissRequest = { timePickerMode = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            ReedSurface(
                shape = RoundedCornerShape(28.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ReedText(
                        text = stringResource(
                            if (isStartPicker) {
                                R.string.settings_reminder_start_picker_title
                            } else {
                                R.string.settings_reminder_end_picker_title
                            }
                        ),
                        style = ReedTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.textPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val displayHour = if (is24Hour) {
                            selectedHour
                        } else {
                            val h = selectedHour % 12
                            if (h == 0) 12 else h
                        }
                        TimeUnitStepper(
                            value = String.format(Locale.US, "%02d", displayHour),
                            onIncrement = {
                                selectedHour = (selectedHour + 1) % 24
                            },
                            onDecrement = {
                                selectedHour = (selectedHour + 23) % 24
                            }
                        )

                        ReedText(
                            text = ":",
                            style = ReedTheme.typography.headlineLarge,
                            color = ReedTheme.colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )

                        TimeUnitStepper(
                            value = String.format(Locale.US, "%02d", selectedMinute),
                            onIncrement = {
                                selectedMinute = (selectedMinute + 1) % 60
                            },
                            onDecrement = {
                                selectedMinute = (selectedMinute + 59) % 60
                            }
                        )

                        if (!is24Hour) {
                            Spacer(modifier = Modifier.width(12.dp))
                            val isPm = selectedHour >= 12
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val amFallback = stringResource(R.string.settings_time_am)
                                val pmFallback = stringResource(R.string.settings_time_pm)
                                listOf(
                                    false to amPmLabels.getOrElse(0) { amFallback },
                                    true to amPmLabels.getOrElse(1) { pmFallback }
                                ).forEach { (pmFlag, label) ->
                                    val selected = isPm == pmFlag
                                    ReedSurface(
                                        onClick = {
                                            if (pmFlag && selectedHour < 12) {
                                                selectedHour += 12
                                            } else if (!pmFlag && selectedHour >= 12) {
                                                selectedHour -= 12
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) ReedTheme.colors.accentDark else ReedTheme.colors.background,
                                        border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                                        modifier = Modifier.reedMinTouchTarget()
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ReedText(
                                                text = label,
                                                style = ReedTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (selected) ReedTheme.colors.onAccentDark else ReedTheme.colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        ReedTextButton(
                            onClick = { timePickerMode = null },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier
                                .reedMinTouchTarget()
                                .testTag("time_picker_cancel_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.settings_time_picker_cancel),
                                style = ReedTheme.typography.labelLarge,
                                color = ReedTheme.colors.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        ReedTextButton(
                            onClick = {
                                if (isStartPicker) {
                                    viewModel.setReminderActiveWindow(
                                        startHour = selectedHour,
                                        startMinute = selectedMinute,
                                        endHour = reminderPrefs.windowEndHour,
                                        endMinute = reminderPrefs.windowEndMinute
                                    )
                                } else {
                                    viewModel.setReminderActiveWindow(
                                        startHour = reminderPrefs.windowStartHour,
                                        startMinute = reminderPrefs.windowStartMinute,
                                        endHour = selectedHour,
                                        endMinute = selectedMinute
                                    )
                                }
                                timePickerMode = null
                            },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier
                                .reedMinTouchTarget()
                                .testTag("time_picker_confirm_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.settings_time_picker_confirm),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.accentDark
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeUnitStepper(
    value: String,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ReedIconButton(onClick = onIncrement) {
            ReedIcon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = null,
                tint = ReedTheme.colors.textPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
        ReedSurface(
            shape = RoundedCornerShape(14.dp),
            color = ReedTheme.colors.background,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
            modifier = Modifier.width(72.dp)
        ) {
            ReedText(
                text = value,
                style = ReedTheme.typography.headlineLarge,
                color = ReedTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            )
        }
        ReedIconButton(onClick = onDecrement) {
            ReedIcon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = ReedTheme.colors.textPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun SettingsSectionGroup(
    title: String,
    headerTestTag: String? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ReedText(
            text = title,
            style = ReedTheme.typography.labelMedium.copy(
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = ReedTheme.colors.textSecondary,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .then(if (headerTestTag != null) Modifier.testTag(headerTestTag) else Modifier)
        )

        Spacer(modifier = Modifier.height(8.dp))

        ReedSurface(
            shape = RoundedCornerShape(16.dp),
            color = ReedTheme.colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun ApiKeySection(
    savedKey: String,
    showSavedFeedback: Boolean,
    saveError: Boolean,
    onClearSavedFeedback: () -> Unit,
    onSaveApiKey: (String) -> Unit
) {
    // Keep sensitive API keys strictly in memory; never serialize into savedInstanceState Bundle.
    var apiKeyInput by remember { mutableStateOf(savedKey) }
    var hasUserEdited by remember { mutableStateOf(false) }
    var isKeyVisible by remember { mutableStateOf(false) }

    LaunchedEffect(savedKey) {
        if (!hasUserEdited) {
            apiKeyInput = savedKey
        }
    }

    LaunchedEffect(showSavedFeedback) {
        if (showSavedFeedback) {
            hasUserEdited = false
        }
    }

    SettingsSectionGroup(
        title = stringResource(R.string.settings_ai_section)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            ReedText(
                text = stringResource(R.string.settings_ai_description),
                style = ReedTheme.typography.bodySmall,
                color = ReedTheme.colors.textSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedTextField(
                    value = apiKeyInput,
                    onValueChange = {
                        hasUserEdited = true
                        apiKeyInput = it
                        onClearSavedFeedback()
                    },
                    placeholder = {
                        ReedText(
                            text = stringResource(R.string.settings_api_key_placeholder),
                            style = ReedTheme.typography.bodyMedium,
                            color = ReedTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (isKeyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        ReedIconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                            ReedIcon(
                                imageVector = if (isKeyVisible) {
                                    ReedIcons.VisibilityOff
                                } else {
                                    ReedIcons.Visibility
                                },
                                contentDescription = if (isKeyVisible) {
                                    stringResource(R.string.settings_hide_api_key)
                                } else {
                                    stringResource(R.string.settings_show_api_key)
                                },
                                tint = ReedTheme.colors.textSecondary
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = ReedTheme.colors.background,
                    focusedBorderColor = ReedTheme.colors.borderStrong,
                    unfocusedBorderColor = ReedTheme.colors.borderStrong,
                    textColor = ReedTheme.colors.textPrimary,
                    cursorColor = ReedTheme.colors.accentDark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_api_key_input")
                )

                ReedButton(
                    onClick = {
                        onSaveApiKey(apiKeyInput)
                    },
                    shape = CircleShape,
                    containerColor = ReedTheme.colors.accentDark,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("save_api_key_btn")
                ) {
                    ReedText(
                        text = if (showSavedFeedback) {
                            stringResource(R.string.settings_api_key_saved_short)
                        } else {
                            stringResource(R.string.common_save)
                        },
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.onAccentDark,
                        maxLines = 1
                    )
                }
            }
            if (saveError) {
                Spacer(modifier = Modifier.height(8.dp))
                ReedText(
                    text = stringResource(R.string.settings_api_key_save_error),
                    style = ReedTheme.typography.bodySmall,
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier.testTag("settings_api_key_save_error")
                )
            }
        }
    }
}

@Composable
private fun LeaderboardAccountSection(
    isLeaderboardEnabled: Boolean,
    onToggleLeaderboard: (Boolean) -> Unit,
    authUser: LeaderboardAuthUser?,
    isAuthInProgress: Boolean,
    notice: LeaderboardNotice?,
    noticeDetail: String?,
    onSignInClick: () -> Unit,
    onSwitchAccountClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDismissNotice: () -> Unit
) {
    SettingsSectionGroup(
        title = stringResource(R.string.settings_leaderboard_section),
        headerTestTag = "settings_leaderboard_section"
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .reedMinTouchTarget()
                .clickable { onToggleLeaderboard(!isLeaderboardEnabled) }
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("leaderboard_enabled_row"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.settings_leaderboard_toggle_title),
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ReedTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                ReedText(
                    text = if (isLeaderboardEnabled) {
                        stringResource(R.string.settings_leaderboard_toggle_on)
                    } else {
                        stringResource(R.string.settings_leaderboard_toggle_off)
                    },
                    style = ReedTheme.typography.bodySmall,
                    color = ReedTheme.colors.textSecondary
                )
            }

            ReedSwitch(
                checked = isLeaderboardEnabled,
                onCheckedChange = onToggleLeaderboard,
                checkedThumbColor = ReedTheme.colors.onAccentDark,
                checkedTrackColor = ReedTheme.colors.accentDark,
                checkedBorderColor = ReedTheme.colors.accentDark,
                uncheckedThumbColor = ReedTheme.colors.textSecondary,
                uncheckedTrackColor = ReedTheme.colors.background,
                uncheckedBorderColor = ReedTheme.colors.textSecondary,
                modifier = Modifier.testTag("leaderboard_enabled_switch")
            )
        }

        ReedDivider(
            color = ReedTheme.colors.cardBorder,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            ReedText(
                text = stringResource(R.string.settings_leaderboard_account_title),
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReedTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            val accountLabel = authUser?.email?.takeIf { it.isNotBlank() }
                ?: authUser?.displayName?.takeIf { it.isNotBlank() }
            val statusText = when {
                authUser != null && accountLabel != null ->
                    stringResource(R.string.settings_leaderboard_status_signed_in, accountLabel)
                authUser != null ->
                    stringResource(R.string.settings_leaderboard_status_signed_in_generic)
                else ->
                    stringResource(R.string.settings_leaderboard_status_signed_out)
            }
            ReedText(
                text = statusText,
                style = ReedTheme.typography.bodySmall,
                color = ReedTheme.colors.textSecondary,
                modifier = Modifier.testTag("settings_leaderboard_account_status")
            )

            if (notice != null) {
                Spacer(modifier = Modifier.height(10.dp))
                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = ReedTheme.colors.background,
                    border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_leaderboard_notice")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            ReedText(
                                text = stringResource(notice.messageRes),
                                style = ReedTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = ReedTheme.colors.textPrimary
                            )
                            if (!noticeDetail.isNullOrBlank()) {
                                ReedText(
                                    text = noticeDetail,
                                    style = ReedTheme.typography.labelSmall,
                                    color = ReedTheme.colors.textSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("settings_leaderboard_notice_detail")
                                )
                            }
                        }
                        ReedIconButton(
                            onClick = onDismissNotice,
                            modifier = Modifier.size(48.dp)
                        ) {
                            ReedIcon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_cancel),
                                tint = ReedTheme.colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (authUser == null) {
                ReedButton(
                    onClick = onSignInClick,
                    enabled = !isAuthInProgress,
                    shape = CircleShape,
                    containerColor = ReedTheme.colors.accentDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_leaderboard_signin_btn")
                ) {
                    if (isAuthInProgress) {
                        ReedCircularProgressIndicator(
                            color = ReedTheme.colors.onAccentDark,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    ReedText(
                        text = stringResource(R.string.leaderboard_sign_in_google),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.onAccentDark
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReedSurface(
                        onClick = onSwitchAccountClick,
                        enabled = !isAuthInProgress,
                        shape = CircleShape,
                        color = ReedTheme.colors.background,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_leaderboard_switch_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.leaderboard_switch_account),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    ReedSurface(
                        onClick = onSignOutClick,
                        enabled = !isAuthInProgress,
                        shape = CircleShape,
                        color = ReedTheme.colors.background,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_leaderboard_signout_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.leaderboard_sign_out),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textPrimary,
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

private fun themeLabelRes(theme: AppTheme): Int = when (theme) {
    AppTheme.CRISP_CREAM -> R.string.settings_theme_crisp_cream
    AppTheme.WARM_CHARCOAL -> R.string.settings_theme_warm_charcoal
}

@Composable
private fun FlashcardsSettingsSection(
    settings: FlashcardStudySettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectDailyNewLimit: (Int) -> Unit,
    onSelectDesiredRetention: (Double) -> Unit
) {
    val colors = ReedTheme.colors
    val unlimitedLabel = stringResource(R.string.vocab_hub_settings_unlimited)
    val limitLabel = if (settings.dailyNewLimit == FlashcardStudySettings.UNLIMITED_NEW_LIMIT) {
        unlimitedLabel
    } else {
        settings.dailyNewLimit.toString()
    }
    val retentionPercent = (settings.desiredRetention * 100).toInt()
    val highlightFill = Color(0xFFDDD4C1)
    val highlightInk = Color(0xFF141210)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("settings_flashcards_section")
    ) {
        ReedSurface(
            onClick = onToggleExpanded,
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_flashcards_toggle")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        ReedText(
                            text = stringResource(R.string.settings_flashcards_section),
                            style = ReedTheme.typography.labelSmall.copy(
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ReedText(
                            text = stringResource(
                                R.string.settings_flashcards_summary,
                                limitLabel,
                                retentionPercent
                            ),
                            style = ReedTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    ReedIcon(
                        imageVector = if (expanded) {
                            Icons.Default.KeyboardArrowUp
                        } else {
                            Icons.Default.KeyboardArrowDown
                        },
                        contentDescription = stringResource(R.string.settings_flashcards_section),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = expanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ReedDivider(color = colors.cardBorder)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReedText(
                                text = stringResource(R.string.vocab_hub_settings_daily_new),
                                style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlashcardStudySettings.NEW_LIMIT_OPTIONS.forEach { option ->
                                    val selected = settings.dailyNewLimit == option
                                    val optionText = if (option == FlashcardStudySettings.UNLIMITED_NEW_LIMIT) {
                                        unlimitedLabel
                                    } else {
                                        option.toString()
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clickable(
                                                role = Role.Button,
                                                onClick = { onSelectDailyNewLimit(option) }
                                            )
                                            .testTag("settings_flashcards_new_limit_$option")
                                    ) {
                                        ReedSurface(
                                            shape = CircleShape,
                                            color = if (selected) highlightFill else colors.background,
                                            border = if (selected) null else BorderStroke(1.dp, colors.cardBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                                ReedText(
                                                    text = optionText,
                                                    style = ReedTheme.typography.labelMedium.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = if (selected) highlightInk else colors.textSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReedText(
                                text = stringResource(R.string.vocab_hub_settings_retention),
                                style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlashcardStudySettings.RETENTION_OPTIONS.forEach { option ->
                                    val selected = kotlin.math.abs(settings.desiredRetention - option) < 0.01
                                    val pct = (option * 100).toInt()
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clickable(
                                                role = Role.Button,
                                                onClick = { onSelectDesiredRetention(option) }
                                            )
                                            .testTag("settings_flashcards_retention_$pct")
                                    ) {
                                        ReedSurface(
                                            shape = CircleShape,
                                            color = if (selected) highlightFill else colors.background,
                                            border = if (selected) null else BorderStroke(1.dp, colors.cardBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                                ReedText(
                                                    text = "$pct%",
                                                    style = ReedTheme.typography.labelMedium.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = if (selected) highlightInk else colors.textSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            ReedText(
                                text = stringResource(R.string.vocab_hub_settings_retention_hint),
                                style = ReedTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}


