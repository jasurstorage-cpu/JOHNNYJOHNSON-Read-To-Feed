package com.example.data.repository

import com.example.data.local.dao.VocabularyDao
import com.example.data.local.entity.VocabularyEntity
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import com.example.domain.repository.VocabularyFilter
import com.example.domain.repository.VocabularyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Offline-first implementation of [VocabularyRepository].
 * Provides reactive access and updates across the 3 independent status dimensions.
 */
class VocabularyRepositoryImpl(
    private val vocabularyDao: VocabularyDao
) : VocabularyRepository {

    override fun getVocabulary(filter: VocabularyFilter): Flow<List<Vocabulary>> {
        if (filter.sourceReadingId == VocabularyRepository.UNLINKED_GROUP_ID &&
            filter.searchQuery.isBlank() &&
            filter.translationStatus == null &&
            filter.learningStatus == null &&
            filter.exportStatus == null
        ) {
            return vocabularyDao.getUnlinkedVocabularyAll().map { entities ->
                entities.map { it.toDomain() }
            }
        }
        return vocabularyDao.getVocabularyFiltered(
            query = escapeSqlLikeQuery(filter.searchQuery),
            translationStatus = filter.translationStatus?.name,
            learningStatus = filter.learningStatus?.name,
            exportStatus = filter.exportStatus?.name,
            sourceReadingId = filter.sourceReadingId
        ).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getVocabularyForReading(readingId: String, limit: Int): Flow<List<Vocabulary>> {
        val sourceFlow = if (readingId == VocabularyRepository.UNLINKED_GROUP_ID) {
            vocabularyDao.getUnlinkedVocabularyPaged(limit)
        } else {
            vocabularyDao.getVocabularyForReadingPaged(readingId, limit)
        }
        return sourceFlow.map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getVocabularyCountForReading(readingId: String): Flow<Int> {
        return if (readingId == VocabularyRepository.UNLINKED_GROUP_ID) {
            vocabularyDao.getUnlinkedVocabularyCount()
        } else {
            vocabularyDao.getVocabularyCountForReading(readingId)
        }
    }

    override fun searchVocabulary(query: String): Flow<List<Vocabulary>> {
        return vocabularyDao.searchVocabulary(escapeSqlLikeQuery(query)).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getPendingExportVocabulary(): Flow<List<Vocabulary>> {
        return vocabularyDao.getPendingExportVocabulary().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun updateLearningStatus(id: String, status: LearningStatus) {
        vocabularyDao.updateLearningStatus(id, status.name)
    }

    override suspend fun updateExportStatus(id: String, status: ExportStatus) {
        vocabularyDao.updateExportStatus(id, status.name)
    }

    override suspend fun updateExportStatusBatch(ids: List<String>, status: ExportStatus) {
        if (ids.isEmpty()) return
        val updatedAt = System.currentTimeMillis()
        ids.distinct().chunked(EXPORT_BATCH_CHUNK_SIZE).forEach { chunk ->
            vocabularyDao.updateExportStatusBatch(chunk, status.name, updatedAt)
        }
    }

    override suspend fun updateTranslation(
        id: String,
        translation: String,
        transcription: String,
        status: TranslationStatus,
        word: String,
        example: String
    ) {
        vocabularyDao.updateTranslation(
            id = id,
            translation = translation.trim(),
            transcription = transcription.trim(),
            status = status.name,
            word = word.trim(),
            example = example.trim()
        )
    }

    override suspend fun updateMeaning(
        id: String,
        translation: String,
        status: TranslationStatus
    ) {
        vocabularyDao.updateMeaning(
            id = id,
            translation = translation.trim(),
            status = status.name
        )
    }

    override suspend fun updateWordAndMeaning(
        id: String,
        word: String,
        translation: String,
        status: TranslationStatus
    ) {
        vocabularyDao.updateWordAndMeaning(
            id = id,
            word = word.trim(),
            translation = translation.trim(),
            status = status.name
        )
    }

    override suspend fun existsForReading(readingId: String, word: String): Boolean {
        val clean = word.trim()
        if (readingId.isBlank() || clean.isBlank()) return false
        return vocabularyDao.existsForReading(readingId, clean)
    }

    override suspend fun saveVocabulary(vocabulary: Vocabulary) {
        vocabularyDao.insertVocabulary(VocabularyEntity.fromDomain(vocabulary))
    }

    override suspend fun saveAll(items: List<Vocabulary>) {
        if (items.isNotEmpty()) {
            vocabularyDao.insertAll(items.map { VocabularyEntity.fromDomain(it) })
        }
    }

    override suspend fun deleteVocabulary(id: String) {
        vocabularyDao.deleteVocabularyById(id)
    }

    private companion object {
        const val EXPORT_BATCH_CHUNK_SIZE = 500

        fun escapeSqlLikeQuery(rawQuery: String): String {
            val trimmed = rawQuery.trim()
            if (trimmed.isEmpty()) return ""
            return buildString(trimmed.length + 4) {
                for (ch in trimmed) {
                    when (ch) {
                        '\\', '%', '_' -> {
                            append('\\')
                            append(ch)
                        }
                        else -> append(ch)
                    }
                }
            }
        }
    }
}
