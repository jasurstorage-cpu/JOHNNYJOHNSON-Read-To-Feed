package com.example.domain.flashcards

/**
 * Result of building a daily flashcard study queue for a given 04:00 AM study day.
 */
data class FlashcardDailyQueue(
    val sessionCards: List<FlashcardDomain>,
    val remainingNewCount: Int
)

/**
 * Pure Kotlin daily queue builder:
 * 1. RELEARNING / LEARNING cards due now (dueEpochMs <= nowEpochMs), sorted by dueEpochMs ASC then priorityBoost DESC.
 * 2. REVIEW cards due now (dueEpochMs <= nowEpochMs), sorted by priorityBoost DESC, lowest retrievability R first, then dueEpochMs ASC.
 * 3. ACTIVE NEW cards up to remaining daily limit (dailyNewLimit + todayBonus - newReviewedToday),
 *    sorted by priorityBoost DESC, sourceArticleIds.size DESC, createdAtEpochMs DESC.
 * 4. LEARNING / RELEARNING cards in the learn-ahead window
 *    (dueEpochMs > nowEpochMs && dueEpochMs <= nowEpochMs + learnAheadMs), sorted by dueEpochMs ASC then priorityBoost DESC.
 */
object FlashcardQueueBuilder {

    const val LEARN_AHEAD_MS = Fsrs7Math.LEARN_AHEAD_MS

    fun build(
        activeCards: List<FlashcardDomain>,
        nowEpochMs: Long,
        dailyNewLimit: Int,
        todayBonus: Int,
        newReviewedToday: Int,
        scheduler: FlashcardScheduler,
        learnAheadMs: Long = Fsrs7Math.LEARN_AHEAD_MS
    ): FlashcardDailyQueue {
        val eligibleCards = activeCards.filter { it.status == FlashcardStatus.ACTIVE }

        val learningDue = eligibleCards
            .filter {
                (it.cardState == FlashcardCardState.RELEARNING || it.cardState == FlashcardCardState.LEARNING) &&
                    it.dueEpochMs <= nowEpochMs
            }
            .sortedWith(
                compareBy<FlashcardDomain> { it.dueEpochMs }
                    .thenByDescending { it.priorityBoost }
            )

        val reviewDue = eligibleCards
            .filter {
                it.cardState == FlashcardCardState.REVIEW && it.dueEpochMs <= nowEpochMs
            }
            .sortedWith(
                compareByDescending<FlashcardDomain> { it.priorityBoost }
                    .thenBy { scheduler.retrievability(it, nowEpochMs) }
                    .thenBy { it.dueEpochMs }
            )

        val allNewSorted = eligibleCards
            .filter { it.cardState == FlashcardCardState.NEW }
            .sortedWith(
                compareByDescending<FlashcardDomain> { it.priorityBoost }
                    .thenByDescending { it.sourceArticleIds.size }
                    .thenByDescending { it.createdAtEpochMs }
            )

        val effectiveNewAllowance = if (dailyNewLimit < 0) {
            allNewSorted.size
        } else {
            (dailyNewLimit + todayBonus.coerceAtLeast(0) - newReviewedToday.coerceAtLeast(0))
                .coerceAtLeast(0)
        }

        val selectedNew = allNewSorted.take(effectiveNewAllowance)
        val remainingNewCount = (allNewSorted.size - selectedNew.size).coerceAtLeast(0)

        val learnAheadLimitMs = nowEpochMs + learnAheadMs.coerceAtLeast(0L)
        val learningAhead = eligibleCards
            .filter {
                (it.cardState == FlashcardCardState.RELEARNING || it.cardState == FlashcardCardState.LEARNING) &&
                    it.dueEpochMs > nowEpochMs &&
                    it.dueEpochMs <= learnAheadLimitMs
            }
            .sortedWith(
                compareBy<FlashcardDomain> { it.dueEpochMs }
                    .thenByDescending { it.priorityBoost }
            )

        return FlashcardDailyQueue(
            sessionCards = learningDue + reviewDue + selectedNew + learningAhead,
            remainingNewCount = remainingNewCount
        )
    }
}
