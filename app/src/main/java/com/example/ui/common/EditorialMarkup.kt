package com.example.ui.common

import android.util.LruCache
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

private val EDITORIAL_TAG_REGEX = Regex(
    pattern = """<\s*(/?)\s*(u|b|strong|i|em|br)\s*/?\s*>""",
    option = RegexOption.IGNORE_CASE
)

private val UNDERLINE_SPAN = SpanStyle(textDecoration = TextDecoration.Underline)
private val BOLD_SPAN = SpanStyle(fontWeight = FontWeight.Bold)
private val ITALIC_SPAN = SpanStyle(fontStyle = FontStyle.Italic)

private val EDITORIAL_MARKUP_CACHE = LruCache<String, AnnotatedString>(128)

/**
 * Parses lightweight inline HTML emitted by Gemini in TOPIK passages, questions, and evidence:
 * - `<u>...</u>` -> [TextDecoration.Underline]
 * - `<b>...</b>`, `<strong>...</strong>` -> [FontWeight.Bold]
 * - `<i>...</i>`, `<em>...</em>` -> [FontStyle.Italic]
 * - `<br>`, `<br/>`, `<br />` -> `\n`
 *
 * Unclosed or stray opening/closing tags are stripped cleanly so raw markup is never shown.
 */
fun parseEditorialMarkup(text: String): AnnotatedString {
    if ('<' !in text) return AnnotatedString(text)

    EDITORIAL_MARKUP_CACHE.get(text)?.let { return it }

    val iterator = EDITORIAL_TAG_REGEX.findAll(text).iterator()
    if (!iterator.hasNext()) {
        val plain = AnnotatedString(text)
        EDITORIAL_MARKUP_CACHE.put(text, plain)
        return plain
    }

    val parsed = buildAnnotatedString {
        var underlineStarts: ArrayDeque<Int>? = null
        var boldStarts: ArrayDeque<Int>? = null
        var italicStarts: ArrayDeque<Int>? = null

        var cursor = 0
        while (iterator.hasNext()) {
            val match = iterator.next()
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val isClosing = match.groupValues[1] == "/"
            val tagName = match.groupValues[2].lowercase()
            val outPos = length

            when (tagName) {
                "br" -> if (!isClosing) append('\n')
                "u" -> {
                    if (!isClosing) {
                        val stack = underlineStarts ?: ArrayDeque<Int>().also { underlineStarts = it }
                        stack.addLast(outPos)
                    } else {
                        val stack = underlineStarts
                        if (stack != null && stack.isNotEmpty()) {
                            val start = stack.removeLast()
                            if (outPos > start) addStyle(UNDERLINE_SPAN, start, outPos)
                        }
                    }
                }
                "b", "strong" -> {
                    if (!isClosing) {
                        val stack = boldStarts ?: ArrayDeque<Int>().also { boldStarts = it }
                        stack.addLast(outPos)
                    } else {
                        val stack = boldStarts
                        if (stack != null && stack.isNotEmpty()) {
                            val start = stack.removeLast()
                            if (outPos > start) addStyle(BOLD_SPAN, start, outPos)
                        }
                    }
                }
                "i", "em" -> {
                    if (!isClosing) {
                        val stack = italicStarts ?: ArrayDeque<Int>().also { italicStarts = it }
                        stack.addLast(outPos)
                    } else {
                        val stack = italicStarts
                        if (stack != null && stack.isNotEmpty()) {
                            val start = stack.removeLast()
                            if (outPos > start) addStyle(ITALIC_SPAN, start, outPos)
                        }
                    }
                }
            }
            cursor = match.range.last + 1
        }

        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }

    EDITORIAL_MARKUP_CACHE.put(text, parsed)
    return parsed
}
