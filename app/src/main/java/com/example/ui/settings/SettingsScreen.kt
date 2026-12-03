package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.data.local.ThemeMode
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedSwitch
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget
import java.text.DateFormat as JavaDateFormat
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val savedKey by viewModel.savedApiKey.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isReducedMotion by viewModel.reducedMotion.collectAsStateWithLifecycle()
    val isWinterSnowEnabled by viewModel.winterSnowEnabled.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val reminderPrefs by viewModel.reminderPreferences.collectAsStateWithLifecycle()
    val showSavedFeedback by viewModel.showSavedFeedback.collectAsStateWithLifecycle()

    val isSystemDark = isSystemInDarkTheme()
    val isDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    var apiKeyInput by remember { mutableStateOf("") }
    var isKeyVisible by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var showPermissionDeniedHint by remember { mutableStateOf(false) }
    var showTimePickerDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) {
            showPermissionDeniedHint = false
            viewModel.setNotificationsEnabled(true)
        } else {
            showPermissionDeniedHint = true
            viewModel.setNotificationsEnabled(false)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val grantedNow = NotificationHelper.hasNotificationPermission(context)
        hasNotificationPermission = grantedNow
        if (grantedNow) {
            showPermissionDeniedHint = false
        }
    }

    val toggleNotifications: (Boolean) -> Unit = { wantEnabled ->
        if (!wantEnabled) {
            showPermissionDeniedHint = false
            viewModel.setNotificationsEnabled(false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasRuntimeNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!NotificationHelper.areSystemNotificationsEnabled(context)) {
            hasNotificationPermission = false
            showPermissionDeniedHint = true
            viewModel.setNotificationsEnabled(false)
        } else {
            hasNotificationPermission = true
            showPermissionDeniedHint = false
            viewModel.setNotificationsEnabled(true)
        }
    }

    val formattedReminderTime = remember(reminderPrefs.hour, reminderPrefs.minute, appLanguage) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, reminderPrefs.hour)
            set(Calendar.MINUTE, reminderPrefs.minute)
            set(Calendar.SECOND, 0)
        }
        JavaDateFormat.getTimeInstance(
            JavaDateFormat.SHORT,
            Locale.forLanguageTag(appLanguage.tag)
        ).format(cal.time)
    }

    LaunchedEffect(savedKey) {
        if (apiKeyInput.isEmpty() && savedKey.isNotEmpty()) {
            apiKeyInput = savedKey
        }
    }

    BackHandler {
        onBackClick()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
        }

        ReedText(
            text = stringResource(R.string.settings_title),
            style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                ReedTheme.typography.headlineLarge
            } else {
                ReedTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    letterSpacing = (-0.8).sp
                )
            },
            color = ReedTheme.colors.textPrimary,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 4.dp)
                .testTag("settings_screen_title")
        )

        Spacer(modifier = Modifier.height(12.dp))
        ReedDivider(color = ReedTheme.colors.borderStrong)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            ReedText(
                text = stringResource(R.string.settings_appearance_section),
                style = ReedTheme.typography.labelMedium.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReedTheme.colors.textSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))

            ReedSurface(
                shape = RoundedCornerShape(20.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .reedMinTouchTarget()
                        .clickable { viewModel.setDarkTheme(!isDarkTheme) }
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .testTag("dark_theme_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 16.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.settings_dark_theme),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val subtitle = when (themeMode) {
                            ThemeMode.SYSTEM -> stringResource(R.string.settings_dark_theme_system)
                            ThemeMode.DARK -> stringResource(R.string.settings_dark_theme_on)
                            ThemeMode.LIGHT -> stringResource(R.string.settings_dark_theme_off)
                        }
                        ReedText(
                            text = subtitle,
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textSecondary
                        )
                    }

                    ReedSwitch(
                        checked = isDarkTheme,
                        onCheckedChange = { enabled ->
                            viewModel.setDarkTheme(enabled)
                        },
                        checkedThumbColor = ReedTheme.colors.onAccentDark,
                        checkedTrackColor = ReedTheme.colors.accentDark,
                        checkedBorderColor = ReedTheme.colors.accentDark,
                        uncheckedThumbColor = ReedTheme.colors.textSecondary,
                        uncheckedTrackColor = ReedTheme.colors.background,
                        uncheckedBorderColor = ReedTheme.colors.textSecondary,
                        modifier = Modifier.testTag("dark_theme_switch")
                    )
                }
            }

            if (themeMode != ThemeMode.SYSTEM) {
                ReedTextButton(
                    onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .reedMinTouchTarget()
                        .testTag("use_system_theme_btn")
                ) {
                    ReedText(
                        text = stringResource(R.string.settings_use_system_theme),
                        style = ReedTheme.typography.labelMedium,
                        color = ReedTheme.colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            ReedSurface(
                shape = RoundedCornerShape(20.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .reedMinTouchTarget()
                        .clickable { viewModel.setReducedMotion(!isReducedMotion) }
                        .padding(horizontal = 20.dp, vertical = 14.dp)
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

            Spacer(modifier = Modifier.height(12.dp))

            ReedSurface(
                shape = RoundedCornerShape(20.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .reedMinTouchTarget()
                        .clickable { viewModel.setWinterSnowEnabled(!isWinterSnowEnabled) }
                        .padding(horizontal = 20.dp, vertical = 14.dp)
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
                            color = ReedTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val snowSubtitle = when {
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
                        checked = isWinterSnowEnabled,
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
            }

            Spacer(modifier = Modifier.height(24.dp))
            ReedDivider(color = ReedTheme.colors.borderStrong)
            Spacer(modifier = Modifier.height(24.dp))

            ReedText(
                text = stringResource(R.string.settings_language_section),
                style = ReedTheme.typography.labelMedium.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReedTheme.colors.textSecondary,
                modifier = Modifier.testTag("languages_section")
            )

            Spacer(modifier = Modifier.height(12.dp))

            ReedSurface(
                shape = RoundedCornerShape(20.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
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

                    Spacer(modifier = Modifier.height(14.dp))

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
                                    null
                                } else {
                                    BorderStroke(1.dp, ReedTheme.colors.borderStrong)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .reedMinTouchTarget()
                                    .testTag("language_option_${language.tag}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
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
            }

            Spacer(modifier = Modifier.height(24.dp))
            ReedDivider(color = ReedTheme.colors.borderStrong)
            Spacer(modifier = Modifier.height(24.dp))

            ReedText(
                text = stringResource(R.string.settings_notifications_section),
                style = ReedTheme.typography.labelMedium.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReedTheme.colors.textSecondary,
                modifier = Modifier.testTag("notifications_section")
            )

            Spacer(modifier = Modifier.height(12.dp))

            ReedSurface(
                shape = RoundedCornerShape(20.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .reedMinTouchTarget()
                            .clickable { toggleNotifications(!reminderPrefs.enabled) }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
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
                                !reminderPrefs.enabled && !showPermissionDeniedHint ->
                                    stringResource(R.string.settings_daily_reminders_off)
                                !hasNotificationPermission ->
                                    stringResource(R.string.settings_daily_reminders_permission_required)
                                reminderPrefs.isPausedDueToInactivity ->
                                    stringResource(R.string.settings_daily_reminders_paused)
                                reminderPrefs.ignoredCount > 0 -> {
                                    val intervalDays = ReminderPolicy.currentIntervalDays(reminderPrefs.ignoredCount)
                                    pluralStringResource(
                                        R.plurals.settings_daily_reminders_backoff,
                                        intervalDays,
                                        intervalDays,
                                        formattedReminderTime
                                    )
                                }
                                else ->
                                    stringResource(R.string.settings_daily_reminders_active, formattedReminderTime)
                            }
                            ReedText(
                                text = reminderStatusText,
                                style = ReedTheme.typography.bodySmall,
                                color = ReedTheme.colors.textSecondary,
                                modifier = Modifier.testTag("daily_notifications_status")
                            )
                        }

                        ReedSwitch(
                            checked = reminderPrefs.enabled && hasNotificationPermission,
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

                    if (showPermissionDeniedHint || (reminderPrefs.enabled && !hasNotificationPermission)) {
                        ReedDivider(color = ReedTheme.colors.borderStrong)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.settings_permission_denied_hint),
                                style = ReedTheme.typography.bodySmall,
                                color = ReedTheme.colors.textSecondary
                            )
                            ReedTextButton(
                                onClick = {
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

                    ReedDivider(color = ReedTheme.colors.borderStrong)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .reedMinTouchTarget()
                            .clickable { showTimePickerDialog = true }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("notification_time_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReedIcon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = ReedTheme.colors.textSecondary,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .size(20.dp)
                            )
                            Column {
                                ReedText(
                                    text = stringResource(R.string.settings_reminder_time_title),
                                    style = ReedTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ReedTheme.colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                ReedText(
                                    text = stringResource(R.string.settings_reminder_time_subtitle),
                                    style = ReedTheme.typography.bodySmall,
                                    color = ReedTheme.colors.textSecondary
                                )
                            }
                        }

                        ReedSurface(
                            shape = CircleShape,
                            color = ReedTheme.colors.background,
                            border = BorderStroke(1.dp, ReedTheme.colors.borderStrong)
                        ) {
                            ReedText(
                                text = formattedReminderTime,
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textPrimary,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("notification_time_value")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            ReedDivider(color = ReedTheme.colors.borderStrong)
            Spacer(modifier = Modifier.height(24.dp))

            ReedText(
                text = stringResource(R.string.settings_ai_section),
                style = ReedTheme.typography.labelMedium.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReedTheme.colors.textSecondary
            )

            Spacer(modifier = Modifier.height(8.dp))

            ReedText(
                text = stringResource(R.string.settings_ai_description),
                style = ReedTheme.typography.bodyMedium,
                color = ReedTheme.colors.textPrimary
            )

            Spacer(modifier = Modifier.height(16.dp))

            ReedTextField(
                value = apiKeyInput,
                onValueChange = {
                    apiKeyInput = it
                    viewModel.clearSavedFeedback()
                },
                placeholder = {
                    ReedText(
                        text = stringResource(R.string.settings_api_key_placeholder),
                        style = ReedTheme.typography.bodyLarge,
                        color = ReedTheme.colors.textSecondary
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
                                Icons.Default.VisibilityOff
                            } else {
                                Icons.Default.Visibility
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
                shape = RoundedCornerShape(20.dp),
                containerColor = ReedTheme.colors.surface,
                focusedBorderColor = ReedTheme.colors.accentDark,
                unfocusedBorderColor = ReedTheme.colors.borderStrong,
                textColor = ReedTheme.colors.textPrimary,
                cursorColor = ReedTheme.colors.accentDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_api_key_input")
            )

            Spacer(modifier = Modifier.height(20.dp))

            ReedButton(
                onClick = { viewModel.saveApiKey(apiKeyInput) },
                shape = CircleShape,
                containerColor = ReedTheme.colors.accentDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("save_api_key_btn")
            ) {
                ReedText(
                    text = if (showSavedFeedback) {
                        stringResource(R.string.settings_api_key_saved)
                    } else {
                        stringResource(R.string.settings_save_api_key)
                    },
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ReedTheme.colors.onAccentDark
                )
            }
        }
    }

    if (showTimePickerDialog) {
        val is24Hour = DateFormat.is24HourFormat(context)
        var selectedHour by remember(reminderPrefs.hour) {
            mutableIntStateOf(reminderPrefs.hour.coerceIn(0, 23))
        }
        var selectedMinute by remember(reminderPrefs.minute) {
            mutableIntStateOf(reminderPrefs.minute.coerceIn(0, 59))
        }
        val amPmLabels = remember(appLanguage) {
            DateFormatSymbols.getInstance(Locale.forLanguageTag(appLanguage.tag)).amPmStrings
        }

        Dialog(
            onDismissRequest = { showTimePickerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            ReedSurface(
                shape = RoundedCornerShape(28.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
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
                        text = stringResource(R.string.settings_time_picker_title),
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
                            style = ReedTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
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
                                listOf(false to amPmLabels[0], true to amPmLabels[1]).forEach { (pmFlag, label) ->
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
                            onClick = { showTimePickerDialog = false },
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
                                viewModel.setReminderTime(selectedHour, selectedMinute)
                                showTimePickerDialog = false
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
            border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
            modifier = Modifier.width(72.dp)
        ) {
            ReedText(
                text = value,
                style = ReedTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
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
