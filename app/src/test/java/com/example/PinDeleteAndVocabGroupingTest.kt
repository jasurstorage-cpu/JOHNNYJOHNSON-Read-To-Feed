package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.TopikDatabase
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.data.repository.ReadingRepositoryImpl
import com.example.data.repository.VocabularyRepositoryImpl
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.repository.VocabularyRepository
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.saved.SavedArticleFilter
import com.example.ui.saved.SavedArticlesScreen
import com.example.ui.saved.SavedVocabViewMode
import com.example.ui.saved.SavedVocabularyViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinDeleteAndVocabGroupingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `MIGRATION_8_9 adds isPinned column defaulting to 0 and creates index`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_8_9_test_${System.nanoTime()}.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(8) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `readings` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `topic` TEXT NOT NULL,
                        `level` TEXT NOT NULL,
                        `passage` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `quizBonusClaimed` INTEGER NOT NULL DEFAULT 0,
                        `studySeconds` INTEGER NOT NULL DEFAULT 0,
                        `reviewBonusClaimed` INTEGER NOT NULL DEFAULT 0,
                        `reviewActiveSeconds` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `readings` (`id`, `title`, `topic`, `level`, `passage`, `createdAt`)
                    VALUES ('r-v8', '기존 기사', '문화', 'TOPIK 4', '본문', 5000)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        try {
            val db = helper.writableDatabase
            TopikDatabase.MIGRATION_8_9.migrate(db)
            db.query("SELECT id, title, isPinned FROM readings WHERE id = 'r-v8'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("r-v8", cursor.getString(0))
                assertEquals("기존 기사", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
            }
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_readings_isPinned_createdAt'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `ReadingDao pin sorting and delete options preserve study stats and handle vocabulary`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val readingDao = db.readingDao()
            val statsDao = db.studyStatsDao()
            val vocabDao = db.vocabularyDao()

            statsDao.upsert(
                StudyStatsEntity(
                    id = 1,
                    totalStudySeconds = 900L,
                    totalCookies = 42,
                    weeklyCookies = 18,
                    articlesReadCount = 3,
                    currentStreakDays = 4,
                    bestStreakDays = 6,
                    updatedAt = 1_000L
                )
            )

            val olderId = "r-older"
            val newerId = "r-newer"
            readingDao.insertReadings(
                listOf(
                    ReadingEntity(
                        id = olderId,
                        title = "Older Article",
                        topic = "History",
                        level = TopikLevel.LEVEL_3.displayName,
                        passage = "P1",
                        createdAt = 1_000L
                    ),
                    ReadingEntity(
                        id = newerId,
                        title = "Newer Article",
                        topic = "Science",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "P2",
                        createdAt = 2_000L
                    )
                )
            )

            db.questionDao().insertQuestions(
                listOf(
                    QuestionEntity(
                        id = "q-1",
                        readingId = olderId,
                        type = TopikQuestionType.MAIN_IDEA.name,
                        text = "Q1",
                        options = listOf("a", "b", "c", "d"),
                        correctAnswer = 0,
                        explanation = "E",
                        evidence = "V"
                    )
                )
            )
            db.userProgressDao().insertOrUpdateProgress(
                UserProgressEntity(
                    readingId = olderId,
                    answers = mapOf("q-1" to 0),
                    score = 1,
                    completedAt = 1_500L
                )
            )
            vocabDao.insertAll(
                listOf(
                    VocabularyEntity(
                        id = "v-keep",
                        word = "역사",
                        translation = "history",
                        transcription = "yeoksa",
                        example = "",
                        exampleTranslation = "",
                        translationStatus = TranslationStatus.Translated.name,
                        learningStatus = LearningStatus.NotStarted.name,
                        exportStatus = ExportStatus.NeedsExport.name,
                        sourceReadingId = olderId,
                        createdAt = 1_100L,
                        updatedAt = 1_100L
                    ),
                    VocabularyEntity(
                        id = "v-del",
                        word = "과학",
                        translation = "science",
                        transcription = "gwahak",
                        example = "",
                        exampleTranslation = "",
                        translationStatus = TranslationStatus.Translated.name,
                        learningStatus = LearningStatus.NotStarted.name,
                        exportStatus = ExportStatus.NeedsExport.name,
                        sourceReadingId = newerId,
                        createdAt = 2_100L,
                        updatedAt = 2_100L
                    )
                )
            )

            // Pin older article -> sorts ahead of newer article
            readingDao.setPinned(olderId, true)
            val orderedIds = readingDao.getReadingSummaries(10).first().map { it.id }
            assertEquals(listOf(olderId, newerId), orderedIds)

            // Delete older article keeping linked words
            readingDao.deleteReadingWithOptions(olderId, deleteLinkedWords = false)
            assertNull(readingDao.getReadingWithQuestions(olderId).first())
            val keptWord = vocabDao.getAllVocabulary().first().firstOrNull { it.id == "v-keep" }
            assertNotNull(keptWord)
            assertNull(keptWord?.sourceReadingId)

            // Delete newer article ALSO deleting linked words
            readingDao.deleteReadingWithOptions(newerId, deleteLinkedWords = true)
            assertNull(readingDao.getReadingWithQuestions(newerId).first())
            assertFalse(vocabDao.getAllVocabulary().first().any { it.id == "v-del" })

            // Verify study_stats untouched
            val stats = statsDao.getStats()
            assertNotNull(stats)
            assertEquals(42, stats?.totalCookies)
            assertEquals(18, stats?.weeklyCookies)
            assertEquals(4, stats?.currentStreakDays)
            assertEquals(3, stats?.articlesReadCount)
        } finally {
            db.close()
        }
    }

    @Test
    fun `BackupManager round-trips isPinned and defaults legacy backups without isPinned to false`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val backupManager = TopikDataLocator.provideBackupManager(context)
        val now = System.currentTimeMillis()
        val pinnedId = "backup-pinned-$now"

        db.readingDao().insertReading(
            ReadingEntity(
                id = pinnedId,
                title = "Pinned Export Article",
                topic = "Culture",
                level = TopikLevel.LEVEL_4.displayName,
                passage = "본문",
                createdAt = now,
                isPinned = true
            )
        )

        val jsonText = backupManager.exportToJson(now).getOrThrow()
        assertTrue(jsonText.contains("\"isPinned\":true"))

        // Remove reading then restore from exported JSON -> isPinned preserved
        db.readingDao().deleteReadingById(pinnedId)
        assertNull(db.readingDao().getReadingWithQuestions(pinnedId).first())
        val payload = backupManager.parseAndValidate(jsonText).getOrThrow()
        assertTrue(backupManager.restoreFromPayload(payload, now).isSuccess)
        val restored = db.readingDao().getReadingWithQuestions(pinnedId).first()
        assertEquals(true, restored?.reading?.isPinned)

        // Import legacy JSON without isPinned -> defaults to false
        val legacyId = "backup-legacy-$now"
        val legacyJson = """
            {
              "backupVersion": 1,
              "backupId": "legacy-bk-$now",
              "exportedAt": ${now + 1},
              "readings": [
                {
                  "id": "$legacyId",
                  "title": "Legacy Article",
                  "topic": "Topic",
                  "level": "4급",
                  "passage": "Text",
                  "createdAt": $now
                }
              ]
            }
        """.trimIndent()
        val legacyPayload = backupManager.parseAndValidate(legacyJson).getOrThrow()
        assertTrue(backupManager.restoreFromPayload(legacyPayload, now + 2).isSuccess)
        val legacyRestored = db.readingDao().getReadingWithQuestions(legacyId).first()
        assertEquals(false, legacyRestored?.reading?.isPinned)
    }

    @Test
    fun `SavedVocabularyViewModel groups by article, handles unlinked General group, filters pinned, and searches`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val readingDao = db.readingDao()
            val vocabDao = db.vocabularyDao()
            val readingRepo = ReadingRepositoryImpl(
                readingDao = readingDao,
                questionDao = db.questionDao(),
                userProgressDao = db.userProgressDao(),
                vocabularyDao = vocabDao,
                geminiApiClient = TopikDataLocator.provideGeminiApiClient(context),
                studyStatsDao = db.studyStatsDao()
            )
            val vocabRepo = VocabularyRepositoryImpl(vocabDao)

            readingDao.insertReadings(
                listOf(
                    ReadingEntity(
                        id = "art-pinned",
                        title = "Pinned Korean Essay",
                        topic = "Essay",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "P",
                        createdAt = 1_000L,
                        isPinned = true
                    ),
                    ReadingEntity(
                        id = "art-regular",
                        title = "Daily Economy",
                        topic = "Economy",
                        level = TopikLevel.LEVEL_5_6.displayName,
                        passage = "P",
                        createdAt = 5_000L,
                        isPinned = false
                    )
                )
            )

            vocabDao.insertAll(
                listOf(
                    VocabularyEntity(
                        id = "w-pinned",
                        word = "도서관",
                        translation = "library",
                        transcription = "doseogwan",
                        example = "",
                        exampleTranslation = "",
                        translationStatus = TranslationStatus.Translated.name,
                        learningStatus = LearningStatus.NotStarted.name,
                        exportStatus = ExportStatus.NeedsExport.name,
                        sourceReadingId = "art-pinned",
                        createdAt = 100L,
                        updatedAt = 100L
                    ),
                    VocabularyEntity(
                        id = "w-regular",
                        word = "경제",
                        translation = "economy",
                        transcription = "gyeongje",
                        example = "",
                        exampleTranslation = "",
                        translationStatus = TranslationStatus.Translated.name,
                        learningStatus = LearningStatus.NotStarted.name,
                        exportStatus = ExportStatus.NeedsExport.name,
                        sourceReadingId = "art-regular",
                        createdAt = 200L,
                        updatedAt = 200L
                    ),
                    VocabularyEntity(
                        id = "w-orphan",
                        word = "기억",
                        translation = "memory",
                        transcription = "gieok",
                        example = "",
                        exampleTranslation = "",
                        translationStatus = TranslationStatus.Translated.name,
                        learningStatus = LearningStatus.NotStarted.name,
                        exportStatus = ExportStatus.NeedsExport.name,
                        sourceReadingId = null,
                        createdAt = 300L,
                        updatedAt = 300L
                    )
                )
            )

            val viewModel = SavedVocabularyViewModel(readingRepo, vocabRepo)

            val initial = viewModel.savedScreenState.first { !it.isLoading }
            assertEquals(SavedVocabViewMode.BY_ARTICLE, initial.viewMode)
            assertEquals(
                listOf("art-pinned", "art-regular", VocabularyRepository.UNLINKED_GROUP_ID),
                initial.groups.map { it.groupId }
            )
            assertTrue(initial.groups.last().isUnlinkedGeneral)

            // Filter by Pinned -> only art-pinned remains
            viewModel.setFilter(SavedArticleFilter.PINNED)
            val pinnedOnly = viewModel.savedScreenState.first { it.filter == SavedArticleFilter.PINNED }
            assertEquals(listOf("art-pinned"), pinnedOnly.groups.map { it.groupId })
            assertEquals(listOf("도서관"), viewModel.getVisibleWordsForExport().map { it.word })

            // Reset filter & switch to All Words + search "mem" -> matches orphan word
            viewModel.setFilter(SavedArticleFilter.ALL)
            viewModel.setViewMode(SavedVocabViewMode.ALL_WORDS)
            viewModel.setSearchQuery("mem")
            val searched = viewModel.savedScreenState.first {
                it.viewMode == SavedVocabViewMode.ALL_WORDS &&
                    it.filter == SavedArticleFilter.ALL &&
                    it.searchQuery == "mem"
            }
            assertEquals(listOf("w-orphan"), searched.allWordRows.map { it.vocab.id })
            assertEquals(listOf("기억"), viewModel.getVisibleWordsForExport().map { it.word })
        } finally {
            db.close()
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun `HistoryScreen pin filter and delete confirmation dialog work and keep study cookies`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val readingRepo = ReadingRepositoryImpl(
                readingDao = db.readingDao(),
                questionDao = db.questionDao(),
                userProgressDao = db.userProgressDao(),
                vocabularyDao = db.vocabularyDao(),
                geminiApiClient = TopikDataLocator.provideGeminiApiClient(context),
                studyStatsDao = db.studyStatsDao()
            )
            runBlocking {
                db.studyStatsDao().upsert(
                    StudyStatsEntity(
                        id = 1,
                        totalStudySeconds = 100L,
                        totalCookies = 25,
                        weeklyCookies = 10,
                        currentStreakDays = 2,
                        updatedAt = 1_000L
                    )
                )
                db.readingDao().insertReadings(
                    listOf(
                        ReadingEntity(
                            id = "h-1",
                            title = "First History Article",
                            topic = "Culture",
                            level = TopikLevel.LEVEL_3.displayName,
                            passage = "P1",
                            createdAt = 1_000L
                        ),
                        ReadingEntity(
                            id = "h-2",
                            title = "Second History Article",
                            topic = "Society",
                            level = TopikLevel.LEVEL_4.displayName,
                            passage = "P2",
                            createdAt = 2_000L
                        )
                    )
                )
                db.vocabularyDao().insertAll(
                    listOf(
                        VocabularyEntity(
                            id = "hv-1",
                            word = "문화",
                            translation = "culture",
                            transcription = "munhwa",
                            example = "",
                            exampleTranslation = "",
                            translationStatus = TranslationStatus.Translated.name,
                            learningStatus = LearningStatus.NotStarted.name,
                            exportStatus = ExportStatus.NeedsExport.name,
                            sourceReadingId = "h-1",
                            createdAt = 1_000L,
                            updatedAt = 1_000L
                        )
                    )
                )
            }

            val historyViewModel = HistoryViewModel(readingRepo)
            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM) {
                    HistoryScreen(
                        viewModel = historyViewModel,
                        onBackClick = {},
                        onReadingClick = {}
                    )
                }
            }

            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("history_item_h-1").fetchSemanticsNodes().isNotEmpty()
            }

            // Pin h-1
            composeRule.onNodeWithTag("history_pin_btn_h-1").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("history_pinned_badge_h-1", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }

            // Filter by Pinned -> h-2 hidden, h-1 shown
            composeRule.onNodeWithTag("history_filter_pinned").performClick()
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("history_item_h-2").fetchSemanticsNodes().isEmpty()
            }
            composeRule.onNodeWithTag("history_item_h-1").assertIsDisplayed()

            // Delete h-1 without checking delete linked words
            composeRule.onNodeWithTag("history_delete_btn_h-1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("delete_article_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("delete_article_confirm_btn").performClick()

            composeRule.waitUntil(5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                composeRule.onAllNodesWithTag("history_item_h-1").fetchSemanticsNodes().isEmpty()
            }

            // Vocabulary word preserved as unlinked, cookies preserved
            runBlocking {
                val preservedWord = db.vocabularyDao().getAllVocabulary().first().firstOrNull { it.id == "hv-1" }
                assertNotNull(preservedWord)
                assertNull(preservedWord?.sourceReadingId)
                val stats = db.studyStatsDao().getStats()
                assertEquals(25, stats?.totalCookies)
                assertEquals(10, stats?.weeklyCookies)
                assertEquals(2, stats?.currentStreakDays)
            }
        } finally {
            db.close()
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun `SavedArticlesScreen toggles By Article vs All Words, expands inline words, and searches`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val readingRepo = ReadingRepositoryImpl(
                readingDao = db.readingDao(),
                questionDao = db.questionDao(),
                userProgressDao = db.userProgressDao(),
                vocabularyDao = db.vocabularyDao(),
                geminiApiClient = TopikDataLocator.provideGeminiApiClient(context),
                studyStatsDao = db.studyStatsDao()
            )
            val vocabRepo = VocabularyRepositoryImpl(db.vocabularyDao())

            runBlocking {
                db.readingDao().insertReading(
                    ReadingEntity(
                        id = "s-1",
                        title = "Seoul Autumn Walk",
                        topic = "Travel",
                        level = TopikLevel.LEVEL_4.displayName,
                        passage = "P",
                        createdAt = 1_000L,
                        isPinned = true
                    )
                )
                db.vocabularyDao().insertAll(
                    listOf(
                        VocabularyEntity(
                            id = "sv-1",
                            word = "단풍",
                            translation = "autumn foliage",
                            transcription = "danpung",
                            example = "",
                            exampleTranslation = "",
                            translationStatus = TranslationStatus.Translated.name,
                            learningStatus = LearningStatus.NotStarted.name,
                            exportStatus = ExportStatus.NeedsExport.name,
                            sourceReadingId = "s-1",
                            createdAt = 1_000L,
                            updatedAt = 1_000L
                        )
                    )
                )
            }

            val savedViewModel = SavedVocabularyViewModel(readingRepo, vocabRepo)
            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL) {
                    SavedArticlesScreen(
                        viewModel = savedViewModel,
                        onBackClick = {},
                        onArticleClick = { _, _ -> }
                    )
                }
            }

            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_article_card_s-1").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("saved_pinned_badge_s-1", useUnmergedTree = true).assertIsDisplayed()

            // Expand inline word list
            composeRule.onNodeWithTag("saved_group_toggle_s-1").performClick()
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_inline_word_sv-1").fetchSemanticsNodes().isNotEmpty()
            }

            // Switch to All Words mode
            composeRule.onNodeWithTag("saved_mode_all_words").performClick()
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_flat_word_sv-1").fetchSemanticsNodes().isNotEmpty()
            }

            // Search mismatch hides word, clear restores
            composeRule.onNodeWithTag("saved_search_input").performTextInput("zzzz")
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_flat_word_sv-1").fetchSemanticsNodes().isEmpty()
            }
            composeRule.onNodeWithTag("saved_search_clear_btn").performClick()
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_flat_word_sv-1").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            db.close()
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h915dp")
    fun `SavedArticlesScreen search updates input synchronously without dropping Korean or Cyrillic characters`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, TopikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val readingRepo = ReadingRepositoryImpl(
                readingDao = db.readingDao(),
                questionDao = db.questionDao(),
                userProgressDao = db.userProgressDao(),
                vocabularyDao = db.vocabularyDao(),
                geminiApiClient = TopikDataLocator.provideGeminiApiClient(context),
                studyStatsDao = db.studyStatsDao()
            )
            val vocabRepo = VocabularyRepositoryImpl(db.vocabularyDao())

            runBlocking {
                db.readingDao().insertReading(
                    ReadingEntity(
                        id = "s-ru",
                        title = "Morning Cafe",
                        topic = "Daily",
                        level = TopikLevel.LEVEL_3.displayName,
                        passage = "P",
                        createdAt = 2_000L
                    )
                )
                db.vocabularyDao().insertAll(
                    listOf(
                        VocabularyEntity(
                            id = "sv-ko",
                            word = "도서관",
                            translation = "Библиотека",
                            transcription = "doseogwan",
                            example = "도서관에서 공부해요.",
                            exampleTranslation = "Учусь в тихом месте.",
                            translationStatus = TranslationStatus.Translated.name,
                            learningStatus = LearningStatus.NotStarted.name,
                            exportStatus = ExportStatus.NeedsExport.name,
                            sourceReadingId = "s-ru",
                            createdAt = 1_000L,
                            updatedAt = 1_000L
                        ),
                        VocabularyEntity(
                            id = "sv-other",
                            word = "바다",
                            translation = "Море",
                            transcription = "bada",
                            example = "",
                            exampleTranslation = "",
                            translationStatus = TranslationStatus.Translated.name,
                            learningStatus = LearningStatus.NotStarted.name,
                            exportStatus = ExportStatus.NeedsExport.name,
                            sourceReadingId = "s-ru",
                            createdAt = 1_100L,
                            updatedAt = 1_100L
                        )
                    )
                )
            }

            val savedViewModel = SavedVocabularyViewModel(readingRepo, vocabRepo)
            composeRule.setContent {
                MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM) {
                    SavedArticlesScreen(
                        viewModel = savedViewModel,
                        onBackClick = {},
                        onArticleClick = { _, _ -> }
                    )
                }
            }

            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_article_card_s-ru").fetchSemanticsNodes().isNotEmpty()
            }

            // Immediate synchronous update before debounce window elapses
            savedViewModel.setSearchQuery("би")
            assertEquals("би", savedViewModel.searchQuery.value)
            savedViewModel.setSearchQuery("библ")
            assertEquals("библ", savedViewModel.searchQuery.value)

            // UI reflects Cyrillic search and filters inline group in BY_ARTICLE mode
            composeRule.onNodeWithTag("saved_search_input").assertTextContains("библ")
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_inline_word_sv-ko").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("saved_inline_word_sv-other").fetchSemanticsNodes().isEmpty()
            }

            // Matches exampleTranslation (case-insensitive Cyrillic)
            composeRule.onNodeWithTag("saved_search_input").performTextClearance()
            composeRule.onNodeWithTag("saved_search_input").performTextInput("тихом")
            composeRule.onNodeWithTag("saved_search_input").assertTextContains("тихом")
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_inline_word_sv-ko").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("saved_inline_word_sv-other").fetchSemanticsNodes().isEmpty()
            }

            // Matches Korean Hangul input without dropping characters
            composeRule.onNodeWithTag("saved_search_clear_btn").performClick()
            assertEquals("", savedViewModel.searchQuery.value)
            composeRule.onNodeWithTag("saved_search_input").performTextInput("도서")
            assertEquals("도서", savedViewModel.searchQuery.value)
            composeRule.onNodeWithTag("saved_search_input").assertTextContains("도서")
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
                composeRule.onAllNodesWithTag("saved_inline_word_sv-ko").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("saved_inline_word_sv-other").fetchSemanticsNodes().isEmpty()
            }
        } finally {
            db.close()
        }
    }
}
