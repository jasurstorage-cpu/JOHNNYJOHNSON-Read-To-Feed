package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.data.backup.BackupManager
import com.example.data.exam.ExamRepository
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.SampleArticleSeeder
import com.example.data.local.StudyTimeRecorder
import com.example.data.local.TopikDatabase
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.firebase.AdminRepository
import com.example.data.remote.firebase.LeaderboardAuthManager
import com.example.data.remote.firebase.LeaderboardRepository
import com.example.data.repository.FlashcardRepository
import com.example.data.repository.ReadingRepositoryImpl
import com.example.data.repository.VocabularyRepositoryImpl
import com.example.domain.flashcards.FlashcardScheduler
import com.example.domain.flashcards.Fsrs7Scheduler
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyRepository
import com.example.notifications.ReminderScheduler
import com.example.ui.common.LocalDayUtil

/**
 * Clean Service Locator and dependency container for the Data and Domain layers.
 * Provides singleton instances for TopikDatabase, GeminiApiClient, and Repositories.
 */
object TopikDataLocator {

    @Volatile
    private var database: TopikDatabase? = null

    @Volatile
    private var geminiApiClient: GeminiApiClient? = null

    @Volatile
    private var readingRepository: ReadingRepository? = null

    @Volatile
    private var vocabularyRepository: VocabularyRepository? = null

    @Volatile
    private var settingsDataStore: ApiKeyDataStore? = null

    @Volatile
    private var reminderScheduler: ReminderScheduler? = null

    @Volatile
    private var sampleArticleSeeder: SampleArticleSeeder? = null

    @Volatile
    private var studyTimeRecorder: StudyTimeRecorder? = null

    @Volatile
    private var backupManager: BackupManager? = null

    @Volatile
    private var leaderboardAuthManager: LeaderboardAuthManager? = null

    @Volatile
    private var leaderboardRepository: LeaderboardRepository? = null

    @Volatile
    private var adminRepository: AdminRepository? = null

    @Volatile
    private var examRepository: ExamRepository? = null

    @Volatile
    private var flashcardScheduler: FlashcardScheduler? = null

    @Volatile
    private var flashcardRepository: FlashcardRepository? = null

    fun provideDatabase(context: Context): TopikDatabase {
        return database ?: synchronized(this) {
            database ?: TopikDatabase.getInstance(context).also { database = it }
        }
    }

    fun provideSettingsDataStore(context: Context): ApiKeyDataStore {
        return settingsDataStore ?: synchronized(this) {
            settingsDataStore ?: ApiKeyDataStore(context.applicationContext)
                .also { settingsDataStore = it }
        }
    }

    fun provideReminderScheduler(context: Context): ReminderScheduler {
        return reminderScheduler ?: synchronized(this) {
            val appCtx = context.applicationContext
            val db = provideDatabase(appCtx)
            reminderScheduler ?: ReminderScheduler(
                context = appCtx,
                dataStore = provideSettingsDataStore(appCtx),
                studyStatsDao = db.studyStatsDao(),
                flashcardDao = db.flashcardDao(),
                flashcardRepository = provideFlashcardRepository(appCtx),
                userProgressDao = db.userProgressDao(),
                readingDao = db.readingDao()
            ).also { reminderScheduler = it }
        }
    }

    fun provideSampleArticleSeeder(context: Context): SampleArticleSeeder {
        return sampleArticleSeeder ?: synchronized(this) {
            val appCtx = context.applicationContext
            sampleArticleSeeder ?: SampleArticleSeeder(
                database = provideDatabase(appCtx),
                dataStore = provideSettingsDataStore(appCtx)
            ).also { sampleArticleSeeder = it }
        }
    }

    fun provideGeminiApiClient(context: Context): GeminiApiClient {
        return geminiApiClient ?: synchronized(this) {
            geminiApiClient ?: GeminiApiClient(
                apiKeyDataStore = provideSettingsDataStore(context)
            ).also { geminiApiClient = it }
        }
    }

    fun provideReadingRepository(context: Context): ReadingRepository {
        return readingRepository ?: synchronized(this) {
            val appCtx = context.applicationContext
            val db = provideDatabase(appCtx)
            val client = provideGeminiApiClient(appCtx)
            readingRepository ?: ReadingRepositoryImpl(
                readingDao = db.readingDao(),
                questionDao = db.questionDao(),
                userProgressDao = db.userProgressDao(),
                vocabularyDao = db.vocabularyDao(),
                geminiApiClient = client,
                studyStatsDao = db.studyStatsDao(),
                runInTransaction = { block -> db.withTransaction { block() } },
                onStudyStatsUpdated = {
                    com.example.widget.ReadToFeedWidgetUpdater.refreshAllAsync(appCtx)
                },
                onReadingGenerated = { reading ->
                    provideReminderScheduler(appCtx).notifyOfflineArticleReady(
                        readingId = reading.id,
                        articleTitle = reading.title.ifBlank { reading.topic }
                    )
                },
                onReadingDeleted = { deletedReadingId, deleteLinkedWords ->
                    if (deleteLinkedWords) {
                        provideFlashcardRepository(appCtx).pruneDeletedReadingReference(deletedReadingId)
                    }
                }
            ).also { readingRepository = it }
        }
    }

    fun provideStudyTimeRecorder(context: Context): StudyTimeRecorder {
        return studyTimeRecorder ?: synchronized(this) {
            val appCtx = context.applicationContext
            studyTimeRecorder ?: StudyTimeRecorder(
                readingRepository = provideReadingRepository(appCtx),
                onCookiesAwarded = { provideLeaderboardRepository(appCtx).syncQuietly() },
                onLegitimateBonusCookiesAwarded = { bonusCookies, timestampMillis ->
                    val todayIso = LocalDayUtil.studyDayDateString(timestampMillis)
                    val eventConfig = provideAdminRepository(appCtx).appConfigFlow.value.newYearEvent
                    if (eventConfig.isWithinEventWindow(todayIso)) {
                        provideSettingsDataStore(appCtx).incrementNewYearEventCookies(bonusCookies)
                    }
                },
                onTodayProgressRecorded = { timestampMillis ->
                    provideReminderScheduler(appCtx).checkAndAutoStopIfThresholdReached(timestampMillis)
                },
                onSessionCompleted = { timestampMillis ->
                    provideReminderScheduler(appCtx).markCompletedForToday(timestampMillis)
                }
            ).also { studyTimeRecorder = it }
        }
    }

    fun provideVocabularyRepository(context: Context): VocabularyRepository {
        return vocabularyRepository ?: synchronized(this) {
            val db = provideDatabase(context)
            vocabularyRepository ?: VocabularyRepositoryImpl(
                vocabularyDao = db.vocabularyDao()
            ).also { vocabularyRepository = it }
        }
    }

    fun provideBackupManager(context: Context): BackupManager {
        return backupManager ?: synchronized(this) {
            val appCtx = context.applicationContext
            backupManager ?: BackupManager(
                database = provideDatabase(appCtx),
                dataStore = provideSettingsDataStore(appCtx)
            ).also { backupManager = it }
        }
    }

    fun provideLeaderboardAuthManager(context: Context): LeaderboardAuthManager {
        return leaderboardAuthManager ?: synchronized(this) {
            val appCtx = context.applicationContext
            leaderboardAuthManager ?: LeaderboardAuthManager(
                context = appCtx,
                dataStore = provideSettingsDataStore(appCtx)
            ).also { leaderboardAuthManager = it }
        }
    }

    fun provideLeaderboardRepository(context: Context): LeaderboardRepository {
        return leaderboardRepository ?: synchronized(this) {
            val appCtx = context.applicationContext
            leaderboardRepository ?: LeaderboardRepository(
                context = appCtx,
                studyStatsDao = provideDatabase(appCtx).studyStatsDao(),
                dataStore = provideSettingsDataStore(appCtx),
                authManager = provideLeaderboardAuthManager(appCtx)
            ).also { leaderboardRepository = it }
        }
    }

    fun provideAdminRepository(context: Context): AdminRepository {
        return adminRepository ?: synchronized(this) {
            val appCtx = context.applicationContext
            adminRepository ?: AdminRepository(
                context = appCtx,
                authManager = provideLeaderboardAuthManager(appCtx),
                onLeaderboardMutated = { provideLeaderboardRepository(appCtx).clearCache() }
            ).also { adminRepository = it }
        }
    }

    fun provideExamRepository(context: Context): ExamRepository {
        return examRepository ?: synchronized(this) {
            val appCtx = context.applicationContext
            examRepository ?: ExamRepository.fromContext(appCtx).also { examRepository = it }
        }
    }

    fun provideFlashcardScheduler(): FlashcardScheduler {
        return flashcardScheduler ?: synchronized(this) {
            flashcardScheduler ?: Fsrs7Scheduler().also { flashcardScheduler = it }
        }
    }

    fun provideFlashcardRepository(context: Context): FlashcardRepository {
        return flashcardRepository ?: synchronized(this) {
            val appCtx = context.applicationContext
            val db = provideDatabase(appCtx)
            flashcardRepository ?: FlashcardRepository(
                database = db,
                flashcardDao = db.flashcardDao(),
                scheduler = provideFlashcardScheduler()
            ).also { flashcardRepository = it }
        }
    }
}
