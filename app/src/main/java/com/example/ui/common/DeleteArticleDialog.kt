package com.example.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.festiveGoldColor
import com.example.ui.theme.reedMinTouchTarget
import kotlinx.coroutines.launch

@Composable
@ReadOnlyComposable
internal fun editorialDangerColor(): Color {
    return if (ReedTheme.colors.isDark) Color(0xFFF27A6E) else Color(0xFFA62C22)
}

@Composable
@ReadOnlyComposable
internal fun editorialOnDangerColor(): Color {
    return if (ReedTheme.colors.isDark) Color(0xFF1E1B18) else Color.White
}

@Composable
fun PinnedArticleBadge(
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val gold = festiveGoldColor()
    ReedSurface(
        shape = CircleShape,
        color = gold.copy(alpha = if (ReedTheme.colors.isDark) 0.16f else 0.12f),
        border = BorderStroke(1.dp, gold.copy(alpha = 0.65f)),
        modifier = modifier.then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            ReedIcon(
                imageVector = ReedIcons.PushPinFilled,
                contentDescription = null,
                tint = gold,
                modifier = Modifier.size(11.dp)
            )
            ReedText(
                text = stringResource(R.string.badge_pinned),
                style = ReedTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = gold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun EditorialFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showGoldPinIcon: Boolean = false
) {
    val colors = ReedTheme.colors
    val gold = festiveGoldColor()
    val reducedMotion = LocalReducedMotion.current
    val tabSpec = tween<Color>(
        durationMillis = if (reducedMotion) 0 else ReedMotionDuration.TAB,
        easing = EditorialEaseOut
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.accentDark else colors.surface,
        animationSpec = tabSpec,
        label = "filter_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.accentDark else colors.cardBorder,
        animationSpec = tabSpec,
        label = "filter_chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.onAccentDark else colors.textPrimary,
        animationSpec = tabSpec,
        label = "filter_chip_text"
    )
    val pinTint by animateColorAsState(
        targetValue = if (selected) colors.onAccentDark else gold,
        animationSpec = tabSpec,
        label = "filter_chip_pin"
    )
    ReedSurface(
        onClick = onClick,
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(
            width = 1.dp,
            color = borderColor
        ),
        pressScale = 0.95f,
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (showGoldPinIcon) {
                ReedIcon(
                    imageVector = ReedIcons.PushPinFilled,
                    contentDescription = null,
                    tint = pinTint,
                    modifier = Modifier.size(13.dp)
                )
            }
            ReedText(
                text = label,
                style = ReedTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DeleteArticleConfirmationDialog(
    articleTitle: String,
    onDismiss: () -> Unit,
    onConfirmDelete: (deleteLinkedWords: Boolean) -> Unit,
    showDeleteWordsOption: Boolean = true
) {
    var deleteLinkedWords by remember(articleTitle) { mutableStateOf(false) }
    val colors = ReedTheme.colors
    val dangerColor = editorialDangerColor()
    val onDangerColor = editorialOnDangerColor()
    val reducedMotion = LocalReducedMotion.current
    val backdropAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val cardProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            backdropAlpha.snapTo(1f)
            cardProgress.snapTo(1f)
        } else {
            launch {
                backdropAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(ReedMotionDuration.DIALOG_BACKDROP, easing = EditorialEaseOut)
                )
            }
            launch {
                cardProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(ReedMotionDuration.DIALOG_CARD, easing = EditorialEaseOut)
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = backdropAlpha.value }
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 24.dp)
                .testTag("delete_article_dialog_backdrop")
        ) {
            ReedSurface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .graphicsLayer {
                        val p = cardProgress.value
                        val scale = 0.94f + 0.06f * p
                        alpha = p
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("delete_article_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.delete_article_dialog_title),
                        style = ReedTheme.typography.labelSmall.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = dangerColor
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ReedText(
                        text = stringResource(R.string.delete_article_dialog_message, articleTitle),
                        style = ReedTheme.typography.bodyMedium.copy(
                            lineHeight = 22.sp
                        ),
                        color = colors.textPrimary,
                        modifier = Modifier.testTag("delete_article_dialog_message")
                    )

                    if (showDeleteWordsOption) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.background)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                .toggleable(
                                    value = deleteLinkedWords,
                                    role = Role.Checkbox,
                                    onValueChange = { deleteLinkedWords = it }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("delete_article_delete_words_checkbox")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        if (deleteLinkedWords) colors.accentDark else Color.Transparent
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (deleteLinkedWords) colors.accentDark else colors.borderStrong,
                                        shape = RoundedCornerShape(5.dp)
                                    )
                            ) {
                                if (deleteLinkedWords) {
                                    ReedIcon(
                                        imageVector = ReedIcons.Check,
                                        contentDescription = null,
                                        tint = colors.onAccentDark,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            ReedText(
                                text = stringResource(R.string.delete_article_also_delete_words),
                                style = ReedTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 18.sp
                                ),
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReedSurface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = colors.background,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .reedMinTouchTarget()
                                .testTag("delete_article_cancel_btn")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            ) {
                                ReedText(
                                    text = stringResource(R.string.common_cancel),
                                    style = ReedTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textPrimary
                                )
                            }
                        }

                        ReedButton(
                            onClick = { onConfirmDelete(deleteLinkedWords) },
                            shape = CircleShape,
                            containerColor = dangerColor,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("delete_article_confirm_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.delete_article_confirm),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = onDangerColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
