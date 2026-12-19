package com.example.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Shared editorial motion tokens designed for silky-smooth 60 FPS GPU-composited
 * transitions on 2–3 GB RAM devices (strictly `graphicsLayer`: alpha, translation, scale, rotation).
 */
val EditorialEaseOut: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
val EditorialEaseIn: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

val SilkyNavEase: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
val SilkyExitEase: Easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

const val NavEnterDuration: Int = 380
const val NavPopDuration: Int = 340
const val ModalEnterDuration: Int = 360
const val ModalExitDuration: Int = 300

val EditorialSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 420f)
val TactilePressSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)
val SwitchSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 480f)

object ReedMotionDuration {
    const val FAST: Int = 150
    const val STANDARD: Int = 220
    const val EXIT: Int = 170
    const val NAV_ENTER: Int = NavEnterDuration
    const val NAV_ENTER_FADE: Int = 260
    const val NAV_EXIT_FADE: Int = NavEnterDuration
    const val NAV_POP: Int = NavPopDuration
    const val NAV_POP_ENTER_FADE: Int = NavPopDuration
    const val NAV_POP_EXIT_FADE: Int = 260
    const val MODAL_ENTER: Int = ModalEnterDuration
    const val MODAL_ENTER_FADE: Int = 240
    const val MODAL_EXIT: Int = ModalExitDuration
    const val MODAL_EXIT_FADE: Int = 220
    const val SHEET_ENTER: Int = 230
    const val SHEET_EXIT: Int = 180
    const val TAB: Int = 180
    const val DIALOG_BACKDROP: Int = 200
    const val DIALOG_CARD: Int = 190
    const val FAB_STAGGER: Int = 35
    const val REDUCED_FADE: Int = 110
}

/**
 * Applies a tactile GPU-only press scale (and optional alpha dip) via `graphicsLayer`
 * using [TactilePressSpring], without affecting hitboxes, layout passes, or scroll performance.
 * Respects [LocalReducedMotion].
 */
fun Modifier.reedPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    pressedAlpha: Float = 1f
): Modifier = composed {
    if (!enabled || LocalReducedMotion.current) {
        return@composed this
    }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = TactilePressSpring,
        label = "reed_press_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isPressed) pressedAlpha else 1f,
        animationSpec = TactilePressSpring,
        label = "reed_press_alpha"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        if (pressedAlpha < 1f) {
            this.alpha = alpha
        }
    }
}

/**
 * Crisp micro-pop (`1f -> 1.18f -> 1f`) when a toggle state (like Pin) changes after mount.
 * Skips initial composition so LazyColumn scrolling never triggers pops, and respects [LocalReducedMotion].
 */
fun Modifier.reedTogglePop(
    active: Boolean,
    peakScale: Float = 1.18f
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    var previous by remember { mutableStateOf(active) }
    val scaleAnim = remember { Animatable(1f) }

    LaunchedEffect(active, reducedMotion) {
        if (active != previous) {
            previous = active
            if (!reducedMotion) {
                scaleAnim.snapTo(1f)
                scaleAnim.animateTo(peakScale, TactilePressSpring)
                scaleAnim.animateTo(1f, TactilePressSpring)
            } else {
                scaleAnim.snapTo(1f)
            }
        }
    }

    if (reducedMotion) {
        this
    } else {
        this.graphicsLayer {
            val s = scaleAnim.value
            scaleX = s
            scaleY = s
        }
    }
}

