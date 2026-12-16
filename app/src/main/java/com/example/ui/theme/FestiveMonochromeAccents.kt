package com.example.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Static monochrome 4-point sparkle star cluster (Crisp Cream festive accent).
 * - Renders nothing when festive accents are disabled.
 * - Caches Path objects across frames; rebuilds only on layout size changes.
 */
@Composable
fun FestiveSparkleCluster(
    modifier: Modifier = Modifier,
    color: Color = ReedTheme.colors.textPrimary,
    tag: String = "festive_sparkle_cluster"
) {
    if (!ReedTheme.colors.isFestiveDecorEnabled) return

    val mainStarPath = remember { Path() }
    var cachedSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val strokePx = remember(density) { with(density) { 1.25.dp.toPx() } }
    val strokeStyle = remember(strokePx) {
        Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { newSize ->
                if (newSize != cachedSize && newSize.width > 0 && newSize.height > 0) {
                    cachedSize = newSize
                    buildFourPointStarPath(
                        path = mainStarPath,
                        cx = newSize.width * 0.44f,
                        cy = newSize.height * 0.58f,
                        outerRadius = minOf(newSize.width, newSize.height) * 0.34f,
                        innerRadius = minOf(newSize.width, newSize.height) * 0.11f
                    )
                }
            }
            .testTag(tag)
    ) {
        if (cachedSize.width <= 0 || cachedSize.height <= 0) return@Canvas
        val w = size.width
        val h = size.height

        drawPath(
            path = mainStarPath,
            color = color,
            style = strokeStyle
        )

        // Tiny companion 4-point cross accent at upper-right
        val miniCx = w * 0.80f
        val miniCy = h * 0.24f
        val arm = minOf(w, h) * 0.13f
        drawLine(
            color = color,
            start = Offset(miniCx - arm, miniCy),
            end = Offset(miniCx + arm, miniCy),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(miniCx, miniCy - arm),
            end = Offset(miniCx, miniCy + arm),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Single tiny monochrome 4-point sparkle star for subtle icon accents.
 */
@Composable
fun FestiveTinyStar(
    modifier: Modifier = Modifier,
    color: Color = ReedTheme.colors.textPrimary,
    tag: String? = null
) {
    if (!ReedTheme.colors.isFestiveDecorEnabled) return

    val starPath = remember { Path() }
    var cachedSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val strokeStyle = remember(density) {
        Stroke(
            width = with(density) { 1.15.dp.toPx() },
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { newSize ->
                if (newSize != cachedSize && newSize.width > 0 && newSize.height > 0) {
                    cachedSize = newSize
                    val r = minOf(newSize.width, newSize.height) * 0.42f
                    buildFourPointStarPath(
                        path = starPath,
                        cx = newSize.width * 0.5f,
                        cy = newSize.height * 0.5f,
                        outerRadius = r,
                        innerRadius = r * 0.30f
                    )
                }
            }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
    ) {
        if (cachedSize.width <= 0 || cachedSize.height <= 0) return@Canvas
        drawPath(
            path = starPath,
            color = color,
            style = strokeStyle
        )
    }
}

/**
 * Minimalist monochrome pine sprig + tiny star accent matching the editorial Crisp Cream look.
 */
@Composable
fun FestivePineSprig(
    modifier: Modifier = Modifier,
    mirrored: Boolean = false,
    color: Color = ReedTheme.colors.textPrimary,
    tag: String? = null
) {
    if (!ReedTheme.colors.isFestiveDecorEnabled) return

    val sprigPath = remember { Path() }
    var cachedSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val strokePx = remember(density) { with(density) { 1.15.dp.toPx() } }
    val strokeStyle = remember(strokePx) {
        Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { newSize ->
                if (newSize != cachedSize && newSize.width > 0 && newSize.height > 0) {
                    cachedSize = newSize
                    buildPineSprigPath(
                        path = sprigPath,
                        width = newSize.width.toFloat(),
                        height = newSize.height.toFloat(),
                        mirrored = mirrored
                    )
                }
            }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
    ) {
        if (cachedSize.width <= 0 || cachedSize.height <= 0) return@Canvas
        drawPath(
            path = sprigPath,
            color = color,
            style = strokeStyle
        )

        // Small 4-point cross star beside sprig tip
        val starX = if (mirrored) size.width * 0.16f else size.width * 0.84f
        val starY = if (mirrored) size.height * 0.22f else size.height * 0.78f
        val arm = minOf(size.width, size.height) * 0.13f
        drawLine(
            color = color,
            start = Offset(starX - arm, starY),
            end = Offset(starX + arm, starY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(starX, starY - arm),
            end = Offset(starX, starY + arm),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
    }
}

private fun buildFourPointStarPath(
    path: Path,
    cx: Float,
    cy: Float,
    outerRadius: Float,
    innerRadius: Float
) {
    val safeInner = innerRadius.coerceIn(0f, outerRadius * 0.95f)
    val d = safeInner * 0.70710677f
    path.reset()
    path.moveTo(cx, cy - outerRadius)
    path.quadraticTo(cx + d, cy - d, cx + outerRadius, cy)
    path.quadraticTo(cx + d, cy + d, cx, cy + outerRadius)
    path.quadraticTo(cx - d, cy + d, cx - outerRadius, cy)
    path.quadraticTo(cx - d, cy - d, cx, cy - outerRadius)
    path.close()
}

private fun buildPineSprigPath(
    path: Path,
    width: Float,
    height: Float,
    mirrored: Boolean
) {
    path.reset()
    fun px(xFrac: Float): Float = if (mirrored) width * (1f - xFrac) else width * xFrac
    fun py(yFrac: Float): Float = if (mirrored) height * (1f - yFrac) else height * yFrac

    // Diagonal stem
    path.moveTo(px(0.14f), py(0.18f))
    path.lineTo(px(0.74f), py(0.66f))

    // Left/upper needles
    path.moveTo(px(0.28f), py(0.29f))
    path.lineTo(px(0.36f), py(0.08f))
    path.moveTo(px(0.45f), py(0.43f))
    path.lineTo(px(0.56f), py(0.20f))
    path.moveTo(px(0.61f), py(0.56f))
    path.lineTo(px(0.75f), py(0.36f))

    // Right/lower needles
    path.moveTo(px(0.28f), py(0.29f))
    path.lineTo(px(0.10f), py(0.42f))
    path.moveTo(px(0.45f), py(0.43f))
    path.lineTo(px(0.26f), py(0.58f))
    path.moveTo(px(0.61f), py(0.56f))
    path.lineTo(px(0.44f), py(0.73f))
}
