package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun Modifier.reedMinTouchTarget(): Modifier = defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)

@Composable
fun ReedSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    color: Color = ReedTheme.colors.surface,
    border: BorderStroke? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color = color, shape = shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier),
        content = content
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReedSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = ReedTheme.colors.surface,
    border: BorderStroke? = null,
    pressScale: Float = 0.985f,
    pressedAlpha: Float = 1f,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable BoxScope.() -> Unit
) {
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = androidx.compose.foundation.LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.foundation.LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
        )
    }
    Box(
        modifier = modifier
            .reedPressScale(
                interactionSource = interactionSource,
                enabled = enabled && (pressScale < 1f || pressedAlpha < 1f),
                pressedScale = pressScale,
                pressedAlpha = pressedAlpha
            )
            .clip(shape)
            .background(color = color, shape = shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(clickModifier),
        content = content
    )
}

@Composable
fun ReedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null
) {
    val resolvedStyle = if (textAlign != null) {
        style.copy(color = color, textAlign = textAlign)
    } else {
        style.copy(color = color)
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = resolvedStyle,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout
    )
}

@Composable
fun ReedText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null
) {
    val resolvedStyle = if (textAlign != null) {
        style.copy(color = color, textAlign = textAlign)
    } else {
        style.copy(color = color)
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = resolvedStyle,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout
    )
}

@Composable
fun ReedIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        colorFilter = if (tint != Color.Unspecified) ColorFilter.tint(tint) else null,
        modifier = modifier
    )
}

@Composable
fun ReedIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .reedPressScale(
                interactionSource = interactionSource,
                enabled = enabled,
                pressedScale = 0.90f,
                pressedAlpha = 0.72f
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun ReedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    containerColor: Color = ReedTheme.colors.accentDark,
    disabledContainerColor: Color = containerColor.copy(alpha = 0.6f),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val bgColor = if (enabled) containerColor else disabledContainerColor
    ReedSurface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = bgColor,
        border = border,
        pressScale = 0.96f,
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun ReedTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .reedPressScale(
                interactionSource = interactionSource,
                enabled = enabled,
                pressedScale = 0.96f
            )
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun ReedDivider(
    color: Color = ReedTheme.colors.borderStrong,
    thickness: Dp = 1.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color)
    )
}

@Composable
fun ReedSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrackColor: Color = ReedTheme.colors.accentDark,
    checkedThumbColor: Color = ReedTheme.colors.onAccentDark,
    checkedBorderColor: Color = ReedTheme.colors.accentDark,
    uncheckedTrackColor: Color = ReedTheme.colors.background,
    uncheckedThumbColor: Color = ReedTheme.colors.textSecondary,
    uncheckedBorderColor: Color = ReedTheme.colors.textSecondary
) {
    val reducedMotion = LocalReducedMotion.current
    val alphaFactor = if (enabled) 1f else 0.4f
    val colorSpec = if (reducedMotion) {
        snap()
    } else {
        tween<Color>(durationMillis = ReedMotionDuration.TAB, easing = EditorialEaseOut)
    }
    val trackColor by animateColorAsState(
        targetValue = (if (checked) checkedTrackColor else uncheckedTrackColor).copy(alpha = alphaFactor),
        animationSpec = colorSpec,
        label = "switch_track_color"
    )
    val thumbColor by animateColorAsState(
        targetValue = (if (checked) checkedThumbColor else uncheckedThumbColor).copy(alpha = alphaFactor),
        animationSpec = colorSpec,
        label = "switch_thumb_color"
    )
    val borderColor by animateColorAsState(
        targetValue = (if (checked) checkedBorderColor else uncheckedBorderColor).copy(alpha = alphaFactor),
        animationSpec = colorSpec,
        label = "switch_border_color"
    )
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else SwitchSpring,
        label = "switch_thumb_progress"
    )
    val density = LocalDensity.current
    val startCenterX = with(density) { 4.dp.toPx() }
    val endCenterX = with(density) { 24.dp.toPx() }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                onValueChange = onCheckedChange,
                role = Role.Switch
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 32.dp)
                .clip(CircleShape)
                .background(trackColor, CircleShape)
                .border(1.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        val p = progress
                        translationX = startCenterX + (endCenterX - startCenterX) * p
                        val scale = 0.6667f + 0.3333f * p
                        scaleX = scale
                        scaleY = scale
                    }
                    .background(thumbColor, CircleShape)
            )
        }
    }
}

@Composable
fun ReedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    shape: Shape = CircleShape,
    containerColor: Color = ReedTheme.colors.surface,
    focusedBorderColor: Color = ReedTheme.colors.accentDark,
    unfocusedBorderColor: Color = ReedTheme.colors.borderStrong,
    textColor: Color = ReedTheme.colors.textPrimary,
    cursorColor: Color = ReedTheme.colors.accentDark,
    textStyle: TextStyle = ReedTheme.typography.bodyLarge,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    placeholder: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = textStyle.copy(color = textColor),
        cursorBrush = SolidColor(cursorColor),
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        decorationBox = { innerTextField ->
            val verticalPadding = 10.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(shape)
                    .background(containerColor, shape)
                    .border(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        color = if (isFocused || value.isNotEmpty()) focusedBorderColor else unfocusedBorderColor,
                        shape = shape
                    )
                    .padding(
                        start = 16.dp,
                        end = if (trailingIcon != null) 4.dp else 16.dp
                    ),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = verticalPadding)
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        placeholder()
                    }
                    innerTextField()
                }
                if (trailingIcon != null) {
                    trailingIcon()
                }
            }
        }
    )
}

@Composable
fun ReedCircularProgressIndicator(
    color: Color = ReedTheme.colors.accentDark,
    strokeWidth: Dp = 2.dp,
    modifier: Modifier = Modifier.size(36.dp)
) {
    val startAngle = if (LocalReducedMotion.current) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "circular_loader")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing)
            ),
            label = "circular_angle"
        )
        animated
    }

    val density = LocalDensity.current
    val strokeStyle = remember(density, strokeWidth) {
        Stroke(width = with(density) { strokeWidth.toPx() }, cap = StrokeCap.Round)
    }
    val trackColor = remember(color) { color.copy(alpha = 0.2f) }

    Canvas(modifier = modifier) {
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = strokeStyle
        )
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = 250f,
            useCenter = false,
            style = strokeStyle
        )
    }
}

@Composable
fun ReedLinearProgressIndicator(
    color: Color = ReedTheme.colors.accentDark,
    trackColor: Color = ReedTheme.colors.progressTrack,
    progress: (() -> Float)? = null,
    modifier: Modifier = Modifier
) {
    val indeterminateOffset = if (progress == null && !LocalReducedMotion.current) {
        val transition = rememberInfiniteTransition(label = "linear_loader")
        val animated by transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "linear_offset"
        )
        animated
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        val strokePx = size.height
        val y = size.height / 2f
        val capInset = (strokePx / 2f).coerceAtMost(size.width / 2f)
        val usableWidth = (size.width - capInset * 2f).coerceAtLeast(0f)
        drawLine(
            color = trackColor,
            start = Offset(capInset, y),
            end = Offset(size.width - capInset, y),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        if (progress != null) {
            val fraction = progress().coerceIn(0f, 1f)
            if (fraction > 0f) {
                val endX = capInset + usableWidth * fraction
                drawLine(
                    color = color,
                    start = Offset(capInset, y),
                    end = Offset(endX, y),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
        } else {
            val startX = capInset + (indeterminateOffset.coerceIn(0f, 1f) * usableWidth)
            val endX = capInset + ((indeterminateOffset + 0.35f).coerceIn(0f, 1f) * usableWidth)
            if (endX > startX) {
                drawLine(
                    color = color,
                    start = Offset(startX, y),
                    end = Offset(endX, y),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
