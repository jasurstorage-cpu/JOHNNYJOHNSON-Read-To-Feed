package com.example

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.backup.ReadingBackupDto
import com.example.data.local.AppLanguage
import com.example.data.local.TopikDatabase
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.remote.ai.TopikReadingValidator
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.dto.GeminiCandidate
import com.example.data.remote.dto.GeminiContentResponse
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiPartResponse
import com.example.data.remote.fallback.TopikSeedData
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.VocabularyFilter
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.reader.mergeHighlightRange
import com.example.ui.review.SessionReviewViewModel
import com.example.ui.saved.SavedVocabularyViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RegressionFixesRobolectricTest {

    @After
    fun cleanupDatabase() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    @Test
    fun `EditorialMarkup rejects malformed closing tags and decodes HTML entities`() {
        val malformed = parseEditorialMarkup("</u/>hello &amp; &quot;world&quot; &lt;tag&gt;&nbsp;ok&#39;")
        assertEquals("</u/>hello & \"world\" <tag> ok'", malformed.text)
        assertTrue(malformed.spanStyles.isEmpty())

        val valid = parseEditorialMarkup("<b>Bold &amp; <u>under</u></b>")
        assertEquals("Bold & under", valid.text)
        assertEquals(2, valid.spanStyles.size)
    }

    @Test
    fun `mergeHighlightRange merges adjacent touching ranges cleanly`() {
        val merged = mergeHighlightRange(
            existing = listOf(0..2),
            newRange = 3..5
        )
        assertEquals(listOf(0..5), merged)

        val separate = mergeHighlightRange(
            existing = listOf(0..2),
            newRange = 4..6
        )
        assertEquals(listOf(0..2, 4..6), separate)
    }

    @Test
    fun `TopikReadingValidator enforces requested level and case-insensitive json fences`() {
        val validator = TopikReadingValidator()
        val questionsJson = TopikQuestionType.entries.joinToString(",") { type ->
            """
            {
              "type": "${type.name}",
              "text": "질문 ${type.name}",
              "options": ["1", "2", "3", "4"],
              "correctAnswer": 0,
              "evidence": "본문"
            }
            """.trimIndent()
        }

        val uppercaseFenced = """
            ```JSON
            {
              "title": "제목",
              "topic": "사회",
              "level": "4급",
              "passage": "현대 사회의 본문입니다.",
              "questions": [$questionsJson]
            }
            ```
        """.trimIndent()
        assertTrue(validator.parseAndValidate(uppercaseFenced, TopikLevel.LEVEL_4).isSuccess)

        val mismatchedLevel = """
            {
              "title": "제목",
              "topic": "사회",
              "level": "3급",
              "passage": "현대 사회의 본문입니다.",
              "questions": [$questionsJson]
            }
        """.trimIndent()
        assertTrue(validator.parseAndValidate(mismatchedLevel, TopikLevel.LEVEL_4).isFailure)
    }

    @Test
    fun `MIGRATION_2_3 preserves welcome cookies under 60s and MIGRATION_6_7 handles empty study_stats`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "regression_mig_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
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
                                `isSample` INTEGER NOT NULL DEFAULT 0,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `study_stats` (
                                `id` INTEGER NOT NULL,
                                `totalStudySeconds` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            val values = ContentValues().apply {
                put("id", 1)
                put("totalStudySeconds", 25L)
                put("updatedAt", 1_700_000_000_000L)
            }
            db.insert("study_stats", SQLiteDatabase.CONFLICT_REPLACE, values)

            TopikDatabase.MIGRATION_2_3.migrate(db)

            db.query("SELECT totalCookies, pendingSeconds FROM study_stats WHERE id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(StudyProgressCalculator.WELCOME_BITE_COOKIES, cursor.getInt(0))
                assertEquals(25L, cursor.getLong(1))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }

        val dbName67 = "regression_mig67_${System.nanoTime()}.db"
        context.deleteDatabase(dbName67)
        val helper67 = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName67)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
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
                                `isSample` INTEGER NOT NULL DEFAULT 0,
                                `quizBonusClaimed` INTEGER NOT NULL DEFAULT 0,
                                `studySeconds` INTEGER NOT NULL DEFAULT 0,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `user_progress` (
                                `readingId` TEXT NOT NULL,
                                `answers` TEXT NOT NULL,
                                `score` INTEGER NOT NULL,
                                `completedAt` INTEGER,
                                PRIMARY KEY(`readingId`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `study_stats` (
                                `id` INTEGER NOT NULL,
                                `totalStudySeconds` INTEGER NOT NULL,
                                `totalCookies` INTEGER NOT NULL,
                                `pendingSeconds` INTEGER NOT NULL,
                                `weeklyCookies` INTEGER NOT NULL DEFAULT 0,
                                `lastResetWeekId` TEXT NOT NULL DEFAULT '',
                                `currentStreakDays` INTEGER NOT NULL DEFAULT 0,
                                `lastQualifiedStreakDate` TEXT NOT NULL DEFAULT '',
                                `updatedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper67.writableDatabase
            TopikDatabase.MIGRATION_6_7.migrate(db)
            db.query("SELECT COUNT(*) FROM study_stats").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        } finally {
            helper67.close()
            context.deleteDatabase(dbName67)
        }
    }

    @Test
    fun `StudyStatsDao caps awardSpareCarrot and VocabularyRepo escapes LIKE wildcards and chunks batches`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)

        db.studyStatsDao().upsert(StudyStatsEntity(id = 1, spareCarrotsCount = 2, updatedAt = 1_000L))
        db.studyStatsDao().awardSpareCarrot(currentWeekId = "2026-W10", updatedAt = 2_000L)
        db.studyStatsDao().awardSpareCarrot(currentWeekId = "2026-W10", updatedAt = 3_000L)
        val stats = db.studyStatsDao().getStats()
        assertNotNull(stats)
        assertEquals(StudyProgressCalculator.MAX_SPARE_CARROTS, stats!!.spareCarrotsCount)

        vocabRepo.saveVocabulary(
            Vocabulary(
                id = "lit-1",
                word = "100% 할인",
                translation = "100% discount",
                transcription = "",
                example = "",
                exampleTranslation = ""
            )
        )
        vocabRepo.saveVocabulary(
            Vocabulary(
                id = "lit-2",
                word = "1000원",
                translation = "1000 won",
                transcription = "",
                example = "",
                exampleTranslation = ""
            )
        )
        val wildcardMatches = vocabRepo.getVocabulary(VocabularyFilter(searchQuery = "100%")).first()
        assertEquals(listOf("lit-1"), wildcardMatches.map { it.id })

        val manyEntries = (1..550).map { i ->
            Vocabulary(
                id = "batch-$i",
                word = "단어$i",
                translation = "word$i",
                transcription = "",
                example = "",
                exampleTranslation = "",
                exportStatus = ExportStatus.NeedsExport
            )
        }
        manyEntries.forEach { vocabRepo.saveVocabulary(it) }
        vocabRepo.updateExportStatusBatch(manyEntries.map { it.id }, ExportStatus.Exported)
        val pending = vocabRepo.getPendingExportVocabulary().first()
        assertFalse(pending.any { it.id.startsWith("batch-") })
    }

    @Test
    fun `SavedVocabularyViewModel merges duplicate example and transcription instead of blanking`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)

        db.readingDao().insertReading(
            ReadingEntity("r-dup", "Title", "Topic", TopikLevel.LEVEL_3.displayName, "Passage", 1_000L)
        )
        vocabRepo.saveVocabulary(
            Vocabulary(
                id = "v-target",
                word = "사과",
                translation = "apple",
                transcription = "",
                example = "",
                exampleTranslation = "",
                sourceReadingId = "r-dup",
                translationStatus = TranslationStatus.Translated
            )
        )
        vocabRepo.saveVocabulary(
            Vocabulary(
                id = "v-source",
                word = "과일",
                translation = "fruit",
                transcription = "sagwa",
                example = "맛있는 사과입니다.",
                exampleTranslation = "",
                sourceReadingId = "r-dup",
                translationStatus = TranslationStatus.Translated
            )
        )

        val vm = SavedVocabularyViewModel(readingRepo, vocabRepo)
        vm.updateWordAndMeaning("v-source", "사과", "fresh apple")
        repeat(40) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            val rows = vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = "r-dup")).first()
            if (rows.size == 1 && rows.first().example == "맛있는 사과입니다.") return@repeat
            delay(25L)
        }
        val rows = vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = "r-dup")).first()
        assertEquals(1, rows.size)
        assertEquals("v-target", rows.first().id)
        assertEquals("fresh apple", rows.first().translation)
        assertEquals("sagwa", rows.first().transcription)
        assertEquals("맛있는 사과입니다.", rows.first().example)
    }

    @Test
    fun `SessionReviewViewModel uses exact vocab match and keeps canRetryAnalysis when explanations remain blank`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)
        val readingId = "review-exact-match"

        db.readingDao().insertReading(
            ReadingEntity(readingId, "Title", "Topic", TopikLevel.LEVEL_4.displayName, "가나다", 1_000L)
        )
        db.questionDao().insertQuestions(
            listOf(
                QuestionEntity(
                    id = "$readingId-q1",
                    readingId = readingId,
                    type = TopikQuestionType.MAIN_IDEA.name,
                    text = "질문",
                    options = listOf("1", "2", "3", "4"),
                    correctAnswer = 0,
                    explanation = "",
                    evidence = "근거"
                )
            )
        )
        db.userProgressDao().insertOrUpdateProgress(
            UserProgressEntity(readingId, mapOf("$readingId-q1" to 0), score = 1, completedAt = 2_000L)
        )
        vocabRepo.saveVocabulary(
            Vocabulary(
                id = "v-first",
                word = "첫번째",
                translation = "",
                transcription = "",
                example = "첫번째 예문",
                exampleTranslation = "",
                translationStatus = TranslationStatus.NotTranslated,
                sourceReadingId = readingId
            )
        )

        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                return Response.success(
                    GeminiGenerateResponse(
                        candidates = listOf(
                            GeminiCandidate(
                                content = GeminiContentResponse(
                                    parts = listOf(
                                        GeminiPartResponse(
                                            text = """
                                            {
                                              "score": 1,
                                              "questionAnalyses": [
                                                {"questionId": 1, "isCorrect": true, "explanation": ""}
                                              ],
                                              "vocabularyList": [
                                                {"term": "전혀다른단어", "translation": "wrong translation", "transcription": "wrong", "example": "other"}
                                              ]
                                            }
                                            """.trimIndent(),
                                            thought = false
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            }
        }

        val client = GeminiApiClient(apiKey = "test-key", customApiService = fakeService)
        val vm = SessionReviewViewModel(
            readingId = readingId,
            readingRepository = readingRepo,
            vocabularyRepository = vocabRepo,
            geminiApiClient = client,
            languageFlow = flowOf(AppLanguage.ENGLISH)
        )

        repeat(40) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            if (!vm.uiState.value.isInitialLoading && !vm.uiState.value.isAnalyzingSession) return@repeat
            delay(25L)
        }
        val state = vm.uiState.value
        assertTrue(state.canRetryAnalysis)
        val saved = vocabRepo.getVocabulary(VocabularyFilter(sourceReadingId = readingId)).first().first()
        assertEquals("", saved.translation)
    }

    @Test
    fun `BackupManager treats untouched SampleArticle as non-overlapping for disjoint merge`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val backupManager = BackupManager(db, dataStore)

        val sampleId = TopikSeedData.SAMPLE_READING_ID
        db.readingDao().insertReading(
            ReadingEntity(
                id = sampleId,
                title = "Sample",
                topic = "Sample",
                level = TopikLevel.LEVEL_4.displayName,
                passage = "Sample passage",
                createdAt = 1_000L,
                quizBonusClaimed = false,
                studySeconds = 0L
            )
        )

        val payload = BackupPayload(
            backupId = "backup-sample-merge",
            exportedAt = 5_000L,
            readings = listOf(
                ReadingBackupDto(
                    id = sampleId,
                    title = "Sample",
                    topic = "Sample",
                    level = TopikLevel.LEVEL_4.displayName,
                    passage = "Sample passage",
                    createdAt = 1_000L,
                    isSample = true,
                    quizBonusClaimed = true,
                    studySeconds = 120L
                ),
                ReadingBackupDto(
                    id = "user-reading-1",
                    title = "User Reading",
                    topic = "Culture",
                    level = TopikLevel.LEVEL_4.displayName,
                    passage = "User passage",
                    createdAt = 2_000L,
                    isSample = false
                )
            )
        )

        val outcome = backupManager.restoreFromPayload(payload).getOrThrow()
        assertFalse(outcome.alreadyImported)
        assertNotNull(db.readingDao().getReadingById("user-reading-1").first())
    }
}
