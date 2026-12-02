package com.example.ui.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.ReadingSummary
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@Immutable
data class HistoryUiState(
    val items: List<ReadingSummary> = emptyList(),
    val hasMore: Boolean = false,
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val readingRepository: ReadingRepository
) : ViewModel() {

    private companion object {
        const val PAGE_SIZE = 20
    }

    private val pageLimit = MutableStateFlow(PAGE_SIZE)

    val uiState: StateFlow<HistoryUiState> = combine(
        pageLimit.flatMapLatest { limit -> readingRepository.getReadingSummaries(limit) },
        readingRepository.getReadingCountFlow()
    ) { items, totalCount ->
        HistoryUiState(
            items = items,
            hasMore = items.size < totalCount,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState()
    )

    fun loadNextPage() {
        pageLimit.update { current -> current + PAGE_SIZE }
    }

    class Factory(
        private val readingRepository: ReadingRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(readingRepository) as T
        }
    }
}
