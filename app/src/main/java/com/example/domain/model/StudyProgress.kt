package com.example.domain.model

import androidx.compose.runtime.Immutable
import com.example.data.local.AppLanguage
import com.example.ui.common.LocalDayUtil
import java.util.Locale
import java.util.TimeZone

enum class RabbitGrowthStage(
    val index: Int,
    val startCookies: Int,
    val endCookies: Int?
) {
    STAGE_1_PAPER_KIT(index = 0, startCookies = 0, endCookies = 25),
    STAGE_2_INK_HOPPER(index = 1, startCookies = 25, endCookies = 90),
    STAGE_3_PAGE_RUNNER(index = 2, startCookies = 90, endCookies = 220),
    STAGE_4_MARGIN_SAGE(index = 3, startCookies = 220, endCookies = 450),
    STAGE_5_MOONLIGHT_ARCHIVIST(index = 4, startCookies = 450, endCookies = null)
}

enum class WeeklyGoalStatus {
    READY_TO_START,
    IN_PROGRESS,
    GOAL_REACHED
}

enum class WeeklyCookieTarget(val cookies: Int) {
    LIGHT(60),
    STANDARD(150),
    INTENSIVE(350);

    companion object {
        fun fromCookies(value: Int?): WeeklyCookieTarget {
            return entries.firstOrNull { it.cookies == value } ?: STANDARD
        }
    }
}

enum class StageGateLevel {
    TOPIK_4_PLUS,
    TOPIK_5_6
}

@Immutable
data class StudyStatsSnapshot(
    val totalCookies: Int = StudyProgressCalculator.WELCOME_BITE_COOKIES,
    val totalStudySeconds: Long = 0L,
    val weeklyCookies: Int = 0,
    val articlesReadCount: Int = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val todayActiveSeconds: Long = 0L,
    val lastStreakDate: String = "",
    val lastQualifiedStreakDate: String = "",
    val lastResetWeekId: String = "",
    val lastFirstBiteDate: String = "",
    val maxObservedEpochMillis: Long = 0L,
    val topik3BonusesToday: Int = 0,
    val lastTopik3BonusDate: String = "",
    val weeklyValidArticlesCount: Int = 0,
    val weeklySealClaimed: Boolean = false,
    val weeklyStreakCount: Int = 0,
    val spareCarrotsCount: Int = 0,
    val completedLevel4PlusCount: Int = 0,
    val completedLevel56Count: Int = 0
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
    val stageProgress: Float,
    val isStageGated: Boolean = false,
    val nextGateLevel: StageGateLevel? = null,
    val remainingGateArticles: Int = 0,
    val goldenCarrotsCount: Int = 0,
    val weeklyValidArticlesCount: Int = 0,
    val weeklySealClaimed: Boolean = false,
    val weeklyStreakCount: Int = 0,
    val spareCarrotsCount: Int = 0
)

@Immutable
data class QuizBonusEvent(
    val readingId: String,
    val bonusCookies: Int,
    val isReviewBonus: Boolean = false,
    val blockedByAntiClicker: Boolean = false,
    val weeklySealAwarded: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class QuizRewardComputation(
    val effortBase: Int,
    val accuracyCookies: Int,
    val masteryBonus: Int,
    val examPaceBonus: Int,
    val vocabularyBonus: Int,
    val firstBiteBonus: Int,
    val totalCookies: Int,
    val awardedFirstBite: Boolean,
    val consumedTopik3BonusSlot: Boolean,
    val passedAntiClickerGate: Boolean,
    val minReadingSeconds: Long
)

@Immutable
data class WeeklyRolloverResult(
    val weeklyCookies: Int,
    val weeklyValidArticlesCount: Int,
    val weeklySealClaimed: Boolean,
    val weeklyStreakCount: Int,
    val spareCarrotsCount: Int,
    val lastResetWeekId: String,
    val rolledOver: Boolean
)

object StudyProgressCalculator {

    const val WELCOME_BITE_COOKIES = 5
    const val WEEKLY_COOKIE_TARGET = 150
    const val WEEKLY_STAMP_TARGET = 3
    const val WEEKLY_STAMP_SEAL_BONUS = 5
    const val MAX_SPARE_CARROTS = 2
    const val WEEKS_PER_SPARE_CARROT = 2

    const val DAILY_STREAK_THRESHOLD_SECONDS = 300L
    const val CLOCK_ROLLBACK_TOLERANCE_MS = 300_000L

    const val MIN_READING_FLOOR_SECONDS = 90L
    const val MIN_READING_CEIL_SECONDS = 240L
    const val LONG_SESSION_BONUS_CAP_SECONDS = 1_200L

    const val FIRST_BITE_BONUS_COOKIES = 5
    const val MAX_TOPIK3_BONUSES_PER_DAY = 2

    const val REVIEW_BONUS_MIN_SECONDS = 20L
    const val REVIEW_BONUS_COOKIES = 3

    const val STAGE_4_GATE_MIN_ARTICLES = 3
    const val STAGE_5_GATE_MIN_ARTICLES = 5
    const val LEVEL_GATE_MIN_SCORE = 6
    const val GOLDEN_CARROT_STEP_COOKIES = 150

    fun isClockRolledBack(nowMillis: Long, maxObservedEpochMillis: Long): Boolean {
        return maxObservedEpochMillis > 0L && nowMillis < maxObservedEpochMillis - CLOCK_ROLLBACK_TOLERANCE_MS
    }

    /**
     * Anti-clicker minimum active reading duration:
     * `T_min = (0.20f * L + 20f).toLong().coerceIn(90L, 240L)`
     */
    fun minReadingSecondsForLength(passageLength: Int): Long {
        val safeLength = passageLength.coerceAtLeast(0)
        return (0.20f * safeLength + 20f).toLong()
            .coerceIn(MIN_READING_FLOOR_SECONDS, MIN_READING_CEIL_SECONDS)
    }

    /**
     * Exam pace upper bound (`T_fast`) for a passage of length `L`.
     */
    fun examPaceMaxSeconds(level: TopikLevel, passageLength: Int): Long {
        val safeLength = passageLength.coerceAtLeast(0)
        val base = when (level) {
            TopikLevel.LEVEL_3 -> 330f
            TopikLevel.LEVEL_4 -> 375f
            TopikLevel.LEVEL_5_6 -> 420f
        }
        return (base + 0.20f * safeLength).toLong()
    }

    fun goldenCarrotsForCookies(totalCookies: Int): Int {
        val stage5Start = RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST.startCookies
        return ((totalCookies.coerceAtLeast(0) - stage5Start).coerceAtLeast(0)) / GOLDEN_CARROT_STEP_COOKIES
    }

    fun stageForCookies(
        totalCookies: Int,
        completedLevel4PlusCount: Int = STAGE_4_GATE_MIN_ARTICLES,
        completedLevel56Count: Int = STAGE_5_GATE_MIN_ARTICLES
    ): RabbitGrowthStage {
        val safe = totalCookies.coerceAtLeast(0)
        return when {
            safe < RabbitGrowthStage.STAGE_1_PAPER_KIT.endCookies!! -> RabbitGrowthStage.STAGE_1_PAPER_KIT
            safe < RabbitGrowthStage.STAGE_2_INK_HOPPER.endCookies!! -> RabbitGrowthStage.STAGE_2_INK_HOPPER
            safe < RabbitGrowthStage.STAGE_3_PAGE_RUNNER.endCookies!! -> RabbitGrowthStage.STAGE_3_PAGE_RUNNER
            completedLevel4PlusCount < STAGE_4_GATE_MIN_ARTICLES -> RabbitGrowthStage.STAGE_3_PAGE_RUNNER
            safe < RabbitGrowthStage.STAGE_4_MARGIN_SAGE.endCookies!! -> RabbitGrowthStage.STAGE_4_MARGIN_SAGE
            completedLevel56Count < STAGE_5_GATE_MIN_ARTICLES -> RabbitGrowthStage.STAGE_4_MARGIN_SAGE
            else -> RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST
        }
    }

    /**
     * Pure ISO-week rollover evaluation with automatic Spare Carrot streak-freeze consumption.
     * Supports single-week and multi-week gaps cleanly.
     */
    fun evaluateWeeklyRollover(
        lastResetWeekId: String,
        currentWeekId: String,
        weeklyCookies: Int,
        weeklyValidArticlesCount: Int,
        weeklySealClaimed: Boolean,
        weeklyStreakCount: Int,
        spareCarrotsCount: Int
    ): WeeklyRolloverResult {
        val safeCookies = weeklyCookies.coerceAtLeast(0)
        val safeArticles = weeklyValidArticlesCount.coerceAtLeast(0)
        var streak = weeklyStreakCount.coerceAtLeast(0)
        var carrots = spareCarrotsCount.coerceAtLeast(0)

        if (lastResetWeekId.isEmpty() || lastResetWeekId == currentWeekId) {
            return WeeklyRolloverResult(
                weeklyCookies = safeCookies,
                weeklyValidArticlesCount = safeArticles,
                weeklySealClaimed = weeklySealClaimed,
                weeklyStreakCount = streak,
                spareCarrotsCount = carrots,
                lastResetWeekId = currentWeekId,
                rolledOver = false
            )
        }

        val elapsed = LocalDayUtil.isoWeeksBetween(lastResetWeekId, currentWeekId)
        if (elapsed != null && elapsed <= 0) {
            // Clock moved backward to an earlier week: do NOT wipe current progress or roll back streaks.
            return WeeklyRolloverResult(
                weeklyCookies = safeCookies,
                weeklyValidArticlesCount = safeArticles,
                weeklySealClaimed = weeklySealClaimed,
                weeklyStreakCount = streak,
                spareCarrotsCount = carrots,
                lastResetWeekId = lastResetWeekId,
                rolledOver = false
            )
        }

        val totalClosedWeeks = (elapsed ?: 1).coerceAtLeast(1)
        val missedWeeks = (if (weeklySealClaimed) 0 else 1) + (totalClosedWeeks - 1)
        if (streak > 0 && missedWeeks > 0) {
            if (carrots >= missedWeeks) {
                carrots -= missedWeeks
            } else {
                carrots = 0
                streak = 0
            }
        }

        return WeeklyRolloverResult(
            weeklyCookies = 0,
            weeklyValidArticlesCount = 0,
            weeklySealClaimed = false,
            weeklyStreakCount = streak,
            spareCarrotsCount = carrots,
            lastResetWeekId = currentWeekId,
            rolledOver = true
        )
    }

    fun calculate(
        snapshot: StudyStatsSnapshot,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        weeklyTarget: Int = WEEKLY_COOKIE_TARGET
    ): StudyProgressSummary {
        val safeCookies = snapshot.totalCookies.coerceAtLeast(0)
        val safeSeconds = snapshot.totalStudySeconds.coerceAtLeast(0L)
        val safeTarget = weeklyTarget.coerceAtLeast(1)
        val rolledBack = isClockRolledBack(nowMillis, snapshot.maxObservedEpochMillis)
        val effectiveNow = if (rolledBack) snapshot.maxObservedEpochMillis else nowMillis

        val currentWeekId = LocalDayUtil.studyIsoWeekId(effectiveNow, timeZone)
        val todayDate = LocalDayUtil.studyDayDateString(effectiveNow, timeZone)
        val yesterdayDate = LocalDayUtil.yesterdayStudyDayDateString(effectiveNow, timeZone)

        val rollover = evaluateWeeklyRollover(
            lastResetWeekId = snapshot.lastResetWeekId,
            currentWeekId = currentWeekId,
            weeklyCookies = snapshot.weeklyCookies,
            weeklyValidArticlesCount = snapshot.weeklyValidArticlesCount,
            weeklySealClaimed = snapshot.weeklySealClaimed,
            weeklyStreakCount = snapshot.weeklyStreakCount,
            spareCarrotsCount = snapshot.spareCarrotsCount
        )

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

        val l4Plus = snapshot.completedLevel4PlusCount.coerceAtLeast(0)
        val l56 = snapshot.completedLevel56Count.coerceAtLeast(0)

        val blockedByStage4Gate = safeCookies >= RabbitGrowthStage.STAGE_4_MARGIN_SAGE.startCookies &&
            l4Plus < STAGE_4_GATE_MIN_ARTICLES
        val blockedByStage5Gate = !blockedByStage4Gate &&
            safeCookies >= RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST.startCookies &&
            l56 < STAGE_5_GATE_MIN_ARTICLES

        val stage = stageForCookies(
            totalCookies = safeCookies,
            completedLevel4PlusCount = l4Plus,
            completedLevel56Count = l56
        )
        val end = stage.endCookies
        val stageProgress = when {
            blockedByStage4Gate || blockedByStage5Gate -> 1f
            end == null || end <= stage.startCookies -> 1f
            else -> ((safeCookies - stage.startCookies).toFloat() / (end - stage.startCookies).toFloat())
                .coerceIn(0f, 1f)
        }

        val isStageGated = blockedByStage4Gate || blockedByStage5Gate
        val nextGateLevel = when {
            blockedByStage4Gate -> StageGateLevel.TOPIK_4_PLUS
            blockedByStage5Gate -> StageGateLevel.TOPIK_5_6
            else -> null
        }
        val remainingGateArticles = when {
            blockedByStage4Gate -> (STAGE_4_GATE_MIN_ARTICLES - l4Plus).coerceAtLeast(0)
            blockedByStage5Gate -> (STAGE_5_GATE_MIN_ARTICLES - l56).coerceAtLeast(0)
            else -> 0
        }

        val weeklyProgress = (rollover.weeklyCookies.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
        val weeklyPercentage = (rollover.weeklyCookies * 100) / safeTarget
        val weeklyStatus = when {
            rollover.weeklyCookies >= safeTarget -> WeeklyGoalStatus.GOAL_REACHED
            rollover.weeklyCookies > 0 -> WeeklyGoalStatus.IN_PROGRESS
            else -> WeeklyGoalStatus.READY_TO_START
        }

        return StudyProgressSummary(
            totalCookies = safeCookies,
            totalStudySeconds = safeSeconds,
            weeklyCookies = rollover.weeklyCookies,
            weeklyTarget = safeTarget,
            weeklyProgress = weeklyProgress,
            weeklyPercentage = weeklyPercentage,
            weeklyStatus = weeklyStatus,
            articlesReadCount = snapshot.articlesReadCount.coerceAtLeast(0),
            currentStreakDays = effectiveCurrentStreak,
            bestStreakDays = effectiveBestStreak,
            todayActiveSeconds = effectiveTodayActiveSeconds,
            stage = stage,
            stageProgress = stageProgress,
            isStageGated = isStageGated,
            nextGateLevel = nextGateLevel,
            remainingGateArticles = remainingGateArticles,
            goldenCarrotsCount = goldenCarrotsForCookies(safeCookies),
            weeklyValidArticlesCount = rollover.weeklyValidArticlesCount,
            weeklySealClaimed = rollover.weeklySealClaimed,
            weeklyStreakCount = rollover.weeklyStreakCount,
            spareCarrotsCount = rollover.spareCarrotsCount
        )
    }

    /**
     * Golden Hybrid quiz reward formula (once per article when `sessionSeconds >= T_min`):
     * - Anti-clicker gate: `T_min = (0.20f * L + 20f).toLong().coerceIn(90L, 240L)`.
     * - Effort Base: TOPIK 3 = +3, TOPIK 4 = +5, TOPIK 5-6 = +7.
     * - Accuracy Cookies: TOPIK 3 = k*1, TOPIK 4 = k*2, TOPIK 5-6 = k*3.
     * - Mastery Bonus (omitted if `sessionSeconds > 1200L` or TOPIK 3 daily cap reached):
     *   - 8/10 -> +2 / +3 / +5
     *   - 9-10/10 -> +4 / +6 / +9
     * - Exam Pace Bonus (requires `correctCount >= 7`, `sessionSeconds <= T_fast`, `sessionSeconds <= 1200L`, and TOPIK 3 cap):
     *   - +2 / +4 / +6
     * - Vocabulary Engagement Bonus (`correctCount >= 5`): 1-2 words -> +1, 3+ words -> +2.
     * - First Bite of the Study Day: +5 (blocked if clock rollback detected).
     */
    fun calculateQuizReward(
        level: TopikLevel,
        correctCount: Int,
        totalQuestions: Int,
        sessionSeconds: Long,
        passageLength: Int = 0,
        wordsSavedForReading: Int = 0,
        isFirstBiteEligible: Boolean = false,
        topik3BonusesToday: Int = 0,
        isClockRolledBack: Boolean = false
    ): QuizRewardComputation {
        val safeSeconds = sessionSeconds.coerceAtLeast(0L)
        val tMin = minReadingSecondsForLength(passageLength)
        if (safeSeconds < tMin) {
            return QuizRewardComputation(
                effortBase = 0,
                accuracyCookies = 0,
                masteryBonus = 0,
                examPaceBonus = 0,
                vocabularyBonus = 0,
                firstBiteBonus = 0,
                totalCookies = 0,
                awardedFirstBite = false,
                consumedTopik3BonusSlot = false,
                passedAntiClickerGate = false,
                minReadingSeconds = tMin
            )
        }

        val safeCorrect = correctCount.coerceAtLeast(0).let {
            if (totalQuestions > 0) it.coerceAtMost(totalQuestions) else it
        }
        val effortBase = when (level) {
            TopikLevel.LEVEL_3 -> 3
            TopikLevel.LEVEL_4 -> 5
            TopikLevel.LEVEL_5_6 -> 7
        }
        val accuracyCookies = when (level) {
            TopikLevel.LEVEL_3 -> safeCorrect
            TopikLevel.LEVEL_4 -> safeCorrect * 2
            TopikLevel.LEVEL_5_6 -> safeCorrect * 3
        }

        val withinLongSessionCap = safeSeconds <= LONG_SESSION_BONUS_CAP_SECONDS
        val topik3AllowsBonus = level != TopikLevel.LEVEL_3 || topik3BonusesToday < MAX_TOPIK3_BONUSES_PER_DAY
        val canEarnPerformanceBonuses = withinLongSessionCap && topik3AllowsBonus

        val masteryBonus = if (!canEarnPerformanceBonuses) {
            0
        } else {
            when {
                safeCorrect >= 9 -> when (level) {
                    TopikLevel.LEVEL_3 -> 4
                    TopikLevel.LEVEL_4 -> 6
                    TopikLevel.LEVEL_5_6 -> 9
                }
                safeCorrect == 8 -> when (level) {
                    TopikLevel.LEVEL_3 -> 2
                    TopikLevel.LEVEL_4 -> 3
                    TopikLevel.LEVEL_5_6 -> 5
                }
                else -> 0
            }
        }

        val tFast = examPaceMaxSeconds(level, passageLength)
        val examPaceBonus = if (canEarnPerformanceBonuses && safeCorrect >= 7 && safeSeconds <= tFast) {
            when (level) {
                TopikLevel.LEVEL_3 -> 2
                TopikLevel.LEVEL_4 -> 4
                TopikLevel.LEVEL_5_6 -> 6
            }
        } else {
            0
        }

        val consumedTopik3Slot = level == TopikLevel.LEVEL_3 && (masteryBonus > 0 || examPaceBonus > 0)

        val safeWords = wordsSavedForReading.coerceAtLeast(0)
        val vocabularyBonus = when {
            safeCorrect < 5 || safeWords == 0 -> 0
            safeWords <= 2 -> 1
            else -> 2
        }

        val awardedFirstBite = isFirstBiteEligible && !isClockRolledBack
        val firstBiteBonus = if (awardedFirstBite) FIRST_BITE_BONUS_COOKIES else 0

        return QuizRewardComputation(
            effortBase = effortBase,
            accuracyCookies = accuracyCookies,
            masteryBonus = masteryBonus,
            examPaceBonus = examPaceBonus,
            vocabularyBonus = vocabularyBonus,
            firstBiteBonus = firstBiteBonus,
            totalCookies = effortBase + accuracyCookies + masteryBonus + examPaceBonus + vocabularyBonus + firstBiteBonus,
            awardedFirstBite = awardedFirstBite,
            consumedTopik3BonusSlot = consumedTopik3Slot,
            passedAntiClickerGate = true,
            minReadingSeconds = tMin
        )
    }

    private fun cookieNounForCount(count: Int, language: AppLanguage): String {
        val n = count.coerceAtLeast(0)
        return when (language) {
            AppLanguage.ENGLISH -> if (n == 1) "cookie" else "cookies"
            AppLanguage.RUSSIAN -> {
                val mod100 = n % 100
                val mod10 = n % 10
                when {
                    mod100 in 11..14 -> "печенек"
                    mod10 == 1 -> "печенька"
                    mod10 in 2..4 -> "печеньки"
                    else -> "печенек"
                }
            }
        }
    }

    fun formatStageCookieProgress(
        totalCookies: Int,
        stage: RabbitGrowthStage,
        language: AppLanguage,
        isStageGated: Boolean = false,
        nextGateLevel: StageGateLevel? = null
    ): String {
        val safe = totalCookies.coerceAtLeast(0)
        val end = stage.endCookies
        if (isStageGated || (end != null && safe > end)) {
            val gateLevel = nextGateLevel ?: when (stage) {
                RabbitGrowthStage.STAGE_4_MARGIN_SAGE -> StageGateLevel.TOPIK_5_6
                else -> StageGateLevel.TOPIK_4_PLUS
            }
            val gateTag = when (gateLevel) {
                StageGateLevel.TOPIK_4_PLUS -> "4급+"
                StageGateLevel.TOPIK_5_6 -> "5–6급"
            }
            return when (language) {
                AppLanguage.ENGLISH -> "$safe ${cookieNounForCount(safe, language)} · gate pending"
                AppLanguage.RUSSIAN -> "$safe печ. · нужен тест $gateTag"
            }
        }
        val targetCount = end ?: RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST.startCookies
        val target = end?.toString()
            ?: "${RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST.startCookies}+"
        return "$safe / $target ${cookieNounForCount(targetCount, language)}"
    }

    fun formatWeeklyCookieLabel(
        weeklyCookies: Int,
        language: AppLanguage,
        target: Int = WEEKLY_COOKIE_TARGET
    ): String {
        val safe = weeklyCookies.coerceAtLeast(0)
        return "$safe / $target ${cookieNounForCount(target, language)}"
    }

    fun formatQuizBonusBadge(bonusCookies: Int): String {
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
