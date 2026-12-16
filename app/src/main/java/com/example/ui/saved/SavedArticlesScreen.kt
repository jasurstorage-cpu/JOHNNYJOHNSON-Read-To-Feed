package com.example.ui.saved

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.ui.common.DateFormatUtil
import com.example.ui.theme.FestivePineSprig
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale

private object SavedEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.cardBorder
}

@Composable
fun SavedArticlesScreen(
    viewModel: SavedVocabularyViewModel,
    onBackClick: () -> Unit,
    onArticleClick: (readingId: String, readingTitle: String) -> Unit
) {
    val uiState by viewModel.savedArticlesState.collectAsStateWithLifecycle()

    BackHandler {
        onBackClick()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SavedEditorialColors.Background)
    ) {
        WarmCharcoalBottomSnowdrift(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(104.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedIconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("saved_articles_back_btn")
                ) {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = SavedEditorialColors.CharcoalBlack
                    )
                }

                FestivePineSprig(
                    mirrored = true,
                    color = SavedEditorialColors.CharcoalBlack,
                    tag = "festive_saved_header_sprig",
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(20.dp)
                )
            }

        ReedText(
            text = stringResource(R.string.saved_articles_title),
            style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                ReedTheme.typography.headlineLarge
            } else {
                ReedTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    letterSpacing = (-0.8).sp
                )
            },
            color = SavedEditorialColors.CharcoalBlack,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 4.dp)
                .testTag("saved_articles_title")
        )

        Spacer(modifier = Modifier.height(12.dp))
        ReedDivider(color = SavedEditorialColors.GraphiteBorder)

        if (!uiState.isLoading && uiState.articles.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                ReedText(
                    text = stringResource(R.string.saved_articles_empty),
                    style = ReedTheme.typography.bodyMedium,
                    color = SavedEditorialColors.MutedGray
                )
            }
        } else {
            val listState = rememberLazyListState()
            val itemCount = uiState.articles.size
            val hasMore = uiState.hasMore

            LaunchedEffect(listState, itemCount, hasMore) {
                if (!hasMore || itemCount == 0) return@LaunchedEffect
                snapshotFlow {
                    val layoutInfo = listState.layoutInfo
                    val totalItems = layoutInfo.totalItemsCount
                    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                    totalItems >= itemCount && totalItems > 0 && lastVisible >= totalItems - 3
                }
                    .distinctUntilChanged()
                    .collect { nearBottom ->
                        if (nearBottom) {
                            viewModel.loadNextArticlesPage()
                        }
                    }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = uiState.articles,
                    key = { it.reading.id },
                    contentType = { "saved_article_card" }
                ) { summary ->
                    ReedSurface(
                        onClick = { onArticleClick(summary.reading.id, summary.reading.title) },
                        shape = RoundedCornerShape(24.dp),
                        color = SavedEditorialColors.CardWhite,
                        border = BorderStroke(1.dp, SavedEditorialColors.GraphiteBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("saved_article_card_${summary.reading.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReedText(
                                    text = pluralStringResource(
                                        R.plurals.saved_words_count,
                                        summary.wordCount,
                                        summary.wordCount
                                    ),
                                    style = ReedTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavedEditorialColors.CharcoalBlack
                                )

                                val locale = LocalConfiguration.current.locales.let {
                                    if (it.isEmpty) Locale.getDefault() else it[0]
                                }
                                ReedText(
                                    text = DateFormatUtil.formatEditorialDate(summary.reading.createdAt, locale),
                                    style = ReedTheme.typography.labelSmall,
                                    color = SavedEditorialColors.MutedGray
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            ReedText(
                                text = summary.reading.title,
                                style = ReedTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 22.sp
                                ),
                                color = SavedEditorialColors.CharcoalBlack,
                                maxLines = 2,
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
