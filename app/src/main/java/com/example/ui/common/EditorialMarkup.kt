package com.example.ui.common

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

    val matches = EDITORIAL_TAG_REGEX.findAll(text).toList()
    if (matches.isEmpty()) return AnnotatedString(text)

    return buildAnnotatedString {
        val underlineStarts = ArrayDeque<Int>()
        val boldStarts = ArrayDeque<Int>()
        val italicStarts = ArrayDeque<Int>()

        var cursor = 0
        for (match in matches) {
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
                        underlineStarts.addLast(outPos)
                    } else if (underlineStarts.isNotEmpty()) {
                        val start = underlineStarts.removeLast()
                        if (outPos > start) addStyle(UNDERLINE_SPAN, start, outPos)
                    }
                }
                "b", "strong" -> {
                    if (!isClosing) {
                        boldStarts.addLast(outPos)
                    } else if (boldStarts.isNotEmpty()) {
                        val start = boldStarts.removeLast()
                        if (outPos > start) addStyle(BOLD_SPAN, start, outPos)
                    }
                }
                "i", "em" -> {
                    if (!isClosing) {
                        italicStarts.addLast(outPos)
                    } else if (italicStarts.isNotEmpty()) {
                        val start = italicStarts.removeLast()
                        if (outPos > start) addStyle(ITALIC_SPAN, start, outPos)
                    }
                }
            }
            cursor = match.range.last + 1
        }

        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}
