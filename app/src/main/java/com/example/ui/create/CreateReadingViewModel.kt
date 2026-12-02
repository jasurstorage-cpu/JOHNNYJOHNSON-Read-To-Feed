package com.example.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.remote.client.MissingApiKeyException
import com.example.domain.model.TopikLevel
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CreateReadingError {
    data object MissingApiKey : CreateReadingError
    data class GenerationFailed(val detail: String?) : CreateReadingError
}

data class CreateReadingUiState(
    val topic: String = "",
    val selectedLevel: TopikLevel = TopikLevel.LEVEL_4,
    val isGenerating: Boolean = false,
    val isMissingApiKey: Boolean = false,
    val error: CreateReadingError? = null
)

class CreateReadingViewModel(
    private val readingRepository: ReadingRepository,
    private val onReadingActivity: suspend () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateReadingUiState())
    val uiState: StateFlow<CreateReadingUiState> = _uiState.asStateFlow()

    fun onTopicChange(newTopic: String) {
        _uiState.update { it.copy(topic = newTopic, error = null) }
    }

    fun onLevelSelected(level: TopikLevel) {
        _uiState.update { it.copy(selectedLevel = level) }
    }

    fun generateReading(onSuccess: (String) -> Unit) {
        val current = _uiState.value
        if (current.isGenerating) return

        val topicToUse = current.topic.trim().ifBlank { "현대 사회와 기술" }

        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, isMissingApiKey = false, error = null) }
            val result = readingRepository.generateAndSaveReading(
                topic = topicToUse,
                level = current.selectedLevel
            )
            if (result.isSuccess) {
                val createdReadingId = result.getOrThrow().reading.id
                onReadingActivity()
                _uiState.update { it.copy(isGenerating = false, isMissingApiKey = false, topic = "") }
                onSuccess(createdReadingId)
            } else {
                val exception = result.exceptionOrNull()
                val missingKey = exception is MissingApiKeyException
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        isMissingApiKey = missingKey,
                        error = if (missingKey) {
                            CreateReadingError.MissingApiKey
                        } else {
                            CreateReadingError.GenerationFailed(exception?.message)
                        }
                    )
                }
            }
        }
    }

    class Factory(
        private val readingRepository: ReadingRepository,
        private val onReadingActivity: suspend () -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CreateReadingViewModel(readingRepository, onReadingActivity) as T
        }
    }
}
