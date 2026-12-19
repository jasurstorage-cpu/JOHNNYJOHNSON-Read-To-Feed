package com.example.ui.navigation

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
import androidx.compose.runtime.Stable
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import com.example.Routes
import com.example.domain.model.ReadingSummary
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.ModalEnterDuration
import com.example.ui.theme.ModalExitDuration
import com.example.ui.theme.NavEnterDuration
import com.example.ui.theme.NavPopDuration
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.SilkyExitEase
import com.example.ui.theme.SilkyNavEase

val FastOutSmoothEasing: Easing = EditorialEaseOut

/**
 * Lightweight, GPU-only Compose navigation transitions for 60 FPS on 2-3 GB RAM devices.
 * Avoids scale/blur/shadow effects and respects reduced-motion preferences.
 */
object ReedNavTransitions {
    fun enter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        fadeIn(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideInHorizontally(tween(NavEnterDuration, easing = SilkyNavEase)) {
            (it * 0.45f).toInt()
        } + fadeIn(tween(260, easing = SilkyNavEase), initialAlpha = 0.0f)
    }

    fun exit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        fadeOut(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideOutHorizontally(tween(NavEnterDuration, easing = SilkyNavEase)) {
            -(it * 0.14f).toInt()
        } + fadeOut(tween(NavEnterDuration, easing = SilkyNavEase), targetAlpha = 0.72f)
    }

    fun popEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        fadeIn(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideInHorizontally(tween(NavPopDuration, easing = SilkyNavEase)) {
            -(it * 0.14f).toInt()
        } + fadeIn(tween(NavPopDuration, easing = SilkyNavEase), initialAlpha = 0.72f)
    }

    fun popExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        fadeOut(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideOutHorizontally(tween(NavPopDuration, easing = SilkyNavEase)) {
            (it * 0.45f).toInt()
        } + fadeOut(tween(260, easing = SilkyExitEase), targetAlpha = 0.0f)
    }

    fun modalEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        fadeIn(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideInVertically(tween(ModalEnterDuration, easing = SilkyNavEase)) {
            (it * 0.22f).toInt()
        } + fadeIn(tween(240, easing = SilkyNavEase), initialAlpha = 0.0f)
    }

    fun modalExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        fadeOut(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        fadeOut(tween(ModalEnterDuration, easing = SilkyNavEase), targetAlpha = 0.85f)
    }

    fun modalPopEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        fadeIn(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        fadeIn(tween(ModalExitDuration, easing = SilkyNavEase), initialAlpha = 0.85f)
    }

    fun modalPopExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        fadeOut(tween(ReedMotionDuration.REDUCED_FADE))
    } else {
        slideOutVertically(tween(ModalExitDuration, easing = SilkyNavEase)) {
            (it * 0.22f).toInt()
        } + fadeOut(tween(220, easing = SilkyExitEase), targetAlpha = 0.0f)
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
            else -> entry.destination.route
        }
    }
}
