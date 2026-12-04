package com.example.ui.navigation

import androidx.compose.runtime.Stable
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import com.example.Routes

/**
 * Lightweight, zero-delay navigation coordinator for low-end devices.
 * Prevents accidental double-taps by checking back-stack entry lifecycle state
 * and current concrete route instead of adding artificial timer cooldowns.
 */
@Stable
class ReedNavigator(
    private val navController: NavHostController
) {
    fun popBackStack() {
        val currentEntry = navController.currentBackStackEntry ?: return
        if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }

    fun popToHome() {
        val currentEntry = navController.currentBackStackEntry ?: return
        if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (currentEntry.destination.route != Routes.HOME) {
            navController.popBackStack(Routes.HOME, inclusive = false)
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
            popUpTo(Routes.HOME) { saveState = true }
            restoreState = true
        }
    }

    private inline fun navigateSingleTop(
        route: String,
        crossinline builder: NavOptionsBuilder.() -> Unit = {}
    ) {
        val currentEntry = navController.currentBackStackEntry
        if (currentEntry != null) {
            if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
            if (currentConcreteRoute(currentEntry) == route) return
        }
        navController.navigate(route) {
            launchSingleTop = true
            builder()
        }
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
            else -> entry.destination.route
        }
    }
}
