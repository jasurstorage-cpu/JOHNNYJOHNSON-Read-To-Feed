package com.example.domain.flashcards

import androidx.compose.runtime.Immutable
import com.example.data.local.AppLanguage
import kotlinx.serialization.Serializable

enum class FlashcardStatus {
    INBOX,
    ACTIVE,
    ARCHIVED;

    companion object {
        fun fromRaw(raw: String): FlashcardStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INBOX
    }
}

enum class FlashcardCardState {
    NEW,
    LEARNING,
    REVIEW,
    RELEARNING;

    companion object {
        fun fromRaw(raw: String): FlashcardCardState =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEW
    }
}

enum class FlashcardRating(val value: Int) {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4);

    companion object {
        fun fromValue(value: Int): FlashcardRating =
            entries.firstOrNull { it.value == value } ?: GOOD
    }
}

enum class FlashcardTriageAction {
    KNOW,
    LATER,
    LEARN
}

@Immutable
@Serializable
data class FlashcardExample(
    val ko: String,
    val ru: String = "",
    val en: String = "",
    val articleId: String = "",
    val articleTitle: String = ""
) {
    fun localizedTranslation(language: AppLanguage): String = when (language) {
        AppLanguage.RUSSIAN -> ru.ifBlank { en }
        AppLanguage.ENGLISH -> en.ifBlank { ru }
    }
}

@Immutable
data class FlashcardDomain(
    val id: Long,
    val headword: String,
    val normalizedKey: String,
    val pronunciation: String?,
    val hanja: String?,
    val levelTag: String?,
    val meaningRu: String,
    val meaningEn: String,
    val status: FlashcardStatus,
    val seenCount: Int,
    val sourceArticleIds: List<String>,
    val examples: List<FlashcardExample>,
    val note: String?,
    val isLeech: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val priorityBoost: Int,
    val cardState: FlashcardCardState,
    val stabilityLong: Double,
    val stabilityShort: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val lastReviewEpochMs: Long?,
    val dueEpochMs: Long
) {
    val distinctArticleCount: Int
        get() = sourceArticleIds.size.coerceAtLeast(seenCount.coerceAtLeast(1))

    val hasMultipleArticles: Boolean
        get() = sourceArticleIds.size >= 2

    fun localizedMeaning(language: AppLanguage): String = when (language) {
        AppLanguage.RUSSIAN -> meaningRu.ifBlank { meaningEn }
        AppLanguage.ENGLISH -> meaningEn.ifBlank { meaningRu }
    }

    val primaryExample: FlashcardExample?
        get() = examples.lastOrNull() ?: examples.firstOrNull()
}

@Immutable
data class FlashcardIntervalLabels(
    val again: String,
    val hard: String,
    val good: String,
    val easy: String
)

data class FlashcardSaveResult(
    val cardId: Long,
    val merged: Boolean,
    val addedNewExample: Boolean,
    val distinctArticleCount: Int
)

data class FlashcardRecordedReview(
    val logId: Long,
    val updatedCard: FlashcardDomain,
    val isIntradayRequeue: Boolean
)

data class FlashcardUndoResult(
    val restoredCard: FlashcardDomain,
    val undoneLogId: Long
)

data class FlashcardScheduleResult(
    val nextState: FlashcardCardState,
    val nextStabilityLong: Double,
    val nextStabilityShort: Double,
    val nextDifficulty: Double,
    val nextReps: Int,
    val nextLapses: Int,
    val nextDueEpochMs: Long,
    val nextIsLeech: Boolean,
    val isIntradayRequeue: Boolean
)
