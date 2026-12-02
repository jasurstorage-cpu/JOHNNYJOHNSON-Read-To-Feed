package com.example

import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.TopikDataLocator
import com.example.data.local.ThemeMode
import com.example.domain.model.ReadingWithQuestions
import com.example.ui.create.CreateReadingScreen
import com.example.ui.create.CreateReadingViewModel
import com.example.ui.history.HistoryDetailScreen
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.onboarding.OnboardingApiKeyScreen
import com.example.ui.onboarding.OnboardingLanguageScreen
import com.example.ui.onboarding.OnboardingWelcomeScreen
import com.example.ui.reader.ReaderQuizScreen
import com.example.ui.reader.ReaderViewModel
import com.example.ui.review.FinalExplanationScreen
import com.example.ui.review.SessionReviewViewModel
import com.example.ui.saved.ArticleVocabularyScreen
import com.example.ui.saved.SavedArticlesScreen
import com.example.ui.saved.SavedVocabularyViewModel
import com.example.ui.settings.OnboardingGateState
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import kotlinx.coroutines.flow.map
import java.util.Locale

private class LocalizedContextWrapper(
    base: Context,
    private val configContext: Context
) : ContextWrapper(base) {
    override fun getResources(): Resources = configContext.resources

    override fun getAssets(): AssetManager = configContext.assets

    override fun createConfigurationContext(overrideConfiguration: Configuration): Context {
        return LocalizedContextWrapper(
            base = baseContext,
            configContext = configContext.createConfigurationContext(overrideConfiguration)
        )
    }
}

private sealed interface HistoryDetailLoadState {
    data object Loading : HistoryDetailLoadState
    data object NotFound : HistoryDetailLoadState
    data class Ready(val data: ReadingWithQuestions) : HistoryDetailLoadState
}

object Routes {
    const val ONBOARDING_WELCOME = "onboarding_welcome"
    const val ONBOARDING_LANGUAGE = "onboarding_language"
    const val ONBOARDING_API_KEY = "onboarding_api_key"
    const val HOME = "home_screen"
    const val CREATE_READING = "create_reading_screen"
    const val READER = "reader_screen/{readingId}"
    const val SESSION_REVIEW = "session_review/{readingId}"
    const val SAVED_ARTICLES = "saved_articles_screen"
    const val ARTICLE_VOCABULARY = "article_vocabulary/{readingId}?readingTitle={readingTitle}"
    const val HISTORY = "history_screen"
    const val HISTORY_DETAIL = "history_detail/{articleId}"
    const val SETTINGS = "settings_screen"

    fun reader(readingId: String) = "reader_screen/${Uri.encode(readingId.ifBlank { "unknown" })}"
    fun sessionReview(readingId: String) = "session_review/${Uri.encode(readingId.ifBlank { "unknown" })}"
    fun articleVocabulary(readingId: String, title: String) =
        "article_vocabulary/${Uri.encode(readingId.ifBlank { "unknown" })}?readingTitle=${Uri.encode(title)}"
    fun historyDetail(articleId: String) = "history_detail/${Uri.encode(articleId.ifBlank { "unknown" })}"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val readingRepository = TopikDataLocator.provideReadingRepository(applicationContext)
        val vocabularyRepository = TopikDataLocator.provideVocabularyRepository(applicationContext)
        val settingsDataStore = TopikDataLocator.provideSettingsDataStore(applicationContext)
        val reminderScheduler = TopikDataLocator.provideReminderScheduler(applicationContext)
        val sampleArticleSeeder = TopikDataLocator.provideSampleArticleSeeder(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            sampleArticleSeeder.seedIfNeeded()
        }
        val isLowRamDevice = getSystemService(ActivityManager::class.java)?.isLowRamDevice == true

        setContent {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    dataStore = settingsDataStore,
                    defaultReducedMotion = isLowRamDevice,
                    reminderScheduler = reminderScheduler
                )
            )
            val onboardingGateState by settingsViewModel.onboardingGateState.collectAsStateWithLifecycle()
            val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
            val reducedMotion by settingsViewModel.reducedMotion.collectAsStateWithLifecycle()
            val appLanguage by settingsViewModel.appLanguage.collectAsStateWithLifecycle()
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val baseContext = LocalContext.current
            val baseConfiguration = LocalConfiguration.current
            val localizedContext = remember(baseContext, baseConfiguration, appLanguage) {
                val targetLocale = Locale.forLanguageTag(appLanguage.tag)
                val localizedConfig = Configuration(baseConfiguration).apply {
                    setLocale(targetLocale)
                    setLayoutDirection(targetLocale)
                }
                val configContext = baseContext.createConfigurationContext(localizedConfig)
                LocalizedContextWrapper(baseContext, configContext)
            }
            val localizedConfiguration = localizedContext.resources.configuration

            SideEffect {
                val targetLocale = Locale.forLanguageTag(appLanguage.tag)
                if (Locale.getDefault().language != targetLocale.language) {
                    Locale.setDefault(targetLocale)
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity
            ) {
                MyApplicationTheme(
                    darkTheme = isDark,
                    reducedMotion = reducedMotion,
                    appLanguage = appLanguage
                ) {
                    var resolvedStartDestination by remember { mutableStateOf<String?>(null) }
                    if (resolvedStartDestination == null && onboardingGateState != OnboardingGateState.LOADING) {
                        resolvedStartDestination = if (onboardingGateState == OnboardingGateState.COMPLETED) {
                            Routes.HOME
                        } else {
                            Routes.ONBOARDING_WELCOME
                        }
                    }

                    val startDestination = resolvedStartDestination
                    if (startDestination == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ReedTheme.colors.background)
                        )
                    } else {
                        val navController = rememberNavController()
                        val safePopBackStack: () -> Unit = {
                            if (navController.previousBackStackEntry != null) {
                                navController.popBackStack()
                            }
                        }

                        val createReadingViewModel: CreateReadingViewModel = viewModel(
                            factory = CreateReadingViewModel.Factory(
                                readingRepository = readingRepository,
                                onReadingActivity = { reminderScheduler.recordReadingActivity() }
                            )
                        )
                        val savedVocabularyViewModel: SavedVocabularyViewModel = viewModel(
                            factory = SavedVocabularyViewModel.Factory(readingRepository, vocabularyRepository)
                        )
                        val historyViewModel: HistoryViewModel = viewModel(
                            factory = HistoryViewModel.Factory(readingRepository)
                        )

                        NavHost(
                            navController = navController,
                            startDestination = startDestination
                        ) {
                            composable(Routes.ONBOARDING_WELCOME) {
                                OnboardingWelcomeScreen(
                                    onStartClick = {
                                        navController.navigate(Routes.ONBOARDING_LANGUAGE) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }

                            composable(Routes.ONBOARDING_LANGUAGE) {
                                OnboardingLanguageScreen(
                                    selectedLanguage = appLanguage,
                                    onLanguageSelected = settingsViewModel::setLanguage,
                                    onContinueClick = {
                                        navController.navigate(Routes.ONBOARDING_API_KEY) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onBackClick = safePopBackStack
                                )
                            }

                            composable(Routes.ONBOARDING_API_KEY) {
                                val savedApiKey by settingsViewModel.savedApiKey.collectAsStateWithLifecycle()
                                val navigateToArticleGeneration: () -> Unit = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.ONBOARDING_WELCOME) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                    navController.navigate(Routes.CREATE_READING) {
                                        launchSingleTop = true
                                    }
                                }
                                OnboardingApiKeyScreen(
                                    initialApiKey = savedApiKey,
                                    onBackClick = safePopBackStack,
                                    onSaveAndContinue = { enteredKey ->
                                        settingsViewModel.completeOnboarding(apiKey = enteredKey) {
                                            navigateToArticleGeneration()
                                        }
                                    },
                                    onSkipClick = {
                                        settingsViewModel.completeOnboarding(apiKey = null) {
                                            navigateToArticleGeneration()
                                        }
                                    }
                                )
                            }

                            composable(Routes.HOME) {
                                val homeViewModel: HomeViewModel = viewModel(
                                    factory = HomeViewModel.Factory(
                                        readingRepository = readingRepository,
                                        sampleArticleSeeder = sampleArticleSeeder,
                                        settingsDataStore = settingsDataStore
                                    )
                                )
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    onReadingClick = { reading ->
                                        navController.navigate(Routes.reader(reading.id)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onCreateClick = {
                                        navController.navigate(Routes.CREATE_READING) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onSavedClick = {
                                        navController.navigate(Routes.SAVED_ARTICLES) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onHistoryClick = {
                                        navController.navigate(Routes.HISTORY) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onSettingsClick = {
                                        navController.navigate(Routes.SETTINGS) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                            }

                        composable(Routes.CREATE_READING) {
                            CreateReadingScreen(
                                viewModel = createReadingViewModel,
                                onBackClick = safePopBackStack,
                                onGeneratedSuccess = { createdReadingId ->
                                    navController.navigate(Routes.reader(createdReadingId)) {
                                        popUpTo(Routes.HOME)
                                    }
                                },
                                onNavigateToSettings = {
                                    navController.navigate(Routes.SETTINGS) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = Routes.READER,
                            arguments = listOf(navArgument("readingId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val readingId = backStackEntry.arguments?.getString("readingId").orEmpty()
                            val readerViewModel: ReaderViewModel = viewModel(
                                key = readingId,
                                factory = ReaderViewModel.Factory(
                                    readingId = readingId,
                                    readingRepository = readingRepository,
                                    vocabularyRepository = vocabularyRepository,
                                    onReadingActivity = { reminderScheduler.recordReadingActivity() }
                                )
                            )
                            ReaderQuizScreen(
                                viewModel = readerViewModel,
                                onBackClick = safePopBackStack,
                                onCompleteSession = {
                                    navController.navigate(Routes.sessionReview(readingId)) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = Routes.SESSION_REVIEW,
                            arguments = listOf(navArgument("readingId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val readingId = backStackEntry.arguments?.getString("readingId").orEmpty()
                            val sessionReviewViewModel: SessionReviewViewModel = viewModel(
                                key = "review_$readingId",
                                factory = SessionReviewViewModel.Factory(
                                    readingId = readingId,
                                    readingRepository = readingRepository,
                                    vocabularyRepository = vocabularyRepository
                                )
                            )
                            FinalExplanationScreen(
                                viewModel = sessionReviewViewModel,
                                onDoneClick = {
                                    navController.popBackStack(Routes.HOME, inclusive = false)
                                }
                            )
                        }

                        composable(Routes.SAVED_ARTICLES) {
                            SavedArticlesScreen(
                                viewModel = savedVocabularyViewModel,
                                onBackClick = safePopBackStack,
                                onArticleClick = { readingId, readingTitle ->
                                    navController.navigate(Routes.articleVocabulary(readingId, readingTitle)) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = Routes.ARTICLE_VOCABULARY,
                            arguments = listOf(
                                navArgument("readingId") { type = NavType.StringType },
                                navArgument("readingTitle") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                }
                            )
                        ) { backStackEntry ->
                            val readingId = backStackEntry.arguments?.getString("readingId").orEmpty()
                            val readingTitle = backStackEntry.arguments?.getString("readingTitle").orEmpty()
                            ArticleVocabularyScreen(
                                readingId = readingId,
                                readingTitle = readingTitle,
                                viewModel = savedVocabularyViewModel,
                                onBackClick = safePopBackStack
                            )
                        }

                        composable(Routes.HISTORY) {
                            HistoryScreen(
                                viewModel = historyViewModel,
                                onBackClick = safePopBackStack,
                                onReadingClick = { reading ->
                                    navController.navigate(Routes.historyDetail(reading.id)) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = Routes.HISTORY_DETAIL,
                            arguments = listOf(navArgument("articleId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val articleId = backStackEntry.arguments?.getString("articleId").orEmpty()
                            val detailFlow = remember(articleId) {
                                readingRepository.getReadingWithQuestions(articleId).map { aggregate ->
                                    if (aggregate == null) {
                                        HistoryDetailLoadState.NotFound
                                    } else {
                                        HistoryDetailLoadState.Ready(aggregate)
                                    }
                                }
                            }
                            val detailState by detailFlow.collectAsStateWithLifecycle(
                                initialValue = HistoryDetailLoadState.Loading
                            )

                            when (val current = detailState) {
                                HistoryDetailLoadState.Loading -> {
                                    BackHandler { safePopBackStack() }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ReedTheme.colors.background),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ReedCircularProgressIndicator(
                                            color = ReedTheme.colors.accentDark,
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }

                                HistoryDetailLoadState.NotFound -> {
                                    BackHandler { safePopBackStack() }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ReedTheme.colors.background)
                                            .statusBarsPadding()
                                    ) {
                                        ReedIconButton(
                                            onClick = safePopBackStack,
                                            modifier = Modifier
                                                .padding(12.dp)
                                                .size(48.dp)
                                        ) {
                                            ReedIcon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(R.string.common_back),
                                                tint = ReedTheme.colors.textPrimary
                                            )
                                        }
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ReedText(
                                                text = stringResource(R.string.reader_not_found),
                                                style = ReedTheme.typography.bodyLarge,
                                                color = ReedTheme.colors.textSecondary
                                            )
                                        }
                                    }
                                }

                                is HistoryDetailLoadState.Ready -> {
                                    HistoryDetailScreen(
                                        reading = current.data.reading,
                                        questions = current.data.questions,
                                        selectedAnswers = current.data.userProgress?.answers.orEmpty(),
                                        onBackClick = safePopBackStack
                                    )
                                }
                            }
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                viewModel = settingsViewModel,
                                onBackClick = safePopBackStack
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}
