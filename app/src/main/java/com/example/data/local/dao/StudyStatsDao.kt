package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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
            lastResetWeekId = currentWeekId
        )

        // Check Monday ISO-week rollover BEFORE crediting newly earned cookies
        val rolledWeeklyCookies = if (
            existing.lastResetWeekId.isNotEmpty() &&
            existing.lastResetWeekId != currentWeekId
        ) {
            0
        } else {
            existing.weeklyCookies.coerceAtLeast(0)
        }

        val combinedPending = existing.pendingSeconds.coerceAtLeast(0L) + deltaSeconds
        val earnedCookies = (combinedPending / 60L).toInt()
        val remainingPending = combinedPending % 60L

        val sameStreakDay = existing.lastStreakDate == todayDate
        val newTodayActiveSeconds = (if (sameStreakDay) existing.todayActiveSeconds.coerceAtLeast(0L) else 0L) + deltaSeconds

        val alreadyQualifiedToday = existing.lastQualifiedStreakDate == todayDate
        val newCurrentStreak: Int
        val newLastQualifiedDate: String
        val newBestStreak: Int

        if (!alreadyQualifiedToday && newTodayActiveSeconds >= StudyProgressCalculator.DAILY_STREAK_THRESHOLD_SECONDS) {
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

        upsert(
            existing.copy(
                id = StudyStatsEntity.SINGLETON_ID,
                totalStudySeconds = existing.totalStudySeconds.coerceAtLeast(0L) + deltaSeconds,
                totalCookies = existing.totalCookies.coerceAtLeast(0) + earnedCookies,
                pendingSeconds = remainingPending,
                weeklyCookies = rolledWeeklyCookies + earnedCookies,
                currentStreakDays = newCurrentStreak,
                bestStreakDays = newBestStreak,
                todayActiveSeconds = newTodayActiveSeconds,
                lastStreakDate = todayDate,
                lastQualifiedStreakDate = newLastQualifiedDate,
                lastResetWeekId = currentWeekId,
                updatedAt = updatedAt
            )
        )
    }

    @Transaction
    suspend fun awardQuizBonusAndArticle(
        bonusCookies: Int,
        incrementArticlesRead: Boolean,
        currentWeekId: String,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val safeBonus = bonusCookies.coerceAtLeast(0)
        if (safeBonus == 0 && !incrementArticlesRead) return

        val existing = getStats() ?: StudyStatsEntity(
            id = StudyStatsEntity.SINGLETON_ID,
            lastResetWeekId = currentWeekId
        )

        // Check Monday ISO-week rollover BEFORE crediting newly earned bonus cookies
        val rolledWeeklyCookies = if (
            existing.lastResetWeekId.isNotEmpty() &&
            existing.lastResetWeekId != currentWeekId
        ) {
            0
        } else {
            existing.weeklyCookies.coerceAtLeast(0)
        }

        upsert(
            existing.copy(
                id = StudyStatsEntity.SINGLETON_ID,
                totalCookies = existing.totalCookies.coerceAtLeast(0) + safeBonus,
                weeklyCookies = rolledWeeklyCookies + safeBonus,
                articlesReadCount = existing.articlesReadCount.coerceAtLeast(0) + if (incrementArticlesRead) 1 else 0,
                lastResetWeekId = currentWeekId,
                updatedAt = updatedAt
            )
        )
    }
}
