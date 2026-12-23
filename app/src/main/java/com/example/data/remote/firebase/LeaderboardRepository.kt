package com.example.data.remote.firebase

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.data.SharedJsonProvider
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.LeaderboardPreferences
import com.example.data.local.dao.StudyStatsDao
import com.example.data.local.entity.StudyStatsEntity
import com.example.domain.model.StudyProgressCalculator
import com.example.ui.common.LocalDayUtil
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.decodeFromStream
import java.io.File
import java.util.TimeZone

@Keep
@IgnoreExtraProperties
@Immutable
@Serializable
data class LeaderboardEntry(
    val uid: String = "",
    val displayName: String = DEFAULT_DISPLAY_NAME,
    val bio: String = "",
    val avatarIcon: Int = 0,
    val avatarColor: Int = 0,
    val weeklyCookies: Int = 0,
    val totalCookies: Int = 0,
    val streakDays: Int = 0,
    val bunnyStage: Int = 1,
    val weekId: String = "",
    val updatedAt: Long = 0L,
    val newYear2026Unlocked: Boolean = false
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "displayName" to displayName,
        "bio" to bio,
        "avatarIcon" to avatarIcon,
        "avatarColor" to avatarColor,
        "weeklyCookies" to weeklyCookies,
        "totalCookies" to totalCookies,
        "streakDays" to streakDays,
        "bunnyStage" to bunnyStage,
        "weekId" to weekId,
        "updatedAt" to updatedAt,
        "newYear2026Unlocked" to newYear2026Unlocked
    )

    companion object {
        const val DEFAULT_DISPLAY_NAME = "Reader"
        const val TOP_LIMIT = 30L
    }
}

@Immutable
@Serializable
data class LeaderboardBoardData(
    val entries: List<LeaderboardEntry> = emptyList(),
    val ownEntry: LeaderboardEntry? = null,
    val ownRank: Int? = null,
    val weekId: String = "",
    val fetchedAtMillis: Long = 0L
)

@Serializable
private data class LeaderboardDiskCache(
    val weekly: LeaderboardBoardData? = null,
    val allTime: LeaderboardBoardData? = null
)

private data class SyncPayloadSignature(
    val uid: String,
    val displayName: String,
    val bio: String,
    val avatarIcon: Int,
    val avatarColor: Int,
    val weeklyCookies: Int,
    val totalCookies: Int,
    val streakDays: Int,
    val bunnyStage: Int,
    val weekId: String,
    val newYear2026Unlocked: Boolean
)

/**
 * Firestore repository for the `leaderboard/{uid}` collection.
 * - Respects `leaderboardEnabled` (performs zero Firestore reads/writes when disabled).
 * - Applies Monday 04:00 AM Study-Week rollover guard so stale `lastResetWeekId` uploads 0 weeklyCookies.
 * - Never overwrites a saved custom `leaderboardDisplayName`.
 * - Checks `FirebaseApp.getApps(context).isNotEmpty()` before touching FirebaseFirestore so offline mode,
 *   unit tests, and builds without `google-services.json` never crash.
 */
class LeaderboardRepository(
    context: Context,
    private val studyStatsDao: StudyStatsDao,
    private val dataStore: ApiKeyDataStore,
    private val authManager: LeaderboardAuthManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val timeZone: TimeZone = TimeZone.getDefault()
) {
    private val appContext = context.applicationContext
    private val backgroundScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _weeklyBoardCache = MutableStateFlow<LeaderboardBoardData?>(null)
    val weeklyBoardFlow: StateFlow<LeaderboardBoardData?> = _weeklyBoardCache.asStateFlow()

    private val _allTimeBoardCache = MutableStateFlow<LeaderboardBoardData?>(null)
    val allTimeBoardFlow: StateFlow<LeaderboardBoardData?> = _allTimeBoardCache.asStateFlow()

    private val cacheLock = Any()
    private val diskWriteLock = Any()
    private val syncMutex = Mutex()

    private var diskCacheLoaded: Boolean = false
    private var cacheGeneration: Long = 0L
    private var lastSyncedSignature: SyncPayloadSignature? = null

    @Volatile
    private var lastWeeklyFetchedAtMillis: Long = 0L

    @Volatile
    private var lastAllTimeFetchedAtMillis: Long = 0L

    init {
        backgroundScope.launch {
            ensureDiskCacheLoaded()
        }
    }

    fun lastWeeklyFetchedAtMillis(): Long = lastWeeklyFetchedAtMillis

    fun lastAllTimeFetchedAtMillis(): Long = lastAllTimeFetchedAtMillis

    fun isFirestoreAvailable(): Boolean {
        return runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }
            .getOrDefault(false)
    }

    internal suspend fun ensureDiskCacheLoaded() {
        val alreadyLoaded = synchronized(cacheLock) { diskCacheLoaded }
        if (alreadyLoaded) return
        withContext(ioDispatcher) {
            ensureDiskCacheLoadedSync()
        }
    }

    private fun ensureDiskCacheLoadedSync() {
        synchronized(cacheLock) {
            if (diskCacheLoaded) return
            diskCacheLoaded = true
            val file = cacheFile()
            if (!file.exists()) return
            val decoded = runCatching {
                @OptIn(ExperimentalSerializationApi::class)
                file.inputStream().buffered().use { input ->
                    SharedJsonProvider.json.decodeFromStream<LeaderboardDiskCache>(input)
                }
            }.getOrNull() ?: return

            val currentWeekId = LocalDayUtil.studyIsoWeekId(clockMillis(), timeZone)
            val validWeekly = decoded.weekly?.takeIf { board ->
                board.weekId == currentWeekId
            }
            val validAllTime = decoded.allTime
            if (_weeklyBoardCache.value == null && validWeekly != null) {
                _weeklyBoardCache.value = validWeekly
                lastWeeklyFetchedAtMillis = validWeekly.fetchedAtMillis.coerceAtLeast(0L)
            }
            if (_allTimeBoardCache.value == null && validAllTime != null) {
                _allTimeBoardCache.value = validAllTime
                lastAllTimeFetchedAtMillis = validAllTime.fetchedAtMillis.coerceAtLeast(0L)
            }
        }
    }

    private fun snapshotDiskCacheLocked(): Pair<LeaderboardDiskCache, Long> {
        cacheGeneration += 1L
        val payload = LeaderboardDiskCache(
            weekly = _weeklyBoardCache.value,
            allTime = _allTimeBoardCache.value
        )
        return payload to cacheGeneration
    }

    private fun writeDiskCache(payload: LeaderboardDiskCache, generation: Long) {
        synchronized(diskWriteLock) {
            val isLatest = synchronized(cacheLock) { cacheGeneration == generation }
            if (!isLatest) return
            runCatching {
                val dir = appContext.filesDir
                if (!dir.exists()) dir.mkdirs()
                val tempFile = File(dir, "$CACHE_FILE_NAME.tmp")
                val targetFile = cacheFile()
                val encoded = SharedJsonProvider.json.encodeToString(payload)
                tempFile.outputStream().bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write(encoded)
                    writer.flush()
                }
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
            }.onFailure { error ->
                Log.w(TAG, "Failed persisting leaderboard disk cache: ${error.message}")
            }
        }
    }

    private fun cacheFile(): File = File(appContext.filesDir, CACHE_FILE_NAME)

    suspend fun clearCache() = withContext(ioDispatcher) {
        val clearedGeneration = synchronized(cacheLock) {
            diskCacheLoaded = true
            cacheGeneration += 1L
            _weeklyBoardCache.value = null
            _allTimeBoardCache.value = null
            lastWeeklyFetchedAtMillis = 0L
            lastAllTimeFetchedAtMillis = 0L
            lastSyncedSignature = null
            cacheGeneration
        }
        synchronized(cacheLock) {
            if (cacheGeneration == clearedGeneration) {
                runCatching { cacheFile().delete() }
                runCatching { File(appContext.filesDir, "$CACHE_FILE_NAME.tmp").delete() }
            }
        }
    }

    internal fun seedBoardCacheForTest(
        weekly: LeaderboardBoardData? = _weeklyBoardCache.value,
        allTime: LeaderboardBoardData? = _allTimeBoardCache.value,
        weeklyFetchedAtMillis: Long = weekly?.fetchedAtMillis ?: 0L,
        allTimeFetchedAtMillis: Long = allTime?.fetchedAtMillis ?: 0L,
        persistToDisk: Boolean = false
    ) {
        val pendingWrite = synchronized(cacheLock) {
            diskCacheLoaded = true
            _weeklyBoardCache.value = weekly
            _allTimeBoardCache.value = allTime
            lastWeeklyFetchedAtMillis = weeklyFetchedAtMillis
            lastAllTimeFetchedAtMillis = allTimeFetchedAtMillis
            if (persistToDisk) snapshotDiskCacheLocked() else null
        }
        if (pendingWrite != null) {
            writeDiskCache(pendingWrite.first, pendingWrite.second)
        }
    }

    /**
     * Triggers a quiet background upload on [ioDispatcher] without blocking callers.
     */
    fun syncQuietly(force: Boolean = false) {
        backgroundScope.launch {
            runCatching { syncCurrentUserStats(force = force) }
        }
    }

    /**
     * Uploads the signed-in user's stats and profile to `leaderboard/{uid}` on [ioDispatcher].
     * Returns `Result.success(false)` with zero Firestore I/O if `leaderboardEnabled == false`,
     * user is signed out, Firebase is unconfigured, or payload matches the last sync.
     */
    suspend fun syncCurrentUserStats(force: Boolean = false): Result<Boolean> = withContext(ioDispatcher) {
        syncMutex.withLock {
            val prefs = dataStore.getLeaderboardPreferences()
            if (!prefs.leaderboardEnabled) {
                return@withLock Result.success(false)
            }
            val authUser = authManager.currentUser() ?: return@withLock Result.success(false)
            val db = getFirestoreOrNull() ?: return@withLock Result.success(false)

            val nowMillis = clockMillis()
            val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
            val stats = studyStatsDao.getStats() ?: StudyStatsEntity(
                id = StudyStatsEntity.SINGLETON_ID,
                totalCookies = StudyProgressCalculator.WELCOME_BITE_COOKIES,
                lastResetWeekId = currentWeekId,
                maxObservedEpochMillis = nowMillis,
                updatedAt = nowMillis
            )

            val payload = buildUploadPayload(
                uid = authUser.uid,
                prefs = prefs,
                fallbackAuthDisplayName = authUser.displayName,
                stats = stats,
                nowMillis = nowMillis,
                timeZone = timeZone
            )

            val signature = payload.toSignature()
            val (alreadySynced, syncGeneration) = synchronized(cacheLock) {
                (!force && signature == lastSyncedSignature) to cacheGeneration
            }
            if (alreadySynced) {
                return@withLock Result.success(false)
            }

            return@withLock try {
                val isBanned = db.collection(FirestoreAdminGateway.COLLECTION_BANNED_USERS)
                    .document(authUser.uid)
                    .get()
                    .awaitFirestore()
                    .exists()
                if (isBanned) {
                    Log.w(TAG, "Leaderboard sync blocked: uid=${authUser.uid} is banned")
                    return@withLock Result.success(false)
                }

                db.collection(COLLECTION_LEADERBOARD)
                    .document(authUser.uid)
                    .set(payload.toFirestoreMap())
                    .awaitFirestore()
                synchronized(cacheLock) {
                    if (cacheGeneration == syncGeneration) {
                        lastSyncedSignature = signature
                    }
                }
                Result.success(true)
            } catch (te: TimeoutCancellationException) {
                Log.w(TAG, "Leaderboard sync timed out for uid=${authUser.uid}: ${te.message}")
                Result.failure(te)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Leaderboard sync skipped/failed for uid=${authUser.uid}: ${e.message}")
                Result.failure(e)
            }
        }
    }

    /**
     * Fetches Top 30 Weekly leaderboard (`whereEqualTo("weekId", currentStudyWeekId)` ordered by
     * `weeklyCookies` DESC) plus own `leaderboard/{uid}` document if outside Top 30.
     * Performs zero Firestore reads when `leaderboardEnabled == false`.
     */
    suspend fun fetchWeeklyLeaderboard(forceRefresh: Boolean = false): Result<LeaderboardBoardData> =
        withContext(ioDispatcher) {
            val prefs = dataStore.getLeaderboardPreferences()
            if (!prefs.leaderboardEnabled) {
                return@withContext Result.success(LeaderboardBoardData())
            }

            ensureDiskCacheLoadedSync()

            val nowMillis = clockMillis()
            val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
            val cached = _weeklyBoardCache.value
            val isFreshCache = cached != null &&
                cached.weekId == currentWeekId &&
                cached.fetchedAtMillis > 0L &&
                (nowMillis - cached.fetchedAtMillis) in 0L until CACHE_TTL_MILLIS
            if (!forceRefresh && isFreshCache) {
                return@withContext Result.success(cached)
            }

            val db = getFirestoreOrNull() ?: return@withContext Result.success(
                cached ?: LeaderboardBoardData(weekId = currentWeekId)
            )

            return@withContext try {
                val querySnapshot = db.collection(COLLECTION_LEADERBOARD)
                    .whereEqualTo("weekId", currentWeekId)
                    .orderBy("weeklyCookies", Query.Direction.DESCENDING)
                    .limit(LeaderboardEntry.TOP_LIMIT)
                    .get()
                    .awaitFirestore()

                val topEntries = querySnapshot.documents.mapNotNull { doc ->
                    documentToEntry(doc, expectedStudyWeekId = currentWeekId)
                }

                val currentUid = authManager.currentUserId()
                val inTopIndex = if (currentUid != null) {
                    topEntries.indexOfFirst { it.uid == currentUid }
                } else {
                    -1
                }

                val (ownEntry, ownRank) = resolveOwnEntryAndRank(
                    db = db,
                    currentUid = currentUid,
                    topEntries = topEntries,
                    inTopIndex = inTopIndex,
                    expectedStudyWeekId = currentWeekId,
                    scoreSelector = { it.weeklyCookies.coerceAtLeast(0) }
                )

                val board = LeaderboardBoardData(
                    entries = topEntries,
                    ownEntry = ownEntry,
                    ownRank = ownRank,
                    weekId = currentWeekId,
                    fetchedAtMillis = nowMillis
                )
                val (payload, generation) = synchronized(cacheLock) {
                    diskCacheLoaded = true
                    lastWeeklyFetchedAtMillis = nowMillis
                    _weeklyBoardCache.value = board
                    snapshotDiskCacheLocked()
                }
                writeDiskCache(payload, generation)
                Result.success(board)
            } catch (te: TimeoutCancellationException) {
                Log.w(TAG, "Weekly leaderboard fetch timed out: ${te.message}")
                Result.failure(te)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Weekly leaderboard fetch failed: ${e.message}")
                Result.failure(e)
            }
        }

    /**
     * Fetches Top 30 All-Time leaderboard ordered by `totalCookies` DESC plus own
     * `leaderboard/{uid}` document if outside Top 30.
     * Performs zero Firestore reads when `leaderboardEnabled == false`.
     */
    suspend fun fetchAllTimeLeaderboard(forceRefresh: Boolean = false): Result<LeaderboardBoardData> =
        withContext(ioDispatcher) {
            val prefs = dataStore.getLeaderboardPreferences()
            if (!prefs.leaderboardEnabled) {
                return@withContext Result.success(LeaderboardBoardData())
            }

            ensureDiskCacheLoadedSync()

            val nowMillis = clockMillis()
            val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
            val cached = _allTimeBoardCache.value
            val isFreshCache = cached != null &&
                cached.fetchedAtMillis > 0L &&
                (nowMillis - cached.fetchedAtMillis) in 0L until CACHE_TTL_MILLIS
            if (!forceRefresh && isFreshCache) {
                return@withContext Result.success(cached)
            }

            val db = getFirestoreOrNull() ?: return@withContext Result.success(
                cached ?: LeaderboardBoardData(weekId = currentWeekId)
            )

            return@withContext try {
                val querySnapshot = db.collection(COLLECTION_LEADERBOARD)
                    .orderBy("totalCookies", Query.Direction.DESCENDING)
                    .limit(LeaderboardEntry.TOP_LIMIT)
                    .get()
                    .awaitFirestore()

                val topEntries = querySnapshot.documents.mapNotNull { doc ->
                    documentToEntry(doc, expectedStudyWeekId = currentWeekId)
                }

                val currentUid = authManager.currentUserId()
                val inTopIndex = if (currentUid != null) {
                    topEntries.indexOfFirst { it.uid == currentUid }
                } else {
                    -1
                }

                val (ownEntry, ownRank) = resolveOwnEntryAndRank(
                    db = db,
                    currentUid = currentUid,
                    topEntries = topEntries,
                    inTopIndex = inTopIndex,
                    expectedStudyWeekId = currentWeekId,
                    scoreSelector = { it.totalCookies.coerceAtLeast(0) }
                )

                val board = LeaderboardBoardData(
                    entries = topEntries,
                    ownEntry = ownEntry,
                    ownRank = ownRank,
                    weekId = currentWeekId,
                    fetchedAtMillis = nowMillis
                )
                val (payload, generation) = synchronized(cacheLock) {
                    diskCacheLoaded = true
                    lastAllTimeFetchedAtMillis = nowMillis
                    _allTimeBoardCache.value = board
                    snapshotDiskCacheLocked()
                }
                writeDiskCache(payload, generation)
                Result.success(board)
            } catch (te: TimeoutCancellationException) {
                Log.w(TAG, "All-time leaderboard fetch timed out: ${te.message}")
                Result.failure(te)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "All-time leaderboard fetch failed: ${e.message}")
                Result.failure(e)
            }
        }

    private suspend fun resolveOwnEntryAndRank(
        db: FirebaseFirestore,
        currentUid: String?,
        topEntries: List<LeaderboardEntry>,
        inTopIndex: Int,
        expectedStudyWeekId: String,
        scoreSelector: (LeaderboardEntry) -> Int
    ): Pair<LeaderboardEntry?, Int?> {
        if (inTopIndex >= 0) {
            val rank = competitionRankForIndex(topEntries, inTopIndex, scoreSelector)
            return topEntries[inTopIndex] to rank
        }
        if (currentUid == null) {
            return null to null
        }
        val ownDoc = try {
            db.collection(COLLECTION_LEADERBOARD)
                .document(currentUid)
                .get()
                .awaitFirestore()
        } catch (te: TimeoutCancellationException) {
            Log.w(TAG, "Timed out fetching own leaderboard document for uid=$currentUid: ${te.message}")
            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching own leaderboard document for uid=$currentUid: ${e.message}")
            null
        }
        val parsedOwn = ownDoc
            ?.takeIf { it.exists() }
            ?.let { documentToEntry(it, expectedStudyWeekId = expectedStudyWeekId) }
        return parsedOwn to null
    }

    internal suspend fun <T> runWithFirestoreTimeout(
        timeoutMillis: Long = FIRESTORE_TIMEOUT_MS,
        block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(withTimeout(timeoutMillis) { block() })
        } catch (te: TimeoutCancellationException) {
            Result.failure(te)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun <T> Task<T>.awaitFirestore(
        timeoutMillis: Long = FIRESTORE_TIMEOUT_MS
    ): T = withTimeout(timeoutMillis) {
        awaitTask()
    }

    private fun getFirestoreOrNull(): FirebaseFirestore? {
        if (!isFirestoreAvailable()) return null
        return runCatching {
            val dbIdRes = appContext.resources.getIdentifier(
                "firestore_database_id",
                "string",
                appContext.packageName
            )
            val customDbId = if (dbIdRes != 0) {
                appContext.getString(dbIdRes).trim().takeIf { it.isNotEmpty() }
            } else {
                null
            }
            if (customDbId != null) {
                FirebaseFirestore.getInstance(customDbId)
            } else {
                FirebaseFirestore.getInstance()
            }
        }.getOrNull()
    }

    private fun LeaderboardEntry.toSignature(): SyncPayloadSignature = SyncPayloadSignature(
        uid = uid,
        displayName = displayName,
        bio = bio,
        avatarIcon = avatarIcon,
        avatarColor = avatarColor,
        weeklyCookies = weeklyCookies,
        totalCookies = totalCookies,
        streakDays = streakDays,
        bunnyStage = bunnyStage,
        weekId = weekId,
        newYear2026Unlocked = newYear2026Unlocked
    )

    companion object {
        const val COLLECTION_LEADERBOARD = "leaderboard"
        internal const val CACHE_FILE_NAME = "leaderboard_cache.json"
        internal const val CACHE_TTL_MILLIS = 60_000L
        internal const val FIRESTORE_TIMEOUT_MS = 10_000L
        private const val TAG = "LeaderboardRepo"

        /**
         * Computes standard competition ranking (`1, 1, 3`) for the entry at [targetIndex]
         * within [entries] using [scoreSelector].
         */
        internal fun competitionRankForIndex(
            entries: List<LeaderboardEntry>,
            targetIndex: Int,
            scoreSelector: (LeaderboardEntry) -> Int
        ): Int? {
            if (targetIndex !in entries.indices) return null
            val targetScore = scoreSelector(entries[targetIndex])
            val firstWithSameScore = entries.indexOfFirst { scoreSelector(it) == targetScore }
            return if (firstWithSameScore >= 0) firstWithSameScore + 1 else targetIndex + 1
        }

        /**
         * Builds the sanitized Firestore upload payload using the 04:00 AM study-day ISO week and
         * Monday 04:00 AM rollover guard: if [StudyStatsEntity.lastResetWeekId] differs from
         * `LocalDayUtil.studyIsoWeekId(nowMillis)`, `weeklyCookies` is uploaded as `0`.
         */
        fun buildUploadPayload(
            uid: String,
            prefs: LeaderboardPreferences,
            fallbackAuthDisplayName: String?,
            stats: StudyStatsEntity,
            nowMillis: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): LeaderboardEntry {
            val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
            val summary = StudyProgressCalculator.calculate(
                snapshot = stats.toDomain(),
                nowMillis = nowMillis,
                timeZone = timeZone
            )

            // Monday 04:00 AM Rollover Guard: never upload last week's cookies into a new week
            val guardedWeeklyCookies = if (stats.lastResetWeekId != currentWeekId) {
                0
            } else {
                summary.weeklyCookies.coerceAtLeast(0)
            }

            // Never overwrite a saved custom displayName; fall back to Google displayName only when blank
            val rawName = prefs.leaderboardDisplayName.ifBlank { fallbackAuthDisplayName.orEmpty() }
            val safeName = LeaderboardPreferences.sanitizeDisplayName(rawName)
                .ifBlank { LeaderboardEntry.DEFAULT_DISPLAY_NAME }

            val safeTotalCookies = maxOf(
                summary.totalCookies.coerceAtLeast(0),
                guardedWeeklyCookies
            )

            return LeaderboardEntry(
                uid = uid.trim(),
                displayName = safeName,
                bio = LeaderboardPreferences.sanitizeBio(prefs.leaderboardBio),
                avatarIcon = LeaderboardPreferences.clampAvatarIndex(prefs.leaderboardAvatarIcon),
                avatarColor = LeaderboardPreferences.clampAvatarIndex(prefs.leaderboardAvatarColor),
                weeklyCookies = guardedWeeklyCookies,
                totalCookies = safeTotalCookies,
                streakDays = summary.currentStreakDays.coerceAtLeast(0),
                bunnyStage = (summary.stage.index + 1).coerceIn(1, 5),
                weekId = currentWeekId,
                updatedAt = nowMillis.coerceAtLeast(0L),
                newYear2026Unlocked = prefs.newYear2026Unlocked
            )
        }

        internal fun documentToEntry(
            doc: DocumentSnapshot,
            expectedStudyWeekId: String? = null,
            nowMillis: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): LeaderboardEntry? {
            if (!doc.exists()) return null
            val docUid = doc.getString("uid")?.trim().takeUnless { it.isNullOrEmpty() } ?: doc.id
            if (docUid.isBlank()) return null

            val rawName = doc.getString("displayName").orEmpty()
            val safeName = LeaderboardPreferences.sanitizeDisplayName(rawName)
                .ifBlank { LeaderboardEntry.DEFAULT_DISPLAY_NAME }
            val safeBio = LeaderboardPreferences.sanitizeBio(doc.getString("bio").orEmpty())
            val safeIcon = LeaderboardPreferences.clampAvatarIndex(
                (doc.get("avatarIcon") as? Number)?.toInt() ?: 0
            )
            val safeColor = LeaderboardPreferences.clampAvatarIndex(
                (doc.get("avatarColor") as? Number)?.toInt() ?: 0
            )
            val docWeekId = doc.getString("weekId")?.trim().orEmpty()
            val rawWeeklyCookies = ((doc.get("weeklyCookies") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val effectiveWeeklyCookies = if (expectedStudyWeekId != null && docWeekId != expectedStudyWeekId) {
                0
            } else {
                rawWeeklyCookies
            }
            val totalCookies = ((doc.get("totalCookies") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val rawStreakDays = ((doc.get("streakDays") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val bunnyStage = ((doc.get("bunnyStage") as? Number)?.toInt() ?: 1).coerceIn(1, 5)
            val updatedAt = when (val raw = doc.get("updatedAt")) {
                is Number -> raw.toLong().coerceAtLeast(0L)
                is Timestamp -> raw.toDate().time.coerceAtLeast(0L)
                else -> 0L
            }
            val streakDays = if (
                rawStreakDays > 0 &&
                updatedAt > 0L &&
                LocalDayUtil.studyDayEpochDay(updatedAt, timeZone) <
                LocalDayUtil.studyDayEpochDay(nowMillis, timeZone) - 1L
            ) {
                0
            } else {
                rawStreakDays
            }

            return LeaderboardEntry(
                uid = docUid,
                displayName = safeName,
                bio = safeBio,
                avatarIcon = safeIcon,
                avatarColor = safeColor,
                weeklyCookies = effectiveWeeklyCookies,
                totalCookies = totalCookies,
                streakDays = streakDays,
                bunnyStage = bunnyStage,
                weekId = docWeekId,
                updatedAt = updatedAt,
                newYear2026Unlocked = doc.getBoolean("newYear2026Unlocked") ?: false
            )
        }
    }
}
