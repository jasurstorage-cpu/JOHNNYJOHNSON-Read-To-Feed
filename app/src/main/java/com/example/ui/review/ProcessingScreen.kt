package com.example.ui.review

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedLinearProgressIndicator
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import kotlinx.coroutines.delay

private object ProcessingEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val GraphiteGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val TrackGray: Color @Composable get() = ReedTheme.colors.borderStrong
}

/**
 * Wrapper that holds the [ProcessingScreen] while [isProcessing] is true,
 * then smoothly crossfades (or snaps under Reduced Motion) into [content].
 */
@Composable
fun ProcessingTransitionHost(
    isProcessing: Boolean,
    content: @Composable () -> Unit
) {
    if (LocalReducedMotion.current) {
        if (isProcessing) {
            ProcessingScreen()
        } else {
            content()
        }
    } else {
        Crossfade(
            targetState = isProcessing,
            animationSpec = tween(durationMillis = 300),
            label = "processing_crossfade"
        ) { processing ->
            if (processing) {
                ProcessingScreen()
            } else {
                content()
            }
        }
    }
}

@Composable
fun ProcessingScreen(
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val statuses = listOf(
        stringResource(R.string.processing_status_1),
        stringResource(R.string.processing_status_2),
        stringResource(R.string.processing_status_3)
    )

    var statusIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1400L)
            statusIndex = (statusIndex + 1) % statuses.size
        }
    }

    val dotAlpha = if (reducedMotion) {
        1f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulsing_dot_alpha"
        )
        animated
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ProcessingEditorialColors.Background)
            .padding(horizontal = 32.dp)
            .testTag("processing_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(dotAlpha)
                    .background(
                        color = ProcessingEditorialColors.CharcoalBlack,
                        shape = CircleShape
                    )
            )

            Spacer(modifier = Modifier.height(24.dp))

            ReedText(
                text = stringResource(R.string.processing_title),
                style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                    ReedTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.1).sp,
                        fontSize = 26.sp,
                        lineHeight = 33.sp
                    )
                } else {
                    ReedTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        fontSize = 28.sp
                    )
                },
                color = ProcessingEditorialColors.CharcoalBlack,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("processing_title")
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (reducedMotion) {
                ReedText(
                    text = statuses[statusIndex],
                    style = ReedTheme.typography.bodyMedium,
                    color = ProcessingEditorialColors.GraphiteGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("processing_status_label")
                )
            } else {
                AnimatedContent(
                    targetState = statuses[statusIndex],
                    transitionSpec = {
                        fadeIn(animationSpec = tween(250)) togetherWith fadeOut(animationSpec = tween(250))
                    },
                    label = "processing_status_text"
                ) { currentStatus ->
                    ReedText(
                        text = currentStatus,
                        style = ReedTheme.typography.bodyMedium,
                        color = ProcessingEditorialColors.GraphiteGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("processing_status_label")
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            if (reducedMotion) {
                ReedLinearProgressIndicator(
                    progress = { (statusIndex + 1) / statuses.size.toFloat() },
                    color = ProcessingEditorialColors.CharcoalBlack,
                    trackColor = ProcessingEditorialColors.TrackGray,
                    modifier = Modifier
                        .width(180.dp)
                        .height(2.dp)
                        .testTag("processing_progress_bar")
                )
            } else {
                ReedLinearProgressIndicator(
                    color = ProcessingEditorialColors.CharcoalBlack,
                    trackColor = ProcessingEditorialColors.TrackGray,
                    modifier = Modifier
                        .width(180.dp)
                        .height(2.dp)
                        .testTag("processing_progress_bar")
                )
            }
        }
    }
}
