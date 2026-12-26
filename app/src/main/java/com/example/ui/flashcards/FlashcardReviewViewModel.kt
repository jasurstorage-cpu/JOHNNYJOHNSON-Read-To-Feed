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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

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
    val completedCountBefore: Int,
    val totalCountBefore: Int
)

class FlashcardReviewViewModel(
    private val flashcardRepository: FlashcardRepository,
    private val settingsDataStore: ApiKeyDataStore,
    private val clockMs: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<ReviewUndoSnapshot>()
    @Volatile
    private var currentLanguage: AppLanguage = AppLanguage.RUSSIAN
    @Volatile
    private var currentSettings: FlashcardStudySettings = FlashcardStudySettings()
    private val isMutating = AtomicBoolean(false)
    private val noteSaveMutex = Mutex()
    private val latestNoteByCardId = mutableMapOf<Long, Pair<Long, String?>>()
    private var nextNoteVersion = 0L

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
        if (!isMutating.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                loadSessionInternal()
            } finally {
                isMutating.set(false)
            }
        }
    }

    private suspend fun loadSessionInternal() {
        val now = clockMs()
        flashcardRepository.ensureSeededIfEmpty(now)
        val loadedLanguage = settingsDataStore.languageFlow.first()
        currentLanguage = loadedLanguage
        val settings = settingsDataStore.flashcardSettingsFlow.first()
        currentSettings = settings
        val studyDayKey = LocalDayUtil.studyDayDateString(now)
        val queue = flashcardRepository.buildDailyQueue(
            dailyNewLimit = settings.dailyNewLimit,
            todayBonus = settings.effectiveBonusForDay(studyDayKey),
            nowEpochMs = now
        )
        synchronized(undoStack) {
            undoStack.clear()
        }
        val firstCard = queue.sessionCards.firstOrNull()
        val intervals = if (firstCard != null) {
            flashcardRepository.scheduler.previewIntervals(
                card = firstCard,
                nowEpochMs = now,
                language = loadedLanguage,
                desiredRetention = settings.desiredRetention
            )
        } else {
            defaultIntervals(loadedLanguage)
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

    fun onAddTenMoreNewToday() {
        if (!isMutating.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = clockMs()
                val studyDayKey = LocalDayUtil.studyDayDateString(now)
                settingsDataStore.addFlashcardBonusNewForToday(EXTRA_NEW_BATCH, studyDayKey)
                loadSessionInternal()
            } finally {
                isMutating.set(false)
            }
        }
    }

    fun onFlip() {
        if (isMutating.get()) return
        _uiState.update { state ->
            if (state.isLoading || state.isDone || state.currentCard == null) state
            else state.copy(isRevealed = !state.isRevealed)
        }
    }

    fun onRate(rating: FlashcardRating) {
        val snapshotState = _uiState.value
        val activeCard = snapshotState.currentCard ?: return
        if (snapshotState.isDone || snapshotState.isLoading) return
        if (!isMutating.compareAndSet(false, true)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = clockMs()
                val recorded = flashcardRepository.recordRating(
                    cardId = activeCard.id,
                    rating = rating,
                    nowEpochMs = now,
                    desiredRetention = currentSettings.desiredRetention
                ) ?: return@launch

                val remaining = snapshotState.cards.toMutableList()
                if (snapshotState.currentIndex !in remaining.indices) return@launch

                synchronized(undoStack) {
                    undoStack.addLast(
                        ReviewUndoSnapshot(
                            logId = recorded.logId,
                            card = activeCard,
                            queueBefore = snapshotState.cards,
                            currentIndexBefore = snapshotState.currentIndex,
                            completedCountBefore = snapshotState.completedCount,
                            totalCountBefore = snapshotState.totalCount
                        )
                    )
                }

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

                val hasUndo = synchronized(undoStack) { undoStack.isNotEmpty() }
                _uiState.update { state ->
                    state.copy(
                        cards = remaining,
                        currentIndex = 0,
                        completedCount = nextCompleted,
                        isRevealed = false,
                        canUndo = hasUndo,
                        isDone = remaining.isEmpty(),
                        intervals = nextIntervals
                    )
                }
            } finally {
                isMutating.set(false)
            }
        }
    }

    fun onUndo() {
        val snapshot = synchronized(undoStack) { undoStack.lastOrNull() } ?: return
        if (!isMutating.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = clockMs()
                val undoResult = flashcardRepository.undoReview(snapshot.logId, now)
                if (undoResult == null) {
                    loadSessionInternal()
                    return@launch
                }
                val hasUndo = synchronized(undoStack) {
                    if (undoStack.lastOrNull()?.logId == snapshot.logId) {
                        undoStack.removeLast()
                    }
                    undoStack.isNotEmpty()
                }
                val restoredCard = undoResult.restoredCard
                val restoredQueue = snapshot.queueBefore.map { item ->
                    if (item.id == restoredCard.id) restoredCard else item
                }
                val restoredIntervals = flashcardRepository.scheduler.previewIntervals(
                    card = restoredCard,
                    nowEpochMs = now,
                    language = currentLanguage,
                    desiredRetention = currentSettings.desiredRetention
                )
                _uiState.update { state ->
                    state.copy(
                        cards = restoredQueue,
                        currentIndex = snapshot.currentIndexBefore.coerceIn(0, (restoredQueue.size - 1).coerceAtLeast(0)),
                        totalCount = snapshot.totalCountBefore,
                        completedCount = snapshot.completedCountBefore,
                        isRevealed = false,
                        canUndo = hasUndo,
                        isDone = restoredQueue.isEmpty(),
                        intervals = restoredIntervals
                    )
                }
            } finally {
                isMutating.set(false)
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
        synchronized(undoStack) {
            val updatedSnapshots = undoStack.map { snapshot ->
                val updatedCard = if (snapshot.card.id == cardId) {
                    snapshot.card.copy(note = cleanNote)
                } else {
                    snapshot.card
                }
                val updatedQueue = snapshot.queueBefore.map { item ->
                    if (item.id == cardId) item.copy(note = cleanNote) else item
                }
                snapshot.copy(card = updatedCard, queueBefore = updatedQueue)
            }
            undoStack.clear()
            updatedSnapshots.forEach(undoStack::addLast)
        }
        synchronized(latestNoteByCardId) {
            nextNoteVersion += 1L
            latestNoteByCardId[cardId] = nextNoteVersion to cleanNote
        }
        viewModelScope.launch(Dispatchers.IO) {
            noteSaveMutex.withLock {
                val entry = synchronized(latestNoteByCardId) {
                    latestNoteByCardId[cardId]
                } ?: return@withLock
                flashcardRepository.updateCardNote(cardId, entry.second, clockMs())
                synchronized(latestNoteByCardId) {
                    if (latestNoteByCardId[cardId]?.first == entry.first) {
                        latestNoteByCardId.remove(cardId)
                    }
                }
            }
        }
    }

    fun onArchiveCard(cardId: Long) {
        val snapshotState = _uiState.value
        val idx = snapshotState.cards.indexOfFirst { it.id == cardId }
        if (idx < 0) return
        if (!isMutating.compareAndSet(false, true)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = clockMs()
                flashcardRepository.archiveCardById(cardId, now)
                synchronized(undoStack) {
                    undoStack.clear()
                }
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
                        canUndo = false,
                        isDone = remaining.isEmpty(),
                        intervals = nextIntervals
                    )
                }
            } finally {
                isMutating.set(false)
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
