package com.example.ui.cookies

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Settings
import com.example.ui.theme.ReedIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.RabbitGrowthStage
import com.example.domain.model.StageGateLevel
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import androidx.compose.foundation.layout.offset
import com.example.ui.navigation.FastOutSmoothEasing
import com.example.ui.theme.FestiveTinyStar
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.isNewYearDecorEnabled

@Composable
fun BunnysCookieJarScreen(
    viewModel: CookieJarViewModel,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit,
    showLeaderboardButton: Boolean = false,
    onLeaderboardClick: () -> Unit = {}
) {
    val summary by viewModel.uiState.collectAsStateWithLifecycle()
    val reducedMotion = LocalReducedMotion.current
    val language = LocalAppLanguage.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshStaleStats()
    }

    var hasInitializedRing by remember { mutableStateOf(false) }
    var displayedStageIndex by remember { mutableIntStateOf(summary.stage.index) }
    var previewStageIndex by remember { mutableStateOf<Int?>(null) }
    var ringTargetProgress by remember {
        mutableFloatStateOf(if (reducedMotion) summary.stageProgress.coerceIn(0f, 1f) else 0f)
    }
    var ringSnapInstant by remember { mutableStateOf(false) }

    val latestSummary by rememberUpdatedState(summary)

    var isScreenStarted by remember { mutableStateOf(true) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        isScreenStarted = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        isScreenStarted = false
        displayedStageIndex = latestSummary.stage.index
        ringSnapInstant = true
        ringTargetProgress = latestSummary.stageProgress.coerceIn(0f, 1f)
    }

    LaunchedEffect(reducedMotion, isScreenStarted) {
        if (!isScreenStarted) return@LaunchedEffect
        try {
            snapshotFlow {
                latestSummary.stage.index to latestSummary.stageProgress.coerceIn(0f, 1f)
            }
                .distinctUntilChanged()
                .collect { (initialStageIndex, initialProgress) ->
                    if (!hasInitializedRing) {
                        displayedStageIndex = initialStageIndex
                        hasInitializedRing = true
                        if (reducedMotion) {
                            ringSnapInstant = true
                            ringTargetProgress = initialProgress
                            delay(16L)
                            ringSnapInstant = false
                        } else {
                            ringSnapInstant = true
                            ringTargetProgress = 0f
                            delay(120L)
                            ringSnapInstant = false
                            ringTargetProgress = latestSummary.stageProgress.coerceIn(0f, 1f)
                        }
                        return@collect
                    }

                    val targetStageIndex = latestSummary.stage.index
                    if (targetStageIndex > displayedStageIndex) {
                        if (reducedMotion || !isScreenStarted) {
                            displayedStageIndex = latestSummary.stage.index
                            ringSnapInstant = true
                            ringTargetProgress = latestSummary.stageProgress.coerceIn(0f, 1f)
                        } else {
                            while (displayedStageIndex < latestSummary.stage.index && isScreenStarted) {
                                ringSnapInstant = false
                                ringTargetProgress = 1f
                                delay(1220L)
                                if (!isScreenStarted) break
                                displayedStageIndex += 1
                                ringSnapInstant = true
                                ringTargetProgress = 0f
                                delay(32L)
                            }
                            displayedStageIndex = latestSummary.stage.index
                            ringSnapInstant = !isScreenStarted
                            ringTargetProgress = latestSummary.stageProgress.coerceIn(0f, 1f)
                        }
                    } else {
                        displayedStageIndex = targetStageIndex
                        ringSnapInstant = reducedMotion
                        ringTargetProgress = latestSummary.stageProgress.coerceIn(0f, 1f)
                    }
                }
        } finally {
            ringSnapInstant = false
        }
    }

    val animatedRingProgress: State<Float> = animateFloatAsState(
        targetValue = ringTargetProgress.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion || ringSnapInstant) {
            snap()
        } else {
            tween(durationMillis = 1200, easing = FastOutSmoothEasing)
        },
        label = "cookie_jar_hero_ring"
    )

    val displayedTotalCookies = summary.totalCookies
    val displayedArticlesRead = summary.articlesReadCount

    BackHandler(onBack = onBackClick)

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
        ) {
            FestiveTopGarland()
            CookieJarTopBar(
                onBackClick = onBackClick,
                onSettingsClick = onSettingsClick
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
                val effectiveStageIndex = previewStageIndex ?: displayedStageIndex
                val displayedStage = remember(effectiveStageIndex, summary.stage) {
                    RabbitGrowthStage.entries.firstOrNull { it.index == effectiveStageIndex }
                        ?: summary.stage
                }
                CookieJarHeroSection(
                    summary = summary,
                    displayedStage = displayedStage,
                    language = language,
                    animatedRingProgress = animatedRingProgress
                )

                if (showLeaderboardButton) {
                    Spacer(modifier = Modifier.height(14.dp))
                    ReedSurface(
                        onClick = onLeaderboardClick,
                        shape = CircleShape,
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .defaultMinSize(minWidth = 148.dp, minHeight = 48.dp)
                            .testTag("cookie_jar_leaderboard_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            ReedIcon(
                                imageVector = ReedIcons.EmojiEvents,
                                contentDescription = null,
                                tint = ReedTheme.colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            ReedText(
                                text = stringResource(R.string.cookie_jar_leaderboard_cta),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                CookieJarStatsGrid(
                    summary = summary,
                    language = language,
                    displayedTotalCookies = displayedTotalCookies,
                    displayedArticlesRead = displayedArticlesRead
                )

                Spacer(modifier = Modifier.height(24.dp))

                StageLadderSection(
                    realActiveStage = summary.stage,
                    previewStageIndex = previewStageIndex,
                    onStageClick = { stage ->
                        previewStageIndex = if (stage.index == summary.stage.index || stage.index == previewStageIndex) {
                            null
                        } else {
                            stage.index
                        }
                    }
                )

                Spacer(modifier = Modifier.height(22.dp))

                HowItWorksCard()

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
    }
}

@Composable
private fun CookieJarTopBar(
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit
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
                .testTag("cookie_jar_back_btn")
        ) {
            ReedIcon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = ReedTheme.colors.textPrimary
            )
        }

        ReedText(
            text = stringResource(R.string.cookie_jar_title),
            style = ReedTheme.typography.headlineSmall,
            color = ReedTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .testTag("cookie_jar_title")
        )

        ReedIconButton(
            onClick = onSettingsClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("cookie_jar_settings_btn")
        ) {
            Box {
                ReedIcon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.home_menu_settings),
                    tint = ReedTheme.colors.textPrimary
                )
                FestiveTinyStar(
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-4).dp)
                        .size(9.dp)
                )
            }
        }
    }
}

@Composable
private fun CookieJarHeroSection(
    summary: StudyProgressSummary,
    displayedStage: RabbitGrowthStage,
    language: AppLanguage,
    animatedRingProgress: State<Float>
) {
    val bunnyColor = ReedTheme.colors.accentDark
    val ringColor = if (isNewYearDecorEnabled()) festiveGoldColor() else bunnyColor
    val trackColor = remember(ringColor) { ringColor.copy(alpha = 0.20f) }
    val bunnyTint = remember(bunnyColor) { ColorFilter.tint(bunnyColor) }
    val stageTitle = stringResource(stageFullLabelRes(displayedStage))
    val safeTotalCookies = summary.totalCookies.coerceAtLeast(0)
    val stageEnd = displayedStage.endCookies
    val stageCookieProgressText = if (summary.isStageGated || (stageEnd != null && safeTotalCookies > stageEnd)) {
        val gateLevel = summary.nextGateLevel ?: when (displayedStage) {
            RabbitGrowthStage.STAGE_4_MARGIN_SAGE -> StageGateLevel.TOPIK_5_6
            else -> StageGateLevel.TOPIK_4_PLUS
        }
        val gateTag = when (gateLevel) {
            StageGateLevel.TOPIK_4_PLUS -> "4급+"
            StageGateLevel.TOPIK_5_6 -> "5–6급"
        }
        pluralStringResource(
            R.plurals.cookie_jar_stage_progress_gated,
            safeTotalCookies,
            safeTotalCookies,
            gateTag
        )
    } else {
        val targetCount = stageEnd ?: RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST.startCookies
        val targetText = stageEnd?.toString()
            ?: "${RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST.startCookies}+"
        pluralStringResource(
            R.plurals.cookie_jar_stage_progress_cookies,
            targetCount,
            safeTotalCookies,
            targetText
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(134.dp)
        ) {
            ReedSurface(
                shape = CircleShape,
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.borderSubtle),
                modifier = Modifier.size(116.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Image(
                        painter = painterResource(stageDrawableRes(displayedStage)),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        colorFilter = bunnyTint,
                        modifier = Modifier
                            .size(84.dp)
                            .testTag("cookie_jar_stage_illustration_${displayedStage.index + 1}")
                    )
                }
            }

            val density = LocalDensity.current
            val ringStroke = remember(density) {
                Stroke(width = with(density) { 3.dp.toPx() }, cap = StrokeCap.Round)
            }

            Canvas(
                modifier = Modifier
                    .size(132.dp)
                    .testTag("cookie_jar_hero_ring")
            ) {
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = ringStroke
                )
                val progress = animatedRingProgress.value.coerceIn(0f, 1f)
                if (progress > 0f) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = ringStroke
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        ReedText(
            text = stageTitle,
            style = ReedTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold
            ),
            color = ReedTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("cookie_jar_stage_label")
        )

        Spacer(modifier = Modifier.height(4.dp))

        ReedText(
            text = stageCookieProgressText,
            style = ReedTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium
            ),
            color = ReedTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("cookie_jar_stage_progress_label")
        )

        if (summary.goldenCarrotsCount > 0 || summary.spareCarrotsCount > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (summary.goldenCarrotsCount > 0) {
                    ReedSurface(
                        shape = CircleShape,
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier.testTag("cookie_jar_golden_carrots")
                    ) {
                        ReedText(
                            text = stringResource(
                                R.string.cookie_jar_golden_carrots,
                                summary.goldenCarrotsCount
                            ),
                            style = ReedTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }
                if (summary.spareCarrotsCount > 0) {
                    ReedSurface(
                        shape = CircleShape,
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier.testTag("cookie_jar_spare_carrots")
                    ) {
                        ReedText(
                            text = stringResource(
                                R.string.cookie_jar_spare_carrots,
                                summary.spareCarrotsCount
                            ),
                            style = ReedTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = ReedTheme.colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        if (summary.isStageGated && summary.nextGateLevel != null && summary.remainingGateArticles > 0) {
            val gateHintRes = when (summary.nextGateLevel) {
                StageGateLevel.TOPIK_4_PLUS -> R.string.cookie_jar_gate_hint_4plus
                StageGateLevel.TOPIK_5_6 -> R.string.cookie_jar_gate_hint_56
            }
            Spacer(modifier = Modifier.height(12.dp))
            ReedSurface(
                shape = RoundedCornerShape(12.dp),
                color = ReedTheme.colors.surfaceSoft,
                border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cookie_jar_gate_hint")
            ) {
                ReedText(
                    text = stringResource(gateHintRes, summary.remainingGateArticles),
                    style = ReedTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = ReedTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun CookieJarStatsGrid(
    summary: StudyProgressSummary,
    language: AppLanguage,
    displayedTotalCookies: Int = summary.totalCookies,
    displayedArticlesRead: Int = summary.articlesReadCount
) {
    val studyTimeFormatted = remember(summary.totalStudySeconds, language) {
        StudyProgressCalculator.formatDuration(summary.totalStudySeconds, language)
    }
    val bestStreakFormatted = pluralStringResource(
        R.plurals.home_streak_days,
        summary.bestStreakDays,
        summary.bestStreakDays
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StatTile(
                label = stringResource(R.string.cookie_jar_stat_total_cookies),
                value = displayedTotalCookies.toString(),
                valueTestTag = "stat_total_cookies",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = stringResource(R.string.cookie_jar_stat_study_time),
                value = studyTimeFormatted,
                valueTestTag = "stat_study_time",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StatTile(
                label = stringResource(R.string.cookie_jar_stat_articles_read),
                value = displayedArticlesRead.toString(),
                valueTestTag = "stat_articles_read",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = stringResource(R.string.cookie_jar_stat_best_streak),
                value = bestStreakFormatted,
                valueTestTag = "stat_best_streak",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    valueTestTag: String,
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
                style = ReedTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = ReedTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            ReedText(
                text = value,
                style = ReedTheme.typography.headlineSmall,
                color = ReedTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(valueTestTag)
            )
        }
    }
}

@Composable
private fun StageLadderSection(
    realActiveStage: RabbitGrowthStage,
    previewStageIndex: Int?,
    onStageClick: (RabbitGrowthStage) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cookie_jar_stage_ladder")
    ) {
        ReedText(
            text = stringResource(R.string.cookie_jar_stage_ladder_title),
            style = ReedTheme.typography.labelMedium.copy(
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = ReedTheme.colors.textSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RabbitGrowthStage.entries.forEach { stage ->
                val isCompleted = stage.index < realActiveStage.index
                val isRealActive = stage.index == realActiveStage.index
                val isPreviewing = previewStageIndex == stage.index && !isRealActive
                val thresholdText = stageThresholdText(stage)
                val border = when {
                    isRealActive || isPreviewing -> BorderStroke(1.5.dp, ReedTheme.colors.accentDark)
                    isCompleted -> BorderStroke(1.dp, ReedTheme.colors.cardBorder)
                    else -> BorderStroke(1.dp, ReedTheme.colors.borderSubtle)
                }
                val surfaceColor = when {
                    isRealActive || isPreviewing -> ReedTheme.colors.surfaceSoft
                    isCompleted -> ReedTheme.colors.surface
                    else -> ReedTheme.colors.background
                }

                ReedSurface(
                    onClick = { onStageClick(stage) },
                    shape = RoundedCornerShape(14.dp),
                    color = surfaceColor,
                    border = border,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stage_ladder_item_${stage.index + 1}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(26.dp)
                                    .background(
                                        color = when {
                                            isRealActive || isCompleted -> ReedTheme.colors.accentDark
                                            isPreviewing -> ReedTheme.colors.surface
                                            else -> ReedTheme.colors.surface
                                        },
                                        shape = CircleShape
                                    )
                            ) {
                                if (isCompleted) {
                                    ReedIcon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = stringResource(R.string.cookie_jar_stage_completed),
                                        tint = ReedTheme.colors.onAccentDark,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    ReedText(
                                        text = "${stage.index + 1}",
                                        style = ReedTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isRealActive) {
                                            ReedTheme.colors.onAccentDark
                                        } else {
                                            ReedTheme.colors.textSecondary
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                ReedText(
                                    text = stringResource(stageNameRes(stage)),
                                    style = ReedTheme.typography.titleSmall.copy(
                                        fontWeight = if (isRealActive || isPreviewing) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (isRealActive || isPreviewing || isCompleted) {
                                        ReedTheme.colors.textPrimary
                                    } else {
                                        ReedTheme.colors.textSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                ReedText(
                                    text = thresholdText,
                                    style = ReedTheme.typography.labelSmall,
                                    color = ReedTheme.colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (isRealActive || isPreviewing || isCompleted) {
                            Spacer(modifier = Modifier.width(10.dp))
                        }

                        if (isRealActive) {
                            ReedSurface(
                                shape = CircleShape,
                                color = ReedTheme.colors.accentDark
                            ) {
                                ReedText(
                                    text = stringResource(R.string.cookie_jar_stage_active),
                                    style = ReedTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = ReedTheme.colors.onAccentDark,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else if (isPreviewing) {
                            ReedSurface(
                                shape = CircleShape,
                                color = ReedTheme.colors.surface,
                                border = BorderStroke(1.dp, ReedTheme.colors.accentDark)
                            ) {
                                ReedText(
                                    text = stringResource(R.string.cookie_jar_stage_preview),
                                    style = ReedTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ReedTheme.colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else if (isCompleted) {
                            ReedText(
                                text = stringResource(R.string.cookie_jar_stage_completed),
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HowItWorksCard() {
    ReedSurface(
        shape = RoundedCornerShape(16.dp),
        color = ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cookie_jar_how_it_works")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReedText(
                text = stringResource(R.string.cookie_jar_how_it_works_title),
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = ReedTheme.colors.textPrimary
            )

            ReedDivider(color = ReedTheme.colors.borderSubtle)

            HowItWorksLine(text = stringResource(R.string.cookie_jar_rule_1))
            HowItWorksLine(text = stringResource(R.string.cookie_jar_rule_2))
            HowItWorksLine(text = stringResource(R.string.cookie_jar_rule_3))
            HowItWorksLine(text = stringResource(R.string.cookie_jar_rule_4))
        }
    }
}

@Composable
private fun HowItWorksLine(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        ReedText(
            text = "•",
            style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = ReedTheme.colors.textPrimary,
            modifier = Modifier.padding(end = 8.dp)
        )
        ReedText(
            text = text,
            style = ReedTheme.typography.bodySmall,
            color = ReedTheme.colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun stageThresholdText(stage: RabbitGrowthStage): String {
    val inclusiveEnd = stage.endCookies?.let { (it - 1).coerceAtLeast(stage.startCookies) }
    val range = if (inclusiveEnd != null) {
        "${stage.startCookies}–$inclusiveEnd"
    } else {
        "${stage.startCookies}+"
    }
    return pluralStringResource(
        R.plurals.cookie_jar_stage_threshold_cookies,
        inclusiveEnd ?: stage.startCookies,
        range
    )
}

private fun stageNameRes(stage: RabbitGrowthStage): Int = when (stage) {
    RabbitGrowthStage.STAGE_1_PAPER_KIT -> R.string.stage_name_1
    RabbitGrowthStage.STAGE_2_INK_HOPPER -> R.string.stage_name_2
    RabbitGrowthStage.STAGE_3_PAGE_RUNNER -> R.string.stage_name_3
    RabbitGrowthStage.STAGE_4_MARGIN_SAGE -> R.string.stage_name_4
    RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST -> R.string.stage_name_5
}

private fun stageFullLabelRes(stage: RabbitGrowthStage): Int = when (stage) {
    RabbitGrowthStage.STAGE_1_PAPER_KIT -> R.string.home_study_stage_1
    RabbitGrowthStage.STAGE_2_INK_HOPPER -> R.string.home_study_stage_2
    RabbitGrowthStage.STAGE_3_PAGE_RUNNER -> R.string.home_study_stage_3
    RabbitGrowthStage.STAGE_4_MARGIN_SAGE -> R.string.home_study_stage_4
    RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST -> R.string.home_study_stage_5
}

internal fun stageDrawableRes(stage: RabbitGrowthStage): Int = when (stage) {
    RabbitGrowthStage.STAGE_1_PAPER_KIT -> R.drawable.ic_bunny_stage_1
    RabbitGrowthStage.STAGE_2_INK_HOPPER -> R.drawable.ic_bunny_stage_2
    RabbitGrowthStage.STAGE_3_PAGE_RUNNER -> R.drawable.ic_bunny_stage_3
    RabbitGrowthStage.STAGE_4_MARGIN_SAGE -> R.drawable.ic_bunny_stage_4
    RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST -> R.drawable.ic_bunny_stage_5
}
