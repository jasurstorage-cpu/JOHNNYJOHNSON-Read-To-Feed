package com.example

import com.example.data.exam.ExamRepository
import com.example.domain.model.ExamDraft
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamReadingLevelBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ExamRepositoryTest {

    private fun resolveAssetsDir(): File {
        val candidates = listOf(
            File("src/main/assets"),
            File("app/src/main/assets")
        )
        return candidates.first { it.isDirectory }
    }

    @Test
    fun parsesManifestAndFull91stExamSchemaV2() = runBlocking {
        val assetsDir = resolveAssetsDir()
        val tempDir = Files.createTempDirectory("exam_repo_test").toFile()
        try {
            val stateFile = File(tempDir, "exam_state.json")
            val repo = ExamRepository(
                readAssetText = { path -> File(assetsDir, path).readText(Charsets.UTF_8) },
                stateFile = stateFile,
                ioDispatcher = Dispatchers.Unconfined
            )

            val manifest = repo.loadManifest()
            assertEquals(1, manifest.size)
            val entry = manifest.first()
            assertEquals("topik2_91_reading", entry.examId)
            assertEquals(50, entry.questionCount)
            assertEquals(70, entry.timeLimitMinutes)
            assertTrue(entry.verified)

            val exam = repo.loadExam(entry.examId)
            assertNotNull(exam)
            exam!!
            assertEquals(2, exam.schemaVersion)
            assertEquals(18, exam.groups.size)
            assertEquals(42, exam.passages.size)
            assertEquals(50, exam.questions.size)
            assertTrue(exam.questions.all { it.answerVerified })

            val displayTypes = exam.passages.map { it.displayType }.toSet()
            assertTrue(displayTypes.containsAll(
                listOf(
                    "plain_text",
                    "ad_card",
                    "checkbox_rules",
                    "notice_card",
                    "grouped_bar_chart",
                    "sentence_order",
                    "headline_box",
                    "insert_box",
                    "story_blocks"
                )
            ))

            val noticePassage = exam.passages.first { it.displayType == "notice_card" }
            assertNotNull(noticePassage.notice)
            assertTrue(noticePassage.notice!!.fields.any { it.routeStops.isNotEmpty() })

            val chartPassage = exam.passages.first { it.displayType == "grouped_bar_chart" }
            assertNotNull(chartPassage.chart)
            assertEquals(5, chartPassage.chart!!.categories.size)
            assertEquals(2, chartPassage.chart!!.series.size)

            val q39 = exam.questions.first { it.number == 39 }
            assertNotNull(q39.givenSentenceKo)
            assertEquals(false, q39.showGivenLabel)
            assertEquals(4, q39.insertMarkers.size)
            assertEquals("ROW_1X4", q39.optionsLayout)

            val storyPassage = exam.passages.first { it.passageId == "p_42_43" }
            assertTrue(storyPassage.blocks.any { it.type == "excerpt_skip" })
            assertTrue(storyPassage.blocks.any { it.type == "dialogue" && it.underlineSpanId == "u_42" })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun persistsDraftEvaluatesAttemptAndClearsDraftOnSubmit() = runBlocking {
        val assetsDir = resolveAssetsDir()
        val tempDir = Files.createTempDirectory("exam_repo_persist").toFile()
        try {
            val stateFile = File(tempDir, "exam_state.json")
            val repo = ExamRepository(
                readAssetText = { path -> File(assetsDir, path).readText(Charsets.UTF_8) },
                stateFile = stateFile,
                ioDispatcher = Dispatchers.Unconfined
            )
            val exam = repo.loadExam("topik2_91_reading")!!

            val draft = ExamDraft(
                examId = exam.examId,
                mode = ExamMode.TIMED_EXAM,
                currentIndex = 17,
                answers = mapOf(1 to exam.questions.first().correctIndex),
                flaggedQuestions = setOf(1, 5),
                remainingSeconds = 2530,
                elapsedSeconds = 1670,
                updatedAtMillis = 123456L
            )
            repo.saveDraft(draft)
            assertTrue(stateFile.exists())

            // Reload from disk via a fresh repository instance
            val reloaded = ExamRepository(
                readAssetText = { path -> File(assetsDir, path).readText(Charsets.UTF_8) },
                stateFile = stateFile,
                ioDispatcher = Dispatchers.Unconfined
            )
            val loadedState = reloaded.ensurePersistenceLoaded()
            assertEquals(17, loadedState.draftsByExamId[exam.examId]?.currentIndex)
            assertEquals(setOf(1, 5), loadedState.draftsByExamId[exam.examId]?.flaggedQuestions)

            // Answer first 25 questions correctly, rest wrong
            val answers = exam.questions.associate { q ->
                q.number to if (q.number <= 25) q.correctIndex else (q.correctIndex + 1) % 4
            }
            val attempt = reloaded.submitExam(
                exam = exam,
                mode = ExamMode.TIMED_EXAM,
                answers = answers,
                flaggedQuestions = setOf(3, 10),
                elapsedSeconds = 1800,
                timestampMillis = 999999L
            )

            assertEquals(50, attempt.score)
            assertEquals(25, attempt.correctCount)
            assertEquals(100, attempt.totalPoints)
            assertTrue(attempt.subtypeStats.isNotEmpty())
            assertNull(reloaded.persistenceState.value.draftsByExamId[exam.examId])
            assertEquals(50, reloaded.persistenceState.value.bestAttempt(exam.examId)?.score)
            assertEquals(ExamReadingLevelBand.LEVEL_4, ExamReadingLevelBand.fromReadingScore(50, 100))
            assertEquals(ExamReadingLevelBand.LEVEL_6, ExamReadingLevelBand.fromReadingScore(82, 100))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
