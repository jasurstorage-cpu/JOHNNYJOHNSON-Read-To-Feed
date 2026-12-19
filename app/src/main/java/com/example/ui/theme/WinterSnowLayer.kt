package com.example.ui.theme

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

private const val SNOW_PARTICLE_COUNT = 14
private const val SNOW_CYCLE_DURATION_MS = 60_000f
private const val SNOW_FRAME_INTERVAL_NANOS = 33_333_333L
private const val SNOW_LOW_RAM_FRAME_INTERVAL_NANOS = 50_000_000L
private const val SIN_LUT_SIZE = 64
private const val TWO_PI = (2.0 * PI).toFloat()

@Immutable
private class SnowFieldData(
    val xFractions: FloatArray,
    val yStarts: FloatArray,
    val radiusDps: FloatArray,
    val cyclesY: IntArray,
    val swayCycles: IntArray,
    val swayAmpDps: FloatArray,
    val phaseFractions: FloatArray,
    val alphaFactors: FloatArray
)

private fun createSnowFieldData(): SnowFieldData {
    val xFractions = FloatArray(SNOW_PARTICLE_COUNT)
    val yStarts = FloatArray(SNOW_PARTICLE_COUNT)
    val radiusDps = FloatArray(SNOW_PARTICLE_COUNT)
    val cyclesY = IntArray(SNOW_PARTICLE_COUNT)
    val swayCycles = IntArray(SNOW_PARTICLE_COUNT)
    val swayAmpDps = FloatArray(SNOW_PARTICLE_COUNT)
    val phaseFractions = FloatArray(SNOW_PARTICLE_COUNT)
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
        phaseFractions[i] = h1
        alphaFactors[i] = h3.coerceIn(0f, 1f)
    }

    return SnowFieldData(
        xFractions = xFractions,
        yStarts = yStarts,
        radiusDps = radiusDps,
        cyclesY = cyclesY,
        swayCycles = swayCycles,
        swayAmpDps = swayAmpDps,
        phaseFractions = phaseFractions,
        alphaFactors = alphaFactors
    )
}

/**
 * Low-end-optimized winter snowfall overlay for Read To Feed.
 * - Completely disabled (0% CPU/GPU, no frame loop, no Canvas) when theme != WARM_CHARCOAL,
 *   snow is turned off, or Reduced Motion is active.
 * - Caps frame updates at ~30 FPS via `withFrameNanos` inside `LaunchedEffect(isResumed)` and
 *   reads progress strictly inside `DrawScope` for zero recompositions per frame.
 * - Isolates its render layer with `Modifier.graphicsLayer {}` and precomputes a 64-entry sine LUT.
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

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val progressState = remember { mutableFloatStateOf(0f) }
    val progressProvider = remember(progressState) { { progressState.floatValue } }

    val frameIntervalNanos = if (LocalIsLowRamDevice.current) {
        SNOW_LOW_RAM_FRAME_INTERVAL_NANOS
    } else {
        SNOW_FRAME_INTERVAL_NANOS
    }

    LaunchedEffect(isResumed, frameIntervalNanos) {
        if (!isResumed) return@LaunchedEffect
        var lastFrameNanos = withInfiniteAnimationFrameNanos { it }
        while (isActive) {
            val frameNanos = withInfiniteAnimationFrameNanos { it }
            val deltaNanos = frameNanos - lastFrameNanos
            if (deltaNanos >= frameIntervalNanos) {
                val deltaProgress = (deltaNanos / 1_000_000f) / SNOW_CYCLE_DURATION_MS
                progressState.floatValue = (progressState.floatValue + (deltaProgress % 1f)) % 1f
                lastFrameNanos = frameNanos
            }
        }
    }

    val snowPalette = ReedTheme.colors
    val fieldData = remember { createSnowFieldData() }
    val sinLut = remember {
        FloatArray(SIN_LUT_SIZE) { i ->
            sin((i.toFloat() / SIN_LUT_SIZE) * TWO_PI)
        }
    }

    val coreColors = remember(snowPalette.snowParticleColor, snowPalette.snowAlphaMin, snowPalette.snowAlphaMax) {
        Array(SNOW_PARTICLE_COUNT) { i ->
            snowPalette.snowParticleColor.copy(
                alpha = computeSnowParticleAlpha(
                    minAlpha = snowPalette.snowAlphaMin,
                    maxAlpha = snowPalette.snowAlphaMax,
                    factor = fieldData.alphaFactors[i]
                )
            )
        }
    }

    WinterSnowCanvas(
        fieldData = fieldData,
        coreColors = coreColors,
        sinLut = sinLut,
        progressProvider = progressProvider,
        modifier = modifier.testTag("winter_snow_canvas")
    )
}

internal fun computeSnowParticleAlpha(
    minAlpha: Float,
    maxAlpha: Float,
    factor: Float
): Float {
    val minA = minAlpha.coerceAtLeast(0f)
    val spanA = (maxAlpha - minA).coerceAtLeast(0f)
    val rawAlpha = minA + factor.coerceIn(0f, 1f) * spanA
    return (rawAlpha * 0.32f).coerceIn(0f, 0.25f)
}

@Composable
private fun WinterSnowCanvas(
    fieldData: SnowFieldData,
    coreColors: Array<Color>,
    sinLut: FloatArray,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {}
    ) {
        val p = progressProvider()
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val d = density
        val verticalMargin = 6f * d
        val spanY = height + verticalMargin * 2f

        for (i in 0 until SNOW_PARTICLE_COUNT) {
            val yNorm = (fieldData.yStarts[i] + p * fieldData.cyclesY[i]) % 1f
            val cy = -verticalMargin + yNorm * spanY
            val angleNorm = (fieldData.phaseFractions[i] + p * fieldData.swayCycles[i]) % 1f
            val lutIdx = ((angleNorm * SIN_LUT_SIZE).toInt()) and (SIN_LUT_SIZE - 1)
            val cx = fieldData.xFractions[i] * width + sinLut[lutIdx] * (fieldData.swayAmpDps[i] * d)
            val coreRadius = fieldData.radiusDps[i] * d

            drawCircle(
                color = coreColors[i],
                radius = coreRadius,
                center = Offset(cx, cy)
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
