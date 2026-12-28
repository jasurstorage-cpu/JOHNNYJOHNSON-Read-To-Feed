package com.example.ui.flashcards

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FlashcardRepository
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardTriageAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class TriageUiState(
    val cards: List<FlashcardDomain> = emptyList(),
    val totalInboxCount: Int = 0,
    val isLoading: Boolean = true
) {
    val currentCard: FlashcardDomain?
        get() = cards.firstOrNull()

    val isEmpty: Boolean
        get() = !isLoading && cards.isEmpty()
}

class FlashcardTriageViewModel(
    private val flashcardRepository: FlashcardRepository
) : ViewModel() {

    // Local session list of cards tapped "Позже" so triage smoothly advances without mutating DB status.
    private val deferredInSessionIds = MutableStateFlow<Set<Long>>(emptySet())
    private val inFlightCardIds = mutableSetOf<Long>()

    val uiState: StateFlow<TriageUiState> = combine(
        flashcardRepository.observeInboxCards(),
        deferredInSessionIds
    ) { inbox, deferredIds ->
        val visible = inbox.filter { it.id !in deferredIds }
        val visibleIds = visible.mapTo(HashSet(visible.size)) { it.id }
        synchronized(inFlightCardIds) {
            inFlightCardIds.retainAll(visibleIds)
        }
        TriageUiState(
            cards = visible,
            totalInboxCount = inbox.size,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TriageUiState()
    )

    fun triageCurrent(action: FlashcardTriageAction) {
        val card = uiState.value.currentCard ?: return
        val claimed = synchronized(inFlightCardIds) { inFlightCardIds.add(card.id) }
        if (!claimed) return
        if (action == FlashcardTriageAction.LATER) {
            deferredInSessionIds.update { it + card.id }
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                flashcardRepository.triageCard(card.id, action)
            } catch (e: Throwable) {
                synchronized(inFlightCardIds) { inFlightCardIds.remove(card.id) }
                if (action == FlashcardTriageAction.LATER) {
                    deferredInSessionIds.update { it - card.id }
                }
                if (e is CancellationException) throw e
                Log.w("FlashcardTriageVM", "Failed to triage card ${card.id}", e)
            }
        }
    }

    class Factory(
        private val flashcardRepository: FlashcardRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FlashcardTriageViewModel(flashcardRepository) as T
        }
    }
}
