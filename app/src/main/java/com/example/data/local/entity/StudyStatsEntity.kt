package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.StudyProgressCalculator
import com.example.domain.model.StudyStatsSnapshot

@Entity(tableName = "study_stats")
data class StudyStatsEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,

    @ColumnInfo(name = "totalStudySeconds")
    val totalStudySeconds: Long = 0L,

    @ColumnInfo(name = "totalCookies", defaultValue = "0")
    val totalCookies: Int = StudyProgressCalculator.WELCOME_BITE_COOKIES,

    @ColumnInfo(name = "pendingSeconds", defaultValue = "0")
    val pendingSeconds: Long = 0L,

    @ColumnInfo(name = "weeklyCookies", defaultValue = "0")
    val weeklyCookies: Int = 0,

    @ColumnInfo(name = "articlesReadCount", defaultValue = "0")
    val articlesReadCount: Int = 0,

    @ColumnInfo(name = "currentStreakDays", defaultValue = "0")
    val currentStreakDays: Int = 0,

    @ColumnInfo(name = "bestStreakDays", defaultValue = "0")
    val bestStreakDays: Int = 0,

    @ColumnInfo(name = "todayActiveSeconds", defaultValue = "0")
    val todayActiveSeconds: Long = 0L,

    @ColumnInfo(name = "lastStreakDate", defaultValue = "''")
    val lastStreakDate: String = "",

    @ColumnInfo(name = "lastQualifiedStreakDate", defaultValue = "''")
    val lastQualifiedStreakDate: String = "",

    @ColumnInfo(name = "lastResetWeekId", defaultValue = "''")
    val lastResetWeekId: String = "",

    @ColumnInfo(name = "lastFirstBiteDate", defaultValue = "''")
    val lastFirstBiteDate: String = "",

    @ColumnInfo(name = "maxObservedEpochMillis", defaultValue = "0")
    val maxObservedEpochMillis: Long = 0L,

    @ColumnInfo(name = "topik3BonusesToday", defaultValue = "0")
    val topik3BonusesToday: Int = 0,

    @ColumnInfo(name = "lastTopik3BonusDate", defaultValue = "''")
    val lastTopik3BonusDate: String = "",

    @ColumnInfo(name = "weeklyValidArticlesCount", defaultValue = "0")
    val weeklyValidArticlesCount: Int = 0,

    @ColumnInfo(name = "weeklySealClaimed", defaultValue = "0")
    val weeklySealClaimed: Boolean = false,

    @ColumnInfo(name = "weeklyStreakCount", defaultValue = "0")
    val weeklyStreakCount: Int = 0,

    @ColumnInfo(name = "spareCarrotsCount", defaultValue = "0")
    val spareCarrotsCount: Int = 0,

    @ColumnInfo(name = "completedLevel4PlusCount", defaultValue = "0")
    val completedLevel4PlusCount: Int = 0,

    @ColumnInfo(name = "completedLevel56Count", defaultValue = "0")
    val completedLevel56Count: Int = 0,

    @ColumnInfo(name = "updatedAt")
    val updatedAt: Long = 0L
) {
    fun toDomain(): StudyStatsSnapshot = StudyStatsSnapshot(
        totalCookies = totalCookies,
        totalStudySeconds = totalStudySeconds,
        weeklyCookies = weeklyCookies,
        articlesReadCount = articlesReadCount,
        currentStreakDays = currentStreakDays,
        bestStreakDays = bestStreakDays,
        todayActiveSeconds = todayActiveSeconds,
        lastStreakDate = lastStreakDate,
        lastQualifiedStreakDate = lastQualifiedStreakDate,
        lastResetWeekId = lastResetWeekId,
        lastFirstBiteDate = lastFirstBiteDate,
        maxObservedEpochMillis = maxObservedEpochMillis,
        topik3BonusesToday = topik3BonusesToday,
        lastTopik3BonusDate = lastTopik3BonusDate,
        weeklyValidArticlesCount = weeklyValidArticlesCount,
        weeklySealClaimed = weeklySealClaimed,
        weeklyStreakCount = weeklyStreakCount,
        spareCarrotsCount = spareCarrotsCount,
        completedLevel4PlusCount = completedLevel4PlusCount,
        completedLevel56Count = completedLevel56Count
    )

    companion object {
        const val SINGLETON_ID = 1
    }
}
