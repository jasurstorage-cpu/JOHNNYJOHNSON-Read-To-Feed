package com.example.domain.model

import androidx.compose.runtime.Immutable
import com.example.data.local.AppLanguage

enum class RabbitGrowthStage(
    val index: Int,
    val startSeconds: Long,
    val endSeconds: Long?,
    val targetHours: Int
) {
    STAGE_1_KIT(index = 0, startSeconds = 0L, endSeconds = 2L * 3_600L, targetHours = 2),
    STAGE_2_HOPPER(index = 1, startSeconds = 2L * 3_600L, endSeconds = 5L * 3_600L, targetHours = 5),
    STAGE_3_READER(index = 2, startSeconds = 5L * 3_600L, endSeconds = 10L * 3_600L, targetHours = 10),
    STAGE_4_SCHOLAR(index = 3, startSeconds = 10L * 3_600L, endSeconds = 20L * 3_600L, targetHours = 20),
    STAGE_5_MASTER(index = 4, startSeconds = 20L * 3_600L, endSeconds = null, targetHours = 20)
}

@Immutable
data class StudyProgressSummary(
    val totalStudySeconds: Long,
    val stage: RabbitGrowthStage,
    val stageProgress: Float
)

object StudyProgressCalculator {

    fun calculate(totalStudySeconds: Long): StudyProgressSummary {
        val safeSeconds = totalStudySeconds.coerceAtLeast(0L)
        val stage = when {
            safeSeconds < RabbitGrowthStage.STAGE_1_KIT.endSeconds!! -> RabbitGrowthStage.STAGE_1_KIT
            safeSeconds < RabbitGrowthStage.STAGE_2_HOPPER.endSeconds!! -> RabbitGrowthStage.STAGE_2_HOPPER
            safeSeconds < RabbitGrowthStage.STAGE_3_READER.endSeconds!! -> RabbitGrowthStage.STAGE_3_READER
            safeSeconds < RabbitGrowthStage.STAGE_4_SCHOLAR.endSeconds!! -> RabbitGrowthStage.STAGE_4_SCHOLAR
            else -> RabbitGrowthStage.STAGE_5_MASTER
        }

        val end = stage.endSeconds
        val progress = if (end == null || end <= stage.startSeconds) {
            1f
        } else {
            ((safeSeconds - stage.startSeconds).toFloat() / (end - stage.startSeconds).toFloat())
                .coerceIn(0f, 1f)
        }

        return StudyProgressSummary(
            totalStudySeconds = safeSeconds,
            stage = stage,
            stageProgress = progress
        )
    }

    fun formatDurationLabel(
        summary: StudyProgressSummary,
        language: AppLanguage
    ): String {
        val currentText = formatDuration(summary.totalStudySeconds, language)
        val targetText = formatMilestoneTarget(summary.stage, language)
        return "$currentText / $targetText"
    }

    fun formatDuration(
        totalSeconds: Long,
        language: AppLanguage
    ): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3_600L
        val minutes = (safe % 3_600L) / 60L
        val seconds = safe % 60L

        return when (language) {
            AppLanguage.ENGLISH -> when {
                hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
                hours > 0L -> "${hours}h"
                minutes > 0L -> "${minutes}m"
                seconds > 0L -> "${seconds}s"
                else -> "0m"
            }
            AppLanguage.RUSSIAN -> when {
                hours > 0L && minutes > 0L -> "$hours ч $minutes мин"
                hours > 0L -> "$hours ч"
                minutes > 0L -> "$minutes мин"
                seconds > 0L -> "$seconds сек"
                else -> "0 мин"
            }
        }
    }

    private fun formatMilestoneTarget(
        stage: RabbitGrowthStage,
        language: AppLanguage
    ): String {
        val suffix = if (stage.endSeconds == null) "+" else ""
        return when (language) {
            AppLanguage.ENGLISH -> "${stage.targetHours}h$suffix"
            AppLanguage.RUSSIAN -> "${stage.targetHours} ч$suffix"
        }
    }
}
