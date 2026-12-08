package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.StudyStatsSnapshot

@Entity(tableName = "study_stats")
data class StudyStatsEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,

    @ColumnInfo(name = "totalStudySeconds")
    val totalStudySeconds: Long = 0L,

    @ColumnInfo(name = "totalCookies", defaultValue = "0")
    val totalCookies: Int = 0,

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

    @ColumnInfo(name = "updatedAt")
    val updatedAt: Long = 0L
) {
    fun toDomain(): StudyStatsSnapshot = StudyStatsSnapshot(
        totalCookies = totalCookies,
        totalStudySeconds = totalStudySeconds,
        pendingSeconds = pendingSeconds,
        weeklyCookies = weeklyCookies,
        articlesReadCount = articlesReadCount,
        currentStreakDays = currentStreakDays,
        bestStreakDays = bestStreakDays,
        todayActiveSeconds = todayActiveSeconds,
        lastStreakDate = lastStreakDate,
        lastQualifiedStreakDate = lastQualifiedStreakDate,
        lastResetWeekId = lastResetWeekId,
        lastFirstBiteDate = lastFirstBiteDate
    )

    companion object {
        const val SINGLETON_ID = 1
    }
}
