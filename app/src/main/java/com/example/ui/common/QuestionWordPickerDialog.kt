package com.example.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.Question
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget
import kotlinx.coroutines.delay

data class QuestionWordToken(
    val word: String,
    val contextSentence: String
)

private val EXAM_BRACKET_MARKER_REGEX = Regex("""\[\s*[㉠-㉣㉮-㉯가나다라]\s*]""")
private val EXAM_PAREN_ORDER_MARKER_REGEX = Regex("""\(\s*[가나다라]\s*\)""")
private val EXAM_CIRCLED_MARKER_REGEX = Regex("""[㉠㉡㉢㉣㉮㉯①②③④⑤]""")
private val HANGUL_WORD_REGEX = Regex("""[가-힣]+""")

/**
 * Extracts unique Korean word tokens from a question stem and its 4 answer options,
 * stripping inline editorial markup and exam position markers (`㉠`, `㉮`, `(가)`).
 * Each token retains the exact clean stem or option sentence containing it as `contextSentence`.
 */
fun extractQuestionWordTokens(question: Question): Pair<List<QuestionWordToken>, List<QuestionWordToken>> {
    val seen = mutableSetOf<String>()

    val cleanStem = parseEditorialMarkup(question.text).text.trim()
    val stemTokens = extractTokensFromText(cleanStem, seen)

    val optionTokens = buildList {
        question.options.forEach { rawOption ->
            val cleanOption = parseEditorialMarkup(rawOption).text.trim()
            addAll(extractTokensFromText(cleanOption, seen))
        }
    }

    return stemTokens to optionTokens
}

private fun extractTokensFromText(
    cleanText: String,
    seen: MutableSet<String>
): List<QuestionWordToken> {
    if (cleanText.isBlank()) return emptyList()
    val scrubbed = cleanText
        .replace(EXAM_BRACKET_MARKER_REGEX, " ")
        .replace(EXAM_PAREN_ORDER_MARKER_REGEX, " ")
        .replace(EXAM_CIRCLED_MARKER_REGEX, " ")
    return buildList {
        HANGUL_WORD_REGEX.findAll(scrubbed).forEach { match ->
            val token = match.value.trim()
            if (token.length >= 2 && seen.add(token)) {
                add(QuestionWordToken(word = token, contextSentence = cleanText))
            }
        }
    }
}

/**
 * Lightweight Warm Editorial Paper word picker for saving unknown Korean words
 * from a quiz question stem or options directly for Agent 2 post-quiz review.
 * Never displays translations so exam integrity stays intact during the quiz.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionWordPickerDialog(
    question: Question,
    savedWords: Set<String>,
    onWordClick: (word: String, contextSentence: String) -> Unit,
    onDismiss: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val (stemTokens, optionTokens) = remember(question.id, question.text, question.options) {
        extractQuestionWordTokens(question)
    }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val animProgress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = ReedMotionDuration.TAB, easing = EditorialEaseOut)
        },
        label = "question_word_picker_enter"
    )

    var lastSavedSeq by remember { mutableLongStateOf(0L) }
    var showSavedBadge by remember { mutableStateOf(false) }
    LaunchedEffect(lastSavedSeq) {
        if (lastSavedSeq > 0L) {
            delay(1_800L)
            showSavedBadge = false
        }
    }

    val colors = ReedTheme.colors
    val hasAnyTokens = stemTokens.isNotEmpty() || optionTokens.isNotEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim.copy(alpha = 0.45f * animProgress))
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
                    .padding(horizontal = 20.dp, vertical = 28.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = animProgress
                        val s = 0.96f + 0.04f * animProgress
                        scaleX = s
                        scaleY = s
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { /* consume tap inside dialog without merging semantics */ }
                    }
                    .testTag("question_word_picker_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            ReedText(
                                text = stringResource(R.string.question_word_picker_title),
                                style = ReedTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            if (showSavedBadge) {
                                Spacer(modifier = Modifier.height(6.dp))
                                ReedSurface(
                                    shape = CircleShape,
                                    color = colors.accentDark,
                                    modifier = Modifier.testTag("question_word_saved_badge")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        ReedIcon(
                                            imageVector = ReedIcons.Check,
                                            contentDescription = null,
                                            tint = colors.onAccentDark,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        ReedText(
                                            text = stringResource(R.string.question_word_saved_for_review),
                                            style = ReedTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = colors.onAccentDark
                                        )
                                    }
                                }
                            }
                        }

                        ReedIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("question_word_picker_close_btn")
                        ) {
                            ReedIcon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_close),
                                tint = colors.textPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    ReedDivider(color = colors.cardBorder)
                    Spacer(modifier = Modifier.height(14.dp))

                    if (!hasAnyTokens) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ReedText(
                                text = stringResource(R.string.question_word_picker_empty),
                                style = ReedTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (stemTokens.isNotEmpty()) {
                                WordTokenSection(
                                    label = stringResource(R.string.question_word_picker_question),
                                    tokens = stemTokens,
                                    savedWords = savedWords,
                                    tagPrefix = "question_word_chip_stem",
                                    onTokenClick = { token ->
                                        onWordClick(token.word, token.contextSentence)
                                        showSavedBadge = true
                                        lastSavedSeq += 1L
                                    }
                                )
                            }

                            if (optionTokens.isNotEmpty()) {
                                WordTokenSection(
                                    label = stringResource(R.string.question_word_picker_options),
                                    tokens = optionTokens,
                                    savedWords = savedWords,
                                    tagPrefix = "question_word_chip_opt",
                                    onTokenClick = { token ->
                                        onWordClick(token.word, token.contextSentence)
                                        showSavedBadge = true
                                        lastSavedSeq += 1L
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordTokenSection(
    label: String,
    tokens: List<QuestionWordToken>,
    savedWords: Set<String>,
    tagPrefix: String,
    onTokenClick: (QuestionWordToken) -> Unit
) {
    val colors = ReedTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp
            ),
            color = colors.textSecondary
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            tokens.forEach { token ->
                val isSaved = savedWords.contains(token.word)
                ReedSurface(
                    onClick = { onTokenClick(token) },
                    shape = CircleShape,
                    color = if (isSaved) colors.accentDark else colors.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSaved) colors.accentDark else colors.cardBorder
                    ),
                    pressScale = 0.96f,
                    modifier = Modifier
                        .reedMinTouchTarget()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("${tagPrefix}_${token.word}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        if (isSaved) {
                            ReedIcon(
                                imageVector = ReedIcons.Check,
                                contentDescription = stringResource(R.string.question_word_saved_for_review),
                                tint = colors.onAccentDark,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        ReedText(
                            text = token.word,
                            style = ReedTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSaved) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSaved) colors.onAccentDark else colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}
