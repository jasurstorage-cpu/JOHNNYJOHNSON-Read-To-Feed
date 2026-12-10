package com.example.data.remote.firebase

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.data.local.ApiKeyDataStore
import com.example.data.local.LeaderboardPreferences
import com.example.data.local.dao.StudyStatsDao
import com.example.data.local.entity.StudyStatsEntity
import com.example.domain.model.StudyProgressCalculator
import com.example.ui.common.LocalDayUtil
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

@Keep
@IgnoreExtraProperties
@Immutable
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
    val updatedAt: Long = 0L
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
        "updatedAt" to updatedAt
    )

    companion object {
        const val DEFAULT_DISPLAY_NAME = "Reader"
        const val TOP_LIMIT = 30L
    }
}

@Immutable
data class LeaderboardBoardData(
    val entries: List<LeaderboardEntry> = emptyList(),
    val ownEntry: LeaderboardEntry? = null,
    val ownRank: Int? = null,
    val weekId: String = "",
    val fetchedAtMillis: Long = 0L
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
    val weekId: String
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

    @Volatile
    private var lastSyncedSignature: SyncPayloadSignature? = null

    fun isFirestoreAvailable(): Boolean {
        return runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }
            .getOrDefault(false)
    }

    fun clearCache() {
        _weeklyBoardCache.value = null
        _allTimeBoardCache.value = null
        lastSyncedSignature = null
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
        val prefs = dataStore.getLeaderboardPreferences()
        if (!prefs.leaderboardEnabled) {
            return@withContext Result.success(false)
        }
        val authUser = authManager.currentUser() ?: return@withContext Result.success(false)
        val db = getFirestoreOrNull() ?: return@withContext Result.success(false)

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
        if (!force && signature == lastSyncedSignature) {
            return@withContext Result.success(false)
        }

        return@withContext try {
            db.collection(COLLECTION_LEADERBOARD)
                .document(authUser.uid)
                .set(payload.toFirestoreMap())
                .awaitTask()
            lastSyncedSignature = signature
            Result.success(true)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Leaderboard sync skipped/failed for uid=${authUser.uid}: ${e.message}")
            Result.failure(e)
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

            val nowMillis = clockMillis()
            val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
            val cached = _weeklyBoardCache.value
            if (!forceRefresh && cached != null && cached.weekId == currentWeekId) {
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
                    .awaitTask()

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
                    expectedStudyWeekId = currentWeekId
                )

                val board = LeaderboardBoardData(
                    entries = topEntries,
                    ownEntry = ownEntry,
                    ownRank = ownRank,
                    weekId = currentWeekId,
                    fetchedAtMillis = nowMillis
                )
                _weeklyBoardCache.value = board
                Result.success(board)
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

            val nowMillis = clockMillis()
            val currentWeekId = LocalDayUtil.studyIsoWeekId(nowMillis, timeZone)
            val cached = _allTimeBoardCache.value
            if (!forceRefresh && cached != null) {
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
                    .awaitTask()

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
                    expectedStudyWeekId = currentWeekId
                )

                val board = LeaderboardBoardData(
                    entries = topEntries,
                    ownEntry = ownEntry,
                    ownRank = ownRank,
                    weekId = currentWeekId,
                    fetchedAtMillis = nowMillis
                )
                _allTimeBoardCache.value = board
                Result.success(board)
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
        expectedStudyWeekId: String
    ): Pair<LeaderboardEntry?, Int?> {
        if (inTopIndex >= 0) {
            return topEntries[inTopIndex] to (inTopIndex + 1)
        }
        if (currentUid == null) {
            return null to null
        }
        val ownDoc = try {
            db.collection(COLLECTION_LEADERBOARD)
                .document(currentUid)
                .get()
                .awaitTask()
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
        weekId = weekId
    )

    companion object {
        const val COLLECTION_LEADERBOARD = "leaderboard"
        private const val TAG = "LeaderboardRepo"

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

            return LeaderboardEntry(
                uid = uid.trim(),
                displayName = safeName,
                bio = LeaderboardPreferences.sanitizeBio(prefs.leaderboardBio),
                avatarIcon = LeaderboardPreferences.clampAvatarIndex(prefs.leaderboardAvatarIcon),
                avatarColor = LeaderboardPreferences.clampAvatarIndex(prefs.leaderboardAvatarColor),
                weeklyCookies = guardedWeeklyCookies,
                totalCookies = summary.totalCookies.coerceAtLeast(0),
                streakDays = summary.currentStreakDays.coerceAtLeast(0),
                bunnyStage = (summary.stage.index + 1).coerceIn(1, 5),
                weekId = currentWeekId,
                updatedAt = nowMillis.coerceAtLeast(0L)
            )
        }

        internal fun documentToEntry(
            doc: DocumentSnapshot,
            expectedStudyWeekId: String? = null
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
            val streakDays = ((doc.get("streakDays") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val bunnyStage = ((doc.get("bunnyStage") as? Number)?.toInt() ?: 1).coerceIn(1, 5)
            val updatedAt = when (val raw = doc.get("updatedAt")) {
                is Number -> raw.toLong().coerceAtLeast(0L)
                is Timestamp -> raw.toDate().time.coerceAtLeast(0L)
                else -> 0L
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
                updatedAt = updatedAt
            )
        }
    }
}
