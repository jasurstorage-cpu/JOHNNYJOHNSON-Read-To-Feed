package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.QuestionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {

    @Query("SELECT * FROM questions WHERE readingId = :readingId")
    fun getQuestionsByReadingId(readingId: String): Flow<List<QuestionEntity>>

    @Query("SELECT COUNT(*) FROM questions WHERE readingId = :readingId")
    suspend fun getQuestionCountForReadingOnce(readingId: String): Int

    @Query("SELECT * FROM questions WHERE type = :type")
    fun getQuestionsByType(type: String): Flow<List<QuestionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestion(question: QuestionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuestionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionsIfAbsent(questions: List<QuestionEntity>)

    @Query("UPDATE questions SET explanation = :explanation WHERE id = :questionId")
    suspend fun updateExplanation(questionId: String, explanation: String)

    @Query("DELETE FROM questions WHERE readingId = :readingId")
    suspend fun deleteQuestionsByReadingId(readingId: String)

    @Query("SELECT * FROM questions ORDER BY id ASC")
    suspend fun getAllQuestionsOnce(): List<QuestionEntity>

    @Query("DELETE FROM questions")
    suspend fun deleteAllQuestions()
}
