package com.example.data.remote.firebase

import android.content.Context
import android.util.Log
import com.example.data.SharedJsonProvider
import com.example.ui.common.LocalDayUtil
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.TimeZone

internal interface AdminRemoteGateway {
    fun isAvailable(): Boolean
    suspend fun isAdminDocumentPresent(uid: String): Boolean
    suspend fun fetchAnnouncement(): GlobalAnnouncementConfig
    suspend fun fetchMaintenance(): MaintenanceConfig
    suspend fun fetchUpdatePrompt(): UpdatePromptConfig
    suspend fun fetchWeeklyChallenge(): WeeklyChallengeConfig
    suspend fun fetchNewYearEvent(): NewYearEventConfig
    suspend fun saveAnnouncement(config: GlobalAnnouncementConfig)
    suspend fun saveMaintenance(config: MaintenanceConfig)
    suspend fun saveUpdatePrompt(config: UpdatePromptConfig)
    suspend fun saveWeeklyChallenge(config: WeeklyChallengeConfig)
    suspend fun saveNewYearEvent(config: NewYearEventConfig)
    suspend fun fetchLeaderboardEntries(currentWeekId: String): List<LeaderboardEntry>
    suspend fun fetchBannedUsers(): List<BanRecord>
    suspend fun updateReaderStats(
        uid: String,
        weeklyCookies: Int,
        totalCookies: Int,
        streakDays: Int,
        weekId: String,
        updatedAt: Long
    )
    suspend fun clearReaderBio(uid: String, updatedAt: Long)
    suspend fun resetReaderDisplayName(uid: String, defaultName: String, updatedAt: Long)
    suspend fun deleteLeaderboardEntry(uid: String)
    suspend fun banUser(record: BanRecord)
    suspend fun unbanUser(uid: String)
}

internal class FirestoreAdminGateway(
    context: Context
) : AdminRemoteGateway {
    private val appContext = context.applicationContext

    override fun isAvailable(): Boolean {
        return runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }
            .getOrDefault(false)
    }

    private fun dbOrThrow(): FirebaseFirestore {
        if (!isAvailable()) {
            throw IllegalStateException("FirebaseApp not initialized")
        }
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
        return if (customDbId != null) {
            FirebaseFirestore.getInstance(customDbId)
        } else {
            FirebaseFirestore.getInstance()
        }
    }

    override suspend fun isAdminDocumentPresent(uid: String): Boolean {
        val db = dbOrThrow()
        val doc = db.collection(COLLECTION_ADMINS)
            .document(uid)
            .get()
            .awaitTask()
        return doc.exists()
    }

    override suspend fun fetchAnnouncement(): GlobalAnnouncementConfig {
        val db = dbOrThrow()
        val doc = db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_ANNOUNCEMENT)
            .get()
            .awaitTask()
        if (!doc.exists()) return GlobalAnnouncementConfig()
        return GlobalAnnouncementConfig(
            enabled = doc.getBoolean("enabled") ?: false,
            messageEn = doc.getString("messageEn")?.trim().orEmpty(),
            messageRu = doc.getString("messageRu")?.trim().orEmpty(),
            updatedAt = doc.readTimestampMillis("updatedAt")
        )
    }

    override suspend fun fetchMaintenance(): MaintenanceConfig {
        val db = dbOrThrow()
        val doc = db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_MAINTENANCE)
            .get()
            .awaitTask()
        if (!doc.exists()) return MaintenanceConfig()
        return MaintenanceConfig(
            enabled = doc.getBoolean("enabled") ?: false,
            messageEn = doc.getString("messageEn")?.trim().orEmpty(),
            messageRu = doc.getString("messageRu")?.trim().orEmpty(),
            updatedAt = doc.readTimestampMillis("updatedAt")
        )
    }

    override suspend fun fetchUpdatePrompt(): UpdatePromptConfig {
        val db = dbOrThrow()
        val doc = db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_UPDATE)
            .get()
            .awaitTask()
        if (!doc.exists()) return UpdatePromptConfig()
        return UpdatePromptConfig(
            enabled = doc.getBoolean("enabled") ?: false,
            minVersionCode = ((doc.get("minVersionCode") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            downloadUrl = doc.getString("downloadUrl")?.trim().orEmpty(),
            updatedAt = doc.readTimestampMillis("updatedAt")
        )
    }

    override suspend fun fetchWeeklyChallenge(): WeeklyChallengeConfig {
        val db = dbOrThrow()
        val doc = db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_WEEKLY_CHALLENGE)
            .get()
            .awaitTask()
        if (!doc.exists()) return WeeklyChallengeConfig()
        val rawTarget = (doc.get("targetCookies") as? Number)?.toInt()
            ?: WeeklyChallengeConfig.DEFAULT_TARGET_COOKIES
        val safeTarget = rawTarget.coerceIn(
            WeeklyChallengeConfig.MIN_TARGET_COOKIES,
            WeeklyChallengeConfig.MAX_TARGET_COOKIES
        )
        return WeeklyChallengeConfig(
            targetCookies = safeTarget,
            titleEn = doc.getString("titleEn")?.trim().orEmpty(),
            titleRu = doc.getString("titleRu")?.trim().orEmpty(),
            updatedAt = doc.readTimestampMillis("updatedAt")
        )
    }

    override suspend fun fetchNewYearEvent(): NewYearEventConfig {
        val db = dbOrThrow()
        val doc = db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_NEW_YEAR_EVENT)
            .get()
            .awaitTask()
        if (!doc.exists()) return NewYearEventConfig()
        val rawTarget = (doc.get("targetCookies") as? Number)?.toInt()
            ?: NewYearEventConfig.DEFAULT_TARGET_COOKIES
        val safeTarget = rawTarget.coerceIn(
            NewYearEventConfig.MIN_TARGET_COOKIES,
            NewYearEventConfig.MAX_TARGET_COOKIES
        )
        val rawDate = doc.getString("endDateIso")?.trim().orEmpty()
        val safeDate = if (NewYearEventConfig.isValidIsoDate(rawDate)) {
            rawDate
        } else {
            NewYearEventConfig.DEFAULT_END_DATE_ISO
        }
        return NewYearEventConfig(
            enabled = doc.getBoolean("enabled") ?: false,
            endDateIso = safeDate,
            targetCookies = safeTarget,
            updatedAt = doc.readTimestampMillis("updatedAt")
        )
    }

    override suspend fun saveAnnouncement(config: GlobalAnnouncementConfig) {
        val db = dbOrThrow()
        val payload = mapOf(
            "enabled" to config.enabled,
            "messageEn" to config.messageEn,
            "messageRu" to config.messageRu,
            "updatedAt" to config.updatedAt
        )
        db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_ANNOUNCEMENT)
            .set(payload)
            .awaitTask()
    }

    override suspend fun saveMaintenance(config: MaintenanceConfig) {
        val db = dbOrThrow()
        val payload = mapOf(
            "enabled" to config.enabled,
            "messageEn" to config.messageEn,
            "messageRu" to config.messageRu,
            "updatedAt" to config.updatedAt
        )
        db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_MAINTENANCE)
            .set(payload)
            .awaitTask()
    }

    override suspend fun saveUpdatePrompt(config: UpdatePromptConfig) {
        val db = dbOrThrow()
        val payload = mapOf(
            "enabled" to config.enabled,
            "minVersionCode" to config.minVersionCode,
            "downloadUrl" to config.downloadUrl,
            "updatedAt" to config.updatedAt
        )
        db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_UPDATE)
            .set(payload)
            .awaitTask()
    }

    override suspend fun saveWeeklyChallenge(config: WeeklyChallengeConfig) {
        val db = dbOrThrow()
        val payload = mapOf(
            "targetCookies" to config.effectiveTargetCookies(),
            "titleEn" to config.titleEn,
            "titleRu" to config.titleRu,
            "updatedAt" to config.updatedAt
        )
        db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_WEEKLY_CHALLENGE)
            .set(payload)
            .awaitTask()
    }

    override suspend fun saveNewYearEvent(config: NewYearEventConfig) {
        val db = dbOrThrow()
        val payload = mapOf(
            "enabled" to config.enabled,
            "endDateIso" to config.normalizedEndDateIso(),
            "targetCookies" to config.effectiveTargetCookies(),
            "updatedAt" to config.updatedAt
        )
        db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_NEW_YEAR_EVENT)
            .set(payload)
            .awaitTask()
    }

    override suspend fun fetchLeaderboardEntries(currentWeekId: String): List<LeaderboardEntry> {
        val db = dbOrThrow()
        val snapshot = db.collection(LeaderboardRepository.COLLECTION_LEADERBOARD)
            .orderBy("weeklyCookies", Query.Direction.DESCENDING)
            .limit(MAX_MODERATION_LIMIT)
            .get()
            .awaitTask()
        return snapshot.documents.mapNotNull { doc ->
            LeaderboardRepository.documentToEntry(doc, expectedStudyWeekId = currentWeekId)
        }
    }

    override suspend fun fetchBannedUsers(): List<BanRecord> {
        val db = dbOrThrow()
        val snapshot = db.collection(COLLECTION_BANNED_USERS)
            .orderBy("bannedAt", Query.Direction.DESCENDING)
            .limit(MAX_MODERATION_LIMIT)
            .get()
            .awaitTask()
        return snapshot.documents.mapNotNull { doc ->
            if (!doc.exists()) return@mapNotNull null
            val uid = doc.getString("uid")?.trim().takeUnless { it.isNullOrEmpty() } ?: doc.id
            if (uid.isBlank()) return@mapNotNull null
            BanRecord(
                uid = uid,
                reason = doc.getString("reason")?.trim().orEmpty(),
                bannedAt = doc.readTimestampMillis("bannedAt")
            )
        }
    }

    override suspend fun updateReaderStats(
        uid: String,
        weeklyCookies: Int,
        totalCookies: Int,
        streakDays: Int,
        weekId: String,
        updatedAt: Long
    ) {
        val db = dbOrThrow()
        val safeWeekly = weeklyCookies.coerceAtLeast(0)
        val safeTotal = maxOf(totalCookies.coerceAtLeast(0), safeWeekly)
        db.collection(LeaderboardRepository.COLLECTION_LEADERBOARD)
            .document(uid)
            .update(
                mapOf(
                    "weeklyCookies" to safeWeekly,
                    "totalCookies" to safeTotal,
                    "streakDays" to streakDays.coerceAtLeast(0),
                    "weekId" to weekId,
                    "updatedAt" to updatedAt
                )
            )
            .awaitTask()
    }

    override suspend fun clearReaderBio(uid: String, updatedAt: Long) {
        val db = dbOrThrow()
        db.collection(LeaderboardRepository.COLLECTION_LEADERBOARD)
            .document(uid)
            .update(
                mapOf(
                    "bio" to "",
                    "updatedAt" to updatedAt
                )
            )
            .awaitTask()
    }

    override suspend fun resetReaderDisplayName(uid: String, defaultName: String, updatedAt: Long) {
        val db = dbOrThrow()
        db.collection(LeaderboardRepository.COLLECTION_LEADERBOARD)
            .document(uid)
            .update(
                mapOf(
                    "displayName" to defaultName,
                    "updatedAt" to updatedAt
                )
            )
            .awaitTask()
    }

    override suspend fun deleteLeaderboardEntry(uid: String) {
        val db = dbOrThrow()
        db.collection(LeaderboardRepository.COLLECTION_LEADERBOARD)
            .document(uid)
            .delete()
            .awaitTask()
    }

    override suspend fun banUser(record: BanRecord) {
        val db = dbOrThrow()
        val batch = db.batch()
        batch.set(
            db.collection(COLLECTION_BANNED_USERS).document(record.uid),
            mapOf(
                "uid" to record.uid,
                "reason" to record.reason,
                "bannedAt" to record.bannedAt
            )
        )
        batch.delete(
            db.collection(LeaderboardRepository.COLLECTION_LEADERBOARD).document(record.uid)
        )
        batch.commit().awaitTask()
    }

    override suspend fun unbanUser(uid: String) {
        val db = dbOrThrow()
        db.collection(COLLECTION_BANNED_USERS)
            .document(uid)
            .delete()
            .awaitTask()
    }

    private fun DocumentSnapshot.readTimestampMillis(field: String): Long {
        return when (val raw = get(field)) {
            is Number -> raw.toLong().coerceAtLeast(0L)
            is Timestamp -> raw.toDate().time.coerceAtLeast(0L)
            else -> 0L
        }
    }

    companion object {
        const val COLLECTION_ADMINS = "admins"
        const val COLLECTION_APP_CONFIG = "app_config"
        const val COLLECTION_BANNED_USERS = "banned_users"
        const val DOC_ANNOUNCEMENT = "announcement"
        const val DOC_MAINTENANCE = "maintenance"
        const val DOC_UPDATE = "update"
        const val DOC_WEEKLY_CHALLENGE = "weekly_challenge"
        const val DOC_NEW_YEAR_EVENT = "new_year_event"
        private const val MAX_MODERATION_LIMIT = 200L
    }
}

/**
 * Server-verified admin & remote app_config repository.
 * Zero secrets, UIDs, emails, or passwords are stored in the APK.
 * Admin status is checked exclusively against `admins/{currentUid}` in Firestore and cleared immediately on sign-out.
 */
class AdminRepository internal constructor(
    private val authManager: LeaderboardAuthManager,
    private val gateway: AdminRemoteGateway,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val timeZone: TimeZone = TimeZone.getDefault(),
    observeAuthImmediately: Boolean = true,
    private val configCacheFile: File? = null,
    private val onLeaderboardMutated: (suspend () -> Unit)? = null
) {
    constructor(
        context: Context,
        authManager: LeaderboardAuthManager,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        clockMillis: () -> Long = System::currentTimeMillis,
        timeZone: TimeZone = TimeZone.getDefault(),
        onLeaderboardMutated: (suspend () -> Unit)? = null
    ) : this(
        authManager = authManager,
        gateway = FirestoreAdminGateway(context.applicationContext),
        ioDispatcher = ioDispatcher,
        clockMillis = clockMillis,
        timeZone = timeZone,
        observeAuthImmediately = true,
        configCacheFile = File(context.applicationContext.filesDir, CONFIG_CACHE_FILE_NAME),
        onLeaderboardMutated = onLeaderboardMutated
    )

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _isAdminFlow = MutableStateFlow(false)
    val isAdminFlow: StateFlow<Boolean> = _isAdminFlow.asStateFlow()

    private val appConfigLock = Any()
    private val configFileLock = Any()

    private val _appConfigFlow = MutableStateFlow(readConfigCache())
    val appConfigFlow: StateFlow<AppConfigBundle> = _appConfigFlow.asStateFlow()

    private val adminCacheLock = Any()
    private val adminVerifyMutex = Mutex()

    @Volatile
    private var cachedAdminStatus: Pair<String, Boolean>? = null

    init {
        if (observeAuthImmediately) {
            scope.launch {
                authManager.authStateFlow.collectLatest { user ->
                    val uid = user?.uid?.trim().takeIf { !it.isNullOrEmpty() }
                    if (uid == null) {
                        clearAdminCache()
                    } else {
                        verifyAdminStatus(forceRefresh = false)
                    }
                }
            }
            scope.launch {
                refreshAppConfig()
            }
        }
    }

    fun clearAdminCache() {
        synchronized(adminCacheLock) {
            cachedAdminStatus = null
        }
        _isAdminFlow.value = false
    }

    suspend fun verifyAdminStatus(forceRefresh: Boolean = false): Boolean = withContext(ioDispatcher) {
        val currentUid = authManager.currentUserId()?.trim()?.takeIf { it.isNotEmpty() }
        if (currentUid == null || !gateway.isAvailable()) {
            clearAdminCache()
            return@withContext false
        }

        if (!forceRefresh) {
            val cached = synchronized(adminCacheLock) { cachedAdminStatus }
            if (cached != null && cached.first == currentUid) {
                _isAdminFlow.value = cached.second
                return@withContext cached.second
            }
        }

        adminVerifyMutex.withLock {
            val lockedUid = authManager.currentUserId()?.trim()?.takeIf { it.isNotEmpty() }
            if (lockedUid == null || !gateway.isAvailable()) {
                clearAdminCache()
                return@withLock false
            }

            if (!forceRefresh) {
                val cached = synchronized(adminCacheLock) { cachedAdminStatus }
                if (cached != null && cached.first == lockedUid) {
                    _isAdminFlow.value = cached.second
                    return@withLock cached.second
                }
            }

            val definitiveResult: Boolean? = try {
                withTimeout(ADMIN_TIMEOUT_MS) {
                    gateway.isAdminDocumentPresent(lockedUid)
                }
            } catch (te: TimeoutCancellationException) {
                Log.w(TAG, "Admin verification timed out for uid=$lockedUid: ${te.message}")
                null
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Admin verification failed/denied for uid=$lockedUid: ${e.message}")
                null
            }

            // Guard against race where user signed out or switched account during the network call.
            val activeUidAfterCall = authManager.currentUserId()?.trim()?.takeIf { it.isNotEmpty() }
            if (activeUidAfterCall != lockedUid) {
                clearAdminCache()
                return@withLock false
            }

            if (definitiveResult != null) {
                synchronized(adminCacheLock) {
                    cachedAdminStatus = lockedUid to definitiveResult
                }
                _isAdminFlow.value = definitiveResult
                return@withLock definitiveResult
            } else {
                // Transient timeout/network failure: do NOT poison cachedAdminStatus with false.
                val priorCached = synchronized(adminCacheLock) {
                    cachedAdminStatus?.takeIf { it.first == lockedUid }?.second
                }
                val fallback = priorCached ?: false
                _isAdminFlow.value = fallback
                return@withLock fallback
            }
        }
    }

    suspend fun refreshAppConfig(): AppConfigBundle = withContext(ioDispatcher) {
        if (!gateway.isAvailable()) {
            return@withContext _appConfigFlow.value
        }

        val fetched = coroutineScope {
            val announcementDeferred = async {
                safeConfigCall(null) { gateway.fetchAnnouncement() }
            }
            val maintenanceDeferred = async {
                safeConfigCall(null) { gateway.fetchMaintenance() }
            }
            val updateDeferred = async {
                safeConfigCall(null) { gateway.fetchUpdatePrompt() }
            }
            val challengeDeferred = async {
                safeConfigCall(null) { gateway.fetchWeeklyChallenge() }
            }
            val newYearEventDeferred = async {
                safeConfigCall(null) { gateway.fetchNewYearEvent() }
            }
            val announcement = announcementDeferred.await()
            val maintenance = maintenanceDeferred.await()
            val update = updateDeferred.await()
            val weeklyChallenge = challengeDeferred.await()
            val newYearEvent = newYearEventDeferred.await()
            updateAndPersistConfig { latest ->
                AppConfigBundle(
                    announcement = announcement ?: latest.announcement,
                    maintenance = maintenance ?: latest.maintenance,
                    update = update ?: latest.update,
                    weeklyChallenge = weeklyChallenge ?: latest.weeklyChallenge,
                    newYearEvent = newYearEvent ?: latest.newYearEvent
                )
            }
        }
        fetched
    }

    suspend fun publishAnnouncement(
        enabled: Boolean,
        messageEn: String,
        messageRu: String
    ): Result<GlobalAnnouncementConfig> = runAdminWrite {
        val sanitized = GlobalAnnouncementConfig(
            enabled = enabled,
            messageEn = sanitizeMessage(messageEn, MAX_ANNOUNCEMENT_LENGTH),
            messageRu = sanitizeMessage(messageRu, MAX_ANNOUNCEMENT_LENGTH),
            updatedAt = clockMillis()
        )
        gateway.saveAnnouncement(sanitized)
        updateAndPersistConfig { it.copy(announcement = sanitized) }
        sanitized
    }

    suspend fun saveMaintenance(
        enabled: Boolean,
        messageEn: String,
        messageRu: String
    ): Result<MaintenanceConfig> = runAdminWrite {
        val sanitized = MaintenanceConfig(
            enabled = enabled,
            messageEn = sanitizeMessage(messageEn, MAX_ANNOUNCEMENT_LENGTH),
            messageRu = sanitizeMessage(messageRu, MAX_ANNOUNCEMENT_LENGTH),
            updatedAt = clockMillis()
        )
        gateway.saveMaintenance(sanitized)
        updateAndPersistConfig { it.copy(maintenance = sanitized) }
        sanitized
    }

    suspend fun saveUpdatePrompt(
        enabled: Boolean,
        minVersionCode: Int,
        downloadUrl: String
    ): Result<UpdatePromptConfig> = runAdminWrite {
        val trimmedUrl = downloadUrl.trim().take(MAX_URL_LENGTH)
        if (enabled && !UpdatePromptConfig.isSafeHttpUrl(trimmedUrl)) {
            throw IllegalArgumentException("Update download URL must start with https:// or http://")
        }
        val sanitized = UpdatePromptConfig(
            enabled = enabled,
            minVersionCode = minVersionCode.coerceAtLeast(0),
            downloadUrl = trimmedUrl,
            updatedAt = clockMillis()
        )
        gateway.saveUpdatePrompt(sanitized)
        updateAndPersistConfig { it.copy(update = sanitized) }
        sanitized
    }

    suspend fun saveWeeklyChallenge(
        targetCookies: Int,
        titleEn: String,
        titleRu: String
    ): Result<WeeklyChallengeConfig> = runAdminWrite {
        val safeTarget = targetCookies.coerceIn(
            WeeklyChallengeConfig.MIN_TARGET_COOKIES,
            WeeklyChallengeConfig.MAX_TARGET_COOKIES
        )
        val sanitized = WeeklyChallengeConfig(
            targetCookies = safeTarget,
            titleEn = sanitizeMessage(titleEn, MAX_CHALLENGE_TITLE_LENGTH),
            titleRu = sanitizeMessage(titleRu, MAX_CHALLENGE_TITLE_LENGTH),
            updatedAt = clockMillis()
        )
        gateway.saveWeeklyChallenge(sanitized)
        updateAndPersistConfig { it.copy(weeklyChallenge = sanitized) }
        sanitized
    }

    suspend fun saveNewYearEvent(
        enabled: Boolean,
        endDateIso: String,
        targetCookies: Int
    ): Result<NewYearEventConfig> = runAdminWrite {
        val trimmedDate = endDateIso.trim()
        if (!NewYearEventConfig.isValidIsoDate(trimmedDate)) {
            throw IllegalArgumentException("End date must be YYYY-MM-DD")
        }
        val safeTarget = targetCookies.coerceIn(
            NewYearEventConfig.MIN_TARGET_COOKIES,
            NewYearEventConfig.MAX_TARGET_COOKIES
        )
        val sanitized = NewYearEventConfig(
            enabled = enabled,
            endDateIso = trimmedDate,
            targetCookies = safeTarget,
            updatedAt = clockMillis()
        )
        gateway.saveNewYearEvent(sanitized)
        updateAndPersistConfig { it.copy(newYearEvent = sanitized) }
        sanitized
    }

    suspend fun fetchModerationDashboard(): Result<AdminModerationDashboard> = runAdminWrite {
        val currentWeekId = LocalDayUtil.studyIsoWeekId(clockMillis(), timeZone)
        val (entries, bans) = coroutineScope {
            val entriesDeferred = async { gateway.fetchLeaderboardEntries(currentWeekId) }
            val bansDeferred = async { gateway.fetchBannedUsers() }
            entriesDeferred.await() to bansDeferred.await()
        }
        val bansByUid = bans.associateBy { it.uid }
        val recordsByUid = LinkedHashMap<String, AdminReaderRecord>(entries.size + bans.size)
        for (entry in entries) {
            recordsByUid[entry.uid] = AdminReaderRecord(
                entry = entry,
                banRecord = bansByUid[entry.uid]
            )
        }
        for (ban in bans) {
            if (!recordsByUid.containsKey(ban.uid)) {
                recordsByUid[ban.uid] = AdminReaderRecord(
                    entry = LeaderboardEntry(
                        uid = ban.uid,
                        displayName = LeaderboardEntry.DEFAULT_DISPLAY_NAME
                    ),
                    banRecord = ban
                )
            }
        }
        val sortedRecords = recordsByUid.values.sortedWith(
            compareByDescending<AdminReaderRecord> { it.entry.weeklyCookies }
                .thenByDescending { it.entry.totalCookies }
                .thenBy { it.entry.displayName.lowercase() }
        )

        var activeThisWeek = 0
        var totalWeeklyCookies = 0
        for (entry in entries) {
            if (entry.weekId == currentWeekId) {
                val cookies = entry.weeklyCookies.coerceAtLeast(0)
                if (cookies > 0) activeThisWeek += 1
                totalWeeklyCookies += cookies
            }
        }

        AdminModerationDashboard(
            summary = AdminDashboardSummary(
                totalUsers = entries.size,
                activeThisWeek = activeThisWeek,
                totalWeeklyCookies = totalWeeklyCookies
            ),
            readers = sortedRecords
        )
    }

    suspend fun updateReaderStats(
        uid: String,
        weeklyCookies: Int,
        totalCookies: Int,
        streakDays: Int
    ): Result<Unit> = runAdminWrite {
        val safeUid = uid.trim()
        require(safeUid.isNotEmpty()) { "Reader UID is required" }
        val now = clockMillis()
        val currentWeekId = LocalDayUtil.studyIsoWeekId(now, timeZone)
        val safeWeekly = weeklyCookies.coerceAtLeast(0)
        val safeTotal = maxOf(totalCookies.coerceAtLeast(0), safeWeekly)
        gateway.updateReaderStats(
            uid = safeUid,
            weeklyCookies = safeWeekly,
            totalCookies = safeTotal,
            streakDays = streakDays.coerceAtLeast(0),
            weekId = currentWeekId,
            updatedAt = now
        )
        notifyLeaderboardMutated()
    }

    suspend fun clearReaderBio(uid: String): Result<Unit> = runAdminWrite {
        val safeUid = uid.trim()
        require(safeUid.isNotEmpty()) { "Reader UID is required" }
        gateway.clearReaderBio(uid = safeUid, updatedAt = clockMillis())
        notifyLeaderboardMutated()
    }

    suspend fun resetReaderDisplayName(uid: String): Result<Unit> = runAdminWrite {
        val safeUid = uid.trim()
        require(safeUid.isNotEmpty()) { "Reader UID is required" }
        gateway.resetReaderDisplayName(
            uid = safeUid,
            defaultName = LeaderboardEntry.DEFAULT_DISPLAY_NAME,
            updatedAt = clockMillis()
        )
        notifyLeaderboardMutated()
    }

    suspend fun deleteReaderFromLeaderboard(uid: String): Result<Unit> = runAdminWrite {
        val safeUid = uid.trim()
        require(safeUid.isNotEmpty()) { "Reader UID is required" }
        gateway.deleteLeaderboardEntry(safeUid)
        notifyLeaderboardMutated()
    }

    suspend fun banUser(uid: String, reason: String): Result<BanRecord> = runAdminWrite {
        val safeUid = uid.trim()
        require(safeUid.isNotEmpty()) { "Reader UID is required" }
        val record = BanRecord(
            uid = safeUid,
            reason = sanitizeMessage(reason, MAX_BAN_REASON_LENGTH),
            bannedAt = clockMillis()
        )
        gateway.banUser(record)
        notifyLeaderboardMutated()
        record
    }

    suspend fun unbanUser(uid: String): Result<Unit> = runAdminWrite {
        val safeUid = uid.trim()
        require(safeUid.isNotEmpty()) { "Reader UID is required" }
        gateway.unbanUser(safeUid)
        notifyLeaderboardMutated()
    }

    private suspend fun notifyLeaderboardMutated() {
        try {
            onLeaderboardMutated?.invoke()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Failed invalidating leaderboard cache after admin mutation: ${e.message}")
        }
    }

    internal fun seedStateForTest(
        isAdmin: Boolean,
        config: AppConfigBundle = _appConfigFlow.value
    ) {
        val uid = authManager.currentUserId()
        synchronized(adminCacheLock) {
            cachedAdminStatus = if (uid != null) uid to isAdmin else null
        }
        _isAdminFlow.value = isAdmin
        _appConfigFlow.value = config
    }

    private fun updateAndPersistConfig(transform: (AppConfigBundle) -> AppConfigBundle): AppConfigBundle {
        val updated = synchronized(appConfigLock) {
            val next = transform(_appConfigFlow.value)
            _appConfigFlow.value = next
            next
        }
        writeConfigCache(updated)
        return updated
    }

    private fun readConfigCache(): AppConfigBundle {
        val file = configCacheFile ?: return AppConfigBundle()
        return synchronized(configFileLock) {
            try {
                if (!file.exists()) return@synchronized AppConfigBundle()
                val raw = file.readText()
                if (raw.isBlank()) return@synchronized AppConfigBundle()
                SharedJsonProvider.json.decodeFromString<AppConfigBundle>(raw)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read cached app config, resetting cache: ${e.message}")
                runCatching { file.delete() }
                AppConfigBundle()
            }
        }
    }

    private fun writeConfigCache(bundle: AppConfigBundle) {
        val file = configCacheFile ?: return
        synchronized(configFileLock) {
            try {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(SharedJsonProvider.json.encodeToString(bundle))
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to persist app config cache: ${e.message}")
            }
        }
    }

    private suspend fun <T> safeConfigCall(fallback: T, block: suspend () -> T): T {
        return try {
            withTimeout(ADMIN_TIMEOUT_MS) { block() }
        } catch (te: TimeoutCancellationException) {
            Log.w(TAG, "Config fetch timed out: ${te.message}")
            fallback
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Config fetch fallback used: ${e.message}")
            fallback
        }
    }

    private suspend fun <T> runAdminWrite(block: suspend () -> T): Result<T> = withContext(ioDispatcher) {
        if (!gateway.isAvailable()) {
            return@withContext Result.failure(IllegalStateException("Firebase not configured"))
        }
        if (!verifyAdminStatus(forceRefresh = false)) {
            return@withContext Result.failure(SecurityException("Admin verification failed"))
        }
        return@withContext try {
            Result.success(withTimeout(ADMIN_TIMEOUT_MS) { block() })
        } catch (te: TimeoutCancellationException) {
            Log.w(TAG, "Admin operation timed out: ${te.message}")
            Result.failure(te)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Admin operation failed: ${e.message}")
            Result.failure(e)
        }
    }

    companion object {
        internal const val ADMIN_TIMEOUT_MS = 10_000L
        private const val CONFIG_CACHE_FILE_NAME = "app_config_cache.json"
        private const val MAX_ANNOUNCEMENT_LENGTH = 280
        private const val MAX_CHALLENGE_TITLE_LENGTH = 80
        private const val MAX_BAN_REASON_LENGTH = 160
        private const val MAX_URL_LENGTH = 500
        private const val TAG = "AdminRepo"

        fun sanitizeMessage(raw: String, maxLength: Int): String {
            return raw
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(maxLength)
        }
    }
}
