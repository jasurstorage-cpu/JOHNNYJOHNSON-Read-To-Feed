package com.example

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.UrlValidator
import com.example.data.TopikDataLocator
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.backup.FlashcardBackupDto
import com.example.data.backup.QuestionBackupDto
import com.example.data.backup.ReadingBackupDto
import com.example.data.backup.ReviewLogBackupDto
import com.example.data.backup.UserProgressBackupDto
import com.example.data.exam.ExamRepository
import com.example.data.local.StudyTimeRecorder
import com.example.data.local.entity.FlashcardEntity
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamDocument
import com.example.domain.model.ExamDraft
import com.example.domain.model.ExamGroup
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamPersistenceState
import com.example.domain.model.ExamQuestion
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.Question
import com.example.domain.model.QuizBonusEvent
import com.example.domain.model.Reading
import com.example.domain.model.ReadingSummary
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.SavedArticleSummary
import com.example.domain.model.StudyStatsSnapshot
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.model.UserProgress
import com.example.domain.model.Vocabulary
import com.example.domain.repository.ReadingRepository
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import com.example.ui.exam.ExamPersistenceError
import com.example.ui.exam.ExamSessionUiState
import com.example.ui.exam.ExamSessionViewModel
import com.example.ui.reader.ReaderUiState
import com.example.ui.reader.ReaderViewModel
import com.example.ui.reader.WordSaveFeedbackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TechnicalAuditRegressionTest {

    // -------------------------------------------------------------------------
    // 1. UrlValidator (HTTPS-only, credential/injection/length hardening)
    // -------------------------------------------------------------------------

    @Test
    fun urlValidator_acceptsValidHttpsAndRejectsUnsafeSchemesOrMalformedUrls() {
        assertEquals(
            "https://github.com/example/app/releases/latest/download/app.apk",
            UrlValidator.sanitizeHttpsUrlOrNull("  https://github.com/example/app/releases/latest/download/app.apk  ")
        )
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull(null))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull(""))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("   "))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("http://example.com/app.apk"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("javascript:alert(1)"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("file:///etc/passwd"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("content://com.example/secret"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("intent://example.com#Intent;end"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("https://user:pass@example.com/file"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("https://example.com/bad path"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("https://example.com/\nheader"))
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull("https://"))
        val tooLong = "https://example.com/" + "a".repeat(2049)
        assertNull(UrlValidator.sanitizeHttpsUrlOrNull(tooLong))
    }

    // -------------------------------------------------------------------------
    // 2. ExamRepository (validation, corruption backup/recovery, honest save failure)
    // -------------------------------------------------------------------------

    private fun sampleExam(
        examId: String = "sample_exam",
        timeLimitMinutes: Int = 70,
        questions: List<ExamQuestion> = listOf(
            ExamQuestion(
                number = 1,
                groupId = "g1",
                options = listOf("A", "B", "C", "D"),
                correctIndex = 1
            ),
            ExamQuestion(
                number = 2,
                groupId = "g1",
                options = listOf("A", "B", "C", "D"),
                correctIndex = 3
            )
        ),
        groups: List<ExamGroup> = listOf(ExamGroup(groupId = "g1", pointsPerQuestion = 2))
    ) = ExamDocument(
        examId = examId,
        titleKo = "샘플 시험",
        timeLimitMinutes = timeLimitMinutes,
        totalPoints = 4,
        groups = groups,
        questions = questions
    )

    @Test
    fun examRepository_validatesExamDocumentStrictly() {
        assertTrue(ExamRepository.isValidExamDocument(sampleExam()))
        assertFalse(ExamRepository.isValidExamDocument(sampleExam(examId = " ")))
        assertFalse(ExamRepository.isValidExamDocument(sampleExam(timeLimitMinutes = 0)))
        assertFalse(ExamRepository.isValidExamDocument(sampleExam(questions = emptyList())))
        // Duplicate question number
        assertFalse(
            ExamRepository.isValidExamDocument(
                sampleExam(
                    questions = listOf(
                        ExamQuestion(number = 1, groupId = "g1", options = listOf("A", "B"), correctIndex = 0),
                        ExamQuestion(number = 1, groupId = "g1", options = listOf("C", "D"), correctIndex = 1)
                    )
                )
            )
        )
        // Out-of-bounds correctIndex
        assertFalse(
            ExamRepository.isValidExamDocument(
                sampleExam(
                    questions = listOf(
                        ExamQuestion(number = 1, groupId = "g1", options = listOf("A", "B"), correctIndex = 2)
                    )
                )
            )
        )
        // Unknown groupId reference
        assertFalse(
            ExamRepository.isValidExamDocument(
                sampleExam(
                    questions = listOf(
                        ExamQuestion(number = 1, groupId = "missing_group", options = listOf("A", "B"), correctIndex = 0)
                    )
                )
            )
        )
    }

    @Test
    fun examRepository_evaluateAttemptFiltersInvalidAnswersAndFlags() {
        val exam = sampleExam()
        val attempt = ExamRepository.evaluateAttempt(
            exam = exam,
            mode = ExamMode.TIMED_EXAM,
            answers = mapOf(
                1 to 1,    // valid & correct (+2)
                2 to 99,   // invalid option index -> stripped
                999 to 0   // unknown question -> stripped
            ),
            flaggedQuestions = setOf(1, 999),
            elapsedSeconds = -10
        )
        assertEquals(mapOf(1 to 1), attempt.answers)
        assertEquals(setOf(1), attempt.flaggedQuestions)
        assertEquals(2, attempt.score)
        assertEquals(1, attempt.correctCount)
        assertEquals(0, attempt.elapsedSeconds)
    }

    @Test
    fun examRepository_preservesCorruptStateAndRecoversFromBackup() = runBlocking {
        val tempDir = Files.createTempDirectory("exam_corrupt_test").toFile()
        try {
            val stateFile = File(tempDir, "exam_state.json")
            val backupFile = File(tempDir, "exam_state.json.bak")
            val goodState = ExamPersistenceState(
                attemptsByExamId = mapOf(
                    "sample_exam" to listOf(
                        ExamAttempt(
                            attemptId = "att-1",
                            examId = "sample_exam",
                            score = 88,
                            totalPoints = 100
                        )
                    )
                )
            )
            stateFile.writeText("{not valid json!!!", Charsets.UTF_8)
            backupFile.writeText(Json.encodeToString(goodState), Charsets.UTF_8)

            val repo = ExamRepository(
                readAssetText = { "" },
                stateFile = stateFile,
                ioDispatcher = Dispatchers.Unconfined
            )
            val recovered = repo.ensurePersistenceLoaded()
            assertEquals(1, recovered.attemptsFor("sample_exam").size)
            assertEquals(88, recovered.bestAttempt("sample_exam")?.score)

            val corruptCopies = tempDir.listFiles()?.filter { it.name.startsWith("exam_state.json.corrupt-") }.orEmpty()
            assertTrue("Expected corrupt copy to be preserved", corruptCopies.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun examRepository_doesNotPublishStateWhenDiskWriteFails() = runBlocking {
        val tempDir = Files.createTempDirectory("exam_fail_write_test").toFile()
        try {
            // Make stateFile a non-empty directory so both FileOutputStream and POSIX renameTo fail
            val stateDirAsFile = File(tempDir, "exam_state.json").apply {
                mkdirs()
                File(this, "sentinel").writeText("lock")
            }
            val repo = ExamRepository(
                readAssetText = { "" },
                stateFile = stateDirAsFile,
                ioDispatcher = Dispatchers.Unconfined
            )
            val draftResult = repo.saveDraft(ExamDraft(examId = "sample_exam", answers = mapOf(1 to 0)))
            assertTrue(draftResult.isFailure)
            assertTrue(repo.persistenceState.value.draftsByExamId.isEmpty())

            var submitThrew = false
            try {
                repo.submitExam(
                    exam = sampleExam(),
                    mode = ExamMode.TIMED_EXAM,
                    answers = mapOf(1 to 1),
                    flaggedQuestions = emptySet(),
                    elapsedSeconds = 60
                )
            } catch (_: IOException) {
                submitThrew = true
            }
            assertTrue("submitExam must throw when disk write fails", submitThrew)
            assertTrue(repo.persistenceState.value.attemptsByExamId.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // -------------------------------------------------------------------------
    // 3. ExamSessionViewModel (wall-clock timer, legacy draft, validation, rollback)
    // -------------------------------------------------------------------------

    @Test
    fun examSessionViewModel_computeClockValuesTracksWallClockAccurately() {
        val total = 70 * 60
        val start = 1_000_000L
        val deadline = start + total * 1_000L

        // After 30 minutes in background
        val (rem30, el30) = ExamSessionViewModel.computeClockValues(
            mode = ExamMode.TIMED_EXAM,
            totalSeconds = total,
            sessionStartedAtMillis = start,
            deadlineAtMillis = deadline,
            nowMillis = start + 30 * 60 * 1_000L
        )
        assertEquals(40 * 60, rem30)
        assertEquals(30 * 60, el30)

        // Past deadline -> clamped to 0 remaining, full elapsed
        val (remPast, elPast) = ExamSessionViewModel.computeClockValues(
            mode = ExamMode.TIMED_EXAM,
            totalSeconds = total,
            sessionStartedAtMillis = start,
            deadlineAtMillis = deadline,
            nowMillis = deadline + 120_000L
        )
        assertEquals(0, remPast)
        assertEquals(total, elPast)

        // Free review counts elapsed monotonically
        val (remFree, elFree) = ExamSessionViewModel.computeClockValues(
            mode = ExamMode.FREE_REVIEW,
            totalSeconds = total,
            sessionStartedAtMillis = start,
            deadlineAtMillis = 0L,
            nowMillis = start + 125_000L
        )
        assertEquals(total, remFree)
        assertEquals(125, elFree)
    }

    @Test
    fun examSessionViewModel_anchorsLegacyDraftValidatesAnswersAndRollsBackFailedSubmit() = runBlocking {
        val tempDir = Files.createTempDirectory("exam_vm_test").toFile()
        try {
            val exam = sampleExam(timeLimitMinutes = 10)
            val manifestJson = """{"schemaVersion":1,"exams":[{"examId":"sample_exam","fileName":"sample.json","titleKo":"샘플","questionCount":2,"timeLimitMinutes":10,"totalPoints":4,"verified":true}]}"""
            val examJson = Json.encodeToString(exam)
            val stateFile = File(tempDir, "exam_state.json")
            val legacyDraft = ExamDraft(
                examId = "sample_exam",
                mode = ExamMode.TIMED_EXAM,
                currentIndex = 0,
                answers = mapOf(1 to 1),
                remainingSeconds = 300,
                elapsedSeconds = 300,
                sessionStartedAtMillis = 0L,
                deadlineAtMillis = 0L
            )
            stateFile.writeText(
                Json.encodeToString(ExamPersistenceState(draftsByExamId = mapOf("sample_exam" to legacyDraft))),
                Charsets.UTF_8
            )

            val clock = AtomicLong(2_000_000L)
            val repo = ExamRepository(
                readAssetText = { path -> if (path.endsWith("manifest.json")) manifestJson else examJson },
                stateFile = stateFile,
                ioDispatcher = Dispatchers.Unconfined
            )
            val vm = ExamSessionViewModel(
                examId = "sample_exam",
                requestedMode = ExamMode.TIMED_EXAM,
                restartSession = false,
                examRepository = repo,
                clockMillis = { clock.get() }
            )
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            val active = vm.uiState.value as ExamSessionUiState.Active
            assertEquals(2_000_000L + 300_000L, active.deadlineAtMillis)
            assertEquals(300, active.remainingSeconds)

            // Reject invalid option index and unknown question
            vm.selectAnswer(questionNumber = 1, optionIndex = 99)
            vm.selectAnswer(questionNumber = 999, optionIndex = 0)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val afterInvalid = vm.uiState.value as ExamSessionUiState.Active
            assertEquals(mapOf(1 to 1), afterInvalid.answers)

            // Simulate background jump of 120 seconds
            clock.addAndGet(120_000L)
            vm.syncClock(persistPeriodic = false)
            val afterBg = vm.uiState.value as ExamSessionUiState.Active
            assertEquals(180, afterBg.remainingSeconds)

            // Force disk write failure during submit -> must roll back isSubmitting & report SUBMIT_FAILED
            stateFile.delete()
            stateFile.mkdirs()
            File(stateFile, "sentinel").writeText("lock")
            var submitted = false
            vm.submitExam { submitted = true }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val afterFail = vm.uiState.value as ExamSessionUiState.Active
            assertFalse(submitted)
            assertFalse(afterFail.isSubmitting)
            assertEquals(ExamPersistenceError.SUBMIT_FAILED, afterFail.persistenceError)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // -------------------------------------------------------------------------
    // 4. BackupManager (size cap, credential rejection, schema/ref validation, v1 compat)
    // -------------------------------------------------------------------------

    private fun validV1Payload() = BackupPayload(
        backupVersion = 1,
        backupId = "bk-test-1",
        exportedAt = 1_735_000_000_000L,
        readings = listOf(
            ReadingBackupDto(
                id = "r1",
                title = "제목",
                topic = "주제",
                level = "LEVEL_4",
                passage = "본문입니다.",
                createdAt = 1_735_000_000_000L
            )
        ),
        questions = listOf(
            QuestionBackupDto(
                id = "q1",
                readingId = "r1",
                type = "MAIN_IDEA",
                text = "질문?",
                options = listOf("1", "2", "3", "4"),
                correctAnswer = 2
            )
        ),
        userProgress = listOf(
            UserProgressBackupDto(
                readingId = "r1",
                answers = mapOf("q1" to 2),
                score = 1,
                completedAt = 1_735_000_001_000L
            )
        ),
        flashcards = listOf(
            FlashcardBackupDto(
                headword = "노력하다",
                normalizedKey = "노력하다",
                status = FlashcardEntity.STATUS_ACTIVE,
                cardState = FlashcardEntity.STATE_REVIEW,
                difficulty = 5.0
            )
        ),
        reviewLogs = listOf(
            ReviewLogBackupDto(
                cardNormalizedKey = "노력하다",
                rating = 3,
                reviewedAtEpochMs = 1_735_000_002_000L,
                studyDayKey = "2024-12-24",
                prevState = FlashcardEntity.STATE_NEW,
                prevDifficulty = 5.0
            )
        )
    )

    @Test
    fun backupManager_acceptsValidV1AndRejectsUnsafeOrCorruptBackups() {
        val validJson = Json.encodeToString(validV1Payload())
        assertTrue(BackupManager.parseAndValidateSync(validJson).isSuccess)
        assertTrue(
            BackupManager.parseAndValidateStreamSync(
                ByteArrayInputStream(validJson.toByteArray(Charsets.UTF_8))
            ).isSuccess
        )

        // Oversized stream rejected without allocating unbounded memory
        val endlessStream = object : InputStream() {
            private var emitted = 0L
            override fun read(): Int = 'a'.code
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (emitted > BackupManager.MAX_BACKUP_BYTES + 1024L) return -1
                b.fill('a'.code.toByte(), off, off + len)
                emitted += len
                return len
            }
        }
        assertTrue(BackupManager.parseAndValidateStreamSync(endlessStream).isFailure)

        // Forbidden credential keys at root and nested inside preferences
        val rootSecret = """{"backupVersion":1,"exportedAt":1000,"gemini_api_key":"secret"}"""
        assertTrue(BackupManager.parseAndValidateSync(rootSecret).isFailure)
        val nestedSecret = """{"backupVersion":1,"exportedAt":1000,"preferences":{"appTheme":"DARK","language":"en","apiKey":"secret"}}"""
        assertTrue(BackupManager.parseAndValidateSync(nestedSecret).isFailure)

        // Duplicate flashcard normalizedKey
        val dupCards = validV1Payload().copy(
            flashcards = listOf(
                FlashcardBackupDto(headword = "노력하다", normalizedKey = "노력하다"),
                FlashcardBackupDto(headword = "노력하다", normalizedKey = " 노력하다 ")
            )
        )
        assertTrue(BackupManager.parseAndValidateSync(Json.encodeToString(dupCards)).isFailure)

        // Invalid question correctAnswer
        val badQuestion = validV1Payload().copy(
            questions = listOf(validV1Payload().questions.first().copy(correctAnswer = 5))
        )
        assertTrue(BackupManager.parseAndValidateSync(Json.encodeToString(badQuestion)).isFailure)

        // Out-of-bounds userProgress answer
        val badProgress = validV1Payload().copy(
            userProgress = listOf(validV1Payload().userProgress.first().copy(answers = mapOf("q1" to 4)))
        )
        assertTrue(BackupManager.parseAndValidateSync(Json.encodeToString(badProgress)).isFailure)

        // Invalid flashcard status / cardState / NaN difficulty
        assertTrue(BackupManager.validatePayloadCatching(
            validV1Payload().copy(flashcards = listOf(FlashcardBackupDto(headword = "a", normalizedKey = "a", status = "BROKEN")))
        ).isFailure)
        assertTrue(BackupManager.validatePayloadCatching(
            validV1Payload().copy(flashcards = listOf(FlashcardBackupDto(headword = "a", normalizedKey = "a", cardState = "UNKNOWN")))
        ).isFailure)
        assertTrue(BackupManager.validatePayloadCatching(
            validV1Payload().copy(flashcards = listOf(FlashcardBackupDto(headword = "a", normalizedKey = "a", difficulty = Double.NaN)))
        ).isFailure)

        // Invalid review log prevState & unknown card reference
        assertTrue(BackupManager.validatePayloadCatching(
            validV1Payload().copy(reviewLogs = listOf(validV1Payload().reviewLogs.first().copy(prevState = "BAD")))
        ).isFailure)
        assertTrue(BackupManager.validatePayloadCatching(
            validV1Payload().copy(reviewLogs = listOf(validV1Payload().reviewLogs.first().copy(cardNormalizedKey = "missing")))
        ).isFailure)
    }

    private fun BackupManager.Companion.validatePayloadCatching(payload: BackupPayload): Result<Unit> =
        runCatching { validatePayload(payload) }

    // -------------------------------------------------------------------------
    // 5. ApiKeyDataStore (encrypted persistence, no plaintext stored)
    // -------------------------------------------------------------------------

    @Test
    fun apiKeyDataStore_completeOnboardingEncryptsKeyAndSetsCompleted() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = TopikDataLocator.provideSettingsDataStore(context)
        val rawKey = "AIzaSyTestKeyForAuditVerification_123456"
        try {
            val result = store.completeOnboarding(rawKey)
            assertTrue(result.isSuccess)
            assertEquals(rawKey, store.apiKeyFlow.first())
            assertTrue(store.onboardingCompletedFlow.first())
            assertFalse("Plaintext API key must never be stored in DataStore", store.hasPlaintextApiKeyStoredForTest())
            assertTrue("Encrypted API key should use v1: prefix", store.encryptedApiKeyStoredValueForTest()?.startsWith("v1:") == true)
        } finally {
            store.saveApiKey("")
            store.setOnboardingCompleted(false)
        }
    }

    // -------------------------------------------------------------------------
    // 6. ReaderViewModel & StudyTimeRecorder (honest failure reporting & bounds check)
    // -------------------------------------------------------------------------

    @Test
    fun readerViewModel_ignoresInvalidOptionAndReportsPersistenceFailures() {
        val reading = Reading(
            id = "r-audit",
            title = "테스트 글",
            topic = "경제",
            level = TopikLevel.LEVEL_4,
            passage = "한국어 지문입니다."
        )
        val question = Question(
            id = "q-audit-1",
            readingId = "r-audit",
            type = TopikQuestionType.MAIN_IDEA,
            text = "무엇에 대한 글입니까?",
            options = listOf("선택1", "선택2", "선택3", "선택4"),
            correctAnswer = 0,
            explanation = "해설",
            evidence = "근거"
        )
        val failProgress = AtomicBoolean(true)
        val failVocab = AtomicBoolean(true)
        val fakeReadingRepo = FakeReadingRepository(
            aggregate = ReadingWithQuestions(reading, listOf(question)),
            failProgressSave = failProgress
        )
        val fakeVocabRepo = FakeVocabularyRepository(failSave = failVocab)

        val vm = ReaderViewModel(
            readingId = "r-audit",
            readingRepository = fakeReadingRepo,
            vocabularyRepository = fakeVocabRepo
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // Invalid option index must be ignored (no save attempted, no error feedback)
        vm.selectAnswer("q-audit-1", 99)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, fakeReadingRepo.saveProgressCalls)
        assertNull(vm.wordSaveFeedback.value)

        // Persistence failure on valid answer must emit PROGRESS_SAVE_ERROR
        vm.selectAnswer("q-audit-1", 1)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, fakeReadingRepo.saveProgressCalls)
        assertEquals(WordSaveFeedbackType.PROGRESS_SAVE_ERROR, vm.wordSaveFeedback.value?.type)

        // Persistence failure on vocab save must emit SAVE_ERROR
        vm.saveWordToVocabulary("지문", "한국어 지문입니다.")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(WordSaveFeedbackType.SAVE_ERROR, vm.wordSaveFeedback.value?.type)
    }

    @Test
    fun studyTimeRecorder_recordsPersistenceFailureTimestamp() {
        val fakeReadingRepo = FakeReadingRepository(
            aggregate = null,
            failStudySeconds = true
        )
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val recorder = StudyTimeRecorder(
                readingRepository = fakeReadingRepo,
                ioDispatcher = executor.asCoroutineDispatcher(),
                clockMs = { 999_000L }
            )
            assertNull(recorder.lastPersistenceFailureAtMs.value)
            recorder.recordStudySecondsAsync(seconds = 30L, readingId = "r-1")
            // Wait up to 2s for single-thread executor to process the task
            val deadline = System.currentTimeMillis() + 2_000L
            while (recorder.lastPersistenceFailureAtMs.value == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(15L)
            }
            assertEquals(999_000L, recorder.lastPersistenceFailureAtMs.value)
            recorder.clearPersistenceFailure()
            assertNull(recorder.lastPersistenceFailureAtMs.value)
        } finally {
            executor.shutdownNow()
        }
    }

    // Minimal fakes for ReaderViewModel & StudyTimeRecorder tests
    private class FakeReadingRepository(
        private val aggregate: ReadingWithQuestions?,
        private val failProgressSave: AtomicBoolean = AtomicBoolean(false),
        private val failStudySeconds: Boolean = false
    ) : ReadingRepository {
        var saveProgressCalls = 0
        private val flow = MutableStateFlow(aggregate)

        override fun getAllReadings(): Flow<List<Reading>> = flowOf(listOfNotNull(aggregate?.reading))
        override fun getReadingSummaries(limit: Int): Flow<List<ReadingSummary>> = flowOf(emptyList())
        override fun getReadingSummariesByDayRange(startMillis: Long, endMillis: Long): Flow<List<ReadingSummary>> = flowOf(emptyList())
        override fun getReadingCountFlow(): Flow<Int> = flowOf(if (aggregate == null) 0 else 1)
        override suspend fun getReadingCount(): Int = if (aggregate == null) 0 else 1
        override fun getSavedArticleSummaries(limit: Int): Flow<List<SavedArticleSummary>> = flowOf(emptyList())
        override fun getSavedArticleCountFlow(): Flow<Int> = flowOf(0)
        override fun getReadingsByLevel(level: TopikLevel): Flow<List<Reading>> = flowOf(emptyList())
        override fun getReadingWithQuestions(readingId: String): Flow<ReadingWithQuestions?> = flow
        override fun getCachedReading(readingId: String): ReadingWithQuestions? = aggregate
        override suspend fun generateAndSaveReading(topic: String, level: TopikLevel): Result<ReadingWithQuestions> =
            Result.failure(UnsupportedOperationException())

        override suspend fun saveUserProgress(readingId: String, answers: Map<String, Int>, score: Int) {
            saveProgressCalls += 1
            if (failProgressSave.get()) throw IOException("Disk full")
        }

        override suspend fun updateQuestionExplanations(explanationsByQuestionId: Map<String, String>) {}
        override fun getUserProgress(readingId: String): Flow<UserProgress?> = flowOf(null)
        override fun getActivityTimestamps(): Flow<List<Long>> = flowOf(emptyList())
        override fun getQualifiedStudyDates(): Flow<List<String>> = flowOf(emptyList())
        override suspend fun refreshStaleStudyStats(timestampMillis: Long) {}
        override fun getStudyStats(): Flow<StudyStatsSnapshot> = flowOf(StudyStatsSnapshot())
        override fun getTotalStudySeconds(): Flow<Long> = flowOf(0L)
        override suspend fun addStudySeconds(deltaSeconds: Long, timestampMillis: Long, readingId: String?) {
            if (failStudySeconds) throw IOException("SQLite write failed")
        }

        override suspend fun completeArticleQuiz(
            readingId: String,
            sessionSeconds: Long,
            correctCount: Int,
            totalQuestions: Int,
            timestampMillis: Long
        ): QuizBonusEvent? = null

        override suspend fun deleteReading(readingId: String) {}
    }

    private class FakeVocabularyRepository(
        private val failSave: AtomicBoolean = AtomicBoolean(false)
    ) : VocabularyRepository {
        override fun getVocabulary(filter: VocabularyFilter): Flow<List<Vocabulary>> = flowOf(emptyList())
        override fun getVocabularyForReading(readingId: String, limit: Int): Flow<List<Vocabulary>> = flowOf(emptyList())
        override fun getVocabularyCountForReading(readingId: String): Flow<Int> = flowOf(0)
        override fun searchVocabulary(query: String): Flow<List<Vocabulary>> = flowOf(emptyList())
        override fun getPendingExportVocabulary(): Flow<List<Vocabulary>> = flowOf(emptyList())
        override suspend fun updateLearningStatus(id: String, status: LearningStatus) {}
        override suspend fun updateExportStatus(id: String, status: ExportStatus) {}
        override suspend fun updateExportStatusBatch(ids: List<String>, status: ExportStatus) {}
        override suspend fun updateTranslation(
            id: String,
            translation: String,
            transcription: String,
            status: TranslationStatus,
            word: String,
            example: String
        ) {}
        override suspend fun updateMeaning(id: String, translation: String, status: TranslationStatus) {}
        override suspend fun updateWordAndMeaning(id: String, word: String, translation: String, status: TranslationStatus) {}
        override suspend fun existsForReading(readingId: String, word: String): Boolean = false
        override suspend fun saveVocabulary(vocabulary: Vocabulary) {
            if (failSave.get()) throw IOException("Vocabulary write failed")
        }
        override suspend fun saveAll(items: List<Vocabulary>) {}
        override suspend fun deleteVocabulary(id: String) {}
    }
}
