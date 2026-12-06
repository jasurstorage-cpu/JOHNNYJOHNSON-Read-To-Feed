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
