package com.example.domain.flashcards

import com.example.data.local.AppLanguage

/**
 * Clean scheduling contract so Part 3 (FSRS-7) plugs in without rewriting UI or Room layers.
 */
interface FlashcardScheduler {
    fun previewIntervals(
        card: FlashcardDomain,
        nowEpochMs: Long,
        language: AppLanguage,
        desiredRetention: Double = Fsrs7Math.DEFAULT_RETENTION
    ): FlashcardIntervalLabels

    fun schedule(
        card: FlashcardDomain,
        rating: FlashcardRating,
        nowEpochMs: Long,
        desiredRetention: Double = Fsrs7Math.DEFAULT_RETENTION
    ): FlashcardScheduleResult

    fun retrievability(
        card: FlashcardDomain,
        nowEpochMs: Long
    ): Double = if (card.cardState == FlashcardCardState.NEW) 0.0 else 0.9
}

/**
 * Minimal Part 2 stub scheduler kept for backwards compatibility in tests.
 */
class StubFlashcardScheduler : FlashcardScheduler {

    override fun previewIntervals(
        card: FlashcardDomain,
        nowEpochMs: Long,
        language: AppLanguage,
        desiredRetention: Double
    ): FlashcardIntervalLabels = when (language) {
        AppLanguage.RUSSIAN -> FlashcardIntervalLabels(
            again = "10 м",
            hard = "1 д",
            good = "4 д",
            easy = "9 д"
        )
        AppLanguage.ENGLISH -> FlashcardIntervalLabels(
            again = "10 m",
            hard = "1 d",
            good = "4 d",
            easy = "9 d"
        )
    }

    override fun schedule(
        card: FlashcardDomain,
        rating: FlashcardRating,
        nowEpochMs: Long,
        desiredRetention: Double
    ): FlashcardScheduleResult {
        val nextReps = card.reps + 1
        return when (rating) {
            FlashcardRating.AGAIN -> {
                val isReviewLapse = card.cardState == FlashcardCardState.REVIEW
                val nextLapses = if (isReviewLapse) card.lapses + 1 else card.lapses
                val nextIsLeech = if (isReviewLapse) {
                    card.isLeech || nextLapses >= Fsrs7Math.LEECH_THRESHOLD
                } else {
                    card.isLeech
                }
                FlashcardScheduleResult(
                    nextState = if (card.cardState == FlashcardCardState.NEW) {
                        FlashcardCardState.LEARNING
                    } else {
                        FlashcardCardState.RELEARNING
                    },
                    nextStabilityLong = card.stabilityLong,
                    nextStabilityShort = card.stabilityShort,
                    nextDifficulty = card.difficulty,
                    nextReps = nextReps,
                    nextLapses = nextLapses,
                    nextDueEpochMs = nowEpochMs + TEN_MINUTES_MS,
                    nextIsLeech = nextIsLeech,
                    isIntradayRequeue = true
                )
            }
            FlashcardRating.HARD -> FlashcardScheduleResult(
                nextState = FlashcardCardState.REVIEW,
                nextStabilityLong = card.stabilityLong,
                nextStabilityShort = card.stabilityShort,
                nextDifficulty = card.difficulty,
                nextReps = nextReps,
                nextLapses = card.lapses,
                nextDueEpochMs = nowEpochMs + ONE_DAY_MS,
                nextIsLeech = card.isLeech,
                isIntradayRequeue = false
            )
            FlashcardRating.GOOD -> FlashcardScheduleResult(
                nextState = FlashcardCardState.REVIEW,
                nextStabilityLong = card.stabilityLong,
                nextStabilityShort = card.stabilityShort,
                nextDifficulty = card.difficulty,
                nextReps = nextReps,
                nextLapses = card.lapses,
                nextDueEpochMs = nowEpochMs + FOUR_DAYS_MS,
                nextIsLeech = card.isLeech,
                isIntradayRequeue = false
            )
            FlashcardRating.EASY -> FlashcardScheduleResult(
                nextState = FlashcardCardState.REVIEW,
                nextStabilityLong = card.stabilityLong,
                nextStabilityShort = card.stabilityShort,
                nextDifficulty = card.difficulty,
                nextReps = nextReps,
                nextLapses = card.lapses,
                nextDueEpochMs = nowEpochMs + NINE_DAYS_MS,
                nextIsLeech = card.isLeech,
                isIntradayRequeue = false
            )
        }
    }

    private companion object {
        const val TEN_MINUTES_MS = 10L * 60L * 1000L
        const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
        const val FOUR_DAYS_MS = 4L * ONE_DAY_MS
        const val NINE_DAYS_MS = 9L * ONE_DAY_MS
    }
}
