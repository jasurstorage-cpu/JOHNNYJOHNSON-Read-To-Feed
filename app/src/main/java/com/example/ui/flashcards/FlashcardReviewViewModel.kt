package com.example.ui.flashcards

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.AppLanguage
import com.example.data.local.FlashcardStudySettings
import com.example.data.repository.FlashcardRepository
import com.example.domain.flashcards.FlashcardDomain
import com.example.domain.flashcards.FlashcardIntervalLabels
import com.example.domain.flashcards.FlashcardRating
import com.example.ui.common.LocalDayUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ReviewUiState(
    val cards: List<FlashcardDomain> = emptyList(),
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val remainingNewCount: Int = 0,
    val isRevealed: Boolean = false,
    val isRightHanded: Boolean = true,
    val canUndo: Boolean = false,
    val isDone: Boolean = false,
    val isLoading: Boolean = true,
    val desiredRetention: Double = FlashcardStudySettings.DEFAULT_DESIRED_RETENTION,
    val intervals: FlashcardIntervalLabels = FlashcardIntervalLabels(
        again = "10 м",
        hard = "1 д",
        good = "4 д",
        easy = "9 д"
    )
) {
    val currentCard: FlashcardDomain?
        get() = cards.getOrNull(currentIndex)

    val displayPosition: Int
        get() = if (totalCount == 0) 0 else (completedCount + 1).coerceAtMost(totalCount)

    val progressFraction: Float
        get() = if (totalCount <= 0) 0f else (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

private data class ReviewUndoSnapshot(
    val logId: Long,
    val card: FlashcardDomain,
    val queueBefore: List<FlashcardDomain>,
    val currentIndexBefore: Int,
    val completedCountBefore: Int
)

class FlashcardReviewViewModel(
    private val flashcardRepository: FlashcardRepository,
    private val settingsDataStore: ApiKeyDataStore,
    private val clockMs: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<ReviewUndoSnapshot>()
    private var currentLanguage: AppLanguage = AppLanguage.RUSSIAN
    private var currentSettings: FlashcardStudySettings = FlashcardStudySettings()
    private var isMutating = false

    init {
        viewModelScope.launch {
            settingsDataStore.flashcardRightHandedFlow.collect { rightHanded ->
                _uiState.update { it.copy(isRightHanded = rightHanded) }
            }
        }
        viewModelScope.launch {
            settingsDataStore.flashcardSettingsFlow.collect { settings ->
                val retentionChanged = settings.desiredRetention != currentSettings.desiredRetention
                currentSettings = settings
                _uiState.update { it.copy(desiredRetention = settings.desiredRetention) }
                if (retentionChanged) {
                    val card = _uiState.value.currentCard
                    if (card != null) {
                        val preview = flashcardRepository.scheduler.previewIntervals(
                            card = card,
                            nowEpochMs = clockMs(),
                            language = currentLanguage,
                            desiredRetention = settings.desiredRetention
                        )
                        _uiState.update { it.copy(intervals = preview) }
                    }
                }
            }
        }
        viewModelScope.launch {
            settingsDataStore.languageFlow.collect { language ->
                currentLanguage = language
                val card = _uiState.value.currentCard
                if (card != null) {
                    val preview = flashcardRepository.scheduler.previewIntervals(
                        card = card,
                        nowEpochMs = clockMs(),
                        language = language,
                        desiredRetention = currentSettings.desiredRetention
                    )
                    _uiState.update { it.copy(intervals = preview) }
                }
            }
        }
        loadSession()
    }

    fun loadSession() {
        viewModelScope.launch(Dispatchers.IO) {
            val now = clockMs()
            flashcardRepository.ensureSeededIfEmpty(now)
            val settings = settingsDataStore.flashcardSettingsFlow.first()
            currentSettings = settings
            val studyDayKey = LocalDayUtil.studyDayDateString(now)
            val queue = flashcardRepository.buildDailyQueue(
                dailyNewLimit = settings.dailyNewLimit,
                todayBonus = settings.effectiveBonusForDay(studyDayKey),
                nowEpochMs = now
            )
            undoStack.clear()
            val firstCard = queue.sessionCards.firstOrNull()
            val intervals = if (firstCard != null) {
                flashcardRepository.scheduler.previewIntervals(
                    card = firstCard,
                    nowEpochMs = now,
                    language = currentLanguage,
                    desiredRetention = settings.desiredRetention
                )
            } else {
                defaultIntervals(currentLanguage)
            }
            _uiState.update { state ->
                state.copy(
                    cards = queue.sessionCards,
                    currentIndex = 0,
                    totalCount = queue.sessionCards.size,
                    completedCount = 0,
                    remainingNewCount = queue.remainingNewCount,
                    isRevealed = false,
                    canUndo = false,
                    isDone = queue.sessionCards.isEmpty(),
                    isLoading = false,
                    desiredRetention = settings.desiredRetention,
                    intervals = intervals
                )
            }
        }
    }

    fun onAddTenMoreNewToday() {
        if (isMutating) return
        viewModelScope.launch(Dispatchers.IO) {
            val now = clockMs()
            val studyDayKey = LocalDayUtil.studyDayDateString(now)
            settingsDataStore.addFlashcardBonusNewForToday(EXTRA_NEW_BATCH, studyDayKey)
            loadSession()
        }
    }

    fun onFlip() {
        _uiState.update { state ->
            if (state.isLoading || state.isDone || state.currentCard == null) state
            else state.copy(isRevealed = !state.isRevealed)
        }
    }

    fun onRate(rating: FlashcardRating) {
        if (isMutating) return
        val snapshotState = _uiState.value
        val activeCard = snapshotState.currentCard ?: return
        if (snapshotState.isDone || snapshotState.isLoading) return

        isMutating = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = clockMs()
                val recorded = flashcardRepository.recordRating(
                    cardId = activeCard.id,
                    rating = rating,
                    nowEpochMs = now,
                    desiredRetention = currentSettings.desiredRetention
                ) ?: return@launch

                undoStack.addLast(
                    ReviewUndoSnapshot(
                        logId = recorded.logId,
                        card = activeCard,
                        queueBefore = snapshotState.cards,
                        currentIndexBefore = snapshotState.currentIndex,
                        completedCountBefore = snapshotState.completedCount
                    )
                )

                val remaining = snapshotState.cards.toMutableList()
                remaining.removeAt(snapshotState.currentIndex)
                val nextCompleted = if (recorded.isIntradayRequeue) {
                    remaining.add(recorded.updatedCard)
                    snapshotState.completedCount
                } else {
                    (snapshotState.completedCount + 1).coerceAtMost(snapshotState.totalCount)
                }

                val nextCard = remaining.firstOrNull()
                val nextIntervals = if (nextCard != null) {
                    flashcardRepository.scheduler.previewIntervals(
                        card = nextCard,
                        nowEpochMs = now,
                        language = currentLanguage,
                        desiredRetention = currentSettings.desiredRetention
                    )
                } else {
                    defaultIntervals(currentLanguage)
                }

                _uiState.update { state ->
                    state.copy(
                        cards = remaining,
                        currentIndex = 0,
                        completedCount = nextCompleted,
                        isRevealed = false,
                        canUndo = undoStack.isNotEmpty(),
                        isDone = remaining.isEmpty(),
                        intervals = nextIntervals
                    )
                }
            } finally {
                isMutating = false
            }
        }
    }

    fun onUndo() {
        if (isMutating || undoStack.isEmpty()) return
        isMutating = true
        val snapshot = undoStack.removeLast()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = clockMs()
                flashcardRepository.undoReview(snapshot.logId, now)
                val restoredIntervals = flashcardRepository.scheduler.previewIntervals(
                    card = snapshot.card,
                    nowEpochMs = now,
                    language = currentLanguage,
                    desiredRetention = currentSettings.desiredRetention
                )
                _uiState.update { state ->
                    state.copy(
                        cards = snapshot.queueBefore,
                        currentIndex = snapshot.currentIndexBefore,
                        completedCount = snapshot.completedCountBefore,
                        isRevealed = false,
                        canUndo = undoStack.isNotEmpty(),
                        isDone = false,
                        intervals = restoredIntervals
                    )
                }
            } finally {
                isMutating = false
            }
        }
    }

    fun onSaveCardNote(cardId: Long, note: String) {
        val cleanNote = note.trim().takeIf { it.isNotEmpty() }
        _uiState.update { state ->
            state.copy(
                cards = state.cards.map { if (it.id == cardId) it.copy(note = cleanNote) else it }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            flashcardRepository.updateCardNote(cardId, cleanNote, clockMs())
        }
    }

    fun onArchiveCard(cardId: Long) {
        if (isMutating) return
        val snapshotState = _uiState.value
        val idx = snapshotState.cards.indexOfFirst { it.id == cardId }
        if (idx < 0) return

        isMutating = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = clockMs()
                flashcardRepository.archiveCardById(cardId, now)
                val remaining = snapshotState.cards.toMutableList().apply { removeAt(idx) }
                val nextCard = remaining.firstOrNull()
                val nextIntervals = if (nextCard != null) {
                    flashcardRepository.scheduler.previewIntervals(
                        card = nextCard,
                        nowEpochMs = now,
                        language = currentLanguage,
                        desiredRetention = currentSettings.desiredRetention
                    )
                } else {
                    defaultIntervals(currentLanguage)
                }
                _uiState.update { state ->
                    state.copy(
                        cards = remaining,
                        currentIndex = 0,
                        totalCount = (state.totalCount - 1).coerceAtLeast(state.completedCount),
                        isRevealed = false,
                        isDone = remaining.isEmpty(),
                        intervals = nextIntervals
                    )
                }
            } finally {
                isMutating = false
            }
        }
    }

    fun onToggleHandedness() {
        val nextRightHanded = !_uiState.value.isRightHanded
        _uiState.update { it.copy(isRightHanded = nextRightHanded) }
        viewModelScope.launch(Dispatchers.IO) {
            settingsDataStore.saveFlashcardRightHanded(nextRightHanded)
        }
    }

    private fun defaultIntervals(language: AppLanguage): FlashcardIntervalLabels = when (language) {
        AppLanguage.RUSSIAN -> FlashcardIntervalLabels("10 м", "1 д", "4 д", "9 д")
        AppLanguage.ENGLISH -> FlashcardIntervalLabels("10 m", "1 d", "4 d", "9 d")
    }

    private companion object {
        const val EXTRA_NEW_BATCH = 10
    }

    class Factory(
        private val flashcardRepository: FlashcardRepository,
        private val settingsDataStore: ApiKeyDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FlashcardReviewViewModel(
                flashcardRepository = flashcardRepository,
                settingsDataStore = settingsDataStore
            ) as T
        }
    }
}
