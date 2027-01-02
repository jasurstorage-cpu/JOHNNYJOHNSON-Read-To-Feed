package com.example.ui.tv

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import kotlinx.coroutines.launch

/**
 * Low-overhead, D-pad-first focusable surface designed for Android TV remotes.
 * Supports DPAD_CENTER, ENTER, and NUMPAD_ENTER activation, clear gold focus ring,
 * automatic BringIntoView, and optional focus-restore registry tracking.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvFocusableCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
    containerColor: Color = rememberTvPalette().panelSurface,
    focusedContainerColor: Color = rememberTvPalette().focusSurface,
    selectedContainerColor: Color = rememberTvPalette().focusSurface,
    borderColor: Color = ReedTheme.colors.borderSubtle,
    focusedBorderColor: Color = rememberTvPalette().focusRing,
    selectedBorderColor: Color = rememberTvPalette().gold,
    focusStroke: Dp = 3.dp,
    focusRequester: FocusRequester? = null,
    screenKey: String? = null,
    itemKey: String? = null,
    onFocused: (() -> Unit)? = null,
    contentPadding: Dp = 0.dp,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.(isFocused: Boolean) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val registry = LocalTvFocusRegistry.current

    val effectiveBg = when {
        isFocused -> focusedContainerColor
        selected -> selectedContainerColor
        else -> containerColor
    }
    val effectiveBorderColor = when {
        isFocused -> focusedBorderColor
        selected -> selectedBorderColor
        else -> borderColor
    }
    val effectiveBorderWidth = when {
        isFocused -> focusStroke
        selected -> 2.dp
        else -> 1.dp
    }

    Box(
        modifier = modifier
            .bringIntoViewRequester(bringIntoView)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(shape)
            .background(effectiveBg, shape)
            .border(BorderStroke(effectiveBorderWidth, effectiveBorderColor), shape)
            .onFocusChanged { state ->
                val nowFocused = state.isFocused
                if (nowFocused && !isFocused) {
                    if (screenKey != null && itemKey != null) {
                        registry?.save(screenKey, itemKey)
                    }
                    onFocused?.invoke()
                    scope.launch {
                        runCatching { bringIntoView.bringIntoView() }
                    }
                }
                isFocused = nowFocused
            }
            .onPreviewKeyEvent { event ->
                if (enabled && event.type == KeyEventType.KeyUp && isActivateKey(event.key)) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        contentAlignment = contentAlignment
    ) {
        content(isFocused)
    }
}

fun isActivateKey(key: Key): Boolean =
    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/**
 * Primary or secondary TV remote-friendly button with crisp focus indicator.
 */
@Composable
fun TvActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    height: Dp? = null,
    focusRequester: FocusRequester? = null,
    screenKey: String? = null,
    itemKey: String? = null,
    containerOverride: Color? = null,
    contentColorOverride: Color? = null
) {
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val targetHeight = height ?: metrics.buttonHeight
    val shape = RoundedCornerShape(12.dp)

    val bg = containerOverride ?: if (isPrimary) tvPalette.gold else tvPalette.panelSurface
    val fg = contentColorOverride ?: if (isPrimary) tvPalette.onGold else colors.textPrimary

    TvFocusableCard(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        containerColor = if (enabled) bg else bg.copy(alpha = 0.45f),
        focusedContainerColor = if (isPrimary) bg else tvPalette.focusSurface,
        borderColor = if (isPrimary) bg else colors.borderStrong.copy(alpha = 0.4f),
        focusedBorderColor = if (isPrimary) colors.textPrimary else tvPalette.focusRing,
        focusStroke = metrics.focusStroke,
        focusRequester = focusRequester,
        screenKey = screenKey,
        itemKey = itemKey,
        contentAlignment = Alignment.Center,
        modifier = modifier.height(targetHeight)
    ) { isFocused ->
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                ReedIcon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) fg else fg.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp)
                )
            }
            ReedText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontSize = (metrics.labelSize.value + 1f).sp,
                    fontWeight = if (isFocused || isPrimary) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (enabled) fg else fg.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact filter / tab / option pill with strong TV focus visibility.
 */
@Composable
fun TvChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int? = null,
    focusRequester: FocusRequester? = null,
    screenKey: String? = null,
    itemKey: String? = null
) {
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val metrics = rememberTvUiMetrics()
    val shape = RoundedCornerShape(999.dp)

    TvFocusableCard(
        onClick = onClick,
        selected = selected,
        shape = shape,
        containerColor = if (selected) tvPalette.gold else tvPalette.panelSurface,
        selectedContainerColor = tvPalette.gold,
        focusedContainerColor = if (selected) tvPalette.gold else tvPalette.focusSurface,
        borderColor = if (selected) tvPalette.gold else colors.borderSubtle,
        selectedBorderColor = tvPalette.gold,
        focusedBorderColor = if (selected) colors.textPrimary else tvPalette.focusRing,
        focusStroke = metrics.focusStroke,
        focusRequester = focusRequester,
        screenKey = screenKey,
        itemKey = itemKey,
        contentAlignment = Alignment.Center,
        modifier = modifier.height(42.dp)
    ) {
        val textColor = if (selected) tvPalette.onGold else colors.textPrimary
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontSize = metrics.labelSize,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badgeCount != null && badgeCount > 0) {
                ReedText(
                    text = badgeCount.toString(),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (selected) tvPalette.onGold.copy(alpha = 0.9f) else tvPalette.gold
                )
            }
        }
    }
}

/**
 * Icon action button sized generously for TV remotes (minimum 48dp target).
 */
@Composable
fun TvIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    tint: Color = ReedTheme.colors.textPrimary
) {
    val tvPalette = rememberTvPalette()
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = tvPalette.panelSurface,
        focusedContainerColor = tvPalette.focusSurface,
        borderColor = ReedTheme.colors.borderSubtle,
        focusedBorderColor = tvPalette.focusRing,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        modifier = modifier.size(48.dp)
    ) {
        ReedIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * D-pad scrollable reading pane. When focused, Up/Down smoothly scroll long Korean passages
 * while Left/Right naturally move focus to the adjacent question pane.
 */
@Composable
fun TvScrollablePane(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    focusRequester: FocusRequester? = null,
    hintLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val metrics = rememberTvUiMetrics()
    val scope = rememberCoroutineScope()
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(metrics.cardRadius)

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(shape)
            .background(tvPalette.panelSurface, shape)
            .border(
                BorderStroke(
                    width = if (isFocused) metrics.focusStroke else 1.dp,
                    color = if (isFocused) tvPalette.focusRing else colors.borderSubtle
                ),
                shape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    val step = 180
                    when (event.key) {
                        Key.DirectionDown -> {
                            if (scrollState.value < scrollState.maxValue) {
                                scope.launch {
                                    scrollState.animateScrollTo((scrollState.value + step).coerceAtMost(scrollState.maxValue))
                                }
                                true
                            } else false
                        }
                        Key.DirectionUp -> {
                            if (scrollState.value > 0) {
                                scope.launch {
                                    scrollState.animateScrollTo((scrollState.value - step).coerceAtLeast(0))
                                }
                                true
                            } else false
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .focusable()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
        if (!hintLabel.isNullOrBlank() && isFocused && scrollState.maxValue > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .background(tvPalette.focusRing.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                ReedText(
                    text = hintLabel,
                    style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = tvPalette.onGold
                )
            }
        }
    }
}

/**
 * Top bar for TV secondary screens with Back button, title, optional badge, and trailing actions.
 */
@Composable
fun TvTopBar(
    title: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backFocusRequester: FocusRequester? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = metrics.safeHorizontal,
                end = metrics.safeHorizontal,
                top = metrics.safeVertical,
                bottom = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TvIconAction(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.common_back),
            onClick = onBackClick,
            focusRequester = backFocusRequester,
            modifier = Modifier.testTag("tv_back_btn")
        )
        Column(modifier = Modifier.weight(1f)) {
            ReedText(
                text = title,
                style = ReedTheme.typography.headlineSmall.copy(
                    fontSize = (metrics.sectionTitleSize.value + 2f).sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                ReedText(
                    text = subtitle,
                    style = ReedTheme.typography.bodySmall.copy(fontSize = metrics.labelSize),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = trailing
        )
    }
}

/**
 * Subtle footer hint bar clarifying remote navigation keys.
 */
@Composable
fun TvKeyHintBar(
    hints: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    val colors = ReedTheme.colors
    val tvPalette = rememberTvPalette()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        hints.forEach { (keyCap, label) ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(tvPalette.panelElevated, RoundedCornerShape(6.dp))
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    ReedText(
                        text = keyCap,
                        style = ReedTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
                ReedText(
                    text = label,
                    style = ReedTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Persistent left navigation rail for the main TV workspace.
 */
@Composable
fun TvNavigationRail(
    selected: TvRailDestination,
    onSelect: (TvRailDestination) -> Unit,
    dueFlashcardCount: Int = 0,
    queueCount: Int = 0,
    showLeaderboard: Boolean = true,
    initialFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val metrics = rememberTvUiMetrics()
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors

    val items = remember(showLeaderboard, dueFlashcardCount, queueCount) {
        buildList {
            add(Triple(TvRailDestination.HOME, R.string.tv_nav_home, Icons.Filled.Home))
            add(Triple(TvRailDestination.CREATE, R.string.tv_nav_create, Icons.Filled.Add))
            add(Triple(TvRailDestination.VOCABULARY, R.string.tv_nav_vocabulary, Icons.AutoMirrored.Filled.List))
            add(Triple(TvRailDestination.FLASHCARDS, R.string.tv_nav_flashcards, ReedIcons.FlashcardDeck))
            add(Triple(TvRailDestination.HISTORY, R.string.tv_nav_history, Icons.Filled.Refresh))
            add(Triple(TvRailDestination.EXAMS, R.string.tv_nav_exams, ReedIcons.MenuBook))
            if (showLeaderboard) {
                add(Triple(TvRailDestination.LEADERBOARD, R.string.tv_nav_leaderboard, Icons.Filled.Star))
            }
            add(Triple(TvRailDestination.SETTINGS, R.string.tv_nav_settings, Icons.Filled.Settings))
        }
    }

    Column(
        modifier = modifier
            .width(metrics.railWidth)
            .fillMaxHeight()
            .background(tvPalette.railBackground)
            .border(width = 1.dp, color = colors.borderSubtle)
            .padding(horizontal = 16.dp, vertical = metrics.safeVertical)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_reed_rabbit),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(34.dp)
            )
            Column {
                ReedText(
                    text = stringResource(R.string.app_name),
                    style = ReedTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1
                )
                ReedText(
                    text = stringResource(R.string.tv_brand_badge),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp
                    ),
                    color = tvPalette.gold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        items.forEach { (destination, labelRes, icon) ->
            val isSelected = selected == destination
            val badge = when (destination) {
                TvRailDestination.FLASHCARDS -> dueFlashcardCount
                TvRailDestination.CREATE -> queueCount
                else -> 0
            }
            TvFocusableCard(
                onClick = { onSelect(destination) },
                selected = isSelected,
                shape = RoundedCornerShape(12.dp),
                containerColor = Color.Transparent,
                selectedContainerColor = tvPalette.panelSurface,
                focusedContainerColor = tvPalette.focusSurface,
                borderColor = Color.Transparent,
                selectedBorderColor = tvPalette.gold.copy(alpha = 0.65f),
                focusedBorderColor = tvPalette.focusRing,
                focusStroke = metrics.focusStroke,
                focusRequester = if (destination == selected) initialFocusRequester else null,
                screenKey = "tv_rail",
                itemKey = destination.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (metrics.isCompact720p) 44.dp else 48.dp)
                    .testTag("tv_rail_${destination.name.lowercase()}")
            ) { isFocused ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReedIcon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected || isFocused) tvPalette.gold else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    ReedText(
                        text = stringResource(labelRes),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontSize = metrics.labelSize,
                            fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected || isFocused) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (badge > 0) {
                        Box(
                            modifier = Modifier
                                .background(tvPalette.gold, RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            ReedText(
                                text = badge.coerceAtMost(99).toString(),
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tvPalette.onGold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ReedIcon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            ReedText(
                text = stringResource(R.string.tv_remote_hint_short),
                style = ReedTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Centered TV modal dialog with focus capture and Back-to-dismiss behavior.
 */
@Composable
fun TvDialogFrame(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    maxWidth: Dp = 620.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxWidth)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tvPalette.panelSurface)
                    .border(BorderStroke(2.dp, tvPalette.gold.copy(alpha = 0.7f)), RoundedCornerShape(18.dp))
                    .padding(28.dp)
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReedText(
                        text = title,
                        style = ReedTheme.typography.headlineSmall,
                        color = colors.textPrimary
                    )
                    if (!subtitle.isNullOrBlank()) {
                        ReedText(
                            text = subtitle,
                            style = ReedTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
                content()
            }
        }
    }
}

/**
 * Remote-friendly text input modal supporting TV on-screen keyboard, USB/BT keyboards,
 * and one-press clipboard paste (ideal for entering Gemini API keys on TV).
 */
@Composable
fun TvTextInputDialog(
    title: String,
    subtitle: String? = null,
    initialValue: String,
    placeholder: String,
    isSecret: Boolean = false,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    allowEmpty: Boolean = true
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val context = LocalContext.current
    val inputFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { inputFocus.requestFocus() }
    }

    TvDialogFrame(
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.background)
                .border(BorderStroke(2.dp, tvPalette.focusRing), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (value.isEmpty()) {
                ReedText(
                    text = placeholder,
                    style = ReedTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(tvPalette.gold),
                visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isSecret) KeyboardType.Password else KeyboardType.Text,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (allowEmpty || value.isNotBlank()) {
                            onConfirm(value.trim())
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(inputFocus)
                    .testTag("tv_text_input_field")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvActionButton(
                label = stringResource(R.string.tv_paste),
                isPrimary = false,
                height = 44.dp,
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    val pasted = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                    if (!pasted.isNullOrEmpty()) {
                        value = pasted
                    }
                }
            )
            TvActionButton(
                label = stringResource(R.string.tv_clear),
                isPrimary = false,
                height = 44.dp,
                onClick = { value = "" }
            )
            Spacer(modifier = Modifier.weight(1f))
            TvActionButton(
                label = stringResource(R.string.common_cancel),
                isPrimary = false,
                height = 44.dp,
                onClick = onDismiss
            )
            TvActionButton(
                label = confirmLabel,
                isPrimary = true,
                height = 44.dp,
                icon = Icons.Filled.Check,
                enabled = allowEmpty || value.isNotBlank(),
                focusRequester = saveFocus,
                onClick = { onConfirm(value.trim()) },
                modifier = Modifier.testTag("tv_text_input_confirm")
            )
        }
    }
}

/**
 * Clean 10-foot Korean readable body text with tuned line height.
 */
@Composable
fun TvKoreanText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    fontSize: TextUnit? = null,
    color: Color = ReedTheme.colors.textPrimary,
    fontWeight: FontWeight = FontWeight.Normal
) {
    val metrics = rememberTvUiMetrics()
    val resolvedSize = fontSize ?: metrics.bodyKoreanSize
    ReedText(
        text = text,
        style = ReedTheme.typography.bodyLarge.copy(
            fontSize = resolvedSize,
            lineHeight = (resolvedSize.value * 1.72f).sp,
            fontWeight = fontWeight
        ),
        color = color,
        modifier = modifier
    )
}

@Composable
fun TvKoreanText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit? = null,
    color: Color = ReedTheme.colors.textPrimary,
    fontWeight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE
) {
    val metrics = rememberTvUiMetrics()
    val resolvedSize = fontSize ?: metrics.bodyKoreanSize
    ReedText(
        text = text,
        style = ReedTheme.typography.bodyLarge.copy(
            fontSize = resolvedSize,
            lineHeight = (resolvedSize.value * 1.72f).sp,
            fontWeight = fontWeight
        ),
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Clean empty-state panel for TV lists.
 */
@Composable
fun TvEmptyPanel(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tvPalette.panelSurface)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ReedText(
            text = title,
            style = ReedTheme.typography.titleLarge,
            color = colors.textPrimary
        )
        ReedText(
            text = message,
            style = ReedTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(6.dp))
            TvActionButton(
                label = actionLabel,
                onClick = onAction
            )
        }
    }
}

@Composable
fun TvSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null
) {
    val metrics = rememberTvUiMetrics()
    val colors = ReedTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        ReedText(
            text = title,
            style = ReedTheme.typography.titleMedium.copy(
                fontSize = metrics.sectionTitleSize,
                fontWeight = FontWeight.Bold
            ),
            color = colors.textPrimary
        )
        if (!trailing.isNullOrBlank()) {
            ReedText(
                text = trailing,
                style = ReedTheme.typography.labelMedium.copy(fontSize = metrics.labelSize),
                color = colors.textSecondary
            )
        }
    }
}

@Composable
fun TvStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    onClick: (() -> Unit)? = null
) {
    val tvPalette = rememberTvPalette()
    val colors = ReedTheme.colors
    val metrics = rememberTvUiMetrics()
    val shape = RoundedCornerShape(metrics.cardRadius)

    val content: @Composable ColumnScope.() -> Unit = {
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall.copy(fontSize = metrics.labelSize),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        ReedText(
            text = value,
            style = ReedTheme.typography.headlineSmall.copy(
                fontSize = if (metrics.isCompact720p) 22.sp else 26.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.textPrimary,
            maxLines = 1
        )
        if (!sublabel.isNullOrBlank()) {
            ReedText(
                text = sublabel,
                style = ReedTheme.typography.labelSmall,
                color = tvPalette.gold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (onClick != null) {
        TvFocusableCard(
            onClick = onClick,
            shape = shape,
            containerColor = tvPalette.panelSurface,
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                content = content
            )
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(tvPalette.panelSurface)
                .border(1.dp, colors.borderSubtle, shape)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            content = content
        )
    }
}
