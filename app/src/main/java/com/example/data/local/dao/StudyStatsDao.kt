package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.StudyStatsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyStatsDao {

    @Query("SELECT COALESCE((SELECT totalStudySeconds FROM study_stats WHERE id = 1), 0)")
    fun observeTotalStudySeconds(): Flow<Long>

    @Query("SELECT COALESCE((SELECT totalStudySeconds FROM study_stats WHERE id = 1), 0)")
    suspend fun getTotalStudySeconds(): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: StudyStatsEntity)

    @Query("UPDATE study_stats SET totalStudySeconds = totalStudySeconds + :deltaSeconds, updatedAt = :updatedAt WHERE id = 1")
    suspend fun incrementStudySeconds(deltaSeconds: Long, updatedAt: Long)

    @Transaction
    suspend fun addStudySeconds(deltaSeconds: Long, updatedAt: Long = System.currentTimeMillis()) {
        if (deltaSeconds <= 0L) return
        insertIfAbsent(
            StudyStatsEntity(
                id = StudyStatsEntity.SINGLETON_ID,
                totalStudySeconds = 0L,
                updatedAt = updatedAt
            )
        )
        incrementStudySeconds(deltaSeconds = deltaSeconds, updatedAt = updatedAt)
    }
}
