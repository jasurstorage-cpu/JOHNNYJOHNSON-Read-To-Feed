package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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

    @Transaction
    suspend fun refreshStaleRollovers(
        currentWeekId: String,
        todayDate: String,
        yesterdayDate: String,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val existing = getStats() ?: return
        val weekRolledOver = existing.lastResetWeekId.isNotEmpty() &&
            existing.lastResetWeekId != currentWeekId
        val newWeeklyCookies = if (weekRolledOver) 0 else existing.weeklyCookies.coerceAtLeast(0)
        val newWeekId = if (weekRolledOver || existing.lastResetWeekId.isEmpty()) {
            currentWeekId
        } else {
            existing.lastResetWeekId
        }

        val dayRolledOver = existing.lastStreakDate.isNotEmpty() && existing.lastStreakDate != todayDate
        val newTodayActiveSeconds = if (dayRolledOver) 0L else existing.todayActiveSeconds.coerceAtLeast(0L)

        val streakBroken = existing.currentStreakDays > 0 &&
            existing.lastQualifiedStreakDate != todayDate &&
            existing.lastQualifiedStreakDate != yesterdayDate
        val newCurrentStreak = if (streakBroken) 0 else existing.currentStreakDays.coerceAtLeast(0)

        if (newWeeklyCookies != existing.weeklyCookies ||
            newWeekId != existing.lastResetWeekId ||
            newTodayActiveSeconds != existing.todayActiveSeconds ||
            newCurrentStreak != existing.currentStreakDays
        ) {
            upsert(
                existing.copy(
                    id = StudyStatsEntity.SINGLETON_ID,
                    weeklyCookies = newWeeklyCookies,
                    lastResetWeekId = newWeekId,
                    todayActiveSeconds = newTodayActiveSeconds,
                    currentStreakDays = newCurrentStreak,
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

        // Passive reading seconds track time and the 5-min daily streak only (no passive cookies).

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
                weeklyCookies = rolledWeeklyCookies,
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
        newFirstBiteDate: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val safeBonus = bonusCookies.coerceAtLeast(0)
        if (safeBonus == 0 && !incrementArticlesRead && newFirstBiteDate.isNullOrBlank()) return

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
                lastFirstBiteDate = newFirstBiteDate?.takeIf { it.isNotBlank() } ?: existing.lastFirstBiteDate,
                updatedAt = updatedAt
            )
        )
    }
}
