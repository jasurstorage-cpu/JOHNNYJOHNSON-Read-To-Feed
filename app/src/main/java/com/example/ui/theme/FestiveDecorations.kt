package com.example.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R

val FestiveGoldWarmCharcoal = Color(0xFFC89D54)
val FestiveGoldCrispCream = Color(0xFF9C7434)
val FestiveGoldCrispCreamText = Color(0xFF7A5922)
private val CONSTELLATION_NODE_X = floatArrayOf(0.09f, 0.23f, 0.38f, 0.62f, 0.78f, 0.91f)
private val CONSTELLATION_NODE_Y = floatArrayOf(0.24f, 0.14f, 0.29f, 0.13f, 0.26f, 0.15f)

@Composable
@ReadOnlyComposable
fun festiveGoldColor(): Color {
    return if (ReedTheme.colors.isDark) FestiveGoldWarmCharcoal else FestiveGoldCrispCream
}

@Composable
@ReadOnlyComposable
fun festiveGoldTextColor(): Color {
    return if (ReedTheme.colors.isDark) FestiveGoldWarmCharcoal else FestiveGoldCrispCreamText
}

@Composable
@ReadOnlyComposable
fun isNewYearDecorEnabled(): Boolean {
    return ReedTheme.colors.isFestiveDecorEnabled
}

/**
 * Lightweight pre-rendered transparent WebP garland placed at the very top edge above top bars.
 */
@Composable
fun FestiveTopGarland(
    subtle: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!isNewYearDecorEnabled()) return

    Image(
        painter = painterResource(R.drawable.festive_garland_top),
        contentDescription = null,
        alignment = Alignment.TopCenter,
        contentScale = ContentScale.FillWidth,
        alpha = if (subtle) 0.55f else 0.90f,
        modifier = modifier
            .fillMaxWidth()
            .height(if (subtle) 22.dp else 32.dp)
            .testTag(if (subtle) "festive_top_garland_subtle" else "festive_top_garland")
    )
}

/**
 * Static winter stars and fine constellation lines rendered at 0.10f alpha behind header areas.
 */
@Composable
fun FestiveConstellationBackdrop(
    modifier: Modifier = Modifier
) {
    if (!isNewYearDecorEnabled()) return

    val gold = festiveGoldColor()
    val lineColor = remember(gold) { gold.copy(alpha = 0.10f) }
    val starColor = remember(gold) { gold.copy(alpha = 0.10f) }

    val linePath = remember { Path() }
    val starPaths = remember { List(4) { Path() } }
    var cachedSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val lineStroke = remember(density) {
        val dash = with(density) { 3.dp.toPx() }
        Stroke(
            width = with(density) { 0.9.dp.toPx() },
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 1.4f), 0f)
        )
    }
    val nodeRadiusPx = remember(density) { with(density) { 1.6.dp.toPx() } }

    Canvas(
        modifier = modifier
            .onSizeChanged { newSize ->
                if (newSize != cachedSize && newSize.width > 0 && newSize.height > 0) {
                    cachedSize = newSize
                    buildConstellationPaths(
                        width = newSize.width.toFloat(),
                        height = newSize.height.toFloat(),
                        linePath = linePath,
                        starPaths = starPaths
                    )
                }
            }
            .testTag("festive_constellation_backdrop")
    ) {
        if (cachedSize.width <= 0 || cachedSize.height <= 0) return@Canvas
        val w = size.width
        val h = size.height

        drawPath(
            path = linePath,
            color = lineColor,
            style = lineStroke
        )

        for (i in CONSTELLATION_NODE_X.indices) {
            drawCircle(
                color = starColor,
                radius = nodeRadiusPx,
                center = Offset(w * CONSTELLATION_NODE_X[i], h * CONSTELLATION_NODE_Y[i])
            )
        }

        for (i in starPaths.indices) {
            drawPath(path = starPaths[i], color = starColor, style = Fill)
        }
    }
}

/**
 * Lightweight pre-rendered transparent WebP pine sprig corner accent.
 */
@Composable
fun FestivePineSprigCorner(
    subtle: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!isNewYearDecorEnabled()) return

    Image(
        painter = painterResource(R.drawable.festive_corner_pine),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        alpha = if (subtle) 0.40f else 0.85f,
        modifier = modifier
            .size(width = 84.dp, height = 64.dp)
            .testTag("festive_pine_sprig_corner")
    )
}

/**
 * Crisp 4-point New Year star icon (default 10.dp).
 */
@Composable
fun FestiveFourPointStar(
    color: Color = festiveGoldColor(),
    size: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val starPath = remember { Path() }
    var cachedSize by remember { mutableStateOf(IntSize.Zero) }

    Canvas(
        modifier = modifier
            .size(size)
            .onSizeChanged { newSize ->
                if (newSize != cachedSize && newSize.width > 0 && newSize.height > 0) {
                    cachedSize = newSize
                    val r = minOf(newSize.width, newSize.height) * 0.46f
                    buildFourPointStarGeometry(
                        path = starPath,
                        cx = newSize.width * 0.5f,
                        cy = newSize.height * 0.5f,
                        outerRadius = r,
                        innerRadius = r * 0.28f
                    )
                }
            }
    ) {
        if (cachedSize.width <= 0 || cachedSize.height <= 0) return@Canvas
        drawPath(path = starPath, color = color, style = Fill)
    }
}

private fun buildConstellationPaths(
    width: Float,
    height: Float,
    linePath: Path,
    starPaths: List<Path>
) {
    linePath.reset()
    linePath.moveTo(width * 0.09f, height * 0.24f)
    linePath.lineTo(width * 0.23f, height * 0.14f)
    linePath.lineTo(width * 0.38f, height * 0.29f)

    linePath.moveTo(width * 0.62f, height * 0.13f)
    linePath.lineTo(width * 0.78f, height * 0.26f)
    linePath.lineTo(width * 0.91f, height * 0.15f)

    val r = (minOf(width, height) * 0.022f).coerceIn(2.6f, 5.2f)
    val stars = listOf(
        Triple(0.16f, 0.44f, r * 0.9f),
        Triple(0.47f, 0.18f, r * 0.75f),
        Triple(0.71f, 0.39f, r),
        Triple(0.86f, 0.32f, r * 0.8f)
    )
    stars.forEachIndexed { idx, (xf, yf, sr) ->
        buildFourPointStarGeometry(
            path = starPaths[idx],
            cx = width * xf,
            cy = height * yf,
            outerRadius = sr,
            innerRadius = sr * 0.28f
        )
    }
}

internal fun buildFourPointStarGeometry(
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
