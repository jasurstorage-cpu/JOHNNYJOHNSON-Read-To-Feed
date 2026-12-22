package com.example.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ExamChart
import com.example.domain.model.ExamNotice
import com.example.domain.model.ExamOrderSentence
import com.example.domain.model.ExamPassage
import com.example.domain.model.ExamQuestion
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget

@Composable
fun ExamPassageCard(
    passage: ExamPassage,
    activeQuestion: ExamQuestion,
    selectedOptionIndex: Int?,
    palette: ExamPalette,
    onInsertMarkerClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    when (passage.displayType) {
        "insert_box" -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val givenSentence = activeQuestion.givenSentenceKo
                if (!givenSentence.isNullOrBlank()) {
                    InsertSlipCard(
                        sentence = givenSentence,
                        palette = palette
                    )
                }
                ArchivalPassageShell(palette = palette) {
                    InsertPassageBody(
                        text = passage.text.orEmpty(),
                        hasFirstLineIndent = passage.hasFirstLineIndent,
                        markers = activeQuestion.insertMarkers.ifEmpty { DEFAULT_INSERT_MARKERS },
                        selectedOptionIndex = selectedOptionIndex,
                        palette = palette,
                        onMarkerClick = onInsertMarkerClick
                    )
                }
            }
        }

        "headline_box" -> {
            Box(
                modifier = modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                ArchivalPassageShell(
                    palette = palette,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ReedText(
                        text = passage.text.orEmpty(),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("exam_headline_box")
                    )
                }
            }
        }

        "ad_card" -> {
            ArchivalPassageShell(
                palette = palette,
                modifier = modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReedDivider(color = palette.gold.copy(alpha = 0.55f), thickness = 1.dp)
                    ReedText(
                        text = passage.text.orEmpty(),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontSize = 19.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    ReedDivider(color = palette.gold.copy(alpha = 0.55f), thickness = 1.dp)
                }
            }
        }

        "checkbox_rules" -> {
            ArchivalPassageShell(
                palette = palette,
                modifier = modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    passage.blocks.forEach { block ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(18.dp)
                                    .border(1.2.dp, palette.gold, RoundedCornerShape(3.dp))
                                    .background(palette.selectedTint, RoundedCornerShape(3.dp))
                            ) {
                                ReedIcon(
                                    imageVector = ReedIcons.Check,
                                    contentDescription = null,
                                    tint = palette.gold,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            ReedText(
                                text = block.text,
                                style = examBodyStyle(),
                                color = palette.ink,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        "notice_card" -> {
            ArchivalPassageShell(
                palette = palette,
                modifier = modifier.fillMaxWidth()
            ) {
                passage.notice?.let { notice ->
                    NoticeCardBody(notice = notice, palette = palette)
                }
            }
        }

        "grouped_bar_chart" -> {
            ArchivalPassageShell(
                palette = palette,
                modifier = modifier.fillMaxWidth()
            ) {
                passage.chart?.let { chart ->
                    GroupedBarChartBody(chart = chart, palette = palette)
                }
            }
        }

        "sentence_order" -> {
            ArchivalPassageShell(
                palette = palette,
                modifier = modifier.fillMaxWidth()
            ) {
                SentenceOrderBody(
                    sentences = passage.orderSentences,
                    palette = palette
                )
            }
        }

        "story_blocks" -> {
            ArchivalPassageShell(
                palette = palette,
                modifier = modifier.fillMaxWidth()
            ) {
                StoryBlocksBody(
                    passage = passage,
                    activeQuestionNumber = activeQuestion.number,
                    palette = palette
                )
            }
        }

        else -> {
            ArchivalPassageShell(
                palette = palette,
                modifier = modifier.fillMaxWidth()
            ) {
                val annotated = remember(passage.passageId, passage.text, passage.blanks, passage.underlines, activeQuestion.number, palette) {
                    buildRichPassageText(
                        rawText = passage.text.orEmpty(),
                        hasFirstLineIndent = passage.hasFirstLineIndent,
                        blanks = passage.blanks.map { it.token to it.linkedQuestionNumber },
                        underlines = passage.underlines.map { it.text to it.linkedQuestionNumber },
                        activeQuestionNumber = activeQuestion.number,
                        palette = palette
                    )
                }
                ReedText(
                    text = annotated,
                    style = examBodyStyle(),
                    color = palette.ink,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ArchivalPassageShell(
    palette: ExamPalette,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.border, shape)
            .editorialCornerTicks(color = palette.gold.copy(alpha = 0.55f), tickLength = 8.dp, strokeWidth = 1.dp, inset = 5.dp)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        content()
    }
}

@Composable
private fun InsertSlipCard(
    sentence: String,
    palette: ExamPalette
) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(palette.slipPaper)
            .border(1.dp, palette.borderStrong, shape)
            .testTag("exam_insert_given_slip")
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(palette.gold)
        )
        ReedText(
            text = sentence,
            style = examBodyStyle().copy(fontWeight = FontWeight.Medium),
            color = palette.ink,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 13.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsertPassageBody(
    text: String,
    hasFirstLineIndent: Boolean,
    markers: List<String>,
    selectedOptionIndex: Int?,
    palette: ExamPalette,
    onMarkerClick: (Int) -> Unit
) {
    val segments = remember(text, markers) {
        splitByInsertMarkers(text, markers)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val annotated = remember(text, hasFirstLineIndent, markers, selectedOptionIndex, palette) {
            buildAnnotatedString {
                if (hasFirstLineIndent) append("\u3000")
                segments.forEach { seg ->
                    if (seg.markerIndex != null) {
                        val isSelected = selectedOptionIndex == seg.markerIndex
                        withStyle(
                            SpanStyle(
                                color = if (isSelected) palette.onGold else palette.gold,
                                background = if (isSelected) palette.gold else palette.selectedTint,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append(" (${seg.text}) ")
                        }
                    } else {
                        append(seg.text)
                    }
                }
            }
        }
        ReedText(
            text = annotated,
            style = examBodyStyle(),
            color = palette.ink,
            modifier = Modifier.fillMaxWidth()
        )
        if (markers.isNotEmpty()) {
            ReedDivider(color = palette.border, thickness = 1.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                markers.forEachIndexed { idx, marker ->
                    val isSelected = selectedOptionIndex == idx
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .reedMinTouchTarget()
                            .clip(CircleShape)
                            .background(if (isSelected) palette.gold else palette.selectedTint)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) palette.gold else palette.borderStrong,
                                shape = CircleShape
                            )
                            .clickable(role = Role.Button) { onMarkerClick(idx) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("exam_insert_marker_pill_$idx")
                    ) {
                        ReedText(
                            text = "( $marker )",
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            ),
                            color = if (isSelected) palette.onGold else palette.ink
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoticeCardBody(
    notice: ExamNotice,
    palette: ExamPalette
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ReedText(
                text = notice.title,
                style = ReedTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.ink,
                textAlign = TextAlign.Center
            )
            if (!notice.subtitle.isNullOrBlank()) {
                ReedText(
                    text = notice.subtitle,
                    style = ReedTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = palette.inkSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
        ReedDivider(color = palette.gold.copy(alpha = 0.5f), thickness = 1.dp)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            notice.fields.forEach { field ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReedText(
                        text = field.label,
                        style = ReedTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.gold,
                        modifier = Modifier.width(78.dp)
                    )
                    if (field.routeStops.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            field.routeStops.forEachIndexed { idx, stop ->
                                ReedSurface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = palette.selectedTint,
                                    border = BorderStroke(1.dp, palette.borderStrong)
                                ) {
                                    ReedText(
                                        text = stop,
                                        style = ReedTheme.typography.bodySmall.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = palette.ink,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (idx < field.routeStops.lastIndex) {
                                    ReedText(
                                        text = "→",
                                        style = ReedTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.gold,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                }
                            }
                        }
                    } else {
                        ReedText(
                            text = field.value,
                            style = ReedTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 21.sp
                            ),
                            color = palette.ink,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupedBarChartBody(
    chart: ExamChart,
    palette: ExamPalette
) {
    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = remember(palette) {
        TextStyle(
            color = palette.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum"
        )
    }
    val valueLabelStyle = remember(palette) {
        TextStyle(
            color = palette.ink,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum"
        )
    }
    val categoryLabelStyle = remember(palette) {
        TextStyle(
            color = palette.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
    val unitSuffix = remember(chart.yAxisUnit) {
        chart.yAxisUnit.trim().removePrefix("(").removeSuffix(")")
    }
    val seriesColors = remember(palette) {
        listOf(palette.barPrimary, palette.barSecondary, palette.muted)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exam_grouped_bar_chart"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ReedText(
                text = chart.title,
                style = ReedTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.ink,
                textAlign = TextAlign.Center
            )
            if (!chart.subtitle.isNullOrBlank()) {
                ReedText(
                    text = chart.subtitle,
                    style = ReedTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = palette.muted,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (chart.series.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                chart.series.forEachIndexed { idx, label ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(seriesColors.getOrElse(idx) { palette.muted })
                        )
                        ReedText(
                            text = label,
                            style = ReedTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.inkSecondary
                        )
                    }
                }
            }
        }

        if (chart.yAxisUnit.isNotBlank()) {
            ReedText(
                text = chart.yAxisUnit,
                style = ReedTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = palette.muted
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) {
            val leftAxisWidth = 30.dp.toPx()
            val topPadding = 18.dp.toPx()
            val bottomLabelHeight = 26.dp.toPx()
            val chartLeft = leftAxisWidth
            val chartRight = size.width - 4.dp.toPx()
            val chartTop = topPadding
            val chartBottom = size.height - bottomLabelHeight
            val chartWidth = (chartRight - chartLeft).coerceAtLeast(1f)
            val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
            val yMax = chart.yAxisMax.coerceAtLeast(1).toFloat()
            val ticks = chart.yAxisTicks.ifEmpty {
                listOf(0, chart.yAxisMax / 2, chart.yAxisMax)
            }
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

            ticks.forEach { tick ->
                val ratio = (tick.toFloat() / yMax).coerceIn(0f, 1f)
                val y = chartBottom - (chartHeight * ratio)
                drawLine(
                    color = if (tick == 0) palette.borderStrong else palette.border,
                    start = Offset(chartLeft, y),
                    end = Offset(chartRight, y),
                    strokeWidth = if (tick == 0) 1.2.dp.toPx() else 0.8.dp.toPx(),
                    pathEffect = if (tick == 0) null else dashEffect
                )
                val measured = textMeasurer.measure(tick.toString(), style = axisLabelStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (leftAxisWidth - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                        y = y - measured.size.height / 2f
                    )
                )
            }

            val categories = chart.categories
            if (categories.isEmpty()) return@Canvas
            val groupWidth = chartWidth / categories.size.toFloat()
            val barGap = 4.dp.toPx()
            val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

            categories.forEachIndexed { catIdx, cat ->
                val seriesCount = cat.values.size.coerceAtLeast(1)
                val usableGroupWidth = groupWidth * 0.68f
                val barWidth = ((usableGroupWidth - barGap * (seriesCount - 1)) / seriesCount).coerceAtLeast(6.dp.toPx())
                val groupStart = chartLeft + groupWidth * catIdx + (groupWidth - (barWidth * seriesCount + barGap * (seriesCount - 1))) / 2f

                cat.values.forEachIndexed { sIdx, value ->
                    val ratio = (value.toFloat() / yMax).coerceIn(0f, 1f)
                    val barHeight = (chartHeight * ratio).coerceAtLeast(2.dp.toPx())
                    val x = groupStart + sIdx * (barWidth + barGap)
                    val y = chartBottom - barHeight
                    val color = seriesColors.getOrElse(sIdx) { palette.muted }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius
                    )
                    // Flat square bottom masking so bars sit cleanly on the baseline
                    if (barHeight > 6.dp.toPx()) {
                        drawRect(
                            color = color,
                            topLeft = Offset(x, chartBottom - 4.dp.toPx()),
                            size = Size(barWidth, 4.dp.toPx())
                        )
                    }
                    val labelText = if (unitSuffix.isNotEmpty()) "$value$unitSuffix" else value.toString()
                    val valueMeasured = textMeasurer.measure(labelText, style = valueLabelStyle)
                    drawText(
                        textLayoutResult = valueMeasured,
                        topLeft = Offset(
                            x = x + (barWidth - valueMeasured.size.width) / 2f,
                            y = (y - valueMeasured.size.height - 2.dp.toPx()).coerceAtLeast(0f)
                        )
                    )
                }

                val catMeasured = textMeasurer.measure(cat.label, style = categoryLabelStyle)
                drawText(
                    textLayoutResult = catMeasured,
                    topLeft = Offset(
                        x = chartLeft + groupWidth * catIdx + (groupWidth - catMeasured.size.width) / 2f,
                        y = chartBottom + 6.dp.toPx()
                    )
                )
            }
        }
    }
}

@Composable
private fun SentenceOrderBody(
    sentences: List<ExamOrderSentence>,
    palette: ExamPalette
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sentences.forEach { sentence ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReedText(
                    text = sentence.marker,
                    style = examBodyStyle().copy(fontWeight = FontWeight.Bold),
                    color = palette.gold,
                    modifier = Modifier.width(34.dp)
                )
                ReedText(
                    text = sentence.text,
                    style = examBodyStyle(),
                    color = palette.ink,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StoryBlocksBody(
    passage: ExamPassage,
    activeQuestionNumber: Int,
    palette: ExamPalette
) {
    val activeSpanIds = remember(passage.underlines, activeQuestionNumber) {
        passage.underlines
            .filter { it.linkedQuestionNumber == activeQuestionNumber }
            .map { it.spanId }
            .toSet()
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        passage.blocks.forEach { block ->
            when (block.type) {
                "excerpt_skip" -> {
                    ReedText(
                        text = block.text,
                        style = ReedTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontStyle = FontStyle.Italic
                        ),
                        color = palette.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )
                }

                "dialogue" -> {
                    val isUnderlinedActive = block.underlineSpanId != null && activeSpanIds.contains(block.underlineSpanId)
                    val isUnderlinedPassive = block.underlineSpanId != null && !isUnderlinedActive
                    ReedText(
                        text = buildAnnotatedString {
                            if (isUnderlinedActive) {
                                withStyle(
                                    SpanStyle(
                                        textDecoration = TextDecoration.Underline,
                                        background = palette.selectedTint,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.ink
                                    )
                                ) {
                                    append(block.text)
                                }
                            } else if (isUnderlinedPassive) {
                                withStyle(
                                    SpanStyle(
                                        textDecoration = TextDecoration.Underline,
                                        color = palette.ink
                                    )
                                ) {
                                    append(block.text)
                                }
                            } else {
                                append(block.text)
                            }
                        },
                        style = examBodyStyle(),
                        color = palette.ink,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp)
                    )
                }

                else -> {
                    val annotated = remember(block.text, passage.hasFirstLineIndent, passage.underlines, activeQuestionNumber, palette) {
                        buildRichPassageText(
                            rawText = block.text,
                            hasFirstLineIndent = passage.hasFirstLineIndent,
                            blanks = passage.blanks.map { it.token to it.linkedQuestionNumber },
                            underlines = passage.underlines.map { it.text to it.linkedQuestionNumber },
                            activeQuestionNumber = activeQuestionNumber,
                            palette = palette
                        )
                    }
                    ReedText(
                        text = annotated,
                        style = examBodyStyle(),
                        color = palette.ink,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun examBodyStyle(): TextStyle = ReedTheme.typography.bodyLarge.copy(
    fontSize = 15.5.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.1).sp
)

private data class InsertSegment(
    val text: String,
    val markerIndex: Int?
)

private fun splitByInsertMarkers(
    text: String,
    markers: List<String>
): List<InsertSegment> {
    if (text.isEmpty() || markers.isEmpty()) return listOf(InsertSegment(text, null))
    val result = mutableListOf<InsertSegment>()
    var cursor = 0
    while (cursor < text.length) {
        var bestStart = -1
        var bestEnd = -1
        var bestMarkerIdx = -1
        markers.forEachIndexed { idx, marker ->
            val patterns = listOf("( $marker )", "($marker)", marker)
            for (pat in patterns) {
                val found = text.indexOf(pat, startIndex = cursor)
                if (found >= 0 && (bestStart == -1 || found < bestStart)) {
                    bestStart = found
                    bestEnd = found + pat.length
                    bestMarkerIdx = idx
                    break
                }
            }
        }
        if (bestStart == -1) {
            result.add(InsertSegment(text.substring(cursor), null))
            break
        }
        if (bestStart > cursor) {
            result.add(InsertSegment(text.substring(cursor, bestStart), null))
        }
        result.add(InsertSegment(markers[bestMarkerIdx], bestMarkerIdx))
        cursor = bestEnd
    }
    return result
}

private fun buildRichPassageText(
    rawText: String,
    hasFirstLineIndent: Boolean,
    blanks: List<Pair<String, Int>>,
    underlines: List<Pair<String, Int>>,
    activeQuestionNumber: Int,
    palette: ExamPalette
): AnnotatedString {
    val prefix = if (hasFirstLineIndent && rawText.isNotBlank()) "\u3000" else ""
    val full = prefix + rawText
    return buildAnnotatedString {
        append(full)
        blanks.forEach { (token, qNum) ->
            if (token.isNotBlank()) {
                val idx = full.indexOf(token)
                if (idx >= 0) {
                    val isActive = qNum == activeQuestionNumber
                    addStyle(
                        style = SpanStyle(
                            background = if (isActive) palette.selectedTint else Color.Transparent,
                            color = if (isActive) palette.gold else palette.inkSecondary,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            textDecoration = if (isActive) TextDecoration.Underline else TextDecoration.None
                        ),
                        start = idx,
                        end = idx + token.length
                    )
                }
            }
        }
        underlines.forEach { (spanText, qNum) ->
            if (spanText.isNotBlank()) {
                val idx = full.indexOf(spanText)
                if (idx >= 0) {
                    val isActive = qNum == activeQuestionNumber
                    addStyle(
                        style = SpanStyle(
                            textDecoration = TextDecoration.Underline,
                            background = if (isActive) palette.selectedTint else Color.Transparent,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = palette.ink
                        ),
                        start = idx,
                        end = idx + spanText.length
                    )
                }
            }
        }
    }
}

private val DEFAULT_INSERT_MARKERS = listOf("㉠", "㉡", "㉢", "㉣")
