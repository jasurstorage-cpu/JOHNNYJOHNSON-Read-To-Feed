package com.example.data.local

import com.example.domain.model.QuizBonusEvent
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Application-scoped recorder so flushing study seconds and quiz completion bonuses
 * executes in strict FIFO order and never gets cancelled when a Composable or ViewModel is disposed.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class StudyTimeRecorder(
    private val readingRepository: ReadingRepository,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val serialDispatcher = ioDispatcher.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + serialDispatcher)
    private val mutex = Mutex()
    private val articleSessionSeconds = HashMap<String, Long>()

    private val _latestQuizBonusEvent = MutableStateFlow<QuizBonusEvent?>(null)
    val latestQuizBonusEvent: StateFlow<QuizBonusEvent?> = _latestQuizBonusEvent.asStateFlow()

    fun recordStudySecondsAsync(
        seconds: Long,
        readingId: String? = null,
        timestampMillis: Long = clockMs()
    ) {
        if (seconds <= 0L) return
        scope.launch {
            mutex.withLock {
                if (!readingId.isNullOrBlank()) {
                    articleSessionSeconds[readingId] =
                        (articleSessionSeconds[readingId] ?: 0L) + seconds
                }
                readingRepository.addStudySeconds(
                    deltaSeconds = seconds,
                    timestampMillis = timestampMillis,
                    readingId = readingId
                )
            }
        }
    }

    fun recordQuizCompletionAsync(
        readingId: String,
        correctCount: Int,
        totalQuestions: Int,
        timestampMillis: Long = clockMs()
    ) {
        if (readingId.isBlank()) return
        scope.launch {
            mutex.withLock {
                val sessionSec = articleSessionSeconds[readingId] ?: 0L
                val bonusEvent = readingRepository.completeArticleQuiz(
                    readingId = readingId,
                    sessionSeconds = sessionSec,
                    correctCount = correctCount,
                    totalQuestions = totalQuestions,
                    timestampMillis = timestampMillis
                )
                articleSessionSeconds.remove(readingId)
                if (bonusEvent != null) {
                    _latestQuizBonusEvent.update { bonusEvent }
                }
            }
        }
    }

    fun clearArticleSessionAsync(readingId: String) {
        if (readingId.isBlank()) return
        scope.launch {
            mutex.withLock {
                articleSessionSeconds.remove(readingId)
            }
        }
    }

    fun consumeQuizBonusEvent(timestampMs: Long) {
        _latestQuizBonusEvent.update { current ->
            if (current?.timestampMs == timestampMs) null else current
        }
    }
}
