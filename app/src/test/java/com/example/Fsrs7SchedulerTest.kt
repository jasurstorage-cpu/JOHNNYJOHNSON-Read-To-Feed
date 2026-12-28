package com.example

import com.example.data.local.AppLanguage
import com.example.data.local.entity.FlashcardEntity
import com.example.data.local.entity.ReviewLogEntity
import com.example.domain.flashcards.FlashcardCardState
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardNormalizer
import com.example.domain.flashcards.FlashcardQueueBuilder
import com.example.domain.flashcards.FlashcardRating
import com.example.domain.flashcards.FlashcardStatus
import com.example.domain.flashcards.Fsrs7Math
import com.example.domain.flashcards.Fsrs7Scheduler
import com.example.domain.flashcards.StubFlashcardScheduler
import com.example.ui.common.LocalDayUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

class Fsrs7SchedulerTest {

    private val scheduler = Fsrs7Scheduler()
    private val oneDayMs = Fsrs7Math.ONE_DAY_MS

    @Test
    fun dualRetrievability_atZeroIsOneAndDecreasesWithDifficulty() {
        assertEquals(
            1.0,
            Fsrs7Math.dualRetrievability(elapsedDays = 0.0, stabilityLong = 10.0, stabilityShort = 8.0, difficulty = 1.0),
            1e-12
        )
        assertEquals(
            1.0,
            Fsrs7Math.dualRetrievability(elapsedDays = 0.0, stabilityLong = 10.0, stabilityShort = 8.0, difficulty = 10.0),
            1e-12
        )

        val r1d1 = Fsrs7Math.dualRetrievability(elapsedDays = 1.0, stabilityLong = 10.0, stabilityShort = 8.0, difficulty = 1.0)
        val r1d10 = Fsrs7Math.dualRetrievability(elapsedDays = 1.0, stabilityLong = 10.0, stabilityShort = 8.0, difficulty = 10.0)
        assertTrue("Expected R(1, D=10)=$r1d10 <= R(1, D=1)=$r1d1", r1d10 <= r1d1)

        val r10d1 = Fsrs7Math.dualRetrievability(elapsedDays = 10.0, stabilityLong = 10.0, stabilityShort = 8.0, difficulty = 1.0)
        val r10d10 = Fsrs7Math.dualRetrievability(elapsedDays = 10.0, stabilityLong = 10.0, stabilityShort = 8.0, difficulty = 10.0)
        assertTrue("Expected R(10, D=10)=$r10d10 <= R(10, D=1)=$r10d1", r10d10 <= r10d1)
    }

    @Test
    fun newCardRatedGoodSixTimes_at90And85Retention_expandsCleanly() {
        // NOTE: Using the verbatim FSRS-7 dualRetrievability formula
        //   timeScale = exp((w[32] - 0.3) * (safeD - 5.0))
        // with the fixed DEFAULT_WEIGHTS w[0..33] and 10-year safety cap (3650d) yields:
        //   R = 0.90 -> intervals [5, 27, 94, 298, 900, 2652] (sLong [3.9, 11.1, 31.1, 87.2, 245.1, 691.3])
        //   R = 0.85 -> intervals [15, 98, 453, 1895, 3650, 3650] (capped at MAX_INTERVAL_DAYS = 3650)
        // (Flipping timeScale's sign would violate R(D=10) <= R(D=1) for t >= 5.)
        val expected90 = listOf(5, 27, 94, 298, 900, 2652)
        val expected85 = listOf(15, 98, 453, 1895, 3650, 3650)

        val actual90 = simulateSixGoodIntervals(desiredRetention = 0.90)
        val actual85 = simulateSixGoodIntervals(desiredRetention = 0.85)

        for (i in 1 until actual90.size) {
            assertTrue("R=0.90 interval should strictly expand at step $i: $actual90", actual90[i] > actual90[i - 1])
            assertTrue(
                "R=0.85 interval should expand (or plateau at cap ${Fsrs7Math.MAX_INTERVAL_DAYS}) at step $i: $actual85",
                actual85[i] > actual85[i - 1] || actual85[i] == Fsrs7Math.MAX_INTERVAL_DAYS
            )
        }
        assertEquals(Fsrs7Math.MAX_INTERVAL_DAYS, actual85[4])
        assertEquals(Fsrs7Math.MAX_INTERVAL_DAYS, actual85[5])
        for (i in expected90.indices) {
            assertEquals("R=0.90 step ${i + 1} mismatch in $actual90", expected90[i], actual90[i])
            assertEquals("R=0.85 step ${i + 1} mismatch in $actual85", expected85[i], actual85[i])
            assertTrue("Interval must never exceed ${Fsrs7Math.MAX_INTERVAL_DAYS}: ${actual85[i]}", actual85[i] <= Fsrs7Math.MAX_INTERVAL_DAYS)
            assertTrue("R=0.85 (${actual85[i]}) must be strictly longer than R=0.90 (${actual90[i]})", actual85[i] > actual90[i])
        }
    }

    @Test
    fun applyFuzz_respectsBoundsSmallIntervalsNegativeHashesAndCap() {
        assertEquals(1, Fsrs7Math.applyFuzz(baseDays = 1, cardId = 42L, reps = 3))
        assertEquals(1, Fsrs7Math.applyFuzz(baseDays = 0, cardId = 42L, reps = 3))
        assertEquals(1, Fsrs7Math.applyFuzz(baseDays = -5, cardId = 42L, reps = 3))

        val testBases = listOf(2, 3, 4, 10, 20, 100, 365, 3650, 5000)
        val testSeeds = listOf(
            -9_999_999L to 0,
            Long.MIN_VALUE to 7,
            Long.MAX_VALUE to Int.MAX_VALUE,
            0L to 0,
            12345L to 99
        )
        for (base in testBases) {
            val clampedBase = base.coerceIn(1, Fsrs7Math.MAX_INTERVAL_DAYS)
            val expectedSpread = kotlin.math.max(1, (clampedBase * 0.05).roundToInt())
            for ((cardId, reps) in testSeeds) {
                val fuzzed = Fsrs7Math.applyFuzz(baseDays = base, cardId = cardId, reps = reps)
                assertTrue("Fuzzed $fuzzed must be in [2, ${Fsrs7Math.MAX_INTERVAL_DAYS}]", fuzzed in 2..Fsrs7Math.MAX_INTERVAL_DAYS)
                val delta = fuzzed - clampedBase
                assertTrue(
                    "base=$base cardId=$cardId reps=$reps gave delta=$delta exceeding ±$expectedSpread",
                    kotlin.math.abs(delta) <= expectedSpread
                )
            }
        }
        // Determinism: same seed always returns the same value.
        val first = Fsrs7Math.applyFuzz(100, cardId = 77L, reps = 5)
        val second = Fsrs7Math.applyFuzz(100, cardId = 77L, reps = 5)
        assertEquals(first, second)
    }

    @Test(expected = IllegalArgumentException::class)
    fun schedulerInit_rejectsWrongWeightsSize() {
        Fsrs7Scheduler(weights = DoubleArray(33))
    }

    @Test
    fun withFuzzEnabled_previewIntervalsMatchesScheduledDayCount() {
        val fuzzedScheduler = Fsrs7Scheduler(enableFuzz = true)
        val now = LocalDayUtil.studyDayRangeMillis(LocalDayUtil.studyDayEpochDay(1_700_000_000_000L)).first + 3_600_000L
        val nowStudyDay = LocalDayUtil.studyDayEpochDay(now)

        for (cardId in 1L..30L) {
            val card = sampleCard(
                id = cardId,
                cardState = FlashcardCardState.REVIEW,
                stabilityLong = 20.0 + cardId * 3.0,
                stabilityShort = 15.0 + cardId,
                difficulty = 4.5,
                reps = (cardId % 7L).toInt(),
                lastReviewEpochMs = now - 20L * oneDayMs,
                dueEpochMs = now
            )
            val labels = fuzzedScheduler.previewIntervals(card, now, AppLanguage.ENGLISH, desiredRetention = 0.85)
            val hardRes = fuzzedScheduler.schedule(card, FlashcardRating.HARD, now, desiredRetention = 0.85)
            val goodRes = fuzzedScheduler.schedule(card, FlashcardRating.GOOD, now, desiredRetention = 0.85)
            val easyRes = fuzzedScheduler.schedule(card, FlashcardRating.EASY, now, desiredRetention = 0.85)

            val hardDays = (LocalDayUtil.studyDayEpochDay(hardRes.nextDueEpochMs) - nowStudyDay).toInt()
            val goodDays = (LocalDayUtil.studyDayEpochDay(goodRes.nextDueEpochMs) - nowStudyDay).toInt()
            val easyDays = (LocalDayUtil.studyDayEpochDay(easyRes.nextDueEpochMs) - nowStudyDay).toInt()

            assertEquals("cardId=$cardId HARD label mismatch", Fsrs7Math.formatInterval(hardDays, false, AppLanguage.ENGLISH), labels.hard)
            assertEquals("cardId=$cardId GOOD label mismatch", Fsrs7Math.formatInterval(goodDays, false, AppLanguage.ENGLISH), labels.good)
            assertEquals("cardId=$cardId EASY label mismatch", Fsrs7Math.formatInterval(easyDays, false, AppLanguage.ENGLISH), labels.easy)
            assertTrue("cardId=$cardId monotonicity hard<=good failed", hardDays <= goodDays)
            assertTrue("cardId=$cardId monotonicity good<=easy failed", goodDays <= easyDays)
            assertTrue("cardId=$cardId exceeds MAX_INTERVAL_DAYS", easyDays <= Fsrs7Math.MAX_INTERVAL_DAYS)
        }
    }

    @Test
    fun queueBuilder_appendsLearnAheadWithin20MinAndExcludesLaterCards() {
        val now = 1_700_000_000_000L
        val overdueLearning = sampleCard(id = 1L, cardState = FlashcardCardState.LEARNING, dueEpochMs = now - 120_000L)
        val dueRelearn = sampleCard(id = 7L, cardState = FlashcardCardState.RELEARNING, dueEpochMs = now - 60_000L)
        val dueReview = sampleCard(
            id = 2L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 10.0,
            stabilityShort = 8.0,
            difficulty = 5.0,
            lastReviewEpochMs = now - 10L * oneDayMs,
            dueEpochMs = now
        )
        val newCard = sampleCard(id = 3L, cardState = FlashcardCardState.NEW)
        val aheadIn10Min = sampleCard(
            id = 4L,
            cardState = FlashcardCardState.RELEARNING,
            dueEpochMs = now + 10L * 60L * 1000L
        )
        val aheadIn2Min = sampleCard(
            id = 5L,
            cardState = FlashcardCardState.LEARNING,
            dueEpochMs = now + 2L * 60L * 1000L
        )
        val excludedIn25Min = sampleCard(
            id = 6L,
            cardState = FlashcardCardState.RELEARNING,
            dueEpochMs = now + 25L * 60L * 1000L
        )

        val queue = FlashcardQueueBuilder.build(
            activeCards = listOf(excludedIn25Min, aheadIn10Min, dueRelearn, newCard, dueReview, aheadIn2Min, overdueLearning),
            nowEpochMs = now,
            dailyNewLimit = 10,
            todayBonus = 0,
            newReviewedToday = 0,
            scheduler = scheduler
        )

        val ids = queue.sessionCards.map { it.id }
        assertEquals(listOf(1L, 7L, 2L, 3L, 5L, 4L), ids)
        assertEquals(ids.size, ids.toSet().size)
        assertFalse(6L in ids)
    }

    @Test
    fun queueBuilder_priorityBoostSortsAheadInReviewAndNewBuckets() {
        val now = 1_700_000_000_000L
        val fragileNormalReview = sampleCard(
            id = 101L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 3.0,
            stabilityShort = 2.0,
            difficulty = 7.0,
            lastReviewEpochMs = now - 30L * oneDayMs,
            dueEpochMs = now - 25L * oneDayMs,
            priorityBoost = 0
        )
        val boostedReview = sampleCard(
            id = 102L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 40.0,
            stabilityShort = 30.0,
            difficulty = 3.0,
            lastReviewEpochMs = now - 5L * oneDayMs,
            dueEpochMs = now,
            priorityBoost = 1
        )
        val multiArticleNormalNew = sampleCard(
            id = 103L,
            cardState = FlashcardCardState.NEW,
            sourceArticleIds = listOf("a1", "a2", "a3"),
            createdAtEpochMs = now,
            priorityBoost = 0
        )
        val boostedSingleArticleNew = sampleCard(
            id = 104L,
            cardState = FlashcardCardState.NEW,
            sourceArticleIds = listOf("a1"),
            createdAtEpochMs = now - 10_000L,
            priorityBoost = 1
        )

        val queue = FlashcardQueueBuilder.build(
            activeCards = listOf(fragileNormalReview, multiArticleNormalNew, boostedReview, boostedSingleArticleNew),
            nowEpochMs = now,
            dailyNewLimit = 10,
            todayBonus = 0,
            newReviewedToday = 0,
            scheduler = scheduler
        )

        assertEquals(listOf(102L, 101L, 104L, 103L), queue.sessionCards.map { it.id })
    }

    @Test
    fun againRating_incrementsLapsesOnlyFromReview_andFlagsLeechAtSix() {
        val now = 1_700_000_000_000L
        val stub = StubFlashcardScheduler()

        val newCard = sampleCard(id = 200L, cardState = FlashcardCardState.NEW, lapses = 0)
        val fromNew = scheduler.schedule(newCard, FlashcardRating.AGAIN, now, 0.85)
        assertEquals(FlashcardCardState.LEARNING, fromNew.nextState)
        assertEquals(0, fromNew.nextLapses)
        assertFalse(fromNew.nextIsLeech)
        assertEquals(0, stub.schedule(newCard, FlashcardRating.AGAIN, now, 0.85).nextLapses)

        val learningCard = sampleCard(
            id = 201L,
            cardState = FlashcardCardState.LEARNING,
            stabilityLong = 0.5,
            stabilityShort = 0.4,
            difficulty = 6.0,
            lapses = 0,
            lastReviewEpochMs = now - 600_000L,
            dueEpochMs = now
        )
        val fromLearning = scheduler.schedule(learningCard, FlashcardRating.AGAIN, now, 0.85)
        assertEquals(0, fromLearning.nextLapses)
        assertEquals(0, stub.schedule(learningCard, FlashcardRating.AGAIN, now, 0.85).nextLapses)

        val relearningCard = learningCard.copy(
            id = 202L,
            cardState = FlashcardCardState.RELEARNING,
            lapses = 5
        )
        val fromRelearning = scheduler.schedule(relearningCard, FlashcardRating.AGAIN, now, 0.85)
        assertEquals(5, fromRelearning.nextLapses)
        assertFalse(fromRelearning.nextIsLeech)
        assertEquals(5, stub.schedule(relearningCard, FlashcardRating.AGAIN, now, 0.85).nextLapses)

        val reviewCard = relearningCard.copy(
            id = 203L,
            cardState = FlashcardCardState.REVIEW,
            lapses = 5
        )
        val fromReview = scheduler.schedule(reviewCard, FlashcardRating.AGAIN, now, 0.85)
        assertEquals(6, fromReview.nextLapses)
        assertTrue(fromReview.nextIsLeech)
        assertEquals(6, stub.schedule(reviewCard, FlashcardRating.AGAIN, now, 0.85).nextLapses)
    }

    @Test
    fun updateDifficulty_appliesMeanReversionAndLapseTerm() {
        val dInit4 = Fsrs7Math.dInitRaw(4)
        val current = 5.0
        val expectedNeutral = 0.01 * dInit4 + 0.99 * current
        val actualNeutral = Fsrs7Math.updateDifficulty(currentDifficulty = current, rating = 3, retrievability = 0.9)
        assertEquals(expectedNeutral, actualNeutral, 1e-9)
        assertTrue("Expected fixed 0.01/0.99 mean reversion to move D from 5.0 toward dInitRaw(4)", actualNeutral < current)

        // Rating 1 applies l = r + 0.1 so higher R causes a larger upward difficulty shift.
        val afterHighR = Fsrs7Math.updateDifficulty(currentDifficulty = 4.0, rating = 1, retrievability = 0.9)
        val afterLowR = Fsrs7Math.updateDifficulty(currentDifficulty = 4.0, rating = 1, retrievability = 0.2)
        assertTrue("Higher R lapse ($afterHighR) should increase difficulty more than low R lapse ($afterLowR)", afterHighR > afterLowR)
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
        assertTrue("Stability must drop sharply from 708d, got ${result.nextStabilityLong}", result.nextStabilityLong in 10.0..60.0)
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
            "0.85 retention (${at85.nextDueEpochMs}) must be strictly longer than 0.90 (${at90.nextDueEpochMs})",
            at85.nextDueEpochMs > at90.nextDueEpochMs
        )

        val labels = scheduler.previewIntervals(card, now, AppLanguage.ENGLISH, desiredRetention = 0.85)
        assertEquals("10 m", labels.again)
        val ruLabels = scheduler.previewIntervals(card, now, AppLanguage.RUSSIAN, desiredRetention = 0.85)
        assertEquals("10 м", ruLabels.again)
    }

    @Test
    fun hardGoodEasy_produceMonotonicIntervalsAndShortStability() {
        val now = 1_700_000_000_000L
        val reviewed = sampleCard(
            id = 4L,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 3.9221,
            stabilityShort = 0.8 * 3.9221,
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
        assertTrue(hard.nextStabilityShort < good.nextStabilityShort)
        assertTrue(good.nextStabilityShort < easy.nextStabilityShort)
    }

    @Test
    fun nonIntradayDueEpoch_alignsToStudyDay4amRollover() {
        val tz = TimeZone.getDefault()
        val lateNightCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 24, 23, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val lateNightMs = lateNightCal.timeInMillis

        // NEW card rated HARD at 23:30 should align to 04:00 AM study-day start N days later.
        val out = Fsrs7Math.step(
            state = Fsrs7Math.MemoryState(FlashcardCardState.NEW, 0.0, 0.0, 0.0),
            rating = FlashcardRating.HARD,
            elapsedDays = 0.0,
            desiredRetention = 0.90
        )
        val unfuzzedScheduler = Fsrs7Scheduler(enableFuzz = false)
        val scheduled = unfuzzedScheduler.schedule(sampleCard(id = 99L), FlashcardRating.HARD, lateNightMs, 0.90)
        val expectedDue = LocalDayUtil.studyDayRangeMillis(
            LocalDayUtil.studyDayEpochDay(lateNightMs) + out.nextIntervalDays.toLong()
        ).first
        assertEquals(expectedDue, scheduled.nextDueEpochMs)

        val dueCal = Calendar.getInstance(tz).apply { timeInMillis = scheduled.nextDueEpochMs }
        assertEquals(LocalDayUtil.STUDY_DAY_OFFSET_HOURS, dueCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, dueCal.get(Calendar.MINUTE))
        assertEquals(0, dueCal.get(Calendar.SECOND))

        // Verify explicitly with a 1-day interval from 23:30 -> next calendar morning 04:00 AM.
        val oneDayLaterStudyStart = LocalDayUtil.studyDayRangeMillis(
            LocalDayUtil.studyDayEpochDay(lateNightMs) + 1L
        ).first
        val oneDayLaterCal = Calendar.getInstance(tz).apply { timeInMillis = oneDayLaterStudyStart }
        assertEquals(2026, oneDayLaterCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, oneDayLaterCal.get(Calendar.MONTH))
        assertEquals(25, oneDayLaterCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(4, oneDayLaterCal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun edgeCases_zeroAndHugeElapsedAndRepeatedAgain_stayFiniteAndBounded() {
        val zeroR = Fsrs7Math.dualRetrievability(0.0, 10.0, 8.0, 5.0)
        assertEquals(1.0, zeroR, 1e-12)

        val hugeR = Fsrs7Math.dualRetrievability(10_000.0, 10.0, 8.0, 5.0)
        assertTrue("Expected finite R in [0, 1] at 10000d, got $hugeR", hugeR.isFinite() && hugeR in 0.0..1.0)

        var state = Fsrs7Math.MemoryState(
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 50.0,
            stabilityShort = 30.0,
            difficulty = 4.0,
            reps = 5,
            lapses = 0
        )
        repeat(10) {
            val out = Fsrs7Math.step(state, FlashcardRating.AGAIN, elapsedDays = 1.0, desiredRetention = 0.90)
            assertTrue("sLong must be finite", out.nextStabilityLong.isFinite())
            assertTrue("sShort must be finite", out.nextStabilityShort.isFinite())
            assertTrue("difficulty must be finite", out.nextDifficulty.isFinite())
            assertTrue("sLong >= S_MIN", out.nextStabilityLong >= Fsrs7Math.S_MIN)
            assertTrue("sShort >= S_MIN", out.nextStabilityShort >= Fsrs7Math.S_MIN)
            assertTrue("sShort <= 0.8 * sLong", out.nextStabilityShort <= 0.8 * out.nextStabilityLong + 1e-9)
            state = Fsrs7Math.MemoryState(
                cardState = out.nextState,
                stabilityLong = out.nextStabilityLong,
                stabilityShort = out.nextStabilityShort,
                difficulty = out.nextDifficulty,
                reps = out.nextReps,
                lapses = out.nextLapses,
                isLeech = out.nextIsLeech
            )
        }
        assertEquals(1, state.lapses)
        assertFalse(state.isLeech)
        assertTrue("Repeated AGAIN should saturate near S_MIN", state.stabilityShort == Fsrs7Math.S_MIN || state.stabilityShort < 0.05)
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
    fun normalizer_handlesNfcNfdParentheticalsAndGrammarPrefixes() {
        val nfc = Normalizer.normalize("기여하다", Normalizer.Form.NFC)
        val nfd = Normalizer.normalize("기여하다", Normalizer.Form.NFD)
        assertEquals(FlashcardNormalizer.normalize(nfc), FlashcardNormalizer.normalize(nfd))

        assertEquals(
            FlashcardNormalizer.normalize("기여"),
            FlashcardNormalizer.normalize("기여 (寄與)")
        )
        assertEquals(
            FlashcardNormalizer.normalize("기여"),
            FlashcardNormalizer.normalize("기여(寄與) ")
        )

        assertNotEquals(
            FlashcardNormalizer.normalize("-이"),
            FlashcardNormalizer.normalize("이")
        )
        assertNotEquals(
            FlashcardNormalizer.normalize("~고"),
            FlashcardNormalizer.normalize("고")
        )
        assertEquals("-이", FlashcardNormalizer.normalize("-이"))
        assertEquals("~고", FlashcardNormalizer.normalize("~고 (ending)"))
        assertEquals("", FlashcardNormalizer.normalize("~"))

        val exNfd = Normalizer.normalize("환경  보호", Normalizer.Form.NFD)
        assertEquals("환경 보호", FlashcardNormalizer.normalizeExampleSentence(exNfd))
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

    @Test
    fun queueBuilder_filtersOutInboxAndArchived_andSupportsUnlimitedAndBonus() {
        val now = 1_700_000_000_000L
        val inboxCard = sampleCard(id = 20L, status = FlashcardStatus.INBOX, cardState = FlashcardCardState.NEW)
        val archivedReview = sampleCard(
            id = 21L,
            status = FlashcardStatus.ARCHIVED,
            cardState = FlashcardCardState.REVIEW,
            stabilityLong = 5.0,
            stabilityShort = 4.0,
            difficulty = 5.0,
            lastReviewEpochMs = now - 5L * oneDayMs,
            dueEpochMs = now - 1000L
        )
        val activeNew1 = sampleCard(id = 22L, cardState = FlashcardCardState.NEW, createdAtEpochMs = now)
        val activeNew2 = sampleCard(id = 23L, cardState = FlashcardCardState.NEW, createdAtEpochMs = now - 1000L)
        val activeNew3 = sampleCard(id = 24L, cardState = FlashcardCardState.NEW, createdAtEpochMs = now - 2000L)

        val all = listOf(inboxCard, archivedReview, activeNew1, activeNew2, activeNew3)

        val unlimited = FlashcardQueueBuilder.build(
            activeCards = all,
            nowEpochMs = now,
            dailyNewLimit = -1,
            todayBonus = 0,
            newReviewedToday = 5,
            scheduler = scheduler
        )
        assertEquals(listOf(22L, 23L, 24L), unlimited.sessionCards.map { it.id })
        assertEquals(0, unlimited.remainingNewCount)

        val withBonus = FlashcardQueueBuilder.build(
            activeCards = all,
            nowEpochMs = now,
            dailyNewLimit = 1,
            todayBonus = 2,
            newReviewedToday = 1,
            scheduler = scheduler
        )
        assertEquals(listOf(22L, 23L), withBonus.sessionCards.map { it.id })
        assertEquals(1, withBonus.remainingNewCount)
    }

    private fun simulateSixGoodIntervals(desiredRetention: Double): List<Int> {
        val exactScheduler = Fsrs7Scheduler(enableFuzz = false)
        var now = LocalDayUtil.studyDayRangeMillis(LocalDayUtil.studyDayEpochDay(1_700_000_000_000L)).first + 3_600_000L
        var card = sampleCard(id = 1L, cardState = FlashcardCardState.NEW)
        val intervals = mutableListOf<Int>()

        repeat(6) {
            val startDay = LocalDayUtil.studyDayEpochDay(now)
            val result = exactScheduler.schedule(
                card = card,
                rating = FlashcardRating.GOOD,
                nowEpochMs = now,
                desiredRetention = desiredRetention
            )
            assertEquals(FlashcardCardState.REVIEW, result.nextState)
            assertFalse(result.isIntradayRequeue)
            val intervalDays = (LocalDayUtil.studyDayEpochDay(result.nextDueEpochMs) - startDay).toInt()
            intervals.add(intervalDays)

            card = card.copy(
                cardState = result.nextState,
                stabilityLong = result.nextStabilityLong,
                stabilityShort = result.nextStabilityShort,
                difficulty = result.nextDifficulty,
                reps = result.nextReps,
                lapses = result.nextLapses,
                isLeech = result.nextIsLeech,
                lastReviewEpochMs = now,
                dueEpochMs = result.nextDueEpochMs
            )
            now += intervalDays.toLong() * oneDayMs
        }
        return intervals
    }

    private fun sampleCard(
        id: Long,
        status: FlashcardStatus = FlashcardStatus.ACTIVE,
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
        createdAtEpochMs: Long = 1_699_000_000_000L,
        priorityBoost: Int = 0
    ): FlashcardDomain = FlashcardDomain(
        id = id,
        headword = "기여하다",
        normalizedKey = "기여하다_$id",
        pronunciation = "기여하다",
        hanja = "寄與",
        levelTag = "4급",
        meaningRu = "вносить вклад",
        meaningEn = "to contribute",
        status = status,
        seenCount = sourceArticleIds.size,
        sourceArticleIds = sourceArticleIds,
        examples = emptyList(),
        note = null,
        isLeech = isLeech,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = createdAtEpochMs,
        priorityBoost = priorityBoost,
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
