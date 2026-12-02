package com.example.data.local

import androidx.room.withTransaction
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.VocabularyEntity
import com.example.data.remote.fallback.TopikSeedData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Seeds a single built-in TOPIK II Level 4 sample article into Room DB strictly once
 * on first app launch so all reading, quiz, highlight, calendar, and streak features work
 * offline without requiring network generation or an API key.
 */
class SampleArticleSeeder(
    private val database: TopikDatabase,
    private val dataStore: ApiKeyDataStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val seedMutex = Mutex()

    suspend fun seedIfNeeded(): Boolean = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            if (dataStore.isSampleSeeded()) {
                return@withLock false
            }

            val language = dataStore.getLanguage()
            val (readingWithQuestions, vocabularyList) = TopikSeedData.createSampleReadingWithQuestions(
                language = language,
                now = clock()
            )

            var insertedSample = false
            database.withTransaction {
                val insertedRowId = database.readingDao().insertReadingIfAbsent(
                    ReadingEntity.fromDomain(readingWithQuestions.reading)
                )
                if (insertedRowId != -1L) {
                    insertedSample = true
                    database.questionDao().insertQuestionsIfAbsent(
                        readingWithQuestions.questions.map { QuestionEntity.fromDomain(it) }
                    )
                    if (vocabularyList.isNotEmpty()) {
                        database.vocabularyDao().insertAllIfAbsent(
                            vocabularyList.map { VocabularyEntity.fromDomain(it) }
                        )
                    }
                }
            }

            dataStore.setSampleSeeded(true)
            insertedSample
        }
    }
}
