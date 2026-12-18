package com.example.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.Vocabulary
import com.example.ui.common.StudySessionTracker
import com.example.ui.common.parseEditorialMarkup
import com.example.ui.common.trackStudyInteractions
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget

@Composable
internal fun HistoryVocabularySheet(
    vocabulary: List<Vocabulary>,
    onDismiss: () -> Unit,
    onEditVocabulary: ((id: String, word: String, meaning: String) -> Unit)? = null,
    studyTracker: StudySessionTracker? = null
) {
    var editingVocab by remember { mutableStateOf<Vocabulary?>(null) }

    Dialog(
        onDismissRequest = {
            if (editingVocab != null) {
                editingVocab = null
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ReedTheme.colors.scrim)
                .then(
                    if (studyTracker != null) {
                        Modifier.trackStudyInteractions(studyTracker)
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    studyTracker?.onUserInteraction()
                    if (editingVocab != null) {
                        editingVocab = null
                    } else {
                        onDismiss()
                    }
                }
        ) {
            val listState = rememberLazyListState()
            ReedSurface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = ReedTheme.colors.surface,
                border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.62f)
                    .pointerInput(listState) {
                        detectVerticalDragGestures { _, dragAmount ->
                            val isAtTop = listState.firstVisibleItemIndex == 0 &&
                                listState.firstVisibleItemScrollOffset == 0
                            if (isAtTop && dragAmount > 18f) {
                                onDismiss()
                            }
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* consume click inside sheet */ }
                    .testTag("history_vocab_bottom_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .background(
                                color = ReedTheme.colors.cardBorder,
                                shape = CircleShape
                            )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = stringResource(
                                R.string.history_detail_vocab_sheet_title,
                                vocabulary.size
                            ),
                            style = ReedTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = ReedTheme.colors.accentDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        ReedIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("history_vocab_sheet_close_btn")
                        ) {
                            ReedIcon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_close),
                                tint = ReedTheme.colors.accentDark
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    ReedDivider(color = ReedTheme.colors.cardBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    if (vocabulary.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ReedText(
                                text = stringResource(R.string.history_detail_vocab_empty),
                                style = ReedTheme.typography.bodyMedium,
                                color = ReedTheme.colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("history_vocab_empty_text")
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = vocabulary,
                                key = { "history_vocab_${it.id}" },
                                contentType = { "history_vocab_card" }
                            ) { vocab ->
                                HistoryVocabularyCard(
                                    vocab = vocab,
                                    onClick = if (onEditVocabulary != null) {
                                        { editingVocab = vocab }
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                    }
                }
            }

            val currentEditing = editingVocab
            if (currentEditing != null && onEditVocabulary != null) {
                HistoryEditVocabularyModal(
                    vocab = currentEditing,
                    onDismiss = { editingVocab = null },
                    onSave = { updatedWord, updatedMeaning ->
                        onEditVocabulary(currentEditing.id, updatedWord, updatedMeaning)
                        editingVocab = null
                    }
                )
            }
        }
    }
}

@Composable
private fun HistoryVocabularyCard(
    vocab: Vocabulary,
    onClick: (() -> Unit)?
) {
    val surfaceModifier = Modifier
        .fillMaxWidth()
        .testTag("history_vocab_card_${vocab.id}")

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = vocab.word,
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = ReedTheme.colors.accentDark,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (vocab.transcription.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    ReedText(
                        text = vocab.transcription,
                        style = ReedTheme.typography.labelMedium,
                        color = ReedTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (vocab.translation.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                ReedText(
                    text = vocab.translation,
                    style = ReedTheme.typography.bodyMedium.copy(
                        lineHeight = 20.sp
                    ),
                    color = ReedTheme.colors.accentDark
                )
            }

            if (vocab.example.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                val formattedExample = remember(vocab.example) {
                    buildAnnotatedString {
                        append("“")
                        append(parseEditorialMarkup(vocab.example))
                        append("”")
                    }
                }
                ReedText(
                    text = formattedExample,
                    style = ReedTheme.typography.bodySmall.copy(
                        lineHeight = 19.sp
                    ),
                    color = ReedTheme.colors.textSecondary
                )
            }
        }
    }

    if (onClick != null) {
        ReedSurface(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            color = ReedTheme.colors.background,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
            modifier = surfaceModifier
        ) {
            content()
        }
    } else {
        ReedSurface(
            shape = RoundedCornerShape(12.dp),
            color = ReedTheme.colors.background,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
            modifier = surfaceModifier
        ) {
            content()
        }
    }
}

@Composable
private fun HistoryEditVocabularyModal(
    vocab: Vocabulary,
    onDismiss: () -> Unit,
    onSave: (word: String, meaning: String) -> Unit
) {
    var wordInput by remember(vocab.id) { mutableStateOf(vocab.word) }
    var meaningInput by remember(vocab.id) { mutableStateOf(vocab.translation) }
    val canSave = wordInput.trim().isNotBlank() && meaningInput.trim().isNotBlank()

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.scrim)
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .imePadding()
            .padding(horizontal = 24.dp)
            .testTag("history_edit_meaning_backdrop")
    ) {
        ReedSurface(
            shape = RoundedCornerShape(16.dp),
            color = ReedTheme.colors.surface,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .pointerInput(Unit) { detectTapGestures {} }
                .testTag("history_edit_meaning_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.vocab_edit_meaning_title),
                    style = ReedTheme.typography.labelSmall.copy(
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = ReedTheme.colors.textSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                ReedText(
                    text = stringResource(R.string.vocab_edit_word_label),
                    style = ReedTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ReedTheme.colors.textSecondary
                )

                Spacer(modifier = Modifier.height(6.dp))

                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = ReedTheme.colors.background,
                    border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (wordInput.isEmpty()) {
                            ReedText(
                                text = stringResource(R.string.vocab_edit_word_placeholder),
                                style = ReedTheme.typography.bodyMedium,
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                        BasicTextField(
                            value = wordInput,
                            onValueChange = { wordInput = it },
                            textStyle = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = ReedTheme.colors.accentDark
                            ),
                            cursorBrush = SolidColor(ReedTheme.colors.accentDark),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_edit_meaning_word")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                ReedText(
                    text = stringResource(R.string.vocab_edit_meaning_label),
                    style = ReedTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ReedTheme.colors.textSecondary
                )

                Spacer(modifier = Modifier.height(6.dp))

                ReedSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = ReedTheme.colors.background,
                    border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (meaningInput.isEmpty()) {
                            ReedText(
                                text = stringResource(R.string.vocab_edit_meaning_placeholder),
                                style = ReedTheme.typography.bodyMedium,
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                        BasicTextField(
                            value = meaningInput,
                            onValueChange = { meaningInput = it },
                            textStyle = ReedTheme.typography.bodyMedium.copy(
                                color = ReedTheme.colors.accentDark
                            ),
                            cursorBrush = SolidColor(ReedTheme.colors.accentDark),
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_edit_meaning_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReedSurface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = ReedTheme.colors.background,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .reedMinTouchTarget()
                            .testTag("history_edit_meaning_cancel_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.common_cancel),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.accentDark
                            )
                        }
                    }

                    ReedButton(
                        onClick = { if (canSave) onSave(wordInput.trim(), meaningInput.trim()) },
                        enabled = canSave,
                        shape = CircleShape,
                        containerColor = if (canSave) {
                            ReedTheme.colors.accentDark
                        } else {
                            ReedTheme.colors.accentDark.copy(alpha = 0.4f)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("history_edit_meaning_save_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.common_save),
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.onAccentDark
                        )
                    }
                }
            }
        }
    }
}
