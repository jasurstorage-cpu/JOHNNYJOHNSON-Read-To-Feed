package com.example

import com.example.data.local.AppLanguage
import com.example.data.local.entity.FlashcardEntity
import com.example.data.local.entity.ReviewLogEntity
import com.example.domain.flashcards.FlashcardCardState
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardQueueBuilder
import com.example.domain.flashcards.FlashcardRating
import com.example.domain.flashcards.FlashcardStatus
import com.example.domain.flashcards.Fsrs7Math
import com.example.domain.flashcards.Fsrs7Scheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Fsrs7SchedulerTest {

    private val scheduler = Fsrs7Scheduler()
    private val oneDayMs = Fsrs7Math.ONE_DAY_MS

    @Test
    fun newCardRatedGoodSixTimesAt90Retention_matchesExpectedExpansion() {
        val target = listOf(3, 14, 48, 148, 439, 1272)
        var card = sampleCard(id = 1L)
        var now = 1_700_000_000_000L
        val actualIntervals = mutableListOf<Int>()

        repeat(6) {
            val result = scheduler.schedule(
                card = card,
                rating = FlashcardRating.GOOD,
                nowEpochMs = now,
                desiredRetention = 0.90
            )
            assertEquals(FlashcardCardState.REVIEW, result.nextState)
            assertFalse(result.isIntradayRequeue)

            val days = ((result.nextDueEpochMs - now) / oneDayMs).toInt()
            actualIntervals.add(days)

            card = card.copy(
                cardState = result.nextState,
                stabilityLong = result.nextStabilityLong,
                stabilityShort = result.nextStabilityShort,
                difficulty = result.nextDifficulty,
                reps = result.nextReps,
                lapses = result.nextLapses,
                lastReviewEpochMs = now,
                dueEpochMs = result.nextDueEpochMs,
                isLeech = result.nextIsLeech
            )
            now = result.nextDueEpochMs
        }

        // Verify strictly expanding intervals matching exp(w[a] - 1.5), NOT exploding exp(w[a])
        for (i in 1 until actualIntervals.size) {
            assertTrue(
                "Interval should strictly expand at step $i: $actualIntervals",
                actualIntervals[i] > actualIntervals[i - 1]
            )
        }
        assertTrue(
            "Step 1 should be near 3-4 days, got ${actualIntervals[0]}",
            actualIntervals[0] in 3..4
        )
        for (i in 1 until target.size) {
            val ratio = actualIntervals[i].toDouble() / target[i].toDouble()
            assertTrue(
                "Step ${i + 1} expected near ${target[i]}d, got ${actualIntervals[i]}d (full: $actualIntervals)",
                ratio in 0.85..1.15
            )
        }
    }

    @Test
    fun matureCardLapse_dropsSharplyAndCapsShortStability() {
        val now = 1_700_000_000_000L
        val matureCard = sampleCard(
            id = 2L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 708.0,
            stabilityShort = 500.0,
            difficulty = 3.53,
            reps = 6,
            lapses = 0,
            lastReviewEpochMs = now - 708L * oneDayMs,
            dueEpochMs = now
        )

        val result = scheduler.schedule(
            card = matureCard,
            rating = FlashcardRating.AGAIN,
            nowEpochMs = now,
            desiredRetention = 0.90
        )

        assertEquals(FlashcardCardState.RELEARNING, result.nextState)
        assertTrue(result.isIntradayRequeue)
        assertEquals(now + Fsrs7Math.TEN_MINUTES_MS, result.nextDueEpochMs)
        assertEquals(1, result.nextLapses)
        assertFalse(result.nextIsLeech)
        assertTrue("Stability must drop sharply from 708d, got ${result.nextStabilityLong}", result.nextStabilityLong < 60.0)
        assertTrue("Stability must stay >= S_MIN", result.nextStabilityLong >= Fsrs7Math.S_MIN)
        assertTrue(
            "S_short' (${result.nextStabilityShort}) must be <= 0.8 * S_long' (${0.8 * result.nextStabilityLong})",
            result.nextStabilityShort <= 0.8 * result.nextStabilityLong + 1e-9
        )
    }

    @Test
    fun retention85_producesStrictlyLongerIntervalsThan90() {
        val now = 1_700_000_000_000L
        val card = sampleCard(
            id = 3L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 48.0,
            stabilityShort = 28.0,
            difficulty = 3.53,
            reps = 3,
            lastReviewEpochMs = now - 48L * oneDayMs,
            dueEpochMs = now
        )

        val at85 = scheduler.schedule(card, FlashcardRating.GOOD, now, desiredRetention = 0.85)
        val at90 = scheduler.schedule(card, FlashcardRating.GOOD, now, desiredRetention = 0.90)

        assertTrue(
            "0.85 retention (${at85.nextDueEpochMs - now}) must be strictly longer than 0.90 (${at90.nextDueEpochMs - now})",
            at85.nextDueEpochMs > at90.nextDueEpochMs
        )

        val labels = scheduler.previewIntervals(card, now, AppLanguage.ENGLISH, desiredRetention = 0.85)
        assertEquals("10 m", labels.again)
        val ruLabels = scheduler.previewIntervals(card, now, AppLanguage.RUSSIAN, desiredRetention = 0.85)
        assertEquals("10 м", ruLabels.again)
    }

    @Test
    fun hardGoodEasy_produceMonotonicIntervals() {
        val now = 1_700_000_000_000L
        val reviewed = sampleCard(
            id = 4L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 3.9221,
            stabilityShort = 2.6306,
            difficulty = 3.53,
            reps = 1,
            lastReviewEpochMs = now - 4L * oneDayMs,
            dueEpochMs = now
        )

        val again = scheduler.schedule(reviewed, FlashcardRating.AGAIN, now, 0.90)
        val hard = scheduler.schedule(reviewed, FlashcardRating.HARD, now, 0.90)
        val good = scheduler.schedule(reviewed, FlashcardRating.GOOD, now, 0.90)
        val easy = scheduler.schedule(reviewed, FlashcardRating.EASY, now, 0.90)

        assertTrue(again.nextDueEpochMs < hard.nextDueEpochMs)
        assertTrue(hard.nextDueEpochMs < good.nextDueEpochMs)
        assertTrue(good.nextDueEpochMs < easy.nextDueEpochMs)
    }

    @Test
    fun leechFlagTurnsTrueAtSixLapses() {
        val now = 1_700_000_000_000L
        val fiveLapses = sampleCard(
            id = 5L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 10.0,
            stabilityShort = 6.0,
            difficulty = 6.0,
            reps = 8,
            lapses = 5,
            isLeech = false,
            lastReviewEpochMs = now - 10L * oneDayMs,
            dueEpochMs = now
        )

        val result = scheduler.schedule(fiveLapses, FlashcardRating.AGAIN, now, 0.85)
        assertEquals(6, result.nextLapses)
        assertTrue(result.nextIsLeech)
    }

    @Test
    fun undoSnapshot_restoresExactPreviousStateFields() {
        val now = 1_700_000_000_000L
        val originalEntity = FlashcardEntity(
            id = 42L,
            headword = "기여하다",
            normalizedKey = "기여하다",
            status = FlashcardEntity.STATUS_ACTIVE,
            cardState = FlashcardEntity.STATE_REVIEW,
            stabilityLong = 25.4,
            stabilityShort = 14.2,
            difficulty = 5.75,
            reps = 4,
            lapses = 5,
            lastReviewEpochMs = now - 25L * oneDayMs,
            dueEpochMs = now,
            isLeech = false
        )

        val log = ReviewLogEntity(
            id = 7L,
            cardId = originalEntity.id,
            rating = FlashcardRating.AGAIN.value,
            reviewedAtEpochMs = now,
            studyDayKey = "2026-12-24",
            prevState = originalEntity.cardState,
            prevStabilityLong = originalEntity.stabilityLong,
            prevStabilityShort = originalEntity.stabilityShort,
            prevDifficulty = originalEntity.difficulty,
            prevReps = originalEntity.reps,
            prevLapses = originalEntity.lapses,
            prevLastReviewEpochMs = originalEntity.lastReviewEpochMs,
            prevDueEpochMs = originalEntity.dueEpochMs,
            prevIsLeech = originalEntity.isLeech
        )

        val postLapse = scheduler.schedule(
            card = sampleCard(
                id = originalEntity.id,
                cardState = FlashcardCardState.fromRaw(originalEntity.cardState),
                stabilityLong = originalEntity.stabilityLong,
                stabilityShort = originalEntity.stabilityShort,
                difficulty = originalEntity.difficulty,
                reps = originalEntity.reps,
                lapses = originalEntity.lapses,
                lastReviewEpochMs = originalEntity.lastReviewEpochMs,
                dueEpochMs = originalEntity.dueEpochMs,
                isLeech = originalEntity.isLeech
            ),
            rating = FlashcardRating.AGAIN,
            nowEpochMs = now,
            desiredRetention = 0.85
        )
        val mutated = originalEntity.copy(
            cardState = postLapse.nextState.name,
            stabilityLong = postLapse.nextStabilityLong,
            stabilityShort = postLapse.nextStabilityShort,
            difficulty = postLapse.nextDifficulty,
            reps = postLapse.nextReps,
            lapses = postLapse.nextLapses,
            lastReviewEpochMs = now,
            dueEpochMs = postLapse.nextDueEpochMs,
            isLeech = postLapse.nextIsLeech
        )

        assertTrue(mutated.isLeech)
        assertEquals(6, mutated.lapses)

        // Exact restore mirroring FlashcardRepository.undoReview
        val restored = mutated.copy(
            cardState = log.prevState,
            stabilityLong = log.prevStabilityLong,
            stabilityShort = log.prevStabilityShort,
            difficulty = log.prevDifficulty,
            reps = log.prevReps,
            lapses = log.prevLapses,
            lastReviewEpochMs = log.prevLastReviewEpochMs,
            dueEpochMs = log.prevDueEpochMs,
            isLeech = log.prevIsLeech
        )

        assertEquals(originalEntity.cardState, restored.cardState)
        assertEquals(originalEntity.stabilityLong, restored.stabilityLong, 1e-12)
        assertEquals(originalEntity.stabilityShort, restored.stabilityShort, 1e-12)
        assertEquals(originalEntity.difficulty, restored.difficulty, 1e-12)
        assertEquals(originalEntity.reps, restored.reps)
        assertEquals(originalEntity.lapses, restored.lapses)
        assertEquals(originalEntity.lastReviewEpochMs, restored.lastReviewEpochMs)
        assertEquals(originalEntity.dueEpochMs, restored.dueEpochMs)
        assertEquals(originalEntity.isLeech, restored.isLeech)
    }

    @Test
    fun queueBuilder_ordersRelearningThenLowestRetrievabilityThenMultiArticleNew() {
        val now = 1_700_000_000_000L
        val relearn = sampleCard(
            id = 10L,
            cardState = FlashcardCardState.RELEARNING,
            dueEpochMs = now - 1000L
        )
        val fragileReview = sampleCard(
            id = 11L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 5.0,
            stabilityShort = 3.0,
            difficulty = 6.0,
            lastReviewEpochMs = now - 20L * oneDayMs,
            dueEpochMs = now - 15L * oneDayMs
        )
        val safeReview = sampleCard(
            id = 12L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 30.0,
            stabilityShort = 20.0,
            difficulty = 3.0,
            lastReviewEpochMs = now - 30L * oneDayMs,
            dueEpochMs = now
        )
        val singleArticleNew = sampleCard(
            id = 13L,
            cardState = FlashcardCardState.NEW,
            sourceArticleIds = listOf("a1"),
            createdAtEpochMs = now
        )
        val multiArticleNew = sampleCard(
            id = 14L,
            cardState = FlashcardCardState.NEW,
            sourceArticleIds = listOf("a1", "a2"),
            createdAtEpochMs = now - 5000L
        )

        val queue = FlashcardQueueBuilder.build(
            activeCards = listOf(singleArticleNew, safeReview, multiArticleNew, relearn, fragileReview),
            nowEpochMs = now,
            dailyNewLimit = 1,
            todayBonus = 0,
            newReviewedToday = 0,
            scheduler = scheduler
        )

        assertEquals(listOf(10L, 11L, 12L, 14L), queue.sessionCards.map { it.id })
        assertEquals(1, queue.remainingNewCount)
    }

    private fun sampleCard(
        id: Long,
        cardState: FlashcardCardState = FlashcardCardState.NEW,
        stabilityLong: Double = 0.0,
        stabilityShort: Double = 0.0,
        difficulty: Double = 0.0,
        reps: Int = 0,
        lapses: Int = 0,
        isLeech: Boolean = false,
        lastReviewEpochMs: Long? = null,
        dueEpochMs: Long = 0L,
        sourceArticleIds: List<String> = listOf("art_1"),
        createdAtEpochMs: Long = 1_699_000_000_000L
    ): FlashcardDomain = FlashcardDomain(
        id = id,
        headword = "기여하다",
        normalizedKey = "기여하다_$id",
        pronunciation = "기여하다",
        hanja = "寄與",
        levelTag = "4급",
        meaningRu = "вносить вклад",
        meaningEn = "to contribute",
        status = FlashcardStatus.ACTIVE,
        seenCount = sourceArticleIds.size,
        sourceArticleIds = sourceArticleIds,
        examples = emptyList(),
        note = null,
        isLeech = isLeech,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = createdAtEpochMs,
        priorityBoost = 0,
        cardState = cardState,
        stabilityLong = stabilityLong,
        stabilityShort = stabilityShort,
        difficulty = difficulty,
        reps = reps,
        lapses = lapses,
        lastReviewEpochMs = lastReviewEpochMs,
        dueEpochMs = dueEpochMs
    )
}
