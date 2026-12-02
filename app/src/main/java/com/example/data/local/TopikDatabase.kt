package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.data.local.converter.RoomTypeConverters
import com.example.data.local.dao.QuestionDao
import com.example.data.local.dao.ReadingDao
import com.example.data.local.dao.UserProgressDao
import com.example.data.local.dao.VocabularyDao
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.local.entity.VocabularyEntity

@Database(
    entities = [
        ReadingEntity::class,
        QuestionEntity::class,
        VocabularyEntity::class,
        UserProgressEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(RoomTypeConverters::class)
abstract class TopikDatabase : RoomDatabase() {

    abstract fun readingDao(): ReadingDao
    abstract fun questionDao(): QuestionDao
    abstract fun vocabularyDao(): VocabularyDao
    abstract fun userProgressDao(): UserProgressDao

    companion object {
        @Volatile
        private var INSTANCE: TopikDatabase? = null

        fun getInstance(context: Context): TopikDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TopikDatabase::class.java,
                    "topik_database.db"
                )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
                .also { INSTANCE = it }
            }
        }
    }
}
