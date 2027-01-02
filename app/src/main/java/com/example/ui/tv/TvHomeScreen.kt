package com.example.ui.tv

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.ExamManifestEntry
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamPersistenceState
import com.example.domain.model.ReadingSummary
import com.example.ui.common.DateFormatUtil
import com.example.ui.home.HomeUiState
import com.example.ui.home.HomeViewModel
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Dedicated 10-foot landscape Android TV Home & TOPIK Exams hub.
 * Uses a persistent left navigation rail and horizontal editorial shelves.
 */
@Composable
fun TvHomeScreen(
    viewModel: HomeViewModel,
    onReadingClick: (ReadingSummary) -> Unit,
    onCreateClick: () -> Unit,
    onSavedClick: () -> Unit,
    onFlashcardsClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCookieJarClick: () -> Unit,
    onLeaderboardClick: () -> Unit,
    examManifest: List<ExamManifestEntry>,
    examPersistenceState: ExamPersistenceState,
    onStartExam: (examId: String, mode: ExamMode, restart: Boolean) -> Unit,
    onOpenExamAttempt: (examId: String, attemptId: String) -> Unit,
    dueFlashcardCount: Int,
    openToExamsInitial: Boolean = false
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors
    val registry = LocalTvFocusRegistry.current

    var railDestination by rememberSaveable {
        mutableStateOf(if (openToExamsInitial) TvRailDestination.EXAMS else TvRailDestination.HOME)
    }
    var selectedExamForMode by remember { mutableStateOf<ExamManifestEntry?>(null) }

    val railInitialFocus = remember { FocusRequester() }
    val heroFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        val target = if (registry?.get("tv_home") == "hero") heroFocus else railInitialFocus
        runCatching { target.requestFocus() }
    }

    val state = uiState as? HomeUiState.Success
    val queueCount = state?.unreadQueueCount ?: 0
    val showLeaderboard = state?.leaderboardEnabled ?: true

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("tv_home_screen")
    ) {
        TvNavigationRail(
            selected = railDestination,
            onSelect = { dest ->
                when (dest) {
                    TvRailDestination.HOME -> railDestination = TvRailDestination.HOME
                    TvRailDestination.EXAMS -> railDestination = TvRailDestination.EXAMS
                    TvRailDestination.CREATE -> onCreateClick()
                    TvRailDestination.VOCABULARY -> onSavedClick()
                    TvRailDestination.FLASHCARDS -> onFlashcardsClick()
                    TvRailDestination.HISTORY -> onHistoryClick()
                    TvRailDestination.LEADERBOARD -> onLeaderboardClick()
                    TvRailDestination.SETTINGS -> onSettingsClick()
                }
            },
            dueFlashcardCount = dueFlashcardCount,
            queueCount = queueCount,
            showLeaderboard = showLeaderboard,
            initialFocusRequester = railInitialFocus
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = metrics.safeHorizontal, vertical = metrics.safeVertical)
        ) {
            when {
                uiState is HomeUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ReedCircularProgressIndicator(
                            color = rememberTvPalette().gold,
                            strokeWidth = 3.dp
                        )
                    }
                }
                railDestination == TvRailDestination.EXAMS -> {
                    TvExamsHubPane(
                        examManifest = examManifest,
                        examPersistenceState = examPersistenceState,
                        onSelectExam = { entry -> selectedExamForMode = entry }
                    )
                }
                state != null -> {
                    TvHomeDashboardPane(
                        state = state,
                        dueFlashcardCount = dueFlashcardCount,
                        examManifest = examManifest,
                        examPersistenceState = examPersistenceState,
                        heroFocusRequester = heroFocus,
                        onReadingClick = onReadingClick,
                        onCreateClick = onCreateClick,
                        onFlashcardsClick = onFlashcardsClick,
                        onCookieJarClick = onCookieJarClick,
                        onOpenExamsTab = { railDestination = TvRailDestination.EXAMS },
                        onSelectExam = { entry -> selectedExamForMode = entry }
                    )
                }
            }
        }
    }

    selectedExamForMode?.let { entry ->
        val hasDraft = examPersistenceState.draftsByExamId.containsKey(entry.examId)
        val lastAttempt = examPersistenceState.attemptsFor(entry.examId).firstOrNull()
        val appLanguage = LocalAppLanguage.current
        TvDialogFrame(
            title = entry.titleKo,
            subtitle = if (appLanguage == AppLanguage.RUSSIAN) {
                entry.subtitleRu.ifBlank { entry.subtitleEn }
            } else {
                entry.subtitleEn
            },
            onDismiss = { selectedExamForMode = null }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasDraft) {
                    TvActionButton(
                        label = stringResource(R.string.tv_mode_continue),
                        icon = Icons.Filled.PlayArrow,
                        onClick = {
                            val draft = examPersistenceState.draftsByExamId[entry.examId]
                            selectedExamForMode = null
                            onStartExam(entry.examId, draft?.mode ?: ExamMode.TIMED_EXAM, false)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tv_exam_resume_btn")
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.tv_mode_timed),
                    isPrimary = !hasDraft,
                    onClick = {
                        selectedExamForMode = null
                        onStartExam(entry.examId, ExamMode.TIMED_EXAM, true)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tv_exam_timed_btn")
                )
                TvActionButton(
                    label = stringResource(R.string.tv_mode_free),
                    isPrimary = false,
                    onClick = {
                        selectedExamForMode = null
                        onStartExam(entry.examId, ExamMode.FREE_REVIEW, true)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tv_exam_free_btn")
                )
                if (lastAttempt != null) {
                    TvActionButton(
                        label = "${stringResource(R.string.tv_mode_results)} · ${lastAttempt.score}/${lastAttempt.totalPoints}",
                        isPrimary = false,
                        onClick = {
                            selectedExamForMode = null
                            onOpenExamAttempt(entry.examId, lastAttempt.attemptId)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.common_cancel),
                    isPrimary = false,
                    onClick = { selectedExamForMode = null },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun TvHomeDashboardPane(
    state: HomeUiState.Success,
    dueFlashcardCount: Int,
    examManifest: List<ExamManifestEntry>,
    examPersistenceState: ExamPersistenceState,
    heroFocusRequester: FocusRequester,
    onReadingClick: (ReadingSummary) -> Unit,
    onCreateClick: () -> Unit,
    onFlashcardsClick: () -> Unit,
    onCookieJarClick: () -> Unit,
    onOpenExamsTab: () -> Unit,
    onSelectExam: (ExamManifestEntry) -> Unit
) {
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val progress = state.studyProgress
    val heroReading = state.nextQueuedReading ?: state.historyReadings.firstOrNull { !it.isCompleted }
        ?: state.historyReadings.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(metrics.sectionGap),
        contentPadding = PaddingValues(bottom = 18.dp)
    ) {
        // Hero Editorial Featured Card
        item(key = "hero") {
            TvFocusableCard(
                onClick = {
                    if (heroReading != null) onReadingClick(heroReading) else onCreateClick()
                },
                shape = RoundedCornerShape(metrics.cardRadius + 4.dp),
                containerColor = tvPalette.panelSurface,
                focusedContainerColor = tvPalette.focusSurface,
                borderColor = tvPalette.gold.copy(alpha = 0.45f),
                focusedBorderColor = tvPalette.focusRing,
                focusStroke = metrics.focusStroke,
                focusRequester = heroFocusRequester,
                screenKey = "tv_home",
                itemKey = "hero",
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_home_hero_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = if (metrics.isCompact720p) 20.dp else 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReedText(
                            text = if (heroReading != null) {
                                "${stringResource(R.string.tv_continue_reading).uppercase()} · ${heroReading.level.displayName}"
                            } else {
                                stringResource(R.string.tv_start_new_reading).uppercase()
                            },
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            ),
                            color = tvPalette.gold
                        )
                        TvKoreanText(
                            text = heroReading?.title?.ifBlank { heroReading.topic }
                                ?: stringResource(R.string.tv_start_new_reading),
                            fontSize = metrics.heroTitleSize,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                        if (heroReading != null && heroReading.snippet.isNotBlank()) {
                            ReedText(
                                text = heroReading.snippet,
                                style = ReedTheme.typography.bodyMedium.copy(fontSize = (metrics.labelSize.value + 1f).sp),
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(tvPalette.gold, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ReedText(
                                        text = if (heroReading != null) {
                                            stringResource(R.string.tv_continue_reading)
                                        } else {
                                            stringResource(R.string.tv_start_new_reading)
                                        },
                                        style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = tvPalette.onGold
                                    )
                                }
                            }
                            if (heroReading != null && heroReading.totalQuestions > 0) {
                                ReedText(
                                    text = "${heroReading.answeredCount}/${heroReading.totalQuestions}",
                                    style = ReedTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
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
                        modifier = Modifier.size(if (metrics.isCompact720p) 96.dp else 124.dp)
                    )
                }
            }
        }

        // KPI Strip
        item(key = "stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(metrics.contentGap)
            ) {
                TvStatTile(
                    label = stringResource(R.string.tv_streak_label),
                    value = "${progress.currentStreakDays}d",
                    sublabel = "Best ${progress.bestStreakDays}d",
                    modifier = Modifier.weight(1f),
                    onClick = onCookieJarClick
                )
                TvStatTile(
                    label = stringResource(R.string.tv_cookies_label),
                    value = progress.totalCookies.toString(),
                    sublabel = "${progress.weeklyCookies}/${progress.weeklyTarget}",
                    modifier = Modifier.weight(1f),
                    onClick = onCookieJarClick
                )
                TvStatTile(
                    label = stringResource(R.string.tv_due_cards_label),
                    value = dueFlashcardCount.toString(),
                    sublabel = stringResource(R.string.tv_nav_flashcards),
                    modifier = Modifier.weight(1f),
                    onClick = onFlashcardsClick
                )
                TvStatTile(
                    label = stringResource(R.string.tv_nav_exams),
                    value = examManifest.size.toString(),
                    sublabel = "TOPIK II",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenExamsTab
                )
            }
        }

        // Reading Queue Shelf
        if (state.queuedReadings.isNotEmpty()) {
            item(key = "queue_header") {
                TvSectionTitle(
                    title = stringResource(R.string.tv_reading_queue),
                    trailing = state.queuedReadings.size.toString()
                )
            }
            item(key = "queue_shelf") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(metrics.contentGap),
                    contentPadding = PaddingValues(end = 24.dp)
                ) {
                    items(state.queuedReadings, key = { "q_${it.id}" }) { reading ->
                        TvReadingShelfCard(
                            reading = reading,
                            onClick = { onReadingClick(reading) },
                            screenKey = "tv_home"
                        )
                    }
                }
            }
        }

        // Recent Readings Shelf
        item(key = "recent_header") {
            TvSectionTitle(
                title = stringResource(R.string.tv_recent_readings),
                trailing = if (state.historyReadings.isNotEmpty()) state.historyReadings.size.toString() else null
            )
        }
        item(key = "recent_shelf") {
            if (state.historyReadings.isEmpty()) {
                TvEmptyPanel(
                    title = stringResource(R.string.tv_recent_readings),
                    message = stringResource(R.string.home_to_read_empty),
                    actionLabel = stringResource(R.string.tv_start_new_reading),
                    onAction = onCreateClick
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(metrics.contentGap),
                    contentPadding = PaddingValues(end = 24.dp)
                ) {
                    items(state.historyReadings, key = { "r_${it.id}" }) { reading ->
                        TvReadingShelfCard(
                            reading = reading,
                            onClick = { onReadingClick(reading) },
                            screenKey = "tv_home"
                        )
                    }
                    item(key = "create_tile") {
                        TvFocusableCard(
                            onClick = onCreateClick,
                            shape = RoundedCornerShape(metrics.cardRadius),
                            containerColor = tvPalette.panelSurface,
                            modifier = Modifier
                                .width(metrics.shelfCardWidth * 0.72f)
                                .height(152.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                com.example.ui.theme.ReedIcon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.tv_start_new_reading),
                                    tint = tvPalette.gold,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                ReedText(
                                    text = stringResource(R.string.tv_start_new_reading),
                                    style = ReedTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick TOPIK II Exams Shelf
        if (examManifest.isNotEmpty()) {
            item(key = "exams_header") {
                TvSectionTitle(
                    title = stringResource(R.string.tv_exams_shelf),
                    trailing = "${examManifest.size}"
                )
            }
            item(key = "exams_shelf") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(metrics.contentGap),
                    contentPadding = PaddingValues(end = 24.dp)
                ) {
                    items(examManifest, key = { "exam_${it.examId}" }) { entry ->
                        TvExamCard(
                            entry = entry,
                            persistence = examPersistenceState,
                            onClick = { onSelectExam(entry) },
                            modifier = Modifier.width(metrics.shelfCardWidth)
                        )
                    }
                }
            }
        }

        item(key = "hints") {
            TvKeyHintBar(
                hints = listOf(
                    "▲▼◀▶" to stringResource(R.string.tv_hint_move),
                    "OK" to stringResource(R.string.tv_hint_select),
                    "BACK" to stringResource(R.string.tv_hint_back)
                )
            )
        }
    }
}

@Composable
private fun TvReadingShelfCard(
    reading: ReadingSummary,
    onClick: () -> Unit,
    screenKey: String
) {
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val dateLabel = remember(reading.createdAt) { DateFormatUtil.formatEditorialDate(reading.createdAt) }

    TvFocusableCard(
        onClick = onClick,
        shape = RoundedCornerShape(metrics.cardRadius),
        containerColor = tvPalette.panelSurface,
        screenKey = screenKey,
        itemKey = "reading_${reading.id}",
        modifier = Modifier
            .width(metrics.shelfCardWidth)
            .height(152.dp)
            .testTag("tv_reading_card_${reading.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(tvPalette.panelElevated, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    ReedText(
                        text = reading.level.displayName,
                        style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = tvPalette.gold
                    )
                }
                if (reading.isCompleted && reading.score != null) {
                    ReedText(
                        text = "${reading.score}/${reading.totalQuestions}",
                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tvPalette.correct
                    )
                } else if (reading.isPinned) {
                    ReedText(
                        text = "★",
                        style = ReedTheme.typography.labelMedium,
                        color = tvPalette.gold
                    )
                }
            }

            TvKoreanText(
                text = reading.title.ifBlank { reading.topic },
                fontSize = if (metrics.isCompact720p) 17.sp else 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2
            )

            ReedText(
                text = "$dateLabel · ${reading.answeredCount}/${reading.totalQuestions}",
                style = ReedTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TvExamsHubPane(
    examManifest: List<ExamManifestEntry>,
    examPersistenceState: ExamPersistenceState,
    onSelectExam: (ExamManifestEntry) -> Unit
) {
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tv_exams_hub"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ReedText(
                text = stringResource(R.string.tv_exams_shelf),
                style = ReedTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            ReedText(
                text = stringResource(R.string.tv_remote_hint_short),
                style = ReedTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        if (examManifest.isEmpty()) {
            TvEmptyPanel(
                title = stringResource(R.string.tv_no_exams_title),
                message = stringResource(R.string.tv_no_exams_msg)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (metrics.isCompact720p) 2 else 3),
                verticalArrangement = Arrangement.spacedBy(metrics.contentGap),
                horizontalArrangement = Arrangement.spacedBy(metrics.contentGap),
                modifier = Modifier.weight(1f)
            ) {
                items(examManifest, key = { it.examId }) { entry ->
                    TvExamCard(
                        entry = entry,
                        persistence = examPersistenceState,
                        onClick = { onSelectExam(entry) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun TvExamCard(
    entry: ExamManifestEntry,
    persistence: ExamPersistenceState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val appLanguage = LocalAppLanguage.current
    val best = persistence.bestAttempt(entry.examId)
    val hasDraft = persistence.draftsByExamId.containsKey(entry.examId)

    TvFocusableCard(
        onClick = onClick,
        shape = RoundedCornerShape(metrics.cardRadius),
        containerColor = tvPalette.panelSurface,
        screenKey = "tv_exams",
        itemKey = entry.examId,
        modifier = modifier
            .height(156.dp)
            .testTag("tv_exam_card_${entry.examId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = "${entry.questionCount} Q · ${entry.timeLimitMinutes}m",
                    style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = tvPalette.gold
                )
                if (hasDraft) {
                    Box(
                        modifier = Modifier
                            .border(1.dp, tvPalette.gold, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.tv_mode_continue),
                            style = ReedTheme.typography.labelSmall,
                            color = tvPalette.gold
                        )
                    }
                } else if (best != null) {
                    ReedText(
                        text = "${best.score}/${best.totalPoints}",
                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tvPalette.correct
                    )
                }
            }

            TvKoreanText(
                text = entry.titleKo,
                fontSize = if (metrics.isCompact720p) 17.sp else 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2
            )

            ReedText(
                text = if (appLanguage == AppLanguage.RUSSIAN) {
                    entry.subtitleRu.ifBlank { entry.subtitleEn }
                } else {
                    entry.subtitleEn
                },
                style = ReedTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
