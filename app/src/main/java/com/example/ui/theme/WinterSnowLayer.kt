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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val alphaFactors: FloatArray
)

private fun createSnowFieldData(): SnowFieldData {
    val xFractions = FloatArray(SNOW_PARTICLE_COUNT)
    val yStarts = FloatArray(SNOW_PARTICLE_COUNT)
    val radiusDps = FloatArray(SNOW_PARTICLE_COUNT)
    val cyclesY = IntArray(SNOW_PARTICLE_COUNT)
    val swayCycles = IntArray(SNOW_PARTICLE_COUNT)
    val swayAmpDps = FloatArray(SNOW_PARTICLE_COUNT)
    val phases = FloatArray(SNOW_PARTICLE_COUNT)
    val alphaFactors = FloatArray(SNOW_PARTICLE_COUNT)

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
        alphaFactors[i] = h3.coerceIn(0f, 1f)
    }

    return SnowFieldData(
        xFractions = xFractions,
        yStarts = yStarts,
        radiusDps = radiusDps,
        cyclesY = cyclesY,
        swayCycles = swayCycles,
        swayAmpDps = swayAmpDps,
        phases = phases,
        alphaFactors = alphaFactors
    )
}

/**
 * Low-end-optimized winter snowfall overlay for Read To Feed.
 * - Completely disabled (0% CPU/GPU, no InfiniteTransition, no Canvas) when theme != WARM_CHARCOAL,
 *   snow is turned off, or Reduced Motion is active.
 * - Observes LifecycleOwner and disposes the InfiniteTransition on ON_PAUSE / ON_STOP.
 * - Pre-allocates primitive arrays and Color arrays; reads progress strictly inside DrawScope.
 */
@Composable
fun WinterSnowLayer(
    modifier: Modifier = Modifier
) {
    val activeTheme = LocalAppTheme.current
    val snowEnabled = LocalWinterSnowEnabled.current
    val reducedMotion = LocalReducedMotion.current
    if (activeTheme != AppTheme.WARM_CHARCOAL || !snowEnabled || reducedMotion) {
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    var pausedOffset by remember { mutableFloatStateOf(0f) }

    val rawProgress = if (isResumed) {
        val infiniteTransition = rememberInfiniteTransition(label = "winter_snow")
        val animatedProgress by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = SNOW_CYCLE_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "winter_snow_progress"
        )
        animatedProgress
    } else {
        0f
    }
    val latestRawProgress by rememberUpdatedState(rawProgress)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    if (isResumed) {
                        pausedOffset = (pausedOffset + latestRawProgress) % 1f
                        isResumed = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val snowPalette = ReedTheme.colors
    val fieldData = remember { createSnowFieldData() }

    val coreColors = remember(snowPalette.snowParticleColor, snowPalette.snowAlphaMin, snowPalette.snowAlphaMax) {
        val minA = snowPalette.snowAlphaMin
        val spanA = (snowPalette.snowAlphaMax - minA).coerceAtLeast(0f)
        Array(SNOW_PARTICLE_COUNT) { i ->
            snowPalette.snowParticleColor.copy(alpha = minA + fieldData.alphaFactors[i] * spanA)
        }
    }
    val rimColors = remember(snowPalette.snowRimColor, snowPalette.snowRimAlpha) {
        Array(SNOW_PARTICLE_COUNT) { i ->
            val factor = 0.65f + fieldData.alphaFactors[i] * 0.35f
            snowPalette.snowRimColor.copy(alpha = snowPalette.snowRimAlpha * factor)
        }
    }

    WinterSnowCanvas(
        fieldData = fieldData,
        coreColors = coreColors,
        rimColors = rimColors,
        progressProvider = {
            if (isResumed) {
                (pausedOffset + rawProgress) % 1f
            } else {
                pausedOffset
            }
        },
        modifier = modifier.testTag("winter_snow_canvas")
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

/**
 * Static minimalist bottom snowdrift silhouette rendered strictly for Warm Charcoal
 * behind cards and FAB along the bottom edge of the background.
 * - Early-returns (0% CPU/GPU) on Crisp Cream.
 * - Pre-caches curved Paths and rebuilds them only inside onSizeChanged when layout size changes.
 * - Zero blurs, shadows, shaders, or per-frame animations.
 */
@Composable
fun WarmCharcoalBottomSnowdrift(
    modifier: Modifier = Modifier
) {
    if (
        LocalAppTheme.current != AppTheme.WARM_CHARCOAL ||
        !LocalWinterSnowEnabled.current
    ) {
        return
    }

    val driftTint = ReedTheme.colors.textPrimary
    val backWaveColor = remember(driftTint) { driftTint.copy(alpha = 0.08f) }
    val frontWaveColor = remember(driftTint) { driftTint.copy(alpha = 0.13f) }
    val backWavePath = remember { Path() }
    val frontWavePath = remember { Path() }
    var cachedSize by remember { mutableStateOf(IntSize.Zero) }

    Canvas(
        modifier = modifier
            .onSizeChanged { newSize ->
                if (newSize != cachedSize && newSize.width > 0 && newSize.height > 0) {
                    cachedSize = newSize
                    buildSnowdriftPaths(
                        width = newSize.width.toFloat(),
                        height = newSize.height.toFloat(),
                        backPath = backWavePath,
                        frontPath = frontWavePath
                    )
                }
            }
            .testTag("warm_charcoal_snowdrift")
    ) {
        if (cachedSize.width <= 0 || cachedSize.height <= 0) return@Canvas
        drawPath(path = backWavePath, color = backWaveColor)
        drawPath(path = frontWavePath, color = frontWaveColor)
    }
}

private fun buildSnowdriftPaths(
    width: Float,
    height: Float,
    backPath: Path,
    frontPath: Path
) {
    // Back wave stays cleanly above front wave across [0, width] so curves never cross.
    backPath.reset()
    backPath.moveTo(0f, height * 0.42f)
    backPath.cubicTo(
        width * 0.24f, height * 0.20f,
        width * 0.48f, height * 0.44f,
        width * 0.72f, height * 0.28f
    )
    backPath.cubicTo(
        width * 0.85f, height * 0.19f,
        width * 0.94f, height * 0.26f,
        width, height * 0.34f
    )
    backPath.lineTo(width, height)
    backPath.lineTo(0f, height)
    backPath.close()

    frontPath.reset()
    frontPath.moveTo(0f, height * 0.62f)
    frontPath.cubicTo(
        width * 0.22f, height * 0.48f,
        width * 0.44f, height * 0.70f,
        width * 0.68f, height * 0.56f
    )
    frontPath.cubicTo(
        width * 0.82f, height * 0.48f,
        width * 0.93f, height * 0.54f,
        width, height * 0.60f
    )
    frontPath.lineTo(width, height)
    frontPath.lineTo(0f, height)
    frontPath.close()
}
