package com.example

import android.app.Application
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.local.TopikDatabase
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ArticleStatusAndMigrationTest {

    @Test
    fun `MIGRATION_4_5 adds studySeconds defaulting to 0 and preserves existing readings`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_4_5_test_${System.nanoTime()}.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(4) {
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
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `readings` (`id`, `title`, `topic`, `level`, `passage`, `createdAt`, `quizBonusClaimed`)
                    VALUES ('r1', '제목', '주제', 'TOPIK 4', '본문', 1000, 1)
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
            TopikDatabase.MIGRATION_4_5.migrate(db)
            db.query("SELECT id, title, studySeconds, quizBonusClaimed FROM readings WHERE id = 'r1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("r1", cursor.getString(0))
                assertEquals("제목", cursor.getString(1))
                assertEquals(0L, cursor.getLong(2))
                assertEquals(1, cursor.getInt(3))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `MIGRATION_5_6 adds lastFirstBiteDate reviewBonusClaimed and reviewActiveSeconds preserving data`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_5_6_test_${System.nanoTime()}.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(5) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_stats` (
                        `id` INTEGER NOT NULL,
                        `totalStudySeconds` INTEGER NOT NULL,
                        `totalCookies` INTEGER NOT NULL DEFAULT 0,
                        `pendingSeconds` INTEGER NOT NULL DEFAULT 0,
                        `weeklyCookies` INTEGER NOT NULL DEFAULT 0,
                        `articlesReadCount` INTEGER NOT NULL DEFAULT 0,
                        `currentStreakDays` INTEGER NOT NULL DEFAULT 0,
                        `bestStreakDays` INTEGER NOT NULL DEFAULT 0,
                        `todayActiveSeconds` INTEGER NOT NULL DEFAULT 0,
                        `lastStreakDate` TEXT NOT NULL DEFAULT '',
                        `lastQualifiedStreakDate` TEXT NOT NULL DEFAULT '',
                        `lastResetWeekId` TEXT NOT NULL DEFAULT '',
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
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
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `study_stats` (`id`, `totalStudySeconds`, `totalCookies`, `updatedAt`)
                    VALUES (1, 600, 15, 2000)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `readings` (`id`, `title`, `topic`, `level`, `passage`, `createdAt`, `quizBonusClaimed`, `studySeconds`)
                    VALUES ('r5', '제목5', '주제', 'TOPIK 4', '본문', 2000, 1, 180)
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
            TopikDatabase.MIGRATION_5_6.migrate(db)
            db.query("SELECT totalStudySeconds, totalCookies, lastFirstBiteDate FROM study_stats WHERE id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(600L, cursor.getLong(0))
                assertEquals(15, cursor.getInt(1))
                assertEquals("", cursor.getString(2))
            }
            db.query("SELECT id, studySeconds, reviewBonusClaimed, reviewActiveSeconds FROM readings WHERE id = 'r5'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("r5", cursor.getString(0))
                assertEquals(180L, cursor.getLong(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals(0L, cursor.getLong(3))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `MIGRATION_6_7 adds Golden Hybrid columns preserves totalCookies and backfills level gate counts`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_6_7_test_${System.nanoTime()}.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(6) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_stats` (
                        `id` INTEGER NOT NULL,
                        `totalStudySeconds` INTEGER NOT NULL,
                        `totalCookies` INTEGER NOT NULL DEFAULT 0,
                        `pendingSeconds` INTEGER NOT NULL DEFAULT 0,
                        `weeklyCookies` INTEGER NOT NULL DEFAULT 0,
                        `articlesReadCount` INTEGER NOT NULL DEFAULT 0,
                        `currentStreakDays` INTEGER NOT NULL DEFAULT 0,
                        `bestStreakDays` INTEGER NOT NULL DEFAULT 0,
                        `todayActiveSeconds` INTEGER NOT NULL DEFAULT 0,
                        `lastStreakDate` TEXT NOT NULL DEFAULT '',
                        `lastQualifiedStreakDate` TEXT NOT NULL DEFAULT '',
                        `lastResetWeekId` TEXT NOT NULL DEFAULT '',
                        `lastFirstBiteDate` TEXT NOT NULL DEFAULT '',
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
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
                    CREATE TABLE IF NOT EXISTS `user_progress` (
                        `readingId` TEXT NOT NULL,
                        `answers` TEXT NOT NULL,
                        `score` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`readingId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT INTO `study_stats` (`id`, `totalStudySeconds`, `totalCookies`, `updatedAt`) VALUES (1, 1200, 42, 3000)"
                )
                // Eligible L4 (score 7) + Eligible L5-6 (score 8) + Low-score L4 (score 5, excluded) + L3 (excluded)
                db.execSQL("INSERT INTO `readings` VALUES ('r_l4_ok', 'T', 'T', '4급', 'P', 1, 1, 0, 0, 0)")
                db.execSQL("INSERT INTO `user_progress` VALUES ('r_l4_ok', '{}', 7, 1)")
                db.execSQL("INSERT INTO `readings` VALUES ('r_l56_ok', 'T', 'T', '5–6급', 'P', 2, 1, 0, 0, 0)")
                db.execSQL("INSERT INTO `user_progress` VALUES ('r_l56_ok', '{}', 8, 2)")
                db.execSQL("INSERT INTO `readings` VALUES ('r_l4_low', 'T', 'T', '4급', 'P', 3, 1, 0, 0, 0)")
                db.execSQL("INSERT INTO `user_progress` VALUES ('r_l4_low', '{}', 5, 3)")
                db.execSQL("INSERT INTO `readings` VALUES ('r_l3_ok', 'T', 'T', '3급', 'P', 4, 1, 0, 0, 0)")
                db.execSQL("INSERT INTO `user_progress` VALUES ('r_l3_ok', '{}', 10, 4)")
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
            TopikDatabase.MIGRATION_6_7.migrate(db)
            db.query(
                """
                SELECT totalCookies, maxObservedEpochMillis, topik3BonusesToday,
                       lastTopik3BonusDate, weeklyValidArticlesCount, weeklySealClaimed,
                       weeklyStreakCount, spareCarrotsCount, completedLevel4PlusCount,
                       completedLevel56Count
                FROM study_stats WHERE id = 1
                """.trimIndent()
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(42, cursor.getInt(0))
                assertEquals(0L, cursor.getLong(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals("", cursor.getString(3))
                assertEquals(0, cursor.getInt(4))
                assertEquals(0, cursor.getInt(5))
                assertEquals(0, cursor.getInt(6))
                assertEquals(0, cursor.getInt(7))
                assertEquals(2, cursor.getInt(8))
                assertEquals(1, cursor.getInt(9))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `MIGRATION_7_8 creates imported_backups table with primary key`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_7_8_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(7) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE `readings` (`id` TEXT NOT NULL PRIMARY KEY)")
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
            TopikDatabase.MIGRATION_7_8.migrate(db)
            db.execSQL("INSERT OR IGNORE INTO `imported_backups` (`backupKey`, `importedAt`) VALUES ('bk-1', 1000)")
            db.execSQL("INSERT OR IGNORE INTO `imported_backups` (`backupKey`, `importedAt`) VALUES ('bk-1', 2000)")
            db.query("SELECT backupKey, importedAt FROM imported_backups").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("bk-1", cursor.getString(0))
                assertEquals(1000L, cursor.getLong(1))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `ReadingDao summaries report New, InProgress, Completed states and per-article studySeconds`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val repo = TopikDataLocator.provideReadingRepository(context)
        val now = System.currentTimeMillis()

        val idNew = "status-new-$now"
        val idInProgress = "status-prog-$now"
        val idDoneByAnswers = "status-done-ans-$now"
        val idDoneByBonus = "status-done-bonus-$now"

        fun makeQuestions(readingId: String, count: Int) = (1..count).map { i ->
            QuestionEntity(
                id = "$readingId-q$i",
                readingId = readingId,
                type = TopikQuestionType.MAIN_IDEA.name,
                text = "질문 $i",
                options = listOf("a", "b", "c", "d"),
                correctAnswer = 0,
                explanation = "",
                evidence = ""
            )
        }

        db.readingDao().insertReadings(
            listOf(
                ReadingEntity(id = idNew, title = "New", topic = "T", level = TopikLevel.LEVEL_3.displayName, passage = "P", createdAt = now + 1),
                ReadingEntity(id = idInProgress, title = "Prog", topic = "T", level = TopikLevel.LEVEL_4.displayName, passage = "P", createdAt = now + 2),
                ReadingEntity(id = idDoneByAnswers, title = "DoneA", topic = "T", level = TopikLevel.LEVEL_4.displayName, passage = "P", createdAt = now + 3),
                ReadingEntity(id = idDoneByBonus, title = "DoneB", topic = "T", level = TopikLevel.LEVEL_5_6.displayName, passage = "P", createdAt = now + 4, quizBonusClaimed = true)
            )
        )
        db.questionDao().insertQuestions(
            makeQuestions(idNew, 10) +
                makeQuestions(idInProgress, 10) +
                makeQuestions(idDoneByAnswers, 2) +
                makeQuestions(idDoneByBonus, 10)
        )
        db.userProgressDao().insertOrUpdateProgress(
            UserProgressEntity(
                readingId = idInProgress,
                answers = mapOf("$idInProgress-q1" to 0, "$idInProgress-q2" to 1, "$idInProgress-q3" to 0, "$idInProgress-q4" to 2),
                score = 2,
                completedAt = now
            )
        )
        db.userProgressDao().insertOrUpdateProgress(
            UserProgressEntity(
                readingId = idDoneByAnswers,
                answers = mapOf("$idDoneByAnswers-q1" to 0, "$idDoneByAnswers-q2" to 1),
                score = 1,
                completedAt = now
            )
        )
        db.userProgressDao().insertOrUpdateProgress(
            UserProgressEntity(
                readingId = idDoneByBonus,
                answers = mapOf("$idDoneByBonus-q1" to 0),
                score = 8,
                completedAt = now
            )
        )

        repo.addStudySeconds(deltaSeconds = 360L, timestampMillis = now, readingId = idInProgress)
        repo.addStudySeconds(deltaSeconds = 45L, timestampMillis = now, readingId = idInProgress)

        val summaries = repo.getReadingSummaries(50).first().associateBy { it.id }

        val sNew = summaries.getValue(idNew)
        assertEquals(0, sNew.answeredCount)
        assertEquals(10, sNew.totalQuestions)
        assertFalse(sNew.isCompleted)
        assertNull(sNew.score)
        assertEquals(0L, sNew.studySeconds)

        val sProg = summaries.getValue(idInProgress)
        assertEquals(4, sProg.answeredCount)
        assertEquals(10, sProg.totalQuestions)
        assertFalse(sProg.isCompleted)
        assertNull(sProg.score)
        assertEquals(405L, sProg.studySeconds)

        val sDoneA = summaries.getValue(idDoneByAnswers)
        assertEquals(2, sDoneA.answeredCount)
        assertEquals(2, sDoneA.totalQuestions)
        assertTrue(sDoneA.isCompleted)
        assertEquals(1, sDoneA.score)

        val sDoneB = summaries.getValue(idDoneByBonus)
        assertEquals(1, sDoneB.answeredCount)
        assertEquals(10, sDoneB.totalQuestions)
        assertTrue(sDoneB.isCompleted)
        assertEquals(8, sDoneB.score)
    }
}
