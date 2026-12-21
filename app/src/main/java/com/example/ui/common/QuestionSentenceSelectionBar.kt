package com.example.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.reader.expandToCodePoint
import com.example.ui.reader.normalizeCharRange
import com.example.ui.reader.resolveCharIndexAtPosition
import com.example.ui.reader.resolveDragFocusIndex
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import kotlin.math.roundToInt

private val EXAM_MARKER_MASK_REGEX = Regex("""\[\s*[㉠-㉣㉮-㉯가나다라]\s*]|\(\s*[가나다라]\s*\)|[㉠㉡㉢㉣㉮㉯①②③④⑤]""")
private val HANGUL_SPAN_REGEX = Regex("""[가-힣]+""")

/**
 * Applies a subtle highlight + underline to already-saved vocabulary words or phrases
 * inside a question stem or answer option without changing text layout metrics.
 */
fun annotateSavedWords(
    parsed: AnnotatedString,
    savedWords: Set<String>,
    highlightBg: Color,
    highlightFg: Color = Color.Unspecified
): AnnotatedString {
    if (savedWords.isEmpty() || parsed.text.isEmpty()) return parsed
    val sortedWords = savedWords
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .sortedByDescending { it.length }
        .toList()
    if (sortedWords.isEmpty()) return parsed

    val plain = parsed.text
    val style = SpanStyle(
        background = highlightBg,
        color = highlightFg,
        textDecoration = TextDecoration.Underline
    )
    var hasAnyMatch = false
    val result = buildAnnotatedString {
        append(parsed)
        sortedWords.forEach { phrase ->
            var startIndex = plain.indexOf(phrase)
            while (startIndex >= 0) {
                addStyle(style, startIndex, startIndex + phrase.length)
                hasAnyMatch = true
                startIndex = plain.indexOf(phrase, startIndex + phrase.length)
            }
        }
    }
    return if (hasAnyMatch) result else parsed
}

/**
 * Returns a clean initial word range inside a question stem or option sentence
 * (skipping exam position markers like `[ ㉮ ]`, `(가)`, `㉠`) so drag handles are
 * immediately ready for single-tap saving or quick multi-word adjustment.
 */
fun findInitialQuestionSelectionRange(sentence: String): IntRange? {
    if (sentence.isBlank()) return null
    val masked = buildString(sentence.length) {
        append(sentence)
    }.toCharArray()
    EXAM_MARKER_MASK_REGEX.findAll(sentence).forEach { match ->
        for (idx in match.range) {
            if (idx in masked.indices) masked[idx] = ' '
        }
    }
    val maskedText = String(masked)

    val multiHangul = HANGUL_SPAN_REGEX.findAll(maskedText).firstOrNull { it.value.length >= 2 }
    if (multiHangul != null) {
        return normalizeCharRange(sentence, multiHangul.range.first, multiHangul.range.last)
    }
    val singleHangul = HANGUL_SPAN_REGEX.find(maskedText)
    if (singleHangul != null) {
        return normalizeCharRange(sentence, singleHangul.range.first, singleHangul.range.last)
    }
    val firstNonSpace = maskedText.indexOfFirst { !it.isWhitespace() }
    if (firstNonSpace >= 0) {
        val end = maskedText.indexOfFirstFrom(firstNonSpace) { it.isWhitespace() }
            .let { if (it < 0) maskedText.lastIndex else it - 1 }
        return normalizeCharRange(sentence, firstNonSpace, end)
    }
    return null
}

private inline fun String.indexOfFirstFrom(startIndex: Int, predicate: (Char) -> Boolean): Int {
    for (i in startIndex until length) {
        if (predicate(this[i])) return i
    }
    return -1
}

/**
 * Shared teardrop selection boundary handle used by both the article reader and
 * the compact question sentence selection bar.
 */
@Composable
internal fun SelectionBoundaryHandle(
    paragraph: String,
    layout: TextLayoutResult,
    charIndex: Int,
    fixedAnchorIndex: Int,
    isStartHandle: Boolean,
    textBoxCoordinatesProvider: () -> LayoutCoordinates?,
    onRangeUpdated: (start: Int, end: Int) -> Unit,
    testTag: String = if (isStartHandle) "selection_handle_start" else "selection_handle_end"
) {
    val density = LocalDensity.current
    val touchSizePx = with(density) { 48.dp.roundToPx() }
    val box = remember(layout, charIndex) { layout.getBoundingBox(charIndex) }
    val handleOrigin = remember(box, isStartHandle, touchSizePx) {
        val edgeX = if (isStartHandle) box.left else box.right
        val centerY = box.bottom + 7f * density.density
        val offsetX = if (isStartHandle) {
            edgeX - touchSizePx * 0.65f
        } else {
            edgeX - touchSizePx * 0.35f
        }
        IntOffset(offsetX.roundToInt(), (centerY - touchSizePx * 0.5f).roundToInt())
    }

    var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var positionedOrigin by remember { mutableStateOf<IntOffset?>(null) }
    val currentHandleOrigin by rememberUpdatedState(handleOrigin)
    val currentLayout by rememberUpdatedState(layout)
    val currentAnchorIndex by rememberUpdatedState(fixedAnchorIndex)
    val currentBox by rememberUpdatedState(box)
    val currentOnRangeUpdated by rememberUpdatedState(onRangeUpdated)

    val handleShape = if (isStartHandle) {
        RoundedCornerShape(topStart = 10.dp, topEnd = 2.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    } else {
        RoundedCornerShape(topStart = 2.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { handleOrigin }
            .size(48.dp)
            .onGloballyPositioned {
                handleCoordinates = it
                positionedOrigin = currentHandleOrigin
            }
            .testTag(testTag)
            .pointerInput(paragraph, isStartHandle) {
                var fallbackDragPosition = Offset.Zero
                var fingerOffsetFromCharCenter = Offset.Zero
                var fixedAnchor = 0
                var lastRange: IntRange? = null
                detectDragGestures(
                    onDragStart = { startLocal ->
                        fixedAnchor = currentAnchorIndex
                        lastRange = null
                        val boxCenter = Offset(currentBox.center.x, currentBox.center.y)
                        fallbackDragPosition = boxCenter
                        val textCoords = textBoxCoordinatesProvider()
                        val hCoords = handleCoordinates
                        val hasFreshLayout = positionedOrigin == currentHandleOrigin
                        fingerOffsetFromCharCenter = if (
                            hasFreshLayout &&
                            textCoords != null &&
                            hCoords != null &&
                            textCoords.isAttached &&
                            hCoords.isAttached
                        ) {
                            boxCenter - textCoords.localPositionOf(hCoords, startLocal)
                        } else {
                            Offset.Zero
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val textCoords = textBoxCoordinatesProvider()
                        val hCoords = handleCoordinates
                        val hasFreshLayout = positionedOrigin == currentHandleOrigin
                        val dragPosition = if (
                            hasFreshLayout &&
                            textCoords != null &&
                            hCoords != null &&
                            textCoords.isAttached &&
                            hCoords.isAttached
                        ) {
                            textCoords.localPositionOf(hCoords, change.position) + fingerOffsetFromCharCenter
                        } else {
                            fallbackDragPosition += dragAmount
                            fallbackDragPosition
                        }
                        val activeLayout = currentLayout
                        val focus = resolveDragFocusIndex(activeLayout, paragraph, dragPosition)
                            ?: return@detectDragGestures
                        val nextRange = normalizeCharRange(paragraph, fixedAnchor, focus)
                            ?: return@detectDragGestures
                        if (nextRange != lastRange) {
                            lastRange = nextRange
                            currentOnRangeUpdated(nextRange.first, nextRange.last)
                        }
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(handleShape)
                .background(ReedTheme.colors.accentDark, handleShape)
                .border(1.5.dp, ReedTheme.colors.onAccentDark, handleShape)
        )
    }
}

/**
 * Compact Warm Editorial Paper inline selection sheet showing a single question stem or
 * answer option with reader-grade tap/drag selection handles so learners can capture any
 * exact Korean word or multi-word phrase (no translations revealed during the quiz).
 */
@Composable
fun QuestionSentenceSelectionBar(
    sentence: String,
    savedWords: Set<String>,
    onSave: (selectedWord: String, contextSentence: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cleanParsed = remember(sentence) { parseEditorialMarkup(sentence.trim()) }
    val cleanText = cleanParsed.text.trim()
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 28.dp.toPx() }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val animProgress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = ReedMotionDuration.TAB, easing = EditorialEaseOut)
        },
        label = "question_sentence_selection_enter"
    )

    var activeRange by remember(cleanText) {
        mutableStateOf(findInitialQuestionSelectionRange(cleanText))
    }
    val selectedSpan = remember(cleanText, activeRange) {
        val range = activeRange ?: return@remember ""
        if (range.first in cleanText.indices && range.last in cleanText.indices && range.first <= range.last) {
            cleanText.substring(range.first, range.last + 1).trim()
        } else {
            ""
        }
    }

    val colors = ReedTheme.colors
    val savedHighlightBg = colors.accentDark.copy(alpha = 0.14f)
    val activeSelectionBg = colors.accentDark.copy(alpha = 0.24f)

    val displayText = remember(cleanParsed, savedWords, activeRange, savedHighlightBg, activeSelectionBg, colors.textPrimary) {
        val withSaved = annotateSavedWords(
            parsed = cleanParsed,
            savedWords = savedWords,
            highlightBg = savedHighlightBg
        )
        val range = activeRange
        if (range != null &&
            range.first in cleanText.indices &&
            range.last in cleanText.indices &&
            range.first <= range.last
        ) {
            buildAnnotatedString {
                append(withSaved)
                addStyle(
                    SpanStyle(
                        background = activeSelectionBg,
                        color = colors.textPrimary,
                        textDecoration = TextDecoration.Underline
                    ),
                    range.first,
                    range.last + 1
                )
            }
        } else {
            withSaved
        }
    }

    var textLayoutResult by remember(cleanText) { mutableStateOf<TextLayoutResult?>(null) }
    var textBoxCoordinates by remember(cleanText) { mutableStateOf<LayoutCoordinates?>(null) }
    val currentLayout by rememberUpdatedState(textLayoutResult)
    val currentActiveRange by rememberUpdatedState(activeRange)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ) {
            // Sibling scrim so clickable semantics never merge into the selection card.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim.copy(alpha = 0.36f * animProgress))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )

            ReedSurface(
                shape = RoundedCornerShape(24.dp),
                color = colors.background,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = animProgress
                        translationY = (1f - animProgress) * slideOffsetPx
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { /* consume taps inside card */ }
                    }
                    .testTag("question_selection_bar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = stringResource(R.string.question_sentence_select_title),
                            style = ReedTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        ReedIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("question_selection_close_btn")
                        ) {
                            ReedIcon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_close),
                                tint = colors.textPrimary
                            )
                        }
                    }

                    ReedDivider(color = colors.cardBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    ReedSurface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 20.dp)
                                .onGloballyPositioned { textBoxCoordinates = it }
                        ) {
                            ReedText(
                                text = displayText,
                                style = ReedTheme.typography.bodyLarge.copy(
                                    fontSize = 18.sp,
                                    lineHeight = 32.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = colors.textPrimary,
                                onTextLayout = { textLayoutResult = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("question_selection_sentence")
                                    .pointerInput(cleanText) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val layout = currentLayout ?: return@awaitEachGesture
                                            val touchSlop = viewConfiguration.touchSlop
                                            val longPressTimeout = viewConfiguration.longPressTimeoutMillis

                                            var upChange: PointerInputChange? = null
                                            var movedBeyondSlop = false
                                            var finishedBeforeTimeout = false

                                            withTimeoutOrNull(longPressTimeout) {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                    if (change == null) {
                                                        finishedBeforeTimeout = true
                                                        break
                                                    }
                                                    if (!change.pressed) {
                                                        upChange = change
                                                        finishedBeforeTimeout = true
                                                        break
                                                    }
                                                    if ((change.position - down.position).getDistance() > touchSlop) {
                                                        movedBeyondSlop = true
                                                        finishedBeforeTimeout = true
                                                        break
                                                    }
                                                }
                                            }

                                            if (movedBeyondSlop) {
                                                // Immediate horizontal drag selects any exact phrase cleanly.
                                                val anchor = resolveCharIndexAtPosition(layout, cleanText, down.position)
                                                    ?: return@awaitEachGesture
                                                var lastReported = expandToCodePoint(cleanText, anchor)
                                                    ?: return@awaitEachGesture
                                                activeRange = lastReported
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) {
                                                        change.consume()
                                                        break
                                                    }
                                                    change.consume()
                                                    val focus = resolveDragFocusIndex(layout, cleanText, change.position)
                                                        ?: continue
                                                    val nextRange = normalizeCharRange(cleanText, anchor, focus) ?: continue
                                                    if (nextRange != lastReported) {
                                                        lastReported = nextRange
                                                        activeRange = nextRange
                                                    }
                                                }
                                                return@awaitEachGesture
                                            }

                                            if (finishedBeforeTimeout) {
                                                val released = upChange
                                                if (released != null && !released.isConsumed) {
                                                    val charIdx = resolveCharIndexAtPosition(layout, cleanText, released.position)
                                                    if (charIdx == null) {
                                                        released.consume()
                                                        activeRange = null
                                                    } else {
                                                        val tappedRange = expandToCodePoint(cleanText, charIdx)
                                                        released.consume()
                                                        if (tappedRange == null) {
                                                            activeRange = null
                                                        } else {
                                                            val active = currentActiveRange
                                                            activeRange = when {
                                                                active == null -> tappedRange
                                                                tappedRange.first >= active.first && tappedRange.last <= active.last -> {
                                                                    if (active == tappedRange) null else tappedRange
                                                                }
                                                                else -> normalizeCharRange(
                                                                    cleanText,
                                                                    minOf(active.first, tappedRange.first),
                                                                    maxOf(active.last, tappedRange.last)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                return@awaitEachGesture
                                            }

                                            // Long-press drag selection inside sentence.
                                            val anchor = resolveCharIndexAtPosition(layout, cleanText, down.position)
                                                ?: return@awaitEachGesture
                                            var lastReported = expandToCodePoint(cleanText, anchor)
                                                ?: return@awaitEachGesture
                                            activeRange = lastReported
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) {
                                                    change.consume()
                                                    break
                                                }
                                                change.consume()
                                                val focus = resolveDragFocusIndex(layout, cleanText, change.position)
                                                    ?: continue
                                                val nextRange = normalizeCharRange(cleanText, anchor, focus) ?: continue
                                                if (nextRange != lastReported) {
                                                    lastReported = nextRange
                                                    activeRange = nextRange
                                                }
                                            }
                                        }
                                    }
                            )

                            val layout = textLayoutResult
                            val range = activeRange
                            if (layout != null &&
                                range != null &&
                                range.first in cleanText.indices &&
                                range.last in cleanText.indices
                            ) {
                                SelectionBoundaryHandle(
                                    paragraph = cleanText,
                                    layout = layout,
                                    charIndex = range.first,
                                    fixedAnchorIndex = range.last,
                                    isStartHandle = true,
                                    textBoxCoordinatesProvider = { textBoxCoordinates },
                                    onRangeUpdated = { start, end ->
                                        activeRange = normalizeCharRange(cleanText, start, end)
                                    },
                                    testTag = "question_selection_handle_start"
                                )
                                SelectionBoundaryHandle(
                                    paragraph = cleanText,
                                    layout = layout,
                                    charIndex = range.last,
                                    fixedAnchorIndex = range.first,
                                    isStartHandle = false,
                                    textBoxCoordinatesProvider = { textBoxCoordinates },
                                    onRangeUpdated = { start, end ->
                                        activeRange = normalizeCharRange(cleanText, start, end)
                                    },
                                    testTag = "question_selection_handle_end"
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedSurface(
                            shape = CircleShape,
                            color = colors.surfaceSoft,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("question_selection_preview")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                ReedText(
                                    text = selectedSpan.ifEmpty {
                                        stringResource(R.string.question_sentence_select_hint)
                                    },
                                    style = ReedTheme.typography.bodyMedium.copy(
                                        fontWeight = if (selectedSpan.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (selectedSpan.isNotEmpty()) colors.textPrimary else colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        ReedButton(
                            onClick = {
                                if (selectedSpan.isNotEmpty()) {
                                    onSave(selectedSpan, cleanText)
                                    onDismiss()
                                }
                            },
                            enabled = selectedSpan.isNotEmpty(),
                            shape = CircleShape,
                            containerColor = if (selectedSpan.isNotEmpty()) {
                                colors.accentDark
                            } else {
                                colors.surfaceSoft
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
                                .testTag("question_selection_save_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.common_save),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (selectedSpan.isNotEmpty()) {
                                    colors.onAccentDark
                                } else {
                                    colors.textSecondary
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Warm Editorial Paper confirmation pill displayed after capturing a word or phrase
 * from a quiz question stem or option for post-quiz Agent 2 review.
 */
@Composable
fun SavedForReviewToast(
    alreadySaved: Boolean = false,
    modifier: Modifier = Modifier,
    testTag: String = "saved_for_review_toast"
) {
    val colors = ReedTheme.colors
    ReedSurface(
        shape = CircleShape,
        color = colors.accentDark,
        border = BorderStroke(1.dp, colors.borderStrong),
        modifier = modifier.testTag(testTag)
    ) {
        ReedText(
            text = stringResource(
                if (alreadySaved) {
                    R.string.reader_word_already_saved_feedback
                } else {
                    R.string.question_word_saved_for_review
                }
            ),
            style = ReedTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = colors.onAccentDark,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}
