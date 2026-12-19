package com.example.ui.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.ReadingSummary
import com.example.domain.repository.ReadingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ArticleFilter {
    ALL,
    PINNED
}

@Immutable
data class HistoryUiState(
    val items: List<ReadingSummary> = emptyList(),
    val filter: ArticleFilter = ArticleFilter.ALL,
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
    private val filterFlow = MutableStateFlow(ArticleFilter.ALL)
    private var lastWarmedIds: Set<String> = emptySet()

    val uiState: StateFlow<HistoryUiState> = combine(
        pageLimit.flatMapLatest { limit -> readingRepository.getReadingSummaries(limit) },
        readingRepository.getReadingCountFlow(),
        filterFlow,
        pageLimit
    ) { items, totalCount, filter, limit ->
        val filteredItems = when (filter) {
            ArticleFilter.ALL -> items
            ArticleFilter.PINNED -> items.filter { it.isPinned }
        }
        val hasMore = when (filter) {
            ArticleFilter.ALL -> items.size < totalCount
            ArticleFilter.PINNED -> items.size < totalCount && items.size >= limit && items.lastOrNull()?.isPinned == true
        }
        warmReadingsIfNeeded(filteredItems.take(4).map { it.id })
        HistoryUiState(
            items = filteredItems,
            filter = filter,
            hasMore = hasMore,
            isLoading = false
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HistoryUiState()
        )

    private fun warmReadingsIfNeeded(ids: List<String>) {
        val targetIds = ids.filter { it.isNotBlank() }.distinct().toSet()
        if (targetIds.isEmpty() || targetIds == lastWarmedIds) return
        val toWarm = targetIds - lastWarmedIds
        lastWarmedIds = targetIds
        if (toWarm.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            toWarm.forEach { id ->
                runCatching { readingRepository.preloadReading(id) }
            }
        }
    }

    fun loadNextPage() {
        pageLimit.update { current -> current + PAGE_SIZE }
    }

    fun setFilter(filter: ArticleFilter) {
        filterFlow.value = filter
    }

    fun togglePin(readingId: String, currentlyPinned: Boolean) {
        if (readingId.isBlank()) return
        viewModelScope.launch {
            readingRepository.setReadingPinned(readingId, !currentlyPinned)
        }
    }

    fun deleteArticle(readingId: String, deleteLinkedWords: Boolean) {
        if (readingId.isBlank()) return
        viewModelScope.launch {
            readingRepository.deleteReading(readingId, deleteLinkedWords)
        }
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
