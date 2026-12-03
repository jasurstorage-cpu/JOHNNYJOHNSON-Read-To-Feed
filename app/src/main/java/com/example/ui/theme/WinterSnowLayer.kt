package com.example.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.sin

private const val SNOW_PARTICLE_COUNT = 22
private const val SNOW_CYCLE_DURATION_MS = 60_000
private const val TWO_PI = (2.0 * PI).toFloat()

@Immutable
private class SnowFieldData(
    val xFractions: FloatArray,
    val yStarts: FloatArray,
    val radiusDps: FloatArray,
    val cyclesY: IntArray,
    val swayCycles: IntArray,
    val swayAmpDps: FloatArray,
    val phases: FloatArray,
    val alphaWeights: FloatArray
)

private fun createSnowFieldData(): SnowFieldData {
    val xFractions = FloatArray(SNOW_PARTICLE_COUNT)
    val yStarts = FloatArray(SNOW_PARTICLE_COUNT)
    val radiusDps = FloatArray(SNOW_PARTICLE_COUNT)
    val cyclesY = IntArray(SNOW_PARTICLE_COUNT)
    val swayCycles = IntArray(SNOW_PARTICLE_COUNT)
    val swayAmpDps = FloatArray(SNOW_PARTICLE_COUNT)
    val phases = FloatArray(SNOW_PARTICLE_COUNT)
    val alphaWeights = FloatArray(SNOW_PARTICLE_COUNT)

    for (i in 0 until SNOW_PARTICLE_COUNT) {
        val h1 = ((i * 0.6180339887f) % 1f)
        val h2 = (((i + 7) * 0.3819660113f) % 1f)
        val h3 = (((i + 13) * 0.7548776662f) % 1f)

        xFractions[i] = 0.04f + h1 * 0.92f
        yStarts[i] = (i + h2 * 0.6f) / SNOW_PARTICLE_COUNT.toFloat()
        radiusDps[i] = 1.8f + h3 * 1.4f
        cyclesY[i] = if (i % 3 == 0) 3 else 2
        swayCycles[i] = 3 + (i % 3)
        swayAmpDps[i] = 8f + h2 * 10f
        phases[i] = h1 * TWO_PI
        alphaWeights[i] = 0.62f + h3 * 0.38f
    }

    return SnowFieldData(
        xFractions = xFractions,
        yStarts = yStarts,
        radiusDps = radiusDps,
        cyclesY = cyclesY,
        swayCycles = swayCycles,
        swayAmpDps = swayAmpDps,
        phases = phases,
        alphaWeights = alphaWeights
    )
}

/**
 * Lightweight, non-interactive winter snowfall layer for Read To Feed.
 * - Uses a single Canvas with pre-allocated primitive arrays and pre-computed Colors.
 * - Reads animation progress strictly inside DrawScope (no recompositions per frame).
 * - Exposes zero pointerInput/clickable/semantics so touches pass through uninterrupted.
 */
@Composable
fun WinterSnowLayer(
    modifier: Modifier = Modifier
) {
    val palette = ReedTheme.colors
    val isLightPalette = palette.background.red > 0.5f

    val coreBaseColor = if (isLightPalette) {
        Color(0xFFFFFEFC)
    } else {
        palette.textPrimary
    }
    val rimBaseColor = palette.textSecondary

    val fieldData = remember { createSnowFieldData() }
    val coreColors = remember(coreBaseColor, isLightPalette) {
        val baseAlpha = if (isLightPalette) 0.72f else 0.24f
        Array(SNOW_PARTICLE_COUNT) { i ->
            coreBaseColor.copy(alpha = baseAlpha * fieldData.alphaWeights[i])
        }
    }
    val rimColors = remember(rimBaseColor, isLightPalette) {
        val baseAlpha = if (isLightPalette) 0.15f else 0.08f
        Array(SNOW_PARTICLE_COUNT) { i ->
            rimBaseColor.copy(alpha = baseAlpha * fieldData.alphaWeights[i])
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "winter_snow_transition")
    val cycleProgress = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = SNOW_CYCLE_DURATION_MS,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "winter_snow_cycle"
    )

    WinterSnowCanvas(
        fieldData = fieldData,
        coreColors = coreColors,
        rimColors = rimColors,
        progressProvider = { cycleProgress.value },
        modifier = modifier
    )
}

@Composable
private fun WinterSnowCanvas(
    fieldData: SnowFieldData,
    coreColors: Array<Color>,
    rimColors: Array<Color>,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val p = progressProvider()
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val d = density
        val verticalMargin = 6f * d
        val spanY = height + verticalMargin * 2f
        val rimExpand = 0.85f * d

        for (i in 0 until SNOW_PARTICLE_COUNT) {
            val yNorm = (fieldData.yStarts[i] + p * fieldData.cyclesY[i]) % 1f
            val cy = -verticalMargin + yNorm * spanY
            val swayAngle = fieldData.phases[i] + p * fieldData.swayCycles[i] * TWO_PI
            val cx = fieldData.xFractions[i] * width + sin(swayAngle) * (fieldData.swayAmpDps[i] * d)
            val coreRadius = fieldData.radiusDps[i] * d
            val rimRadius = coreRadius + rimExpand
            val center = Offset(cx, cy)

            drawCircle(
                color = rimColors[i],
                radius = rimRadius,
                center = center
            )
            drawCircle(
                color = coreColors[i],
                radius = coreRadius,
                center = center
            )
        }
    }
}
