package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Shared editorial motion tokens designed for silky-smooth 60 FPS GPU-composited
 * transitions on 2–3 GB RAM devices (zero layout/measure churn, zero blur/shadow anims).
 */
val EditorialEaseOut: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
val EditorialEaseIn: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

object ReedMotionDuration {
    const val FAST: Int = 150
    const val STANDARD: Int = 220
    const val EXIT: Int = 170
    const val SHEET_ENTER: Int = 230
    const val SHEET_EXIT: Int = 170
    const val TAB: Int = 180
    const val DIALOG_BACKDROP: Int = 180
    const val DIALOG_CARD: Int = 200
    const val REDUCED_FADE: Int = 110
}

/**
 * Applies a subtle GPU-only press scale (`graphicsLayer`) without affecting hitboxes,
 * layout passes, or scroll performance. Respects [LocalReducedMotion].
 */
fun Modifier.reedPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f
): Modifier = composed {
    if (!enabled || LocalReducedMotion.current) {
        return@composed this
    }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = tween(
            durationMillis = ReedMotionDuration.FAST,
            easing = EditorialEaseOut
        ),
        label = "reed_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
