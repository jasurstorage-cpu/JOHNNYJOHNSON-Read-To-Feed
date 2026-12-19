package com.example.ui.leaderboard

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.LeaderboardPreferences
import com.example.data.remote.firebase.LeaderboardEntry
import com.example.ui.theme.EditorialEaseIn
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.EditorialSpring
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.festiveGoldTextColor

private const val MAX_RIVALRY_BIO_LENGTH = 80
private const val CLOSE_GAP_THRESHOLD = 15
private const val MIN_TUG_SEGMENT_FRACTION = 0.22f
private const val MAX_TUG_SEGMENT_FRACTION = 0.78f
private val RivalrySheetTopShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
private val RivalryCalloutShape = RoundedCornerShape(12.dp)
private val RivalryScrimColor = Color.Black.copy(alpha = 0.55f)

@Immutable
internal data class ReaderRivalrySheetUiState(
    val uid: String,
    val displayName: String,
    val subtitle: String,
    val bio: String?,
    val avatarIcon: Int,
    val avatarColor: Int,
    val myAvatarIcon: Int,
    val myAvatarColor: Int,
    val weekValue: String,
    val streakValue: String,
    val totalValue: String,
    val myStageLabel: String,
    val readerStageLabel: String,
    /** Score label for the currently selected tab (weekly on THIS_WEEK, all-time total on ALL_TIME). */
    val myWeeklyLabel: String,
    /** Rival's score label for the currently selected tab (weekly on THIS_WEEK, all-time total on ALL_TIME). */
    val readerWeeklyLabel: String,
    val myBarWeight: Float,
    val readerBarWeight: Float,
    val delta: Int,
    val calloutText: String,
    val ctaLabel: String,
    val isCurrentUser: Boolean,
    val hasGoldenRing: Boolean = false,
    val myHasGoldenRing: Boolean = false
)

internal fun computeTugOfWarLeftFraction(
    myWeeklyCookies: Int,
    readerWeeklyCookies: Int
): Float {
    val safeMy = myWeeklyCookies.coerceAtLeast(0)
    val safeReader = readerWeeklyCookies.coerceAtLeast(0)
    val total = safeMy + safeReader
    if (total == 0) return 0.5f
    return (safeMy.toFloat() / total.toFloat()).coerceIn(
        MIN_TUG_SEGMENT_FRACTION,
        MAX_TUG_SEGMENT_FRACTION
    )
}

internal fun buildReaderRivalrySheetUiState(
    entry: LeaderboardEntry,
    rank: Int?,
    isCurrentUser: Boolean,
    myWeeklyCookies: Int,
    myBunnyStage: Int,
    myAvatarColor: Int,
    resources: Resources,
    myHasGoldenRing: Boolean = false,
    selectedTab: LeaderboardTab = LeaderboardTab.THIS_WEEK,
    myTotalCookies: Int = 0,
    myAvatarIcon: Int = 0
): ReaderRivalrySheetUiState {
    val safeMyWeekly = myWeeklyCookies.coerceAtLeast(0)
    val safeReaderWeekly = entry.weeklyCookies.coerceAtLeast(0)
    val safeMyTotal = myTotalCookies.coerceAtLeast(0)
    val safeTotal = entry.totalCookies.coerceAtLeast(0)
    val safeMyScore = if (selectedTab == LeaderboardTab.ALL_TIME) safeMyTotal else safeMyWeekly
    val safeReaderScore = if (selectedTab == LeaderboardTab.ALL_TIME) safeTotal else safeReaderWeekly
    val safeStreak = entry.streakDays.coerceAtLeast(0)
    val safeReaderStage = entry.bunnyStage.coerceIn(1, 5)
    val safeMyStage = myBunnyStage.coerceIn(1, 5)
    val rankToken = if (rank != null && rank in 1..LeaderboardEntry.TOP_LIMIT.toInt()) {
        resources.getString(R.string.leaderboard_rank_badge, rank)
    } else {
        resources.getString(R.string.leaderboard_rank_outside)
    }
    val trimmedBio = entry.bio
        .replace('\r', ' ')
        .replace('\n', ' ')
        .trim()
        .take(MAX_RIVALRY_BIO_LENGTH)
        .takeIf { it.isNotEmpty() }

    val delta = safeReaderScore - safeMyScore
    val isAllTime = selectedTab == LeaderboardTab.ALL_TIME
    val calloutText = if (isAllTime) {
        when {
            delta == 0 -> resources.getString(R.string.leaderboard_rivalry_all_time_callout_tied)
            delta in 1..CLOSE_GAP_THRESHOLD ->
                resources.getQuantityString(R.plurals.leaderboard_rivalry_all_time_callout_close, delta, delta)
            delta > CLOSE_GAP_THRESHOLD ->
                resources.getQuantityString(R.plurals.leaderboard_rivalry_all_time_callout_far, delta, delta)
            else -> {
                val lead = -delta
                resources.getQuantityString(R.plurals.leaderboard_rivalry_all_time_callout_leading, lead, lead)
            }
        }
    } else {
        when {
            delta == 0 -> resources.getString(R.string.leaderboard_rivalry_callout_tied)
            delta in 1..CLOSE_GAP_THRESHOLD ->
                resources.getQuantityString(R.plurals.leaderboard_rivalry_callout_close, delta, delta)
            delta > CLOSE_GAP_THRESHOLD ->
                resources.getQuantityString(R.plurals.leaderboard_rivalry_callout_far, delta, delta)
            else -> {
                val lead = -delta
                resources.getQuantityString(R.plurals.leaderboard_rivalry_callout_leading, lead, lead)
            }
        }
    }
    val ctaLabel = if (isAllTime) {
        if (delta < 0) {
            resources.getString(R.string.leaderboard_rivalry_all_time_cta_keep_lead)
        } else {
            resources.getString(R.string.leaderboard_rivalry_all_time_cta_pass)
        }
    } else {
        if (delta < 0) {
            resources.getString(R.string.leaderboard_rivalry_cta_keep_lead)
        } else {
            resources.getString(R.string.leaderboard_rivalry_cta_pass)
        }
    }
    val myFraction = computeTugOfWarLeftFraction(safeMyScore, safeReaderScore)

    return ReaderRivalrySheetUiState(
        uid = entry.uid,
        displayName = entry.displayName.ifBlank { LeaderboardEntry.DEFAULT_DISPLAY_NAME },
        subtitle = resources.getString(R.string.leaderboard_rivalry_subtitle, rankToken, safeReaderStage),
        bio = trimmedBio,
        avatarIcon = LeaderboardPreferences.clampAvatarIndex(entry.avatarIcon),
        avatarColor = LeaderboardPreferences.clampAvatarIndex(entry.avatarColor),
        myAvatarIcon = LeaderboardPreferences.clampAvatarIndex(myAvatarIcon),
        myAvatarColor = LeaderboardPreferences.clampAvatarIndex(myAvatarColor),
        weekValue = safeReaderWeekly.toString(),
        streakValue = resources.getString(R.string.leaderboard_rivalry_streak_short, safeStreak),
        totalValue = safeTotal.toString(),
        myStageLabel = resources.getString(R.string.leaderboard_rivalry_you_stage, safeMyStage),
        readerStageLabel = resources.getString(R.string.leaderboard_rivalry_reader_stage, safeReaderStage),
        myWeeklyLabel = safeMyScore.toString(),
        readerWeeklyLabel = safeReaderScore.toString(),
        myBarWeight = myFraction,
        readerBarWeight = 1f - myFraction,
        delta = delta,
        calloutText = calloutText,
        ctaLabel = ctaLabel,
        isCurrentUser = isCurrentUser,
        hasGoldenRing = entry.newYear2026Unlocked,
        myHasGoldenRing = myHasGoldenRing
    )
}

/**
 * Lightweight custom Warm Editorial Rivalry bottom sheet overlay with zero Material 3
 * components, zero elevation shadows, and a single `graphicsLayer` slide-up transition.
 */
@Composable
internal fun ReaderRivalryBottomSheet(
    state: ReaderRivalrySheetUiState,
    onDismiss: () -> Unit,
    onReadToFeedClick: () -> Unit
) {
    val colors = ReedTheme.colors
    val typography = ReedTheme.typography
    val reducedMotion = LocalReducedMotion.current
    val closeDesc = stringResource(R.string.common_close)
    val topHairlineColor = colors.textPrimary.copy(alpha = 0.35f)
    val hairlineColor = colors.textPrimary.copy(alpha = 0.14f)
    val dragPillColor = colors.textPrimary.copy(alpha = 0.28f)
    val bioRuleColor = colors.textPrimary.copy(alpha = 0.65f)
    val serifFamily = typography.titleMedium.fontFamily
    val scrimInteractionSource = remember { MutableInteractionSource() }
    val coroutineScope = rememberCoroutineScope()
    var sheetHeightPx by remember(state.uid) { mutableFloatStateOf(0f) }
    var isDismissing by remember(state.uid) { mutableStateOf(false) }
    val scrimAlpha = remember(state.uid) {
        Animatable(if (reducedMotion) 1f else 0f)
    }
    val slideProgress = remember(state.uid) {
        Animatable(if (reducedMotion) 0f else 1f)
    }

    val requestDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            if (reducedMotion || sheetHeightPx <= 0f) {
                onDismiss()
            } else {
                coroutineScope.launch {
                    launch {
                        scrimAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = ReedMotionDuration.SHEET_EXIT,
                                easing = EditorialEaseIn
                            )
                        )
                    }
                    slideProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = ReedMotionDuration.SHEET_EXIT,
                            easing = EditorialEaseIn
                        )
                    )
                    onDismiss()
                }
            }
        }
    }

    BackHandler(onBack = requestDismiss)

    LaunchedEffect(state.uid, reducedMotion) {
        if (reducedMotion) {
            scrimAlpha.snapTo(1f)
            slideProgress.snapTo(0f)
        } else {
            launch {
                scrimAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = ReedMotionDuration.DIALOG_BACKDROP,
                        easing = EditorialEaseOut
                    )
                )
            }
            snapshotFlow { sheetHeightPx }.first { it > 0f }
            slideProgress.animateTo(
                targetValue = 0f,
                animationSpec = EditorialSpring
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimAlpha.value.coerceIn(0f, 1f)
                }
                .background(RivalryScrimColor)
                .clickable(
                    interactionSource = scrimInteractionSource,
                    indication = null,
                    onClickLabel = closeDesc,
                    role = Role.Button,
                    onClick = requestDismiss
                )
                .testTag("leaderboard_reader_sheet_scrim")
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    val ready = reducedMotion || sheetHeightPx > 0f
                    alpha = if (ready) 1f else 0f
                    translationY = if (ready) slideProgress.value * sheetHeightPx else 0f
                }
                .clip(RivalrySheetTopShape)
                .background(colors.background)
                .drawWithCache {
                    val stroke = 1.dp.toPx()
                    val radius = 20.dp.toPx()
                    val half = stroke / 2f
                    val borderStroke = Stroke(width = stroke)
                    val borderPath = Path().apply {
                        moveTo(half, radius)
                        arcTo(
                            rect = Rect(half, half, radius * 2f - half, radius * 2f - half),
                            startAngleDegrees = 180f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false
                        )
                        lineTo(size.width - radius, half)
                        arcTo(
                            rect = Rect(
                                size.width - radius * 2f + half,
                                half,
                                size.width - half,
                                radius * 2f - half
                            ),
                            startAngleDegrees = 270f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false
                        )
                    }
                    onDrawWithContent {
                        drawContent()
                        drawPath(
                            path = borderPath,
                            color = topHairlineColor,
                            style = borderStroke
                        )
                    }
                }
                .pointerInput(Unit) { detectTapGestures { /* consume interior sheet taps */ } }
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
                .testTag("leaderboard_reader_sheet")
        ) {
            // 1. Centered drag handle & compact header
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(dragPillColor)
                    .testTag("rivalry_drag_handle")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = if (state.bio == null) Alignment.CenterVertically else Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                LeaderboardAvatarBadge(
                    iconIndex = state.avatarIcon,
                    colorIndex = state.avatarColor,
                    size = 52.dp,
                    hasGoldenRing = state.hasGoldenRing
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReedText(
                            text = state.displayName,
                            style = typography.titleMedium.copy(
                                fontFamily = serifFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("leaderboard_reader_sheet_name")
                        )
                        if (state.hasGoldenRing) {
                            val gold = festiveGoldColor()
                            val badgeDesc = stringResource(R.string.leaderboard_ny_badge_desc)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .border(1.dp, gold.copy(alpha = 0.65f), CircleShape)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                    .semantics { contentDescription = badgeDesc }
                                    .testTag("rivalry_pioneer_badge")
                            ) {
                                ReedText(
                                    text = "✦",
                                    style = typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = festiveGoldTextColor(),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    ReedText(
                        text = state.subtitle,
                        style = typography.bodySmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("leaderboard_reader_sheet_subtitle")
                    )
                    if (state.bio != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    val barWidth = 2.dp.toPx()
                                    val insetY = 1.dp.toPx()
                                    drawRect(
                                        color = bioRuleColor,
                                        topLeft = Offset(0f, insetY),
                                        size = Size(barWidth, (size.height - insetY * 2f).coerceAtLeast(0f))
                                    )
                                }
                                .padding(start = 10.dp)
                        ) {
                            ReedText(
                                text = state.bio,
                                style = typography.bodySmall,
                                color = colors.textPrimary.copy(alpha = 0.85f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("leaderboard_reader_sheet_bio")
                            )
                        }
                    }
                }

                ReedIconButton(
                    onClick = requestDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("leaderboard_reader_sheet_close")
                ) {
                    ReedIcon(
                        imageVector = Icons.Default.Close,
                        contentDescription = closeDesc,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2. Three-column editorial summary strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        val half = stroke / 2f
                        val third = size.width / 3f
                        drawLine(hairlineColor, Offset(0f, half), Offset(size.width, half), stroke)
                        drawLine(
                            hairlineColor,
                            Offset(0f, size.height - half),
                            Offset(size.width, size.height - half),
                            stroke
                        )
                        drawLine(hairlineColor, Offset(third, 0f), Offset(third, size.height), stroke)
                        drawLine(hairlineColor, Offset(third * 2f, 0f), Offset(third * 2f, size.height), stroke)
                    }
                    .testTag("rivalry_summary_strip")
            ) {
                RivalrySummaryCell(
                    label = stringResource(R.string.leaderboard_rivalry_stat_week),
                    value = state.weekValue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rivalry_stat_week")
                )
                RivalrySummaryCell(
                    label = stringResource(R.string.leaderboard_rivalry_stat_streak),
                    value = state.streakValue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rivalry_stat_streak")
                )
                RivalrySummaryCell(
                    label = stringResource(R.string.leaderboard_rivalry_stat_total),
                    value = state.totalValue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rivalry_stat_total")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (state.isCurrentUser) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RivalryCalloutShape)
                        .border(1.dp, hairlineColor, RivalryCalloutShape)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("rivalry_self_note")
                ) {
                    ReedText(
                        text = stringResource(R.string.leaderboard_rivalry_self_note),
                        style = typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // 3. Duel section ("YOU VS READER" / "ВЫ VS ЧИТАТЕЛЬ")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rivalry_duel_section")
                ) {
                    ReedText(
                        text = stringResource(R.string.leaderboard_rivalry_eyebrow),
                        style = typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            LeaderboardAvatarBadge(
                                iconIndex = state.myAvatarIcon,
                                colorIndex = state.myAvatarColor,
                                size = 26.dp,
                                hasGoldenRing = state.myHasGoldenRing
                            )
                            ReedText(
                                text = state.myStageLabel,
                                style = typography.labelMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("rivalry_my_stage")
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            modifier = Modifier.weight(1f)
                        ) {
                            ReedText(
                                text = state.readerStageLabel,
                                style = typography.labelMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.testTag("rivalry_reader_stage")
                            )
                            LeaderboardAvatarBadge(
                                iconIndex = state.avatarIcon,
                                colorIndex = state.avatarColor,
                                size = 26.dp,
                                hasGoldenRing = state.hasGoldenRing
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    RivalryTugOfWarBar(
                        myWeeklyLabel = state.myWeeklyLabel,
                        readerWeeklyLabel = state.readerWeeklyLabel,
                        myWeight = state.myBarWeight,
                        borderColor = colors.textPrimary.copy(alpha = 0.28f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rivalry_tug_of_war_bar")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 4. Rivalry callout & warm cream primary CTA
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RivalryCalloutShape)
                        .background(colors.surface)
                        .border(1.dp, hairlineColor, RivalryCalloutShape)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("rivalry_callout_box")
                ) {
                    ReedText(
                        text = state.calloutText,
                        style = typography.bodySmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.textPrimary.copy(alpha = 0.90f),
                        modifier = Modifier.testTag("rivalry_callout_text")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(colors.accentDark)
                        .clickable(role = Role.Button, onClick = onReadToFeedClick)
                        .padding(horizontal = 16.dp)
                        .testTag("rivalry_primary_cta")
                ) {
                    ReedText(
                        text = state.ctaLabel,
                        style = typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.onAccentDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RivalrySummaryCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val typography = ReedTheme.typography
    val colors = ReedTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        ReedText(
            text = value,
            style = typography.titleMedium.copy(
                fontFamily = typography.titleMedium.fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        ReedText(
            text = label,
            style = typography.labelSmall.copy(
                letterSpacing = 0.2.sp
            ),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RivalryTugOfWarBar(
    myWeeklyLabel: String,
    readerWeeklyLabel: String,
    myWeight: Float,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    val typography = ReedTheme.typography
    val vsBg = if (colors.isDark) colors.background else colors.textPrimary
    val vsFg = if (colors.isDark) colors.textPrimary else colors.background

    BoxWithConstraints(
        modifier = modifier
            .height(30.dp)
            .clip(CircleShape)
            .border(1.dp, borderColor, CircleShape)
    ) {
        val minFraction = if (maxWidth > 0.dp) {
            (74.dp / maxWidth).coerceIn(MIN_TUG_SEGMENT_FRACTION, 0.40f)
        } else {
            MIN_TUG_SEGMENT_FRACTION
        }
        val clampedMyWeight = myWeight.coerceIn(minFraction, 1f - minFraction)
        val clampedReaderWeight = (1f - clampedMyWeight).coerceAtLeast(minFraction)

        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(clampedMyWeight)
                    .fillMaxHeight()
                    .background(colors.accentDark)
                    .padding(start = 10.dp, end = 22.dp)
            ) {
                ReedText(
                    text = myWeeklyLabel,
                    style = typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.onAccentDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("rivalry_my_weekly_count")
                )
            }
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .weight(clampedReaderWeight)
                    .fillMaxHeight()
                    .background(colors.surfaceSoft)
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        drawLine(
                            color = borderColor,
                            start = Offset(stroke / 2f, 0f),
                            end = Offset(stroke / 2f, size.height),
                            strokeWidth = stroke
                        )
                    }
                    .padding(start = 22.dp, end = 10.dp)
            ) {
                ReedText(
                    text = readerWeeklyLabel,
                    style = typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("rivalry_reader_weekly_count")
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .height(20.dp)
                .clip(CircleShape)
                .background(vsBg)
                .border(1.dp, borderColor, CircleShape)
                .padding(horizontal = 5.dp)
        ) {
            ReedText(
                text = stringResource(R.string.leaderboard_rivalry_vs),
                style = typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = vsFg,
                maxLines = 1
            )
        }
    }
}
