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
    private val onLegitimateBonusCookiesAwarded: (suspend (bonusCookies: Int, timestampMillis: Long) -> Unit)? = null
) {
    private val serialDispatcher = ioDispatcher.limitedParallelism(1)
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            runCatching { android.util.Log.e("StudyTimeRecorder", "Failed to persist study stats", throwable) }
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + serialDispatcher + exceptionHandler)
    private val mutex = Mutex()
    private val articleSessionSeconds = ConcurrentHashMap<String, Long>()

    private val _latestQuizBonusEvent = MutableStateFlow<QuizBonusEvent?>(null)
    val latestQuizBonusEvent: StateFlow<QuizBonusEvent?> = _latestQuizBonusEvent.asStateFlow()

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
            mutex.withLock {
                readingRepository.addStudySeconds(
                    deltaSeconds = seconds,
                    timestampMillis = timestampMillis,
                    readingId = readingId
                )
                val reviewBonus = readingRepository.addReviewSeconds(
                    readingId = readingId,
                    deltaSeconds = seconds,
                    hasInteracted = hasInteracted,
                    timestampMillis = timestampMillis
                )
                if (reviewBonus != null) {
                    _latestQuizBonusEvent.update { reviewBonus }
                    if (!reviewBonus.blockedByAntiClicker && reviewBonus.bonusCookies > 0) {
                        onLegitimateBonusCookiesAwarded?.invoke(
                            reviewBonus.bonusCookies,
                            reviewBonus.timestampMs
                        )
                        onCookiesAwarded?.invoke()
                    }
                }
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
            mutex.withLock {
                val reviewBonus = readingRepository.claimPerfectScoreReviewBonus(
                    readingId = readingId,
                    correctCount = correctCount,
                    totalQuestions = totalQuestions,
                    timestampMillis = timestampMillis
                )
                if (reviewBonus != null) {
                    _latestQuizBonusEvent.update { reviewBonus }
                    if (!reviewBonus.blockedByAntiClicker && reviewBonus.bonusCookies > 0) {
                        onLegitimateBonusCookiesAwarded?.invoke(
                            reviewBonus.bonusCookies,
                            reviewBonus.timestampMs
                        )
                        onCookiesAwarded?.invoke()
                    }
                }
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
                if (bonusEvent?.blockedByAntiClicker != true) {
                    articleSessionSeconds.remove(readingId)
                }
                if (bonusEvent != null) {
                    _latestQuizBonusEvent.update { bonusEvent }
                    if (!bonusEvent.blockedByAntiClicker && bonusEvent.bonusCookies > 0) {
                        onLegitimateBonusCookiesAwarded?.invoke(
                            bonusEvent.bonusCookies,
                            bonusEvent.timestampMs
                        )
                        onCookiesAwarded?.invoke()
                    }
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
