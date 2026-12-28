package com.example.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.example.data.SharedJsonProvider
import com.example.data.local.AppLanguage
import com.example.data.local.TopikDatabase
import com.example.data.local.dao.FlashcardDao
import com.example.data.local.entity.FlashcardEntity
import com.example.data.local.entity.ReviewLogEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.domain.flashcards.FlashcardCardState
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardExample
import com.example.domain.flashcards.FlashcardNormalizer
import com.example.domain.flashcards.FlashcardRating
import com.example.domain.flashcards.FlashcardRecordedReview
import com.example.domain.flashcards.FlashcardSaveResult
import com.example.domain.flashcards.FlashcardDailyQueue
import com.example.domain.flashcards.FlashcardQueueBuilder
import com.example.domain.flashcards.FlashcardScheduler
import com.example.domain.flashcards.FlashcardStatus
import com.example.domain.flashcards.FlashcardTriageAction
import com.example.domain.flashcards.FlashcardUndoResult
import com.example.domain.flashcards.Fsrs7Math
import com.example.domain.flashcards.Fsrs7Scheduler
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicBoolean

class FlashcardRepository(
    private val database: TopikDatabase,
    private val flashcardDao: FlashcardDao,
    val scheduler: FlashcardScheduler = Fsrs7Scheduler(),
    private val json: Json = SharedJsonProvider.json
) {
    private val didAttemptSeed = AtomicBoolean(false)

    private val stringListSerializer = ListSerializer(String.serializer())
    private val exampleListSerializer = ListSerializer(FlashcardExample.serializer())

    /**
     * Seeds 6 realistic Korean TOPIK II cards only when the `flashcards` table is completely empty,
     * so Part 1/Part 2 users immediately have a rich Room-backed review session.
     */
    suspend fun ensureSeededIfEmpty(nowEpochMs: Long = System.currentTimeMillis()) {
        if (!didAttemptSeed.compareAndSet(false, true)) return
        if (flashcardDao.countAll() > 0) return
        val seedEntities = buildInitialTopikDeck(nowEpochMs)
        flashcardDao.insertAllIgnore(seedEntities)
    }

    fun observeDueActiveCards(nowEpochMs: Long = System.currentTimeMillis()): Flow<List<FlashcardDomain>> {
        return flashcardDao.observeDueActive(nowEpochMs).map { rows ->
            rows.map(::toDomain)
        }
    }

    suspend fun getDueActiveCards(nowEpochMs: Long = System.currentTimeMillis()): List<FlashcardDomain> {
        return flashcardDao.getDueActive(nowEpochMs).map(::toDomain)
    }

    fun observeDueActiveCount(nowEpochMs: Long = System.currentTimeMillis()): Flow<Int> {
        return flashcardDao.observeDueActiveCount(nowEpochMs)
    }

    fun observeDailyQueueCount(
        dailyNewLimit: Int,
        todayBonus: Int,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Flow<Int> {
        val studyDayKey = LocalDayUtil.studyDayDateString(nowEpochMs)
        return combine(
            flashcardDao.observeAllActive(),
            flashcardDao.observeNewCardsReviewedForStudyDay(studyDayKey)
        ) { activeEntities, newReviewedToday ->
            FlashcardQueueBuilder.build(
                activeCards = activeEntities.map(::toDomain),
                nowEpochMs = nowEpochMs,
                dailyNewLimit = dailyNewLimit,
                todayBonus = todayBonus,
                newReviewedToday = newReviewedToday,
                scheduler = scheduler
            ).sessionCards.size
        }
    }

    suspend fun buildDailyQueue(
        dailyNewLimit: Int,
        todayBonus: Int,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlashcardDailyQueue {
        val studyDayKey = LocalDayUtil.studyDayDateString(nowEpochMs)
        val activeCards = flashcardDao.getAllActive().map(::toDomain)
        val newReviewedToday = flashcardDao.countNewCardsReviewedForStudyDay(studyDayKey)
        return FlashcardQueueBuilder.build(
            activeCards = activeCards,
            nowEpochMs = nowEpochMs,
            dailyNewLimit = dailyNewLimit,
            todayBonus = todayBonus,
            newReviewedToday = newReviewedToday,
            scheduler = scheduler
        )
    }

    suspend fun updateCardNote(
        cardId: Long,
        note: String?,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val trimmed = note?.trim()?.takeIf { it.isNotEmpty() }
        flashcardDao.updateCardNote(cardId, trimmed, nowEpochMs)
    }

    suspend fun archiveCardById(
        cardId: Long,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        flashcardDao.archiveCardById(cardId, nowEpochMs)
    }

    /**
     * Sorts Inbox cards strictly by: distinct `sourceArticleIds.size DESC`,
     * then `priorityBoost DESC`, then `createdAtEpochMs DESC`.
     */
    fun observeInboxCards(): Flow<List<FlashcardDomain>> {
        return flashcardDao.observeInbox().map { rows ->
            rows.map(::toDomain).sortedWith(
                compareByDescending<FlashcardDomain> { it.sourceArticleIds.size }
                    .thenByDescending { it.priorityBoost }
                    .thenByDescending { it.createdAtEpochMs }
            )
        }
    }

    fun observeInboxCount(): Flow<Int> = flashcardDao.observeInboxCount()

    fun observeAllByNormalizedKey(): Flow<Map<String, FlashcardDomain>> {
        return flashcardDao.observeAll().map { rows ->
            rows.associate { entity -> entity.normalizedKey to toDomain(entity) }
        }
    }

    fun observeReviewCountForStudyDay(nowEpochMs: Long = System.currentTimeMillis()): Flow<Int> {
        val dayKey = LocalDayUtil.studyDayDateString(nowEpochMs)
        return flashcardDao.observeReviewCountForStudyDay(dayKey)
    }

    /**
     * Saves a word from an article/question into `flashcards` with strict duplicate prevention.
     * If `normalizedKey` already exists: merges the new example sentence (if not already present),
     * appends `articleId` to `sourceArticleIdsJson`, increments `seenCount` for new articles,
     * and returns `merged = true`.
     */
    suspend fun saveFromArticle(
        headword: String,
        meaningRu: String = "",
        meaningEn: String = "",
        pronunciation: String? = null,
        hanja: String? = null,
        levelTag: String? = null,
        exampleKo: String = "",
        exampleRu: String = "",
        exampleEn: String = "",
        articleId: String = "",
        articleTitle: String = "",
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlashcardSaveResult? {
        val cleanHeadword = headword.trim()
        val normalizedKey = FlashcardNormalizer.normalize(cleanHeadword)
        if (cleanHeadword.isBlank() || normalizedKey.isBlank()) return null

        val cleanArticleId = articleId.trim()
        val cleanExampleKo = exampleKo.trim()
        val newExample = if (cleanExampleKo.isNotBlank()) {
            FlashcardExample(
                ko = cleanExampleKo,
                ru = exampleRu.trim(),
                en = exampleEn.trim(),
                articleId = cleanArticleId,
                articleTitle = articleTitle.trim()
            )
        } else {
            null
        }

        return database.withTransaction {
            saveFromArticleInTransaction(
                cleanHeadword = cleanHeadword,
                normalizedKey = normalizedKey,
                meaningRu = meaningRu,
                meaningEn = meaningEn,
                pronunciation = pronunciation,
                hanja = hanja,
                levelTag = levelTag,
                newExample = newExample,
                cleanArticleId = cleanArticleId,
                nowEpochMs = nowEpochMs
            )
        }
    }

    private suspend fun saveFromArticleInTransaction(
        cleanHeadword: String,
        normalizedKey: String,
        meaningRu: String,
        meaningEn: String,
        pronunciation: String?,
        hanja: String?,
        levelTag: String?,
        newExample: FlashcardExample?,
        cleanArticleId: String,
        nowEpochMs: Long
    ): FlashcardSaveResult {
        val existing = flashcardDao.getByNormalizedKey(normalizedKey)
        if (existing != null) {
            val decodedArticleIds = decodeArticleIdsChecked(existing.sourceArticleIdsJson)
            val articleIds = decodedArticleIds.items.toMutableList()
            val isNewArticle = !decodedArticleIds.parseFailed &&
                cleanArticleId.isNotBlank() &&
                cleanArticleId !in articleIds
            if (isNewArticle) {
                articleIds.add(cleanArticleId)
            }

            val decodedExamples = decodeExamplesChecked(existing.examplesJson)
            val examples = decodedExamples.items.toMutableList()
            var addedNewExample = false
            if (!decodedExamples.parseFailed && newExample != null) {
                val normNewKo = FlashcardNormalizer.normalizeExampleSentence(newExample.ko)
                val matchIndex = examples.indexOfFirst {
                    FlashcardNormalizer.normalizeExampleSentence(it.ko) == normNewKo
                }
                if (matchIndex < 0) {
                    examples.add(newExample)
                    addedNewExample = true
                } else {
                    val oldEx = examples[matchIndex]
                    examples[matchIndex] = oldEx.copy(
                        ru = oldEx.ru.ifBlank { newExample.ru },
                        en = oldEx.en.ifBlank { newExample.en },
                        articleId = oldEx.articleId.ifBlank { newExample.articleId },
                        articleTitle = oldEx.articleTitle.ifBlank { newExample.articleTitle }
                    )
                }
            }

            val updatedSeenCount = if (isNewArticle) {
                maxOf(existing.seenCount + 1, articleIds.size)
            } else {
                maxOf(existing.seenCount, articleIds.size.coerceAtLeast(1))
            }

            val updated = existing.copy(
                pronunciation = existing.pronunciation?.takeIf { it.isNotBlank() } ?: pronunciation?.trim()?.takeIf { it.isNotBlank() },
                hanja = existing.hanja?.takeIf { it.isNotBlank() } ?: hanja?.trim()?.takeIf { it.isNotBlank() },
                levelTag = existing.levelTag?.takeIf { it.isNotBlank() } ?: levelTag?.trim()?.takeIf { it.isNotBlank() },
                meaningRu = existing.meaningRu.ifBlank { meaningRu.trim() },
                meaningEn = existing.meaningEn.ifBlank { meaningEn.trim() },
                seenCount = updatedSeenCount,
                sourceArticleIdsJson = if (decodedArticleIds.parseFailed) {
                    existing.sourceArticleIdsJson
                } else {
                    encodeArticleIds(articleIds)
                },
                examplesJson = if (decodedExamples.parseFailed) {
                    existing.examplesJson
                } else {
                    encodeExamples(examples)
                },
                updatedAtEpochMs = nowEpochMs
            )
            flashcardDao.updateFlashcard(updated)
            return FlashcardSaveResult(
                cardId = updated.id,
                merged = true,
                addedNewExample = addedNewExample,
                distinctArticleCount = articleIds.size
            )
        } else {
            val articleIds = if (cleanArticleId.isNotBlank()) listOf(cleanArticleId) else emptyList()
            val examples = if (newExample != null) listOf(newExample) else emptyList()
            val entity = FlashcardEntity(
                headword = cleanHeadword,
                normalizedKey = normalizedKey,
                pronunciation = pronunciation?.trim()?.takeIf { it.isNotBlank() },
                hanja = hanja?.trim()?.takeIf { it.isNotBlank() },
                levelTag = levelTag?.trim()?.takeIf { it.isNotBlank() },
                meaningRu = meaningRu.trim(),
                meaningEn = meaningEn.trim(),
                status = FlashcardEntity.STATUS_INBOX,
                seenCount = 1,
                sourceArticleIdsJson = encodeArticleIds(articleIds),
                examplesJson = encodeExamples(examples),
                createdAtEpochMs = nowEpochMs,
                updatedAtEpochMs = nowEpochMs,
                priorityBoost = 0,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L
            )
            val insertedId = flashcardDao.insertFlashcard(entity)
            return FlashcardSaveResult(
                cardId = insertedId,
                merged = false,
                addedNewExample = newExample != null,
                distinctArticleCount = articleIds.size
            )
        }
    }

    /**
     * Immediately persists a review rating inside a single Room transaction:
     * captures full prior snapshot into `review_logs` (with 04:00 AM `studyDayKey`)
     * and updates `flashcards` using [scheduler].
     */
    suspend fun recordRating(
        cardId: Long,
        rating: FlashcardRating,
        nowEpochMs: Long = System.currentTimeMillis(),
        desiredRetention: Double = Fsrs7Math.DEFAULT_RETENTION
    ): FlashcardRecordedReview? = database.withTransaction {
        val entity = flashcardDao.getById(cardId) ?: return@withTransaction null
        if (entity.status != FlashcardEntity.STATUS_ACTIVE) return@withTransaction null
        val domain = toDomain(entity)
        val studyDayKey = LocalDayUtil.studyDayDateString(nowEpochMs)
        val schedule = scheduler.schedule(domain, rating, nowEpochMs, desiredRetention)

        val logEntity = ReviewLogEntity(
            cardId = entity.id,
            rating = rating.value,
            reviewedAtEpochMs = nowEpochMs,
            studyDayKey = studyDayKey,
            prevState = entity.cardState,
            prevStabilityLong = entity.stabilityLong,
            prevStabilityShort = entity.stabilityShort,
            prevDifficulty = entity.difficulty,
            prevReps = entity.reps,
            prevLapses = entity.lapses,
            prevLastReviewEpochMs = entity.lastReviewEpochMs,
            prevDueEpochMs = entity.dueEpochMs,
            prevIsLeech = entity.isLeech
        )
        val logId = flashcardDao.insertReviewLog(logEntity)

        val updated = entity.copy(
            cardState = schedule.nextState.name,
            stabilityLong = schedule.nextStabilityLong,
            stabilityShort = schedule.nextStabilityShort,
            difficulty = schedule.nextDifficulty,
            reps = schedule.nextReps,
            lapses = schedule.nextLapses,
            lastReviewEpochMs = nowEpochMs,
            dueEpochMs = schedule.nextDueEpochMs,
            isLeech = schedule.nextIsLeech,
            updatedAtEpochMs = nowEpochMs
        )
        flashcardDao.updateFlashcard(updated)

        FlashcardRecordedReview(
            logId = logId,
            updatedCard = toDomain(updated),
            isIntradayRequeue = schedule.isIntradayRequeue
        )
    }

    /**
     * Restores the exact prior flashcard snapshot from [logId] (or latest log row if null)
     * and deletes the undone `review_logs` row inside a single Room transaction.
     */
    suspend fun undoReview(
        logId: Long? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlashcardUndoResult? = database.withTransaction {
        val log = if (logId != null) {
            flashcardDao.getReviewLogById(logId)
        } else {
            flashcardDao.getLatestReviewLog()
        } ?: return@withTransaction null

        if (logId != null) {
            val latestForCard = flashcardDao.getLatestReviewLogForCard(log.cardId)
            if (latestForCard?.id != log.id) return@withTransaction null
        }

        val entity = flashcardDao.getById(log.cardId) ?: run {
            flashcardDao.deleteReviewLogById(log.id)
            return@withTransaction null
        }

        val restored = entity.copy(
            cardState = log.prevState,
            stabilityLong = log.prevStabilityLong,
            stabilityShort = log.prevStabilityShort,
            difficulty = log.prevDifficulty,
            reps = log.prevReps,
            lapses = log.prevLapses,
            lastReviewEpochMs = log.prevLastReviewEpochMs,
            dueEpochMs = log.prevDueEpochMs,
            isLeech = log.prevIsLeech,
            updatedAtEpochMs = nowEpochMs
        )
        flashcardDao.updateFlashcard(restored)
        flashcardDao.deleteReviewLogById(log.id)

        FlashcardUndoResult(
            restoredCard = toDomain(restored),
            undoneLogId = log.id
        )
    }

    suspend fun triageCard(
        cardId: Long,
        action: FlashcardTriageAction,
        nowEpochMs: Long = System.currentTimeMillis()
    ) = database.withTransaction {
        val entity = flashcardDao.getById(cardId) ?: return@withTransaction
        val updated = when (action) {
            FlashcardTriageAction.KNOW -> entity.copy(
                status = FlashcardEntity.STATUS_ARCHIVED,
                updatedAtEpochMs = nowEpochMs
            )
            FlashcardTriageAction.LATER -> entity.copy(
                status = FlashcardEntity.STATUS_INBOX,
                updatedAtEpochMs = nowEpochMs
            )
            FlashcardTriageAction.LEARN -> entity.copy(
                status = FlashcardEntity.STATUS_ACTIVE,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L,
                updatedAtEpochMs = nowEpochMs
            )
        }
        flashcardDao.updateFlashcard(updated)
    }

    /**
     * Archives (`"Отложить"`) a word from the dictionary list row menu.
     * Creates the flashcard entry first if the saved vocabulary word pre-dated Part 2.
     */
    suspend fun archiveWordFromDictionary(
        headword: String,
        meaning: String = "",
        pronunciation: String? = null,
        exampleKo: String = "",
        articleId: String = "",
        articleTitle: String = "",
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val cleanHeadword = headword.trim()
        val normalizedKey = FlashcardNormalizer.normalize(cleanHeadword)
        if (cleanHeadword.isBlank() || normalizedKey.isBlank()) return
        val cleanArticleId = articleId.trim()
        val cleanExampleKo = exampleKo.trim()
        val newExample = if (cleanExampleKo.isNotBlank()) {
            FlashcardExample(
                ko = cleanExampleKo,
                ru = "",
                en = "",
                articleId = cleanArticleId,
                articleTitle = articleTitle.trim()
            )
        } else {
            null
        }
        database.withTransaction {
            val result = saveFromArticleInTransaction(
                cleanHeadword = cleanHeadword,
                normalizedKey = normalizedKey,
                meaningRu = meaning,
                meaningEn = meaning,
                pronunciation = pronunciation,
                hanja = null,
                levelTag = null,
                newExample = newExample,
                cleanArticleId = cleanArticleId,
                nowEpochMs = nowEpochMs
            )
            val entity = flashcardDao.getById(result.cardId) ?: return@withTransaction
            flashcardDao.updateFlashcard(
                entity.copy(
                    status = FlashcardEntity.STATUS_ARCHIVED,
                    updatedAtEpochMs = nowEpochMs
                )
            )
        }
    }

    /**
     * Moves a word to the front of the queue (`priorityBoost = 1`, `"В начало очереди"`).
     * Creates the flashcard entry first if the saved vocabulary word pre-dated Part 2.
     */
    suspend fun prioritizeWordFromDictionary(
        headword: String,
        meaning: String = "",
        pronunciation: String? = null,
        exampleKo: String = "",
        articleId: String = "",
        articleTitle: String = "",
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val cleanHeadword = headword.trim()
        val normalizedKey = FlashcardNormalizer.normalize(cleanHeadword)
        if (cleanHeadword.isBlank() || normalizedKey.isBlank()) return
        val cleanArticleId = articleId.trim()
        val cleanExampleKo = exampleKo.trim()
        val newExample = if (cleanExampleKo.isNotBlank()) {
            FlashcardExample(
                ko = cleanExampleKo,
                ru = "",
                en = "",
                articleId = cleanArticleId,
                articleTitle = articleTitle.trim()
            )
        } else {
            null
        }
        database.withTransaction {
            val result = saveFromArticleInTransaction(
                cleanHeadword = cleanHeadword,
                normalizedKey = normalizedKey,
                meaningRu = meaning,
                meaningEn = meaning,
                pronunciation = pronunciation,
                hanja = null,
                levelTag = null,
                newExample = newExample,
                cleanArticleId = cleanArticleId,
                nowEpochMs = nowEpochMs
            )
            val entity = flashcardDao.getById(result.cardId) ?: return@withTransaction
            flashcardDao.updateFlashcard(
                entity.copy(
                    priorityBoost = 1,
                    status = if (entity.status == FlashcardEntity.STATUS_ARCHIVED) {
                        FlashcardEntity.STATUS_ACTIVE
                    } else {
                        entity.status
                    },
                    updatedAtEpochMs = nowEpochMs
                )
            )
        }
    }

    /**
     * Activates (`"В карточки"`) a single word from the dictionary list row menu.
     * Creates the flashcard entry first if it does not yet exist.
     */
    suspend fun activateWordFromDictionary(
        headword: String,
        meaning: String = "",
        pronunciation: String? = null,
        exampleKo: String = "",
        articleId: String = "",
        articleTitle: String = "",
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val cleanHeadword = headword.trim()
        val normalizedKey = FlashcardNormalizer.normalize(cleanHeadword)
        if (cleanHeadword.isBlank() || normalizedKey.isBlank()) return
        val cleanArticleId = articleId.trim()
        val cleanExampleKo = exampleKo.trim()
        val newExample = if (cleanExampleKo.isNotBlank()) {
            FlashcardExample(
                ko = cleanExampleKo,
                ru = "",
                en = "",
                articleId = cleanArticleId,
                articleTitle = articleTitle.trim()
            )
        } else {
            null
        }
        database.withTransaction {
            val result = saveFromArticleInTransaction(
                cleanHeadword = cleanHeadword,
                normalizedKey = normalizedKey,
                meaningRu = meaning,
                meaningEn = meaning,
                pronunciation = pronunciation,
                hanja = null,
                levelTag = null,
                newExample = newExample,
                cleanArticleId = cleanArticleId,
                nowEpochMs = nowEpochMs
            )
            val entity = flashcardDao.getById(result.cardId) ?: return@withTransaction
            flashcardDao.updateFlashcard(
                entity.copy(
                    status = FlashcardEntity.STATUS_ACTIVE,
                    updatedAtEpochMs = nowEpochMs
                )
            )
        }
    }

    /**
     * Updates multiple dictionary words in ONE Room transaction and returns an undo snapshot
     * that restores previous status/priorityBoost (or deletes newly created cards).
     */
    suspend fun bulkUpdateFromDictionary(
        items: List<DictionaryWordInput>,
        action: FlashcardBulkAction,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlashcardBulkUndoSnapshot {
        if (items.isEmpty()) {
            return FlashcardBulkUndoSnapshot(updatedCount = 0, previousEntities = emptyList(), createdCardIds = emptyList())
        }
        val previousEntities = mutableListOf<FlashcardEntity>()
        val createdCardIds = mutableListOf<Long>()
        val seenKeys = mutableSetOf<String>()
        var updatedCount = 0

        database.withTransaction {
            for (item in items) {
                val cleanHeadword = item.headword.trim()
                val normalizedKey = FlashcardNormalizer.normalize(cleanHeadword)
                if (cleanHeadword.isBlank() || normalizedKey.isBlank()) continue
                if (!seenKeys.add(normalizedKey)) continue

                val existingBefore = flashcardDao.getByNormalizedKey(normalizedKey)
                val cleanArticleId = item.articleId.trim()
                val cleanExampleKo = item.exampleKo.trim()
                val newExample = if (cleanExampleKo.isNotBlank()) {
                    FlashcardExample(
                        ko = cleanExampleKo,
                        ru = "",
                        en = "",
                        articleId = cleanArticleId,
                        articleTitle = item.articleTitle.trim()
                    )
                } else {
                    null
                }

                val result = saveFromArticleInTransaction(
                    cleanHeadword = cleanHeadword,
                    normalizedKey = normalizedKey,
                    meaningRu = item.meaning,
                    meaningEn = item.meaning,
                    pronunciation = item.pronunciation,
                    hanja = null,
                    levelTag = null,
                    newExample = newExample,
                    cleanArticleId = cleanArticleId,
                    nowEpochMs = nowEpochMs
                )

                val entity = flashcardDao.getById(result.cardId) ?: continue
                if (existingBefore != null) {
                    previousEntities.add(existingBefore)
                } else {
                    createdCardIds.add(entity.id)
                }

                val updated = when (action) {
                    FlashcardBulkAction.ACTIVATE -> entity.copy(
                        status = FlashcardEntity.STATUS_ACTIVE,
                        updatedAtEpochMs = nowEpochMs
                    )
                    FlashcardBulkAction.PRIORITIZE -> entity.copy(
                        status = FlashcardEntity.STATUS_ACTIVE,
                        priorityBoost = 1,
                        updatedAtEpochMs = nowEpochMs
                    )
                    FlashcardBulkAction.ARCHIVE -> entity.copy(
                        status = FlashcardEntity.STATUS_ARCHIVED,
                        updatedAtEpochMs = nowEpochMs
                    )
                }
                flashcardDao.updateFlashcard(updated)
                updatedCount++
            }
        }

        return FlashcardBulkUndoSnapshot(
            updatedCount = updatedCount,
            previousEntities = previousEntities,
            createdCardIds = createdCardIds
        )
    }

    /**
     * Reverts a bulk dictionary update inside ONE Room transaction.
     */
    suspend fun restoreBulkSnapshot(snapshot: FlashcardBulkUndoSnapshot) {
        if (snapshot.previousEntities.isEmpty() && snapshot.createdCardIds.isEmpty()) return
        database.withTransaction {
            for (entity in snapshot.previousEntities) {
                flashcardDao.updateFlashcard(entity)
            }
            if (snapshot.createdCardIds.isNotEmpty()) {
                flashcardDao.deleteFlashcardsByIds(snapshot.createdCardIds)
            }
        }
    }

    /**
     * Moves matching ACTIVE flashcards back to INBOX without deleting vocabulary rows or articles.
     */
    suspend fun removeWordsFromCards(
        headwords: List<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Int {
        if (headwords.isEmpty()) return 0
        var removedCount = 0
        val seenKeys = mutableSetOf<String>()
        database.withTransaction {
            for (raw in headwords) {
                val key = FlashcardNormalizer.normalize(raw)
                if (key.isBlank() || !seenKeys.add(key)) continue
                val entity = flashcardDao.getByNormalizedKey(key) ?: continue
                if (entity.status == FlashcardEntity.STATUS_ACTIVE) {
                    flashcardDao.updateFlashcard(
                        entity.copy(
                            status = FlashcardEntity.STATUS_INBOX,
                            updatedAtEpochMs = nowEpochMs
                        )
                    )
                    removedCount++
                }
            }
        }
        return removedCount
    }

    /**
     * Safely deletes all saved vocabulary rows for [readingId] in ONE Room transaction,
     * removing [readingId] from matching flashcards' `sourceArticleIdsJson` and deleting
     * a flashcard ONLY when no other source articles remain.
     * NEVER deletes the `readings` row, progress, or cookies.
     */
    suspend fun deleteArticleWordsSafely(
        readingId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Int {
        val cleanReadingId = readingId.trim()
        if (cleanReadingId.isBlank()) return 0
        return database.withTransaction {
            val vocabDao = database.vocabularyDao()
            val targets = vocabDao.getVocabularyByReadingIdOnce(cleanReadingId)
            if (targets.isEmpty()) return@withTransaction 0
            deleteVocabularyTargetsInTransaction(
                targets = targets,
                nowEpochMs = nowEpochMs
            )
        }
    }

    /**
     * Safely deletes the supplied vocabulary row IDs in ONE Room transaction,
     * applying the multi-article `sourceArticleIdsJson` pruning rule to matching flashcards.
     * NEVER deletes any `readings` row, progress, or cookies.
     */
    suspend fun deleteVocabularyWordsSafely(
        vocabIds: List<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Int {
        val distinctIds = vocabIds.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
        if (distinctIds.isEmpty()) return 0
        return database.withTransaction {
            val vocabDao = database.vocabularyDao()
            val targets = mutableListOf<VocabularyEntity>()
            distinctIds.chunked(SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
                targets.addAll(vocabDao.getVocabularyByIdsOnce(chunk))
            }
            if (targets.isEmpty()) return@withTransaction 0
            deleteVocabularyTargetsInTransaction(
                targets = targets,
                nowEpochMs = nowEpochMs
            )
        }
    }

    private suspend fun deleteVocabularyTargetsInTransaction(
        targets: List<VocabularyEntity>,
        nowEpochMs: Long
    ): Int {
        val vocabDao = database.vocabularyDao()
        val targetIds = targets.map { it.id }.distinct()
        val targetIdSet = targetIds.toSet()

        // Group removed sourceReadingIds per normalized headword
        val removedReadingIdsByKey = mutableMapOf<String, MutableSet<String>>()
        val affectedReadingIds = mutableSetOf<String>()
        for (vocab in targets) {
            val key = FlashcardNormalizer.normalize(vocab.word)
            if (key.isBlank()) continue
            val rid = vocab.sourceReadingId?.trim().orEmpty()
            val set = removedReadingIdsByKey.getOrPut(key) { mutableSetOf() }
            if (rid.isNotEmpty()) {
                set.add(rid)
                affectedReadingIds.add(rid)
            }
        }

        // Delete target vocabulary rows first so we can check whether any duplicate row
        // for the same (readingId, normalizedKey) still remains.
        targetIds.chunked(SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
            vocabDao.deleteVocabularyByIds(chunk)
        }

        // Identify any (readingId -> set of still-present normalizedKeys) among affected articles
        val remainingKeysByReadingId = mutableMapOf<String, Set<String>>()
        for (rid in affectedReadingIds) {
            val stillPresent = vocabDao.getVocabularyByReadingIdOnce(rid)
                .asSequence()
                .filter { it.id !in targetIdSet }
                .map { FlashcardNormalizer.normalize(it.word) }
                .filter { it.isNotBlank() }
                .toSet()
            remainingKeysByReadingId[rid] = stillPresent
        }

        val flashcardIdsToDelete = mutableListOf<Long>()
        for ((key, removedRids) in removedReadingIdsByKey) {
            val entity = flashcardDao.getByNormalizedKey(key) ?: continue
            val decodedArticleIds = decodeArticleIdsChecked(entity.sourceArticleIdsJson)
            if (decodedArticleIds.parseFailed) {
                continue
            }

            // Only strip readingIds that no longer have any saved vocab row for this word
            val actuallyRemovedRids = removedRids.filter { rid ->
                key !in remainingKeysByReadingId[rid].orEmpty()
            }.toSet()

            val remainingArticleIds = if (actuallyRemovedRids.isNotEmpty()) {
                decodedArticleIds.items.filter { it.trim() !in actuallyRemovedRids }
            } else {
                decodedArticleIds.items
            }

            if (remainingArticleIds.isEmpty()) {
                // Only delete if there wasn't an unlinked readingId keeping another row alive
                if (removedRids.isEmpty() || actuallyRemovedRids.isNotEmpty() || decodedArticleIds.items.isEmpty()) {
                    flashcardIdsToDelete.add(entity.id)
                }
            } else if (remainingArticleIds.size != decodedArticleIds.items.size) {
                val decodedExamples = decodeExamplesChecked(entity.examplesJson)
                val updatedExamplesJson = if (decodedExamples.parseFailed) {
                    entity.examplesJson
                } else {
                    val filteredExamples = decodedExamples.items.filter { ex ->
                        ex.articleId.trim().isEmpty() || ex.articleId.trim() !in actuallyRemovedRids
                    }
                    encodeExamples(filteredExamples)
                }
                flashcardDao.updateFlashcard(
                    entity.copy(
                        sourceArticleIdsJson = encodeArticleIds(remainingArticleIds),
                        examplesJson = updatedExamplesJson,
                        seenCount = remainingArticleIds.size.coerceAtLeast(1),
                        updatedAtEpochMs = nowEpochMs
                    )
                )
            }
        }

        if (flashcardIdsToDelete.isNotEmpty()) {
            flashcardIdsToDelete.chunked(SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
                flashcardDao.deleteFlashcardsByIds(chunk)
            }
        }
        return targetIds.size
    }

    /**
     * Propagates an Agent 2 translation (canonical headword, localized meaning, pronunciation,
     * and example sentence) onto any matching existing flashcard without creating duplicates or
     * overwriting a non-blank saved context sentence with a blank/empty example.
     */
    suspend fun updateExistingFromTranslation(
        readingId: String,
        originalHeadword: String,
        canonicalHeadword: String,
        translation: String,
        pronunciation: String? = null,
        exampleKo: String = "",
        targetLanguage: AppLanguage,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val cleanTranslation = translation.trim()
        if (cleanTranslation.isBlank()) return
        val cleanOriginal = originalHeadword.trim()
        val cleanCanonical = canonicalHeadword.trim().ifBlank { cleanOriginal }
        val origKey = FlashcardNormalizer.normalize(cleanOriginal)
        val canonKey = FlashcardNormalizer.normalize(cleanCanonical)
        if (origKey.isBlank() && canonKey.isBlank()) return

        val cleanReadingId = readingId.trim()
        val cleanExampleKo = exampleKo.trim()
        val cleanPronunciation = pronunciation?.trim()?.takeIf { it.isNotBlank() }

        database.withTransaction {
            val origEntity = if (origKey.isNotBlank()) flashcardDao.getByNormalizedKey(origKey) else null
            val canonEntity = if (canonKey.isNotBlank() && canonKey != origKey) {
                flashcardDao.getByNormalizedKey(canonKey)
            } else {
                null
            }
            val linkedMatch = listOfNotNull(origEntity, canonEntity).firstOrNull { candidate ->
                if (cleanReadingId.isBlank()) {
                    true
                } else {
                    val decoded = decodeArticleIdsChecked(candidate.sourceArticleIdsJson)
                    !decoded.parseFailed && cleanReadingId in decoded.items
                }
            }
            val existing = linkedMatch ?: origEntity ?: canonEntity ?: return@withTransaction
            val isLinkedToReading = linkedMatch != null

            val canRenameToCanonical = isLinkedToReading &&
                cleanCanonical.isNotBlank() &&
                canonKey.isNotBlank() &&
                (canonKey == existing.normalizedKey || canonEntity == null || canonEntity.id == existing.id)

            val updatedHeadword = if (canRenameToCanonical) cleanCanonical else existing.headword
            val updatedNormalizedKey = if (canRenameToCanonical) canonKey else existing.normalizedKey

            val nextMeaningRu = when {
                targetLanguage != AppLanguage.RUSSIAN -> existing.meaningRu
                isLinkedToReading || existing.meaningRu.isBlank() -> cleanTranslation
                else -> existing.meaningRu
            }
            val nextMeaningEn = when {
                targetLanguage != AppLanguage.ENGLISH -> existing.meaningEn
                isLinkedToReading || existing.meaningEn.isBlank() -> cleanTranslation
                else -> existing.meaningEn
            }

            // Never overwrite a non-blank saved contextSentence with an empty or blank Agent 2 example.
            val decodedExamples = decodeExamplesChecked(existing.examplesJson)
            val updatedExamplesJson = if (decodedExamples.parseFailed || cleanExampleKo.isBlank()) {
                existing.examplesJson
            } else {
                val examples = decodedExamples.items.toMutableList()
                val normNewKo = FlashcardNormalizer.normalizeExampleSentence(cleanExampleKo)
                val alreadyHasExample = examples.any {
                    FlashcardNormalizer.normalizeExampleSentence(it.ko) == normNewKo
                }
                if (!alreadyHasExample) {
                    val articleExampleIndex = if (cleanReadingId.isNotBlank()) {
                        examples.indexOfFirst { it.articleId.trim() == cleanReadingId }
                    } else {
                        -1
                    }
                    if (articleExampleIndex >= 0 && examples[articleExampleIndex].ko.isBlank()) {
                        examples[articleExampleIndex] = examples[articleExampleIndex].copy(ko = cleanExampleKo)
                    } else if (articleExampleIndex < 0 || examples.none { it.ko.isNotBlank() }) {
                        examples.add(FlashcardExample(ko = cleanExampleKo, articleId = cleanReadingId))
                    }
                }
                encodeExamples(examples)
            }

            val updated = existing.copy(
                headword = updatedHeadword,
                normalizedKey = updatedNormalizedKey,
                pronunciation = existing.pronunciation?.takeIf { it.isNotBlank() } ?: cleanPronunciation,
                meaningRu = nextMeaningRu,
                meaningEn = nextMeaningEn,
                examplesJson = updatedExamplesJson,
                updatedAtEpochMs = nowEpochMs
            )
            flashcardDao.updateFlashcard(updated)
        }
    }

    /**
     * Prunes a deleted reading's ID from `sourceArticleIdsJson` (and matching example rows)
     * across any remaining flashcards that still reference it.
     */
    suspend fun pruneDeletedReadingReference(
        deletedReadingId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val cleanReadingId = deletedReadingId.trim()
        if (cleanReadingId.isBlank()) return
        database.withTransaction {
            val allCards = flashcardDao.getAllOnce()
            for (entity in allCards) {
                val decodedIds = decodeArticleIdsChecked(entity.sourceArticleIdsJson)
                if (decodedIds.parseFailed) continue
                if (decodedIds.items.none { it.trim() == cleanReadingId }) continue
                val remainingIds = decodedIds.items.filter { it.trim() != cleanReadingId }
                val decodedExamples = decodeExamplesChecked(entity.examplesJson)
                val updatedExamplesJson = if (decodedExamples.parseFailed) {
                    entity.examplesJson
                } else {
                    encodeExamples(
                        decodedExamples.items.filter { ex -> ex.articleId.trim() != cleanReadingId }
                    )
                }
                flashcardDao.updateFlashcard(
                    entity.copy(
                        sourceArticleIdsJson = encodeArticleIds(remainingIds),
                        examplesJson = updatedExamplesJson,
                        seenCount = remainingIds.size.coerceAtLeast(1),
                        updatedAtEpochMs = nowEpochMs
                    )
                )
            }
        }
    }

    /**
     * Resets seeded cards back to due NEW state only when explicitly replaying an empty session.
     */
    suspend fun replayAllActiveCardsIfNoneDue(nowEpochMs: Long = System.currentTimeMillis()) {
        database.withTransaction {
            if (flashcardDao.getDueActive(nowEpochMs).isNotEmpty()) return@withTransaction
            if (flashcardDao.countAll() == 0) {
                flashcardDao.insertAllIgnore(buildInitialTopikDeck(nowEpochMs))
            }
        }
    }

    private fun toDomain(entity: FlashcardEntity): FlashcardDomain = FlashcardDomain(
        id = entity.id,
        headword = entity.headword,
        normalizedKey = entity.normalizedKey,
        pronunciation = entity.pronunciation,
        hanja = entity.hanja,
        levelTag = entity.levelTag,
        meaningRu = entity.meaningRu,
        meaningEn = entity.meaningEn,
        status = FlashcardStatus.fromRaw(entity.status),
        seenCount = entity.seenCount,
        sourceArticleIds = decodeArticleIds(entity.sourceArticleIdsJson),
        examples = decodeExamples(entity.examplesJson),
        note = entity.note,
        isLeech = entity.isLeech,
        createdAtEpochMs = entity.createdAtEpochMs,
        updatedAtEpochMs = entity.updatedAtEpochMs,
        priorityBoost = entity.priorityBoost,
        cardState = FlashcardCardState.fromRaw(entity.cardState),
        stabilityLong = entity.stabilityLong,
        stabilityShort = entity.stabilityShort,
        difficulty = entity.difficulty,
        reps = entity.reps,
        lapses = entity.lapses,
        lastReviewEpochMs = entity.lastReviewEpochMs,
        dueEpochMs = entity.dueEpochMs
    )

    private data class DecodedList<T>(val items: List<T>, val parseFailed: Boolean)

    private fun decodeArticleIdsChecked(rawJson: String): DecodedList<String> {
        if (rawJson.isBlank()) return DecodedList(emptyList(), parseFailed = false)
        return try {
            DecodedList(json.decodeFromString(stringListSerializer, rawJson), parseFailed = false)
        } catch (t: Throwable) {
            runCatching { Log.w(TAG, "Failed decoding sourceArticleIdsJson; preserving raw payload", t) }
            DecodedList(emptyList(), parseFailed = true)
        }
    }

    private fun decodeArticleIds(rawJson: String): List<String> =
        decodeArticleIdsChecked(rawJson).items

    private fun encodeArticleIds(ids: List<String>): String =
        json.encodeToString(stringListSerializer, ids.distinct())

    private fun decodeExamplesChecked(rawJson: String): DecodedList<FlashcardExample> {
        if (rawJson.isBlank()) return DecodedList(emptyList(), parseFailed = false)
        return try {
            DecodedList(json.decodeFromString(exampleListSerializer, rawJson), parseFailed = false)
        } catch (t: Throwable) {
            runCatching { Log.w(TAG, "Failed decoding examplesJson; preserving raw payload", t) }
            DecodedList(emptyList(), parseFailed = true)
        }
    }

    private fun decodeExamples(rawJson: String): List<FlashcardExample> =
        decodeExamplesChecked(rawJson).items

    private fun encodeExamples(examples: List<FlashcardExample>): String =
        json.encodeToString(exampleListSerializer, examples)

    private fun buildInitialTopikDeck(now: Long): List<FlashcardEntity> {
        val base = now - 60_000L
        return listOf(
            FlashcardEntity(
                headword = "기여하다",
                normalizedKey = FlashcardNormalizer.normalize("기여하다"),
                pronunciation = "기여하다",
                hanja = "寄與",
                levelTag = "4급",
                meaningRu = "вносить вклад, способствовать",
                meaningEn = "to contribute to",
                status = FlashcardEntity.STATUS_ACTIVE,
                seenCount = 2,
                sourceArticleIdsJson = encodeArticleIds(listOf("seed_env_1", "seed_econ_2")),
                examplesJson = encodeExamples(
                    listOf(
                        FlashcardExample(
                            ko = "재생 에너지는 환경 보호에 크게 기여한다.",
                            ru = "Возобновляемая энергия вносит большой вклад в защиту окружающей среды.",
                            en = "Renewable energy greatly contributes to environmental protection.",
                            articleId = "seed_env_1"
                        )
                    )
                ),
                createdAtEpochMs = base,
                updatedAtEpochMs = base,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L
            ),
            FlashcardEntity(
                headword = "영향",
                normalizedKey = FlashcardNormalizer.normalize("영향"),
                pronunciation = "영향",
                hanja = "影響",
                levelTag = "3급",
                meaningRu = "влияние, воздействие",
                meaningEn = "influence, impact",
                status = FlashcardEntity.STATUS_ACTIVE,
                seenCount = 1,
                sourceArticleIdsJson = encodeArticleIds(listOf("seed_tech_1")),
                examplesJson = encodeExamples(
                    listOf(
                        FlashcardExample(
                            ko = "스마트폰은 우리의 일상생활에 큰 영향을 미친다.",
                            ru = "Смартфоны оказывают большое влияние на нашу повседневную жизнь.",
                            en = "Smartphones have a huge impact on our daily lives.",
                            articleId = "seed_tech_1"
                        )
                    )
                ),
                createdAtEpochMs = base + 1,
                updatedAtEpochMs = base + 1,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L
            ),
            FlashcardEntity(
                headword = "추세",
                normalizedKey = FlashcardNormalizer.normalize("추세"),
                pronunciation = "추세",
                hanja = "趨勢",
                levelTag = "5급",
                meaningRu = "тенденция, тренд",
                meaningEn = "trend, tendency",
                status = FlashcardEntity.STATUS_ACTIVE,
                seenCount = 1,
                sourceArticleIdsJson = encodeArticleIds(listOf("seed_soc_1")),
                examplesJson = encodeExamples(
                    listOf(
                        FlashcardExample(
                            ko = "최근 혼자 사는 1인 가구가 늘어나는 추세이다.",
                            ru = "В последнее время наблюдается тенденция роста числа одиноких домохозяйств.",
                            en = "Recently there has been a trend toward more single-person households.",
                            articleId = "seed_soc_1"
                        )
                    )
                ),
                createdAtEpochMs = base + 2,
                updatedAtEpochMs = base + 2,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L
            ),
            FlashcardEntity(
                headword = "극복하다",
                normalizedKey = FlashcardNormalizer.normalize("극복하다"),
                pronunciation = "극뽀카다",
                hanja = "克服",
                levelTag = "4급",
                meaningRu = "преодолевать, справляться",
                meaningEn = "to overcome",
                status = FlashcardEntity.STATUS_ACTIVE,
                seenCount = 1,
                sourceArticleIdsJson = encodeArticleIds(listOf("seed_bio_1")),
                examplesJson = encodeExamples(
                    listOf(
                        FlashcardExample(
                            ko = "그는 수많은 어려움을 극복하고 목표를 이루었다.",
                            ru = "Он преодолел множество трудностей и достиг своей цели.",
                            en = "He overcame countless difficulties and achieved his goal.",
                            articleId = "seed_bio_1"
                        )
                    )
                ),
                createdAtEpochMs = base + 3,
                updatedAtEpochMs = base + 3,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L
            ),
            FlashcardEntity(
                headword = "원활하다",
                normalizedKey = FlashcardNormalizer.normalize("원활하다"),
                pronunciation = "원활하다",
                hanja = "圓滑",
                levelTag = "5급",
                meaningRu = "гладкий, беспрепятственный, слаженный",
                meaningEn = "smooth, harmonious",
                status = FlashcardEntity.STATUS_ACTIVE,
                seenCount = 1,
                sourceArticleIdsJson = encodeArticleIds(listOf("seed_work_1")),
                examplesJson = encodeExamples(
                    listOf(
                        FlashcardExample(
                            ko = "원활한 소통이 팀워크의 가장 중요한 기본이다.",
                            ru = "Слаженное общение — важнейшая основа командной работы.",
                            en = "Smooth communication is the essential foundation of teamwork.",
                            articleId = "seed_work_1"
                        )
                    )
                ),
                createdAtEpochMs = base + 4,
                updatedAtEpochMs = base + 4,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L
            ),
            FlashcardEntity(
                headword = "개선하다",
                normalizedKey = FlashcardNormalizer.normalize("개선하다"),
                pronunciation = "개선하다",
                hanja = "改善",
                levelTag = "4급",
                meaningRu = "улучшать, совершенствовать",
                meaningEn = "to improve, to reform",
                status = FlashcardEntity.STATUS_ACTIVE,
                seenCount = 2,
                sourceArticleIdsJson = encodeArticleIds(listOf("seed_health_1", "seed_city_2")),
                examplesJson = encodeExamples(
                    listOf(
                        FlashcardExample(
                            ko = "생활 습관을 개선하면 건강이 눈에 띄게 좋아진다.",
                            ru = "Если улучшить образ жизни, здоровье заметно укрепится.",
                            en = "Improving your daily habits noticeably boosts your health.",
                            articleId = "seed_health_1"
                        )
                    )
                ),
                createdAtEpochMs = base + 5,
                updatedAtEpochMs = base + 5,
                cardState = FlashcardEntity.STATE_NEW,
                dueEpochMs = 0L
            )
        )
    }

    private companion object {
        const val TAG = "FlashcardRepository"
        const val SQLITE_BIND_CHUNK_SIZE = 500
    }
}

enum class FlashcardBulkAction {
    ACTIVATE,
    PRIORITIZE,
    ARCHIVE
}

data class DictionaryWordInput(
    val headword: String,
    val meaning: String = "",
    val pronunciation: String? = null,
    val exampleKo: String = "",
    val articleId: String = "",
    val articleTitle: String = ""
)

data class FlashcardBulkUndoSnapshot(
    val updatedCount: Int,
    val previousEntities: List<FlashcardEntity>,
    val createdCardIds: List<Long>
)

