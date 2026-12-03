package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "study_stats")
data class StudyStatsEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,

    @ColumnInfo(name = "totalStudySeconds")
    val totalStudySeconds: Long = 0L,

    @ColumnInfo(name = "updatedAt")
    val updatedAt: Long = 0L
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
