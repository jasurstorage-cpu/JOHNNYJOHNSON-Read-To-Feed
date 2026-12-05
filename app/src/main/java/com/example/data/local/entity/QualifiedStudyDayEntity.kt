package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tracks each local calendar date ("YYYY-MM-DD") on which the user accumulated
 * at least 5 minutes (300 active seconds) of study time.
 */
@Entity(tableName = "qualified_study_days")
data class QualifiedStudyDayEntity(
    @PrimaryKey
    @ColumnInfo(name = "date")
    val date: String
)
