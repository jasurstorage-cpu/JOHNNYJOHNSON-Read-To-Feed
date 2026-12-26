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
 * 1. RELEARNING / LEARNING cards due now (dueEpochMs <= nowEpochMs).
 * 2. REVIEW cards due now (dueEpochMs <= nowEpochMs), sorted by lowest retrievability R first.
 * 3. ACTIVE NEW cards up to remaining daily limit (dailyNewLimit + todayBonus - newReviewedToday),
 *    sorted by sourceArticleIds.size DESC, priorityBoost DESC, createdAtEpochMs DESC.
 * 4. LEARNING / RELEARNING cards in the 20-minute learn-ahead window
 *    (dueEpochMs > nowEpochMs && dueEpochMs <= nowEpochMs + LEARN_AHEAD_MS), sorted by dueEpochMs ASC.
 */
object FlashcardQueueBuilder {

    const val LEARN_AHEAD_MS = 20L * 60L * 1000L

    fun build(
        activeCards: List<FlashcardDomain>,
        nowEpochMs: Long,
        dailyNewLimit: Int,
        todayBonus: Int,
        newReviewedToday: Int,
        scheduler: FlashcardScheduler
    ): FlashcardDailyQueue {
        val eligibleCards = activeCards.filter { it.status == FlashcardStatus.ACTIVE }

        val learningDue = eligibleCards
            .filter {
                (it.cardState == FlashcardCardState.RELEARNING || it.cardState == FlashcardCardState.LEARNING) &&
                    it.dueEpochMs <= nowEpochMs
            }
            .sortedWith(
                compareBy<FlashcardDomain> {
                    if (it.cardState == FlashcardCardState.RELEARNING) 0 else 1
                }
                    .thenBy { it.dueEpochMs }
                    .thenByDescending { it.priorityBoost }
            )

        val reviewDue = eligibleCards
            .filter {
                it.cardState == FlashcardCardState.REVIEW && it.dueEpochMs <= nowEpochMs
            }
            .sortedWith(
                compareBy<FlashcardDomain> { scheduler.retrievability(it, nowEpochMs) }
                    .thenBy { it.dueEpochMs }
                    .thenByDescending { it.priorityBoost }
            )

        val allNewSorted = eligibleCards
            .filter { it.cardState == FlashcardCardState.NEW }
            .sortedWith(
                compareByDescending<FlashcardDomain> { it.sourceArticleIds.size }
                    .thenByDescending { it.priorityBoost }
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

        val learnAheadLimitMs = nowEpochMs + LEARN_AHEAD_MS
        val learnAhead = eligibleCards
            .filter {
                (it.cardState == FlashcardCardState.RELEARNING || it.cardState == FlashcardCardState.LEARNING) &&
                    it.dueEpochMs > nowEpochMs &&
                    it.dueEpochMs <= learnAheadLimitMs
            }
            .sortedBy { it.dueEpochMs }

        return FlashcardDailyQueue(
            sessionCards = learningDue + reviewDue + selectedNew + learnAhead,
            remainingNewCount = remainingNewCount
        )
    }
}
