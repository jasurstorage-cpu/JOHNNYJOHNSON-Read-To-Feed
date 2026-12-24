package com.example.ui.flashcards

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardTriageAction
import com.example.ui.theme.BitterFontFamily
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

@Composable
fun FlashcardTriageScreen(
    viewModel: FlashcardTriageViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBackClick)

    FlashcardTriageContent(
        state = state,
        onBackClick = onBackClick,
        onAction = viewModel::triageCurrent
    )
}

@Composable
fun FlashcardTriageContent(
    state: TriageUiState,
    onBackClick: () -> Unit,
    onAction: (FlashcardTriageAction) -> Unit
) {
    val palette = flashcardPalette()
    val language = LocalAppLanguage.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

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
                    .testTag("triage_back_btn")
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

            ReedText(
                text = stringResource(R.string.flashcards_triage_title),
                style = ReedTheme.typography.titleMedium.copy(
                    fontFamily = BitterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                ),
                color = palette.textPrimary,
                maxLines = 1
            )

            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.width(48.dp)
            ) {
                if (state.cards.isNotEmpty()) {
                    ReedText(
                        text = state.cards.size.toString(),
                        style = ReedTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.testTag("triage_remaining_count")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (state.isEmpty) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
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
                            text = stringResource(R.string.flashcards_triage_empty_title),
                            style = ReedTheme.typography.headlineMedium.copy(
                                fontFamily = BitterFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ReedText(
                            text = stringResource(R.string.flashcards_triage_empty_subtitle),
                            style = ReedTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            val activeCard = state.currentCard
            AnimatedContent(
                targetState = activeCard,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "triage_card_fade"
            ) { card ->
                if (card != null) {
                    TriageCardView(
                        card = card,
                        language = language,
                        palette = palette,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Spacer(modifier = Modifier.fillMaxSize())
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // "Знаю" -> ARCHIVED
                TriageActionPill(
                    label = stringResource(R.string.flashcards_triage_know),
                    isPrimary = false,
                    palette = palette,
                    testTag = "triage_know_btn",
                    onClick = { onAction(FlashcardTriageAction.KNOW) },
                    modifier = Modifier.weight(1f)
                )
                // "Позже" -> stay INBOX, advance
                TriageActionPill(
                    label = stringResource(R.string.flashcards_triage_later),
                    isPrimary = false,
                    palette = palette,
                    testTag = "triage_later_btn",
                    onClick = { onAction(FlashcardTriageAction.LATER) },
                    modifier = Modifier.weight(1f)
                )
                // "Учить" -> solid cream #DDD4C1 -> ACTIVE + NEW
                TriageActionPill(
                    label = stringResource(R.string.flashcards_triage_learn),
                    isPrimary = true,
                    palette = palette,
                    testTag = "triage_learn_btn",
                    onClick = { onAction(FlashcardTriageAction.LEARN) },
                    modifier = Modifier.weight(1.15f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TriageCardView(
    card: FlashcardDomain,
    language: AppLanguage,
    palette: FlashcardPalette,
    modifier: Modifier = Modifier
) {
    val phraseBreak = remember {
        LineBreak(
            strategy = LineBreak.Strategy.Simple,
            strictness = LineBreak.Strictness.Normal,
            wordBreak = LineBreak.WordBreak.Phrase
        )
    }
    val metaLine = remember(card.pronunciation, card.hanja) {
        buildList {
            card.pronunciation?.takeIf { it.isNotBlank() }?.let { add("[$it]") }
            card.hanja?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString(" · ")
    }
    val example = card.primaryExample
    val meaning = card.localizedMeaning(language)

    ReedSurface(
        shape = RoundedCornerShape(22.dp),
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = modifier.testTag("triage_card_surface")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val levelTag = card.levelTag?.takeIf { it.isNotBlank() }
                if (levelTag != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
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

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, palette.cardBorder, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.flashcards_source_article),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                }

                if (card.hasMultipleArticles) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, palette.progressFill.copy(alpha = 0.55f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                            .testTag("triage_multi_article_badge")
                    ) {
                        ReedText(
                            text = stringResource(R.string.flashcards_multi_article_badge),
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.progressFill,
                            maxLines = 1
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                ReedText(
                    text = card.headword,
                    style = ReedTheme.typography.headlineLarge.copy(
                        fontFamily = BitterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 34.sp,
                        lineHeight = 42.sp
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
                        style = ReedTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (meaning.isNotBlank() || (example != null && example.ko.isNotBlank())) {
                    Spacer(modifier = Modifier.height(18.dp))
                    ReedDivider(
                        color = palette.divider,
                        thickness = 1.dp,
                        modifier = Modifier.fillMaxWidth(0.86f)
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                }

                if (meaning.isNotBlank()) {
                    ReedText(
                        text = meaning,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontFamily = BitterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 19.sp
                        ),
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (example != null && example.ko.isNotBlank()) {
                    ReedText(
                        text = example.ko,
                        style = ReedTheme.typography.bodyLarge.copy(
                            fontSize = 15.5.sp,
                            lineHeight = 23.sp,
                            lineBreak = phraseBreak
                        ),
                        color = palette.textPrimary.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    val translation = example.localizedTranslation(language)
                    if (translation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        ReedText(
                            text = translation,
                            style = ReedTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            ),
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TriageActionPill(
    label: String,
    isPrimary: Boolean,
    palette: FlashcardPalette,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isPrimary) palette.highlightFill else palette.cardSurface,
        border = if (isPrimary) null else BorderStroke(1.dp, palette.cardBorder),
        pressScale = 0.97f,
        modifier = modifier
            .height(50.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp)
        ) {
            BasicText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isPrimary) palette.highlightInk else palette.textPrimary,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
