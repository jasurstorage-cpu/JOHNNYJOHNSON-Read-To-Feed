package com.example.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.TopikLevel
import com.example.ui.cookies.CookieJarViewModel
import com.example.ui.create.CreateReadingError
import com.example.ui.create.CreateReadingUiState
import com.example.ui.create.CreateReadingViewModel
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

private val TV_QUICK_TOPICS = listOf(
    "한국의 카페 문화와 변화",
    "디지털 시대의 독서 습관",
    "서울의 대중교통 이용 문화",
    "환경 보호와 일회용품 줄이기",
    "전통 시장과 현대 소비생활",
    "재택근무가 일상에 미친 영향"
)

/**
 * Remote-friendly 10-foot Android TV Create Reading screen.
 * Offers curated Korean topics so TV users can generate readings with zero typing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvCreateReadingScreen(
    viewModel: CreateReadingViewModel,
    onBackClick: () -> Unit,
    onGeneratedSuccess: (String) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    var showTopicDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_create_reading_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_start_new_reading),
            subtitle = "Queue: ${state.offlineQueueCount}/${state.maxQueueSize}",
            onBackClick = onBackClick
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.58f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.tv_quick_topics),
                    style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = tvPalette.gold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TV_QUICK_TOPICS.forEach { topic ->
                        TvChip(
                            label = topic,
                            selected = state.topic == topic,
                            onClick = { viewModel.onTopicChange(topic) }
                        )
                    }
                }
                TvActionButton(
                    label = if (state.topic.isBlank()) {
                        stringResource(R.string.tv_topic_dialog_title)
                    } else {
                        "“${state.topic}”"
                    },
                    isPrimary = false,
                    onClick = { showTopicDialog = true }
                )

                ReedText(
                    text = stringResource(R.string.create_level_label),
                    style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = tvPalette.gold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TopikLevel.entries.forEach { level ->
                        TvChip(
                            label = level.displayName,
                            selected = state.selectedLevel == level,
                            onClick = { viewModel.onLevelSelected(level) }
                        )
                    }
                }

                ReedText(
                    text = "Pack Size",
                    style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = tvPalette.gold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CreateReadingUiState.ALLOWED_PACK_SIZES.forEach { size ->
                        TvChip(
                            label = "$size×",
                            selected = state.selectedPackSize == size,
                            onClick = { viewModel.onPackSizeSelected(size) }
                        )
                    }
                }
            }

            // Right Action Card
            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .background(tvPalette.panelSurface, RoundedCornerShape(metrics.cardRadius))
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(metrics.cardRadius))
                    .padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.isMissingApiKey) {
                    ReedText(
                        text = stringResource(R.string.tv_api_key_status_missing),
                        style = ReedTheme.typography.titleMedium,
                        color = tvPalette.gold
                    )
                    TvActionButton(
                        label = stringResource(R.string.tv_open_settings),
                        onClick = onNavigateToSettings,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                state.error?.let { err ->
                    val errText = when (err) {
                        CreateReadingError.MissingApiKey -> stringResource(R.string.tv_api_key_status_missing)
                        CreateReadingError.Timeout -> "Request timed out. Please try again."
                        CreateReadingError.OfflineOrNetwork -> "No connection. Check TV network."
                        is CreateReadingError.HttpFailure -> "API error (${err.statusCode})"
                        is CreateReadingError.GenerationFailed -> err.detail ?: "Generation failed."
                    }
                    ReedText(
                        text = errText,
                        style = ReedTheme.typography.bodyMedium,
                        color = tvPalette.wrong
                    )
                }

                if (state.isGenerating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ReedCircularProgressIndicator(color = tvPalette.gold, strokeWidth = 3.dp)
                        ReedText(
                            text = "${state.batchCurrentIndex}/${state.batchTotalCount}",
                            style = ReedTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    TvActionButton(
                        label = stringResource(R.string.common_cancel),
                        isPrimary = false,
                        onClick = viewModel::cancelGeneration,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    TvActionButton(
                        label = stringResource(R.string.tv_start_new_reading),
                        isPrimary = true,
                        onClick = { viewModel.generateReading(onGeneratedSuccess) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tv_generate_reading_btn")
                    )
                }
            }
        }
    }

    if (showTopicDialog) {
        TvTextInputDialog(
            title = stringResource(R.string.tv_topic_dialog_title),
            initialValue = state.topic,
            placeholder = stringResource(R.string.tv_topic_placeholder),
            confirmLabel = stringResource(R.string.common_save),
            onConfirm = { topic ->
                viewModel.onTopicChange(topic)
                showTopicDialog = false
            },
            onDismiss = { showTopicDialog = false }
        )
    }
}

@Composable
fun TvOnboardingWelcomeScreen(onStartClick: () -> Unit) {
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val startFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { startFocus.requestFocus() } }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(56.dp)
            .testTag("tv_onboarding_welcome"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(48.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_reed_rabbit),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(180.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ReedText(
                text = stringResource(R.string.tv_brand_badge),
                style = ReedTheme.typography.labelLarge.copy(letterSpacing = 1.5.sp),
                color = tvPalette.gold
            )
            ReedText(
                text = stringResource(R.string.app_name),
                style = ReedTheme.typography.headlineLarge.copy(fontSize = 44.sp),
                color = colors.textPrimary
            )
            ReedText(
                text = "Read Korean TOPIK II passages comfortably on your TV with D-pad navigation.",
                style = ReedTheme.typography.bodyLarge.copy(fontSize = 20.sp),
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            TvActionButton(
                label = stringResource(R.string.tv_next),
                focusRequester = startFocus,
                onClick = onStartClick,
                modifier = Modifier.testTag("tv_onboarding_start_btn")
            )
        }
    }
}

@Composable
fun TvOnboardingLanguageScreen(
    selectedLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onContinueClick: () -> Unit,
    onBackClick: () -> Unit
) {
    val colors = ReedTheme.colors
    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ReedText(
            text = "Choose language / Выбери язык",
            style = ReedTheme.typography.headlineMedium,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvChip(
                label = "English",
                selected = selectedLanguage == AppLanguage.ENGLISH,
                onClick = { onLanguageSelected(AppLanguage.ENGLISH) }
            )
            TvChip(
                label = "Русский",
                selected = selectedLanguage == AppLanguage.RUSSIAN,
                onClick = { onLanguageSelected(AppLanguage.RUSSIAN) }
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TvActionButton(label = stringResource(R.string.common_back), isPrimary = false, onClick = onBackClick)
            TvActionButton(label = stringResource(R.string.tv_next), onClick = onContinueClick)
        }
    }
}

@Composable
fun TvOnboardingApiKeyScreen(
    initialApiKey: String,
    onBackClick: () -> Unit,
    onSaveAndContinue: (String) -> Unit,
    onSkipClick: () -> Unit
) {
    val colors = ReedTheme.colors
    var showKeyDialog by remember { mutableStateOf(false) }
    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ReedText(
            text = stringResource(R.string.tv_settings_cat_api),
            style = ReedTheme.typography.headlineMedium,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(10.dp))
        ReedText(
            text = stringResource(R.string.tv_api_key_dialog_hint),
            style = ReedTheme.typography.bodyLarge,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 680.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TvActionButton(label = stringResource(R.string.common_back), isPrimary = false, onClick = onBackClick)
            TvActionButton(
                label = stringResource(R.string.tv_edit_api_key),
                onClick = { showKeyDialog = true }
            )
            TvActionButton(
                label = stringResource(R.string.tv_done_home),
                isPrimary = false,
                onClick = onSkipClick
            )
        }
    }

    if (showKeyDialog) {
        TvTextInputDialog(
            title = stringResource(R.string.tv_settings_cat_api),
            subtitle = stringResource(R.string.tv_api_key_dialog_hint),
            initialValue = initialApiKey,
            placeholder = "AIza...",
            isSecret = true,
            confirmLabel = stringResource(R.string.common_save),
            onConfirm = { key ->
                showKeyDialog = false
                onSaveAndContinue(key)
            },
            onDismiss = { showKeyDialog = false }
        )
    }
}

@Composable
fun TvCookieJarScreen(
    viewModel: CookieJarViewModel,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit,
    showLeaderboardButton: Boolean,
    onLeaderboardClick: () -> Unit
) {
    val progress by viewModel.uiState.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors

    LaunchedEffect(Unit) { viewModel.refreshStaleStats() }
    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_cookie_jar_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_cookies_label),
            onBackClick = onBackClick,
            trailing = {
                if (showLeaderboardButton) {
                    TvActionButton(
                        label = stringResource(R.string.tv_nav_leaderboard),
                        isPrimary = false,
                        height = 42.dp,
                        onClick = onLeaderboardClick
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.tv_nav_settings),
                    isPrimary = false,
                    height = 42.dp,
                    onClick = onSettingsClick
                )
            }
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(tvPalette.panelSurface)
                    .border(1.dp, tvPalette.gold.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .padding(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(
                        id = when (progress.stage.index) {
                            0 -> R.drawable.ic_bunny_stage_1
                            1 -> R.drawable.ic_bunny_stage_2
                            2 -> R.drawable.ic_bunny_stage_3
                            3 -> R.drawable.ic_bunny_stage_4
                            else -> R.drawable.ic_bunny_stage_5
                        }
                    ),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier.size(180.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvStatTile(
                        label = stringResource(R.string.tv_cookies_label),
                        value = progress.totalCookies.toString(),
                        sublabel = "Weekly ${progress.weeklyCookies}/${progress.weeklyTarget}",
                        modifier = Modifier.weight(1f)
                    )
                    TvStatTile(
                        label = stringResource(R.string.tv_streak_label),
                        value = "${progress.currentStreakDays}d",
                        sublabel = "Best ${progress.bestStreakDays}d",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvStatTile(
                        label = "Articles read",
                        value = progress.articlesReadCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    TvStatTile(
                        label = "Golden Carrots",
                        value = progress.goldenCarrotsCount.toString(),
                        sublabel = "Spare ${progress.spareCarrotsCount}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun TvAboutScreen(onBackClick: () -> Unit) {
    val colors = ReedTheme.colors
    val tvPalette = rememberTvPalette()
    val metrics = rememberTvUiMetrics()
    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_about_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.about_title),
            onBackClick = onBackClick
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal, vertical = 24.dp)
                .background(tvPalette.panelSurface, RoundedCornerShape(metrics.cardRadius))
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(metrics.cardRadius))
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ReedText(
                text = stringResource(R.string.app_name),
                style = ReedTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            ReedText(
                text = "v${BuildConfig.VERSION_NAME} · ${stringResource(R.string.tv_tv_edition_info)}",
                style = ReedTheme.typography.titleSmall,
                color = tvPalette.gold
            )
            ReedText(
                text = "Shared Kotlin codebase for Android smartphones, tablets, Android TV, and Google TV. All reading progress, flashcards, and exam history use the exact same database and FSRS-7 algorithm.",
                style = ReedTheme.typography.bodyLarge,
                color = colors.textSecondary
            )
        }
    }
}
