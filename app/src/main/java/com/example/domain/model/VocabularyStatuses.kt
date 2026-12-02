package com.example.domain.model

/**
 * Status indicating whether the vocabulary item has an verified translation.
 * Completely independent from LearningStatus and ExportStatus.
 */
enum class TranslationStatus {
    NotTranslated,
    Translated;

    companion object {
        fun fromString(value: String?): TranslationStatus {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
                ?: NotTranslated
        }
    }
}

/**
 * Status indicating student mastery for spaced repetition or learning queues.
 * Completely independent from TranslationStatus and ExportStatus.
 */
enum class LearningStatus {
    NotStarted,
    Learning,
    Learned;

    companion object {
        fun fromString(value: String?): LearningStatus {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
                ?: NotStarted
        }
    }
}

/**
 * Status indicating whether the vocabulary item has been exported to external SRS (e.g. Anki, Quizlet, CSV).
 * Completely independent from TranslationStatus and LearningStatus.
 */
enum class ExportStatus {
    NeedsExport,
    Exported;

    companion object {
        fun fromString(value: String?): ExportStatus {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
                ?: NeedsExport
        }
    }
}
