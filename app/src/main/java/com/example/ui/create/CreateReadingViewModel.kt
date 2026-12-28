package com.example.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.remote.client.GeminiHttpException
import com.example.data.remote.client.MissingApiKeyException
import com.example.domain.model.OfflinePackTopics
import com.example.domain.model.ReadingSummary
import com.example.domain.model.TopikLevel
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.coroutines.coroutineContext

sealed interface CreateReadingError {
    data object MissingApiKey : CreateReadingError
    data object Timeout : CreateReadingError
    data object OfflineOrNetwork : CreateReadingError
    data class HttpFailure(val statusCode: Int) : CreateReadingError
    data class GenerationFailed(val detail: String?) : CreateReadingError
}

data class BatchGenerationSummary(
    val savedCount: Int,
    val requestedCount: Int,
    val firstCreatedId: String?,
    val wasCancelled: Boolean = false,
    val lastError: CreateReadingError? = null
)

data class CreateReadingUiState(
    val topic: String = "",
    val selectedLevel: TopikLevel = TopikLevel.LEVEL_4,
    val selectedPackSize: Int = 1,
    val offlineQueueCount: Int = 0,
    val nextQueuedReading: ReadingSummary? = null,
    val maxQueueSize: Int = ReadingRepository.MAX_OFFLINE_QUEUE_SIZE,
    val isGenerating: Boolean = false,
    val batchCurrentIndex: Int = 0,
    val batchTotalCount: Int = 0,
    val batchSummary: BatchGenerationSummary? = null,
    val showMeteredConfirmDialog: Boolean = false,
    val hasApiKey: Boolean? = null,
    val isMissingApiKey: Boolean = false,
    val error: CreateReadingError? = null
) {
    val remainingQueueSlots: Int
        get() = (maxQueueSize - offlineQueueCount).coerceAtLeast(0)

    val isQueueFull: Boolean
        get() = remainingQueueSlots <= 0

    fun isPackSizeEnabled(size: Int): Boolean =
        size in ALLOWED_PACK_SIZES && size <= remainingQueueSlots

    companion object {
        val ALLOWED_PACK_SIZES: List<Int> = listOf(1, 3, 5)
    }
}

class CreateReadingViewModel(
    private val readingRepository: ReadingRepository,
    apiKeyFlow: Flow<String>? = null,
    private val isMeteredConnection: () -> Boolean = { false },
    private val shuffleTopics: Boolean = true
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CreateReadingUiState(hasApiKey = if (apiKeyFlow == null) true else null)
    )
    val uiState: StateFlow<CreateReadingUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null
    private var pendingOnSuccess: ((String) -> Unit)? = null
    private var batchSavedCount: Int = 0
    private var batchRequestedCount: Int = 0
    private var batchFirstCreatedId: String? = null

    init {
        if (apiKeyFlow != null) {
            viewModelScope.launch {
                apiKeyFlow.collect { key ->
                    val configured = key.trim().isNotEmpty()
                    _uiState.update { current ->
                        current.copy(
                            hasApiKey = configured,
                            isMissingApiKey = if (configured) false else current.isMissingApiKey,
                            error = if (configured && current.error is CreateReadingError.MissingApiKey) {
                                null
                            } else {
                                current.error
                            }
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            readingRepository.getUnreadQueuedCountFlow().collect { count ->
                _uiState.update { current ->
                    val safeCount = count.coerceAtLeast(0)
                    val remaining = (current.maxQueueSize - safeCount).coerceAtLeast(0)
                    val nextPackSize = if (current.selectedPackSize <= remaining) {
                        current.selectedPackSize
                    } else {
                        CreateReadingUiState.ALLOWED_PACK_SIZES.lastOrNull { it <= remaining } ?: 1
                    }
                    current.copy(
                        offlineQueueCount = safeCount,
                        selectedPackSize = nextPackSize
                    )
                }
            }
        }

        viewModelScope.launch {
            readingRepository.getUnreadQueuedReadings(limit = 1).collect { list ->
                _uiState.update { it.copy(nextQueuedReading = list.firstOrNull()) }
            }
        }
    }

    fun onTopicChange(newTopic: String) {
        _uiState.update { it.copy(topic = newTopic, error = null, batchSummary = null) }
    }

    fun onLevelSelected(level: TopikLevel) {
        _uiState.update { it.copy(selectedLevel = level, error = null, batchSummary = null) }
    }

    fun onPackSizeSelected(size: Int) {
        val current = _uiState.value
        if (current.isGenerating) return
        if (!current.isPackSizeEnabled(size)) return
        _uiState.update { it.copy(selectedPackSize = size, error = null, batchSummary = null) }
    }

    fun dismissBatchSummary() {
        _uiState.update { it.copy(batchSummary = null) }
    }

    fun dismissMeteredDialog() {
        pendingOnSuccess = null
        _uiState.update { it.copy(showMeteredConfirmDialog = false) }
    }

    fun confirmMeteredGeneration() {
        val callback = pendingOnSuccess ?: {}
        pendingOnSuccess = null
        _uiState.update { it.copy(showMeteredConfirmDialog = false) }
        startBatchGeneration(callback)
    }

    fun cancelGeneration() {
        val wasGenerating = _uiState.value.isGenerating
        val savedSoFar = batchSavedCount
        val requested = batchRequestedCount
        val firstId = batchFirstCreatedId
        pendingOnSuccess = null
        val jobToCancel = generationJob
        generationJob = null
        jobToCancel?.cancel()
        _uiState.update { current ->
            current.copy(
                isGenerating = false,
                batchCurrentIndex = 0,
                batchTotalCount = 0,
                error = null,
                batchSummary = if (wasGenerating && requested > 1 && savedSoFar > 0) {
                    BatchGenerationSummary(
                        savedCount = savedSoFar,
                        requestedCount = requested,
                        firstCreatedId = firstId,
                        wasCancelled = true
                    )
                } else {
                    current.batchSummary
                }
            )
        }
    }

    fun generateReading(onSuccess: (String) -> Unit) {
        val current = _uiState.value
        if (current.isGenerating || current.isQueueFull) return

        val effectiveCount = current.selectedPackSize.coerceAtMost(current.remainingQueueSlots)
        if (effectiveCount <= 0) return

        if (effectiveCount > 1 && isMeteredConnection()) {
            pendingOnSuccess = onSuccess
            _uiState.update { it.copy(showMeteredConfirmDialog = true, error = null, batchSummary = null) }
            return
        }

        startBatchGeneration(onSuccess)
    }

    private fun startBatchGeneration(onSuccess: (String) -> Unit) {
        val current = _uiState.value
        if (current.isGenerating || current.isQueueFull) return

        val requestedCount = current.selectedPackSize
            .coerceIn(1, current.maxQueueSize)
            .coerceAtMost(current.remainingQueueSlots)
        if (requestedCount <= 0) return

        val level = current.selectedLevel
        val userTopic = current.topic.trim()
        batchSavedCount = 0
        batchRequestedCount = requestedCount
        batchFirstCreatedId = null

        generationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGenerating = true,
                    isMissingApiKey = false,
                    batchCurrentIndex = 1,
                    batchTotalCount = requestedCount,
                    batchSummary = null,
                    error = null
                )
            }

            try {
                // Re-check queue size from Room to prevent over-filling from stale UI state.
                val liveQueueCount = readingRepository.getUnreadQueuedCount()
                val liveRemaining = (current.maxQueueSize - liveQueueCount).coerceAtLeast(0)
                val targetCount = requestedCount.coerceAtMost(liveRemaining)
                if (targetCount <= 0) {
                    _uiState.update {
                        it.copy(
                            offlineQueueCount = liveQueueCount,
                            isGenerating = false,
                            batchCurrentIndex = 0,
                            batchTotalCount = 0
                        )
                    }
                    return@launch
                }

                batchRequestedCount = targetCount
                val recentTopics = if (targetCount > 1) {
                    readingRepository.getReadingSummaries(limit = 20)
                        .firstOrNull()
                        ?.map { it.topic }
                        ?.toSet()
                        .orEmpty()
                } else {
                    emptySet()
                }
                val topics = OfflinePackTopics.selectTopics(
                    level = level,
                    count = targetCount,
                    userTopic = userTopic,
                    recentTopics = recentTopics,
                    shuffle = shuffleTopics
                )

                var lastError: CreateReadingError? = null

                for (index in topics.indices) {
                    _uiState.update {
                        it.copy(
                            batchCurrentIndex = index + 1,
                            batchTotalCount = targetCount
                        )
                    }

                    val result = readingRepository.generateAndSaveReading(
                        topic = topics[index],
                        level = level
                    )
                    if (result.isSuccess) {
                        val createdId = result.getOrThrow().reading.id
                        if (batchFirstCreatedId == null) {
                            batchFirstCreatedId = createdId
                        }
                        batchSavedCount += 1
                    } else {
                        lastError = mapError(result.exceptionOrNull())
                        break
                    }
                }

                val savedCount = batchSavedCount
                val firstId = batchFirstCreatedId

                if (targetCount == 1 && savedCount == 1 && firstId != null) {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            isMissingApiKey = false,
                            batchCurrentIndex = 0,
                            batchTotalCount = 0,
                            topic = "",
                            error = null
                        )
                    }
                    onSuccess(firstId)
                } else if (targetCount == 1 && lastError != null) {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            batchCurrentIndex = 0,
                            batchTotalCount = 0,
                            isMissingApiKey = lastError is CreateReadingError.MissingApiKey,
                            error = lastError
                        )
                    }
                } else if (savedCount == 0 && lastError != null) {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            batchCurrentIndex = 0,
                            batchTotalCount = 0,
                            isMissingApiKey = lastError is CreateReadingError.MissingApiKey,
                            error = lastError
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            batchCurrentIndex = 0,
                            batchTotalCount = 0,
                            topic = if (savedCount > 0) "" else it.topic,
                            isMissingApiKey = lastError is CreateReadingError.MissingApiKey,
                            error = lastError,
                            batchSummary = BatchGenerationSummary(
                                savedCount = savedCount,
                                requestedCount = targetCount,
                                firstCreatedId = firstId,
                                wasCancelled = false,
                                lastError = lastError
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                val savedSoFar = batchSavedCount
                val firstId = batchFirstCreatedId
                val requested = batchRequestedCount
                _uiState.update { currentState ->
                    currentState.copy(
                        isGenerating = false,
                        batchCurrentIndex = 0,
                        batchTotalCount = 0,
                        error = null,
                        batchSummary = if (requested > 1 && savedSoFar > 0) {
                            BatchGenerationSummary(
                                savedCount = savedSoFar,
                                requestedCount = requested,
                                firstCreatedId = firstId,
                                wasCancelled = true
                            )
                        } else {
                            currentState.batchSummary
                        }
                    )
                }
                throw e
            } catch (e: Exception) {
                val mappedError = mapError(e)
                _uiState.update { currentState ->
                    currentState.copy(
                        isGenerating = false,
                        batchCurrentIndex = 0,
                        batchTotalCount = 0,
                        isMissingApiKey = mappedError is CreateReadingError.MissingApiKey,
                        error = mappedError
                    )
                }
            } finally {
                val self = coroutineContext[Job]
                if (generationJob === self) {
                    generationJob = null
                }
            }
        }
    }

    override fun onCleared() {
        pendingOnSuccess = null
        generationJob?.cancel()
        generationJob = null
        super.onCleared()
    }

    private fun mapError(exception: Throwable?): CreateReadingError {
        if (exception is MissingApiKeyException) {
            return CreateReadingError.MissingApiKey
        }
        if (exception is SocketTimeoutException ||
            exception is TimeoutCancellationException ||
            exception?.message?.contains("timeout", ignoreCase = true) == true
        ) {
            return CreateReadingError.Timeout
        }
        if (exception is GeminiHttpException) {
            return CreateReadingError.HttpFailure(exception.statusCode)
        }
        if (exception is IOException) {
            return CreateReadingError.OfflineOrNetwork
        }
        val msg = exception?.message
        val httpMatch = msg?.let { Regex("""HTTP\s+(\d{3})""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
        if (httpMatch != null) {
            return CreateReadingError.HttpFailure(httpMatch)
        }
        return CreateReadingError.GenerationFailed(msg)
    }

    class Factory(
        private val readingRepository: ReadingRepository,
        private val apiKeyFlow: Flow<String>? = null,
        private val isMeteredConnection: () -> Boolean = { false }
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CreateReadingViewModel(
                readingRepository = readingRepository,
                apiKeyFlow = apiKeyFlow,
                isMeteredConnection = isMeteredConnection
            ) as T
        }
    }
}
