package com.example.data.backup

import androidx.room.withTransaction
import com.example.data.SharedJsonProvider
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.FlashcardStudySettings
import com.example.data.local.TopikDatabase
import com.example.data.local.dao.StudyStatsDao
import com.example.data.local.entity.FlashcardEntity
import com.example.data.local.entity.ImportedBackupEntity
import com.example.data.local.entity.QualifiedStudyDayEntity
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.ReviewLogEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.data.remote.fallback.TopikSeedData
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.TopikLevel
import com.example.domain.model.WeeklyRolloverResult
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

data class RestoreOutcome(
    val alreadyImported: Boolean
)

@Serializable
data class BackupPayload(
    val backupVersion: Int = BackupManager.CURRENT_BACKUP_VERSION,
    val backupId: String = "",
    val exportedAt: Long,
    val readings: List<ReadingBackupDto> = emptyList(),
    val questions: List<QuestionBackupDto> = emptyList(),
    val userProgress: List<UserProgressBackupDto> = emptyList(),
    val vocabulary: List<VocabularyBackupDto> = emptyList(),
    val studyStats: StudyStatsBackupDto? = null,
    val qualifiedStudyDates: List<String> = emptyList(),
    val preferences: BackupPreferencesDto? = null,
    val flashcards: List<FlashcardBackupDto> = emptyList(),
    val reviewLogs: List<ReviewLogBackupDto> = emptyList()
) {
    fun effectiveBackupKey(): String = backupId.trim().ifBlank { "exported_$exportedAt" }
}

@Serializable
data class ReadingBackupDto(
    val id: String,
    val title: String,
    val topic: String,
    val level: String,
    val passage: String,
    val createdAt: Long,
    val quizBonusClaimed: Boolean = false,
    val studySeconds: Long = 0L,
    val reviewBonusClaimed: Boolean = false,
    val reviewActiveSeconds: Long = 0L,
    val isPinned: Boolean = false,
    val isSample: Boolean = false
) {
    fun toEntity(): ReadingEntity = ReadingEntity(
        id = id,
        title = title,
        topic = topic,
        level = level,
        passage = passage,
        createdAt = createdAt,
        quizBonusClaimed = quizBonusClaimed,
        studySeconds = studySeconds.coerceAtLeast(0L),
        reviewBonusClaimed = reviewBonusClaimed,
        reviewActiveSeconds = reviewActiveSeconds.coerceAtLeast(0L),
        isPinned = isPinned
    )

    companion object {
        fun fromEntity(entity: ReadingEntity): ReadingBackupDto = ReadingBackupDto(
            id = entity.id,
            title = entity.title,
            topic = entity.topic,
            level = entity.level,
            passage = entity.passage,
            createdAt = entity.createdAt,
            quizBonusClaimed = entity.quizBonusClaimed,
            studySeconds = entity.studySeconds,
            reviewBonusClaimed = entity.reviewBonusClaimed,
            reviewActiveSeconds = entity.reviewActiveSeconds,
            isPinned = entity.isPinned,
            isSample = entity.id == TopikSeedData.SAMPLE_READING_ID
        )
    }
}

@Serializable
data class QuestionBackupDto(
    val id: String,
    val readingId: String,
    val type: String,
    val text: String,
    val options: List<String>,
    val correctAnswer: Int,
    val explanation: String = "",
    val evidence: String = ""
) {
    fun toEntity(): QuestionEntity = QuestionEntity(
        id = id,
        readingId = readingId,
        type = type,
        text = text,
        options = options,
        correctAnswer = correctAnswer,
        explanation = explanation,
        evidence = evidence
    )

    companion object {
        fun fromEntity(entity: QuestionEntity): QuestionBackupDto = QuestionBackupDto(
            id = entity.id,
            readingId = entity.readingId,
            type = entity.type,
            text = entity.text,
            options = entity.options,
            correctAnswer = entity.correctAnswer,
            explanation = entity.explanation,
            evidence = entity.evidence
        )
    }
}

@Serializable
data class UserProgressBackupDto(
    val readingId: String,
    val answers: Map<String, Int> = emptyMap(),
    val score: Int = 0,
    val completedAt: Long = 0L
) {
    fun toEntity(): UserProgressEntity = UserProgressEntity(
        readingId = readingId,
        answers = answers,
        score = score,
        completedAt = completedAt
    )

    companion object {
        fun fromEntity(entity: UserProgressEntity): UserProgressBackupDto = UserProgressBackupDto(
            readingId = entity.readingId,
            answers = entity.answers,
            score = entity.score,
            completedAt = entity.completedAt
        )
    }
}

@Serializable
data class VocabularyBackupDto(
    val id: String,
    val word: String,
    val translation: String = "",
    val transcription: String = "",
    val example: String = "",
    val exampleTranslation: String = "",
    val translationStatus: String,
    val learningStatus: String,
    val exportStatus: String,
    val sourceReadingId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    fun toEntity(): VocabularyEntity = VocabularyEntity(
        id = id,
        word = word,
        translation = translation,
        transcription = transcription,
        example = example,
        exampleTranslation = exampleTranslation,
        translationStatus = translationStatus,
        learningStatus = learningStatus,
        exportStatus = exportStatus,
        sourceReadingId = sourceReadingId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromEntity(entity: VocabularyEntity): VocabularyBackupDto = VocabularyBackupDto(
            id = entity.id,
            word = entity.word,
            translation = entity.translation,
            transcription = entity.transcription,
            example = entity.example,
            exampleTranslation = entity.exampleTranslation,
            translationStatus = entity.translationStatus,
            learningStatus = entity.learningStatus,
            exportStatus = entity.exportStatus,
            sourceReadingId = entity.sourceReadingId,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}

@Serializable
data class StudyStatsBackupDto(
    val totalStudySeconds: Long = 0L,
    val totalCookies: Int = 0,
    val pendingSeconds: Long = 0L,
    val weeklyCookies: Int = 0,
    val articlesReadCount: Int = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val todayActiveSeconds: Long = 0L,
    val lastStreakDate: String = "",
    val lastQualifiedStreakDate: String = "",
    val lastResetWeekId: String = "",
    val lastFirstBiteDate: String = "",
    val maxObservedEpochMillis: Long = 0L,
    val topik3BonusesToday: Int = 0,
    val lastTopik3BonusDate: String = "",
    val weeklyValidArticlesCount: Int = 0,
    val weeklySealClaimed: Boolean = false,
    val weeklyStreakCount: Int = 0,
    val spareCarrotsCount: Int = 0,
    val completedLevel4PlusCount: Int = 0,
    val completedLevel56Count: Int = 0,
    val updatedAt: Long = 0L
) {
    fun toEntity(): StudyStatsEntity = StudyStatsEntity(
        id = StudyStatsEntity.SINGLETON_ID,
        totalStudySeconds = totalStudySeconds.coerceAtLeast(0L),
        totalCookies = totalCookies.coerceAtLeast(0),
        pendingSeconds = pendingSeconds.coerceAtLeast(0L),
        weeklyCookies = weeklyCookies.coerceAtLeast(0),
        articlesReadCount = articlesReadCount.coerceAtLeast(0),
        currentStreakDays = currentStreakDays.coerceAtLeast(0),
        bestStreakDays = bestStreakDays.coerceAtLeast(0),
        todayActiveSeconds = todayActiveSeconds.coerceAtLeast(0L),
        lastStreakDate = lastStreakDate,
        lastQualifiedStreakDate = lastQualifiedStreakDate,
        lastResetWeekId = lastResetWeekId,
        lastFirstBiteDate = lastFirstBiteDate,
        maxObservedEpochMillis = maxObservedEpochMillis.coerceAtLeast(0L),
        topik3BonusesToday = topik3BonusesToday.coerceAtLeast(0),
        lastTopik3BonusDate = lastTopik3BonusDate,
        weeklyValidArticlesCount = weeklyValidArticlesCount.coerceAtLeast(0),
        weeklySealClaimed = weeklySealClaimed,
        weeklyStreakCount = weeklyStreakCount.coerceAtLeast(0),
        spareCarrotsCount = spareCarrotsCount.coerceAtLeast(0),
        completedLevel4PlusCount = completedLevel4PlusCount.coerceAtLeast(0),
        completedLevel56Count = completedLevel56Count.coerceAtLeast(0),
        updatedAt = updatedAt.coerceAtLeast(0L)
    )

    companion object {
        fun fromEntity(entity: StudyStatsEntity): StudyStatsBackupDto = StudyStatsBackupDto(
            totalStudySeconds = entity.totalStudySeconds,
            totalCookies = entity.totalCookies,
            pendingSeconds = entity.pendingSeconds,
            weeklyCookies = entity.weeklyCookies,
            articlesReadCount = entity.articlesReadCount,
            currentStreakDays = entity.currentStreakDays,
            bestStreakDays = entity.bestStreakDays,
            todayActiveSeconds = entity.todayActiveSeconds,
            lastStreakDate = entity.lastStreakDate,
            lastQualifiedStreakDate = entity.lastQualifiedStreakDate,
            lastResetWeekId = entity.lastResetWeekId,
            lastFirstBiteDate = entity.lastFirstBiteDate,
            maxObservedEpochMillis = entity.maxObservedEpochMillis,
            topik3BonusesToday = entity.topik3BonusesToday,
            lastTopik3BonusDate = entity.lastTopik3BonusDate,
            weeklyValidArticlesCount = entity.weeklyValidArticlesCount,
            weeklySealClaimed = entity.weeklySealClaimed,
            weeklyStreakCount = entity.weeklyStreakCount,
            spareCarrotsCount = entity.spareCarrotsCount,
            completedLevel4PlusCount = entity.completedLevel4PlusCount,
            completedLevel56Count = entity.completedLevel56Count,
            updatedAt = entity.updatedAt
        )
    }
}

/**
 * Strictly non-sensitive application preferences included in local JSON backups.
 * NEVER includes `gemini_api_key` or any secret credential.
 */
@Serializable
data class BackupPreferencesDto(
    val appTheme: String,
    val language: String,
    val readerTextSize: String = "medium",
    val weeklyCookieTarget: Int = 150,
    val reducedMotion: Boolean? = null,
    val winterSnowEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val reminderFrequencyPerDay: Int = 5,
    val reminderWindowStartHour: Int = 9,
    val reminderWindowStartMinute: Int = 30,
    val reminderWindowEndHour: Int = 21,
    val reminderWindowEndMinute: Int = 30,
    val reminderIgnoredCount: Int = 0,
    val reminderPaused: Boolean = false,
    val lastReadingActivityAt: Long = 0L,
    val lastReminderSentAt: Long = 0L,
    val nextReminderTriggerAt: Long = 0L,
    val newYearEventCookies: Int = 0,
    val newYear2026Unlocked: Boolean = false,
    val flashcardRightHanded: Boolean = true,
    val flashcardDailyNewLimit: Int = FlashcardStudySettings.DEFAULT_DAILY_NEW_LIMIT,
    val flashcardDesiredRetention: Double = FlashcardStudySettings.DEFAULT_DESIRED_RETENTION,
    val flashcardBonusNewCount: Int = 0,
    val flashcardBonusStudyDayKey: String = ""
)

@Serializable
data class FlashcardBackupDto(
    val id: Long = 0L,
    val headword: String,
    val normalizedKey: String,
    val pronunciation: String? = null,
    val hanja: String? = null,
    val levelTag: String? = null,
    val meaningRu: String = "",
    val meaningEn: String = "",
    val status: String = FlashcardEntity.STATUS_INBOX,
    val seenCount: Int = 1,
    val sourceArticleIdsJson: String = "[]",
    val examplesJson: String = "[]",
    val note: String? = null,
    val isLeech: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val priorityBoost: Int = 0,
    val cardState: String = FlashcardEntity.STATE_NEW,
    val stabilityLong: Double = 0.0,
    val stabilityShort: Double = 0.0,
    val difficulty: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewEpochMs: Long? = null,
    val dueEpochMs: Long = 0L
) {
    fun toEntity(resetId: Boolean = true): FlashcardEntity = FlashcardEntity(
        id = if (resetId) 0L else id,
        headword = headword,
        normalizedKey = normalizedKey.trim(),
        pronunciation = pronunciation,
        hanja = hanja,
        levelTag = levelTag,
        meaningRu = meaningRu,
        meaningEn = meaningEn,
        status = status,
        seenCount = seenCount.coerceAtLeast(0),
        sourceArticleIdsJson = sourceArticleIdsJson,
        examplesJson = examplesJson,
        note = note,
        isLeech = isLeech,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        priorityBoost = priorityBoost,
        cardState = cardState,
        stabilityLong = stabilityLong.coerceAtLeast(0.0),
        stabilityShort = stabilityShort.coerceAtLeast(0.0),
        difficulty = difficulty,
        reps = reps.coerceAtLeast(0),
        lapses = lapses.coerceAtLeast(0),
        lastReviewEpochMs = lastReviewEpochMs,
        dueEpochMs = dueEpochMs
    )

    companion object {
        fun fromEntity(entity: FlashcardEntity): FlashcardBackupDto = FlashcardBackupDto(
            id = entity.id,
            headword = entity.headword,
            normalizedKey = entity.normalizedKey,
            pronunciation = entity.pronunciation,
            hanja = entity.hanja,
            levelTag = entity.levelTag,
            meaningRu = entity.meaningRu,
            meaningEn = entity.meaningEn,
            status = entity.status,
            seenCount = entity.seenCount,
            sourceArticleIdsJson = entity.sourceArticleIdsJson,
            examplesJson = entity.examplesJson,
            note = entity.note,
            isLeech = entity.isLeech,
            createdAtEpochMs = entity.createdAtEpochMs,
            updatedAtEpochMs = entity.updatedAtEpochMs,
            priorityBoost = entity.priorityBoost,
            cardState = entity.cardState,
            stabilityLong = entity.stabilityLong,
            stabilityShort = entity.stabilityShort,
            difficulty = entity.difficulty,
            reps = entity.reps,
            lapses = entity.lapses,
            lastReviewEpochMs = entity.lastReviewEpochMs,
            dueEpochMs = entity.dueEpochMs
        )
    }
}

@Serializable
data class ReviewLogBackupDto(
    val id: Long = 0L,
    val cardId: Long = 0L,
    val cardNormalizedKey: String = "",
    val rating: Int,
    val reviewedAtEpochMs: Long,
    val studyDayKey: String,
    val prevState: String,
    val prevStabilityLong: Double = 0.0,
    val prevStabilityShort: Double = 0.0,
    val prevDifficulty: Double = 0.0,
    val prevReps: Int = 0,
    val prevLapses: Int = 0,
    val prevLastReviewEpochMs: Long? = null,
    val prevDueEpochMs: Long = 0L,
    val prevIsLeech: Boolean = false
) {
    fun toEntity(mappedCardId: Long): ReviewLogEntity = ReviewLogEntity(
        id = 0L,
        cardId = mappedCardId,
        rating = rating,
        reviewedAtEpochMs = reviewedAtEpochMs,
        studyDayKey = studyDayKey,
        prevState = prevState,
        prevStabilityLong = prevStabilityLong.coerceAtLeast(0.0),
        prevStabilityShort = prevStabilityShort.coerceAtLeast(0.0),
        prevDifficulty = prevDifficulty,
        prevReps = prevReps.coerceAtLeast(0),
        prevLapses = prevLapses.coerceAtLeast(0),
        prevLastReviewEpochMs = prevLastReviewEpochMs,
        prevDueEpochMs = prevDueEpochMs,
        prevIsLeech = prevIsLeech
    )

    companion object {
        fun fromEntity(
            entity: ReviewLogEntity,
            cardNormalizedKey: String
        ): ReviewLogBackupDto = ReviewLogBackupDto(
            id = entity.id,
            cardId = entity.cardId,
            cardNormalizedKey = cardNormalizedKey,
            rating = entity.rating,
            reviewedAtEpochMs = entity.reviewedAtEpochMs,
            studyDayKey = entity.studyDayKey,
            prevState = entity.prevState,
            prevStabilityLong = entity.prevStabilityLong,
            prevStabilityShort = entity.prevStabilityShort,
            prevDifficulty = entity.prevDifficulty,
            prevReps = entity.prevReps,
            prevLapses = entity.prevLapses,
            prevLastReviewEpochMs = entity.prevLastReviewEpochMs,
            prevDueEpochMs = entity.prevDueEpochMs,
            prevIsLeech = entity.prevIsLeech
        )
    }
}

class BackupManager(
    private val database: TopikDatabase,
    private val dataStore: ApiKeyDataStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val backupJson: Json
        get() = SharedJsonProvider.json

    suspend fun exportBackupPayload(nowMillis: Long = System.currentTimeMillis()): BackupPayload =
        withContext(ioDispatcher) {
            val readings = database.readingDao().getAllReadingsOnce().map(ReadingBackupDto::fromEntity)
            val questions = database.questionDao().getAllQuestionsOnce().map(QuestionBackupDto::fromEntity)
            val progress = database.userProgressDao().getAllProgressOnce().map(UserProgressBackupDto::fromEntity)
            val vocabulary = database.vocabularyDao().getAllVocabularyOnce().map(VocabularyBackupDto::fromEntity)
            val studyStats = database.studyStatsDao().getStats()?.let(StudyStatsBackupDto::fromEntity)
            val qualifiedDates = database.studyStatsDao().getAllQualifiedDatesOnce()
            val preferences = dataStore.exportNonSensitivePreferences()
            val flashcardEntities = database.flashcardDao().getAllOnce()
            val normalizedKeyByCardId = flashcardEntities.associate { it.id to it.normalizedKey }
            val flashcards = flashcardEntities.map(FlashcardBackupDto::fromEntity)
            val reviewLogs = database.flashcardDao().getAllReviewLogsOnce().map { log ->
                ReviewLogBackupDto.fromEntity(
                    entity = log,
                    cardNormalizedKey = normalizedKeyByCardId[log.cardId].orEmpty()
                )
            }

            BackupPayload(
                backupVersion = CURRENT_BACKUP_VERSION,
                backupId = UUID.randomUUID().toString(),
                exportedAt = nowMillis,
                readings = readings,
                questions = questions,
                userProgress = progress,
                vocabulary = vocabulary,
                studyStats = studyStats,
                qualifiedStudyDates = qualifiedDates,
                preferences = preferences,
                flashcards = flashcards,
                reviewLogs = reviewLogs
            )
        }

    suspend fun exportToJson(nowMillis: Long = System.currentTimeMillis()): Result<String> =
        withContext(ioDispatcher) {
            runCatching {
                val payload = exportBackupPayload(nowMillis)
                backupJson.encodeToString(payload)
            }
        }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportToStream(
        outputStream: OutputStream,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> = withContext(ioDispatcher) {
        try {
            val payload = exportBackupPayload(nowMillis)
            val buffered = if (outputStream is BufferedOutputStream) {
                outputStream
            } else {
                BufferedOutputStream(outputStream)
            }
            backupJson.encodeToStream(payload, buffered)
            buffered.flush()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun parseAndValidate(rawJson: String): Result<BackupPayload> =
        withContext(ioDispatcher) {
            parseAndValidateSync(rawJson, backupJson)
        }

    suspend fun parseAndValidateStream(inputStream: InputStream): Result<BackupPayload> =
        withContext(ioDispatcher) {
            try {
                parseAndValidateStreamSync(inputStream, backupJson)
            } catch (ce: CancellationException) {
                throw ce
            }
        }

    /**
     * Merges [payload] into the existing local database and non-sensitive preferences.
     * Existing readings, questions, progress, and vocabulary are preserved (`IGNORE` on conflict,
     * with vocabulary additionally deduplicated by `(sourceReadingId, trimmed word)`).
     * Study stats are added to existing totals unless this backup's [BackupPayload.effectiveBackupKey]
     * was already imported, preventing accidental double-counting.
     * `gemini_api_key` is never touched.
     */
    suspend fun restoreFromPayload(
        payload: BackupPayload,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<RestoreOutcome> =
        withContext(ioDispatcher) {
            runCatching {
                validatePayload(payload)
                val backupKey = payload.effectiveBackupKey()
                val legacyAlreadyImported = dataStore.isBackupAlreadyImported(backupKey)

                val readingEntities = payload.readings.map(ReadingBackupDto::toEntity)
                val questionEntities = payload.questions.map(QuestionBackupDto::toEntity)
                val progressEntities = payload.userProgress.map(UserProgressBackupDto::toEntity)
                val progressByReadingId = progressEntities.associateBy { it.readingId }
                val incomingVocab = payload.vocabulary.map(VocabularyBackupDto::toEntity)
                val backupStats = payload.studyStats?.toEntity()
                val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis)

                val qualifiedDatesSet = LinkedHashSet<String>()
                for (date in payload.qualifiedStudyDates) {
                    val trimmed = date.trim()
                    if (trimmed.isNotEmpty() && LocalDayUtil.epochDayFromDateString(trimmed) != null) {
                        qualifiedDatesSet.add(trimmed)
                    }
                }
                backupStats?.lastQualifiedStreakDate?.trim()?.let { lastDate ->
                    if (lastDate.isNotEmpty() && LocalDayUtil.epochDayFromDateString(lastDate) != null) {
                        qualifiedDatesSet.add(lastDate)
                    }
                }
                val qualifiedEntities = qualifiedDatesSet.map { QualifiedStudyDayEntity(date = it) }

                val alreadyImported = database.withTransaction {
                    val insertedBackupRow = database.studyStatsDao().insertImportedBackupIfAbsent(
                        ImportedBackupEntity(
                            backupKey = backupKey,
                            importedAt = nowMillis
                        )
                    )
                    val wasAlreadyImported = legacyAlreadyImported || insertedBackupRow == -1L

                    val existingReadingsBefore = database.readingDao().getAllReadingMergeMetasOnce()
                    val existingReadingsMap = existingReadingsBefore.associateBy { it.id }
                    val hadLocalUserReadings = existingReadingsBefore.any {
                        !TopikSeedData.isSampleReadingId(it.id) || it.quizBonusClaimed || it.studySeconds > 0L
                    }
                    val hasOverlappingUserReading = readingEntities.any { backupReading ->
                        val local = existingReadingsMap[backupReading.id] ?: return@any false
                        !TopikSeedData.isSampleReadingId(backupReading.id) ||
                            local.quizBonusClaimed ||
                            local.studySeconds > 0L
                    }
                    val insertedRowIds = if (readingEntities.isNotEmpty()) {
                        database.readingDao().insertReadingsIfAbsent(readingEntities)
                    } else {
                        emptyList()
                    }
                    val newlyInsertedReadings = readingEntities.filterIndexed { index, _ ->
                        insertedRowIds.getOrNull(index)?.let { it != -1L } == true
                    }
                    if (questionEntities.isNotEmpty()) {
                        database.questionDao().insertQuestionsIfAbsent(questionEntities)
                    }
                    if (progressEntities.isNotEmpty()) {
                        database.userProgressDao().insertAllProgressIfAbsent(progressEntities)
                    }
                    if (incomingVocab.isNotEmpty()) {
                        val existingVocabKeys = database.vocabularyDao().getAllVocabularyDedupKeysOnce()
                        val seenKeys = HashSet<Pair<String?, String>>(existingVocabKeys.size + incomingVocab.size)
                        for (item in existingVocabKeys) {
                            seenKeys.add(item.sourceReadingId to item.word.trim())
                        }
                        val deduplicated = ArrayList<VocabularyEntity>(incomingVocab.size)
                        for (item in incomingVocab) {
                            val key = item.sourceReadingId to item.word.trim()
                            if (seenKeys.add(key)) {
                                deduplicated.add(item)
                            }
                        }
                        if (deduplicated.isNotEmpty()) {
                            database.vocabularyDao().insertAllIfAbsent(deduplicated)
                        }
                    }
                    if (qualifiedEntities.isNotEmpty()) {
                        database.studyStatsDao().insertQualifiedDaysIfAbsent(qualifiedEntities)
                    }
                    if (!wasAlreadyImported && backupStats != null) {
                        val eventSpareCarrotGranted = database.studyStatsDao()
                            .isBackupImported(StudyStatsDao.NEW_YEAR_2026_SPARE_CARROT_KEY) ||
                            payload.preferences?.newYear2026Unlocked == true
                        val current = database.studyStatsDao().getStats()
                        val merged = mergeStudyStats(
                            current = current,
                            backup = backupStats,
                            totalBackupReadings = readingEntities.size,
                            newlyInsertedReadings = newlyInsertedReadings,
                            progressByReadingId = progressByReadingId,
                            hadLocalReadings = hadLocalUserReadings,
                            hasOverlappingUserReading = hasOverlappingUserReading,
                            eventSpareCarrotGranted = eventSpareCarrotGranted,
                            currentWeekId = currentWeekId,
                            nowMillis = nowMillis
                        )
                        database.studyStatsDao().upsert(merged)
                    }
                    if (payload.flashcards.isNotEmpty() || payload.reviewLogs.isNotEmpty()) {
                        val flashcardDao = database.flashcardDao()
                        val existingFlashcards = flashcardDao.getAllOnce()
                        val localIdByNormalizedKey = HashMap<String, Long>(
                            existingFlashcards.size + payload.flashcards.size
                        )
                        for (existing in existingFlashcards) {
                            localIdByNormalizedKey[existing.normalizedKey.trim()] = existing.id
                        }
                        val backupNormalizedKeyByOldId = HashMap<Long, String>(payload.flashcards.size)
                        for (dto in payload.flashcards) {
                            val normKey = dto.normalizedKey.trim()
                            if (normKey.isEmpty()) continue
                            if (dto.id != 0L) {
                                backupNormalizedKeyByOldId[dto.id] = normKey
                            }
                            if (normKey !in localIdByNormalizedKey) {
                                val insertedId = flashcardDao.insertFlashcardIfAbsent(dto.toEntity(resetId = true))
                                if (insertedId != -1L) {
                                    localIdByNormalizedKey[normKey] = insertedId
                                } else {
                                    flashcardDao.getByNormalizedKey(normKey)?.let { existing ->
                                        localIdByNormalizedKey[normKey] = existing.id
                                    }
                                }
                            }
                        }

                        if (payload.reviewLogs.isNotEmpty()) {
                            val existingLogs = flashcardDao.getAllReviewLogsOnce()
                            val seenLogKeys = HashSet<Triple<Long, Long, Int>>(
                                existingLogs.size + payload.reviewLogs.size
                            )
                            for (existing in existingLogs) {
                                seenLogKeys.add(Triple(existing.cardId, existing.reviewedAtEpochMs, existing.rating))
                            }
                            val logsToInsert = ArrayList<ReviewLogEntity>(payload.reviewLogs.size)
                            for (logDto in payload.reviewLogs) {
                                val normKey = logDto.cardNormalizedKey.trim()
                                    .ifEmpty { backupNormalizedKeyByOldId[logDto.cardId].orEmpty() }
                                val mappedCardId = localIdByNormalizedKey[normKey] ?: continue
                                val dedupKey = Triple(mappedCardId, logDto.reviewedAtEpochMs, logDto.rating)
                                if (seenLogKeys.add(dedupKey)) {
                                    logsToInsert.add(logDto.toEntity(mappedCardId = mappedCardId))
                                }
                            }
                            if (logsToInsert.isNotEmpty()) {
                                flashcardDao.insertReviewLogsIgnore(logsToInsert)
                            }
                        }
                    }
                    wasAlreadyImported
                }

                val prefs = payload.preferences
                if (prefs != null) {
                    if (!alreadyImported || !dataStore.isBackupPreferencesApplied(backupKey)) {
                        dataStore.restoreNonSensitivePreferences(prefs, appliedBackupKey = backupKey)
                    }
                } else if (!alreadyImported) {
                    dataStore.requestWidgetRefresh()
                }

                RestoreOutcome(alreadyImported = alreadyImported)
            }
        }

    private fun mergeStudyStats(
        current: StudyStatsEntity?,
        backup: StudyStatsEntity,
        totalBackupReadings: Int,
        newlyInsertedReadings: List<ReadingEntity>,
        progressByReadingId: Map<String, UserProgressEntity>,
        hadLocalReadings: Boolean,
        hasOverlappingUserReading: Boolean,
        eventSpareCarrotGranted: Boolean,
        currentWeekId: String,
        nowMillis: Long
    ): StudyStatsEntity {
        val maxCarrotsCap = StudyProgressCalculator.MAX_SPARE_CARROTS +
            if (eventSpareCarrotGranted) 1 else 0
        val backupRolledBack = StudyProgressCalculator.isClockRolledBack(nowMillis, backup.maxObservedEpochMillis)
        val backupRollover = if (backupRolledBack) {
            WeeklyRolloverResult(
                weeklyCookies = backup.weeklyCookies.coerceAtLeast(0),
                weeklyValidArticlesCount = backup.weeklyValidArticlesCount.coerceAtLeast(0),
                weeklySealClaimed = backup.weeklySealClaimed,
                weeklyStreakCount = backup.weeklyStreakCount.coerceAtLeast(0),
                spareCarrotsCount = backup.spareCarrotsCount.coerceIn(0, maxCarrotsCap),
                lastResetWeekId = backup.lastResetWeekId.ifEmpty { currentWeekId },
                rolledOver = false
            )
        } else {
            StudyProgressCalculator.evaluateWeeklyRollover(
                lastResetWeekId = backup.lastResetWeekId,
                currentWeekId = currentWeekId,
                weeklyCookies = backup.weeklyCookies,
                weeklyValidArticlesCount = backup.weeklyValidArticlesCount,
                weeklySealClaimed = backup.weeklySealClaimed,
                weeklyStreakCount = backup.weeklyStreakCount,
                spareCarrotsCount = backup.spareCarrotsCount
            )
        }

        if (current == null) {
            return backup.copy(
                id = StudyStatsEntity.SINGLETON_ID,
                weeklyCookies = backupRollover.weeklyCookies,
                weeklyValidArticlesCount = backupRollover.weeklyValidArticlesCount,
                weeklySealClaimed = backupRollover.weeklySealClaimed,
                weeklyStreakCount = backupRollover.weeklyStreakCount,
                spareCarrotsCount = backupRollover.spareCarrotsCount.coerceIn(0, maxCarrotsCap),
                lastResetWeekId = backupRollover.lastResetWeekId,
                maxObservedEpochMillis = maxOf(backup.maxObservedEpochMillis, nowMillis),
                updatedAt = maxOf(backup.updatedAt, nowMillis)
            )
        }

        val currentRolledBack = StudyProgressCalculator.isClockRolledBack(nowMillis, current.maxObservedEpochMillis)
        val currentRollover = if (currentRolledBack) {
            WeeklyRolloverResult(
                weeklyCookies = current.weeklyCookies.coerceAtLeast(0),
                weeklyValidArticlesCount = current.weeklyValidArticlesCount.coerceAtLeast(0),
                weeklySealClaimed = current.weeklySealClaimed,
                weeklyStreakCount = current.weeklyStreakCount.coerceAtLeast(0),
                spareCarrotsCount = current.spareCarrotsCount.coerceIn(0, maxCarrotsCap),
                lastResetWeekId = current.lastResetWeekId.ifEmpty { currentWeekId },
                rolledOver = false
            )
        } else {
            StudyProgressCalculator.evaluateWeeklyRollover(
                lastResetWeekId = current.lastResetWeekId,
                currentWeekId = currentWeekId,
                weeklyCookies = current.weeklyCookies,
                weeklyValidArticlesCount = current.weeklyValidArticlesCount,
                weeklySealClaimed = current.weeklySealClaimed,
                weeklyStreakCount = current.weeklyStreakCount,
                spareCarrotsCount = current.spareCarrotsCount
            )
        }

        val isDisjointMerge = hadLocalReadings &&
            totalBackupReadings > 0 &&
            !hasOverlappingUserReading

        val newStudySeconds = newlyInsertedReadings.sumOf { it.studySeconds.coerceAtLeast(0L) }
        val newCompletedReadings = newlyInsertedReadings.filter { it.quizBonusClaimed }
        val newArticlesReadCount = newCompletedReadings.size
        val newLevel4PlusCount = newCompletedReadings.count { reading ->
            val score = progressByReadingId[reading.id]?.score ?: 0
            val level = TopikLevel.fromDisplayName(reading.level)
            score >= StudyProgressCalculator.LEVEL_GATE_MIN_SCORE &&
                (level == TopikLevel.LEVEL_4 || level == TopikLevel.LEVEL_5_6)
        }
        val newLevel56Count = newCompletedReadings.count { reading ->
            val score = progressByReadingId[reading.id]?.score ?: 0
            val level = TopikLevel.fromDisplayName(reading.level)
            score >= StudyProgressCalculator.LEVEL_GATE_MIN_SCORE &&
                level == TopikLevel.LEVEL_5_6
        }

        val curTotalSeconds = current.totalStudySeconds.coerceAtLeast(0L)
        val bakTotalSeconds = backup.totalStudySeconds.coerceAtLeast(0L)
        val curTotalCookies = current.totalCookies.coerceAtLeast(0)
        val bakTotalCookies = backup.totalCookies.coerceAtLeast(0)
        val curArticles = current.articlesReadCount.coerceAtLeast(0)
        val bakArticles = backup.articlesReadCount.coerceAtLeast(0)
        val curL4Plus = current.completedLevel4PlusCount.coerceAtLeast(0)
        val bakL4Plus = backup.completedLevel4PlusCount.coerceAtLeast(0)
        val curL56 = current.completedLevel56Count.coerceAtLeast(0)
        val bakL56 = backup.completedLevel56Count.coerceAtLeast(0)

        val mergedTotalSeconds: Long
        val mergedTotalCookies: Int
        val mergedArticlesRead: Int
        val mergedL4Plus: Int
        val mergedL56: Int
        val mergedWeeklyCookies: Int
        val mergedWeeklyValidArticles: Int

        when {
            isDisjointMerge -> {
                val backupEarnedCookies = if (curTotalCookies >= StudyProgressCalculator.WELCOME_BITE_COOKIES &&
                    bakTotalCookies >= StudyProgressCalculator.WELCOME_BITE_COOKIES
                ) {
                    bakTotalCookies - StudyProgressCalculator.WELCOME_BITE_COOKIES
                } else {
                    bakTotalCookies
                }
                mergedTotalSeconds = curTotalSeconds + bakTotalSeconds
                mergedTotalCookies = curTotalCookies + backupEarnedCookies
                mergedArticlesRead = curArticles + bakArticles
                mergedL4Plus = curL4Plus + bakL4Plus
                mergedL56 = curL56 + bakL56
                mergedWeeklyCookies = currentRollover.weeklyCookies + backupRollover.weeklyCookies
                mergedWeeklyValidArticles = currentRollover.weeklyValidArticlesCount +
                    backupRollover.weeklyValidArticlesCount
            }

            newlyInsertedReadings.isNotEmpty() && hadLocalReadings -> {
                // Partial overlap: add only deltas from genuinely newly inserted readings
                // and never double-count already-present articles' cookies or stats.
                mergedTotalSeconds = maxOf(curTotalSeconds + newStudySeconds, bakTotalSeconds)
                mergedTotalCookies = maxOf(curTotalCookies, bakTotalCookies)
                mergedArticlesRead = maxOf(curArticles + newArticlesReadCount, bakArticles)
                mergedL4Plus = maxOf(curL4Plus + newLevel4PlusCount, bakL4Plus)
                mergedL56 = maxOf(curL56 + newLevel56Count, bakL56)
                mergedWeeklyCookies = maxOf(currentRollover.weeklyCookies, backupRollover.weeklyCookies)
                mergedWeeklyValidArticles = maxOf(
                    currentRollover.weeklyValidArticlesCount,
                    backupRollover.weeklyValidArticlesCount
                )
            }

            else -> {
                // Full overlap (0 newly inserted) or restore onto an empty local library:
                // keep the higher watermark without inflating any cumulative counter.
                mergedTotalSeconds = maxOf(curTotalSeconds, bakTotalSeconds)
                mergedTotalCookies = maxOf(curTotalCookies, bakTotalCookies)
                mergedArticlesRead = maxOf(curArticles, bakArticles)
                mergedL4Plus = maxOf(curL4Plus, bakL4Plus)
                mergedL56 = maxOf(curL56, bakL56)
                mergedWeeklyCookies = maxOf(currentRollover.weeklyCookies, backupRollover.weeklyCookies)
                mergedWeeklyValidArticles = maxOf(
                    currentRollover.weeklyValidArticlesCount,
                    backupRollover.weeklyValidArticlesCount
                )
            }
        }

        val latestStreakDate = maxIsoDate(current.lastStreakDate, backup.lastStreakDate)
        val latestQualifiedDate = maxIsoDate(current.lastQualifiedStreakDate, backup.lastQualifiedStreakDate)
        val resolvedWeekId = maxIsoDate(currentRollover.lastResetWeekId, backupRollover.lastResetWeekId)
            .ifEmpty { currentWeekId }
        val latestTopik3Date = maxIsoDate(current.lastTopik3BonusDate, backup.lastTopik3BonusDate)
        val mergedTopik3BonusesToday = when {
            latestTopik3Date.isEmpty() -> 0
            current.lastTopik3BonusDate.trim() == latestTopik3Date &&
                backup.lastTopik3BonusDate.trim() == latestTopik3Date ->
                maxOf(
                    current.topik3BonusesToday.coerceAtLeast(0),
                    backup.topik3BonusesToday.coerceAtLeast(0)
                )
            current.lastTopik3BonusDate.trim() == latestTopik3Date ->
                current.topik3BonusesToday.coerceAtLeast(0)
            else ->
                backup.topik3BonusesToday.coerceAtLeast(0)
        }
        return StudyStatsEntity(
            id = StudyStatsEntity.SINGLETON_ID,
            totalStudySeconds = mergedTotalSeconds,
            totalCookies = mergedTotalCookies,
            pendingSeconds = current.pendingSeconds.coerceAtLeast(0L),
            weeklyCookies = mergedWeeklyCookies,
            articlesReadCount = mergedArticlesRead,
            currentStreakDays = maxOf(
                current.currentStreakDays.coerceAtLeast(0),
                backup.currentStreakDays.coerceAtLeast(0)
            ),
            bestStreakDays = maxOf(
                current.bestStreakDays.coerceAtLeast(0),
                backup.bestStreakDays.coerceAtLeast(0)
            ),
            todayActiveSeconds = maxOf(
                current.todayActiveSeconds.coerceAtLeast(0L),
                backup.todayActiveSeconds.coerceAtLeast(0L)
            ),
            lastStreakDate = latestStreakDate,
            lastQualifiedStreakDate = latestQualifiedDate,
            lastResetWeekId = resolvedWeekId,
            lastFirstBiteDate = maxIsoDate(current.lastFirstBiteDate, backup.lastFirstBiteDate),
            maxObservedEpochMillis = maxOf(current.maxObservedEpochMillis, backup.maxObservedEpochMillis, nowMillis),
            topik3BonusesToday = mergedTopik3BonusesToday,
            lastTopik3BonusDate = latestTopik3Date,
            weeklyValidArticlesCount = mergedWeeklyValidArticles,
            weeklySealClaimed = currentRollover.weeklySealClaimed || backupRollover.weeklySealClaimed,
            weeklyStreakCount = maxOf(
                currentRollover.weeklyStreakCount,
                backupRollover.weeklyStreakCount
            ),
            spareCarrotsCount = maxOf(
                currentRollover.spareCarrotsCount,
                backupRollover.spareCarrotsCount
            ).coerceIn(0, maxCarrotsCap),
            completedLevel4PlusCount = mergedL4Plus,
            completedLevel56Count = mergedL56,
            updatedAt = maxOf(current.updatedAt, backup.updatedAt, nowMillis)
        )
    }

    private fun maxIsoDate(a: String, b: String): String {
        val ta = a.trim()
        val tb = b.trim()
        if (ta.isEmpty()) return tb
        if (tb.isEmpty()) return ta
        return if (ta >= tb) ta else tb
    }

    companion object {
        const val CURRENT_BACKUP_VERSION = 1
        const val MAX_BACKUP_BYTES = 25 * 1024 * 1024 // 25 MiB cap for low-RAM devices
        const val MAX_ENTITY_COUNT = 50_000

        private val FORBIDDEN_CREDENTIAL_KEYS = setOf(
            "gemini_api_key",
            "gemini_api_key_enc",
            "apikey",
            "api_key",
            "accesstoken",
            "access_token",
            "idtoken",
            "id_token",
            "refreshtoken",
            "refresh_token",
            "clientsecret",
            "client_secret",
            "password"
        )

        private val ALLOWED_FLASHCARD_STATUSES = setOf(
            FlashcardEntity.STATUS_INBOX,
            FlashcardEntity.STATUS_ACTIVE,
            FlashcardEntity.STATUS_ARCHIVED
        )

        private val ALLOWED_FLASHCARD_STATES = setOf(
            FlashcardEntity.STATE_NEW,
            FlashcardEntity.STATE_LEARNING,
            FlashcardEntity.STATE_REVIEW,
            FlashcardEntity.STATE_RELEARNING
        )

        fun defaultBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
            val dateStr = LocalDayUtil.localDateString(nowMillis)
            return "read_to_feed_backup_$dateStr.json"
        }

        private fun readBoundedUtf8(inputStream: InputStream, maxBytes: Int): String {
            val buffered = if (inputStream is BufferedInputStream) {
                inputStream
            } else {
                BufferedInputStream(inputStream)
            }
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = buffered.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("Backup file exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
                }
                out.write(buf, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }

        private fun rejectForbiddenCredentialKeys(rawJson: String, json: Json) {
            val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull()
                ?: throw IllegalArgumentException("Backup file must be valid JSON")
            val obj = root as? kotlinx.serialization.json.JsonObject
                ?: throw IllegalArgumentException("Backup file must be a valid JSON object")
            for (key in obj.keys) {
                require(key.lowercase() !in FORBIDDEN_CREDENTIAL_KEYS) {
                    "Backup file must not contain credential field: $key"
                }
            }
            val prefsObj = obj["preferences"] as? kotlinx.serialization.json.JsonObject
            if (prefsObj != null) {
                for (key in prefsObj.keys) {
                    require(key.lowercase() !in FORBIDDEN_CREDENTIAL_KEYS) {
                        "Backup preferences must not contain credential field: $key"
                    }
                }
            }
        }

        fun parseAndValidateSync(
            rawJson: String,
            json: Json = SharedJsonProvider.json
        ): Result<BackupPayload> = runCatching {
            require(rawJson.length <= MAX_BACKUP_BYTES) {
                "Backup file exceeds maximum allowed size"
            }
            val trimmed = rawJson.trim().removePrefix("\uFEFF")
            require(trimmed.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
                "Backup file exceeds maximum allowed size"
            }
            require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
                "Backup file must be a valid JSON object"
            }
            rejectForbiddenCredentialKeys(trimmed, json)
            val payload = json.decodeFromString<BackupPayload>(trimmed)
            validatePayload(payload)
            payload
        }

        @OptIn(ExperimentalSerializationApi::class)
        fun parseAndValidateStreamSync(
            inputStream: InputStream,
            json: Json = SharedJsonProvider.json
        ): Result<BackupPayload> = runCatching {
            val raw = readBoundedUtf8(inputStream, MAX_BACKUP_BYTES)
            val trimmed = raw.trim().removePrefix("\uFEFF")
            require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
                "Backup file must be a valid JSON object"
            }
            rejectForbiddenCredentialKeys(trimmed, json)
            val payload = json.decodeFromString<BackupPayload>(trimmed)
            validatePayload(payload)
            payload
        }

        fun validatePayload(payload: BackupPayload) {
            require(payload.backupVersion == CURRENT_BACKUP_VERSION) {
                "Unsupported backup version: ${payload.backupVersion}"
            }
            require(payload.exportedAt > 0L) {
                "Invalid exportedAt timestamp"
            }
            require(payload.readings.size <= MAX_ENTITY_COUNT) { "Too many readings in backup" }
            require(payload.questions.size <= MAX_ENTITY_COUNT) { "Too many questions in backup" }
            require(payload.userProgress.size <= MAX_ENTITY_COUNT) { "Too many progress records in backup" }
            require(payload.vocabulary.size <= MAX_ENTITY_COUNT) { "Too many vocabulary records in backup" }
            require(payload.flashcards.size <= MAX_ENTITY_COUNT) { "Too many flashcards in backup" }
            require(payload.reviewLogs.size <= MAX_ENTITY_COUNT) { "Too many review logs in backup" }

            val readingIds = HashSet<String>(payload.readings.size)
            for (reading in payload.readings) {
                require(reading.id.isNotBlank()) { "Reading ID must not be blank" }
                require(reading.createdAt >= 0L) { "Reading createdAt must be non-negative" }
                require(reading.studySeconds >= 0L) { "Reading studySeconds must be non-negative" }
                require(readingIds.add(reading.id)) { "Duplicate reading ID: ${reading.id}" }
            }
            val questionIds = HashSet<String>(payload.questions.size)
            val questionsByReadingId = HashMap<String, MutableMap<String, QuestionBackupDto>>()
            for (question in payload.questions) {
                require(question.id.isNotBlank()) { "Question ID must not be blank" }
                require(questionIds.add(question.id)) { "Duplicate question ID: ${question.id}" }
                require(question.readingId in readingIds) {
                    "Question ${question.id} references unknown readingId ${question.readingId}"
                }
                require(question.options.size >= 2) {
                    "Question ${question.id} must have at least 2 options"
                }
                require(question.correctAnswer in question.options.indices) {
                    "Question ${question.id} has out-of-bounds correctAnswer ${question.correctAnswer}"
                }
                questionsByReadingId
                    .getOrPut(question.readingId) { LinkedHashMap() }[question.id] = question
            }
            for (progress in payload.userProgress) {
                require(progress.readingId in readingIds) {
                    "UserProgress references unknown readingId ${progress.readingId}"
                }
                require(progress.score >= 0) { "UserProgress score must be non-negative" }
                require(progress.completedAt >= 0L) { "UserProgress completedAt must be non-negative" }
                val readingQuestions = questionsByReadingId[progress.readingId]
                if (!readingQuestions.isNullOrEmpty()) {
                    for ((qId, optIdx) in progress.answers) {
                        val question = readingQuestions[qId]
                        require(question != null) {
                            "UserProgress for ${progress.readingId} references unknown questionId $qId"
                        }
                        require(optIdx in question.options.indices) {
                            "UserProgress answer index $optIdx out of bounds for question $qId"
                        }
                    }
                }
            }
            for (vocab in payload.vocabulary) {
                require(vocab.id.isNotBlank()) { "Vocabulary ID must not be blank" }
                require(vocab.word.isNotBlank()) { "Vocabulary word must not be blank" }
                val refReadingId = vocab.sourceReadingId?.trim()
                if (!refReadingId.isNullOrEmpty()) {
                    require(refReadingId in readingIds) {
                        "Vocabulary ${vocab.id} references unknown sourceReadingId $refReadingId"
                    }
                }
            }
            payload.studyStats?.let { stats ->
                require(stats.totalStudySeconds >= 0L) { "StudyStats totalStudySeconds must be non-negative" }
                require(stats.totalCookies >= 0) { "StudyStats totalCookies must be non-negative" }
                require(stats.pendingSeconds >= 0L) { "StudyStats pendingSeconds must be non-negative" }
                require(stats.weeklyCookies >= 0) { "StudyStats weeklyCookies must be non-negative" }
                require(stats.articlesReadCount >= 0) { "StudyStats articlesReadCount must be non-negative" }
                require(stats.currentStreakDays >= 0) { "StudyStats currentStreakDays must be non-negative" }
                require(stats.bestStreakDays >= 0) { "StudyStats bestStreakDays must be non-negative" }
                require(stats.todayActiveSeconds >= 0L) { "StudyStats todayActiveSeconds must be non-negative" }
                require(stats.maxObservedEpochMillis >= 0L) { "StudyStats maxObservedEpochMillis must be non-negative" }
                require(stats.topik3BonusesToday >= 0) { "StudyStats topik3BonusesToday must be non-negative" }
                require(stats.weeklyValidArticlesCount >= 0) { "StudyStats weeklyValidArticlesCount must be non-negative" }
                require(stats.weeklyStreakCount >= 0) { "StudyStats weeklyStreakCount must be non-negative" }
                require(stats.spareCarrotsCount >= 0) { "StudyStats spareCarrotsCount must be non-negative" }
                require(stats.completedLevel4PlusCount >= 0) { "StudyStats completedLevel4PlusCount must be non-negative" }
                require(stats.completedLevel56Count >= 0) { "StudyStats completedLevel56Count must be non-negative" }
                require(stats.updatedAt >= 0L) { "StudyStats updatedAt must be non-negative" }
            }
            for (dateStr in payload.qualifiedStudyDates) {
                require(LocalDayUtil.epochDayFromDateString(dateStr.trim()) != null) {
                    "Invalid qualified study date: $dateStr"
                }
            }
            val flashcardNormKeys = HashSet<String>(payload.flashcards.size)
            val flashcardOldIds = HashSet<Long>(payload.flashcards.size)
            for (card in payload.flashcards) {
                require(card.headword.isNotBlank()) { "Flashcard headword must not be blank" }
                val normKey = card.normalizedKey.trim()
                require(normKey.isNotBlank()) { "Flashcard normalizedKey must not be blank" }
                require(flashcardNormKeys.add(normKey)) { "Duplicate flashcard normalizedKey: $normKey" }
                if (card.id != 0L) flashcardOldIds.add(card.id)
                require(card.status in ALLOWED_FLASHCARD_STATUSES) {
                    "Invalid flashcard status: ${card.status}"
                }
                require(card.cardState in ALLOWED_FLASHCARD_STATES) {
                    "Invalid flashcard cardState: ${card.cardState}"
                }
                require(card.seenCount >= 0) { "Flashcard seenCount must be non-negative" }
                require(card.reps >= 0) { "Flashcard reps must be non-negative" }
                require(card.lapses >= 0) { "Flashcard lapses must be non-negative" }
                require(card.createdAtEpochMs >= 0L) { "Flashcard createdAtEpochMs must be non-negative" }
                require(card.updatedAtEpochMs >= 0L) { "Flashcard updatedAtEpochMs must be non-negative" }
                require(card.difficulty.isFinite()) { "Flashcard difficulty must be finite" }
                require(card.stabilityLong >= 0.0 && card.stabilityLong.isFinite()) {
                    "Flashcard stabilityLong must be finite and non-negative"
                }
                require(card.stabilityShort >= 0.0 && card.stabilityShort.isFinite()) {
                    "Flashcard stabilityShort must be finite and non-negative"
                }
            }
            for (log in payload.reviewLogs) {
                require(log.rating in 1..4) { "ReviewLog rating must be in 1..4" }
                require(log.reviewedAtEpochMs >= 0L) { "ReviewLog reviewedAtEpochMs must be non-negative" }
                require(log.prevState in ALLOWED_FLASHCARD_STATES) {
                    "Invalid ReviewLog prevState: ${log.prevState}"
                }
                require(log.prevReps >= 0) { "ReviewLog prevReps must be non-negative" }
                require(log.prevLapses >= 0) { "ReviewLog prevLapses must be non-negative" }
                require(log.prevDifficulty.isFinite()) { "ReviewLog prevDifficulty must be finite" }
                require(log.prevStabilityLong >= 0.0 && log.prevStabilityLong.isFinite()) {
                    "ReviewLog prevStabilityLong must be finite and non-negative"
                }
                require(log.prevStabilityShort >= 0.0 && log.prevStabilityShort.isFinite()) {
                    "ReviewLog prevStabilityShort must be finite and non-negative"
                }
                val logNormKey = log.cardNormalizedKey.trim()
                if (logNormKey.isNotEmpty() && payload.flashcards.isNotEmpty()) {
                    require(logNormKey in flashcardNormKeys) {
                        "ReviewLog references unknown flashcard key: $logNormKey"
                    }
                } else if (logNormKey.isEmpty() && log.cardId != 0L && payload.flashcards.isNotEmpty()) {
                    require(log.cardId in flashcardOldIds) {
                        "ReviewLog references unknown flashcard id: ${log.cardId}"
                    }
                }
            }
        }
    }
}
