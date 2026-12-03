package com.example.ui.reader

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult

@Immutable
internal data class TextSelection(
    val paragraphIndex: Int,
    val start: Int,
    val end: Int,
    val text: String,
    val contextSentence: String
) {
    val range: IntRange get() = start..end
}

@Stable
internal class ReaderSelectionState {
    var activeSelection by mutableStateOf<TextSelection?>(null)
        private set

    var pinnedHighlights by mutableStateOf<Map<Int, List<IntRange>>>(emptyMap())
        private set

    fun selectRange(
        paragraphIndex: Int,
        start: Int,
        end: Int,
        paragraph: String
    ) {
        val normalized = normalizeCharRange(paragraph, start, end)
        if (normalized == null) {
            clearSelection()
            return
        }
        val current = activeSelection
        if (current != null &&
            current.paragraphIndex == paragraphIndex &&
            current.start == normalized.first &&
            current.end == normalized.last
        ) {
            return
        }
        val fragment = paragraph.substring(normalized.first, normalized.last + 1)
        activeSelection = TextSelection(
            paragraphIndex = paragraphIndex,
            start = normalized.first,
            end = normalized.last,
            text = fragment,
            contextSentence = paragraph
        )
    }

    fun clearSelection() {
        if (activeSelection != null) {
            activeSelection = null
        }
    }

    fun isSelectionHighlighted(selection: TextSelection): Boolean {
        val ranges = pinnedHighlights[selection.paragraphIndex] ?: return false
        return isRangeFullyHighlighted(ranges, selection.start, selection.end)
    }

    fun toggleHighlight(selection: TextSelection) {
        val currentRanges = pinnedHighlights[selection.paragraphIndex].orEmpty()
        val target = selection.start..selection.end
        val updated = if (isRangeFullyHighlighted(currentRanges, selection.start, selection.end)) {
            subtractHighlightRange(currentRanges, target)
        } else {
            mergeHighlightRange(currentRanges, target)
        }
        pinnedHighlights = if (updated.isEmpty()) {
            pinnedHighlights - selection.paragraphIndex
        } else {
            pinnedHighlights + (selection.paragraphIndex to updated)
        }
        activeSelection = null
    }
}

internal fun resolveCharIndexAtPosition(
    layout: TextLayoutResult,
    text: String,
    position: Offset,
    allowWhitespace: Boolean = false,
    edgeSlopPx: Float = 12f
): Int? {
    if (text.isEmpty()) return null
    if (position.y < -edgeSlopPx || position.y > layout.size.height + edgeSlopPx) return null

    val clampedY = position.y.coerceIn(0f, (layout.size.height - 1).coerceAtLeast(0).toFloat())
    val line = layout.getLineForVerticalPosition(clampedY)
    val lineTop = layout.getLineTop(line)
    val lineBottom = layout.getLineBottom(line)
    if (position.y < lineTop - edgeSlopPx || position.y > lineBottom + edgeSlopPx) return null

    val lineStart = layout.getLineStart(line)
    val lineEndExclusive = layout.getLineEnd(line, visibleEnd = false).coerceAtMost(text.length)
    if (lineStart >= lineEndExclusive) return null

    val lineLeft = layout.getLineLeft(line)
    val lineRight = layout.getLineRight(line)
    if (position.x < lineLeft - edgeSlopPx || position.x > lineRight + edgeSlopPx) return null

    val approx = layout.getOffsetForPosition(
        Offset(position.x.coerceIn(lineLeft, lineRight), clampedY)
    ).coerceIn(lineStart, lineEndExclusive - 1)

    var matchedIndex: Int? = null
    for (delta in -1..1) {
        val candidate = approx + delta
        if (candidate in lineStart until lineEndExclusive) {
            val box = layout.getBoundingBox(candidate)
            if (box.width > 0f && position.x >= box.left && position.x <= box.right) {
                matchedIndex = candidate
                break
            }
        }
    }
    if (matchedIndex == null) {
        for (candidate in lineStart until lineEndExclusive) {
            val box = layout.getBoundingBox(candidate)
            if (box.width > 0f && position.x >= box.left && position.x <= box.right) {
                matchedIndex = candidate
                break
            }
        }
    }

    val resolved = matchedIndex ?: approx
    if (!allowWhitespace && text[resolved].isWhitespace()) {
        return null
    }
    return resolved
}

internal fun resolveDragFocusIndex(
    layout: TextLayoutResult,
    text: String,
    position: Offset
): Int? {
    if (text.isEmpty()) return null
    val clampedY = position.y.coerceIn(0f, (layout.size.height - 1).coerceAtLeast(0).toFloat())
    val line = layout.getLineForVerticalPosition(clampedY)
    val lineStart = layout.getLineStart(line)
    val lineEndExclusive = layout.getLineEnd(line, visibleEnd = false).coerceAtMost(text.length)
    if (lineStart >= lineEndExclusive) return null

    val lineLeft = layout.getLineLeft(line)
    val lineRight = layout.getLineRight(line)
    val clampedX = position.x.coerceIn(lineLeft, lineRight)
    val approx = layout.getOffsetForPosition(Offset(clampedX, clampedY))
        .coerceIn(lineStart, lineEndExclusive - 1)

    for (delta in -1..1) {
        val candidate = approx + delta
        if (candidate in lineStart until lineEndExclusive) {
            val box = layout.getBoundingBox(candidate)
            if (box.width > 0f && clampedX >= box.left && clampedX <= box.right) {
                return candidate
            }
        }
    }
    for (candidate in lineStart until lineEndExclusive) {
        val box = layout.getBoundingBox(candidate)
        if (box.width > 0f && clampedX >= box.left && clampedX <= box.right) {
            return candidate
        }
    }
    return approx
}

internal fun expandToCodePoint(text: String, index: Int): IntRange? {
    if (text.isEmpty() || index !in text.indices) return null
    var start = index
    var end = index
    if (Character.isLowSurrogate(text[start]) && start > 0) {
        start--
    }
    if (Character.isHighSurrogate(text[end]) && end < text.lastIndex) {
        end++
    }
    return start..end
}

internal fun normalizeCharRange(text: String, rawStart: Int, rawEnd: Int): IntRange? {
    if (text.isEmpty()) return null
    var start = minOf(rawStart, rawEnd).coerceIn(0, text.lastIndex)
    var end = maxOf(rawStart, rawEnd).coerceIn(0, text.lastIndex)

    while (start < end && text[start].isWhitespace()) start++
    while (end > start && text[end].isWhitespace()) end--
    if (text[start].isWhitespace()) return null

    if (Character.isLowSurrogate(text[start]) && start > 0) {
        start--
    }
    if (Character.isHighSurrogate(text[end]) && end < text.lastIndex) {
        end++
    }
    return start..end
}

internal fun isRangeFullyHighlighted(
    ranges: List<IntRange>,
    start: Int,
    end: Int
): Boolean {
    if (ranges.isEmpty() || start > end) return false
    var cursor = start
    for (range in ranges) {
        if (range.last < cursor) continue
        if (range.first > cursor) return false
        cursor = range.last + 1
        if (cursor > end) return true
    }
    return cursor > end
}

internal fun mergeHighlightRange(
    existing: List<IntRange>,
    newRange: IntRange
): List<IntRange> {
    if (newRange.first > newRange.last) return existing
    if (existing.isEmpty()) return listOf(newRange)

    val result = ArrayList<IntRange>(existing.size + 1)
    var mergedStart = newRange.first
    var mergedEnd = newRange.last
    var inserted = false

    for (range in existing) {
        when {
            range.last < newRange.first -> result.add(range)
            range.first > newRange.last -> {
                if (!inserted) {
                    result.add(mergedStart..mergedEnd)
                    inserted = true
                }
                result.add(range)
            }
            else -> {
                mergedStart = minOf(mergedStart, range.first)
                mergedEnd = maxOf(mergedEnd, range.last)
            }
        }
    }
    if (!inserted) {
        result.add(mergedStart..mergedEnd)
    }
    return result
}

internal fun subtractHighlightRange(
    existing: List<IntRange>,
    removeRange: IntRange
): List<IntRange> {
    if (existing.isEmpty() || removeRange.first > removeRange.last) return existing

    val result = ArrayList<IntRange>(existing.size + 1)
    for (range in existing) {
        if (range.last < removeRange.first || range.first > removeRange.last) {
            result.add(range)
        } else {
            if (range.first < removeRange.first) {
                result.add(range.first until removeRange.first)
            }
            if (range.last > removeRange.last) {
                result.add((removeRange.last + 1)..range.last)
            }
        }
    }
    return result
}
