package com.example.domain.flashcards

import com.example.data.local.AppLanguage
import com.example.ui.common.LocalDayUtil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin FSRS-7 scheduler with dual memory stability (S_long / S_short)
 * and the exact 34 default weights w[0..33].
 */
object Fsrs7Math {
    const val S_MIN = 0.001
    const val D_MIN = 1.0
    const val D_MAX = 10.0
    const val LEECH_THRESHOLD = 6
    const val DEFAULT_RETENTION = 0.85
    const val HIGH_RETENTION = 0.90
    const val MAX_INTERVAL_DAYS = 3650
    const val LEARN_AHEAD_MS = 20L * 60L * 1000L
    const val TEN_MINUTES_MS = 10L * 60L * 1000L
    const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    /**
     * Verified 34 default FSRS-7 weights w[0..33] from open-spaced-repetition/awesome-fsrs.
     */
    val DEFAULT_WEIGHTS = doubleArrayOf(
        0.1104, 2.2395, 3.9221, 11.7841, 6.1686, 0.6457, 3.6807, 1.9795, 0.0, 1.3826,
        0.7024, 0.5999, 0.8146, 0.6398, 1.0, 1.3207, 0.6707, 3.8668, 0.4416, 0.0934,
        1.8631, 0.6162, 1.0869, 0.1567, 0.0801, 0.2421, 0.9464, 0.1433, 0.7145, 0.0,
        0.5667, 0.3734, 0.5333, 0.3048
    )

    data class MemoryState(
        val cardState: FlashcardCardState,
        val stabilityLong: Double,
        val stabilityShort: Double,
        val difficulty: Double,
        val reps: Int = 0,
        val lapses: Int = 0,
        val isLeech: Boolean = false
    )

    data class StepOutput(
        val nextState: FlashcardCardState,
        val nextStabilityLong: Double,
        val nextStabilityShort: Double,
        val nextDifficulty: Double,
        val nextReps: Int,
        val nextLapses: Int,
        val nextIntervalDays: Int,
        val nextIsLeech: Boolean,
        val isIntradayRequeue: Boolean
    )

    data class DualRetrievability(
        val rDual: Double,
        val rShort: Double,
        val rLong: Double
    )

    /**
     * Single-component power-law forgetting curve R(t, S) using the FSRS-7 long-term curve shape.
     * Kept for callers expecting a single-stability curve without dual parameters.
     */
    fun forgettingCurve(
        elapsedDays: Double,
        stability: Double,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Double {
        val safeT = max(0.0, elapsedDays)
        val safeS = max(S_MIN, stability)
        if (safeT <= 0.0) return 1.0
        val dLong = w[24].coerceAtLeast(S_MIN)
        val fLong = w[26].pow(-1.0 / dLong) - 1.0
        return (1.0 + fLong * (safeT / safeS)).pow(-dLong).coerceIn(0.0, 1.0)
    }

    /**
     * Official FSRS-7 dual-stability retrievability components (rDual, rShort, rLong).
     */
    fun dualRetrievabilityComponents(
        elapsedDays: Double,
        stabilityLong: Double,
        stabilityShort: Double,
        difficulty: Double = 5.0,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): DualRetrievability {
        val safeT = max(0.0, elapsedDays)
        if (safeT <= 0.0) {
            return DualRetrievability(rDual = 1.0, rShort = 1.0, rLong = 1.0)
        }
        val safeLong = max(S_MIN, stabilityLong)
        val safeShort = max(S_MIN, stabilityShort)
        val safeD = difficulty.coerceIn(D_MIN, D_MAX)

        val dShort = (w[23] * safeShort.pow(w[33] - 0.3)).coerceAtLeast(S_MIN)
        val dLong = w[24].coerceAtLeast(S_MIN)
        val fShort = w[25].pow(-1.0 / dShort) - 1.0
        val fLong = w[26].pow(-1.0 / dLong) - 1.0
        val rShort = (1.0 + fShort * (safeT / safeShort)).pow(-dShort).coerceIn(0.0, 1.0)
        val timeScale = exp((w[32] - 0.3) * (safeD - 5.0))
        val rLong = (1.0 + fLong * (safeT / safeLong) * timeScale).pow(-dLong).coerceIn(0.0, 1.0)
        val wShort = w[27] * safeShort.pow(-w[29])
        val wLong = w[28] * safeLong.pow(w[30]) * exp((w[31] - 0.5) * (safeD - 5.0))
        val denom = wShort + wLong
        val rDual = if (denom <= 0.0 || !denom.isFinite()) {
            0.0
        } else {
            ((wShort * rShort + wLong * rLong) / denom).coerceIn(0.0, 1.0)
        }
        return DualRetrievability(rDual = rDual, rShort = rShort, rLong = rLong)
    }

    /**
     * Official FSRS-7 dual-stability blended retrievability.
     */
    fun dualRetrievability(
        elapsedDays: Double,
        stabilityLong: Double,
        stabilityShort: Double,
        difficulty: Double = 5.0,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Double = dualRetrievabilityComponents(
        elapsedDays = elapsedDays,
        stabilityLong = stabilityLong,
        stabilityShort = stabilityShort,
        difficulty = difficulty,
        w = w
    ).rDual

    /**
     * Unclamped initial difficulty dInitRaw(g) = w[4] - exp(w[5] * (g - 1)) + 1.0.
     * Kept unclamped inside difficulty mean-reversion calculations.
     */
    fun dInitRaw(rating: Int, w: DoubleArray = DEFAULT_WEIGHTS): Double {
        return w[4] - exp(w[5] * (rating - 1)) + 1.0
    }

    /**
     * FSRS-7 difficulty update with the L lapse term and fixed 0.01 / 0.99 mean reversion.
     */
    fun updateDifficulty(
        currentDifficulty: Double,
        rating: Int,
        retrievability: Double = 0.9,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Double {
        val d = currentDifficulty.coerceIn(D_MIN, D_MAX)
        val l = if (rating == 1) retrievability.coerceIn(0.0, 1.0) + 0.1 else 1.0
        val deltaD = -w[6] * (rating - 3) * (D_MAX - d) / 9.0 * l
        val nextD = 0.01 * dInitRaw(4, w) + 0.99 * (d + deltaD)
        return nextD.coerceIn(D_MIN, D_MAX)
    }

    /**
     * Numerically inverts dualRetrievability(t, sLong, sShort, difficulty) = desiredRetention
     * via 50-iteration bisection over [0.0, max(10.0 * sLong, 36500.0)], rounded to >= 1 day.
     */
    fun nextIntervalDays(
        stabilityLong: Double,
        stabilityShort: Double,
        difficulty: Double,
        desiredRetention: Double = DEFAULT_RETENTION,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Int {
        val safeLong = max(S_MIN, stabilityLong)
        val safeShort = max(S_MIN, stabilityShort)
        val safeD = difficulty.coerceIn(D_MIN, D_MAX)
        val safeR = desiredRetention.coerceIn(0.50, 0.99)

        var low = 0.0
        var high = max(10.0 * safeLong, 36500.0)
        repeat(50) {
            val mid = 0.5 * (low + high)
            val r = dualRetrievability(mid, safeLong, safeShort, safeD, w)
            if (r > safeR) {
                low = mid
            } else {
                high = mid
            }
        }
        return (0.5 * (low + high)).roundToInt().coerceIn(1, MAX_INTERVAL_DAYS)
    }

    /**
     * Anki-style deterministic fuzz (±5%, minimum ±1 day) for non-intraday intervals >= 2 days,
     * seeded with cardId and current reps so previews always match scheduled due dates.
     */
    fun applyFuzz(baseDays: Int, cardId: Long, reps: Int): Int {
        val clamped = baseDays.coerceIn(1, MAX_INTERVAL_DAYS)
        if (clamped < 2) return clamped
        val seed = cardId * 31L + reps.toLong() * 997L + 17L
        val hash = seed xor (seed ushr 16)
        val fuzzSpan = max(1, (clamped * 0.05).roundToInt())
        val mod = fuzzSpan * 2 + 1
        val offset = (((hash % mod) + mod) % mod).toInt() - fuzzSpan
        return (clamped + offset).coerceIn(2, MAX_INTERVAL_DAYS)
    }

    /**
     * Backwards-compatible overload using initial sShort = 0.8 * sLong and neutral difficulty.
     */
    fun nextIntervalDays(
        stabilityLong: Double,
        desiredRetention: Double = DEFAULT_RETENTION,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Int {
        val safeLong = max(S_MIN, stabilityLong)
        return nextIntervalDays(
            stabilityLong = safeLong,
            stabilityShort = max(S_MIN, 0.8 * safeLong),
            difficulty = 5.0,
            desiredRetention = desiredRetention,
            w = w
        )
    }

    /**
     * Advances a card's FSRS-7 memory state for a single review rating (1..4).
     */
    fun step(
        state: MemoryState,
        rating: FlashcardRating,
        elapsedDays: Double,
        desiredRetention: Double = DEFAULT_RETENTION,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): StepOutput {
        val g = rating.value
        val safeElapsed = max(0.0, elapsedDays)
        val nextReps = state.reps + 1

        if (state.cardState == FlashcardCardState.NEW) {
            val sLong = max(S_MIN, w[g - 1])
            val sShort = max(S_MIN, 0.8 * sLong)
            val difficulty = dInitRaw(g, w).coerceIn(D_MIN, D_MAX)

            if (rating == FlashcardRating.AGAIN) {
                return StepOutput(
                    nextState = FlashcardCardState.LEARNING,
                    nextStabilityLong = sLong,
                    nextStabilityShort = min(sShort, 0.8 * sLong).coerceAtLeast(S_MIN),
                    nextDifficulty = difficulty,
                    nextReps = nextReps,
                    nextLapses = state.lapses,
                    nextIntervalDays = 0,
                    nextIsLeech = state.isLeech,
                    isIntradayRequeue = true
                )
            }

            return StepOutput(
                nextState = FlashcardCardState.REVIEW,
                nextStabilityLong = sLong,
                nextStabilityShort = sShort,
                nextDifficulty = difficulty,
                nextReps = nextReps,
                nextLapses = state.lapses,
                nextIntervalDays = nextIntervalDays(sLong, sShort, difficulty, desiredRetention, w),
                nextIsLeech = state.isLeech,
                isIntradayRequeue = false
            )
        }

        val currentLong = max(S_MIN, state.stabilityLong)
        val currentShort = max(S_MIN, state.stabilityShort)
        val currentDifficulty = state.difficulty.coerceIn(D_MIN, D_MAX)

        val components = dualRetrievabilityComponents(
            elapsedDays = safeElapsed,
            stabilityLong = currentLong,
            stabilityShort = currentShort,
            difficulty = currentDifficulty,
            w = w
        )
        val r = components.rDual
        val rShort = components.rShort
        val nextDifficulty = updateDifficulty(currentDifficulty, g, r, w)

        if (rating == FlashcardRating.AGAIN) {
            val sLongFail = sFail(7, currentLong, r, w).coerceIn(S_MIN, currentLong)
            val sShortFail = min(
                sFail(15, currentShort, rShort, w),
                min(currentShort, 0.8 * sLongFail)
            ).coerceAtLeast(S_MIN)
            val isReviewLapse = state.cardState == FlashcardCardState.REVIEW
            val nextLapses = if (isReviewLapse) state.lapses + 1 else state.lapses
            val nextIsLeech = if (isReviewLapse) {
                state.isLeech || nextLapses >= LEECH_THRESHOLD
            } else {
                state.isLeech
            }

            return StepOutput(
                nextState = FlashcardCardState.RELEARNING,
                nextStabilityLong = sLongFail,
                nextStabilityShort = sShortFail,
                nextDifficulty = nextDifficulty,
                nextReps = nextReps,
                nextLapses = nextLapses,
                nextIntervalDays = 0,
                nextIsLeech = nextIsLeech,
                isIntradayRequeue = true
            )
        }

        // a = 7 for S_long (using combined dual r), a = 15 for S_short (using rShort).
        val sIncLong = recallStabilityIncrement(
            a = 7,
            stability = currentLong,
            difficulty = currentDifficulty,
            retrievability = r,
            rating = rating,
            w = w
        )
        val sIncShort = recallStabilityIncrement(
            a = 15,
            stability = currentShort,
            difficulty = currentDifficulty,
            retrievability = rShort,
            rating = rating,
            w = w
        )

        val nextLong = max(S_MIN, currentLong * (1.0 + sIncLong))
        val nextShort = max(S_MIN, currentShort * (1.0 + sIncShort))

        return StepOutput(
            nextState = FlashcardCardState.REVIEW,
            nextStabilityLong = nextLong,
            nextStabilityShort = nextShort,
            nextDifficulty = nextDifficulty,
            nextReps = nextReps,
            nextLapses = state.lapses,
            nextIntervalDays = nextIntervalDays(nextLong, nextShort, nextDifficulty, desiredRetention, w),
            nextIsLeech = state.isLeech,
            isIntradayRequeue = false
        )
    }

    private fun sFail(a: Int, s: Double, r: Double, w: DoubleArray): Double {
        return w[a + 3] * ((s + 1.0).pow(w[a + 4]) - 1.0) * exp((1.0 - r) * w[a + 5])
    }

    private fun recallStabilityIncrement(
        a: Int,
        stability: Double,
        difficulty: Double,
        retrievability: Double,
        rating: FlashcardRating,
        w: DoubleArray
    ): Double {
        val h = if (rating == FlashcardRating.HARD) w[a + 6] else 1.0
        val e = if (rating == FlashcardRating.EASY) w[a + 7] else 1.0
        return exp(w[a] - 1.5) *
            (11.0 - difficulty) *
            stability.pow(-w[a + 1]) *
            (exp((1.0 - retrievability) * w[a + 2]) - 1.0) * h * e
    }

    fun formatInterval(days: Int, isIntradayAgain: Boolean, language: AppLanguage): String {
        if (isIntradayAgain) {
            val minutes = TEN_MINUTES_MS / 60_000L
            return when (language) {
                AppLanguage.RUSSIAN -> "$minutes м"
                AppLanguage.ENGLISH -> "$minutes m"
            }
        }
        val safeDays = days.coerceAtLeast(1)
        return when {
            safeDays >= 730 -> {
                val years = (safeDays / 365.0)
                val rounded = ((years * 10.0).roundToInt() / 10.0)
                val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
                if (language == AppLanguage.RUSSIAN) "$text г" else "$text y"
            }
            language == AppLanguage.RUSSIAN -> "$safeDays д"
            else -> "$safeDays d"
        }
    }
}

class Fsrs7Scheduler(
    private val weights: DoubleArray = Fsrs7Math.DEFAULT_WEIGHTS,
    private val enableFuzz: Boolean = true
) : FlashcardScheduler {

    init {
        require(weights.size == 34) {
            "FSRS-7 requires exactly 34 weights, got ${weights.size}"
        }
    }

    override fun previewIntervals(
        card: FlashcardDomain,
        nowEpochMs: Long,
        language: AppLanguage,
        desiredRetention: Double
    ): FlashcardIntervalLabels {
        val elapsedDays = elapsedDaysFor(card, nowEpochMs)
        val memory = card.toMemoryState()

        val hard = Fsrs7Math.step(memory, FlashcardRating.HARD, elapsedDays, desiredRetention, weights)
        val good = Fsrs7Math.step(memory, FlashcardRating.GOOD, elapsedDays, desiredRetention, weights)
        val easy = Fsrs7Math.step(memory, FlashcardRating.EASY, elapsedDays, desiredRetention, weights)

        val hardDays = resolveIntervalDays(hard.nextIntervalDays, card.id, card.reps)
        val goodDays = max(resolveIntervalDays(good.nextIntervalDays, card.id, card.reps), hardDays)
        val easyDays = max(resolveIntervalDays(easy.nextIntervalDays, card.id, card.reps), goodDays)

        return FlashcardIntervalLabels(
            again = Fsrs7Math.formatInterval(0, isIntradayAgain = true, language = language),
            hard = Fsrs7Math.formatInterval(hardDays, isIntradayAgain = false, language = language),
            good = Fsrs7Math.formatInterval(goodDays, isIntradayAgain = false, language = language),
            easy = Fsrs7Math.formatInterval(easyDays, isIntradayAgain = false, language = language)
        )
    }

    override fun schedule(
        card: FlashcardDomain,
        rating: FlashcardRating,
        nowEpochMs: Long,
        desiredRetention: Double
    ): FlashcardScheduleResult {
        val elapsedDays = elapsedDaysFor(card, nowEpochMs)
        val memory = card.toMemoryState()
        val out = Fsrs7Math.step(memory, rating, elapsedDays, desiredRetention, weights)
        val dueEpochMs = if (out.isIntradayRequeue) {
            nowEpochMs + Fsrs7Math.TEN_MINUTES_MS
        } else {
            val intervalDays = resolveMonotonicIntervalDays(
                memory = memory,
                elapsedDays = elapsedDays,
                rating = rating,
                rawDays = out.nextIntervalDays,
                cardId = card.id,
                reps = card.reps,
                desiredRetention = desiredRetention
            )
            LocalDayUtil.studyDayRangeMillis(
                LocalDayUtil.studyDayEpochDay(nowEpochMs) + intervalDays.toLong()
            ).first
        }

        return FlashcardScheduleResult(
            nextState = out.nextState,
            nextStabilityLong = out.nextStabilityLong,
            nextStabilityShort = out.nextStabilityShort,
            nextDifficulty = out.nextDifficulty,
            nextReps = out.nextReps,
            nextLapses = out.nextLapses,
            nextDueEpochMs = dueEpochMs,
            nextIsLeech = out.nextIsLeech,
            isIntradayRequeue = out.isIntradayRequeue
        )
    }

    private fun resolveIntervalDays(rawDays: Int, cardId: Long, reps: Int): Int {
        val clamped = rawDays.coerceIn(1, Fsrs7Math.MAX_INTERVAL_DAYS)
        return if (enableFuzz) Fsrs7Math.applyFuzz(clamped, cardId, reps) else clamped
    }

    private fun resolveMonotonicIntervalDays(
        memory: Fsrs7Math.MemoryState,
        elapsedDays: Double,
        rating: FlashcardRating,
        rawDays: Int,
        cardId: Long,
        reps: Int,
        desiredRetention: Double
    ): Int {
        val direct = resolveIntervalDays(rawDays, cardId, reps)
        if (!enableFuzz) return direct
        return when (rating) {
            FlashcardRating.AGAIN, FlashcardRating.HARD -> direct
            FlashcardRating.GOOD -> {
                val hardRaw = Fsrs7Math.step(memory, FlashcardRating.HARD, elapsedDays, desiredRetention, weights).nextIntervalDays
                val hardDays = resolveIntervalDays(hardRaw, cardId, reps)
                max(direct, hardDays)
            }
            FlashcardRating.EASY -> {
                val hardRaw = Fsrs7Math.step(memory, FlashcardRating.HARD, elapsedDays, desiredRetention, weights).nextIntervalDays
                val goodRaw = Fsrs7Math.step(memory, FlashcardRating.GOOD, elapsedDays, desiredRetention, weights).nextIntervalDays
                val hardDays = resolveIntervalDays(hardRaw, cardId, reps)
                val goodDays = max(resolveIntervalDays(goodRaw, cardId, reps), hardDays)
                max(direct, goodDays)
            }
        }
    }

    override fun retrievability(card: FlashcardDomain, nowEpochMs: Long): Double {
        if (card.cardState == FlashcardCardState.NEW) return 0.0
        val elapsedDays = elapsedDaysFor(card, nowEpochMs)
        return Fsrs7Math.dualRetrievability(
            elapsedDays = elapsedDays,
            stabilityLong = card.stabilityLong,
            stabilityShort = card.stabilityShort,
            difficulty = card.difficulty,
            w = weights
        )
    }

    private fun elapsedDaysFor(card: FlashcardDomain, nowEpochMs: Long): Double {
        val last = card.lastReviewEpochMs ?: return 0.0
        val deltaMs = (nowEpochMs - last).coerceAtLeast(0L)
        return deltaMs.toDouble() / Fsrs7Math.ONE_DAY_MS.toDouble()
    }

    private fun FlashcardDomain.toMemoryState(): Fsrs7Math.MemoryState = Fsrs7Math.MemoryState(
        cardState = cardState,
        stabilityLong = stabilityLong,
        stabilityShort = stabilityShort,
        difficulty = difficulty,
        reps = reps,
        lapses = lapses,
        isLeech = isLeech
    )
}
