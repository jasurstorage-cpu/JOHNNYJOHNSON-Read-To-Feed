package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.UserProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProgressDao {

    @Query("SELECT * FROM user_progress WHERE readingId = :readingId LIMIT 1")
    fun getProgressByReadingId(readingId: String): Flow<UserProgressEntity?>

    @Query("SELECT * FROM user_progress ORDER BY completedAt DESC")
    fun getAllProgress(): Flow<List<UserProgressEntity>>

    @Query("SELECT completedAt FROM user_progress ORDER BY completedAt DESC")
    fun getRecentCompletedTimestamps(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateProgress(progress: UserProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllProgress(items: List<UserProgressEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllProgressIfAbsent(items: List<UserProgressEntity>)

    @Query("DELETE FROM user_progress WHERE readingId = :readingId")
    suspend fun deleteProgressByReadingId(readingId: String)

    @Query("SELECT * FROM user_progress ORDER BY completedAt ASC")
    suspend fun getAllProgressOnce(): List<UserProgressEntity>

    @Query("SELECT COUNT(*) FROM user_progress WHERE completedAt >= :startMillis AND completedAt < :endMillisExclusive")
    suspend fun countCompletedInRange(startMillis: Long, endMillisExclusive: Long): Int

    @Query("DELETE FROM user_progress")
    suspend fun deleteAllProgress()
}
