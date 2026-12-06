package com.example.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ReadingSummary
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

@Composable
fun ArticleStatusPill(
    reading: ReadingSummary,
    modifier: Modifier = Modifier
) {
    val isInProgress = !reading.isCompleted && reading.answeredCount > 0
    val label = when {
        reading.isCompleted && reading.totalQuestions > 0 -> stringResource(
            R.string.article_status_done,
            reading.score ?: 0,
            reading.totalQuestions
        )
        reading.isCompleted -> stringResource(R.string.article_status_done_no_total)
        isInProgress && reading.totalQuestions > 0 -> stringResource(
            R.string.article_status_in_progress,
            reading.answeredCount.coerceAtMost(reading.totalQuestions),
            reading.totalQuestions
        )
        else -> stringResource(R.string.article_status_new)
    }

    val containerColor = when {
        reading.isCompleted -> ReedTheme.colors.surfaceSoft
        isInProgress -> ReedTheme.colors.background
        else -> Color.Transparent
    }
    val textColor = when {
        reading.isCompleted -> ReedTheme.colors.textPrimary
        isInProgress -> ReedTheme.colors.textPrimary
        else -> ReedTheme.colors.textSecondary
    }
    val border = BorderStroke(1.dp, ReedTheme.colors.cardBorder)

    ReedSurface(
        shape = CircleShape,
        color = containerColor,
        border = border,
        modifier = modifier.testTag("article_status_pill_${reading.id}")
    ) {
        ReedText(
            text = label,
            style = ReedTheme.typography.labelSmall.copy(
                fontWeight = if (reading.isCompleted || isInProgress) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun formatArticleStudyTime(studySeconds: Long): String? {
    if (studySeconds <= 0L) return null
    val minutes = studySeconds / 60L
    return if (minutes < 1L) {
        stringResource(R.string.article_study_time_under_min)
    } else {
        stringResource(R.string.article_study_time_min, minutes)
    }
}

@Composable
fun articleActionText(reading: ReadingSummary): String {
    return when {
        reading.isCompleted -> stringResource(R.string.article_action_review)
        reading.answeredCount > 0 -> stringResource(R.string.article_action_continue)
        else -> stringResource(R.string.article_action_read)
    }
}
