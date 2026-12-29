package com.example.data.local

import com.example.domain.model.QuizBonusEvent
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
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
import java.util.concurrent.ConcurrentHashMap

/**
 * Application-scoped recorder so flushing study seconds, review seconds, and quiz completion
 * bonuses executes in strict FIFO order and never gets cancelled when a Composable or ViewModel
 * is disposed.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class StudyTimeRecorder(
    private val readingRepository: ReadingRepository,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val onCookiesAwarded: (() -> Unit)? = null,
    private val onLegitimateBonusCookiesAwarded: (suspend (bonusCookies: Int, timestampMillis: Long) -> Unit)? = null,
    private val onTodayProgressRecorded: (suspend (timestampMillis: Long) -> Unit)? = null,
    private val onSessionCompleted: (suspend (timestampMillis: Long) -> Unit)? = null
) {
    private val _lastPersistenceFailureAtMs = MutableStateFlow<Long?>(null)
    val lastPersistenceFailureAtMs: StateFlow<Long?> = _lastPersistenceFailureAtMs.asStateFlow()

    private val serialDispatcher = ioDispatcher.limitedParallelism(1)
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            _lastPersistenceFailureAtMs.value = clockMs()
            runCatching { android.util.Log.e("StudyTimeRecorder", "Failed to persist study stats", throwable) }
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + serialDispatcher + exceptionHandler)
    private val mutex = Mutex()
    private val articleSessionSeconds = ConcurrentHashMap<String, Long>()

    private val _latestQuizBonusEvent = MutableStateFlow<QuizBonusEvent?>(null)
    val latestQuizBonusEvent: StateFlow<QuizBonusEvent?> = _latestQuizBonusEvent.asStateFlow()

    fun clearPersistenceFailure() {
        _lastPersistenceFailureAtMs.value = null
    }

    fun getArticleSessionSeconds(readingId: String): Long {
        if (readingId.isBlank()) return 0L
        return articleSessionSeconds[readingId] ?: 0L
    }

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
            onTodayProgressRecorded?.invoke(timestampMillis)
        }
    }

    fun recordReviewSecondsAsync(
        readingId: String,
        seconds: Long,
        hasInteracted: Boolean = true,
        timestampMillis: Long = clockMs()
    ) {
        if (readingId.isBlank() || seconds <= 0L) return
        scope.launch {
            val reviewBonus = mutex.withLock {
                readingRepository.addStudySeconds(
                    deltaSeconds = seconds,
                    timestampMillis = timestampMillis,
                    readingId = readingId
                )
                readingRepository.addReviewSeconds(
                    readingId = readingId,
                    deltaSeconds = seconds,
                    hasInteracted = hasInteracted,
                    timestampMillis = timestampMillis
                ).also { bonus ->
                    if (bonus != null) {
                        _latestQuizBonusEvent.update { bonus }
                    }
                }
            }
            onTodayProgressRecorded?.invoke(timestampMillis)
            if (reviewBonus != null && !reviewBonus.blockedByAntiClicker && reviewBonus.bonusCookies > 0) {
                onLegitimateBonusCookiesAwarded?.invoke(
                    reviewBonus.bonusCookies,
                    reviewBonus.timestampMs
                )
                onCookiesAwarded?.invoke()
            }
        }
    }

    fun claimPerfectScoreReviewBonusAsync(
        readingId: String,
        correctCount: Int,
        totalQuestions: Int,
        timestampMillis: Long = clockMs()
    ) {
        if (readingId.isBlank()) return
        scope.launch {
            val reviewBonus = mutex.withLock {
                readingRepository.claimPerfectScoreReviewBonus(
                    readingId = readingId,
                    correctCount = correctCount,
                    totalQuestions = totalQuestions,
                    timestampMillis = timestampMillis
                ).also { bonus ->
                    if (bonus != null) {
                        _latestQuizBonusEvent.update { bonus }
                    }
                }
            }
            if (reviewBonus != null && !reviewBonus.blockedByAntiClicker && reviewBonus.bonusCookies > 0) {
                onLegitimateBonusCookiesAwarded?.invoke(
                    reviewBonus.bonusCookies,
                    reviewBonus.timestampMs
                )
                onCookiesAwarded?.invoke()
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
            val bonusEvent = mutex.withLock {
                val sessionSec = articleSessionSeconds[readingId] ?: 0L
                var keepSessionSeconds = false
                try {
                    val result = readingRepository.completeArticleQuiz(
                        readingId = readingId,
                        sessionSeconds = sessionSec,
                        correctCount = correctCount,
                        totalQuestions = totalQuestions,
                        timestampMillis = timestampMillis
                    )
                    keepSessionSeconds = result?.blockedByAntiClicker == true
                    if (result != null) {
                        _latestQuizBonusEvent.update { result }
                    }
                    result
                } finally {
                    if (!keepSessionSeconds) {
                        articleSessionSeconds.remove(readingId)
                    }
                }
            }
            if (bonusEvent != null && !bonusEvent.blockedByAntiClicker) {
                onSessionCompleted?.invoke(timestampMillis)
            }
            if (bonusEvent != null && !bonusEvent.blockedByAntiClicker && bonusEvent.bonusCookies > 0) {
                onLegitimateBonusCookiesAwarded?.invoke(
                    bonusEvent.bonusCookies,
                    bonusEvent.timestampMs
                )
                onCookiesAwarded?.invoke()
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
