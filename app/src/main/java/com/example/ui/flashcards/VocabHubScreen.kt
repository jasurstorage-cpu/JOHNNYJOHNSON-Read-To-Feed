package com.example.ui.flashcards

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.FlashcardStudySettings
import com.example.ui.theme.BitterFontFamily
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import kotlin.math.abs

@Composable
fun VocabHubScreen(
    dueCount: Int,
    inboxCount: Int = 0,
    dailyNewLimit: Int = FlashcardStudySettings.DEFAULT_DAILY_NEW_LIMIT,
    desiredRetention: Double = FlashcardStudySettings.DEFAULT_DESIRED_RETENTION,
    onSelectDailyNewLimit: (Int) -> Unit = {},
    onSelectDesiredRetention: (Double) -> Unit = {},
    onBackClick: () -> Unit,
    onReviewNowClick: () -> Unit,
    onOpenTriageClick: () -> Unit = {},
    onOpenDictionaryClick: () -> Unit
) {
    val palette = flashcardPalette()

    BackHandler(onBack = onBackClick)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedIconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("vocab_hub_back_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                ) {
                    ReedSurface(
                        shape = CircleShape,
                        color = palette.cardSurface,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.fillMaxSize()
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
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        ReedText(
            text = stringResource(R.string.vocab_hub_title),
            style = ReedTheme.typography.headlineLarge.copy(
                fontFamily = BitterFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = palette.textPrimary,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .testTag("vocab_hub_title")
        )

        Spacer(modifier = Modifier.height(6.dp))

        ReedText(
            text = stringResource(R.string.vocab_hub_subtitle),
            style = ReedTheme.typography.bodyMedium,
            color = palette.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        ReedSurface(
            onClick = onReviewNowClick,
            shape = RoundedCornerShape(22.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder),
            pressScale = 0.98f,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vocab_hub_review_now_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ReedSurface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.highlightFill,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            ReedIcon(
                                imageVector = ReedIcons.FlashcardDeck,
                                contentDescription = null,
                                tint = palette.highlightInk,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        ReedText(
                            text = stringResource(R.string.vocab_hub_review_now),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ReedText(
                            text = stringResource(
                                if (dueCount > 0) {
                                    R.string.vocab_hub_review_subtitle
                                } else {
                                    R.string.vocab_hub_review_done_subtitle
                                }
                            ),
                            style = ReedTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                if (dueCount > 0) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.highlightFill)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("vocab_hub_due_badge")
                    ) {
                        ReedText(
                            text = dueCount.toString(),
                            style = ReedTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.highlightInk,
                            maxLines = 1
                        )
                    }
                } else {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        ReedSurface(
            onClick = onOpenTriageClick,
            shape = RoundedCornerShape(22.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder),
            pressScale = 0.98f,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vocab_hub_inbox_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ReedText(
                        text = stringResource(R.string.vocab_hub_inbox_row, inboxCount),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    ReedText(
                        text = stringResource(R.string.vocab_hub_inbox_subtitle),
                        style = ReedTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        ReedSurface(
            onClick = onOpenDictionaryClick,
            shape = RoundedCornerShape(22.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder),
            pressScale = 0.98f,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vocab_hub_open_dictionary_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ReedSurface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.background,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            ReedIcon(
                                imageVector = ReedIcons.MenuBook,
                                contentDescription = null,
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        ReedText(
                            text = stringResource(R.string.vocab_hub_open_dictionary),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ReedText(
                            text = stringResource(R.string.vocab_hub_open_dictionary_subtitle),
                            style = ReedTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        VocabStudySettingsCard(
            palette = palette,
            dailyNewLimit = dailyNewLimit,
            desiredRetention = desiredRetention,
            onSelectDailyNewLimit = onSelectDailyNewLimit,
            onSelectDesiredRetention = onSelectDesiredRetention
        )

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun VocabStudySettingsCard(
    palette: FlashcardPalette,
    dailyNewLimit: Int,
    desiredRetention: Double,
    onSelectDailyNewLimit: (Int) -> Unit,
    onSelectDesiredRetention: (Double) -> Unit
) {
    val unlimitedLabel = stringResource(R.string.vocab_hub_settings_unlimited)
    ReedSurface(
        shape = RoundedCornerShape(22.dp),
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vocab_hub_settings_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReedText(
                    text = stringResource(R.string.vocab_hub_settings_daily_new),
                    style = ReedTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    color = palette.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlashcardStudySettings.NEW_LIMIT_OPTIONS.forEach { option ->
                        val label = if (option == FlashcardStudySettings.UNLIMITED_NEW_LIMIT) {
                            unlimitedLabel
                        } else {
                            option.toString()
                        }
                        SettingChoicePill(
                            label = label,
                            selected = dailyNewLimit == option,
                            palette = palette,
                            testTag = "vocab_hub_new_limit_${if (option < 0) "inf" else option}",
                            onClick = { onSelectDailyNewLimit(option) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReedText(
                    text = stringResource(R.string.vocab_hub_settings_retention),
                    style = ReedTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    color = palette.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlashcardStudySettings.RETENTION_OPTIONS.forEach { option ->
                        val pct = (option * 100).toInt()
                        SettingChoicePill(
                            label = "$pct%",
                            selected = abs(desiredRetention - option) < 0.01,
                            palette = palette,
                            testTag = "vocab_hub_retention_$pct",
                            onClick = { onSelectDesiredRetention(option) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                ReedText(
                    text = stringResource(R.string.vocab_hub_settings_retention_hint),
                    style = ReedTheme.typography.bodySmall.copy(
                        fontSize = 12.sp
                    ),
                    color = palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun SettingChoicePill(
    label: String,
    selected: Boolean,
    palette: FlashcardPalette,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) palette.highlightFill else palette.background,
        border = if (selected) null else BorderStroke(1.dp, palette.cardBorder),
        pressScale = 0.96f,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            BasicText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = if (selected) palette.highlightInk else palette.textPrimary,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
