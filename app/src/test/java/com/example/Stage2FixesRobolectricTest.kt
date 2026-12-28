package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.TopikDataLocator
import com.example.data.backup.BackupManager
import com.example.data.local.AppLanguage
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.ui.common.LocalDayUtil
import com.example.ui.reader.ReaderViewModel
import com.example.ui.reader.WordSaveFeedbackType
import com.example.ui.saved.ArticleVocabularyScreen
import com.example.ui.saved.SavedVocabularyViewModel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class Stage2FixesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun editMeaningModalUpdatesOnlyTranslationAndDisablesSaveWhenBlank() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)
        val readingId = "stage2-edit-reading"
        val vocabId = "stage2-edit-vocab-1"

        runBlocking(Dispatchers.IO) {
            db.readingDao().insertReading(
                ReadingEntity(
                    id = readingId,
                    title = "테스트 기사",
                    topic = "주제",
                    level = TopikLevel.LEVEL_4.displayName,
                    passage = "본문입니다.",
                    createdAt = 1_000L
                )
            )
            db.vocabularyDao().insertVocabulary(
                VocabularyEntity(
                    id = vocabId,
                    word = "집중력",
                    translation = "old meaning",
                    transcription = "[집쭝녁]",
                    example = "집중력이 높다.",
                    exampleTranslation = "High concentration.",
                    translationStatus = TranslationStatus.Translated.name,
                    learningStatus = LearningStatus.Learning.name,
                    exportStatus = ExportStatus.NeedsExport.name,
                    sourceReadingId = readingId,
                    createdAt = 1_000L,
                    updatedAt = 1_000L
                )
            )
        }

        val vm = SavedVocabularyViewModel(readingRepo, vocabRepo)
        composeRule.setContent {
            MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, appLanguage = AppLanguage.ENGLISH) {
                ArticleVocabularyScreen(
                    readingId = readingId,
                    readingTitle = "테스트 기사",
                    viewModel = vm,
                    onBackClick = {}
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("article_vocab_row_$vocabId").fetchSemanticsNodes().isNotEmpty()
        }

        // Tap word row -> opens Edit Meaning modal with read-only Korean word
        composeRule.onNodeWithTag("article_vocab_row_$vocabId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_meaning_modal").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_meaning_word").assertTextEquals("집중력")

        // Clearing meaning disables Save
        composeRule.onNodeWithTag("edit_meaning_input").performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_meaning_save_btn").assertIsNotEnabled()

        // Entering new meaning, then clearing Korean word also disables Save
        composeRule.onNodeWithTag("edit_meaning_input").performTextInput("concentration, focus")
        composeRule.onNodeWithTag("edit_meaning_word").performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_meaning_save_btn").assertIsNotEnabled()

        // Restoring/editing Korean word enables Save and updates both word & translation
        composeRule.onNodeWithTag("edit_meaning_word").performTextInput("집중")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_meaning_save_btn").assertIsEnabled().performClick()

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            composeRule.onAllNodesWithTag("edit_meaning_modal").fetchSemanticsNodes().isEmpty()
        }

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            val saved = runBlocking(Dispatchers.IO) { db.vocabularyDao().getById(vocabId).first() }
            saved?.word == "집중" && saved.translation == "concentration, focus"
        }

        runBlocking(Dispatchers.IO) {
            val saved = db.vocabularyDao().getById(vocabId).first()!!
            assertEquals("집중", saved.word)
            assertEquals("concentration, focus", saved.translation)
            assertEquals("[집쭝녁]", saved.transcription)
            assertEquals("집중력이 높다.", saved.example)
            assertEquals(TranslationStatus.Translated.name, saved.translationStatus)
        }
    }

    @Test
    fun duplicateWordGuardPreventsDuplicateInsertAndEmitsFeedback() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)
        val vocabRepo = TopikDataLocator.provideVocabularyRepository(context)
        val readingId = "stage2-dup-reading"

        runBlocking(Dispatchers.IO) {
            db.vocabularyDao().deleteAllVocabulary()
            db.readingDao().insertReading(
                ReadingEntity(
                    id = readingId,
                    title = "중복 테스트",
                    topic = "어휘",
                    level = TopikLevel.LEVEL_3.displayName,
                    passage = "독서는 즐겁다.",
                    createdAt = 2_000L
                )
            )
        }

        val vm = ReaderViewModel(readingId, readingRepo, vocabRepo)
        vm.saveWordToVocabulary("독서", "독서는 즐겁다.")
        waitForCondition { vm.wordSaveFeedback.value?.type == WordSaveFeedbackType.SAVED }

        vm.saveWordToVocabulary("  독서  ", "독서는 즐겁다.")
        waitForCondition { vm.wordSaveFeedback.value?.type == WordSaveFeedbackType.ALREADY_SAVED }

        runBlocking(Dispatchers.IO) {
            val count = db.vocabularyDao().getVocabularyCountForReading(readingId).first()
            assertEquals(1, count)
        }
    }

    @Test
    fun staleRolloverRefreshResetsWeeklyCookiesAndBrokenStreak() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val readingRepo = TopikDataLocator.provideReadingRepository(context)

        val now = System.currentTimeMillis()
        val oldDate = LocalDayUtil.dateStringFromEpochDay(LocalDayUtil.epochDayFromTimestamp(now) - 10L)
        val oldWeek = LocalDayUtil.localIsoWeekId(now - 14L * LocalDayUtil.MILLIS_PER_DAY)

        runBlocking(Dispatchers.IO) {
            db.studyStatsDao().upsert(
                StudyStatsEntity(
                    totalStudySeconds = 1200L,
                    totalCookies = 20,
                    pendingSeconds = 15L,
                    weeklyCookies = 20,
                    articlesReadCount = 2,
                    currentStreakDays = 4,
                    bestStreakDays = 4,
                    todayActiveSeconds = 600L,
                    lastStreakDate = oldDate,
                    lastQualifiedStreakDate = oldDate,
                    lastResetWeekId = oldWeek,
                    updatedAt = now - 10L * LocalDayUtil.MILLIS_PER_DAY
                )
            )
            readingRepo.refreshStaleStudyStats(now)
            val refreshed = db.studyStatsDao().getStats()!!
            assertEquals(0, refreshed.weeklyCookies)
            assertEquals(0, refreshed.currentStreakDays)
            assertEquals(0L, refreshed.todayActiveSeconds)
            assertEquals(4, refreshed.bestStreakDays)
            assertEquals(20, refreshed.totalCookies)
            assertEquals(LocalDayUtil.localIsoWeekId(now), refreshed.lastResetWeekId)
        }
    }

    @Test
    fun backupExportExcludesApiKeyRejectsInvalidJsonAndRestoresAtomicallyPreservingApiKey() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val manager = BackupManager(db, dataStore)

        val secretKey = "AIzaSy-SUPER-SECRET-TEST-KEY-999"
        val readingId = "backup-reading-1"
        val now = System.currentTimeMillis()
        val todayStr = LocalDayUtil.localDateString(now)

        runBlocking(Dispatchers.IO) {
            dataStore.saveApiKey(secretKey)
            dataStore.saveAppTheme(AppTheme.WARM_CHARCOAL)
            dataStore.saveLanguage(AppLanguage.RUSSIAN)

            db.userProgressDao().deleteAllProgress()
            db.questionDao().deleteAllQuestions()
            db.vocabularyDao().deleteAllVocabulary()
            db.readingDao().deleteAllReadings()
            db.studyStatsDao().deleteAllStats()
            db.studyStatsDao().deleteAllQualifiedDates()

            db.readingDao().insertReading(
                ReadingEntity(
                    id = readingId,
                    title = "백업 기사",
                    topic = "백업",
                    level = TopikLevel.LEVEL_4.displayName,
                    passage = "백업 본문입니다.",
                    createdAt = now,
                    quizBonusClaimed = true,
                    studySeconds = 360L,
                    reviewBonusClaimed = true,
                    reviewActiveSeconds = 95L
                )
            )
            db.questionDao().insertQuestion(
                QuestionEntity(
                    id = "backup-q1",
                    readingId = readingId,
                    type = TopikQuestionType.MAIN_IDEA.name,
                    text = "질문 1",
                    options = listOf("A", "B", "C", "D"),
                    correctAnswer = 2,
                    explanation = "Agent 2 explanation",
                    evidence = "백업 본문입니다."
                )
            )
            db.userProgressDao().insertOrUpdateProgress(
                UserProgressEntity(
                    readingId = readingId,
                    answers = mapOf("backup-q1" to 2),
                    score = 1,
                    completedAt = now
                )
            )
            db.vocabularyDao().insertVocabulary(
                VocabularyEntity(
                    id = "backup-v1",
                    word = "백업",
                    translation = "backup",
                    transcription = "[배겁]",
                    example = "백업 본문입니다.",
                    exampleTranslation = "",
                    translationStatus = TranslationStatus.Translated.name,
                    learningStatus = LearningStatus.Learned.name,
                    exportStatus = ExportStatus.Exported.name,
                    sourceReadingId = readingId,
                    createdAt = now,
                    updatedAt = now
                )
            )
            db.studyStatsDao().addStudySeconds(
                deltaSeconds = 360L,
                currentWeekId = LocalDayUtil.localIsoWeekId(now),
                todayDate = todayStr,
                yesterdayDate = LocalDayUtil.yesterdayDateString(now),
                updatedAt = now
            )
            db.studyStatsDao().awardQuizBonusAndArticle(
                bonusCookies = 6,
                incrementArticlesRead = true,
                currentWeekId = LocalDayUtil.localIsoWeekId(now),
                updatedAt = now
            )

            // 1. Export JSON and verify API key is NEVER included
            val exportedJson = manager.exportToJson(now).getOrThrow()
            assertFalse(exportedJson.contains(secretKey))
            assertFalse(exportedJson.contains("gemini_api_key"))
            assertTrue(exportedJson.contains("\"backupVersion\":1"))
            assertTrue(exportedJson.contains("Agent 2 explanation"))

            // 2. Reject invalid JSON and unsupported version without modifying DB
            assertTrue(manager.parseAndValidate("{not valid json").isFailure)
            assertTrue(manager.parseAndValidate("""{"backupVersion":99,"exportedAt":123}""").isFailure)
            assertTrue(
                manager.parseAndValidate(
                    """{"backupVersion":1,"exportedAt":123,"readings":[],"questions":[{"id":"q1","readingId":"missing","type":"MAIN_IDEA","text":"t","options":["a"],"correctAnswer":0}]}"""
                ).isFailure
            )

            // 3. Mutate local state + rotate API key, then restore backup
            val newSecretKey = "AIzaSy-KEEP-THIS-LOCAL-KEY-777"
            dataStore.saveApiKey(newSecretKey)
            dataStore.saveAppTheme(AppTheme.CRISP_CREAM)
            dataStore.saveLanguage(AppLanguage.ENGLISH)
            db.readingDao().deleteAllReadings()
            db.vocabularyDao().deleteAllVocabulary()
            db.studyStatsDao().deleteAllStats()
            db.studyStatsDao().deleteAllQualifiedDates()

            val payload = manager.parseAndValidate(exportedJson).getOrThrow()
            val firstOutcome = manager.restoreFromPayload(payload, nowMillis = now).getOrThrow()
            assertFalse(firstOutcome.alreadyImported)

            // 4. Verify all Room tables (including review bonus fields) and non-sensitive prefs merged, API key preserved!
            val restoredReading = db.readingDao().getAllReadingsOnce().single()
            assertEquals(true, restoredReading.quizBonusClaimed)
            assertEquals(true, restoredReading.reviewBonusClaimed)
            assertEquals(95L, restoredReading.reviewActiveSeconds)
            assertEquals(360L, restoredReading.studySeconds)
            assertEquals("Agent 2 explanation", db.questionDao().getAllQuestionsOnce().single().explanation)
            assertEquals(1, db.userProgressDao().getAllProgressOnce().size)
            assertEquals("backup", db.vocabularyDao().getAllVocabularyOnce().single().translation)
            assertEquals(11, db.studyStatsDao().getStats()!!.totalCookies)
            assertEquals(listOf(todayStr), db.studyStatsDao().getAllQualifiedDatesOnce())
            assertEquals(true, db.studyStatsDao().isBackupImported(payload.effectiveBackupKey()))
            assertEquals(AppTheme.WARM_CHARCOAL, dataStore.appThemeFlow.first())
            assertEquals(AppLanguage.RUSSIAN, dataStore.languageFlow.first())
            assertEquals(newSecretKey, dataStore.apiKeyFlow.first())

            // 5. Re-importing the exact same backup must NOT double-count cookies or duplicate vocab
            val duplicateOutcome = manager.restoreFromPayload(payload, nowMillis = now).getOrThrow()
            assertTrue(duplicateOutcome.alreadyImported)
            assertEquals(11, db.studyStatsDao().getStats()!!.totalCookies)
            assertEquals(1, db.vocabularyDao().getAllVocabularyOnce().size)

            // 6. Re-importing a brand-new export (different backupId) containing the SAME already-existing reading
            // must NOT inflate totalCookies, totalStudySeconds, or articlesReadCount
            val freshExportSameReadings = payload.copy(backupId = "new-uuid-same-readings")
            val overlapOutcome = manager.restoreFromPayload(freshExportSameReadings, nowMillis = now).getOrThrow()
            assertFalse(overlapOutcome.alreadyImported)
            val afterOverlap = db.studyStatsDao().getStats()!!
            assertEquals(11, afterOverlap.totalCookies)
            assertEquals(360L, afterOverlap.totalStudySeconds)
            assertEquals(1, afterOverlap.articlesReadCount)

            // 7. Merging when current.lastResetWeekId is stale must run weekly rollover (reset weeklyCookies)
            db.studyStatsDao().upsert(
                afterOverlap.copy(
                    weeklyCookies = 25,
                    weeklyValidArticlesCount = 2,
                    weeklySealClaimed = false,
                    weeklyStreakCount = 2,
                    spareCarrotsCount = 1,
                    lastResetWeekId = "2020-W01"
                )
            )
            val staleMergePayload = payload.copy(
                backupId = "new-uuid-rollover-check",
                studyStats = payload.studyStats?.copy(
                    weeklyCookies = 0,
                    weeklyValidArticlesCount = 0,
                    lastResetWeekId = "2020-W01"
                )
            )
            manager.restoreFromPayload(staleMergePayload, nowMillis = now).getOrThrow()
            val afterRollover = db.studyStatsDao().getStats()!!
            assertEquals(0, afterRollover.weeklyCookies)
            assertEquals(0, afterRollover.weeklyValidArticlesCount)
            assertEquals(LocalDayUtil.studyIsoWeekId(now), afterRollover.lastResetWeekId)
            assertEquals(0, afterRollover.weeklyStreakCount)
            assertEquals(0, afterRollover.spareCarrotsCount)
        }
    }

    @Test
    fun backupExportToStreamAndParseAndValidateStreamHandleUtf8BomAndInvalidInput() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = TopikDataLocator.provideDatabase(context)
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val manager = BackupManager(db, dataStore)

        runBlocking {
            db.userProgressDao().deleteAllProgress()
            db.questionDao().deleteAllQuestions()
            db.vocabularyDao().deleteAllVocabulary()
            db.readingDao().deleteAllReadings()
            val now = 1_700_000_000_000L
            db.readingDao().insertReading(
                ReadingEntity(
                    id = "stream-r1",
                    title = "스트리밍 백업 테스트",
                    topic = "성능",
                    level = TopikLevel.LEVEL_4.displayName,
                    passage = "스트리밍 방식으로 JSON을 내보내고 가져옵니다.",
                    createdAt = now
                )
            )

            val output = ByteArrayOutputStream()
            assertTrue(manager.exportToStream(output, nowMillis = now).isSuccess)
            val exportedBytes = output.toByteArray()

            // Round-trip directly from stream
            val parsedDirect = manager.parseAndValidateStream(ByteArrayInputStream(exportedBytes)).getOrThrow()
            assertEquals("stream-r1", parsedDirect.readings.single().id)

            // Round-trip with UTF-8 BOM prefix
            val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + exportedBytes
            val parsedBom = manager.parseAndValidateStream(ByteArrayInputStream(bomBytes)).getOrThrow()
            assertEquals("stream-r1", parsedBom.readings.single().id)

            // Reject invalid JSON stream
            assertTrue(
                manager.parseAndValidateStream(
                    ByteArrayInputStream("{broken".toByteArray(StandardCharsets.UTF_8))
                ).isFailure
            )
            // Reject tiny invalid stream (< 3 bytes)
            assertTrue(
                manager.parseAndValidateStream(
                    ByteArrayInputStream("{}".toByteArray(StandardCharsets.UTF_8))
                ).isFailure
            )
        }
    }

    @Test
    fun apiKeyDataStoreEncryptsKeyOnDiskAndDoesNotPersistPlaintext() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataStore = TopikDataLocator.provideSettingsDataStore(context)
        val secretKey = "AIzaSy-ENCRYPTED-AT-REST-CHECK-42"

        runBlocking(Dispatchers.IO) {
            dataStore.saveApiKey(secretKey)
            assertEquals(secretKey, dataStore.apiKeyFlow.first())
            assertFalse(dataStore.hasPlaintextApiKeyStoredForTest())
            val storedCipher = dataStore.encryptedApiKeyStoredValueForTest()
            assertTrue("Stored key should use v1 AES-GCM prefix", storedCipher?.startsWith("v1:") == true)
            assertFalse("Stored value must not contain plaintext key", storedCipher?.contains(secretKey) == true)

            // Legacy plaintext migration removes plaintext key and encrypts in place
            val legacyKey = "AIzaSy-LEGACY-PLAINTEXT-MIGRATE-99"
            dataStore.seedLegacyPlaintextApiKeyForTest(legacyKey)
            dataStore.migrateLegacyApiKeyIfNeeded()
            assertEquals(legacyKey, dataStore.apiKeyFlow.first())
            assertFalse(dataStore.hasPlaintextApiKeyStoredForTest())
            val migratedCipher = dataStore.encryptedApiKeyStoredValueForTest()
            assertTrue("Migrated key should use v1 AES-GCM prefix", migratedCipher?.startsWith("v1:") == true)
            assertFalse("Migrated value must not contain plaintext key", migratedCipher?.contains(legacyKey) == true)

            dataStore.saveApiKey("")
            assertEquals("", dataStore.apiKeyFlow.first())
        }
    }

    private fun waitForCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50L, TimeUnit.MILLISECONDS)
            if (predicate()) return
            Thread.sleep(20L)
        }
        assertTrue("Condition not met within ${timeoutMs}ms", predicate())
    }
}
