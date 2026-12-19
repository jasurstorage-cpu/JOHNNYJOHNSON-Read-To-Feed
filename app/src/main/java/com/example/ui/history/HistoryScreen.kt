package com.example.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.ReadingSummary
import com.example.ui.common.ArticleStatusPill
import com.example.ui.common.DateFormatUtil
import com.example.ui.common.DeleteArticleConfirmationDialog
import com.example.ui.common.EditorialFilterChip
import com.example.ui.common.PinnedArticleBadge
import com.example.ui.common.articleActionText
import com.example.ui.common.formatArticleStudyTime
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.reedTogglePop
import java.util.Locale

private object HistoryListColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.cardBorder
}

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onBackClick: () -> Unit,
    onReadingClick: (ReadingSummary) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDeleteReading by remember { mutableStateOf<ReadingSummary?>(null) }

    val locale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }

    BackHandler {
        if (pendingDeleteReading != null) {
            pendingDeleteReading = null
        } else {
            onBackClick()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HistoryListColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReedIconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("history_back_btn")
            ) {
                ReedIcon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = HistoryListColors.CharcoalBlack
                )
            }
        }

        ReedText(
            text = stringResource(R.string.history_title),
            style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                ReedTheme.typography.headlineLarge
            } else {
                ReedTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    letterSpacing = (-0.8).sp
                )
            },
            color = HistoryListColors.CharcoalBlack,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 4.dp)
                .testTag("history_screen_title")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorialFilterChip(
                label = stringResource(R.string.filter_all),
                selected = uiState.filter == ArticleFilter.ALL,
                onClick = { viewModel.setFilter(ArticleFilter.ALL) },
                modifier = Modifier.testTag("history_filter_all")
            )
            EditorialFilterChip(
                label = stringResource(R.string.filter_pinned),
                selected = uiState.filter == ArticleFilter.PINNED,
                showGoldPinIcon = true,
                onClick = { viewModel.setFilter(ArticleFilter.PINNED) },
                modifier = Modifier.testTag("history_filter_pinned")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        ReedDivider(color = HistoryListColors.GraphiteBorder)

        if (!uiState.isLoading && uiState.items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                ReedText(
                    text = stringResource(
                        if (uiState.filter == ArticleFilter.PINNED) {
                            R.string.history_pinned_empty
                        } else {
                            R.string.history_empty
                        }
                    ),
                    style = ReedTheme.typography.bodyMedium,
                    color = HistoryListColors.MutedGray,
                    modifier = Modifier.testTag("history_empty_state")
                )
            }
        } else {
            val listState = rememberLazyListState()
            val itemCount = uiState.items.size
            val hasMore = uiState.hasMore
            val shouldLoadMore by remember(itemCount, hasMore) {
                derivedStateOf {
                    if (!hasMore || itemCount == 0) return@derivedStateOf false
                    val layoutInfo = listState.layoutInfo
                    val totalItems = layoutInfo.totalItemsCount
                    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                    totalItems > 0 && lastVisible >= totalItems - 3
                }
            }

            LaunchedEffect(shouldLoadMore, itemCount) {
                if (shouldLoadMore) {
                    viewModel.loadNextPage()
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = uiState.items,
                    key = { it.id },
                    contentType = { "history_item" }
                ) { reading ->
                    HistoryReadingCard(
                        reading = reading,
                        locale = locale,
                        onClick = { onReadingClick(reading) },
                        onTogglePin = { viewModel.togglePin(reading.id, reading.isPinned) },
                        onDeleteClick = { pendingDeleteReading = reading }
                    )
                }
            }
        }
    }

    val deleteTarget = pendingDeleteReading
    if (deleteTarget != null) {
        DeleteArticleConfirmationDialog(
            articleTitle = deleteTarget.title,
            onDismiss = { pendingDeleteReading = null },
            onConfirmDelete = { deleteLinkedWords ->
                viewModel.deleteArticle(deleteTarget.id, deleteLinkedWords)
                pendingDeleteReading = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryReadingCard(
    reading: ReadingSummary,
    locale: Locale,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val gold = festiveGoldColor()
    val dateLabel = remember(reading.createdAt, locale) {
        DateFormatUtil.formatEditorialDate(reading.createdAt, locale)
    }
    val studyTimeLabel = formatArticleStudyTime(reading.studySeconds)
    val metaLabel = if (studyTimeLabel != null) {
        "$dateLabel · $studyTimeLabel"
    } else {
        dateLabel
    }

    ReedSurface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = HistoryListColors.CardWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (reading.isPinned) gold.copy(alpha = 0.55f) else HistoryListColors.GraphiteBorder
        ),
        pressScale = 0.985f,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_item_${reading.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    ReedText(
                        text = reading.level.displayName,
                        style = ReedTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = HistoryListColors.CharcoalBlack,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )

                    if (reading.isPinned) {
                        PinnedArticleBadge(
                            testTag = "history_pinned_badge_${reading.id}"
                        )
                    }

                    if (reading.isSample) {
                        ReedSurface(
                            shape = CircleShape,
                            color = ReedTheme.colors.surfaceSoft,
                            border = BorderStroke(1.dp, ReedTheme.colors.borderSubtle),
                            modifier = Modifier.testTag("history_sample_badge_${reading.id}")
                        ) {
                            ReedText(
                                text = stringResource(R.string.common_sample_badge),
                                style = ReedTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = HistoryListColors.CharcoalBlack,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    ArticleStatusPill(reading = reading)
                }

                ReedText(
                    text = metaLabel,
                    style = ReedTheme.typography.labelSmall,
                    color = HistoryListColors.MutedGray,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            ReedText(
                text = reading.title,
                style = ReedTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                ),
                color = HistoryListColors.CharcoalBlack,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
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
                    color = HistoryListColors.MutedGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ReedText(
                        text = articleActionText(reading),
                        style = ReedTheme.typography.labelSmall.copy(
                            fontWeight = if (reading.isCompleted || reading.answeredCount > 0) {
                                FontWeight.Bold
                            } else {
                                FontWeight.SemiBold
                            }
                        ),
                        color = HistoryListColors.CharcoalBlack,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("history_article_action_${reading.id}")
                    )

                    ReedIconButton(
                        onClick = onTogglePin,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("history_pin_btn_${reading.id}")
                    ) {
                        ReedIcon(
                            imageVector = if (reading.isPinned) {
                                ReedIcons.PushPinFilled
                            } else {
                                ReedIcons.PushPin
                            },
                            contentDescription = stringResource(
                                if (reading.isPinned) R.string.action_unpin else R.string.action_pin
                            ),
                            tint = if (reading.isPinned) gold else HistoryListColors.MutedGray,
                            modifier = Modifier
                                .size(18.dp)
                                .reedTogglePop(reading.isPinned)
                        )
                    }

                    ReedIconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("history_delete_btn_${reading.id}")
                    ) {
                        ReedIcon(
                            imageVector = ReedIcons.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete_article),
                            tint = HistoryListColors.MutedGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
