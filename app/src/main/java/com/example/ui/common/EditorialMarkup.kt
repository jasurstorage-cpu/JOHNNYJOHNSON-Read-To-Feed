package com.example.ui.common

import android.util.LruCache
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

private val EDITORIAL_TAG_REGEX = Regex(
    pattern = """<\s*(?:(u|b|strong|i|em)\s*>|/\s*(u|b|strong|i|em)\s*>|(br)\s*/?\s*>)""",
    option = RegexOption.IGNORE_CASE
)

private val EDITORIAL_ENTITY_REGEX = Regex(
    pattern = """&(amp|lt|gt|quot|apos|#39|#x27|nbsp|mdash|#8212|ldquo|rdquo|hellip);""",
    option = RegexOption.IGNORE_CASE
)

private val UNDERLINE_SPAN = SpanStyle(textDecoration = TextDecoration.Underline)
private val BOLD_SPAN = SpanStyle(fontWeight = FontWeight.Bold)
private val ITALIC_SPAN = SpanStyle(fontStyle = FontStyle.Italic)

private val EDITORIAL_MARKUP_CACHE = LruCache<String, AnnotatedString>(128)

private fun decodeEditorialEntities(segment: String): String {
    if ('&' !in segment) return segment
    return EDITORIAL_ENTITY_REGEX.replace(segment) { match ->
        when (match.groupValues[1].lowercase()) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos", "#39", "#x27" -> "'"
            "nbsp" -> " "
            "mdash", "#8212" -> "—"
            "ldquo" -> "“"
            "rdquo" -> "”"
            "hellip" -> "…"
            else -> match.value
        }
    }
}

/**
 * Parses lightweight inline HTML emitted by Gemini in TOPIK passages, questions, and evidence:
 * - `<u>...</u>` -> [TextDecoration.Underline]
 * - `<b>...</b>`, `<strong>...</strong>` -> [FontWeight.Bold]
 * - `<i>...</i>`, `<em>...</em>` -> [FontStyle.Italic]
 * - `<br>`, `<br/>`, `<br />` -> `\n`
 * - Decodes standard HTML entities (`&amp;`, `&lt;`, `&gt;`, `&quot;`, `&#39;`, `&nbsp;`)
 *
 * Unclosed or stray opening/closing tags are stripped cleanly, while malformed closing tags like `</u/>` are rejected.
 */
fun parseEditorialMarkup(text: String): AnnotatedString {
    if ('<' !in text && '&' !in text) return AnnotatedString(text)

    EDITORIAL_MARKUP_CACHE.get(text)?.let { return it }

    val iterator = if ('<' in text) EDITORIAL_TAG_REGEX.findAll(text).iterator() else null
    if (iterator == null || !iterator.hasNext()) {
        val plain = AnnotatedString(decodeEditorialEntities(text))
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
                append(decodeEditorialEntities(text.substring(cursor, match.range.first)))
            }
            val openTag = match.groupValues[1]
            val closeTag = match.groupValues[2]
            val brTag = match.groupValues[3]
            val isClosing = closeTag.isNotEmpty()
            val tagName = (openTag.ifEmpty { closeTag.ifEmpty { brTag } }).lowercase()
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
            append(decodeEditorialEntities(text.substring(cursor)))
        }
    }

    EDITORIAL_MARKUP_CACHE.put(text, parsed)
    return parsed
}

/**
 * Pre-parsed markup for a single reading so Reader/HistoryDetail screens can render frame 1
 * with zero regex or `buildAnnotatedString` work on the main thread during navigation slides.
 */
@androidx.compose.runtime.Immutable
data class PreparsedReadingMarkup(
    val passageKey: String,
    val paragraphs: List<AnnotatedString>,
    val questionTexts: Map<String, AnnotatedString> = emptyMap(),
    val optionTexts: Map<String, List<AnnotatedString>> = emptyMap(),
    val questionSignature: Int = 0
)

fun preparseReadingParagraphs(passage: String): List<AnnotatedString> =
    passage.split("\n")
        .filter { it.isNotBlank() }
        .map { parseEditorialMarkup(it) }

object ReadingMarkupCache {
    private const val MAX_ENTRIES = 8
    private val cache = object : LinkedHashMap<String, PreparsedReadingMarkup>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PreparsedReadingMarkup>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    fun get(readingId: String, passage: String): PreparsedReadingMarkup? = synchronized(cache) {
        cache[readingId]?.takeIf { it.passageKey == passage }
    }

    fun getOrParse(
        readingId: String,
        passage: String,
        questions: List<com.example.domain.model.Question> = emptyList()
    ): PreparsedReadingMarkup {
        val qSig = questions.fold(1) { acc, q ->
            31 * acc + (q.id.hashCode() * 31 + q.text.hashCode() * 17 + q.options.hashCode())
        }
        val existing = synchronized(cache) { cache[readingId] }
        if (existing != null && existing.passageKey == passage &&
            (questions.isEmpty() || existing.questionSignature == qSig)
        ) {
            return existing
        }
        val paragraphs = preparseReadingParagraphs(passage)
        val qTexts = if (questions.isNotEmpty()) {
            questions.associate { q -> q.id to parseEditorialMarkup(q.text) }
        } else {
            emptyMap()
        }
        val oTexts = if (questions.isNotEmpty()) {
            questions.associate { q -> q.id to q.options.map { parseEditorialMarkup(it) } }
        } else {
            emptyMap()
        }
        val computed = PreparsedReadingMarkup(
            passageKey = passage,
            paragraphs = paragraphs,
            questionTexts = qTexts,
            optionTexts = oTexts,
            questionSignature = if (questions.isNotEmpty()) qSig else 0
        )
        synchronized(cache) {
            cache[readingId] = computed
        }
        return computed
    }

    fun remove(readingId: String) {
        synchronized(cache) {
            cache.remove(readingId)
        }
    }

    fun clear() {
        synchronized(cache) {
            cache.clear()
        }
    }
}
