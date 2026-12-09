package com.example.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.remote.client.GeminiHttpException
import com.example.data.remote.client.MissingApiKeyException
import com.example.domain.model.TopikLevel
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.SocketTimeoutException

sealed interface CreateReadingError {
    data object MissingApiKey : CreateReadingError
    data object Timeout : CreateReadingError
    data object OfflineOrNetwork : CreateReadingError
    data class HttpFailure(val statusCode: Int) : CreateReadingError
    data class GenerationFailed(val detail: String?) : CreateReadingError
}

data class CreateReadingUiState(
    val topic: String = "",
    val selectedLevel: TopikLevel = TopikLevel.LEVEL_4,
    val isGenerating: Boolean = false,
    val hasApiKey: Boolean? = null,
    val isMissingApiKey: Boolean = false,
    val error: CreateReadingError? = null
)

class CreateReadingViewModel(
    private val readingRepository: ReadingRepository,
    private val onReadingActivity: suspend () -> Unit = {},
    apiKeyFlow: Flow<String>? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CreateReadingUiState(hasApiKey = if (apiKeyFlow == null) true else null)
    )
    val uiState: StateFlow<CreateReadingUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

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
    }

    fun onTopicChange(newTopic: String) {
        _uiState.update { it.copy(topic = newTopic, error = null) }
    }

    fun onLevelSelected(level: TopikLevel) {
        _uiState.update { it.copy(selectedLevel = level, error = null) }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isGenerating = false, error = null) }
    }

    fun generateReading(onSuccess: (String) -> Unit) {
        val current = _uiState.value
        if (current.isGenerating) return

        val topicToUse = current.topic.trim().ifBlank { "현대 사회와 기술" }

        generationJob = viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, isMissingApiKey = false, error = null) }
            try {
                val result = readingRepository.generateAndSaveReading(
                    topic = topicToUse,
                    level = current.selectedLevel
                )
                if (result.isSuccess) {
                    val createdReadingId = result.getOrThrow().reading.id
                    _uiState.update { it.copy(isGenerating = false, isMissingApiKey = false, topic = "") }
                    onSuccess(createdReadingId)
                } else {
                    val mapped = mapError(result.exceptionOrNull())
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            isMissingApiKey = mapped is CreateReadingError.MissingApiKey,
                            error = mapped
                        )
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isGenerating = false, error = null) }
                throw e
            } finally {
                generationJob = null
            }
        }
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
        private val onReadingActivity: suspend () -> Unit = {},
        private val apiKeyFlow: Flow<String>? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CreateReadingViewModel(readingRepository, onReadingActivity, apiKeyFlow) as T
        }
    }
}
