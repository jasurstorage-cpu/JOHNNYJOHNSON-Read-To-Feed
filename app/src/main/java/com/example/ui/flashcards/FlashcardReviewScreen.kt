package com.example.ui.flashcards

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardRating
import com.example.ui.theme.BitterFontFamily
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget

@Composable
fun FlashcardReviewScreen(
    viewModel: FlashcardReviewViewModel,
    onBackClick: () -> Unit,
    onToDictionaryClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBackClick)

    FlashcardReviewContent(
        state = state,
        onBackClick = onBackClick,
        onToDictionaryClick = onToDictionaryClick,
        onFlip = viewModel::onFlip,
        onRate = viewModel::onRate,
        onUndo = viewModel::onUndo,
        onToggleHandedness = viewModel::onToggleHandedness,
        onAddTenMoreNewToday = viewModel::onAddTenMoreNewToday,
        onSaveCardNote = viewModel::onSaveCardNote,
        onArchiveCard = viewModel::onArchiveCard
    )
}

@Composable
fun FlashcardReviewContent(
    state: ReviewUiState,
    onBackClick: () -> Unit,
    onToDictionaryClick: () -> Unit,
    onFlip: () -> Unit,
    onRate: (FlashcardRating) -> Unit,
    onUndo: () -> Unit,
    onToggleHandedness: () -> Unit,
    onAddTenMoreNewToday: () -> Unit = {},
    onSaveCardNote: (Long, String) -> Unit = { _, _ -> },
    onArchiveCard: (Long) -> Unit = {}
) {
    var leechDialogCard by remember { mutableStateOf<FlashcardDomain?>(null) }
    val palette = flashcardPalette()
    val language = LocalAppLanguage.current
    val animatedProgress by animateFloatAsState(
        targetValue = state.progressFraction,
        animationSpec = tween(durationMillis = 260),
        label = "flashcard_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Top bar: Back circle (left), serif counter (center), Л | П capsule toggle (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ReedIconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("flashcards_back_btn")
            ) {
                ReedSurface(
                    shape = CircleShape,
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        ReedIcon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!state.isDone && state.totalCount > 0) {
                ReedText(
                    text = stringResource(
                        R.string.flashcards_counter,
                        state.displayPosition,
                        state.totalCount
                    ),
                    style = ReedTheme.typography.titleMedium.copy(
                        fontFamily = BitterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.testTag("flashcards_counter")
                )
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            HandednessToggle(
                isRightHanded = state.isRightHanded,
                palette = palette,
                onToggle = onToggleHandedness
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Calm gold progress bar (4.dp height, rounded ends)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(palette.progressTrack)
                .testTag("flashcards_progress_track")
        ) {
            val fillFraction = if (state.isDone) 1f else animatedProgress
            if (fillFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(palette.progressFill)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (state.isDone) {
            FlashcardDoneState(
                palette = palette,
                remainingNewCount = state.remainingNewCount,
                canUndo = state.canUndo,
                onToDictionaryClick = onToDictionaryClick,
                onAddTenMoreNewToday = onAddTenMoreNewToday,
                onUndo = onUndo,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            val activeCard = state.currentCard
            if (activeCard != null) {
                FlashcardSurfaceCard(
                    card = activeCard,
                    isRevealed = state.isRevealed,
                    language = language,
                    palette = palette,
                    onFlip = onFlip,
                    onLeechClick = { leechDialogCard = activeCard },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(18.dp))

            ThumbZoneStaircase(
                state = state,
                palette = palette,
                onFlip = onFlip,
                onRate = onRate,
                onUndo = onUndo
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
        }

        val targetLeech = leechDialogCard
        if (targetLeech != null) {
            LeechNoteOverlay(
                card = targetLeech,
                palette = palette,
                onDismiss = { leechDialogCard = null },
                onSaveNote = { note ->
                    onSaveCardNote(targetLeech.id, note)
                    leechDialogCard = null
                },
                onArchive = {
                    onArchiveCard(targetLeech.id)
                    leechDialogCard = null
                }
            )
        }
    }
}

@Composable
private fun HandednessToggle(
    isRightHanded: Boolean,
    palette: FlashcardPalette,
    onToggle: () -> Unit
) {
    val toggleDesc = stringResource(R.string.flashcards_hand_toggle_desc)
    val thumbOffset by animateDpAsState(
        targetValue = if (isRightHanded) 26.dp else 0.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "hand_toggle_thumb_offset"
    )
    val leftInk by animateColorAsState(
        targetValue = if (!isRightHanded) palette.highlightInk else palette.textSecondary,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "hand_toggle_left_ink"
    )
    val rightInk by animateColorAsState(
        targetValue = if (isRightHanded) palette.highlightInk else palette.textSecondary,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "hand_toggle_right_ink"
    )

    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .reedMinTouchTarget()
            .wrapContentWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = toggleDesc,
                onClick = onToggle
            )
            .testTag("flashcards_hand_toggle")
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 56.dp)
                .width(56.dp)
                .heightIn(min = 28.dp)
                .height(28.dp)
                .clip(CircleShape)
                .background(palette.toggleBg)
                .border(1.dp, palette.toggleBorder, CircleShape)
                .padding(2.dp)
        ) {
            // Smoothly sliding cream pill thumb (no weight(1f))
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .width(26.dp)
                    .height(24.dp)
                    .clip(CircleShape)
                    .background(palette.highlightFill)
            )
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(26.dp)
                        .height(24.dp)
                ) {
                    BasicText(
                        text = stringResource(R.string.flashcards_hand_left),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (!isRightHanded) FontWeight.Bold else FontWeight.Medium,
                            color = leftInk,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(26.dp)
                        .height(24.dp)
                ) {
                    BasicText(
                        text = stringResource(R.string.flashcards_hand_right),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isRightHanded) FontWeight.Bold else FontWeight.Medium,
                            color = rightInk,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlashcardSurfaceCard(
    card: FlashcardDomain,
    isRevealed: Boolean,
    language: AppLanguage,
    palette: FlashcardPalette,
    onFlip: () -> Unit,
    onLeechClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        onClick = onFlip,
        shape = RoundedCornerShape(22.dp),
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.cardBorder),
        pressScale = 0.99f,
        modifier = modifier.testTag("flashcard_card_surface")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            // Card header: level pill, actual source article title (+N), quiet leech badge
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val levelTag = card.levelTag?.takeIf { it.isNotBlank() }
                if (levelTag != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .clip(CircleShape)
                            .background(palette.highlightFill)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        ReedText(
                            text = levelTag,
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.highlightInk,
                            maxLines = 1
                        )
                    }
                }

                val sourceArticleTitle = remember(card.examples) {
                    card.examples.firstOrNull { it.articleTitle.isNotBlank() }?.articleTitle?.trim()
                }
                val extraArticleCount = (card.sourceArticleIds.size - 1).coerceAtLeast(0)
                val fallbackSourceLabel = stringResource(R.string.flashcards_source_article)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .clip(CircleShape)
                        .border(1.dp, palette.cardBorder, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("flashcard_source_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = sourceArticleTitle ?: fallbackSourceLabel,
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (sourceArticleTitle != null && extraArticleCount > 0) {
                            ReedText(
                                text = " +$extraArticleCount",
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.textSecondary.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }
                }

                if (card.isLeech) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .reedMinTouchTarget()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onLeechClick
                            )
                            .testTag("flashcard_leech_badge")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.leechFill)
                                .border(1.dp, palette.leechBorder, CircleShape)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                text = stringResource(R.string.flashcards_leech_badge),
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.leechText,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Smooth cross-fade flip (no heavy 3D rotation)
            AnimatedContent(
                targetState = Pair(card.id, isRevealed),
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "flashcard_face_fade"
            ) { (_, revealed) ->
                if (!revealed) {
                    FlashcardFrontFace(
                        card = card,
                        palette = palette
                    )
                } else {
                    FlashcardBackFace(
                        card = card,
                        language = language,
                        palette = palette
                    )
                }
            }
        }
    }
}

@Composable
private fun FlashcardFrontFace(
    card: FlashcardDomain,
    palette: FlashcardPalette
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(1.dp))

        ReedText(
            text = card.headword,
            style = ReedTheme.typography.headlineLarge.copy(
                fontFamily = BitterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                lineHeight = 44.sp
            ),
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        ReedText(
            text = stringResource(R.string.flashcards_tap_to_reveal),
            style = ReedTheme.typography.bodySmall.copy(
                fontSize = 12.sp
            ),
            color = palette.textSecondary.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
private fun FlashcardBackFace(
    card: FlashcardDomain,
    language: AppLanguage,
    palette: FlashcardPalette
) {
    val metaLine = remember(card.pronunciation, card.hanja) {
        buildList {
            card.pronunciation?.takeIf { it.isNotBlank() }?.let { add("[$it]") }
            card.hanja?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString(" · ")
    }
    val example = card.primaryExample
    val phraseBreak = remember {
        LineBreak(
            strategy = LineBreak.Strategy.Simple,
            strictness = LineBreak.Strictness.Normal,
            wordBreak = LineBreak.WordBreak.Phrase
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 18.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ReedText(
            text = card.headword,
            style = ReedTheme.typography.headlineMedium.copy(
                fontFamily = BitterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                lineHeight = 36.sp
            ),
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (metaLine.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            ReedText(
                text = metaLine,
                style = ReedTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp
                ),
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        ReedDivider(
            color = palette.divider,
            thickness = 1.dp,
            modifier = Modifier.fillMaxWidth(0.88f)
        )
        Spacer(modifier = Modifier.height(18.dp))

        ReedText(
            text = card.localizedMeaning(language),
            style = ReedTheme.typography.titleLarge.copy(
                fontFamily = BitterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                lineHeight = 27.sp
            ),
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )

        if (example != null && example.ko.isNotBlank()) {
            Spacer(modifier = Modifier.height(20.dp))
            ReedText(
                text = example.ko,
                style = ReedTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    lineBreak = phraseBreak
                ),
                color = palette.textPrimary.copy(alpha = 0.92f),
                textAlign = TextAlign.Center
            )

            val translation = example.localizedTranslation(language)
            if (translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                ReedText(
                    text = translation,
                    style = ReedTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        val noteText = card.note?.trim().orEmpty()
        if (noteText.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.leechFill.copy(alpha = 0.65f))
                    .border(1.dp, palette.leechBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                ReedText(
                    text = noteText,
                    style = ReedTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    ),
                    color = palette.leechText,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ThumbZoneStaircase(
    state: ReviewUiState,
    palette: FlashcardPalette,
    onFlip: () -> Unit,
    onRate: (FlashcardRating) -> Unit,
    onUndo: () -> Unit
) {
    val stackBias by animateFloatAsState(
        targetValue = if (state.isRightHanded) 1f else -1f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "staircase_side_bias"
    )
    val undoBias by animateFloatAsState(
        targetValue = if (state.isRightHanded) -1f else 1f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "undo_side_bias"
    )
    val stackAlignment = BiasAlignment.Horizontal(stackBias)
    val undoAlignment = BiasAlignment(undoBias, 1f)

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth()
    ) {
        val availableWidth = maxWidth

        // Undo glides smoothly to the opposite bottom corner
        ReedIconButton(
            onClick = onUndo,
            enabled = state.canUndo,
            modifier = Modifier
                .align(undoAlignment)
                .size(48.dp)
                .alpha(if (state.canUndo) 1f else 0.32f)
                .testTag("flashcards_undo_btn")
        ) {
            ReedSurface(
                shape = CircleShape,
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    ReedIcon(
                        imageVector = ReedIcons.Undo,
                        contentDescription = stringResource(R.string.flashcards_undo_desc),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        AnimatedContent(
            targetState = state.isRevealed,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 8 }) togetherWith
                    fadeOut(tween(120))
            },
            contentAlignment = BiasAlignment(stackBias, 1f),
            modifier = Modifier.fillMaxWidth(),
            label = "flashcard_staircase_transition"
        ) { revealed ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = stackAlignment,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!revealed) {
                    val revealWidth by animateDpAsState(
                        targetValue = availableWidth * 0.68f,
                        animationSpec = tween(220),
                        label = "reveal_pill_width"
                    )
                    ReedSurface(
                        onClick = onFlip,
                        shape = CircleShape,
                        color = palette.highlightFill,
                        pressScale = 0.97f,
                        modifier = Modifier
                            .width(revealWidth)
                            .height(50.dp)
                            .testTag("flashcards_show_answer_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            BasicText(
                                text = stringResource(R.string.flashcards_show_answer),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = palette.highlightInk
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                } else {
                    val isNarrow = availableWidth < 330.dp
                    val easyFraction = if (isNarrow) 0.48f else 0.41f
                    val hardFraction = if (isNarrow) 0.55f else 0.49f
                    val againFraction = if (isNarrow) 0.62f else 0.58f
                    val goodFraction = if (isNarrow) 0.70f else 0.68f
                    // Top step (41% / 48% on narrow): Easy / 9 d
                    StaircaseRatingPill(
                        label = stringResource(R.string.flashcards_rate_easy),
                        interval = state.intervals.easy,
                        targetWidth = availableWidth * easyFraction,
                        fillColor = palette.easyFill,
                        borderColor = palette.easyBorder,
                        textColor = palette.easyText,
                        secondaryTextColor = palette.textSecondary,
                        testTag = "flashcards_rate_easy_btn",
                        onClick = { onRate(FlashcardRating.EASY) }
                    )
                    // 3rd step (49% / 55% on narrow): Hard / 1 d
                    StaircaseRatingPill(
                        label = stringResource(R.string.flashcards_rate_hard),
                        interval = state.intervals.hard,
                        targetWidth = availableWidth * hardFraction,
                        fillColor = palette.hardFill,
                        borderColor = palette.hardBorder,
                        textColor = palette.hardText,
                        secondaryTextColor = palette.textSecondary,
                        testTag = "flashcards_rate_hard_btn",
                        onClick = { onRate(FlashcardRating.HARD) }
                    )
                    // 2nd step (58% / 62% on narrow): Again / 10 m
                    StaircaseRatingPill(
                        label = stringResource(R.string.flashcards_rate_again),
                        interval = state.intervals.again,
                        targetWidth = availableWidth * againFraction,
                        fillColor = palette.againFill,
                        borderColor = palette.againBorder,
                        textColor = palette.againText,
                        secondaryTextColor = palette.textSecondary,
                        testTag = "flashcards_rate_again_btn",
                        onClick = { onRate(FlashcardRating.AGAIN) }
                    )
                    // Bottom step (68% / 70% on narrow): Good / 4 d (#DDD4C1 fill, #141210 ink)
                    StaircaseRatingPill(
                        label = stringResource(R.string.flashcards_rate_good),
                        interval = state.intervals.good,
                        targetWidth = availableWidth * goodFraction,
                        fillColor = palette.highlightFill,
                        borderColor = null,
                        textColor = palette.highlightInk,
                        secondaryTextColor = palette.highlightInk.copy(alpha = 0.72f),
                        testTag = "flashcards_rate_good_btn",
                        onClick = { onRate(FlashcardRating.GOOD) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StaircaseRatingPill(
    label: String,
    interval: String,
    targetWidth: Dp,
    fillColor: Color,
    borderColor: Color?,
    textColor: Color,
    secondaryTextColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val animatedWidth by animateDpAsState(
        targetValue = targetWidth.coerceAtLeast(132.dp),
        animationSpec = tween(220),
        label = "staircase_pill_width"
    )

    ReedSurface(
        onClick = onClick,
        shape = CircleShape,
        color = fillColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        pressScale = 0.97f,
        modifier = Modifier
            .widthIn(min = 132.dp)
            .width(animatedWidth)
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(6.dp))
            BasicText(
                text = interval,
                style = ReedTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = secondaryTextColor,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun FlashcardDoneState(
    palette: FlashcardPalette,
    remainingNewCount: Int,
    canUndo: Boolean,
    onToDictionaryClick: () -> Unit,
    onAddTenMoreNewToday: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        ReedSurface(
            shape = RoundedCornerShape(22.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ReedText(
                    text = stringResource(R.string.flashcards_done_title),
                    style = ReedTheme.typography.headlineMedium.copy(
                        fontFamily = BitterFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                ReedText(
                    text = stringResource(R.string.flashcards_done_subtitle),
                    style = ReedTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                ReedSurface(
                    onClick = onToDictionaryClick,
                    shape = CircleShape,
                    color = palette.highlightFill,
                    pressScale = 0.97f,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("flashcards_done_to_dictionary_btn")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    ) {
                        BasicText(
                            text = stringResource(R.string.flashcards_done_to_dictionary),
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = palette.highlightInk
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (remainingNewCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    ReedSurface(
                        onClick = onAddTenMoreNewToday,
                        shape = CircleShape,
                        color = palette.background,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        pressScale = 0.97f,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("flashcards_done_add_more_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            BasicText(
                                text = stringResource(R.string.flashcards_done_add_more),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = palette.textPrimary
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (canUndo) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .reedMinTouchTarget()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onUndo
                            )
                            .testTag("flashcards_undo_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(palette.background)
                                .border(1.dp, palette.cardBorder, CircleShape)
                                .padding(horizontal = 16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReedIcon(
                                    imageVector = ReedIcons.Undo,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                BasicText(
                                    text = stringResource(R.string.flashcards_undo_desc),
                                    style = ReedTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        color = palette.textPrimary,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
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
private fun LeechNoteOverlay(
    card: FlashcardDomain,
    palette: FlashcardPalette,
    onDismiss: () -> Unit,
    onSaveNote: (String) -> Unit,
    onArchive: () -> Unit
) {
    var draftNote by remember(card.id, card.note) { mutableStateOf(card.note.orEmpty()) }

    BackHandler(onBack = onDismiss)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .imePadding()
            .padding(horizontal = 24.dp)
    ) {
        ReedSurface(
            shape = RoundedCornerShape(22.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReedText(
                        text = stringResource(R.string.flashcards_leech_dialog_title),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontFamily = BitterFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.textPrimary
                    )
                    ReedText(
                        text = card.headword,
                        style = ReedTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.background)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (draftNote.isEmpty()) {
                        ReedText(
                            text = stringResource(R.string.flashcards_leech_note_placeholder),
                            style = ReedTheme.typography.bodyMedium,
                            color = palette.textSecondary.copy(alpha = 0.65f)
                        )
                    }
                    BasicTextField(
                        value = draftNote,
                        onValueChange = { draftNote = it },
                        textStyle = ReedTheme.typography.bodyMedium.copy(
                            color = palette.textPrimary
                        ),
                        cursorBrush = SolidColor(palette.progressFill),
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("flashcard_leech_note_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReedSurface(
                        onClick = onArchive,
                        shape = CircleShape,
                        color = palette.leechFill,
                        border = BorderStroke(1.dp, palette.leechBorder),
                        pressScale = 0.97f,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("flashcard_leech_archive_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            BasicText(
                                text = stringResource(R.string.flashcards_leech_archive),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.leechText,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    ReedSurface(
                        onClick = { onSaveNote(draftNote) },
                        shape = CircleShape,
                        color = palette.highlightFill,
                        pressScale = 0.97f,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("flashcard_leech_save_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            BasicText(
                                text = stringResource(R.string.flashcards_leech_save_note),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.highlightInk,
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
    }
}
