package com.example.ui.common

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

const val STUDY_IDLE_TIMEOUT_MS = 90_000L
const val STUDY_TICK_INTERVAL_MS = 1_000L

/**
 * Returns monotonic uptime in milliseconds immune to manual wall-clock edits.
 * Falls back to `System.nanoTime()` on plain JVM unit tests where `SystemClock` is unmocked.
 */
fun monotonicClockMs(): Long {
    return try {
        SystemClock.elapsedRealtime()
    } catch (_: Throwable) {
        System.nanoTime() / 1_000_000L
    }
}

@Stable
class StudySessionTracker(
    private val idleTimeoutMs: Long = STUDY_IDLE_TIMEOUT_MS,
    private val clockMs: () -> Long = ::monotonicClockMs,
    private val onFlushSeconds: (Long) -> Unit
) {
    private val lock = Any()
    private var lastInteractionTimeMs: Long = clockMs()
    private var isResumed: Boolean = true
    private var pendingSeconds: Long = 0L
    private var engagedInteraction: Boolean = false

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available != Offset.Zero) {
                onEngagedInteraction()
            }
            return Offset.Zero
        }
    }

    fun onUserInteraction() {
        synchronized(lock) {
            lastInteractionTimeMs = clockMs()
        }
    }

    /** Records an explicit engagement signal (scrolling or expanding an explanation card). */
    fun onEngagedInteraction() {
        synchronized(lock) {
            lastInteractionTimeMs = clockMs()
            engagedInteraction = true
        }
    }

    fun hasEngagedInteraction(): Boolean = synchronized(lock) { engagedInteraction }

    fun onLifecycleResume() {
        synchronized(lock) {
            isResumed = true
            lastInteractionTimeMs = clockMs()
        }
    }

    fun onLifecyclePauseOrStop() {
        val toFlush = synchronized(lock) {
            isResumed = false
            val delta = pendingSeconds
            pendingSeconds = 0L
            delta
        }
        if (toFlush > 0L) {
            onFlushSeconds(toFlush)
        }
    }

    fun onTick(): Boolean {
        val now = clockMs()
        return synchronized(lock) {
            if (isResumed && (now - lastInteractionTimeMs) <= idleTimeoutMs) {
                pendingSeconds += 1L
                true
            } else {
                false
            }
        }
    }

    fun flush() {
        val toFlush = synchronized(lock) {
            val delta = pendingSeconds
            pendingSeconds = 0L
            delta
        }
        if (toFlush > 0L) {
            onFlushSeconds(toFlush)
        }
    }

    fun pendingSecondsCount(): Long = synchronized(lock) { pendingSeconds }
}

@Composable
fun rememberStudySessionTracker(
    sessionKey: Any? = Unit,
    isPaused: Boolean = false,
    onActiveTick: (() -> Unit)? = null,
    onFlushSeconds: (Long) -> Unit
): StudySessionTracker {
    val currentOnFlush by rememberUpdatedState(onFlushSeconds)
    val currentOnActiveTick by rememberUpdatedState(onActiveTick)
    val lifecycleOwner = LocalLifecycleOwner.current
    var isActiveLifecycle by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        )
    }

    val tracker = remember(sessionKey) {
        StudySessionTracker(
            onFlushSeconds = { seconds -> currentOnFlush(seconds) }
        )
    }

    DisposableEffect(lifecycleOwner, tracker) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            tracker.onLifecycleResume()
            isActiveLifecycle = true
        } else {
            isActiveLifecycle = false
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isActiveLifecycle = true
                    tracker.onLifecycleResume()
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    isActiveLifecycle = false
                    tracker.onLifecyclePauseOrStop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tracker.flush()
        }
    }

    LaunchedEffect(tracker, isActiveLifecycle, isPaused) {
        if (!isActiveLifecycle || isPaused) return@LaunchedEffect
        while (isActive) {
            delay(STUDY_TICK_INTERVAL_MS)
            if (tracker.onTick()) {
                currentOnActiveTick?.invoke()
            }
        }
    }

    return tracker
}

fun Modifier.trackStudyInteractions(tracker: StudySessionTracker): Modifier =
    this
        .nestedScroll(tracker.nestedScrollConnection)
        .pointerInput(tracker) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.pressed || it.previousPressed }) {
                        tracker.onUserInteraction()
                    }
                }
            }
        }
