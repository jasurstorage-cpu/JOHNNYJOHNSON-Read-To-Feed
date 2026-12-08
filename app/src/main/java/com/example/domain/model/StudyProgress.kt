package com.example.domain.model

import androidx.compose.runtime.Immutable
import com.example.data.local.AppLanguage
import com.example.ui.common.LocalDayUtil
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

enum class RabbitGrowthStage(
    val index: Int,
    val startCookies: Int,
    val endCookies: Int?
) {
    STAGE_1_PAPER_KIT(index = 0, startCookies = 0, endCookies = 20),
    STAGE_2_INK_HOPPER(index = 1, startCookies = 20, endCookies = 70),
    STAGE_3_PAGE_RUNNER(index = 2, startCookies = 70, endCookies = 160),
    STAGE_4_MARGIN_SAGE(index = 3, startCookies = 160, endCookies = 350),
    STAGE_5_MOONLIGHT_ARCHIVIST(index = 4, startCookies = 350, endCookies = null)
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
    val lastResetWeekId: String = "",
    val lastFirstBiteDate: String = ""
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
    val multiplier: Float = 1.0f,
    val isReviewBonus: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class QuizRewardComputation(
    val baseCookies: Int,
    val masteryBonus: Int,
    val firstBiteBonus: Int,
    val totalCookies: Int,
    val awardedFirstBite: Boolean
)

object StudyProgressCalculator {

    const val WEEKLY_COOKIE_TARGET = 100
    const val DAILY_STREAK_THRESHOLD_SECONDS = 300L
    const val FIRST_BITE_MIN_SECONDS = 120L
    const val FIRST_BITE_BONUS_COOKIES = 3
    const val MASTERY_BONUS_MIN_CORRECT = 9
    const val MASTERY_BONUS_COOKIES = 5
    const val REVIEW_BONUS_MIN_SECONDS = 60L
    const val REVIEW_BONUS_COOKIES = 2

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
     * Finalized psychology-driven quiz completion cookie formula (once per article):
     * - Base cookies per correct answer by [TopikLevel]:
     *   - TOPIK 3: `correctCount * 1`
     *   - TOPIK 4: `ceil(correctCount * 1.5).toInt()`
     *   - TOPIK 5-6: `correctCount * 2`
     * - Mastery bonus: `+5` cookies when `correctCount >= 9` (9–10/10).
     * - First Bite of the Day: `+3` cookies ONLY when `sessionSeconds >= 120L` AND
     *   `isFirstBiteEligible` (`lastFirstBiteDate != todayLocalDate`).
     */
    fun calculateQuizReward(
        level: TopikLevel,
        correctCount: Int,
        totalQuestions: Int,
        sessionSeconds: Long,
        isFirstBiteEligible: Boolean
    ): QuizRewardComputation {
        val safeCorrect = correctCount.coerceAtLeast(0).let {
            if (totalQuestions > 0) it.coerceAtMost(totalQuestions) else it
        }
        val baseCookies = when (level) {
            TopikLevel.LEVEL_3 -> safeCorrect
            TopikLevel.LEVEL_4 -> ceil(safeCorrect * 1.5).toInt()
            TopikLevel.LEVEL_5_6 -> safeCorrect * 2
        }
        val masteryBonus = if (safeCorrect >= MASTERY_BONUS_MIN_CORRECT) {
            MASTERY_BONUS_COOKIES
        } else {
            0
        }
        val awardedFirstBite = isFirstBiteEligible && sessionSeconds >= FIRST_BITE_MIN_SECONDS
        val firstBiteBonus = if (awardedFirstBite) FIRST_BITE_BONUS_COOKIES else 0
        return QuizRewardComputation(
            baseCookies = baseCookies,
            masteryBonus = masteryBonus,
            firstBiteBonus = firstBiteBonus,
            totalCookies = baseCookies + masteryBonus + firstBiteBonus,
            awardedFirstBite = awardedFirstBite
        )
    }

    fun formatStageCookieProgress(
        totalCookies: Int,
        stage: RabbitGrowthStage,
        language: AppLanguage
    ): String {
        val safe = totalCookies.coerceAtLeast(0)
        val target = stage.endCookies?.toString()
            ?: "${RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST.startCookies}+"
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

    fun formatQuizBonusBadge(bonusCookies: Int, multiplier: Float = 1.0f): String {
        return "+$bonusCookies"
    }

    fun formatStopwatch(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val minutes = safe / 60L
        val seconds = safe % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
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
