package com.example.data.exam

import android.content.Context
import com.example.domain.model.ExamAttempt
import com.example.domain.model.ExamDocument
import com.example.domain.model.ExamDraft
import com.example.domain.model.ExamManifest
import com.example.domain.model.ExamManifestEntry
import com.example.domain.model.ExamMode
import com.example.domain.model.ExamPersistenceState
import com.example.domain.model.ExamSubtypeStat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ExamRepository(
    private val readAssetText: (String) -> String,
    private val stateFile: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val writeMutex = Mutex()
    private val loadStateMutex = Mutex()

    @Volatile
    private var cachedManifest: ExamManifest? = null
    private val examCache = ConcurrentHashMap<String, ExamDocument>()

    @Volatile
    private var isPersistenceLoaded: Boolean = false

    private val _manifestFlow = MutableStateFlow<List<ExamManifestEntry>>(emptyList())
    val manifestFlow: StateFlow<List<ExamManifestEntry>> = _manifestFlow.asStateFlow()

    private val _persistenceState = MutableStateFlow(ExamPersistenceState())
    val persistenceState: StateFlow<ExamPersistenceState> = _persistenceState.asStateFlow()

    suspend fun loadManifest(forceRefresh: Boolean = false): List<ExamManifestEntry> {
        val existing = cachedManifest
        if (existing != null && !forceRefresh) {
            return existing.exams
        }
        return withContext(ioDispatcher) {
            val loaded = runCatching {
                val raw = readAssetText(MANIFEST_ASSET_PATH)
                json.decodeFromString<ExamManifest>(raw)
            }.getOrElse { ExamManifest() }
            cachedManifest = loaded
            _manifestFlow.value = loaded.exams
            loaded.exams
        }
    }

    suspend fun loadExam(examId: String): ExamDocument? {
        examCache[examId]?.let { return it }
        val entries = loadManifest()
        val entry = entries.firstOrNull { it.examId == examId } ?: return null
        return withContext(ioDispatcher) {
            examCache[examId]?.let { return@withContext it }
            val loaded = runCatching {
                val raw = readAssetText("$EXAMS_ASSET_DIR/${entry.fileName}")
                json.decodeFromString<ExamDocument>(raw)
            }.getOrNull() ?: return@withContext null
            examCache[examId] = loaded
            loaded
        }
    }

    suspend fun ensurePersistenceLoaded(): ExamPersistenceState {
        if (isPersistenceLoaded) return _persistenceState.value
        return loadStateMutex.withLock {
            if (isPersistenceLoaded) return@withLock _persistenceState.value
            val loaded = withContext(ioDispatcher) {
                if (!stateFile.exists()) {
                    ExamPersistenceState()
                } else {
                    runCatching {
                        json.decodeFromString<ExamPersistenceState>(stateFile.readText(Charsets.UTF_8))
                    }.getOrElse { ExamPersistenceState() }
                }
            }
            _persistenceState.value = loaded
            isPersistenceLoaded = true
            loaded
        }
    }

    suspend fun saveDraft(draft: ExamDraft) {
        ensurePersistenceLoaded()
        writeMutex.withLock {
            val current = _persistenceState.value
            val updated = current.copy(
                draftsByExamId = current.draftsByExamId + (draft.examId to draft)
            )
            persistStateLocked(updated)
        }
    }

    suspend fun clearDraft(examId: String) {
        ensurePersistenceLoaded()
        writeMutex.withLock {
            val current = _persistenceState.value
            if (!current.draftsByExamId.containsKey(examId)) return@withLock
            val updated = current.copy(
                draftsByExamId = current.draftsByExamId - examId
            )
            persistStateLocked(updated)
        }
    }

    suspend fun submitExam(
        exam: ExamDocument,
        mode: ExamMode,
        answers: Map<Int, Int>,
        flaggedQuestions: Set<Int>,
        elapsedSeconds: Int,
        timestampMillis: Long = System.currentTimeMillis()
    ): ExamAttempt {
        ensurePersistenceLoaded()
        val attempt = evaluateAttempt(
            exam = exam,
            mode = mode,
            answers = answers,
            flaggedQuestions = flaggedQuestions,
            elapsedSeconds = elapsedSeconds,
            timestampMillis = timestampMillis
        )
        writeMutex.withLock {
            val current = _persistenceState.value
            val existingAttempts = current.attemptsByExamId[exam.examId].orEmpty()
            val updatedAttempts = listOf(attempt) + existingAttempts
            val updated = current.copy(
                draftsByExamId = current.draftsByExamId - exam.examId,
                attemptsByExamId = current.attemptsByExamId + (exam.examId to updatedAttempts)
            )
            persistStateLocked(updated)
        }
        return attempt
    }

    private suspend fun persistStateLocked(state: ExamPersistenceState) {
        _persistenceState.value = state
        withContext(ioDispatcher) {
            runCatching {
                val parent = stateFile.parentFile
                if (parent != null && !parent.exists()) {
                    parent.mkdirs()
                }
                val encoded = json.encodeToString(state)
                val tmp = File(stateFile.parentFile, "${stateFile.name}.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(stateFile)) {
                    stateFile.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    companion object {
        const val EXAMS_ASSET_DIR = "exams"
        const val MANIFEST_ASSET_PATH = "$EXAMS_ASSET_DIR/manifest.json"
        private const val STATE_FILE_NAME = "exam_state.json"

        fun fromContext(context: Context): ExamRepository {
            val appCtx = context.applicationContext
            return ExamRepository(
                readAssetText = { path ->
                    appCtx.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
                },
                stateFile = File(File(appCtx.filesDir, "exams"), STATE_FILE_NAME)
            )
        }

        fun evaluateAttempt(
            exam: ExamDocument,
            mode: ExamMode,
            answers: Map<Int, Int>,
            flaggedQuestions: Set<Int>,
            elapsedSeconds: Int,
            timestampMillis: Long = System.currentTimeMillis(),
            attemptId: String = UUID.randomUUID().toString()
        ): ExamAttempt {
            val groupPoints = exam.groups.associate { it.groupId to it.pointsPerQuestion }
            var score = 0
            var correctCount = 0
            var computedTotalPoints = 0
            val subtypeCorrect = LinkedHashMap<String, Int>()
            val subtypeTotal = LinkedHashMap<String, Int>()

            exam.questions.forEach { q ->
                val points = groupPoints[q.groupId] ?: 2
                computedTotalPoints += points
                val selected = answers[q.number]
                val isCorrect = selected != null && selected == q.correctIndex
                if (isCorrect) {
                    correctCount += 1
                    score += points
                }
                val key = q.subtype.ifBlank { "other" }
                subtypeTotal[key] = (subtypeTotal[key] ?: 0) + 1
                if (isCorrect) {
                    subtypeCorrect[key] = (subtypeCorrect[key] ?: 0) + 1
                }
            }

            val stats = subtypeTotal.entries.map { (subtype, total) ->
                ExamSubtypeStat(
                    subtype = subtype,
                    correctCount = subtypeCorrect[subtype] ?: 0,
                    totalCount = total
                )
            }

            val totalPoints = if (exam.totalPoints > 0) exam.totalPoints else computedTotalPoints
            return ExamAttempt(
                attemptId = attemptId,
                examId = exam.examId,
                mode = mode,
                timestampMillis = timestampMillis,
                score = score,
                totalPoints = totalPoints,
                correctCount = correctCount,
                questionCount = exam.questions.size,
                elapsedSeconds = elapsedSeconds.coerceAtLeast(0),
                answers = answers,
                flaggedQuestions = flaggedQuestions,
                subtypeStats = stats
            )
        }
    }
}
