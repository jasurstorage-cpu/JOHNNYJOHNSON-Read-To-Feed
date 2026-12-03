package com.example.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.RabbitGrowthStage
import com.example.domain.model.ReadingSummary
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.ui.common.DateFormatUtil
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private object WarmEditorialColors {
    val ParchmentBackground: Color @Composable get() = ReedTheme.colors.headerBackground
    val ParchmentDeep: Color @Composable get() = ReedTheme.colors.surface
    val SheetIvory: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val InkBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val OnInkBlack: Color @Composable get() = ReedTheme.colors.onAccentDark
    val TextOnParchment: Color @Composable get() = ReedTheme.colors.textPrimary
    val TextOnSheet: Color @Composable get() = ReedTheme.colors.textPrimary
    val MutedSecondary: Color @Composable get() = ReedTheme.colors.textSecondary
    val SubtleBorder: Color @Composable get() = ReedTheme.colors.borderSubtle
    val BorderStrong: Color @Composable get() = ReedTheme.colors.borderStrong
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onReadingClick: (ReadingSummary) -> Unit = {},
    onCreateClick: () -> Unit = {},
    onSavedClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val reducedMotion = LocalReducedMotion.current
    var isMenuExpanded by remember { mutableStateOf(false) }

    val successState = uiState as? HomeUiState.Success
    val latestSuccessState by rememberUpdatedState(successState)
    var hasInitializedProgressTarget by remember { mutableStateOf(false) }
    var targetStudyProgress by remember { mutableFloatStateOf(0f) }

    if (successState != null) {
        val currentSummary = successState.studyProgress
        if (!hasInitializedProgressTarget) {
            targetStudyProgress = viewModel.getReturnAnimationStartProgress(
                currentStageIndex = currentSummary.stage.index,
                currentProgress = currentSummary.stageProgress
            )
            hasInitializedProgressTarget = true
        }

        LaunchedEffect(currentSummary.stage.index, currentSummary.stageProgress, reducedMotion) {
            if (targetStudyProgress != currentSummary.stageProgress) {
                if (!reducedMotion) {
                    delay(120L)
                }
                targetStudyProgress = currentSummary.stageProgress
            }
            viewModel.recordDisplayedStudyProgress(
                stageIndex = currentSummary.stage.index,
                progress = currentSummary.stageProgress
            )
        }
    }

    DisposableEffect(viewModel) {
        onDispose {
            latestSuccessState?.let { latest ->
                viewModel.recordDisplayedStudyProgress(
                    stageIndex = latest.studyProgress.stage.index,
                    progress = latest.studyProgress.stageProgress
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmEditorialColors.ParchmentBackground)
    ) {
        val isCompactHeight = maxHeight < 520.dp

        when (val state = uiState) {
            is HomeUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    ReedCircularProgressIndicator(
                        color = WarmEditorialColors.InkBlack,
                        strokeWidth = 2.dp
                    )
                }
            }

            is HomeUiState.Success -> {
                if (isCompactHeight) {
                    CompactHomeLayout(
                        state = state,
                        targetStudyProgress = targetStudyProgress,
                        reducedMotion = reducedMotion,
                        readings = state.historyReadings,
                        onSettingsClick = onSettingsClick,
                        onDaySelected = viewModel::selectDate,
                        onClearDateFilter = viewModel::clearDateFilter,
                        onReadingClick = onReadingClick,
                        onHistoryClick = onHistoryClick,
                        onLoadMore = viewModel::loadNextPage
                    )
                } else {
                    SplitEditorialHomeLayout(
                        state = state,
                        targetStudyProgress = targetStudyProgress,
                        reducedMotion = reducedMotion,
                        readings = state.historyReadings,
                        onSettingsClick = onSettingsClick,
                        onDaySelected = viewModel::selectDate,
                        onClearDateFilter = viewModel::clearDateFilter,
                        onReadingClick = onReadingClick,
                        onHistoryClick = onHistoryClick,
                        onLoadMore = viewModel::loadNextPage
                    )
                }
            }
        }

        if (isMenuExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.16f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { isMenuExpanded = false }
            )
        }

        BottomRightFloatingMenu(
            expanded = isMenuExpanded,
            reducedMotion = reducedMotion,
            onToggle = { isMenuExpanded = !isMenuExpanded },
            onCreateClick = {
                isMenuExpanded = false
                onCreateClick()
            },
            onSavedClick = {
                isMenuExpanded = false
                onSavedClick()
            },
            onHistoryClick = {
                isMenuExpanded = false
                onHistoryClick()
            },
            onSettingsClick = {
                isMenuExpanded = false
                onSettingsClick()
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 24.dp, bottom = 24.dp)
        )
    }
}

@Composable
private fun SplitEditorialHomeLayout(
    state: HomeUiState.Success,
    targetStudyProgress: Float,
    reducedMotion: Boolean,
    readings: List<ReadingSummary>,
    onSettingsClick: () -> Unit,
    onDaySelected: (Long) -> Unit,
    onClearDateFilter: () -> Unit,
    onReadingClick: (ReadingSummary) -> Unit,
    onHistoryClick: () -> Unit,
    onLoadMore: () -> Unit
) {
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val shouldLoadMore by remember(state.hasMore) {
        derivedStateOf {
            if (!state.hasMore) return@derivedStateOf false
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 3
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    LaunchedEffect(state.selectedDate) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ParchmentHeaderSection(
            state = state,
            targetStudyProgress = targetStudyProgress,
            reducedMotion = reducedMotion,
            isCompact = false,
            onSettingsClick = onSettingsClick,
            onDaySelected = onDaySelected,
            modifier = Modifier.statusBarsPadding()
        )

        ReedSurface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = WarmEditorialColors.SheetIvory,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                HistorySheetHeader(
                    selectedDate = state.selectedDate,
                    showViewAll = readings.isNotEmpty(),
                    isCompact = false,
                    onHistoryClick = onHistoryClick,
                    onClearDateFilter = onClearDateFilter
                )

                if (readings.isEmpty()) {
                    EmptyHistoryPlaceholder(
                        selectedDate = state.selectedDate,
                        onClearDateFilter = onClearDateFilter,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 88.dp + navBarBottomPadding)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 4.dp,
                            bottom = 104.dp + navBarBottomPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        historyReadingsItems(
                            readings = readings,
                            onReadingClick = onReadingClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactHomeLayout(
    state: HomeUiState.Success,
    targetStudyProgress: Float,
    reducedMotion: Boolean,
    readings: List<ReadingSummary>,
    onSettingsClick: () -> Unit,
    onDaySelected: (Long) -> Unit,
    onClearDateFilter: () -> Unit,
    onReadingClick: (ReadingSummary) -> Unit,
    onHistoryClick: () -> Unit,
    onLoadMore: () -> Unit
) {
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val firstReadingId = remember(readings) { readings.firstOrNull()?.id }
    val shouldLoadMore by remember(state.hasMore) {
        derivedStateOf {
            if (!state.hasMore) return@derivedStateOf false
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 3
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 104.dp + navBarBottomPadding)
    ) {
        item(key = "compact_parchment_header", contentType = "parchment_header") {
            ParchmentHeaderSection(
                state = state,
                targetStudyProgress = targetStudyProgress,
                reducedMotion = reducedMotion,
                isCompact = true,
                onSettingsClick = onSettingsClick,
                onDaySelected = onDaySelected
            )
        }

        item(key = "compact_sheet_header", contentType = "sheet_header") {
            ReedSurface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = WarmEditorialColors.SheetIvory,
                modifier = Modifier.fillMaxWidth()
            ) {
                HistorySheetHeader(
                    selectedDate = state.selectedDate,
                    showViewAll = readings.isNotEmpty(),
                    isCompact = true,
                    onHistoryClick = onHistoryClick,
                    onClearDateFilter = onClearDateFilter
                )
            }
        }

        if (readings.isEmpty()) {
            item(key = "compact_empty", contentType = "empty_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WarmEditorialColors.SheetIvory)
                        .padding(vertical = 32.dp)
                ) {
                    EmptyHistoryPlaceholder(
                        selectedDate = state.selectedDate,
                        onClearDateFilter = onClearDateFilter,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            items(
                items = readings,
                key = { it.id },
                contentType = { "reading_card" }
            ) { reading ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WarmEditorialColors.SheetIvory)
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    EditorialHistoryCard(
                        reading = reading,
                        isFeatured = reading.id == firstReadingId,
                        onClick = { onReadingClick(reading) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ParchmentHeaderSection(
    state: HomeUiState.Success,
    targetStudyProgress: Float,
    reducedMotion: Boolean,
    isCompact: Boolean,
    onSettingsClick: () -> Unit,
    onDaySelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                top = if (isCompact) 4.dp else 8.dp,
                bottom = if (isCompact) 12.dp else 18.dp
            )
    ) {
        ReedToFeedTopBar(onSettingsClick = onSettingsClick)

        Spacer(modifier = Modifier.height(if (isCompact) 6.dp else 10.dp))

        StudyProgressBar(
            summary = state.studyProgress,
            targetProgress = targetStudyProgress,
            reducedMotion = reducedMotion,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(if (isCompact) 10.dp else 14.dp))

        StreakCalendarStrip(
            days = state.calendarDays,
            activeDates = state.activeDates,
            todayIndex = state.todayCalendarIndex,
            onDaySelected = onDaySelected
        )

        Spacer(modifier = Modifier.height(if (isCompact) 12.dp else 20.dp))

        TodaysMissionBlock(
            streakDays = state.streakDays,
            inspectedDayIsActive = state.inspectedDayIsActive,
            inspectedDayIsToday = state.inspectedDayIsToday
        )
    }
}

@Composable
private fun StudyProgressBar(
    summary: StudyProgressSummary,
    targetProgress: Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val animatedProgressState: State<Float> = animateFloatAsState(
        targetValue = targetProgress.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = 900, easing = FastOutSlowInEasing)
        },
        label = "study_progress_fill"
    )

    val stageLabel = stringResource(rabbitStageLabelRes(summary.stage))
    val timeLabel = remember(summary, language) {
        StudyProgressCalculator.formatDurationLabel(summary, language)
    }
    val progressShape = remember { RoundedCornerShape(3.dp) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_study_progress_bar")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(progressShape)
                .background(ReedTheme.colors.progressTrack)
        ) {
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val fraction = animatedProgressState.value.coerceIn(0f, 1f)
                        val targetWidthPx = (constraints.maxWidth * fraction).roundToInt()
                            .coerceIn(0, constraints.maxWidth)
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = targetWidthPx,
                                maxWidth = targetWidthPx
                            )
                        )
                        layout(targetWidthPx, placeable.height) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .height(5.dp)
                    .background(ReedTheme.colors.progressFill, progressShape)
                    .testTag("home_study_progress_fill")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedText(
                text = stageLabel,
                style = ReedTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = WarmEditorialColors.MutedSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .testTag("home_study_stage_label")
            )

            ReedText(
                text = timeLabel,
                style = ReedTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = WarmEditorialColors.TextOnParchment,
                maxLines = 1,
                modifier = Modifier.testTag("home_study_progress_label")
            )
        }
    }
}

private fun rabbitStageLabelRes(stage: RabbitGrowthStage): Int = when (stage) {
    RabbitGrowthStage.STAGE_1_KIT -> R.string.home_study_stage_1
    RabbitGrowthStage.STAGE_2_HOPPER -> R.string.home_study_stage_2
    RabbitGrowthStage.STAGE_3_READER -> R.string.home_study_stage_3
    RabbitGrowthStage.STAGE_4_SCHOLAR -> R.string.home_study_stage_4
    RabbitGrowthStage.STAGE_5_MASTER -> R.string.home_study_stage_5
}

@Composable
private fun ReedToFeedTopBar(onSettingsClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReedText(
            text = stringResource(R.string.home_brand_title),
            style = ReedTheme.typography.headlineLarge.copy(
                fontSize = 32.sp,
                letterSpacing = (-0.5).sp
            ),
            color = WarmEditorialColors.TextOnParchment,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
                .testTag("home_title")
        )

        ReedSurface(
            onClick = onSettingsClick,
            shape = CircleShape,
            color = WarmEditorialColors.ParchmentDeep,
            border = BorderStroke(1.dp, WarmEditorialColors.TextOnParchment.copy(alpha = 0.08f)),
            modifier = Modifier
                .size(44.dp)
                .reedMinTouchTarget()
                .testTag("home_settings_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_reed_rabbit),
                    contentDescription = stringResource(R.string.home_rabbit_logo_desc),
                    colorFilter = ColorFilter.tint(WarmEditorialColors.TextOnParchment),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(width = 28.dp, height = 20.dp)
                        .testTag("home_rabbit_logo")
                )
            }
        }
    }
}

@Composable
private fun StreakCalendarStrip(
    days: List<StreakCalendarDay>,
    activeDates: Set<Long>,
    todayIndex: Int,
    onDaySelected: (Long) -> Unit
) {
    if (days.isEmpty()) return

    val rowState = rememberLazyListState(
        initialFirstVisibleItemIndex = (todayIndex - 2).coerceIn(0, (days.size - 1).coerceAtLeast(0))
    )

    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("streak_calendar_row")
    ) {
        items(
            items = days,
            key = { it.epochDay },
            contentType = { "calendar_day" }
        ) { day ->
            val isActive = day.isActive || day.epochDay in activeDates
            val containerColor = if (day.isSelected) {
                WarmEditorialColors.InkBlack
            } else {
                WarmEditorialColors.ParchmentDeep.copy(alpha = 0.65f)
            }

            val borderStroke = when {
                day.isSelected -> null
                day.isToday -> BorderStroke(1.5.dp, WarmEditorialColors.InkBlack.copy(alpha = 0.45f))
                else -> null
            }

            val dayOfWeekColor = if (day.isSelected) {
                WarmEditorialColors.OnInkBlack.copy(alpha = 0.72f)
            } else {
                WarmEditorialColors.MutedSecondary
            }

            val dayNumberColor = if (day.isSelected) {
                WarmEditorialColors.OnInkBlack
            } else {
                WarmEditorialColors.TextOnParchment
            }

            val activeMarkerColor = if (!isActive) {
                Color.Transparent
            } else if (day.isSelected) {
                WarmEditorialColors.OnInkBlack
            } else {
                WarmEditorialColors.InkBlack
            }

            ReedSurface(
                onClick = { onDaySelected(day.epochDay) },
                shape = RoundedCornerShape(26.dp),
                color = containerColor,
                border = borderStroke,
                modifier = Modifier
                    .width(58.dp)
                    .defaultMinSize(minHeight = 76.dp)
                    .reedMinTouchTarget()
                    .testTag("calendar_day_${day.epochDay}")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 10.dp)
                ) {
                    ReedText(
                        text = stringResource(weekdayShortRes(day.dayOfWeek)),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            letterSpacing = 0.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        ),
                        color = dayOfWeekColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ReedText(
                        text = day.dayOfMonth.toString(),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontFamily = ReedTheme.typography.headlineMedium.fontFamily,
                            fontWeight = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                            fontSize = 18.sp,
                            lineHeight = 20.sp,
                            letterSpacing = 0.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        ),
                        color = dayNumberColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(
                                color = activeMarkerColor,
                                shape = CircleShape
                            )
                            .then(
                                if (isActive) {
                                    Modifier.testTag("calendar_day_active_${day.epochDay}")
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun TodaysMissionBlock(
    streakDays: Int,
    inspectedDayIsActive: Boolean,
    inspectedDayIsToday: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .testTag("todays_mission_card")
    ) {
        ReedText(
            text = stringResource(R.string.home_todays_mission_label),
            style = ReedTheme.typography.labelSmall.copy(
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            ),
            color = WarmEditorialColors.MutedSecondary
        )

        Spacer(modifier = Modifier.height(3.dp))

        val missionTitleStyle = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
            ReedTheme.typography.headlineSmall
        } else {
            ReedTheme.typography.headlineSmall.copy(
                fontSize = 21.sp,
                lineHeight = 26.sp
            )
        }
        ReedText(
            text = stringResource(R.string.home_todays_mission_title),
            style = missionTitleStyle,
            color = WarmEditorialColors.TextOnParchment,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ReedSurface(
                shape = CircleShape,
                color = WarmEditorialColors.InkBlack,
                modifier = Modifier.testTag("streak_days_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    ReedIcon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = WarmEditorialColors.OnInkBlack,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    ReedText(
                        text = pluralStringResource(R.plurals.home_streak_days, streakDays, streakDays),
                        style = ReedTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.1.sp
                        ),
                        color = WarmEditorialColors.OnInkBlack
                    )
                }
            }

            val statusText = when {
                inspectedDayIsActive -> stringResource(R.string.home_day_active)
                inspectedDayIsToday -> stringResource(R.string.home_day_today_hint)
                else -> stringResource(R.string.home_day_inactive)
            }
            ReedText(
                text = statusText,
                style = ReedTheme.typography.bodySmall,
                color = ReedTheme.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_mission_status")
            )
        }
    }
}

@Composable
private fun HistorySheetHeader(
    selectedDate: Long?,
    showViewAll: Boolean,
    isCompact: Boolean,
    onHistoryClick: () -> Unit,
    onClearDateFilter: () -> Unit
) {
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 24.dp,
                end = 16.dp,
                top = if (isCompact) 14.dp else 20.dp,
                bottom = if (isCompact) 6.dp else 10.dp
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReedText(
            text = stringResource(R.string.home_history_title),
            style = ReedTheme.typography.headlineMedium.copy(
                fontSize = 24.sp,
                lineHeight = 28.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            ),
            color = WarmEditorialColors.TextOnSheet,
            modifier = Modifier.testTag("home_history_heading")
        )

        if (selectedDate != null) {
            val formattedDate = remember(selectedDate, locale) {
                DateFormatUtil.formatShortEpochDay(selectedDate, locale)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .reedMinTouchTarget()
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClearDateFilter)
                    .testTag("home_clear_date_filter_btn")
            ) {
                ReedSurface(
                    shape = CircleShape,
                    color = WarmEditorialColors.CardWhite,
                    border = BorderStroke(1.dp, WarmEditorialColors.BorderStrong)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        ReedText(
                            text = formattedDate,
                            style = ReedTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 16.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both
                                )
                            ),
                            color = WarmEditorialColors.TextOnSheet,
                            maxLines = 1
                        )
                        ReedIcon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.home_clear_date_filter),
                            tint = WarmEditorialColors.MutedSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        } else if (showViewAll) {
            ReedSurface(
                onClick = onHistoryClick,
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .reedMinTouchTarget()
                    .testTag("home_history_all_btn")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.home_view_all),
                        style = ReedTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        ),
                        color = WarmEditorialColors.MutedSecondary,
                        maxLines = 1
                    )
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.home_history_title),
                        tint = WarmEditorialColors.MutedSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun LazyListScope.historyReadingsItems(
    readings: List<ReadingSummary>,
    onReadingClick: (ReadingSummary) -> Unit
) {
    val firstReadingId = readings.firstOrNull()?.id
    items(
        items = readings,
        key = { it.id },
        contentType = { "reading_card" }
    ) { reading ->
        EditorialHistoryCard(
            reading = reading,
            isFeatured = reading.id == firstReadingId,
            onClick = { onReadingClick(reading) }
        )
    }
}

@Composable
private fun EditorialHistoryCard(
    reading: ReadingSummary,
    isFeatured: Boolean,
    onClick: () -> Unit
) {
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = WarmEditorialColors.CardWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (isFeatured) {
                WarmEditorialColors.InkBlack.copy(alpha = 0.22f)
            } else {
                WarmEditorialColors.SubtleBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(if (isFeatured) "hero_reading_card" else "recent_reading_card_${reading.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReedSurface(
                        shape = CircleShape,
                        color = if (isFeatured) {
                            WarmEditorialColors.InkBlack
                        } else {
                            WarmEditorialColors.SheetIvory
                        },
                        border = if (isFeatured) {
                            null
                        } else {
                            BorderStroke(1.dp, WarmEditorialColors.SubtleBorder)
                        }
                    ) {
                        ReedText(
                            text = reading.level.displayName,
                            style = ReedTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isFeatured) {
                                WarmEditorialColors.OnInkBlack
                            } else {
                                WarmEditorialColors.TextOnSheet
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    if (reading.isSample) {
                        ReedSurface(
                            shape = CircleShape,
                            color = ReedTheme.colors.surfaceSoft,
                            border = BorderStroke(1.dp, WarmEditorialColors.SubtleBorder),
                            modifier = Modifier.testTag("home_sample_badge_${reading.id}")
                        ) {
                            ReedText(
                                text = stringResource(R.string.common_sample_badge),
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = WarmEditorialColors.TextOnSheet,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                val locale = LocalConfiguration.current.locales.let {
                    if (it.isEmpty) Locale.getDefault() else it[0]
                }
                ReedText(
                    text = DateFormatUtil.formatEditorialDate(reading.createdAt, locale),
                    style = ReedTheme.typography.labelSmall,
                    color = WarmEditorialColors.MutedSecondary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            ReedText(
                text = reading.title,
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                ),
                color = WarmEditorialColors.TextOnSheet,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = reading.topic,
                    style = ReedTheme.typography.bodySmall,
                    color = WarmEditorialColors.MutedSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                if (isFeatured) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ReedText(
                            text = stringResource(R.string.home_read_article),
                            style = ReedTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = WarmEditorialColors.TextOnSheet
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        ReedIcon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.home_read_article),
                            tint = WarmEditorialColors.TextOnSheet,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHistoryPlaceholder(
    selectedDate: Long?,
    onClearDateFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }

    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (selectedDate != null) {
            val formattedDate = remember(selectedDate, locale) {
                DateFormatUtil.formatShortEpochDay(selectedDate, locale)
            }
            ReedIcon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = null,
                tint = WarmEditorialColors.MutedSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            ReedText(
                text = stringResource(R.string.home_empty_history_for_date, formattedDate),
                style = ReedTheme.typography.bodyMedium,
                color = WarmEditorialColors.MutedSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_empty_date_text")
            )
            Spacer(modifier = Modifier.height(8.dp))
            ReedTextButton(
                onClick = onClearDateFilter,
                modifier = Modifier
                    .reedMinTouchTarget()
                    .testTag("home_empty_reset_filter_btn")
            ) {
                ReedText(
                    text = stringResource(R.string.home_show_all_history),
                    style = ReedTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = WarmEditorialColors.InkBlack
                )
            }
        } else {
            ReedIcon(
                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                tint = WarmEditorialColors.MutedSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            ReedText(
                text = stringResource(R.string.home_empty_history),
                style = ReedTheme.typography.bodyMedium,
                color = WarmEditorialColors.MutedSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun BottomRightFloatingMenu(
    expanded: Boolean,
    reducedMotion: Boolean,
    onToggle: () -> Unit,
    onCreateClick: () -> Unit,
    onSavedClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fabRotation = if (reducedMotion) {
        if (expanded) 45f else 0f
    } else {
        val animated by animateFloatAsState(
            targetValue = if (expanded) 45f else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "fab_rotation"
        )
        animated
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (expanded) {
            FloatingMenuOptionsColumn(
                onCreateClick = onCreateClick,
                onSavedClick = onSavedClick,
                onHistoryClick = onHistoryClick,
                onSettingsClick = onSettingsClick
            )
        }

        ReedSurface(
            onClick = onToggle,
            shape = CircleShape,
            color = WarmEditorialColors.InkBlack,
            modifier = Modifier
                .size(56.dp)
                .testTag("home_fab")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                ReedIcon(
                    imageVector = Icons.Default.Add,
                    contentDescription = if (expanded) {
                        stringResource(R.string.home_menu_close)
                    } else {
                        stringResource(R.string.home_menu_open)
                    },
                    tint = WarmEditorialColors.OnInkBlack,
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(fabRotation)
                )
            }
        }
    }
}

@Composable
private fun FloatingMenuOptionsColumn(
    onCreateClick: () -> Unit,
    onSavedClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FloatingMenuOption(
            label = stringResource(R.string.home_menu_create),
            icon = Icons.Default.Edit,
            onClick = onCreateClick,
            testTag = "menu_option_create"
        )
        FloatingMenuOption(
            label = stringResource(R.string.home_menu_saved),
            icon = Icons.Default.BookmarkBorder,
            onClick = onSavedClick,
            testTag = "menu_option_saved"
        )
        FloatingMenuOption(
            label = stringResource(R.string.home_menu_history),
            icon = Icons.Default.History,
            onClick = onHistoryClick,
            testTag = "menu_option_history"
        )
        FloatingMenuOption(
            label = stringResource(R.string.home_menu_settings),
            icon = Icons.Default.Settings,
            onClick = onSettingsClick,
            testTag = "menu_option_settings"
        )
    }
}

private fun weekdayShortRes(dayOfWeek: Int): Int = when (dayOfWeek) {
    Calendar.SUNDAY -> R.string.weekday_sun
    Calendar.MONDAY -> R.string.weekday_mon
    Calendar.TUESDAY -> R.string.weekday_tue
    Calendar.WEDNESDAY -> R.string.weekday_wed
    Calendar.THURSDAY -> R.string.weekday_thu
    Calendar.FRIDAY -> R.string.weekday_fri
    Calendar.SATURDAY -> R.string.weekday_sat
    else -> R.string.weekday_mon
}

@Composable
private fun FloatingMenuOption(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = ReedTheme.colors.background,
        border = BorderStroke(1.dp, WarmEditorialColors.BorderStrong),
        modifier = Modifier
            .reedMinTouchTarget()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ReedText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = WarmEditorialColors.TextOnSheet
            )
            ReedIcon(
                imageVector = icon,
                contentDescription = label,
                tint = WarmEditorialColors.TextOnSheet,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
