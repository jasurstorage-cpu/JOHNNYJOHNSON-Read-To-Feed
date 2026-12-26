package com.example.ui.saved

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BitterFontFamily
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

@Composable
internal fun SafeDeleteArticleWordsSheet(
    articleTitle: String,
    wordCount: Int,
    addedCount: Int,
    onDismiss: () -> Unit,
    onRemoveFromCards: () -> Unit,
    onDeleteWordsFromList: () -> Unit
) {
    val isDark = ReedTheme.colors.isDark
    val sheetBg = if (isDark) Color(0xFF1C1A17) else ReedTheme.colors.surface
    val sheetBorder = if (isDark) Color(0xFF2D2924) else ReedTheme.colors.cardBorder
    val creamFill = Color(0xFFDDD4C1)
    val creamInk = Color(0xFF141210)
    val primaryText = if (isDark) Color(0xFFE8E0CC) else ReedTheme.colors.textPrimary
    val secondaryText = if (isDark) Color(0xFF9A9080) else ReedTheme.colors.textSecondary
    val dangerAccent = if (isDark) Color(0xFFD9826C) else Color(0xFFA63D2F)
    val subtlePillBg = if (isDark) Color(0xFF141210) else ReedTheme.colors.background

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("safe_delete_article_sheet_backdrop")
    ) {
        ReedSurface(
            shape = RoundedCornerShape(22.dp),
            color = sheetBg,
            border = BorderStroke(1.dp, sheetBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .pointerInput(Unit) { detectTapGestures {} }
                .testTag("safe_delete_article_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .background(sheetBorder, CircleShape)
                )

                Spacer(modifier = Modifier.height(2.dp))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReedText(
                        text = articleTitle,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontFamily = BitterFontFamily,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp
                        ),
                        color = primaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val countLabel = pluralStringResource(
                        R.plurals.saved_words_short_count,
                        wordCount,
                        wordCount
                    )
                    ReedText(
                        text = "$countLabel · ${stringResource(R.string.saved_safe_delete_hint)}",
                        style = ReedTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = secondaryText
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                if (addedCount > 0) {
                    SheetActionPill(
                        label = stringResource(R.string.saved_safe_delete_remove_cards),
                        backgroundColor = creamFill,
                        borderColor = null,
                        textColor = creamInk,
                        onClick = onRemoveFromCards,
                        modifier = Modifier.testTag("safe_delete_remove_cards_btn")
                    )
                }

                SheetActionPill(
                    label = stringResource(R.string.saved_safe_delete_words_from_list),
                    backgroundColor = subtlePillBg,
                    borderColor = dangerAccent.copy(alpha = 0.5f),
                    textColor = dangerAccent,
                    onClick = onDeleteWordsFromList,
                    modifier = Modifier.testTag("safe_delete_words_btn")
                )

                SheetActionPill(
                    label = stringResource(R.string.common_cancel),
                    backgroundColor = Color.Transparent,
                    borderColor = null,
                    textColor = secondaryText,
                    onClick = onDismiss,
                    modifier = Modifier.testTag("safe_delete_cancel_btn")
                )
            }
        }
    }
}

@Composable
internal fun SafeDeleteWordsConfirmSheet(
    title: String,
    wordCount: Int,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val isDark = ReedTheme.colors.isDark
    val sheetBg = if (isDark) Color(0xFF1C1A17) else ReedTheme.colors.surface
    val sheetBorder = if (isDark) Color(0xFF2D2924) else ReedTheme.colors.cardBorder
    val primaryText = if (isDark) Color(0xFFE8E0CC) else ReedTheme.colors.textPrimary
    val secondaryText = if (isDark) Color(0xFF9A9080) else ReedTheme.colors.textSecondary
    val dangerAccent = if (isDark) Color(0xFFD9826C) else Color(0xFFA63D2F)
    val subtlePillBg = if (isDark) Color(0xFF141210) else ReedTheme.colors.background

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("safe_delete_words_confirm_backdrop")
    ) {
        ReedSurface(
            shape = RoundedCornerShape(22.dp),
            color = sheetBg,
            border = BorderStroke(1.dp, sheetBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .pointerInput(Unit) { detectTapGestures {} }
                .testTag("safe_delete_words_confirm_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .background(sheetBorder, CircleShape)
                )

                Spacer(modifier = Modifier.height(2.dp))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReedText(
                        text = title,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontFamily = BitterFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = primaryText
                    )
                    val countLabel = pluralStringResource(
                        R.plurals.saved_words_short_count,
                        wordCount,
                        wordCount
                    )
                    ReedText(
                        text = "$countLabel · ${stringResource(R.string.saved_safe_delete_hint)}",
                        style = ReedTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = secondaryText
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                SheetActionPill(
                    label = stringResource(R.string.saved_safe_delete_confirm_words),
                    backgroundColor = subtlePillBg,
                    borderColor = dangerAccent.copy(alpha = 0.5f),
                    textColor = dangerAccent,
                    onClick = onConfirmDelete,
                    modifier = Modifier.testTag("safe_delete_words_confirm_btn")
                )

                SheetActionPill(
                    label = stringResource(R.string.common_cancel),
                    backgroundColor = Color.Transparent,
                    borderColor = null,
                    textColor = secondaryText,
                    onClick = onDismiss,
                    modifier = Modifier.testTag("safe_delete_words_confirm_cancel_btn")
                )
            }
        }
    }
}

@Composable
internal fun CsvExportBottomSheet(
    totalAllCount: Int,
    activeCardsCount: Int,
    filteredCount: Int?,
    selectedCount: Int?,
    onSelectScope: (CsvExportScope) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = ReedTheme.colors.isDark
    val sheetBg = if (isDark) Color(0xFF1C1A17) else ReedTheme.colors.surface
    val sheetBorder = if (isDark) Color(0xFF2D2924) else ReedTheme.colors.cardBorder
    val creamFill = Color(0xFFDDD4C1)
    val creamInk = Color(0xFF141210)
    val primaryText = if (isDark) Color(0xFFE8E0CC) else ReedTheme.colors.textPrimary
    val secondaryText = if (isDark) Color(0xFF9A9080) else ReedTheme.colors.textSecondary
    val subtlePillBg = if (isDark) Color(0xFF141210) else ReedTheme.colors.background

    val showSelected = selectedCount != null && selectedCount > 0
    val showFiltered = filteredCount != null && filteredCount > 0 && filteredCount != totalAllCount
    val showActive = activeCardsCount > 0
    val showAll = totalAllCount > 0

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("csv_export_sheet_backdrop")
    ) {
        ReedSurface(
            shape = RoundedCornerShape(22.dp),
            color = sheetBg,
            border = BorderStroke(1.dp, sheetBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .pointerInput(Unit) { detectTapGestures {} }
                .testTag("csv_export_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .background(sheetBorder, CircleShape)
                )

                Spacer(modifier = Modifier.height(2.dp))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReedText(
                        text = stringResource(R.string.saved_csv_sheet_title),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontFamily = BitterFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = primaryText
                    )
                    ReedText(
                        text = stringResource(R.string.saved_csv_sheet_caption),
                        style = ReedTheme.typography.bodySmall,
                        color = secondaryText
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                if (showSelected) {
                    CsvScopeRow(
                        label = stringResource(R.string.saved_csv_option_selected, selectedCount),
                        highlighted = true,
                        creamFill = creamFill,
                        creamInk = creamInk,
                        bgColor = subtlePillBg,
                        borderColor = sheetBorder,
                        textColor = primaryText,
                        onClick = { onSelectScope(CsvExportScope.SELECTED) },
                        modifier = Modifier.testTag("csv_export_option_selected")
                    )
                }

                if (showAll) {
                    CsvScopeRow(
                        label = stringResource(R.string.saved_csv_option_all, totalAllCount),
                        highlighted = !showSelected,
                        creamFill = creamFill,
                        creamInk = creamInk,
                        bgColor = subtlePillBg,
                        borderColor = sheetBorder,
                        textColor = primaryText,
                        onClick = { onSelectScope(CsvExportScope.ALL) },
                        modifier = Modifier.testTag("csv_export_option_all")
                    )
                }

                if (showActive) {
                    CsvScopeRow(
                        label = stringResource(R.string.saved_csv_option_active, activeCardsCount),
                        highlighted = false,
                        creamFill = creamFill,
                        creamInk = creamInk,
                        bgColor = subtlePillBg,
                        borderColor = sheetBorder,
                        textColor = primaryText,
                        onClick = { onSelectScope(CsvExportScope.ACTIVE_CARDS) },
                        modifier = Modifier.testTag("csv_export_option_active")
                    )
                }

                if (showFiltered) {
                    CsvScopeRow(
                        label = stringResource(R.string.saved_csv_option_filtered, filteredCount),
                        highlighted = false,
                        creamFill = creamFill,
                        creamInk = creamInk,
                        bgColor = subtlePillBg,
                        borderColor = sheetBorder,
                        textColor = primaryText,
                        onClick = { onSelectScope(CsvExportScope.FILTERED) },
                        modifier = Modifier.testTag("csv_export_option_filtered")
                    )
                }

                SheetActionPill(
                    label = stringResource(R.string.common_cancel),
                    backgroundColor = Color.Transparent,
                    borderColor = null,
                    textColor = secondaryText,
                    onClick = onDismiss,
                    modifier = Modifier.testTag("csv_export_cancel_btn")
                )
            }
        }
    }
}

@Composable
private fun CsvScopeRow(
    label: String,
    highlighted: Boolean,
    creamFill: Color,
    creamInk: Color,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReedSurface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) creamFill else bgColor,
        border = if (highlighted) null else BorderStroke(1.dp, borderColor),
        pressScale = 0.98f,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = label,
                style = ReedTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    color = if (highlighted) creamInk else textColor,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            ReedIcon(
                imageVector = ReedIcons.FileDownload,
                contentDescription = null,
                tint = if (highlighted) creamInk else textColor.copy(alpha = 0.8f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SheetActionPill(
    label: String,
    backgroundColor: Color,
    borderColor: Color?,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        ReedSurface(
            shape = CircleShape,
            color = backgroundColor,
            border = borderColor?.let { BorderStroke(1.dp, it) },
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                BasicText(
                    text = label,
                    style = ReedTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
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
