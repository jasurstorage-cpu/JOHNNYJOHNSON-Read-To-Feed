package com.example.domain.flashcards

/**
 * Normalizes Korean/mixed headwords for duplicate prevention in the `flashcards` table.
 * Strips surrounding/internal whitespace and punctuation while preserving letters, digits, and Hangul.
 */
object FlashcardNormalizer {
    fun normalize(raw: String): String {
        val trimmed = raw.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        return buildString(trimmed.length) {
            for (ch in trimmed) {
                if (ch.isLetterOrDigit() || isHangulSyllableOrJamo(ch)) {
                    append(ch)
                }
            }
        }
    }

    fun normalizeExampleSentence(raw: String): String {
        return raw.trim()
            .replace(Regex("\\s+"), " ")
            .lowercase()
    }

    private fun isHangulSyllableOrJamo(ch: Char): Boolean {
        val code = ch.code
        return code in 0xAC00..0xD7A3 || // Hangul Syllables
            code in 0x1100..0x11FF ||    // Hangul Jamo
            code in 0x3130..0x318F       // Hangul Compatibility Jamo
    }
}
