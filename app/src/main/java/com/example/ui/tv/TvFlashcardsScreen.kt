package com.example.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.flashcards.FlashcardRating
import com.example.domain.flashcards.FlashcardTriageAction
import com.example.ui.flashcards.FlashcardReviewViewModel
import com.example.ui.flashcards.FlashcardTriageViewModel
import com.example.ui.flashcards.flashcardPalette
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

/**
 * Dedicated 10-foot Android TV Flashcard Review screen (FSRS-7).
 * Uses OK to flip the card and a 4-column horizontal rating bar for effortless remote review.
 */
@Composable
fun TvFlashcardReviewScreen(
    viewModel: FlashcardReviewViewModel,
    onBackClick: () -> Unit,
    onToDictionaryClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = flashcardPalette()
    val tvPalette = rememberTvPalette()
    val metrics = rememberTvUiMetrics()
    val appLanguage = LocalAppLanguage.current

    val cardFocus = remember { FocusRequester() }
    val goodFocus = remember { FocusRequester() }

    LaunchedEffect(state.currentCard?.id, state.isRevealed) {
        if (!state.isLoading && !state.isDone) {
            runCatching {
                if (state.isRevealed) goodFocus.requestFocus() else cardFocus.requestFocus()
            }
        }
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("tv_flashcard_review_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_nav_flashcards),
            subtitle = if (state.totalCount > 0) "${state.displayPosition} / ${state.totalCount}" else null,
            onBackClick = onBackClick,
            trailing = {
                if (state.canUndo) {
                    TvActionButton(
                        label = stringResource(R.string.flashcards_undo_desc),
                        isPrimary = false,
                        height = 42.dp,
                        onClick = viewModel::onUndo
                    )
                }
                state.currentCard?.let { card ->
                    TvActionButton(
                        label = stringResource(R.string.flashcards_leech_archive),
                        isPrimary = false,
                        height = 42.dp,
                        onClick = { viewModel.onArchiveCard(card.id) }
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.tv_nav_vocabulary),
                    isPrimary = false,
                    height = 42.dp,
                    onClick = onToDictionaryClick
                )
            }
        )

        // Progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.safeHorizontal)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.progressTrack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(state.progressFraction.coerceIn(0f, 1f))
                    .height(6.dp)
                    .background(palette.progressFill, RoundedCornerShape(999.dp))
            )
        }

        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ReedCircularProgressIndicator(color = palette.progressFill, strokeWidth = 3.dp)
                }
            }

            state.isDone || state.currentCard == null -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(metrics.safeHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 620.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.cardSurface)
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
                            .padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ReedText(
                            text = stringResource(R.string.tv_no_due_cards_title),
                            style = ReedTheme.typography.headlineMedium,
                            color = palette.textPrimary
                        )
                        ReedText(
                            text = stringResource(R.string.tv_no_due_cards_msg),
                            style = ReedTheme.typography.bodyLarge,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (state.remainingNewCount > 0) {
                                TvActionButton(
                                    label = stringResource(R.string.tv_add_ten_new),
                                    onClick = viewModel::onAddTenMoreNewToday
                                )
                            }
                            TvActionButton(
                                label = stringResource(R.string.tv_done_home),
                                isPrimary = state.remainingNewCount <= 0,
                                onClick = onBackClick
                            )
                        }
                    }
                }
            }

            else -> {
                val card = state.currentCard!!
                val primaryExample = card.primaryExample
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = metrics.safeHorizontal, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    TvFocusableCard(
                        onClick = viewModel::onFlip,
                        shape = RoundedCornerShape(22.dp),
                        containerColor = palette.cardSurface,
                        focusedContainerColor = tvPalette.focusSurface,
                        borderColor = palette.cardBorder,
                        focusedBorderColor = tvPalette.focusRing,
                        focusStroke = metrics.focusStroke,
                        focusRequester = cardFocus,
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 860.dp)
                            .weight(1f)
                            .testTag("tv_flashcard_surface")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 40.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (!card.levelTag.isNullOrBlank()) {
                                ReedText(
                                    text = card.levelTag.orEmpty(),
                                    style = ReedTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    ),
                                    color = palette.progressFill
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            TvKoreanText(
                                text = card.headword,
                                fontSize = if (metrics.isCompact720p) 44.sp else 56.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 2
                            )

                            if (!state.isRevealed) {
                                if (primaryExample != null && primaryExample.ko.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(18.dp))
                                    TvKoreanText(
                                        text = primaryExample.ko,
                                        fontSize = 20.sp,
                                        color = palette.textSecondary,
                                        maxLines = 2
                                    )
                                }
                                Spacer(modifier = Modifier.height(28.dp))
                                ReedText(
                                    text = stringResource(R.string.tv_show_answer),
                                    style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = tvPalette.gold
                                )
                            } else {
                                Spacer(modifier = Modifier.height(16.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.6f)
                                        .height(1.dp)
                                        .background(palette.divider)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                ReedText(
                                    text = card.localizedMeaning(appLanguage),
                                    style = ReedTheme.typography.headlineMedium.copy(
                                        fontSize = if (metrics.isCompact720p) 24.sp else 30.sp
                                    ),
                                    color = palette.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                val metaLine = listOfNotNull(
                                    card.pronunciation?.takeIf { it.isNotBlank() },
                                    card.hanja?.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                if (metaLine.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    ReedText(
                                        text = metaLine,
                                        style = ReedTheme.typography.bodyLarge,
                                        color = palette.textSecondary
                                    )
                                }
                                if (primaryExample != null && primaryExample.ko.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    TvKoreanText(
                                        text = primaryExample.ko,
                                        fontSize = 19.sp,
                                        color = palette.textSecondary,
                                        maxLines = 2
                                    )
                                    val exTr = primaryExample.localizedTranslation(appLanguage)
                                    if (exTr.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        ReedText(
                                            text = exTr,
                                            style = ReedTheme.typography.bodyMedium,
                                            color = palette.textSecondary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                if (!card.note.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ReedText(
                                        text = card.note.orEmpty(),
                                        style = ReedTheme.typography.bodySmall,
                                        color = tvPalette.gold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Rating row once revealed
                    if (state.isRevealed) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 860.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            TvRatingButton(
                                label = stringResource(R.string.flashcards_rate_again),
                                interval = state.intervals.again,
                                bg = palette.againFill,
                                border = palette.againBorder,
                                textColor = palette.againText,
                                onClick = { viewModel.onRate(FlashcardRating.AGAIN) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tv_rate_again")
                            )
                            TvRatingButton(
                                label = stringResource(R.string.flashcards_rate_hard),
                                interval = state.intervals.hard,
                                bg = palette.hardFill,
                                border = palette.hardBorder,
                                textColor = palette.hardText,
                                onClick = { viewModel.onRate(FlashcardRating.HARD) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tv_rate_hard")
                            )
                            TvRatingButton(
                                label = stringResource(R.string.flashcards_rate_good),
                                interval = state.intervals.good,
                                bg = palette.easyFill,
                                border = tvPalette.gold,
                                textColor = palette.textPrimary,
                                focusRequester = goodFocus,
                                onClick = { viewModel.onRate(FlashcardRating.GOOD) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tv_rate_good")
                            )
                            TvRatingButton(
                                label = stringResource(R.string.flashcards_rate_easy),
                                interval = state.intervals.easy,
                                bg = palette.easyFill,
                                border = palette.easyBorder,
                                textColor = palette.easyText,
                                onClick = { viewModel.onRate(FlashcardRating.EASY) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tv_rate_easy")
                            )
                        }
                    } else {
                        TvKeyHintBar(
                            hints = listOf(
                                "OK" to stringResource(R.string.tv_hint_flip),
                                "BACK" to stringResource(R.string.tv_hint_back)
                            ),
                            modifier = Modifier.widthIn(max = 860.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvRatingButton(
    label: String,
    interval: String,
    bg: androidx.compose.ui.graphics.Color,
    border: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val tvPalette = rememberTvPalette()
    TvFocusableCard(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        containerColor = bg,
        focusedContainerColor = tvPalette.focusSurface,
        borderColor = border,
        focusedBorderColor = tvPalette.focusRing,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        modifier = modifier.height(68.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ReedText(
                text = label,
                style = ReedTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = textColor
            )
            ReedText(
                text = interval,
                style = ReedTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.78f)
            )
        }
    }
}

/**
 * Remote-friendly replacement for swipe triage on Android TV.
 */
@Composable
fun TvFlashcardTriageScreen(
    viewModel: FlashcardTriageViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = flashcardPalette()
    val metrics = rememberTvUiMetrics()
    val appLanguage = LocalAppLanguage.current
    val learnFocus = remember { FocusRequester() }

    LaunchedEffect(state.currentCard?.id) {
        if (state.currentCard != null) {
            runCatching { learnFocus.requestFocus() }
        }
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("tv_flashcard_triage_screen")
    ) {
        TvTopBar(
            title = stringResource(R.string.tv_triage_inbox),
            subtitle = "${state.totalInboxCount}",
            onBackClick = onBackClick
        )

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ReedCircularProgressIndicator(color = palette.progressFill, strokeWidth = 3.dp)
            }
        } else if (state.isEmpty || state.currentCard == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(metrics.safeHorizontal),
                contentAlignment = Alignment.Center
            ) {
                TvEmptyPanel(
                    title = stringResource(R.string.tv_no_due_cards_title),
                    message = stringResource(R.string.tv_done_home),
                    actionLabel = stringResource(R.string.common_back),
                    onAction = onBackClick
                )
            }
        } else {
            val card = state.currentCard!!
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = metrics.safeHorizontal, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.cardSurface)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
                        .padding(36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TvKoreanText(
                        text = card.headword,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold
                    )
                    ReedText(
                        text = card.localizedMeaning(appLanguage),
                        style = ReedTheme.typography.headlineSmall,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TvActionButton(
                        label = stringResource(R.string.flashcards_triage_know),
                        isPrimary = false,
                        height = 56.dp,
                        onClick = { viewModel.triageCurrent(FlashcardTriageAction.KNOW) },
                        modifier = Modifier.weight(1f)
                    )
                    TvActionButton(
                        label = stringResource(R.string.flashcards_triage_later),
                        isPrimary = false,
                        height = 56.dp,
                        onClick = { viewModel.triageCurrent(FlashcardTriageAction.LATER) },
                        modifier = Modifier.weight(1f)
                    )
                    TvActionButton(
                        label = stringResource(R.string.flashcards_triage_learn),
                        isPrimary = true,
                        height = 56.dp,
                        focusRequester = learnFocus,
                        onClick = { viewModel.triageCurrent(FlashcardTriageAction.LEARN) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
