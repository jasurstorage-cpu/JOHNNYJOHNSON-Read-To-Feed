package com.example.ui.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.ReadingSummary
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyProgressSummary
import com.example.domain.model.WeeklyGoalStatus
import com.example.ui.common.ArticleStatusPill
import com.example.ui.common.DateFormatUtil
import com.example.ui.common.WhatsNewModalOverlay
import com.example.ui.common.articleActionText
import com.example.ui.common.formatArticleStudyTime
import com.example.ui.leaderboard.LeaderboardOnboardingModalOverlay
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.domain.model.ExamManifestEntry
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamPersistenceState
import com.example.ui.exam.ExamBookletGridRow
import com.example.ui.exam.ExamModeSheetOverlay
import com.example.core.security.UrlValidator
import com.example.data.remote.firebase.GlobalAnnouncementConfig
import com.example.data.remote.firebase.UpdatePromptConfig
import com.example.ui.theme.CrispCreamBackground
import com.example.ui.theme.FestiveConstellationBackdrop
import com.example.ui.theme.FestiveFourPointStar
import com.example.ui.theme.FestiveGoldCrispCream
import com.example.ui.theme.FestiveGoldWarmCharcoal
import com.example.ui.theme.FestiveSparkleCluster
import com.example.ui.theme.FestiveTinyStar
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.EditorialSpring
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift
import com.example.ui.theme.buildFourPointStarGeometry
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.festiveGoldTextColor
import com.example.ui.theme.isNewYearDecorEnabled
import com.example.ui.theme.reedMinTouchTarget
import com.example.ui.theme.reedPressScale
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private object WarmEditorialColors {
    val ParchmentBackground: Color @Composable get() = ReedTheme.colors.headerBackground
    val ParchmentDeep: Color @Composable get() = ReedTheme.colors.surfaceSoft
    val SheetIvory: Color @Composable get() = ReedTheme.colors.sheetBackground
    val CardWhite: Color @Composable get() = ReedTheme.colors.cardSurface
    val InkBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val OnInkBlack: Color @Composable get() = ReedTheme.colors.onAccentDark
    val TextOnParchment: Color @Composable get() = ReedTheme.colors.textPrimary
    val TextOnSheet: Color @Composable get() = ReedTheme.colors.textPrimary
    val MutedSecondary: Color @Composable get() = ReedTheme.colors.textSecondary
    val SubtleBorder: Color @Composable get() = ReedTheme.colors.borderSubtle
    val BorderStrong: Color @Composable get() = ReedTheme.colors.borderStrong
}

private enum class HomeSheetTab {
    HISTORY,
    TESTS,
    TO_READ
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onReadingClick: (ReadingSummary) -> Unit = {},
    onCreateClick: () -> Unit = {},
    onSavedClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onCookieJarClick: () -> Unit = {},
    onLeaderboardClick: () -> Unit = {},
    onAdminClick: () -> Unit = {},
    onOpenQueuedArticle: (String) -> Unit = {},
    isLeaderboardSignedIn: Boolean = false,
    isLeaderboardAuthInProgress: Boolean = false,
    onLeaderboardSignInClick: (Context) -> Unit = {},
    examManifest: List<ExamManifestEntry> = emptyList(),
    examPersistenceState: ExamPersistenceState = ExamPersistenceState(),
    onStartExam: (examId: String, mode: ExamMode, restart: Boolean) -> Unit = { _, _, _ -> },
    onOpenExamAttempt: (examId: String, attemptId: String) -> Unit = { _, _ -> },
    dueFlashcardCount: Int = 0,
    openToReadTabSignal: Int = 0
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    var isMenuExpanded by remember { mutableStateOf(false) }
    var activeTabName by rememberSaveable { mutableStateOf(HomeSheetTab.HISTORY.name) }
    LaunchedEffect(openToReadTabSignal) {
        if (openToReadTabSignal > 0) {
            activeTabName = HomeSheetTab.TO_READ.name
        }
    }
    val activeTab = remember(activeTabName) {
        runCatching { HomeSheetTab.valueOf(activeTabName) }.getOrDefault(HomeSheetTab.HISTORY)
    }
    var selectedExamId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedExamEntry = remember(selectedExamId, examManifest) {
        selectedExamId?.let { id -> examManifest.firstOrNull { it.examId == id } }
    }
    var lastSelectedExamEntry by remember { mutableStateOf<ExamManifestEntry?>(null) }
    if (selectedExamEntry != null && selectedExamEntry != lastSelectedExamEntry) {
        lastSelectedExamEntry = selectedExamEntry
    }
    val hasExamDot = false

    BackHandler(enabled = selectedExamEntry != null) {
        selectedExamId = null
    }

    BackHandler(enabled = isMenuExpanded && selectedExamEntry == null) {
        isMenuExpanded = false
    }

    val successState = uiState as? HomeUiState.Success
    val latestSuccessState by rememberUpdatedState(successState)

    var hasInitializedBaseline by remember { mutableStateOf(false) }
    var displayedRingStageIndex by remember { mutableIntStateOf(0) }
    var ringTargetProgress by remember { mutableFloatStateOf(0f) }
    var ringSnapInstant by remember { mutableStateOf(false) }
    var weeklyTargetProgress by remember { mutableFloatStateOf(0f) }
    var visibleQuizBonus by remember { mutableStateOf<QuizBonusEvent?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshStaleStats()
    }

    if (successState != null) {
        val currentSummary = successState.studyProgress

        LaunchedEffect(
            currentSummary.stage.index,
            currentSummary.stageProgress,
            currentSummary.weeklyProgress,
            reducedMotion
        ) {
            try {
                if (!hasInitializedBaseline) {
                    val baseline = viewModel.getReturnAnimationBaseline(currentSummary)
                    displayedRingStageIndex = baseline.stageIndex
                    ringSnapInstant = true
                    ringTargetProgress = baseline.stageProgress
                    weeklyTargetProgress = baseline.weeklyProgress
                    hasInitializedBaseline = true
                    delay(16L)
                    ringSnapInstant = false
                }

                val targetStageIndex = currentSummary.stage.index
                if (targetStageIndex > displayedRingStageIndex) {
                    if (reducedMotion) {
                        displayedRingStageIndex = targetStageIndex
                        ringSnapInstant = true
                        ringTargetProgress = currentSummary.stageProgress
                        weeklyTargetProgress = currentSummary.weeklyProgress
                    } else {
                        delay(120L)
                        weeklyTargetProgress = currentSummary.weeklyProgress
                        while (displayedRingStageIndex < targetStageIndex) {
                            ringSnapInstant = false
                            ringTargetProgress = 1f
                            delay(920L)
                            displayedRingStageIndex += 1
                            ringSnapInstant = true
                            ringTargetProgress = 0f
                            delay(32L)
                        }
                        ringSnapInstant = false
                        ringTargetProgress = currentSummary.stageProgress
                    }
                } else {
                    displayedRingStageIndex = targetStageIndex
                    val needsAnimation = ringTargetProgress != currentSummary.stageProgress ||
                        weeklyTargetProgress != currentSummary.weeklyProgress
                    if (needsAnimation && !reducedMotion) {
                        delay(120L)
                    }
                    ringSnapInstant = reducedMotion
                    ringTargetProgress = currentSummary.stageProgress
                    weeklyTargetProgress = currentSummary.weeklyProgress
                }

                viewModel.recordDisplayedStudyProgress(
                    stageIndex = currentSummary.stage.index,
                    stageProgress = currentSummary.stageProgress,
                    weeklyProgress = currentSummary.weeklyProgress
                )
            } finally {
                ringSnapInstant = false
            }
        }

        val bonusTimestamp = successState.pendingQuizBonus?.timestampMs
        LaunchedEffect(bonusTimestamp) {
            val event = successState.pendingQuizBonus ?: return@LaunchedEffect
            if (event.blockedByAntiClicker || event.bonusCookies <= 0) {
                viewModel.consumeQuizBonus(event.timestampMs)
                return@LaunchedEffect
            }
            visibleQuizBonus = event
            delay(2_500L)
            visibleQuizBonus = null
            viewModel.consumeQuizBonus(event.timestampMs)
        }
    }

    DisposableEffect(viewModel) {
        onDispose {
            latestSuccessState?.let { latest ->
                viewModel.recordDisplayedStudyProgress(
                    stageIndex = latest.studyProgress.stage.index,
                    stageProgress = latest.studyProgress.stageProgress,
                    weeklyProgress = latest.studyProgress.weeklyProgress
                )
            }
        }
    }

    val animatedRingProgressState: State<Float> = animateFloatAsState(
        targetValue = ringTargetProgress.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion || ringSnapInstant) {
            snap()
        } else {
            tween(durationMillis = 900, easing = FastOutSlowInEasing)
        },
        label = "rabbit_ring_progress"
    )

    val animatedWeeklyProgressState: State<Float> = animateFloatAsState(
        targetValue = weeklyTargetProgress.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = 900, easing = FastOutSlowInEasing)
        },
        label = "weekly_cookie_progress"
    )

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
                        displayedRingStageIndex = displayedRingStageIndex,
                        animatedRingProgressState = animatedRingProgressState,
                        animatedWeeklyProgressState = animatedWeeklyProgressState,
                        visibleQuizBonus = visibleQuizBonus,
                        readings = state.historyReadings,
                        onCookieJarClick = onCookieJarClick,
                        onLeaderboardClick = onLeaderboardClick,
                        onAdminClick = onAdminClick,
                        onDismissAnnouncement = viewModel::dismissAnnouncement,
                        onDismissUpdatePrompt = viewModel::dismissUpdatePrompt,
                        onClaimNewYearReward = viewModel::claimNewYearEventReward,
                        onDaySelected = viewModel::selectDate,
                        onClearDateFilter = viewModel::clearDateFilter,
                        onReadingClick = onReadingClick,
                        onHistoryClick = onHistoryClick,
                        onLoadMore = viewModel::loadNextPage,
                        activeTab = activeTab,
                        hasExamDot = hasExamDot,
                        onTabSelected = { activeTabName = it.name },
                        examManifest = examManifest,
                        examPersistenceState = examPersistenceState,
                        onExamCardClick = { selectedExamId = it.examId }
                    )
                } else {
                    SplitEditorialHomeLayout(
                        state = state,
                        displayedRingStageIndex = displayedRingStageIndex,
                        animatedRingProgressState = animatedRingProgressState,
                        animatedWeeklyProgressState = animatedWeeklyProgressState,
                        visibleQuizBonus = visibleQuizBonus,
                        readings = state.historyReadings,
                        onCookieJarClick = onCookieJarClick,
                        onLeaderboardClick = onLeaderboardClick,
                        onAdminClick = onAdminClick,
                        onDismissAnnouncement = viewModel::dismissAnnouncement,
                        onDismissUpdatePrompt = viewModel::dismissUpdatePrompt,
                        onClaimNewYearReward = viewModel::claimNewYearEventReward,
                        onDaySelected = viewModel::selectDate,
                        onClearDateFilter = viewModel::clearDateFilter,
                        onReadingClick = onReadingClick,
                        onHistoryClick = onHistoryClick,
                        onLoadMore = viewModel::loadNextPage,
                        activeTab = activeTab,
                        hasExamDot = hasExamDot,
                        onTabSelected = { activeTabName = it.name },
                        examManifest = examManifest,
                        examPersistenceState = examPersistenceState,
                        onExamCardClick = { selectedExamId = it.examId }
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
            dueFlashcardCount = dueFlashcardCount,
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

        if (successState?.showWhatsNewDialog == true) {
            WhatsNewModalOverlay(
                onDismiss = viewModel::dismissWhatsNew
            )
        } else if (
            successState != null &&
            successState.leaderboardEnabled &&
            !successState.hasSeenLeaderboardPrompt &&
            !isLeaderboardSignedIn
        ) {
            LeaderboardOnboardingModalOverlay(
                isSigningIn = isLeaderboardAuthInProgress,
                onSignInClick = {
                    viewModel.markLeaderboardPromptSeen()
                    onLeaderboardSignInClick(context)
                },
                onDismiss = viewModel::markLeaderboardPromptSeen
            )
        }

        AnimatedVisibility(
            visible = selectedExamEntry != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 12 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 12 }
        ) {
            val sheetEntry = selectedExamEntry ?: lastSelectedExamEntry
            if (sheetEntry != null) {
                ExamModeSheetOverlay(
                    entry = sheetEntry,
                    draft = examPersistenceState.draftsByExamId[sheetEntry.examId],
                    attempts = examPersistenceState.attemptsFor(sheetEntry.examId),
                    onStartTimedExam = { restart ->
                        val id = sheetEntry.examId
                        selectedExamId = null
                        onStartExam(id, ExamMode.TIMED_EXAM, restart)
                    },
                    onStartFreeReview = { restart ->
                        val id = sheetEntry.examId
                        selectedExamId = null
                        onStartExam(id, ExamMode.FREE_REVIEW, restart)
                    },
                    onOpenAttempt = { attempt ->
                        val id = sheetEntry.examId
                        selectedExamId = null
                        onOpenExamAttempt(id, attempt.attemptId)
                    },
                    onDismiss = { selectedExamId = null }
                )
            }
        }
    }
}

@Composable
private fun SplitEditorialHomeLayout(
    state: HomeUiState.Success,
    displayedRingStageIndex: Int,
    animatedRingProgressState: State<Float>,
    animatedWeeklyProgressState: State<Float>,
    visibleQuizBonus: QuizBonusEvent?,
    readings: List<ReadingSummary>,
    onCookieJarClick: () -> Unit,
    onLeaderboardClick: () -> Unit,
    onAdminClick: () -> Unit,
    onDismissAnnouncement: (GlobalAnnouncementConfig) -> Unit,
    onDismissUpdatePrompt: (UpdatePromptConfig) -> Unit,
    onClaimNewYearReward: () -> Unit,
    onDaySelected: (Long) -> Unit,
    onClearDateFilter: () -> Unit,
    onReadingClick: (ReadingSummary) -> Unit,
    onHistoryClick: () -> Unit,
    onLoadMore: () -> Unit,
    activeTab: HomeSheetTab,
    hasExamDot: Boolean,
    onTabSelected: (HomeSheetTab) -> Unit,
    examManifest: List<ExamManifestEntry>,
    examPersistenceState: ExamPersistenceState,
    onExamCardClick: (ExamManifestEntry) -> Unit
) {
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }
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
            displayedRingStageIndex = displayedRingStageIndex,
            animatedRingProgressState = animatedRingProgressState,
            animatedWeeklyProgressState = animatedWeeklyProgressState,
            visibleQuizBonus = visibleQuizBonus,
            isCompact = false,
            onCookieJarClick = onCookieJarClick,
            onLeaderboardClick = onLeaderboardClick,
            onAdminClick = onAdminClick,
            onDismissAnnouncement = onDismissAnnouncement,
            onDismissUpdatePrompt = onDismissUpdatePrompt,
            onClaimNewYearReward = onClaimNewYearReward,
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
            WarmCharcoalBottomSnowdrift(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(118.dp)
            )

            val reducedMotion = LocalReducedMotion.current
            Column(modifier = Modifier.fillMaxSize()) {
                HistorySheetHeader(
                    activeTab = activeTab,
                    unreadQueueCount = state.unreadQueueCount,
                    onTabSelected = onTabSelected,
                    selectedDate = state.selectedDate,
                    showViewAll = readings.isNotEmpty(),
                    isCompact = false,
                    reducedMotion = reducedMotion,
                    onHistoryClick = onHistoryClick,
                    onClearDateFilter = onClearDateFilter
                )

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            val movingForward = targetState.ordinal > initialState.ordinal
                            val enterOffset: (Int) -> Int = { fullWidth ->
                                if (movingForward) fullWidth / 4 else -fullWidth / 4
                            }
                            val exitOffset: (Int) -> Int = { fullWidth ->
                                if (movingForward) -fullWidth / 4 else fullWidth / 4
                            }
                            (slideInHorizontally(tween(220, easing = FastOutSlowInEasing), enterOffset) +
                                fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                                (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing), exitOffset) +
                                    fadeOut(tween(180, easing = FastOutSlowInEasing)))
                        }
                    },
                    label = "home_tab_content",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { tab ->
                    when (tab) {
                        HomeSheetTab.TESTS -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 4.dp,
                                    bottom = 104.dp + navBarBottomPadding
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (examManifest.isEmpty()) {
                                    item(key = "exams_empty") {
                                        ReedText(
                                            text = stringResource(R.string.exam_list_empty),
                                            style = ReedTheme.typography.bodyMedium,
                                            color = WarmEditorialColors.MutedSecondary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp)
                                        )
                                    }
                                } else {
                                    item(
                                        key = "exams_booklet_grid",
                                        contentType = "exam_grid"
                                    ) {
                                        ExamBookletGridRow(
                                            entries = examManifest,
                                            draftsByExamId = examPersistenceState.draftsByExamId,
                                            bestAttemptFor = examPersistenceState::bestAttempt,
                                            onExamClick = onExamCardClick
                                        )
                                    }
                                }
                            }
                        }

                        HomeSheetTab.TO_READ -> {
                            if (state.queuedReadings.isEmpty()) {
                                EmptyToReadPlaceholder(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = 88.dp + navBarBottomPadding)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("home_to_read_list"),
                                    contentPadding = PaddingValues(
                                        start = 20.dp,
                                        end = 20.dp,
                                        top = 4.dp,
                                        bottom = 104.dp + navBarBottomPadding
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = state.queuedReadings,
                                        key = { "queued_${it.id}" },
                                        contentType = { "queued_reading_card" }
                                    ) { reading ->
                                        EditorialHistoryCard(
                                            reading = reading,
                                            isFeatured = false,
                                            locale = locale,
                                            onClick = { onReadingClick(reading) }
                                        )
                                    }
                                }
                            }
                        }

                        HomeSheetTab.HISTORY -> {
                            if (readings.isEmpty()) {
                                EmptyHistoryPlaceholder(
                                    selectedDate = state.selectedDate,
                                    onClearDateFilter = onClearDateFilter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = 88.dp + navBarBottomPadding)
                                )
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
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
                                        locale = locale,
                                        onReadingClick = onReadingClick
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

@Composable
private fun CompactHomeLayout(
    state: HomeUiState.Success,
    displayedRingStageIndex: Int,
    animatedRingProgressState: State<Float>,
    animatedWeeklyProgressState: State<Float>,
    visibleQuizBonus: QuizBonusEvent?,
    readings: List<ReadingSummary>,
    onCookieJarClick: () -> Unit,
    onLeaderboardClick: () -> Unit,
    onAdminClick: () -> Unit,
    onDismissAnnouncement: (GlobalAnnouncementConfig) -> Unit,
    onDismissUpdatePrompt: (UpdatePromptConfig) -> Unit,
    onClaimNewYearReward: () -> Unit,
    onDaySelected: (Long) -> Unit,
    onClearDateFilter: () -> Unit,
    onReadingClick: (ReadingSummary) -> Unit,
    onHistoryClick: () -> Unit,
    onLoadMore: () -> Unit,
    activeTab: HomeSheetTab,
    hasExamDot: Boolean,
    onTabSelected: (HomeSheetTab) -> Unit,
    examManifest: List<ExamManifestEntry>,
    examPersistenceState: ExamPersistenceState,
    onExamCardClick: (ExamManifestEntry) -> Unit
) {
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val firstReadingId = remember(readings) { readings.firstOrNull()?.id }
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }
    val shouldLoadMore by remember(state.hasMore) {
        derivedStateOf {
            if (!state.hasMore) return@derivedStateOf false
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 3
        }
    }

    LaunchedEffect(state.selectedDate) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WarmCharcoalBottomSnowdrift(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(96.dp)
        )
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
                displayedRingStageIndex = displayedRingStageIndex,
                animatedRingProgressState = animatedRingProgressState,
                animatedWeeklyProgressState = animatedWeeklyProgressState,
                visibleQuizBonus = visibleQuizBonus,
                isCompact = true,
                onCookieJarClick = onCookieJarClick,
                onLeaderboardClick = onLeaderboardClick,
                onAdminClick = onAdminClick,
                onDismissAnnouncement = onDismissAnnouncement,
                onDismissUpdatePrompt = onDismissUpdatePrompt,
                onClaimNewYearReward = onClaimNewYearReward,
                onDaySelected = onDaySelected
            )
        }

        item(key = "compact_sheet_header", contentType = "sheet_header") {
            val reducedMotion = LocalReducedMotion.current
            ReedSurface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = WarmEditorialColors.SheetIvory,
                modifier = Modifier.fillMaxWidth()
            ) {
                HistorySheetHeader(
                    activeTab = activeTab,
                    unreadQueueCount = state.unreadQueueCount,
                    onTabSelected = onTabSelected,
                    selectedDate = state.selectedDate,
                    showViewAll = readings.isNotEmpty(),
                    isCompact = true,
                    reducedMotion = reducedMotion,
                    onHistoryClick = onHistoryClick,
                    onClearDateFilter = onClearDateFilter
                )
            }
        }

        when (activeTab) {
            HomeSheetTab.TESTS -> {
                if (examManifest.isEmpty()) {
                    item(key = "compact_exams_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(WarmEditorialColors.SheetIvory)
                                .padding(vertical = 32.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.exam_list_empty),
                                style = ReedTheme.typography.bodyMedium,
                                color = WarmEditorialColors.MutedSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    item(
                        key = "compact_exams_booklet_grid",
                        contentType = "exam_grid"
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(WarmEditorialColors.SheetIvory)
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                        ) {
                            ExamBookletGridRow(
                                entries = examManifest,
                                draftsByExamId = examPersistenceState.draftsByExamId,
                                bestAttemptFor = examPersistenceState::bestAttempt,
                                onExamClick = onExamCardClick
                            )
                        }
                    }
                }
            }

            HomeSheetTab.TO_READ -> {
                if (state.queuedReadings.isEmpty()) {
                    item(key = "compact_to_read_empty", contentType = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(WarmEditorialColors.SheetIvory)
                                .padding(vertical = 32.dp)
                        ) {
                            EmptyToReadPlaceholder(modifier = Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    items(
                        items = state.queuedReadings,
                        key = { "compact_queued_${it.id}" },
                        contentType = { "queued_reading_card" }
                    ) { reading ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(WarmEditorialColors.SheetIvory)
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                        ) {
                            EditorialHistoryCard(
                                reading = reading,
                                isFeatured = false,
                                locale = locale,
                                onClick = { onReadingClick(reading) }
                            )
                        }
                    }
                }
            }

            HomeSheetTab.HISTORY -> {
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
                                locale = locale,
                                onClick = { onReadingClick(reading) }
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
private fun ParchmentHeaderSection(
    state: HomeUiState.Success,
    displayedRingStageIndex: Int,
    animatedRingProgressState: State<Float>,
    animatedWeeklyProgressState: State<Float>,
    visibleQuizBonus: QuizBonusEvent?,
    isCompact: Boolean,
    onCookieJarClick: () -> Unit,
    onLeaderboardClick: () -> Unit,
    onAdminClick: () -> Unit,
    onDismissAnnouncement: (GlobalAnnouncementConfig) -> Unit,
    onDismissUpdatePrompt: (UpdatePromptConfig) -> Unit,
    onClaimNewYearReward: () -> Unit,
    onDaySelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    Box(
        modifier = modifier.fillMaxWidth()
    ) {
        FestiveConstellationBackdrop(
            modifier = Modifier.matchParentSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (isCompact) 10.dp else 16.dp)
        ) {
            FestiveTopGarland()
            Spacer(modifier = Modifier.height(if (isCompact) 2.dp else 4.dp))

            ReedToFeedTopBar(
                displayedRingStageIndex = displayedRingStageIndex,
                animatedRingProgressState = animatedRingProgressState,
                showAdminButton = state.isAdmin,
                onAdminClick = onAdminClick,
                showLeaderboardButton = state.leaderboardEnabled,
                onLeaderboardClick = onLeaderboardClick,
                onCookieJarClick = onCookieJarClick
            )

        state.activeAnnouncement?.let { announcement ->
            Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 12.dp))
            HomeEditorialAnnouncementBanner(
                message = announcement.messageFor(appLanguage),
                onDismiss = { onDismissAnnouncement(announcement) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            )
        }

        state.activeUpdatePrompt?.let { updatePrompt ->
            Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 10.dp))
            HomeEditorialUpdateBanner(
                minVersionCode = updatePrompt.minVersionCode,
                onUpdateClick = {
                    val targetUrl = UrlValidator.sanitizeHttpsUrlOrNull(updatePrompt.downloadUrl)
                    if (targetUrl != null && UpdatePromptConfig.isSafeHttpUrl(targetUrl)) {
                        runCatching {
                            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                                if (context !is Activity) {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            }
                            context.startActivity(viewIntent)
                        }
                    }
                },
                onDismiss = { onDismissUpdatePrompt(updatePrompt) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            )
        }

        Spacer(modifier = Modifier.height(if (isCompact) 10.dp else 16.dp))

        StreakCalendarStrip(
            days = state.calendarDays,
            activeDates = state.activeDates,
            todayIndex = state.todayCalendarIndex,
            onDaySelected = onDaySelected
        )

        Spacer(modifier = Modifier.height(if (isCompact) 12.dp else 18.dp))

        WeeklyGoalBlock(
            summary = state.studyProgress,
            animatedWeeklyProgressState = animatedWeeklyProgressState,
            visibleQuizBonus = visibleQuizBonus,
            onClick = onCookieJarClick
        )

        if (state.newYearEvent.visible) {
            Spacer(modifier = Modifier.height(if (isCompact) 10.dp else 14.dp))
            HomeNewYearEventCard(
                event = state.newYearEvent,
                onClaimClick = onClaimNewYearReward,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            )
        }

        }
    }
}

@Composable
private fun HomeNewYearEventCard(
    event: HomeNewYearEventUiState,
    onClaimClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    val gold = festiveGoldColor()
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }
    val subtitleText = remember(event.endDateIso, locale) {
        DateFormatUtil.formatIsoDateEditorial(event.endDateIso, locale)
    }.let { formattedDate ->
        stringResource(R.string.home_ny_event_subtitle_until, formattedDate)
    }

    ReedSurface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, gold.copy(alpha = 0.72f)),
        modifier = modifier.testTag("home_ny_event_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    FestiveFourPointStar(color = gold, size = 10.dp)
                    ReedText(
                        text = stringResource(R.string.home_ny_event_eyebrow),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        ),
                        color = festiveGoldTextColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ReedText(
                    text = stringResource(
                        R.string.home_ny_event_progress,
                        event.cookies.coerceAtMost(event.targetCookies),
                        event.targetCookies
                    ),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.testTag("home_ny_event_progress")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ReedText(
                    text = stringResource(R.string.home_ny_event_title),
                    style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ReedText(
                    text = subtitleText,
                    style = ReedTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(colors.textPrimary.copy(alpha = 0.12f))
            ) {
                if (event.progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(event.progressFraction)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(gold)
                    )
                }
            }

            if (event.unlocked) {
                ReedText(
                    text = stringResource(R.string.home_ny_event_unlocked),
                    style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = gold,
                    modifier = Modifier.testTag("home_ny_event_unlocked_label")
                )
            } else if (event.canClaim) {
                ReedButton(
                    onClick = onClaimClick,
                    enabled = !event.isClaiming,
                    shape = CircleShape,
                    containerColor = colors.accentDark,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("home_ny_event_claim_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        if (event.isClaiming) {
                            ReedCircularProgressIndicator(
                                color = colors.onAccentDark,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        ReedText(
                            text = stringResource(R.string.home_ny_event_claim),
                            style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onAccentDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeEditorialAnnouncementBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    val hairline = colors.textPrimary.copy(alpha = 0.16f)
    ReedSurface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, hairline),
        modifier = modifier.testTag("home_announcement_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
        ) {
            ReedIcon(
                imageVector = ReedIcons.Campaign,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                ReedText(
                    text = stringResource(R.string.home_announcement_title),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    ),
                    color = colors.textSecondary
                )
                ReedText(
                    text = message,
                    style = ReedTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
            ReedIconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_announcement_dismiss_btn")
            ) {
                ReedIcon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.home_announcement_dismiss),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeEditorialUpdateBanner(
    minVersionCode: Int,
    onUpdateClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    val hairline = colors.textPrimary.copy(alpha = 0.16f)
    ReedSurface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, hairline),
        modifier = modifier.testTag("home_update_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
        ) {
            ReedIcon(
                imageVector = ReedIcons.SystemUpdate,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                ReedText(
                    text = stringResource(R.string.home_update_title),
                    style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                ReedText(
                    text = stringResource(R.string.home_update_body, minVersionCode),
                    style = ReedTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            ReedButton(
                onClick = onUpdateClick,
                shape = CircleShape,
                containerColor = colors.accentDark,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .testTag("home_update_action_btn")
            ) {
                ReedText(
                    text = stringResource(R.string.home_update_action),
                    style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onAccentDark,
                    maxLines = 1
                )
            }
            ReedIconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_update_dismiss_btn")
            ) {
                ReedIcon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.home_update_dismiss),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ReedToFeedTopBar(
    displayedRingStageIndex: Int,
    animatedRingProgressState: State<Float>,
    showAdminButton: Boolean,
    onAdminClick: () -> Unit,
    showLeaderboardButton: Boolean,
    onLeaderboardClick: () -> Unit,
    onCookieJarClick: () -> Unit
) {
    val ringAccent = WarmEditorialColors.InkBlack
    val ringTrack = remember(ringAccent) { ringAccent.copy(alpha = 0.20f) }
    val ringDescription = stringResource(R.string.home_rabbit_logo_desc)
    val stageStateDescription = stringResource(R.string.leaderboard_stage_value, displayedRingStageIndex + 1)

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
                letterSpacing = (-0.5).sp
            ),
            color = WarmEditorialColors.TextOnParchment,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
                .testTag("home_title")
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showAdminButton) {
                ReedSurface(
                    onClick = onAdminClick,
                    shape = CircleShape,
                    color = ReedTheme.colors.surface,
                    border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_admin_btn")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.AdminShield,
                            contentDescription = stringResource(R.string.home_admin_desc),
                            tint = ReedTheme.colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (showLeaderboardButton) {
                ReedSurface(
                    onClick = onLeaderboardClick,
                    shape = CircleShape,
                    color = ReedTheme.colors.surface,
                    border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_leaderboard_btn")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.EmojiEvents,
                            contentDescription = stringResource(R.string.home_leaderboard_desc),
                            tint = ReedTheme.colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Box(contentAlignment = Alignment.Center) {
                FestiveSparkleCluster(
                    color = ringAccent,
                    tag = "festive_rabbit_sparkle",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-4).dp)
                        .size(16.dp)
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onCookieJarClick)
                        .semantics {
                            contentDescription = ringDescription
                            stateDescription = stageStateDescription
                        }
                        .testTag("home_rabbit_ring_button")
                ) {
                    ReedSurface(
                        shape = CircleShape,
                        color = WarmEditorialColors.ParchmentDeep,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_reed_rabbit),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(WarmEditorialColors.TextOnParchment),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(width = 24.dp, height = 18.dp)
                                    .testTag("home_rabbit_logo")
                            )
                        }
                    }

                    val density = LocalDensity.current
                    val ringStroke = remember(density) {
                        Stroke(width = with(density) { 2.75.dp.toPx() }, cap = StrokeCap.Round)
                    }

                    Canvas(
                        modifier = Modifier
                            .size(46.dp)
                            .testTag("home_rabbit_progress_ring")
                    ) {
                        drawArc(
                            color = ringTrack,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = ringStroke
                        )
                        val progress = animatedRingProgressState.value.coerceIn(0f, 1f)
                        if (progress > 0f) {
                            drawArc(
                                color = ringAccent,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = ringStroke
                            )
                        }
                    }
                }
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
            val isActive = day.isActive
            val containerColor = if (day.isSelected) {
                WarmEditorialColors.InkBlack
            } else {
                WarmEditorialColors.ParchmentDeep.copy(alpha = 0.65f)
            }

            val borderStroke = when {
                day.isSelected -> null
                day.isToday -> BorderStroke(1.dp, WarmEditorialColors.BorderStrong)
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

                    val showGoldStars = isNewYearDecorEnabled()
                    val activeStarColor = if (day.isSelected) {
                        if (ReedTheme.colors.isDark) FestiveGoldCrispCream else FestiveGoldWarmCharcoal
                    } else {
                        festiveGoldColor()
                    }
                    if (isActive && showGoldStars) {
                        FestiveFourPointStar(
                            color = activeStarColor,
                            size = 9.dp,
                            modifier = Modifier.testTag("calendar_day_active_${day.epochDay}")
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(if (showGoldStars) 9.dp else 5.dp)
                                .then(
                                    if (!showGoldStars) {
                                        Modifier.background(
                                            color = activeMarkerColor,
                                            shape = CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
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
}

@Composable
private fun WeeklyGoalBlock(
    summary: StudyProgressSummary,
    animatedWeeklyProgressState: State<Float>,
    visibleQuizBonus: QuizBonusEvent?,
    onClick: () -> Unit
) {
    val counterLabel = pluralStringResource(
        R.plurals.widget_weekly_cookies_progress,
        summary.weeklyTarget,
        summary.weeklyCookies.coerceAtLeast(0),
        summary.weeklyTarget
    )
    val barShape = remember { RoundedCornerShape(3.dp) }
    val statusText = when (summary.weeklyStatus) {
        WeeklyGoalStatus.READY_TO_START -> stringResource(R.string.home_weekly_status_ready)
        WeeklyGoalStatus.IN_PROGRESS -> stringResource(R.string.home_weekly_status_in_progress)
        WeeklyGoalStatus.GOAL_REACHED -> stringResource(R.string.home_weekly_status_goal_reached)
    }

    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .reedPressScale(interactionSource = interactionSource, pressedScale = 0.975f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 24.dp, vertical = 2.dp)
            .testTag("weekly_goal_card")
    ) {
        ReedText(
            text = stringResource(R.string.home_weekly_goal_label),
            style = ReedTheme.typography.labelSmall.copy(
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.Bold
            ),
            color = WarmEditorialColors.MutedSecondary,
            modifier = Modifier.testTag("weekly_goal_label")
        )

        Spacer(modifier = Modifier.height(3.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                ReedText(
                    text = counterLabel,
                    style = ReedTheme.typography.headlineSmall,
                    color = WarmEditorialColors.TextOnParchment,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_study_progress_label")
                )

                AnimatedVisibility(
                    visible = visibleQuizBonus != null,
                    enter = fadeIn(tween(durationMillis = 250)),
                    exit = fadeOut(tween(durationMillis = 450))
                ) {
                    val bonus = visibleQuizBonus
                    if (bonus != null) {
                        ReedSurface(
                            shape = CircleShape,
                            color = WarmEditorialColors.InkBlack,
                            modifier = Modifier.testTag("weekly_bonus_badge")
                        ) {
                            ReedText(
                                text = StudyProgressCalculator.formatQuizBonusBadge(
                                    bonusCookies = bonus.bonusCookies
                                ),
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = WarmEditorialColors.OnInkBlack,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            ReedText(
                text = "${summary.weeklyPercentage}%",
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = WarmEditorialColors.MutedSecondary,
                modifier = Modifier.testTag("weekly_goal_percent")
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        val newYearDecor = isNewYearDecorEnabled()
        val progressFillColor = if (newYearDecor) festiveGoldColor() else ReedTheme.colors.progressFill
        val tipStarPath = remember { Path() }

        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(barShape)
                    .background(ReedTheme.colors.progressTrack)
                    .testTag("home_study_progress_bar")
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val fraction = animatedWeeklyProgressState.value.coerceIn(0f, 1f)
                            val fillWidth = size.width * fraction
                            if (fillWidth > 0f && size.height > 0f) {
                                val cornerPx = size.height * 0.5f
                                val startX = if (layoutDirection == LayoutDirection.Rtl) {
                                    size.width - fillWidth
                                } else {
                                    0f
                                }
                                drawRoundRect(
                                    color = progressFillColor,
                                    topLeft = Offset(startX, 0f),
                                    size = Size(fillWidth, size.height),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                            }
                        }
                        .testTag("home_study_progress_fill")
                )
            }

            if (newYearDecor) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val fraction = animatedWeeklyProgressState.value.coerceIn(0f, 1f)
                    if (fraction > 0.01f && size.width > 0f) {
                        val radiusPx = 4.6f * density
                        val tipX = (size.width * fraction).coerceIn(radiusPx, (size.width - radiusPx).coerceAtLeast(radiusPx))
                        buildFourPointStarGeometry(
                            path = tipStarPath,
                            cx = tipX,
                            cy = size.height * 0.5f,
                            outerRadius = radiusPx,
                            innerRadius = radiusPx * 0.28f
                        )
                        drawPath(path = tipStarPath, color = progressFillColor, style = Fill)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        var showStampTooltip by remember { mutableStateOf(false) }

        @OptIn(ExperimentalLayoutApi::class)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useFlowLayout = summary.spareCarrotsCount > 0 || maxWidth < 390.dp
            if (useFlowLayout) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StreakDaysBadgePill(
                        currentStreakDays = summary.currentStreakDays,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    ReedText(
                        text = statusText,
                        style = ReedTheme.typography.bodySmall,
                        color = ReedTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("home_mission_status")
                    )
                    WeeklyStampsIndicator(
                        filledCount = summary.weeklyValidArticlesCount.coerceAtMost(StudyProgressCalculator.WEEKLY_STAMP_TARGET),
                        sealClaimed = summary.weeklySealClaimed,
                        spareCarrotsCount = summary.spareCarrotsCount,
                        onClick = { showStampTooltip = !showStampTooltip },
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StreakDaysBadgePill(currentStreakDays = summary.currentStreakDays)
                    ReedText(
                        text = statusText,
                        style = ReedTheme.typography.bodySmall,
                        color = ReedTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_mission_status")
                    )
                    WeeklyStampsIndicator(
                        filledCount = summary.weeklyValidArticlesCount.coerceAtMost(StudyProgressCalculator.WEEKLY_STAMP_TARGET),
                        sealClaimed = summary.weeklySealClaimed,
                        spareCarrotsCount = summary.spareCarrotsCount,
                        onClick = { showStampTooltip = !showStampTooltip }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showStampTooltip,
            enter = fadeIn(tween(180)) + expandVertically(tween(200, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing))
        ) {
            ReedSurface(
                onClick = { showStampTooltip = false },
                shape = RoundedCornerShape(12.dp),
                color = if (ReedTheme.colors.isDark) Color(0xFF1C1A17) else ReedTheme.colors.surface,
                border = BorderStroke(
                    1.dp,
                    if (ReedTheme.colors.isDark) Color(0xFF2D2924) else ReedTheme.colors.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("weekly_stamps_tooltip")
            ) {
                ReedText(
                    text = stringResource(R.string.home_weekly_articles_tooltip),
                    style = ReedTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = WarmEditorialColors.MutedSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }
    }
}

@Composable
private fun StreakDaysBadgePill(
    currentStreakDays: Int,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        shape = CircleShape,
        color = WarmEditorialColors.InkBlack,
        modifier = modifier.testTag("streak_days_badge")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            ReedIcon(
                imageVector = ReedIcons.CalendarToday,
                contentDescription = null,
                tint = WarmEditorialColors.OnInkBlack,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            ReedText(
                text = pluralStringResource(
                    R.plurals.home_streak_days,
                    currentStreakDays,
                    currentStreakDays
                ),
                style = ReedTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp
                ),
                color = WarmEditorialColors.OnInkBlack
            )
        }
    }
}

@Composable
private fun WeeklyStampsIndicator(
    filledCount: Int,
    sealClaimed: Boolean,
    spareCarrotsCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeFilled = filledCount.coerceIn(0, StudyProgressCalculator.WEEKLY_STAMP_TARGET)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .reedMinTouchTarget()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("weekly_stamps_row")
    ) {
        ReedSurface(
            shape = CircleShape,
            color = ReedTheme.colors.surface,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                for (index in 0 until StudyProgressCalculator.WEEKLY_STAMP_TARGET) {
                    val isFilled = index < safeFilled
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (isFilled) ReedTheme.colors.accentDark else Color.Transparent
                            )
                            .then(
                                if (isFilled) {
                                    Modifier
                                } else {
                                    Modifier.border(1.dp, ReedTheme.colors.cardBorder, CircleShape)
                                }
                            )
                            .testTag("weekly_stamp_${index + 1}")
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                ReedText(
                    text = if (sealClaimed) {
                        stringResource(R.string.home_weekly_articles_done)
                    } else {
                        stringResource(R.string.home_weekly_articles_progress, safeFilled)
                    },
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (sealClaimed) ReedTheme.colors.textPrimary else ReedTheme.colors.textSecondary,
                    maxLines = 1
                )
                if (spareCarrotsCount > 0) {
                    ReedText(
                        text = "· ${stringResource(R.string.home_spare_carrots_short, spareCarrotsCount)}",
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = ReedTheme.colors.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.testTag("home_spare_carrots_badge")
                    )
                }
            }
        }
    }
}

@Composable
private fun HistorySheetHeader(
    activeTab: HomeSheetTab,
    unreadQueueCount: Int,
    onTabSelected: (HomeSheetTab) -> Unit,
    selectedDate: Long?,
    showViewAll: Boolean,
    isCompact: Boolean,
    reducedMotion: Boolean,
    onHistoryClick: () -> Unit,
    onClearDateFilter: () -> Unit
) {
    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }
    val density = LocalDensity.current
    val tabIndicatorColor = if (ReedTheme.colors.isDark) Color(0xFFE8E0CC) else Color(0xFF2B2118)
    val tabPositionsPx = remember { mutableStateMapOf<HomeSheetTab, Pair<Float, Float>>() }

    val selectedMetrics = tabPositionsPx[activeTab]
    val targetIndicatorX: Dp = selectedMetrics?.let { with(density) { it.first.toDp() } } ?: 0.dp
    val targetIndicatorWidth: Dp = selectedMetrics?.let { with(density) { it.second.toDp() } } ?: 0.dp

    val animatedIndicatorX by animateDpAsState(
        targetValue = targetIndicatorX,
        animationSpec = if (reducedMotion || selectedMetrics == null) {
            snap()
        } else {
            tween(durationMillis = 220, easing = FastOutSlowInEasing)
        },
        label = "home_tab_indicator_x"
    )
    val animatedIndicatorWidth by animateDpAsState(
        targetValue = targetIndicatorWidth,
        animationSpec = if (reducedMotion || selectedMetrics == null) {
            snap()
        } else {
            tween(durationMillis = 220, easing = FastOutSlowInEasing)
        },
        label = "home_tab_indicator_w"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 20.dp,
                end = 12.dp,
                top = if (isCompact) 10.dp else 14.dp,
                bottom = if (isCompact) 6.dp else 10.dp
            )
    ) {
        val isNarrow = maxWidth < 360.dp
        val tabSpacing = if (isNarrow) 12.dp else 16.dp
        val tabFontSize = if (isNarrow) 17.sp else 19.sp

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(tabSpacing),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SheetTabItem(
                        label = stringResource(R.string.home_history_title),
                        selected = activeTab == HomeSheetTab.HISTORY,
                        fontSize = tabFontSize,
                        badgeCount = 0,
                        onClick = { onTabSelected(HomeSheetTab.HISTORY) },
                        testTag = "home_tab_history",
                        modifier = Modifier.onGloballyPositioned { coords ->
                            tabPositionsPx[HomeSheetTab.HISTORY] =
                                coords.positionInParent().x to coords.size.width.toFloat()
                        }
                    )
                    SheetTabItem(
                        label = stringResource(R.string.home_tests_tab_title),
                        selected = activeTab == HomeSheetTab.TESTS,
                        fontSize = tabFontSize,
                        badgeCount = 0,
                        onClick = { onTabSelected(HomeSheetTab.TESTS) },
                        testTag = "home_tab_tests",
                        modifier = Modifier.onGloballyPositioned { coords ->
                            tabPositionsPx[HomeSheetTab.TESTS] =
                                coords.positionInParent().x to coords.size.width.toFloat()
                        }
                    )
                    SheetTabItem(
                        label = stringResource(R.string.home_to_read_tab_title),
                        selected = activeTab == HomeSheetTab.TO_READ,
                        fontSize = tabFontSize,
                        badgeCount = unreadQueueCount,
                        onClick = { onTabSelected(HomeSheetTab.TO_READ) },
                        testTag = "home_tab_to_read",
                        modifier = Modifier.onGloballyPositioned { coords ->
                            tabPositionsPx[HomeSheetTab.TO_READ] =
                                coords.positionInParent().x to coords.size.width.toFloat()
                        }
                    )
                }

                // Smooth physically gliding underline synced to the active tab's measured bounds
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                ) {
                    if (selectedMetrics != null && animatedIndicatorWidth > 0.dp) {
                        Box(
                            modifier = Modifier
                                .offset(x = animatedIndicatorX)
                                .width(animatedIndicatorWidth)
                                .height(2.dp)
                                .background(tabIndicatorColor, CircleShape)
                                .testTag("home_tab_sliding_indicator")
                        )
                    }
                }
            }

            if (activeTab == HomeSheetTab.HISTORY) {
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
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                ReedText(
                                    text = formattedDate,
                                    style = ReedTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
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
                                    modifier = Modifier.size(13.dp)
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
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.home_view_all),
                                style = ReedTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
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
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTabItem(
    label: String,
    selected: Boolean,
    fontSize: androidx.compose.ui.unit.TextUnit,
    badgeCount: Int,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .reedMinTouchTarget()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(vertical = 4.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            androidx.compose.foundation.text.BasicText(
                text = label,
                style = ReedTheme.typography.headlineMedium.copy(
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.2f,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) WarmEditorialColors.TextOnSheet else WarmEditorialColors.MutedSecondary
                ),
                maxLines = 1,
                softWrap = false
            )
            if (badgeCount > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDDD4C1))
                        .padding(horizontal = 6.dp)
                        .testTag("${testTag}_badge")
                ) {
                    androidx.compose.foundation.text.BasicText(
                        text = badgeCount.toString(),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = Color(0xFF141210),
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyToReadPlaceholder(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ReedIcon(
            imageVector = ReedIcons.Schedule,
            contentDescription = null,
            tint = WarmEditorialColors.MutedSecondary.copy(alpha = 0.65f),
            modifier = Modifier.size(30.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        ReedText(
            text = stringResource(R.string.home_to_read_empty),
            style = ReedTheme.typography.bodyMedium,
            color = WarmEditorialColors.MutedSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("home_to_read_empty")
        )
    }
}

private fun LazyListScope.historyReadingsItems(
    readings: List<ReadingSummary>,
    locale: Locale = Locale.getDefault(),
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
            locale = locale,
            onClick = { onReadingClick(reading) }
        )
    }
}

@Composable
private fun EditorialHistoryCard(
    reading: ReadingSummary,
    isFeatured: Boolean,
    locale: Locale,
    onClick: () -> Unit
) {
    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = WarmEditorialColors.CardWhite,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        pressScale = 0.985f,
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
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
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
                            maxLines = 1,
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
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (reading.isPinned) {
                        ReedIcon(
                            imageVector = ReedIcons.PushPinFilled,
                            contentDescription = stringResource(R.string.badge_pinned),
                            tint = festiveGoldColor(),
                            modifier = Modifier
                                .size(14.dp)
                                .testTag("home_pinned_indicator_${reading.id}")
                        )
                    }

                    ArticleStatusPill(reading = reading)
                }

                val dateLabel = remember(reading.createdAt, locale) {
                    DateFormatUtil.formatEditorialDate(reading.createdAt, locale)
                }
                val studyTimeLabel = formatArticleStudyTime(reading.studySeconds)
                val metaLabel = if (studyTimeLabel != null) {
                    "$dateLabel · $studyTimeLabel"
                } else {
                    dateLabel
                }
                ReedText(
                    text = metaLabel,
                    style = ReedTheme.typography.labelSmall,
                    color = WarmEditorialColors.MutedSecondary,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            ReedText(
                text = reading.title,
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = WarmEditorialColors.TextOnSheet,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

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

                ReedText(
                    text = articleActionText(reading),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = if (isFeatured || reading.isCompleted || reading.answeredCount > 0) {
                            FontWeight.Bold
                        } else {
                            FontWeight.SemiBold
                        }
                    ),
                    color = WarmEditorialColors.TextOnSheet,
                    maxLines = 1,
                    modifier = Modifier.testTag("home_article_action_${reading.id}")
                )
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
                imageVector = ReedIcons.CalendarToday,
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
                imageVector = ReedIcons.MenuBook,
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
    dueFlashcardCount: Int,
    onToggle: () -> Unit,
    onCreateClick: () -> Unit,
    onSavedClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fabRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = if (reducedMotion) snap() else EditorialSpring,
        label = "fab_rotation"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (expanded) {
            FloatingMenuOptionsColumn(
                dueFlashcardCount = dueFlashcardCount,
                onCreateClick = onCreateClick,
                onSavedClick = onSavedClick,
                onHistoryClick = onHistoryClick,
                onSettingsClick = onSettingsClick
            )
        }

        Box {
            FestiveSparkleCluster(
                color = WarmEditorialColors.InkBlack,
                tag = "festive_fab_sparkle",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-14).dp, y = (-4).dp)
                    .size(20.dp)
            )

            ReedSurface(
                onClick = onToggle,
                shape = CircleShape,
                color = WarmEditorialColors.InkBlack,
                pressScale = 0.92f,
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
}

@Composable
private fun FloatingMenuOptionsColumn(
    dueFlashcardCount: Int,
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
            staggerIndex = 3,
            testTag = "menu_option_create"
        )
        FloatingMenuOption(
            label = stringResource(R.string.home_menu_saved),
            icon = ReedIcons.BookmarkBorder,
            onClick = onSavedClick,
            badgeCount = dueFlashcardCount,
            badgeColor = Color(0xFFDDD4C1),
            badgeTextColor = Color(0xFF141210),
            showFestiveAccent = true,
            staggerIndex = 2,
            testTag = "menu_option_saved"
        )
        FloatingMenuOption(
            label = stringResource(R.string.home_menu_history),
            icon = ReedIcons.History,
            onClick = onHistoryClick,
            staggerIndex = 1,
            testTag = "menu_option_history"
        )
        FloatingMenuOption(
            label = stringResource(R.string.home_menu_settings),
            icon = Icons.Default.Settings,
            onClick = onSettingsClick,
            showFestiveAccent = true,
            staggerIndex = 0,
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
    badgeCount: Int = 0,
    badgeColor: Color? = null,
    badgeTextColor: Color? = null,
    showFestiveAccent: Boolean = false,
    staggerIndex: Int = 0,
    testTag: String
) {
    val reducedMotion = LocalReducedMotion.current
    val revealProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val density = LocalDensity.current
    val offsetYPx = with(density) { 12.dp.toPx() }

    LaunchedEffect(reducedMotion, staggerIndex) {
        if (reducedMotion) {
            revealProgress.snapTo(1f)
        } else {
            if (staggerIndex > 0) {
                delay(staggerIndex.toLong() * ReedMotionDuration.FAB_STAGGER)
            }
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = EditorialSpring
            )
        }
    }

    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = ReedTheme.colors.background,
        border = BorderStroke(1.dp, WarmEditorialColors.BorderStrong),
        pressScale = 0.96f,
        modifier = Modifier
            .graphicsLayer {
                val p = revealProgress.value
                alpha = p.coerceIn(0f, 1f)
                val s = 0.85f + 0.15f * p
                scaleX = s
                scaleY = s
                translationY = offsetYPx * (1f - p)
            }
            .reedMinTouchTarget()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (badgeCount > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeColor ?: WarmEditorialColors.InkBlack)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                        .testTag("${testTag}_badge")
                ) {
                    ReedText(
                        text = badgeCount.toString(),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = badgeTextColor ?: WarmEditorialColors.OnInkBlack,
                        maxLines = 1
                    )
                }
            }
            ReedText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = WarmEditorialColors.TextOnSheet
            )
            Box {
                ReedIcon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = WarmEditorialColors.TextOnSheet,
                    modifier = Modifier.size(18.dp)
                )
                if (showFestiveAccent) {
                    FestiveTinyStar(
                        color = WarmEditorialColors.TextOnSheet,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 5.dp, y = (-4).dp)
                            .size(9.dp)
                    )
                }
            }
        }
    }
}
