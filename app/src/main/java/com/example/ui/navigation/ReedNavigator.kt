package com.example.ui.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import com.example.Routes
import com.example.domain.model.ExamMode
import com.example.domain.model.ReadingSummary
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.ModalEnterDuration
import com.example.ui.theme.ModalExitDuration
import com.example.ui.theme.NavEnterDuration
import com.example.ui.theme.NavPopDuration
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.SilkyNavEase

val FastOutSmoothEasing: Easing = EditorialEaseOut

/**
 * Draws a crisp 1.dp vertical hairline along the leading left edge of a sliding screen
 * only while the NavHost transition is actively running (zero layout pass, zero cost once settled).
 */
@Composable
fun SlidingSheetEdge(
    scope: AnimatedContentScope,
    content: @Composable () -> Unit
) {
    val edgeColor = ReedTheme.colors.borderSubtle
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.background)
            .drawWithContent {
                drawContent()
                if (scope.transition.currentState != scope.transition.targetState) {
                    drawRect(
                        color = edgeColor,
                        topLeft = Offset.Zero,
                        size = Size(1.dp.toPx(), size.height)
                    )
                }
            }
    ) {
        content()
    }
}

/**
 * Lightweight, GPU-only Compose navigation transitions for 60 FPS on 2-3 GB RAM devices.
 * Avoids scale/blur/shadow effects and respects reduced-motion preferences.
 */
object ReedNavTransitions {
    // Always run 100%-opaque GPU horizontal slides on standard push/pop so persisted
    // `reduced_motion` prefs (or restored backups) can never collapse HOME <-> READER
    // or HOME <-> HISTORY_DETAIL into a fade-only / single-frame jump.
    fun enter(): EnterTransition =
        slideInHorizontally(tween(NavEnterDuration, easing = SilkyNavEase)) { it }

    fun exit(): ExitTransition =
        slideOutHorizontally(tween(NavEnterDuration, easing = SilkyNavEase)) { -(it * 0.25f).toInt() }

    fun popEnter(): EnterTransition =
        slideInHorizontally(tween(NavPopDuration, easing = SilkyNavEase)) { -(it * 0.25f).toInt() }

    fun popExit(): ExitTransition =
        slideOutHorizontally(tween(NavPopDuration, easing = SilkyNavEase)) { it }

    fun modalEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        fadeIn(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideInVertically(tween(ModalEnterDuration, easing = SilkyNavEase)) { it }
    }

    // Hold the underlying screen 100% solid while the modal slides over it
    // (ExitTransition.KeepUntilTransitionsFinished is internal in this Compose version).
    fun modalExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        fadeOut(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideOutVertically(tween(ModalEnterDuration, easing = SilkyNavEase)) { 0 }
    }

    fun modalPopEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        fadeIn(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        EnterTransition.None
    }

    fun modalPopExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        fadeOut(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideOutVertically(tween(ModalExitDuration, easing = SilkyNavEase)) { it }
    }
}

/**
 * Lightweight, zero-delay navigation coordinator for low-end devices.
 * Prevents accidental double-taps by checking back-stack entry lifecycle state
 * and current concrete route instead of adding artificial timer cooldowns.
 */
@Stable
class ReedNavigator(
    private val navController: NavHostController
) {
    private var lastPopAtMs: Long = -POP_DEBOUNCE_MS
    private var lastPoppedEntryId: String? = null

    fun popBackStack() {
        val now = android.os.SystemClock.elapsedRealtime()
        val currentEntry = navController.currentBackStackEntry ?: return
        if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (currentEntry.id == lastPoppedEntryId && now - lastPopAtMs < POP_DEBOUNCE_MS) return
        if (navController.previousBackStackEntry != null) {
            lastPopAtMs = now
            lastPoppedEntryId = currentEntry.id
            navController.popBackStack()
        }
    }

    fun popToHome() {
        val currentEntry = navController.currentBackStackEntry ?: return
        if (currentEntry.destination.route != Routes.HOME) {
            navController.popBackStack(Routes.HOME, inclusive = false)
        }
    }

    fun handleWidgetDestination(destination: String) {
        val currentRoute = navController.currentBackStackEntry?.let(::currentConcreteRoute)
        when (destination) {
            com.example.widget.ReadToFeedWidgetContract.DESTINATION_CREATE_READING -> {
                if (currentRoute != Routes.CREATE_READING) {
                    navController.navigate(Routes.CREATE_READING) {
                        popUpTo(Routes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }
            com.example.widget.ReadToFeedWidgetContract.DESTINATION_HOME -> {
                if (currentRoute != null && currentRoute != Routes.HOME) {
                    if (!navController.popBackStack(Routes.HOME, inclusive = false)) {
                        navController.navigate(Routes.HOME) {
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
    }

    fun openOnboardingLanguage() {
        navigateSingleTop(Routes.ONBOARDING_LANGUAGE)
    }

    fun openOnboardingApiKey() {
        navigateSingleTop(Routes.ONBOARDING_API_KEY)
    }

    fun finishOnboardingToCreate() {
        val currentEntry = navController.currentBackStackEntry ?: return
        if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        navController.navigate(Routes.HOME) {
            popUpTo(Routes.ONBOARDING_WELCOME) { inclusive = true }
            launchSingleTop = true
        }
        navController.navigate(Routes.CREATE_READING) {
            launchSingleTop = true
        }
    }

    fun openReader(readingId: String) {
        navigateSingleTop(Routes.reader(readingId))
    }

    fun openArticleSmart(summary: ReadingSummary) {
        if (summary.isCompleted) {
            openHistoryDetail(summary.id)
        } else {
            openReader(summary.id)
        }
    }

    fun openCreateFromHome() {
        navigateFromHome(Routes.CREATE_READING)
    }

    fun openSavedFromHome() {
        navigateFromHome(Routes.SAVED_ARTICLES)
    }

    fun openVocabHubFromHome() {
        navigateFromHome(Routes.VOCAB_HUB)
    }

    fun openFlashcardReview() {
        navigateSingleTop(Routes.FLASHCARD_REVIEW)
    }

    fun openFlashcardTriage() {
        navigateSingleTop(Routes.FLASHCARD_TRIAGE)
    }

    fun openSavedArticles() {
        navigateSingleTop(Routes.SAVED_ARTICLES)
    }

    fun returnToWordListFromReview() {
        val popped = navController.popBackStack(Routes.SAVED_ARTICLES, inclusive = false)
        if (!popped) {
            navigateSingleTop(Routes.SAVED_ARTICLES)
        }
    }

    fun openHistoryFromHome() {
        navigateFromHome(Routes.HISTORY)
    }

    fun openSettingsFromHome() {
        navigateFromHome(Routes.SETTINGS)
    }

    fun openCookieJarFromHome() {
        navigateFromHome(Routes.COOKIE_JAR)
    }

    fun openLeaderboardFromHome() {
        navigateFromHome(Routes.LEADERBOARD)
    }

    fun openLeaderboard() {
        navigateSingleTop(Routes.LEADERBOARD)
    }

    fun openLeaderboardProfile(uid: String = Routes.LEADERBOARD_PROFILE_SELF_UID) {
        navigateSingleTop(Routes.leaderboardProfile(uid))
    }

    fun openAdminPanel() {
        navigateSingleTop(Routes.ADMIN_PANEL)
    }

    fun openReaderFromCreate(createdReadingId: String) {
        navigateSingleTop(Routes.reader(createdReadingId)) {
            popUpTo(Routes.HOME)
        }
    }

    fun openSettings() {
        navigateSingleTop(Routes.SETTINGS)
    }

    fun openAbout() {
        navigateSingleTop(Routes.ABOUT)
    }

    fun openSessionReview(readingId: String) {
        navigateSingleTop(Routes.sessionReview(readingId))
    }

    fun openArticleVocabulary(readingId: String, readingTitle: String) {
        navigateSingleTop(Routes.articleVocabulary(readingId, readingTitle))
    }

    fun openHistoryDetail(articleId: String) {
        navigateSingleTop(Routes.historyDetail(articleId))
    }

    fun openExamSession(examId: String, mode: ExamMode, restart: Boolean) {
        navigateSingleTop(Routes.examSession(examId, mode.name, restart))
    }

    fun openExamResults(examId: String, attemptId: String, replaceCurrent: Boolean = false) {
        val route = Routes.examResults(examId, attemptId)
        if (replaceCurrent) {
            navController.navigate(route) {
                popUpTo(Routes.HOME) { inclusive = false }
                launchSingleTop = true
            }
        } else {
            navigateSingleTop(route)
        }
    }

    private fun navigateFromHome(route: String) {
        navigateSingleTop(route) {
            popUpTo(Routes.HOME)
        }
    }

    private inline fun navigateSingleTop(
        route: String,
        crossinline builder: NavOptionsBuilder.() -> Unit = {}
    ) {
        val currentEntry = navController.currentBackStackEntry
        if (currentEntry != null) {
            if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
            if (currentConcreteRoute(currentEntry) == route) return
        }
        navController.navigate(route) {
            launchSingleTop = true
            builder()
        }
    }

    private companion object {
        const val POP_DEBOUNCE_MS = 300L
    }

    private fun currentConcreteRoute(entry: NavBackStackEntry): String? {
        return when (entry.destination.route) {
            Routes.READER -> Routes.reader(entry.arguments?.getString("readingId").orEmpty())
            Routes.SESSION_REVIEW -> Routes.sessionReview(entry.arguments?.getString("readingId").orEmpty())
            Routes.ARTICLE_VOCABULARY -> Routes.articleVocabulary(
                readingId = entry.arguments?.getString("readingId").orEmpty(),
                title = entry.arguments?.getString("readingTitle").orEmpty()
            )
            Routes.HISTORY_DETAIL -> Routes.historyDetail(entry.arguments?.getString("articleId").orEmpty())
            Routes.LEADERBOARD_PROFILE -> Routes.leaderboardProfile(entry.arguments?.getString("uid").orEmpty())
            Routes.EXAM_SESSION -> Routes.examSession(
                examId = entry.arguments?.getString("examId").orEmpty(),
                mode = entry.arguments?.getString("mode").orEmpty(),
                restart = entry.arguments?.getBoolean("restart") ?: false
            )
            Routes.EXAM_RESULTS -> Routes.examResults(
                examId = entry.arguments?.getString("examId").orEmpty(),
                attemptId = entry.arguments?.getString("attemptId").orEmpty()
            )
            else -> entry.destination.route
        }
    }
}
