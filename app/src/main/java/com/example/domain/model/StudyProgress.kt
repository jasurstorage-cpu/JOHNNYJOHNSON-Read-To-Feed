package com.example.domain.model

import androidx.compose.runtime.Immutable
import com.example.data.local.AppLanguage
import com.example.ui.common.LocalDayUtil
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class RabbitGrowthStage(
    val index: Int,
    val startCookies: Int,
    val endCookies: Int?
) {
    STAGE_1_PAPER_KIT(index = 0, startCookies = 0, endCookies = 120),
    STAGE_2_INK_HOPPER(index = 1, startCookies = 120, endCookies = 300),
    STAGE_3_PAGE_RUNNER(index = 2, startCookies = 300, endCookies = 600),
    STAGE_4_MARGIN_SAGE(index = 3, startCookies = 600, endCookies = 1000),
    STAGE_5_MOONLIGHT_ARCHIVIST(index = 4, startCookies = 1000, endCookies = null)
}

enum class WeeklyGoalStatus {
    READY_TO_START,
    IN_PROGRESS,
    GOAL_REACHED
}

@Immutable
data class StudyStatsSnapshot(
    val totalCookies: Int = 0,
    val totalStudySeconds: Long = 0L,
    val pendingSeconds: Long = 0L,
    val weeklyCookies: Int = 0,
    val articlesReadCount: Int = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val todayActiveSeconds: Long = 0L,
    val lastStreakDate: String = "",
    val lastQualifiedStreakDate: String = "",
    val lastResetWeekId: String = ""
)

@Immutable
data class StudyProgressSummary(
    val totalCookies: Int,
    val totalStudySeconds: Long,
    val weeklyCookies: Int,
    val weeklyTarget: Int,
    val weeklyProgress: Float,
    val weeklyPercentage: Int,
    val weeklyStatus: WeeklyGoalStatus,
    val articlesReadCount: Int,
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val todayActiveSeconds: Long,
    val stage: RabbitGrowthStage,
    val stageProgress: Float
)

@Immutable
data class QuizBonusEvent(
    val readingId: String,
    val bonusCookies: Int,
    val multiplier: Float,
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class QuizBonusComputation(
    val bonusCookies: Int,
    val multiplier: Float
)

object StudyProgressCalculator {

    const val WEEKLY_COOKIE_TARGET = 300
    const val DAILY_STREAK_THRESHOLD_SECONDS = 300L
    const val QUIZ_BONUS_MIN_SECONDS_FLOOR = 30L

    fun stageForCookies(totalCookies: Int): RabbitGrowthStage {
        val safe = totalCookies.coerceAtLeast(0)
        return when {
            safe < RabbitGrowthStage.STAGE_1_PAPER_KIT.endCookies!! -> RabbitGrowthStage.STAGE_1_PAPER_KIT
            safe < RabbitGrowthStage.STAGE_2_INK_HOPPER.endCookies!! -> RabbitGrowthStage.STAGE_2_INK_HOPPER
            safe < RabbitGrowthStage.STAGE_3_PAGE_RUNNER.endCookies!! -> RabbitGrowthStage.STAGE_3_PAGE_RUNNER
            safe < RabbitGrowthStage.STAGE_4_MARGIN_SAGE.endCookies!! -> RabbitGrowthStage.STAGE_4_MARGIN_SAGE
            else -> RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST
        }
    }

    fun calculate(
        snapshot: StudyStatsSnapshot,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): StudyProgressSummary {
        val safeCookies = snapshot.totalCookies.coerceAtLeast(0)
        val safeSeconds = snapshot.totalStudySeconds.coerceAtLeast(0L)
        val currentWeekId = LocalDayUtil.localIsoWeekId(nowMillis, timeZone)
        val todayDate = LocalDayUtil.localDateString(nowMillis, timeZone)
        val yesterdayDate = LocalDayUtil.yesterdayDateString(nowMillis, timeZone)

        val effectiveWeeklyCookies = if (
            snapshot.lastResetWeekId.isNotEmpty() &&
            snapshot.lastResetWeekId != currentWeekId
        ) {
            0
        } else {
            snapshot.weeklyCookies.coerceAtLeast(0)
        }

        val effectiveTodayActiveSeconds = if (snapshot.lastStreakDate == todayDate) {
            snapshot.todayActiveSeconds.coerceAtLeast(0L)
        } else {
            0L
        }

        val effectiveCurrentStreak = when (snapshot.lastQualifiedStreakDate) {
            todayDate, yesterdayDate -> snapshot.currentStreakDays.coerceAtLeast(0)
            else -> 0
        }
        val effectiveBestStreak = maxOf(
            snapshot.bestStreakDays.coerceAtLeast(0),
            effectiveCurrentStreak
        )

        val stage = stageForCookies(safeCookies)
        val end = stage.endCookies
        val stageProgress = if (end == null || end <= stage.startCookies) {
            1f
        } else {
            ((safeCookies - stage.startCookies).toFloat() / (end - stage.startCookies).toFloat())
                .coerceIn(0f, 1f)
        }

        val weeklyProgress = (effectiveWeeklyCookies.toFloat() / WEEKLY_COOKIE_TARGET.toFloat())
            .coerceIn(0f, 1f)
        val weeklyPercentage = (effectiveWeeklyCookies * 100) / WEEKLY_COOKIE_TARGET
        val weeklyStatus = when {
            effectiveWeeklyCookies >= WEEKLY_COOKIE_TARGET -> WeeklyGoalStatus.GOAL_REACHED
            effectiveWeeklyCookies > 0 -> WeeklyGoalStatus.IN_PROGRESS
            else -> WeeklyGoalStatus.READY_TO_START
        }

        return StudyProgressSummary(
            totalCookies = safeCookies,
            totalStudySeconds = safeSeconds,
            weeklyCookies = effectiveWeeklyCookies,
            weeklyTarget = WEEKLY_COOKIE_TARGET,
            weeklyProgress = weeklyProgress,
            weeklyPercentage = weeklyPercentage,
            weeklyStatus = weeklyStatus,
            articlesReadCount = snapshot.articlesReadCount.coerceAtLeast(0),
            currentStreakDays = effectiveCurrentStreak,
            bestStreakDays = effectiveBestStreak,
            todayActiveSeconds = effectiveTodayActiveSeconds,
            stage = stage,
            stageProgress = stageProgress
        )
    }

    /**
     * Legacy convenience overload used by tests checking pure cookie/second stage calculation.
     */
    fun calculate(totalStudySeconds: Long): StudyProgressSummary {
        val safeSeconds = totalStudySeconds.coerceAtLeast(0L)
        return calculate(
            snapshot = StudyStatsSnapshot(
                totalCookies = (safeSeconds / 60L).toInt(),
                totalStudySeconds = safeSeconds
            )
        )
    }

    /**
     * Weighted quiz accuracy bonus:
     * - 9–10 / 10 (90%–100%): x1.5
     * - 5–8 / 10 (50%–89%): x1.2
     * - Below 5 / 10: x1.0 (no bonus)
     * Computed from `(sessionSeconds / 60f)` and guarantees at least +1 bonus cookie
     * when accuracy >= 5/10 and active reading lasted >= 30s.
     */
    fun calculateQuizBonus(
        sessionSeconds: Long,
        correctCount: Int,
        totalQuestions: Int
    ): QuizBonusComputation {
        if (totalQuestions <= 0 || correctCount <= 0) {
            return QuizBonusComputation(bonusCookies = 0, multiplier = 1.0f)
        }
        val scaledOutOfTen = if (totalQuestions == 10) {
            correctCount.toFloat()
        } else {
            (correctCount.toFloat() / totalQuestions.toFloat()) * 10f
        }
        val multiplier = when {
            scaledOutOfTen >= 9f -> 1.5f
            scaledOutOfTen >= 5f -> 1.2f
            else -> 1.0f
        }
        if (multiplier <= 1.0f) {
            return QuizBonusComputation(bonusCookies = 0, multiplier = 1.0f)
        }
        val safeSeconds = sessionSeconds.coerceAtLeast(0L)
        val rawBonus = ((safeSeconds / 60f) * (multiplier - 1.0f)).roundToInt()
        val bonusCookies = if (safeSeconds >= QUIZ_BONUS_MIN_SECONDS_FLOOR) {
            maxOf(1, rawBonus)
        } else {
            rawBonus
        }
        return QuizBonusComputation(
            bonusCookies = bonusCookies.coerceAtLeast(0),
            multiplier = multiplier
        )
    }

    fun formatStageCookieProgress(
        totalCookies: Int,
        stage: RabbitGrowthStage,
        language: AppLanguage
    ): String {
        val safe = totalCookies.coerceAtLeast(0)
        val target = stage.endCookies?.toString() ?: "1000+"
        return when (language) {
            AppLanguage.ENGLISH -> "$safe / $target cookies"
            AppLanguage.RUSSIAN -> "$safe / $target печенек"
        }
    }

    fun formatWeeklyCookieLabel(
        weeklyCookies: Int,
        language: AppLanguage,
        target: Int = WEEKLY_COOKIE_TARGET
    ): String {
        val safe = weeklyCookies.coerceAtLeast(0)
        return when (language) {
            AppLanguage.ENGLISH -> "$safe / $target cookies"
            AppLanguage.RUSSIAN -> "$safe / $target печенек"
        }
    }

    fun formatQuizBonusBadge(bonusCookies: Int, multiplier: Float): String {
        val multStr = if (multiplier >= 1.45f) "1.5" else String.format(Locale.US, "%.1f", multiplier)
        return "+$bonusCookies (×$multStr)"
    }

    fun formatDuration(
        totalSeconds: Long,
        language: AppLanguage
    ): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3_600L
        val minutes = (safe % 3_600L) / 60L

        return when (language) {
            AppLanguage.ENGLISH -> when {
                hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
                hours > 0L -> "${hours}h"
                else -> "${minutes}m"
            }
            AppLanguage.RUSSIAN -> when {
                hours > 0L && minutes > 0L -> "$hours ч $minutes мин"
                hours > 0L -> "$hours ч"
                else -> "$minutes мин"
            }
        }
    }
}
