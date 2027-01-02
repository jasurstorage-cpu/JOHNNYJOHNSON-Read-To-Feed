package com.example

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.TopikDataLocator
import com.example.ui.admin.AdminPanelScreen
import com.example.ui.admin.AdminViewModel
import com.example.ui.cookies.BunnysCookieJarScreen
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.cookies.CookieJarViewModel
import com.example.ui.create.CreateReadingScreen
import com.example.ui.create.CreateReadingViewModel
import com.example.ui.history.HistoryDetailScreen
import com.example.ui.history.HistoryDetailUiState
import com.example.ui.history.HistoryDetailViewModel
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.leaderboard.LeaderboardProfileScreen
import com.example.ui.leaderboard.LeaderboardScreen
import com.example.ui.leaderboard.LeaderboardViewModel
import com.example.ui.navigation.ReedNavigator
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
import com.example.ui.settings.AboutScreen
import com.example.ui.settings.OnboardingGateState
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalWinterSnowEnabled
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WinterSnowLayer
import com.example.ui.tv.LocalHasTouchscreen
import com.example.ui.tv.LocalIsTv
import com.example.ui.tv.LocalTvFocusRegistry
import com.example.ui.tv.TvAboutScreen
import com.example.ui.tv.TvArticleVocabularyScreen
import com.example.ui.tv.TvCookieJarScreen
import com.example.ui.tv.TvCreateReadingScreen
import com.example.ui.tv.TvExamResultsScreen
import com.example.ui.tv.TvExamSessionScreen
import com.example.ui.tv.TvFlashcardReviewScreen
import com.example.ui.tv.TvFlashcardTriageScreen
import com.example.ui.tv.TvHistoryDetailScreen
import com.example.ui.tv.TvHistoryScreen
import com.example.ui.tv.TvHomeScreen
import com.example.ui.tv.TvLeaderboardProfileScreen
import com.example.ui.tv.TvLeaderboardScreen
import com.example.ui.tv.TvOnboardingApiKeyScreen
import com.example.ui.tv.TvOnboardingLanguageScreen
import com.example.ui.tv.TvOnboardingWelcomeScreen
import com.example.ui.tv.TvReaderQuizScreen
import com.example.ui.tv.TvSessionReviewScreen
import com.example.ui.tv.TvSettingsScreen
import com.example.ui.tv.TvSupport
import com.example.ui.tv.TvVocabularyScreen
import com.example.ui.tv.rememberTvFocusRegistry
import com.example.widget.ReadToFeedWidgetContract
import com.example.widget.ReadToFeedWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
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

object Routes {
    const val ONBOARDING_WELCOME = "onboarding_welcome"
    const val ONBOARDING_LANGUAGE = "onboarding_language"
    const val ONBOARDING_API_KEY = "onboarding_api_key"
    const val HOME = "home_screen"
    const val CREATE_READING = "create_reading_screen"
    const val READER = "reader_screen/{readingId}"
    const val SESSION_REVIEW = "session_review/{readingId}"
    const val SAVED_ARTICLES = "saved_articles_screen"
    const val FLASHCARD_REVIEW = "flashcard_review_screen"
    const val FLASHCARD_TRIAGE = "flashcard_triage_screen"
    const val ARTICLE_VOCABULARY = "article_vocabulary/{readingId}?readingTitle={readingTitle}"
    const val HISTORY = "history_screen"
    const val HISTORY_DETAIL = "history_detail/{articleId}"
    const val SETTINGS = "settings_screen"
    const val ABOUT = "about_screen"
    const val COOKIE_JAR = "cookie_jar_screen"
    const val LEADERBOARD = "leaderboard_screen"
    const val LEADERBOARD_PROFILE = "leaderboard_profile_screen/{uid}"
    const val LEADERBOARD_PROFILE_SELF_UID = "me"
    const val ADMIN_PANEL = "admin_panel_screen"
    const val EXAM_SESSION = "exam_session/{examId}?mode={mode}&restart={restart}"
    const val EXAM_RESULTS = "exam_results/{examId}?attemptId={attemptId}"

    fun reader(readingId: String) = "reader_screen/${Uri.encode(readingId.ifBlank { "unknown" })}"
    fun sessionReview(readingId: String) = "session_review/${Uri.encode(readingId.ifBlank { "unknown" })}"
    fun articleVocabulary(readingId: String, title: String) =
        "article_vocabulary/${Uri.encode(readingId.ifBlank { "unknown" })}?readingTitle=${Uri.encode(title)}"
    fun historyDetail(articleId: String) = "history_detail/${Uri.encode(articleId.ifBlank { "unknown" })}"
    fun leaderboardProfile(uid: String = LEADERBOARD_PROFILE_SELF_UID) =
        "leaderboard_profile_screen/${Uri.encode(uid.ifBlank { LEADERBOARD_PROFILE_SELF_UID })}"
    fun examSession(examId: String, mode: String, restart: Boolean) =
        "exam_session/${Uri.encode(examId)}?mode=${Uri.encode(mode)}&restart=$restart"
    fun examResults(examId: String, attemptId: String) =
        "exam_results/${Uri.encode(examId)}?attemptId=${Uri.encode(attemptId)}"
}

private sealed interface NotificationDeepLink {
    data class OpenHome(val openToReadTab: Boolean = false) : NotificationDeepLink
    data object OpenFlashcards : NotificationDeepLink
    data class OpenReading(val readingId: String, val fallbackToReadTab: Boolean = true) : NotificationDeepLink
}

class MainActivity : ComponentActivity() {
    private val pendingWidgetDestination = MutableStateFlow<String?>(null)
    private val pendingNotificationDeepLink = MutableStateFlow<NotificationDeepLink?>(null)
    private val pendingOpenToReadTabSignal = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isTvDevice = TvSupport.isAndroidTv(this)
        val hasTouchscreen = TvSupport.hasTouchscreen(this)
        if (isTvDevice) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            pendingWidgetDestination.value = ReadToFeedWidgetContract.destinationFromIntent(intent)
            pendingNotificationDeepLink.value = extractNotificationDeepLink(intent)
        }
        val readingRepository = TopikDataLocator.provideReadingRepository(applicationContext)
        val vocabularyRepository = TopikDataLocator.provideVocabularyRepository(applicationContext)
        val settingsDataStore = TopikDataLocator.provideSettingsDataStore(applicationContext)
        val reminderScheduler = TopikDataLocator.provideReminderScheduler(applicationContext)
        val sampleArticleSeeder = TopikDataLocator.provideSampleArticleSeeder(applicationContext)
        val studyTimeRecorder = TopikDataLocator.provideStudyTimeRecorder(applicationContext)
        val backupManager = TopikDataLocator.provideBackupManager(applicationContext)
        val adminRepository = TopikDataLocator.provideAdminRepository(applicationContext)
        val leaderboardRepository = TopikDataLocator.provideLeaderboardRepository(applicationContext)
        val examRepository = TopikDataLocator.provideExamRepository(applicationContext)
        val flashcardRepository = TopikDataLocator.provideFlashcardRepository(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            sampleArticleSeeder.seedIfNeeded()
            flashcardRepository.ensureSeededIfEmpty()
        }
        val activityManager = getSystemService(ActivityManager::class.java)
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)
        val isLowRamDevice = activityManager?.isLowRamDevice == true ||
            (memoryInfo.totalMem in 1L..3_500_000_000L)
        val systemReducedMotion = runCatching {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)

        setContent {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    dataStore = settingsDataStore,
                    defaultReducedMotion = systemReducedMotion,
                    reminderScheduler = reminderScheduler,
                    backupManager = backupManager,
                    onEnsureStudyStatsInitialized = {
                        readingRepository.ensureStudyStatsInitialized()
                    }
                )
            )
            val onboardingGateState by settingsViewModel.onboardingGateState.collectAsStateWithLifecycle()
            val isStartupReady by settingsViewModel.isStartupReady.collectAsStateWithLifecycle()
            val appTheme by settingsViewModel.appTheme.collectAsStateWithLifecycle()
            val reducedMotion by settingsViewModel.reducedMotion.collectAsStateWithLifecycle()
            val winterSnowEnabled by settingsViewModel.winterSnowEnabled.collectAsStateWithLifecycle()
            val appLanguage by settingsViewModel.appLanguage.collectAsStateWithLifecycle()

            if (!isStartupReady || onboardingGateState == OnboardingGateState.LOADING) {
                Box(modifier = Modifier.fillMaxSize())
                return@setContent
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

            LaunchedEffect(appLanguage) {
                val targetLocale = Locale.forLanguageTag(appLanguage.tag)
                if (Locale.getDefault().language != targetLocale.language) {
                    Locale.setDefault(targetLocale)
                }
            }

            val tvFocusRegistry = rememberTvFocusRegistry()
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
                LocalIsTv provides isTvDevice,
                LocalHasTouchscreen provides hasTouchscreen,
                LocalTvFocusRegistry provides tvFocusRegistry
            ) {
                MyApplicationTheme(
                    appTheme = appTheme,
                    reducedMotion = reducedMotion || isTvDevice,
                    isLowRamDevice = isLowRamDevice || isTvDevice,
                    winterSnowEnabled = winterSnowEnabled && !isTvDevice,
                    appLanguage = appLanguage
                ) {
                    val startDestination = remember {
                        if (onboardingGateState == OnboardingGateState.COMPLETED) {
                            Routes.HOME
                        } else {
                            Routes.ONBOARDING_WELCOME
                        }
                    }
                    run {
                        val navController = rememberNavController()
                        val navigator = remember(navController) { ReedNavigator(navController) }
                        val queuedWidgetDestination by pendingWidgetDestination.collectAsStateWithLifecycle()
                        val notificationDeepLink by pendingNotificationDeepLink.collectAsStateWithLifecycle()
                        val openToReadTabSignal by pendingOpenToReadTabSignal.collectAsStateWithLifecycle()

                        LaunchedEffect(onboardingGateState, notificationDeepLink) {
                            val link = notificationDeepLink ?: return@LaunchedEffect
                            if (onboardingGateState != OnboardingGateState.COMPLETED) return@LaunchedEffect
                            when (link) {
                                NotificationDeepLink.OpenFlashcards -> {
                                    if (navController.currentDestination?.route != Routes.FLASHCARD_REVIEW) {
                                        navController.navigate(Routes.FLASHCARD_REVIEW) {
                                            popUpTo(Routes.HOME) { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                                is NotificationDeepLink.OpenReading -> {
                                    val exists = withContext(Dispatchers.IO) {
                                        runCatching {
                                            readingRepository.getReadingWithQuestions(link.readingId).firstOrNull() != null
                                        }.getOrDefault(false)
                                    }
                                    if (exists) {
                                        navController.navigate(Routes.reader(link.readingId)) {
                                            popUpTo(Routes.HOME) { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    } else {
                                        navigator.popToHome()
                                        if (navController.currentDestination?.route != Routes.HOME) {
                                            navController.navigate(Routes.HOME) {
                                                launchSingleTop = true
                                            }
                                        }
                                        if (link.fallbackToReadTab) {
                                            pendingOpenToReadTabSignal.value += 1
                                        }
                                    }
                                }
                                is NotificationDeepLink.OpenHome -> {
                                    navigator.popToHome()
                                    if (navController.currentDestination?.route != Routes.HOME) {
                                        navController.navigate(Routes.HOME) {
                                            launchSingleTop = true
                                        }
                                    }
                                    if (link.openToReadTab) {
                                        pendingOpenToReadTabSignal.value += 1
                                    }
                                }
                            }
                            pendingNotificationDeepLink.value = null
                        }

                        LaunchedEffect(onboardingGateState, queuedWidgetDestination, startDestination) {
                            val target = queuedWidgetDestination ?: return@LaunchedEffect
                            when (onboardingGateState) {
                                OnboardingGateState.LOADING -> Unit
                                OnboardingGateState.REQUIRED -> {
                                    pendingWidgetDestination.value = null
                                }
                                OnboardingGateState.COMPLETED -> {
                                    navigator.handleWidgetDestination(target)
                                    pendingWidgetDestination.value = null
                                }
                            }
                        }

                        val activityViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
                        val savedVocabularyViewModel: SavedVocabularyViewModel = viewModel(
                            factory = SavedVocabularyViewModel.Factory(
                                readingRepository = readingRepository,
                                vocabularyRepository = vocabularyRepository,
                                flashcardRepository = flashcardRepository
                            )
                        )
                        val historyViewModel: HistoryViewModel = viewModel(
                            factory = HistoryViewModel.Factory(readingRepository)
                        )
                        val isAdmin by adminRepository.isAdminFlow.collectAsStateWithLifecycle()
                        val leaderboardEnabled by settingsViewModel.leaderboardEnabled.collectAsStateWithLifecycle()
                        val readerTextSize by settingsViewModel.readerTextSize.collectAsStateWithLifecycle()
                        val flashcardSettings by settingsDataStore.flashcardSettingsFlow.collectAsStateWithLifecycle(
                            initialValue = com.example.data.local.FlashcardStudySettings()
                        )
                        var flashcardNowEpochMs by remember {
                            mutableLongStateOf(System.currentTimeMillis())
                        }
                        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                            flashcardNowEpochMs = System.currentTimeMillis()
                        }
                        val flashcardStudyDayKey = remember(flashcardNowEpochMs) {
                            com.example.ui.common.LocalDayUtil.studyDayDateString(flashcardNowEpochMs)
                        }
                        val todayFlashcardBonus = flashcardSettings.effectiveBonusForDay(flashcardStudyDayKey)
                        val dueFlashcardCountFlow = remember(
                            flashcardRepository,
                            flashcardSettings.dailyNewLimit,
                            todayFlashcardBonus,
                            flashcardStudyDayKey,
                            flashcardNowEpochMs
                        ) {
                            flashcardRepository.observeDailyQueueCount(
                                dailyNewLimit = flashcardSettings.dailyNewLimit,
                                todayBonus = todayFlashcardBonus,
                                nowEpochMs = flashcardNowEpochMs
                            )
                        }
                        val dueFlashcardCount by dueFlashcardCountFlow.collectAsStateWithLifecycle(initialValue = 0)
                        val inboxFlashcardCountFlow = remember(flashcardRepository) {
                            flashcardRepository.observeInboxCount()
                        }
                        val inboxFlashcardCount by inboxFlashcardCountFlow.collectAsStateWithLifecycle(initialValue = 0)

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ReedTheme.colors.background)
                        ) {
                            val navReducedMotion = com.example.ui.theme.LocalReducedMotion.current
                            NavHost(
                                navController = navController,
                                startDestination = startDestination,
                                enterTransition = {
                                    if (isTvDevice) fadeIn(tween(110))
                                    else com.example.ui.navigation.ReedNavTransitions.enter()
                                },
                                exitTransition = {
                                    if (isTvDevice) fadeOut(tween(90))
                                    else com.example.ui.navigation.ReedNavTransitions.exit()
                                },
                                popEnterTransition = {
                                    if (isTvDevice) fadeIn(tween(110))
                                    else com.example.ui.navigation.ReedNavTransitions.popEnter()
                                },
                                popExitTransition = {
                                    if (isTvDevice) fadeOut(tween(90))
                                    else com.example.ui.navigation.ReedNavTransitions.popExit()
                                }
                            ) {
                            composable(Routes.ONBOARDING_WELCOME) {
                                if (isTvDevice) {
                                    TvOnboardingWelcomeScreen(onStartClick = navigator::openOnboardingLanguage)
                                } else {
                                    OnboardingWelcomeScreen(
                                        onStartClick = navigator::openOnboardingLanguage
                                    )
                                }
                            }

                            composable(Routes.ONBOARDING_LANGUAGE) {
                                if (isTvDevice) {
                                    TvOnboardingLanguageScreen(
                                        selectedLanguage = appLanguage,
                                        onLanguageSelected = settingsViewModel::setLanguage,
                                        onContinueClick = navigator::openOnboardingApiKey,
                                        onBackClick = navigator::popBackStack
                                    )
                                } else {
                                    OnboardingLanguageScreen(
                                        selectedLanguage = appLanguage,
                                        onLanguageSelected = settingsViewModel::setLanguage,
                                        onContinueClick = navigator::openOnboardingApiKey,
                                        onBackClick = navigator::popBackStack
                                    )
                                }
                            }

                            composable(Routes.ONBOARDING_API_KEY) {
                                val savedApiKey by settingsViewModel.savedApiKey.collectAsStateWithLifecycle()
                                val apiKeySaveError by settingsViewModel.apiKeySaveError.collectAsStateWithLifecycle()
                                if (isTvDevice) {
                                    TvOnboardingApiKeyScreen(
                                        initialApiKey = savedApiKey,
                                        onBackClick = {
                                            settingsViewModel.clearSavedFeedback()
                                            navigator.popBackStack()
                                        },
                                        onSaveAndContinue = { enteredKey ->
                                            settingsViewModel.completeOnboarding(
                                                apiKey = enteredKey,
                                                onCompleted = navigator::popToHome
                                            )
                                        },
                                        onSkipClick = {
                                            settingsViewModel.completeOnboarding(
                                                apiKey = null,
                                                onCompleted = {
                                                    navController.navigate(Routes.HOME) {
                                                        popUpTo(Routes.ONBOARDING_WELCOME) { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            )
                                        }
                                    )
                                } else {
                                    OnboardingApiKeyScreen(
                                        initialApiKey = savedApiKey,
                                        saveError = apiKeySaveError,
                                        onClearSaveError = settingsViewModel::clearSavedFeedback,
                                        onBackClick = {
                                            settingsViewModel.clearSavedFeedback()
                                            navigator.popBackStack()
                                        },
                                        onSaveAndContinue = { enteredKey ->
                                            settingsViewModel.completeOnboarding(
                                                apiKey = enteredKey,
                                                onCompleted = navigator::finishOnboardingToCreate
                                            )
                                        },
                                        onSkipClick = {
                                            settingsViewModel.completeOnboarding(
                                                apiKey = null,
                                                onCompleted = navigator::finishOnboardingToCreate
                                            )
                                        }
                                    )
                                }
                            }

                            composable(Routes.HOME) {
                                val homeViewModel: HomeViewModel = viewModel(
                                    factory = HomeViewModel.Factory(
                                        readingRepository = readingRepository,
                                        sampleArticleSeeder = sampleArticleSeeder,
                                        settingsDataStore = settingsDataStore,
                                        quizBonusEventsFlow = studyTimeRecorder.latestQuizBonusEvent,
                                        onConsumeQuizBonus = studyTimeRecorder::consumeQuizBonusEvent,
                                        adminRepository = adminRepository,
                                        leaderboardRepository = leaderboardRepository
                                    )
                                )
                                val leaderboardViewModel: LeaderboardViewModel = viewModel(
                                    viewModelStoreOwner = activityViewModelStoreOwner,
                                    factory = LeaderboardViewModel.Factory(applicationContext)
                                )
                                val leaderboardUiState by leaderboardViewModel.uiState.collectAsStateWithLifecycle()
                                val examManifest by examRepository.manifestFlow.collectAsStateWithLifecycle()
                                val examPersistenceState by examRepository.persistenceState.collectAsStateWithLifecycle()
                                LaunchedEffect(examRepository) {
                                    examRepository.loadManifest()
                                    examRepository.ensurePersistenceLoaded()
                                }
                                val reminderPrefs by settingsViewModel.reminderPreferencesOrNull.collectAsStateWithLifecycle()
                                val homeContext = LocalContext.current
                                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                                    contract = ActivityResultContracts.RequestPermission()
                                ) { granted ->
                                    if (granted) {
                                        settingsViewModel.syncReminders()
                                    }
                                }
                                LaunchedEffect(
                                    reminderPrefs?.enabled,
                                    reminderPrefs?.hasRequestedPermission
                                ) {
                                    if (isTvDevice) return@LaunchedEffect
                                    val loaded = reminderPrefs ?: return@LaunchedEffect
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        loaded.enabled &&
                                        !loaded.hasRequestedPermission &&
                                        !com.example.notifications.NotificationHelper.hasRuntimeNotificationPermission(homeContext)
                                    ) {
                                        settingsViewModel.markNotificationPermissionRequested()
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                val onReadingClick = remember(navigator) {
                                    { reading: com.example.domain.model.ReadingSummary ->
                                        navigator.openArticleSmart(reading)
                                    }
                                }
                                if (isTvDevice) {
                                    TvHomeScreen(
                                        viewModel = homeViewModel,
                                        onReadingClick = onReadingClick,
                                        onCreateClick = navigator::openCreateFromHome,
                                        onSavedClick = navigator::openSavedFromHome,
                                        onFlashcardsClick = navigator::openFlashcardReview,
                                        onHistoryClick = navigator::openHistoryFromHome,
                                        onSettingsClick = navigator::openSettingsFromHome,
                                        onCookieJarClick = navigator::openCookieJarFromHome,
                                        onLeaderboardClick = navigator::openLeaderboardFromHome,
                                        examManifest = examManifest,
                                        examPersistenceState = examPersistenceState,
                                        onStartExam = { examId, mode, restart ->
                                            navigator.openExamSession(examId, mode, restart)
                                        },
                                        onOpenExamAttempt = { examId, attemptId ->
                                            navigator.openExamResults(examId, attemptId, replaceCurrent = false)
                                        },
                                        dueFlashcardCount = dueFlashcardCount
                                    )
                                } else {
                                    HomeScreen(
                                        viewModel = homeViewModel,
                                        onReadingClick = onReadingClick,
                                        onCreateClick = navigator::openCreateFromHome,
                                        onSavedClick = navigator::openSavedFromHome,
                                        onHistoryClick = navigator::openHistoryFromHome,
                                        onSettingsClick = navigator::openSettingsFromHome,
                                        onCookieJarClick = navigator::openCookieJarFromHome,
                                        onLeaderboardClick = navigator::openLeaderboardFromHome,
                                        onAdminClick = navigator::openAdminPanel,
                                        onOpenQueuedArticle = navigator::openReader,
                                        isLeaderboardSignedIn = leaderboardUiState.currentUser != null,
                                        isLeaderboardAuthInProgress = leaderboardUiState.isAuthInProgress,
                                        onLeaderboardSignInClick = leaderboardViewModel::signIn,
                                        examManifest = examManifest,
                                        examPersistenceState = examPersistenceState,
                                        onStartExam = { examId, mode, restart ->
                                            navigator.openExamSession(examId, mode, restart)
                                        },
                                        onOpenExamAttempt = { examId, attemptId ->
                                            navigator.openExamResults(examId, attemptId, replaceCurrent = false)
                                        },
                                        dueFlashcardCount = dueFlashcardCount,
                                        openToReadTabSignal = openToReadTabSignal
                                    )
                                }
                            }

                            composable(
                                route = Routes.ADMIN_PANEL,
                                enterTransition = { com.example.ui.navigation.ReedNavTransitions.modalEnter(navReducedMotion) },
                                exitTransition = { com.example.ui.navigation.ReedNavTransitions.modalExit(navReducedMotion) },
                                popEnterTransition = { com.example.ui.navigation.ReedNavTransitions.modalPopEnter(navReducedMotion) },
                                popExitTransition = { com.example.ui.navigation.ReedNavTransitions.modalPopExit(navReducedMotion) }
                            ) {
                                if (!isAdmin) {
                                    LaunchedEffect(isAdmin) {
                                        if (!isAdmin) {
                                            navController.popBackStack()
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ReedTheme.colors.background)
                                    )
                                } else {
                                    val adminViewModel: AdminViewModel = viewModel(
                                        factory = AdminViewModel.Factory(applicationContext)
                                    )
                                    AdminPanelScreen(
                                        viewModel = adminViewModel,
                                        onBackClick = navigator::popBackStack
                                    )
                                }
                            }

                        composable(
                            route = Routes.COOKIE_JAR,
                            enterTransition = { com.example.ui.navigation.ReedNavTransitions.modalEnter(navReducedMotion) },
                            exitTransition = { com.example.ui.navigation.ReedNavTransitions.modalExit(navReducedMotion) },
                            popEnterTransition = { com.example.ui.navigation.ReedNavTransitions.modalPopEnter(navReducedMotion) },
                            popExitTransition = { com.example.ui.navigation.ReedNavTransitions.modalPopExit(navReducedMotion) }
                        ) {
                            val cookieJarViewModel: CookieJarViewModel = viewModel(
                                factory = CookieJarViewModel.Factory(
                                    readingRepository = readingRepository,
                                    weeklyTargetFlow = settingsDataStore.weeklyCookieTargetFlow
                                )
                            )
                            if (isTvDevice) {
                                TvCookieJarScreen(
                                    viewModel = cookieJarViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onSettingsClick = navigator::openSettings,
                                    showLeaderboardButton = leaderboardEnabled,
                                    onLeaderboardClick = navigator::openLeaderboard
                                )
                            } else {
                                BunnysCookieJarScreen(
                                    viewModel = cookieJarViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onSettingsClick = navigator::openSettings,
                                    showLeaderboardButton = leaderboardEnabled,
                                    onLeaderboardClick = navigator::openLeaderboard
                                )
                            }
                        }

                        composable(Routes.LEADERBOARD) {
                            val leaderboardViewModel: LeaderboardViewModel = viewModel(
                                viewModelStoreOwner = activityViewModelStoreOwner,
                                factory = LeaderboardViewModel.Factory(applicationContext)
                            )
                            if (isTvDevice) {
                                TvLeaderboardScreen(
                                    viewModel = leaderboardViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onMyProfileClick = {
                                        navigator.openLeaderboardProfile(Routes.LEADERBOARD_PROFILE_SELF_UID)
                                    },
                                    onProfileClick = { uid ->
                                        navigator.openLeaderboardProfile(uid)
                                    }
                                )
                            } else {
                                LeaderboardScreen(
                                    viewModel = leaderboardViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onMyProfileClick = {
                                        navigator.openLeaderboardProfile(Routes.LEADERBOARD_PROFILE_SELF_UID)
                                    },
                                    onReadToFeedClick = navigator::popToHome
                                )
                            }
                        }

                        composable(
                            route = Routes.LEADERBOARD_PROFILE,
                            arguments = listOf(
                                navArgument("uid") {
                                    type = NavType.StringType
                                    defaultValue = Routes.LEADERBOARD_PROFILE_SELF_UID
                                }
                            )
                        ) { backStackEntry ->
                            val leaderboardViewModel: LeaderboardViewModel = viewModel(
                                viewModelStoreOwner = activityViewModelStoreOwner,
                                factory = LeaderboardViewModel.Factory(applicationContext)
                            )
                            val rawUid = backStackEntry.arguments?.getString("uid").orEmpty()
                            val targetUid = rawUid.takeUnless {
                                it.isBlank() || it == Routes.LEADERBOARD_PROFILE_SELF_UID
                            }
                            if (isTvDevice) {
                                TvLeaderboardProfileScreen(
                                    viewModel = leaderboardViewModel,
                                    targetUid = targetUid,
                                    onBackClick = navigator::popBackStack
                                )
                            } else {
                                LeaderboardProfileScreen(
                                    viewModel = leaderboardViewModel,
                                    targetUid = targetUid,
                                    onBackClick = navigator::popBackStack
                                )
                            }
                        }

                        composable(
                            route = Routes.CREATE_READING,
                            enterTransition = { com.example.ui.navigation.ReedNavTransitions.modalEnter(navReducedMotion) },
                            exitTransition = { com.example.ui.navigation.ReedNavTransitions.modalExit(navReducedMotion) },
                            popEnterTransition = { com.example.ui.navigation.ReedNavTransitions.modalPopEnter(navReducedMotion) },
                            popExitTransition = { com.example.ui.navigation.ReedNavTransitions.modalPopExit(navReducedMotion) }
                        ) {
                            val appCtx = applicationContext
                            val meteredCheck = remember(appCtx) {
                                {
                                    val cm = appCtx.getSystemService(android.net.ConnectivityManager::class.java)
                                    cm?.isActiveNetworkMetered == true
                                }
                            }
                            val createReadingViewModel: CreateReadingViewModel = viewModel(
                                factory = CreateReadingViewModel.Factory(
                                    readingRepository = readingRepository,
                                    apiKeyFlow = settingsDataStore.apiKeyFlow,
                                    isMeteredConnection = meteredCheck
                                )
                            )
                            if (isTvDevice) {
                                TvCreateReadingScreen(
                                    viewModel = createReadingViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onGeneratedSuccess = navigator::openReaderFromCreate,
                                    onNavigateToSettings = navigator::openSettings
                                )
                            } else {
                                CreateReadingScreen(
                                    viewModel = createReadingViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onGeneratedSuccess = navigator::openReaderFromCreate,
                                    onNavigateToSettings = navigator::openSettings
                                )
                            }
                        }

                        composable(
                            route = Routes.READER,
                            arguments = listOf(navArgument("readingId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            com.example.ui.navigation.SlidingSheetEdge(scope = this) {
                            val readingId = backStackEntry.arguments?.getString("readingId").orEmpty()
                            val readerViewModel: ReaderViewModel = viewModel(
                                key = readingId,
                                factory = ReaderViewModel.Factory(
                                    readingId = readingId,
                                    readingRepository = readingRepository,
                                    vocabularyRepository = vocabularyRepository,
                                    onReadingActivity = { reminderScheduler.recordReadingActivity() },
                                    flashcardRepository = flashcardRepository
                                )
                            )
                            val onCompleteSession = remember(navigator, readingId) {
                                { navigator.openSessionReview(readingId) }
                            }
                            if (isTvDevice) {
                                TvReaderQuizScreen(
                                    viewModel = readerViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onCompleteSession = onCompleteSession,
                                    onFlushStudySeconds = { seconds ->
                                        studyTimeRecorder.recordStudySecondsAsync(seconds, readingId)
                                    },
                                    onQuizSubmitted = studyTimeRecorder::recordQuizCompletionAsync,
                                    readerTextSize = readerTextSize,
                                    onReaderTextSizeChange = settingsViewModel::setReaderTextSize,
                                    initialSessionSeconds = remember(readingId) {
                                        studyTimeRecorder.getArticleSessionSeconds(readingId)
                                    }
                                )
                            } else {
                                ReaderQuizScreen(
                                    viewModel = readerViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onCompleteSession = onCompleteSession,
                                    onFlushStudySeconds = { seconds ->
                                        studyTimeRecorder.recordStudySecondsAsync(seconds, readingId)
                                    },
                                    onQuizSubmitted = studyTimeRecorder::recordQuizCompletionAsync,
                                    readerTextSize = readerTextSize,
                                    onReaderTextSizeChange = settingsViewModel::setReaderTextSize,
                                    initialSessionSeconds = remember(readingId) {
                                        studyTimeRecorder.getArticleSessionSeconds(readingId)
                                    }
                                )
                            }
                            }
                        }

                        composable(
                            route = Routes.SESSION_REVIEW,
                            arguments = listOf(navArgument("readingId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val readingId = backStackEntry.arguments?.getString("readingId").orEmpty()
                            val geminiApiClient = remember(applicationContext) {
                                TopikDataLocator.provideGeminiApiClient(applicationContext)
                            }
                            val sessionReviewViewModel: SessionReviewViewModel = viewModel(
                                key = "review_$readingId",
                                factory = SessionReviewViewModel.Factory(
                                    readingId = readingId,
                                    readingRepository = readingRepository,
                                    vocabularyRepository = vocabularyRepository,
                                    geminiApiClient = geminiApiClient,
                                    languageFlow = settingsDataStore.languageFlow,
                                    flashcardRepository = flashcardRepository
                                )
                            )
                            val latestBonusEvent by studyTimeRecorder.latestQuizBonusEvent.collectAsStateWithLifecycle()
                            var quizEarnedCookies by remember(readingId) { mutableStateOf<Int?>(null) }
                            var quizBlockedByAntiClicker by remember(readingId) { mutableStateOf(false) }
                            val matchingQuizEvent = latestBonusEvent?.takeIf {
                                it.readingId == readingId
                            }
                            LaunchedEffect(matchingQuizEvent) {
                                if (matchingQuizEvent != null) {
                                    if (matchingQuizEvent.blockedByAntiClicker) {
                                        quizBlockedByAntiClicker = true
                                        quizEarnedCookies = null
                                    } else {
                                        quizBlockedByAntiClicker = false
                                        quizEarnedCookies = matchingQuizEvent.bonusCookies
                                    }
                                }
                            }
                            if (isTvDevice) {
                                TvSessionReviewScreen(
                                    viewModel = sessionReviewViewModel,
                                    onDoneClick = navigator::popToHome,
                                    onFlushReviewWithInteraction = { seconds, hasInteracted ->
                                        studyTimeRecorder.recordReviewSecondsAsync(
                                            readingId = readingId,
                                            seconds = seconds,
                                            hasInteracted = hasInteracted
                                        )
                                    },
                                    onPerfectScoreReviewReady = { correct, total ->
                                        studyTimeRecorder.claimPerfectScoreReviewBonusAsync(
                                            readingId = readingId,
                                            correctCount = correct,
                                            totalQuestions = total
                                        )
                                    },
                                    earnedCookies = quizEarnedCookies,
                                    blockedByAntiClicker = quizBlockedByAntiClicker
                                )
                            } else {
                                FinalExplanationScreen(
                                    viewModel = sessionReviewViewModel,
                                    onDoneClick = navigator::popToHome,
                                    onFlushReviewWithInteraction = { seconds, hasInteracted ->
                                        studyTimeRecorder.recordReviewSecondsAsync(
                                            readingId = readingId,
                                            seconds = seconds,
                                            hasInteracted = hasInteracted
                                        )
                                    },
                                    onPerfectScoreReviewReady = { correct, total ->
                                        studyTimeRecorder.claimPerfectScoreReviewBonusAsync(
                                            readingId = readingId,
                                            correctCount = correct,
                                            totalQuestions = total
                                        )
                                    },
                                    earnedCookies = quizEarnedCookies,
                                    blockedByAntiClicker = quizBlockedByAntiClicker
                                )
                            }
                        }

                        composable(Routes.FLASHCARD_REVIEW) {
                            com.example.ui.navigation.SlidingSheetEdge(scope = this) {
                                val reviewViewModel: com.example.ui.flashcards.FlashcardReviewViewModel = viewModel(
                                    factory = com.example.ui.flashcards.FlashcardReviewViewModel.Factory(
                                        flashcardRepository = flashcardRepository,
                                        settingsDataStore = settingsDataStore
                                    )
                                )
                                if (isTvDevice) {
                                    TvFlashcardReviewScreen(
                                        viewModel = reviewViewModel,
                                        onBackClick = navigator::popBackStack,
                                        onToDictionaryClick = navigator::returnToWordListFromReview
                                    )
                                } else {
                                    com.example.ui.flashcards.FlashcardReviewScreen(
                                        viewModel = reviewViewModel,
                                        onBackClick = navigator::popBackStack,
                                        onToDictionaryClick = navigator::returnToWordListFromReview
                                    )
                                }
                            }
                        }

                        composable(Routes.FLASHCARD_TRIAGE) {
                            com.example.ui.navigation.SlidingSheetEdge(scope = this) {
                                val triageViewModel: com.example.ui.flashcards.FlashcardTriageViewModel = viewModel(
                                    factory = com.example.ui.flashcards.FlashcardTriageViewModel.Factory(
                                        flashcardRepository = flashcardRepository
                                    )
                                )
                                if (isTvDevice) {
                                    TvFlashcardTriageScreen(
                                        viewModel = triageViewModel,
                                        onBackClick = navigator::popBackStack
                                    )
                                } else {
                                    com.example.ui.flashcards.FlashcardTriageScreen(
                                        viewModel = triageViewModel,
                                        onBackClick = navigator::popBackStack
                                    )
                                }
                            }
                        }

                        composable(Routes.SAVED_ARTICLES) {
                            if (isTvDevice) {
                                TvVocabularyScreen(
                                    viewModel = savedVocabularyViewModel,
                                    onBackClick = navigator::popBackStack,
                                    dueFlashcardCount = dueFlashcardCount,
                                    onStudyCardsClick = navigator::openFlashcardReview,
                                    onTriageClick = navigator::openFlashcardTriage
                                )
                            } else {
                                SavedArticlesScreen(
                                    viewModel = savedVocabularyViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onArticleClick = navigator::openArticleVocabulary,
                                    dueFlashcardCount = dueFlashcardCount,
                                    onStudyCardsClick = navigator::openFlashcardReview
                                )
                            }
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
                            if (isTvDevice) {
                                TvArticleVocabularyScreen(
                                    readingId = readingId,
                                    readingTitle = readingTitle,
                                    viewModel = savedVocabularyViewModel,
                                    onBackClick = navigator::popBackStack
                                )
                            } else {
                                ArticleVocabularyScreen(
                                    readingId = readingId,
                                    readingTitle = readingTitle,
                                    viewModel = savedVocabularyViewModel,
                                    onBackClick = navigator::popBackStack
                                )
                            }
                        }

                        composable(Routes.HISTORY) {
                            val onHistoryReadingClick = remember(navigator) {
                                { reading: com.example.domain.model.ReadingSummary ->
                                    navigator.openArticleSmart(reading)
                                }
                            }
                            if (isTvDevice) {
                                TvHistoryScreen(
                                    viewModel = historyViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onReadingClick = onHistoryReadingClick
                                )
                            } else {
                                HistoryScreen(
                                    viewModel = historyViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onReadingClick = onHistoryReadingClick
                                )
                            }
                        }

                        composable(
                            route = Routes.HISTORY_DETAIL,
                            arguments = listOf(navArgument("articleId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            com.example.ui.navigation.SlidingSheetEdge(scope = this) {
                            val articleId = backStackEntry.arguments?.getString("articleId").orEmpty()
                            val geminiApiClient = remember(applicationContext) {
                                TopikDataLocator.provideGeminiApiClient(applicationContext)
                            }
                            val historyDetailViewModel: HistoryDetailViewModel = viewModel(
                                viewModelStoreOwner = backStackEntry,
                                key = "history_detail_$articleId",
                                factory = HistoryDetailViewModel.Factory(
                                    readingId = articleId,
                                    readingRepository = readingRepository,
                                    vocabularyRepository = vocabularyRepository,
                                    geminiApiClient = geminiApiClient,
                                    languageFlow = settingsDataStore.languageFlow,
                                    flashcardRepository = flashcardRepository
                                )
                            )
                            val detailState by historyDetailViewModel.uiState.collectAsStateWithLifecycle()

                            when (val current = detailState) {
                                HistoryDetailUiState.Loading -> {
                                    BackHandler { navigator.popBackStack() }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ReedTheme.colors.background)
                                            .statusBarsPadding()
                                            .navigationBarsPadding(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ReedCircularProgressIndicator(
                                            color = ReedTheme.colors.accentDark,
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }

                                HistoryDetailUiState.NotFound -> {
                                    BackHandler { navigator.popBackStack() }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ReedTheme.colors.background)
                                            .statusBarsPadding()
                                            .navigationBarsPadding()
                                    ) {
                                        ReedIconButton(
                                            onClick = navigator::popBackStack,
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

                                is HistoryDetailUiState.Ready -> {
                                    val targetId = current.reading.id
                                    if (isTvDevice) {
                                        TvHistoryDetailScreen(
                                            reading = current.reading,
                                            questions = current.questions,
                                            selectedAnswers = current.selectedAnswers,
                                            savedVocabulary = current.savedVocabulary,
                                            parsedParagraphs = current.parsedParagraphs,
                                            needsAgent2Analysis = current.needsAgent2Analysis,
                                            isAnalyzing = current.isAnalyzing,
                                            onAnalyzeClick = historyDetailViewModel::runOnDemandAgent2Analysis,
                                            onBackClick = navigator::popBackStack,
                                            onReadAgainClick = { navigator.openReader(targetId) },
                                            onTogglePin = historyDetailViewModel::togglePin,
                                            onDeleteArticle = { deleteLinkedWords ->
                                                historyDetailViewModel.deleteReading(deleteLinkedWords) {
                                                    navigator.popBackStack()
                                                }
                                            }
                                        )
                                    } else {
                                        HistoryDetailScreen(
                                            reading = current.reading,
                                            questions = current.questions,
                                            selectedAnswers = current.selectedAnswers,
                                            savedVocabulary = current.savedVocabulary,
                                            parsedParagraphs = current.parsedParagraphs,
                                            preResolvedHighlightedPhrases = current.resolvedHighlightedPhrases,
                                            needsAgent2Analysis = current.needsAgent2Analysis,
                                            isAnalyzing = current.isAnalyzing,
                                            analysisError = current.analysisError,
                                            onAnalyzeClick = historyDetailViewModel::runOnDemandAgent2Analysis,
                                            onBackClick = navigator::popBackStack,
                                            onReadAgainClick = { navigator.openReader(targetId) },
                                            onEditVocabulary = historyDetailViewModel::updateVocabularyItem,
                                            onFlushReviewWithInteraction = { seconds, hasInteracted ->
                                                studyTimeRecorder.recordReviewSecondsAsync(
                                                    readingId = targetId,
                                                    seconds = seconds,
                                                    hasInteracted = hasInteracted
                                                )
                                            },
                                            onPerfectScoreReviewReady = { correct, total ->
                                                studyTimeRecorder.claimPerfectScoreReviewBonusAsync(
                                                    readingId = targetId,
                                                    correctCount = correct,
                                                    totalQuestions = total
                                                )
                                            },
                                            onTogglePin = historyDetailViewModel::togglePin,
                                            onDeleteArticle = { deleteLinkedWords ->
                                                historyDetailViewModel.deleteReading(deleteLinkedWords) {
                                                    navigator.popBackStack()
                                                }
                                            },
                                            onSaveQuestionWord = historyDetailViewModel::saveWordFromQuestion
                                        )
                                    }
                                }
                            }
                            }
                        }

                        composable(Routes.SETTINGS) {
                            val leaderboardViewModel: LeaderboardViewModel = viewModel(
                                viewModelStoreOwner = activityViewModelStoreOwner,
                                factory = LeaderboardViewModel.Factory(applicationContext)
                            )
                            val leaderboardUiState by leaderboardViewModel.uiState.collectAsStateWithLifecycle()
                            if (isTvDevice) {
                                TvSettingsScreen(
                                    viewModel = settingsViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onAboutClick = navigator::openAbout,
                                    isLeaderboardSignedIn = leaderboardUiState.currentUser != null,
                                    onLeaderboardSignInClick = leaderboardViewModel::signIn,
                                    onLeaderboardSignOutClick = leaderboardViewModel::signOut
                                )
                            } else {
                                SettingsScreen(
                                    viewModel = settingsViewModel,
                                    onBackClick = navigator::popBackStack,
                                    onAboutClick = navigator::openAbout,
                                    leaderboardAuthUser = leaderboardUiState.currentUser,
                                    isLeaderboardAuthInProgress = leaderboardUiState.isAuthInProgress,
                                    leaderboardNotice = leaderboardUiState.notice,
                                    leaderboardNoticeDetail = leaderboardUiState.noticeDetail,
                                    onLeaderboardSignInClick = leaderboardViewModel::signIn,
                                    onLeaderboardSwitchAccountClick = leaderboardViewModel::switchAccount,
                                    onLeaderboardSignOutClick = leaderboardViewModel::signOut,
                                    onDismissLeaderboardNotice = leaderboardViewModel::dismissNotice
                                )
                            }
                        }

                        composable(Routes.ABOUT) {
                            if (isTvDevice) {
                                TvAboutScreen(onBackClick = navigator::popBackStack)
                            } else {
                                AboutScreen(
                                    onBackClick = navigator::popBackStack
                                )
                            }
                        }

                        composable(
                            route = Routes.EXAM_SESSION,
                            arguments = listOf(
                                navArgument("examId") { type = NavType.StringType },
                                navArgument("mode") {
                                    type = NavType.StringType
                                    defaultValue = com.example.domain.model.ExamMode.TIMED_EXAM.name
                                },
                                navArgument("restart") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                }
                            )
                        ) { backStackEntry ->
                            com.example.ui.navigation.SlidingSheetEdge(scope = this) {
                                val examId = backStackEntry.arguments?.getString("examId").orEmpty()
                                val mode = com.example.domain.model.ExamMode.fromRouteValue(
                                    backStackEntry.arguments?.getString("mode")
                                )
                                val restart = backStackEntry.arguments?.getBoolean("restart") ?: false
                                val sessionVm: com.example.ui.exam.ExamSessionViewModel = viewModel(
                                    key = "exam_${examId}_${mode.name}_$restart",
                                    factory = com.example.ui.exam.ExamSessionViewModel.Factory(
                                        examId = examId,
                                        requestedMode = mode,
                                        restartSession = restart,
                                        examRepository = examRepository
                                    )
                                )
                                if (isTvDevice) {
                                    TvExamSessionScreen(
                                        viewModel = sessionVm,
                                        onExitToHome = navigator::popBackStack,
                                        onExamSubmitted = { attempt ->
                                            lifecycleScope.launch(Dispatchers.IO) {
                                                reminderScheduler.markCompletedForToday()
                                            }
                                            navigator.openExamResults(
                                                examId = attempt.examId,
                                                attemptId = attempt.attemptId,
                                                replaceCurrent = true
                                            )
                                        }
                                    )
                                } else {
                                    com.example.ui.exam.ExamSessionScreen(
                                        viewModel = sessionVm,
                                        onExitToHome = navigator::popBackStack,
                                        onExamSubmitted = { attempt ->
                                            lifecycleScope.launch(Dispatchers.IO) {
                                                reminderScheduler.markCompletedForToday()
                                            }
                                            navigator.openExamResults(
                                                examId = attempt.examId,
                                                attemptId = attempt.attemptId,
                                                replaceCurrent = true
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        composable(
                            route = Routes.EXAM_RESULTS,
                            arguments = listOf(
                                navArgument("examId") { type = NavType.StringType },
                                navArgument("attemptId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                }
                            )
                        ) { backStackEntry ->
                            com.example.ui.navigation.SlidingSheetEdge(scope = this) {
                                val examId = backStackEntry.arguments?.getString("examId").orEmpty()
                                val attemptId = backStackEntry.arguments?.getString("attemptId").orEmpty()
                                val resultsVm: com.example.ui.exam.ExamResultsViewModel = viewModel(
                                    key = "exam_results_${examId}_$attemptId",
                                    factory = com.example.ui.exam.ExamResultsViewModel.Factory(
                                        examId = examId,
                                        attemptId = attemptId,
                                        examRepository = examRepository
                                    )
                                )
                                if (isTvDevice) {
                                    TvExamResultsScreen(
                                        viewModel = resultsVm,
                                        onBackClick = navigator::popBackStack
                                    )
                                } else {
                                    com.example.ui.exam.ExamResultsScreen(
                                        viewModel = resultsVm,
                                        onBackClick = navigator::popBackStack
                                    )
                                }
                            }
                        }
                            }

                            if (
                                !isTvDevice &&
                                LocalWinterSnowEnabled.current &&
                                !reducedMotion &&
                                appTheme == AppTheme.WARM_CHARCOAL
                            ) {
                                WinterSnowOverlay(navController = navController)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ReadToFeedWidgetContract.destinationFromIntent(intent)?.let { destination ->
            pendingWidgetDestination.value = destination
        }
        extractNotificationDeepLink(intent)?.let { link ->
            pendingNotificationDeepLink.value = link
        }
    }

    private fun extractNotificationDeepLink(intent: Intent?): NotificationDeepLink? {
        intent ?: return null
        val helper = com.example.notifications.NotificationHelper
        if (intent.getBooleanExtra(helper.EXTRA_OPEN_FLASHCARDS, false)) {
            return NotificationDeepLink.OpenFlashcards
        }
        val openToReadTab = intent.getStringExtra(helper.EXTRA_OPEN_HOME_TAB) == helper.EXTRA_OPEN_HOME_TAB_TO_READ
        val readingId = intent.getStringExtra(helper.EXTRA_OPEN_READING_ID)?.trim().orEmpty()
        if (readingId.isNotEmpty()) {
            return NotificationDeepLink.OpenReading(
                readingId = readingId,
                fallbackToReadTab = openToReadTab
            )
        }
        if (intent.getBooleanExtra(helper.EXTRA_OPEN_HOME, false) || openToReadTab) {
            return NotificationDeepLink.OpenHome(openToReadTab = openToReadTab)
        }
        return null
    }

    override fun onStart() {
        super.onStart()
        com.example.notifications.NotificationHelper.onAppStarted()
        ReadToFeedWidgetUpdater.refreshAllAsync(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            TopikDataLocator.provideReminderScheduler(applicationContext)
                .syncScheduleAfterSystemEvent(forceReschedule = false)
        }
    }

    override fun onStop() {
        com.example.notifications.NotificationHelper.onAppStopped()
        super.onStop()
    }
}

@androidx.compose.runtime.Composable
private fun WinterSnowOverlay(navController: androidx.navigation.NavHostController) {
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route
    val isSnowSuppressedRoute = currentRoute != null && (
        currentRoute == Routes.READER ||
            currentRoute == Routes.SESSION_REVIEW ||
            currentRoute == Routes.HISTORY_DETAIL ||
            currentRoute == Routes.SAVED_ARTICLES ||
            currentRoute == Routes.ARTICLE_VOCABULARY ||
            currentRoute == Routes.CREATE_READING ||
            currentRoute == Routes.COOKIE_JAR ||
            currentRoute == Routes.LEADERBOARD ||
            currentRoute == Routes.LEADERBOARD_PROFILE ||
            currentRoute == Routes.ADMIN_PANEL ||
            currentRoute == Routes.EXAM_SESSION ||
            currentRoute == Routes.EXAM_RESULTS ||
            currentRoute == Routes.FLASHCARD_REVIEW ||
            currentRoute == Routes.FLASHCARD_TRIAGE ||
            currentRoute.startsWith("reader_screen/") ||
            currentRoute.startsWith("session_review/") ||
            currentRoute.startsWith("history_detail/") ||
            currentRoute.startsWith("saved_articles") ||
            currentRoute.startsWith("article_vocabulary/") ||
            currentRoute.startsWith("cookie_jar") ||
            currentRoute.startsWith("leaderboard_profile_screen/") ||
            currentRoute.startsWith("exam_session/") ||
            currentRoute.startsWith("exam_results/")
        )
    if (!isSnowSuppressedRoute) {
        WinterSnowLayer(modifier = Modifier.fillMaxSize())
    }
}
