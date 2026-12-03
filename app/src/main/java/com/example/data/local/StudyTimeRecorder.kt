package com.example.data.local

import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application-scoped recorder so flushing study seconds on screen exit or pause
 * never gets cancelled when a Composable scope or ViewModel is disposed.
 */
class StudyTimeRecorder(
    private val readingRepository: ReadingRepository,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    fun recordStudySecondsAsync(seconds: Long) {
        if (seconds <= 0L) return
        scope.launch {
            readingRepository.addStudySeconds(seconds)
        }
    }
}
