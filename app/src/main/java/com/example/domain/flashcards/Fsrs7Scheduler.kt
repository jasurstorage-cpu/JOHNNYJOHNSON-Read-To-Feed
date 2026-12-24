package com.example.domain.flashcards

import com.example.data.local.AppLanguage
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin FSRS-7 scheduler with dual memory stability (S_long / S_short)
 * and the exact 34 default weights w[0..33].
 *
 * Contains zero Android framework dependencies.
 */
object Fsrs7Math {
    const val S_MIN = 0.001
    const val D_MIN = 1.0
    const val D_MAX = 10.0
    const val LEECH_THRESHOLD = 6
    const val DEFAULT_RETENTION = 0.85
    const val HIGH_RETENTION = 0.90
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

    /**
     * Power-law forgetting curve factor calibrated so R(S, S) = 0.90.
     */
    fun forgettingFactor(w: DoubleArray = DEFAULT_WEIGHTS): Double {
        return 0.9.pow(-1.0 / w[20]) - 1.0
    }

    /**
     * Single-component power-law forgetting curve R(t, S).
     */
    fun forgettingCurve(
        elapsedDays: Double,
        stability: Double,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Double {
        val safeT = max(0.0, elapsedDays)
        val safeS = max(S_MIN, stability)
        val decay = w[20]
        val factor = forgettingFactor(w)
        return (1.0 + factor * (safeT / safeS)).pow(-decay).coerceIn(0.0, 1.0)
    }

    /**
     * Dual-stability blended retrievability incorporating FSRS-7 short/long components
     * and w[30..33] mixing/decay modulation. Used for ranking fragile due cards.
     */
    fun dualRetrievability(
        elapsedDays: Double,
        stabilityLong: Double,
        stabilityShort: Double,
        difficulty: Double = 5.0,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Double {
        val safeT = max(0.0, elapsedDays)
        val safeLong = max(S_MIN, stabilityLong)
        val safeShort = max(S_MIN, stabilityShort)
        val safeD = difficulty.coerceIn(D_MIN, D_MAX)

        val dShort = (w[23] * safeShort.pow(w[33] - 0.3)).coerceAtLeast(S_MIN)
        val dLong = w[24].coerceAtLeast(S_MIN)
        val fShort = (exp(w[25]) - 1.0) / dShort
        val fLong = (exp(w[26]) - 1.0) / dLong

        val rShortCurve = (1.0 + max(0.0, fShort) * (safeT / safeShort)).pow(-dShort)
        val rLongCurve = (1.0 + max(0.0, fLong) * (safeT / safeLong)).pow(-dLong) *
            exp((w[32] - 0.3) * (safeD - 5.0)).coerceIn(0.5, 1.5)

        val mixRaw = (w[30] + w[31] * (safeShort / (safeShort + safeLong))).coerceIn(0.0, 1.0)
        val basePower = forgettingCurve(safeT, safeLong, w)
        val dualBlend = ((1.0 - mixRaw) * rLongCurve + mixRaw * rShortCurve).coerceIn(0.0, 1.0)
        return (0.5 * basePower + 0.5 * dualBlend).coerceIn(0.0, 1.0)
    }

    /**
     * Unclamped initial difficulty dInitRaw(g) = w[4] - exp(w[5] * (g - 1)) + 1.0.
     * Kept unclamped inside difficulty mean-reversion calculations.
     */
    fun dInitRaw(rating: Int, w: DoubleArray = DEFAULT_WEIGHTS): Double {
        return w[4] - exp(w[5] * (rating - 1)) + 1.0
    }

    /**
     * Mean-reverting difficulty update using unclamped dInitRaw(4).
     */
    fun updateDifficulty(
        currentDifficulty: Double,
        rating: Int,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Double {
        val d = currentDifficulty.coerceIn(D_MIN, D_MAX)
        val deltaD = -w[6] * (rating - 3)
        val dPrime = d + deltaD * (D_MAX - d) / 9.0
        val nextD = w[8] * dInitRaw(4, w) + (1.0 - w[8]) * dPrime
        return nextD.coerceIn(D_MIN, D_MAX)
    }

    /**
     * Solves forgettingCurve(t, sLong) = desiredRetention for t in whole days (>= 1).
     */
    fun nextIntervalDays(
        stabilityLong: Double,
        desiredRetention: Double = DEFAULT_RETENTION,
        w: DoubleArray = DEFAULT_WEIGHTS
    ): Int {
        val safeS = max(S_MIN, stabilityLong)
        val safeR = desiredRetention.coerceIn(0.50, 0.99)
        val decay = w[20]
        val factor = forgettingFactor(w)
        val exactDays = safeS * (safeR.pow(-1.0 / decay) - 1.0) / factor
        return exactDays.roundToInt().coerceAtLeast(1)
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
            val sShort = max(S_MIN, sLong * w[16])
            val difficulty = dInitRaw(g, w).coerceIn(D_MIN, D_MAX)

            if (rating == FlashcardRating.AGAIN) {
                val nextLapses = state.lapses + 1
                val nextIsLeech = state.isLeech || nextLapses >= LEECH_THRESHOLD
                return StepOutput(
                    nextState = FlashcardCardState.LEARNING,
                    nextStabilityLong = sLong,
                    nextStabilityShort = min(sShort, 0.8 * sLong).coerceAtLeast(S_MIN),
                    nextDifficulty = difficulty,
                    nextReps = nextReps,
                    nextLapses = nextLapses,
                    nextIntervalDays = 0,
                    nextIsLeech = nextIsLeech,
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
                nextIntervalDays = nextIntervalDays(sLong, desiredRetention, w),
                nextIsLeech = state.isLeech,
                isIntradayRequeue = false
            )
        }

        val currentLong = max(S_MIN, state.stabilityLong)
        val currentShort = max(S_MIN, state.stabilityShort)
        val currentDifficulty = state.difficulty.coerceIn(D_MIN, D_MAX)

        val rLong = forgettingCurve(safeElapsed, currentLong, w)
        val rShort = forgettingCurve(safeElapsed, currentShort, w)
        val nextDifficulty = updateDifficulty(currentDifficulty, g, w)

        if (rating == FlashcardRating.AGAIN) {
            val sLongFail = (
                w[11] *
                    currentDifficulty.pow(-w[12]) *
                    ((currentLong + 1.0).pow(w[13]) - 1.0) *
                    exp(w[14] * (1.0 - rLong))
                ).coerceIn(S_MIN, currentLong)

            val sShortRawFail = (
                w[11] *
                    currentDifficulty.pow(-w[12]) *
                    ((currentShort + 1.0).pow(w[13]) - 1.0) *
                    exp(w[14] * (1.0 - rShort))
                ).coerceAtLeast(S_MIN)

            // Critical FSRS-7 invariant: cap S_short' <= 0.8 * S_long' after a lapse.
            val sShortFail = min(sShortRawFail, 0.8 * sLongFail).coerceAtLeast(S_MIN)
            val nextLapses = state.lapses + 1
            val nextIsLeech = state.isLeech || nextLapses >= LEECH_THRESHOLD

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

        // In DEFAULT_WEIGHTS, w[18] = 0.4416 (< 1.0) is the Hard penalty and
        // w[17] = 3.8668 (> 1.0) is the Easy bonus, preserving Hard < Good < Easy.
        val ratingMultiplier = when (rating) {
            FlashcardRating.HARD -> w[18]
            FlashcardRating.GOOD -> 1.0
            FlashcardRating.EASY -> w[17]
            FlashcardRating.AGAIN -> 1.0
        }

        // Critical FSRS-7 term: exp(w[a] - 1.5), NOT exp(w[a]).
        // a = 7 for S_long (using R_long), a = 15 for S_short (using R_short).
        val sIncLong = recallStabilityIncrement(
            scaleWeight = w[7],
            stability = currentLong,
            difficulty = currentDifficulty,
            retrievability = rLong,
            ratingMultiplier = ratingMultiplier,
            w = w
        )
        val sIncShort = recallStabilityIncrement(
            scaleWeight = w[15],
            stability = currentShort,
            difficulty = currentDifficulty,
            retrievability = rShort,
            ratingMultiplier = ratingMultiplier,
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
            nextIntervalDays = nextIntervalDays(nextLong, desiredRetention, w),
            nextIsLeech = state.isLeech,
            isIntradayRequeue = false
        )
    }

    private fun recallStabilityIncrement(
        scaleWeight: Double,
        stability: Double,
        difficulty: Double,
        retrievability: Double,
        ratingMultiplier: Double,
        w: DoubleArray
    ): Double {
        return exp(scaleWeight - 1.5) *
            (11.0 - difficulty).pow(w[22]) *
            stability.pow(-w[24]) *
            (exp(w[20] * (1.0 - retrievability)) - 1.0) *
            ratingMultiplier
    }

    fun formatInterval(days: Int, isIntradayAgain: Boolean, language: AppLanguage): String {
        if (isIntradayAgain) {
            return when (language) {
                AppLanguage.RUSSIAN -> "10 м"
                AppLanguage.ENGLISH -> "10 m"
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
    private val weights: DoubleArray = Fsrs7Math.DEFAULT_WEIGHTS
) : FlashcardScheduler {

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

        return FlashcardIntervalLabels(
            again = Fsrs7Math.formatInterval(0, isIntradayAgain = true, language = language),
            hard = Fsrs7Math.formatInterval(hard.nextIntervalDays, isIntradayAgain = false, language = language),
            good = Fsrs7Math.formatInterval(good.nextIntervalDays, isIntradayAgain = false, language = language),
            easy = Fsrs7Math.formatInterval(easy.nextIntervalDays, isIntradayAgain = false, language = language)
        )
    }

    override fun schedule(
        card: FlashcardDomain,
        rating: FlashcardRating,
        nowEpochMs: Long,
        desiredRetention: Double
    ): FlashcardScheduleResult {
        val elapsedDays = elapsedDaysFor(card, nowEpochMs)
        val out = Fsrs7Math.step(card.toMemoryState(), rating, elapsedDays, desiredRetention, weights)
        val dueEpochMs = if (out.isIntradayRequeue) {
            nowEpochMs + Fsrs7Math.TEN_MINUTES_MS
        } else {
            nowEpochMs + out.nextIntervalDays.toLong() * Fsrs7Math.ONE_DAY_MS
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
