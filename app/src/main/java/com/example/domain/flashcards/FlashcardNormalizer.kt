package com.example.domain.flashcards

import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes Korean/mixed headwords for duplicate prevention in the `flashcards` table.
 * Applies NFC Unicode normalization, strips trailing parenthetical Hanja/notes, preserves
 * a leading grammar-ending marker (`~` or `-`), and strips remaining punctuation/whitespace.
 */
object FlashcardNormalizer {
    private val TRAILING_PARENTHETICAL_REGEX = Regex("(?:\\s*[\\(（][^\\)）]*[\\)）])+\\s*$")

    fun normalize(raw: String): String {
        val nfc = Normalizer.normalize(raw, Normalizer.Form.NFC).trim()
        if (nfc.isEmpty()) return ""

        val withoutTrailingParens = nfc.replace(TRAILING_PARENTHETICAL_REGEX, "").trim()
        val base = if (withoutTrailingParens.isNotEmpty()) withoutTrailingParens else nfc
        val lowered = base.lowercase(Locale.ROOT)

        val grammarPrefix = when (lowered.firstOrNull()) {
            '~', '-' -> lowered.first()
            else -> null
        }

        val body = buildString(lowered.length) {
            for (ch in lowered) {
                if (ch.isLetterOrDigit() || isHangulSyllableOrJamo(ch)) {
                    append(ch)
                }
            }
        }
        if (body.isEmpty()) return ""
        return if (grammarPrefix != null) "$grammarPrefix$body" else body
    }

    fun normalizeExampleSentence(raw: String): String {
        return Normalizer.normalize(raw, Normalizer.Form.NFC)
            .trim()
            .replace(Regex("\\s+"), " ")
            .lowercase(Locale.ROOT)
    }

    private fun isHangulSyllableOrJamo(ch: Char): Boolean {
        val code = ch.code
        return code in 0xAC00..0xD7A3 || // Hangul Syllables
            code in 0x1100..0x11FF ||    // Hangul Jamo
            code in 0x3130..0x318F       // Hangul Compatibility Jamo
    }
}
