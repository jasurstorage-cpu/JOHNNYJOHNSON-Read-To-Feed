package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.ImportedBackupEntity
import com.example.data.local.entity.QualifiedStudyDayEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.domain.model.StudyProgressCalculator
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyStatsDao {

    @Query("SELECT * FROM study_stats WHERE id = 1 LIMIT 1")
    fun observeStats(): Flow<StudyStatsEntity?>

    @Query("SELECT * FROM study_stats WHERE id = 1 LIMIT 1")
    suspend fun getStats(): StudyStatsEntity?

    @Query("SELECT COALESCE((SELECT totalStudySeconds FROM study_stats WHERE id = 1), 0)")
    fun observeTotalStudySeconds(): Flow<Long>

    @Query("SELECT COALESCE((SELECT totalStudySeconds FROM study_stats WHERE id = 1), 0)")
    suspend fun getTotalStudySeconds(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StudyStatsEntity)

    @Query("DELETE FROM study_stats")
    suspend fun deleteAllStats()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQualifiedDay(day: QualifiedStudyDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQualifiedDays(days: List<QualifiedStudyDayEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQualifiedDaysIfAbsent(days: List<QualifiedStudyDayEntity>)

    @Query("SELECT date FROM qualified_study_days ORDER BY date ASC")
    fun observeQualifiedDates(): Flow<List<String>>

    @Query("SELECT date FROM qualified_study_days ORDER BY date ASC")
    suspend fun getAllQualifiedDatesOnce(): List<String>

    @Query("DELETE FROM qualified_study_days")
    suspend fun deleteAllQualifiedDates()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportedBackupIfAbsent(entry: ImportedBackupEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM imported_backups WHERE backupKey = :backupKey)")
    suspend fun isBackupImported(backupKey: String): Boolean

    @Query("DELETE FROM imported_backups")
    suspend fun deleteAllImportedBackups()

    @Transaction
    suspend fun ensureInitialized(
        currentWeekId: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (getStats() != null) return
        upsert(
            StudyStatsEntity(
                id = StudyStatsEntity.SINGLETON_ID,
                totalCookies = StudyProgressCalculator.WELCOME_BITE_COOKIES,
                weeklyCookies = 0,
                lastResetWeekId = currentWeekId,
                maxObservedEpochMillis = nowMillis,
                updatedAt = nowMillis
            )
        )
    }

    @Transaction
    suspend fun refreshStaleRollovers(
        currentWeekId: String,
        todayDate: String,
        yesterdayDate: String,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val existing = getStats() ?: return
        if (StudyProgressCalculator.isClockRolledBack(updatedAt, existing.maxObservedEpochMillis)) {
            // Clock moved backward: freeze rollovers and streak resets until real time catches up.
            return
        }

        val rollover = StudyProgressCalculator.evaluateWeeklyRollover(
            lastResetWeekId = existing.lastResetWeekId,
            currentWeekId = currentWeekId,
            weeklyCookies = existing.weeklyCookies,
            weeklyValidArticlesCount = existing.weeklyValidArticlesCount,
            weeklySealClaimed = existing.weeklySealClaimed,
            weeklyStreakCount = existing.weeklyStreakCount,
            spareCarrotsCount = existing.spareCarrotsCount
        )

        val dayRolledOver = existing.lastStreakDate.isNotEmpty() && existing.lastStreakDate != todayDate
        val newTodayActiveSeconds = if (dayRolledOver) 0L else existing.todayActiveSeconds.coerceAtLeast(0L)

        val streakBroken = existing.currentStreakDays > 0 &&
            existing.lastQualifiedStreakDate != todayDate &&
            existing.lastQualifiedStreakDate != yesterdayDate
        val newCurrentStreak = if (streakBroken) 0 else existing.currentStreakDays.coerceAtLeast(0)

        val newTopik3BonusesToday = if (existing.lastTopik3BonusDate == todayDate) {
            existing.topik3BonusesToday.coerceAtLeast(0)
        } else {
            0
        }
        val newMaxObserved = maxOf(existing.maxObservedEpochMillis, updatedAt)

        if (rollover.weeklyCookies != existing.weeklyCookies ||
            rollover.weeklyValidArticlesCount != existing.weeklyValidArticlesCount ||
            rollover.weeklySealClaimed != existing.weeklySealClaimed ||
            rollover.weeklyStreakCount != existing.weeklyStreakCount ||
            rollover.spareCarrotsCount != existing.spareCarrotsCount ||
            rollover.lastResetWeekId != existing.lastResetWeekId ||
            newTodayActiveSeconds != existing.todayActiveSeconds ||
            newCurrentStreak != existing.currentStreakDays ||
            newTopik3BonusesToday != existing.topik3BonusesToday ||
            newMaxObserved > existing.maxObservedEpochMillis
        ) {
            upsert(
                existing.copy(
                    id = StudyStatsEntity.SINGLETON_ID,
                    weeklyCookies = rollover.weeklyCookies,
                    weeklyValidArticlesCount = rollover.weeklyValidArticlesCount,
                    weeklySealClaimed = rollover.weeklySealClaimed,
                    weeklyStreakCount = rollover.weeklyStreakCount,
                    spareCarrotsCount = rollover.spareCarrotsCount,
                    lastResetWeekId = rollover.lastResetWeekId,
                    todayActiveSeconds = newTodayActiveSeconds,
                    currentStreakDays = newCurrentStreak,
                    topik3BonusesToday = newTopik3BonusesToday,
                    maxObservedEpochMillis = newMaxObserved,
                    updatedAt = updatedAt
                )
            )
        }
    }

    @Transaction
    suspend fun addStudySeconds(
        deltaSeconds: Long,
        currentWeekId: String,
        todayDate: String,
        yesterdayDate: String,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        if (deltaSeconds <= 0L) return
        val existing = getStats() ?: StudyStatsEntity(
            id = StudyStatsEntity.SINGLETON_ID,
            totalCookies = StudyProgressCalculator.WELCOME_BITE_COOKIES,
            lastResetWeekId = currentWeekId,
            maxObservedEpochMillis = updatedAt
        )

        val rolledBack = StudyProgressCalculator.isClockRolledBack(updatedAt, existing.maxObservedEpochMillis)
        if (rolledBack) {
            // Still record monotonic active study duration, but block streak advancement and week rollover.
            upsert(
                existing.copy(
                    id = StudyStatsEntity.SINGLETON_ID,
                    totalStudySeconds = existing.totalStudySeconds.coerceAtLeast(0L) + deltaSeconds,
                    updatedAt = updatedAt
                )
            )
            return
        }

        val rollover = StudyProgressCalculator.evaluateWeeklyRollover(
            lastResetWeekId = existing.lastResetWeekId,
            currentWeekId = currentWeekId,
            weeklyCookies = existing.weeklyCookies,
            weeklyValidArticlesCount = existing.weeklyValidArticlesCount,
            weeklySealClaimed = existing.weeklySealClaimed,
            weeklyStreakCount = existing.weeklyStreakCount,
            spareCarrotsCount = existing.spareCarrotsCount
        )

        // Passive reading seconds track time and the 5-min daily streak only (0 passive cookies).
        val sameStreakDay = existing.lastStreakDate == todayDate
        val newTodayActiveSeconds = (if (sameStreakDay) existing.todayActiveSeconds.coerceAtLeast(0L) else 0L) + deltaSeconds

        val alreadyQualifiedToday = existing.lastQualifiedStreakDate == todayDate
        val qualifiedNow = newTodayActiveSeconds >= StudyProgressCalculator.DAILY_STREAK_THRESHOLD_SECONDS
        val newCurrentStreak: Int
        val newLastQualifiedDate: String
        val newBestStreak: Int

        if (!alreadyQualifiedToday && qualifiedNow) {
            newCurrentStreak = if (existing.lastQualifiedStreakDate == yesterdayDate) {
                existing.currentStreakDays.coerceAtLeast(0) + 1
            } else {
                1
            }
            newLastQualifiedDate = todayDate
            newBestStreak = maxOf(existing.bestStreakDays.coerceAtLeast(0), newCurrentStreak)
        } else if (alreadyQualifiedToday || existing.lastQualifiedStreakDate == yesterdayDate) {
            newCurrentStreak = existing.currentStreakDays.coerceAtLeast(0)
            newLastQualifiedDate = existing.lastQualifiedStreakDate
            newBestStreak = maxOf(existing.bestStreakDays.coerceAtLeast(0), newCurrentStreak)
        } else {
            newCurrentStreak = 0
            newLastQualifiedDate = existing.lastQualifiedStreakDate
            newBestStreak = existing.bestStreakDays.coerceAtLeast(0)
        }

        if (alreadyQualifiedToday || qualifiedNow) {
            insertQualifiedDay(QualifiedStudyDayEntity(date = todayDate))
        }

        upsert(
            existing.copy(
                id = StudyStatsEntity.SINGLETON_ID,
                totalStudySeconds = existing.totalStudySeconds.coerceAtLeast(0L) + deltaSeconds,
                totalCookies = existing.totalCookies.coerceAtLeast(0),
                weeklyCookies = rollover.weeklyCookies,
                weeklyValidArticlesCount = rollover.weeklyValidArticlesCount,
                weeklySealClaimed = rollover.weeklySealClaimed,
                weeklyStreakCount = rollover.weeklyStreakCount,
                spareCarrotsCount = rollover.spareCarrotsCount,
                currentStreakDays = newCurrentStreak,
                bestStreakDays = newBestStreak,
                todayActiveSeconds = newTodayActiveSeconds,
                lastStreakDate = todayDate,
                lastQualifiedStreakDate = newLastQualifiedDate,
                lastResetWeekId = rollover.lastResetWeekId,
                maxObservedEpochMillis = maxOf(existing.maxObservedEpochMillis, updatedAt),
                updatedAt = updatedAt
            )
        )
    }

    /**
     * Atomically credits quiz/review cookies, articlesReadCount, First Bite date, TOPIK 3 daily
     * bonus counter, level-gate counters, and weekly 3-article reading stamp (+5 seal bonus &
     * Spare Carrot streak protection). Returns `true` if this call awarded the weekly +5 seal.
     */
    @Transaction
    suspend fun awardQuizBonusAndArticle(
        bonusCookies: Int,
        incrementArticlesRead: Boolean,
        currentWeekId: String,
        newFirstBiteDate: String? = null,
        incrementTopik3BonusDate: String? = null,
        recordValidWeeklyArticle: Boolean = false,
        incrementLevel4Plus: Boolean = false,
        incrementLevel56: Boolean = false,
        isClockRolledBack: Boolean = false,
        updatedAt: Long = System.currentTimeMillis()
    ): Boolean {
        val safeBonus = bonusCookies.coerceAtLeast(0)
        if (safeBonus == 0 &&
            !incrementArticlesRead &&
            newFirstBiteDate.isNullOrBlank() &&
            incrementTopik3BonusDate.isNullOrBlank() &&
            !recordValidWeeklyArticle &&
            !incrementLevel4Plus &&
            !incrementLevel56
        ) {
            return false
        }

        val existing = getStats() ?: StudyStatsEntity(
            id = StudyStatsEntity.SINGLETON_ID,
            totalCookies = StudyProgressCalculator.WELCOME_BITE_COOKIES,
            lastResetWeekId = currentWeekId,
            maxObservedEpochMillis = updatedAt
        )

        val effectiveRolledBack = isClockRolledBack ||
            StudyProgressCalculator.isClockRolledBack(updatedAt, existing.maxObservedEpochMillis)

        var newWeeklyCookies: Int
        var newWeeklyValidArticles: Int
        var newWeeklySealClaimed: Boolean
        var newWeeklyStreakCount: Int
        var newSpareCarrotsCount: Int
        var newLastResetWeekId: String
        var weeklySealAwarded = false

        val hasEventSpareCarrot = isBackupImported(NEW_YEAR_2026_SPARE_CARROT_KEY)
        val maxCarrotsCap = StudyProgressCalculator.MAX_SPARE_CARROTS + if (hasEventSpareCarrot) 1 else 0

        if (effectiveRolledBack) {
            newWeeklyCookies = existing.weeklyCookies.coerceAtLeast(0)
            newWeeklyValidArticles = existing.weeklyValidArticlesCount.coerceAtLeast(0)
            newWeeklySealClaimed = existing.weeklySealClaimed
            newWeeklyStreakCount = existing.weeklyStreakCount.coerceAtLeast(0)
            newSpareCarrotsCount = existing.spareCarrotsCount.coerceAtLeast(0)
            newLastResetWeekId = existing.lastResetWeekId.ifEmpty { currentWeekId }
        } else {
            val rollover = StudyProgressCalculator.evaluateWeeklyRollover(
                lastResetWeekId = existing.lastResetWeekId,
                currentWeekId = currentWeekId,
                weeklyCookies = existing.weeklyCookies,
                weeklyValidArticlesCount = existing.weeklyValidArticlesCount,
                weeklySealClaimed = existing.weeklySealClaimed,
                weeklyStreakCount = existing.weeklyStreakCount,
                spareCarrotsCount = existing.spareCarrotsCount
            )
            newWeeklyCookies = rollover.weeklyCookies + safeBonus
            newWeeklyValidArticles = rollover.weeklyValidArticlesCount + if (recordValidWeeklyArticle) 1 else 0
            newWeeklySealClaimed = rollover.weeklySealClaimed
            newWeeklyStreakCount = rollover.weeklyStreakCount
            newSpareCarrotsCount = rollover.spareCarrotsCount
            newLastResetWeekId = rollover.lastResetWeekId

            if (recordValidWeeklyArticle &&
                !newWeeklySealClaimed &&
                newWeeklyValidArticles >= StudyProgressCalculator.WEEKLY_STAMP_TARGET
            ) {
                newWeeklySealClaimed = true
                weeklySealAwarded = true
                newWeeklyCookies += StudyProgressCalculator.WEEKLY_STAMP_SEAL_BONUS
                newWeeklyStreakCount += 1
                if (newWeeklyStreakCount % StudyProgressCalculator.WEEKS_PER_SPARE_CARROT == 0) {
                    newSpareCarrotsCount = (newSpareCarrotsCount + 1)
                        .coerceAtMost(maxCarrotsCap)
                }
            }
        }

        val sealBonus = if (weeklySealAwarded) StudyProgressCalculator.WEEKLY_STAMP_SEAL_BONUS else 0

        val newTopik3Count: Int
        val newTopik3Date: String
        if (!effectiveRolledBack && !incrementTopik3BonusDate.isNullOrBlank()) {
            newTopik3Count = if (existing.lastTopik3BonusDate == incrementTopik3BonusDate) {
                existing.topik3BonusesToday.coerceAtLeast(0) + 1
            } else {
                1
            }
            newTopik3Date = incrementTopik3BonusDate
        } else {
            newTopik3Count = existing.topik3BonusesToday.coerceAtLeast(0)
            newTopik3Date = existing.lastTopik3BonusDate
        }

        val resolvedFirstBiteDate = if (!effectiveRolledBack && !newFirstBiteDate.isNullOrBlank()) {
            newFirstBiteDate
        } else {
            existing.lastFirstBiteDate
        }

        upsert(
            existing.copy(
                id = StudyStatsEntity.SINGLETON_ID,
                totalCookies = existing.totalCookies.coerceAtLeast(0) + safeBonus + sealBonus,
                weeklyCookies = newWeeklyCookies,
                articlesReadCount = existing.articlesReadCount.coerceAtLeast(0) + if (incrementArticlesRead) 1 else 0,
                lastResetWeekId = newLastResetWeekId,
                lastFirstBiteDate = resolvedFirstBiteDate,
                maxObservedEpochMillis = if (effectiveRolledBack) {
                    existing.maxObservedEpochMillis
                } else {
                    maxOf(existing.maxObservedEpochMillis, updatedAt)
                },
                topik3BonusesToday = newTopik3Count,
                lastTopik3BonusDate = newTopik3Date,
                weeklyValidArticlesCount = newWeeklyValidArticles,
                weeklySealClaimed = newWeeklySealClaimed,
                weeklyStreakCount = newWeeklyStreakCount,
                spareCarrotsCount = newSpareCarrotsCount,
                completedLevel4PlusCount = existing.completedLevel4PlusCount.coerceAtLeast(0) +
                    if (incrementLevel4Plus) 1 else 0,
                completedLevel56Count = existing.completedLevel56Count.coerceAtLeast(0) +
                    if (incrementLevel56) 1 else 0,
                updatedAt = updatedAt
            )
        )
        return weeklySealAwarded
    }

    @Transaction
    suspend fun awardSpareCarrot(
        delta: Int = 1,
        currentWeekId: String = "",
        updatedAt: Long = System.currentTimeMillis(),
        idempotencyKey: String? = null
    ) {
        if (delta <= 0) return
        if (!idempotencyKey.isNullOrBlank()) {
            val inserted = insertImportedBackupIfAbsent(
                ImportedBackupEntity(
                    backupKey = idempotencyKey,
                    importedAt = updatedAt
                )
            )
            if (inserted == -1L) return
        }
        val existing = getStats() ?: StudyStatsEntity(
            id = StudyStatsEntity.SINGLETON_ID,
            totalCookies = StudyProgressCalculator.WELCOME_BITE_COOKIES,
            lastResetWeekId = currentWeekId,
            maxObservedEpochMillis = updatedAt
        )
        val hasEventSpareCarrot = idempotencyKey == NEW_YEAR_2026_SPARE_CARROT_KEY ||
            isBackupImported(NEW_YEAR_2026_SPARE_CARROT_KEY)
        val effectiveCap = StudyProgressCalculator.MAX_SPARE_CARROTS + if (hasEventSpareCarrot) 1 else 0
        upsert(
            existing.copy(
                id = StudyStatsEntity.SINGLETON_ID,
                spareCarrotsCount = (existing.spareCarrotsCount.coerceAtLeast(0) + delta)
                    .coerceAtMost(effectiveCap),
                updatedAt = updatedAt
            )
        )
    }

    companion object {
        const val NEW_YEAR_2026_SPARE_CARROT_KEY = "system_reward:ny_2026_spare_carrot"
    }
}
