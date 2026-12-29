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
import java.io.FileOutputStream
import java.io.IOException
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
            if (!isValidExamDocument(loaded)) {
                return@withContext null
            }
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
                } else if (!stateFile.isFile) {
                    ExamPersistenceState()
                } else {
                    try {
                        val raw = stateFile.readText(Charsets.UTF_8)
                        json.decodeFromString<ExamPersistenceState>(raw)
                    } catch (_: Throwable) {
                        // Preserve corrupted file for recovery instead of silently overwriting it on next save.
                        backupCorruptStateFile(stateFile)
                        // Attempt recovery from the last known good backup if present.
                        val backupFile = File(stateFile.parentFile, "${stateFile.name}.bak")
                        if (backupFile.exists()) {
                            runCatching {
                                json.decodeFromString<ExamPersistenceState>(backupFile.readText(Charsets.UTF_8))
                            }.getOrElse { ExamPersistenceState() }
                        } else {
                            ExamPersistenceState()
                        }
                    }
                }
            }
            _persistenceState.value = loaded
            isPersistenceLoaded = true
            loaded
        }
    }

    suspend fun saveDraft(draft: ExamDraft): Result<Unit> {
        ensurePersistenceLoaded()
        return writeMutex.withLock {
            val current = _persistenceState.value
            val updated = current.copy(
                draftsByExamId = current.draftsByExamId + (draft.examId to draft)
            )
            persistStateLocked(updated)
        }
    }

    suspend fun clearDraft(examId: String): Result<Unit> {
        ensurePersistenceLoaded()
        return writeMutex.withLock {
            val current = _persistenceState.value
            if (!current.draftsByExamId.containsKey(examId)) return@withLock Result.success(Unit)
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
        val persistResult = writeMutex.withLock {
            val current = _persistenceState.value
            val existingAttempts = current.attemptsByExamId[exam.examId].orEmpty()
            val updatedAttempts = listOf(attempt) + existingAttempts
            val updated = current.copy(
                draftsByExamId = current.draftsByExamId - exam.examId,
                attemptsByExamId = current.attemptsByExamId + (exam.examId to updatedAttempts)
            )
            persistStateLocked(updated)
        }
        persistResult.getOrThrow()
        return attempt
    }

    private suspend fun persistStateLocked(state: ExamPersistenceState): Result<Unit> {
        val writeResult = withContext(ioDispatcher) {
            runCatching {
                val parent = stateFile.parentFile
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw IOException("Could not create exam state directory")
                }
                if (stateFile.exists() && stateFile.isDirectory) {
                    throw IOException("Exam state path is a directory")
                }
                val encoded = json.encodeToString(state).toByteArray(Charsets.UTF_8)
                val tmp = File(parent, "${stateFile.name}.tmp")
                val bak = File(parent, "${stateFile.name}.bak")
                FileOutputStream(tmp).use { fos ->
                    fos.write(encoded)
                    fos.flush()
                    fos.fd.sync()
                }
                if (stateFile.exists() && stateFile.length() > 0L) {
                    runCatching {
                        stateFile.copyTo(bak, overwrite = true)
                    }
                }
                if (!tmp.renameTo(stateFile)) {
                    // Fallback for filesystems where renameTo cannot replace an existing file.
                    FileOutputStream(stateFile).use { fos ->
                        fos.write(encoded)
                        fos.flush()
                        fos.fd.sync()
                    }
                    tmp.delete()
                }
                Unit
            }
        }
        // Only publish the updated state in memory AFTER durable disk persistence succeeded.
        if (writeResult.isSuccess) {
            _persistenceState.value = state
        }
        return writeResult
    }

    private fun backupCorruptStateFile(target: File) {
        runCatching {
            val parent = target.parentFile ?: return
            val corruptCopy = File(parent, "${target.name}.corrupt-${System.currentTimeMillis()}")
            if (!target.renameTo(corruptCopy)) {
                target.copyTo(corruptCopy, overwrite = true)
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

        fun isValidExamDocument(exam: ExamDocument): Boolean {
            if (exam.examId.isBlank() || exam.questions.isEmpty()) return false
            if (exam.timeLimitMinutes <= 0) return false
            val groupIds = exam.groups.map { it.groupId }.toSet()
            if (exam.groups.any { it.groupId.isBlank() || it.pointsPerQuestion <= 0 }) return false
            val seenNumbers = HashSet<Int>(exam.questions.size)
            for (q in exam.questions) {
                if (q.number <= 0 || !seenNumbers.add(q.number)) return false
                if (q.options.size < 2 || q.correctIndex !in q.options.indices) return false
                if (q.groupId.isNotBlank() && groupIds.isNotEmpty() && q.groupId !in groupIds) return false
            }
            return true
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
            val groupPoints = exam.groups.associate { it.groupId to it.pointsPerQuestion.coerceAtLeast(1) }
            val validAnswers = LinkedHashMap<Int, Int>()
            val validQuestionNumbers = HashSet<Int>(exam.questions.size)
            var score = 0
            var correctCount = 0
            var computedTotalPoints = 0
            val subtypeCorrect = LinkedHashMap<String, Int>()
            val subtypeTotal = LinkedHashMap<String, Int>()

            exam.questions.forEach { q ->
                validQuestionNumbers.add(q.number)
                val points = groupPoints[q.groupId] ?: 2
                computedTotalPoints += points
                val rawSelected = answers[q.number]
                val selected = rawSelected?.takeIf { it in q.options.indices }
                if (selected != null) {
                    validAnswers[q.number] = selected
                }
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

            val validFlags = flaggedQuestions.filter { it in validQuestionNumbers }.toSet()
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
                answers = validAnswers,
                flaggedQuestions = validFlags,
                subtypeStats = stats
            )
        }
    }
}
