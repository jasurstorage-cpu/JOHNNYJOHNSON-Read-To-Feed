package com.example.data.remote.firebase

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.data.local.ApiKeyDataStore
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Immutable
data class LeaderboardAuthUser(
    val uid: String,
    val displayName: String? = null,
    val email: String? = null
)

sealed interface LeaderboardAuthResult {
    data class Success(val user: LeaderboardAuthUser) : LeaderboardAuthResult
    data object Cancelled : LeaderboardAuthResult
    data class NotConfigured(val reason: String) : LeaderboardAuthResult
    data object NoAccountAvailable : LeaderboardAuthResult
    data class Error(val message: String) : LeaderboardAuthResult
}

internal suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exception ->
        if (cont.isActive) cont.resumeWithException(exception)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}

/**
 * Manages optional Google Sign-In, Switch Account, and Sign Out for the Online Leaderboard.
 * Safely guards all Firebase and resource lookups so offline usage, unit tests, and builds
 * without `google-services.json` never crash.
 */
class LeaderboardAuthManager(
    context: Context,
    private val dataStore: ApiKeyDataStore? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val appContext = context.applicationContext
    private val _authState = MutableStateFlow(readCurrentUser())
    val authStateFlow: StateFlow<LeaderboardAuthUser?> = _authState.asStateFlow()

    private var authStateListener: FirebaseAuth.AuthStateListener? = null

    init {
        attachAuthListenerIfConfigured()
    }

    fun isFirebaseConfigured(): Boolean {
        return runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }
            .getOrDefault(false)
    }

    fun hasGoogleSignInClientId(): Boolean = resolveWebClientId() != null

    fun currentUser(): LeaderboardAuthUser? {
        val user = readCurrentUser()
        if (_authState.value != user) {
            _authState.value = user
        }
        return user
    }

    fun currentUserId(): String? = currentUser()?.uid?.takeIf { it.isNotBlank() }

    /**
     * Launches Google Sign-In via Credential Manager (`GetGoogleIdOption`) and signs into
     * Firebase Auth. Falls back from authorized-only accounts to the full account chooser if
     * no previously authorized account exists yet.
     */
    suspend fun signIn(activityContext: Context): LeaderboardAuthResult {
        val auth = getFirebaseAuthOrNull()
            ?: return LeaderboardAuthResult.NotConfigured("FirebaseApp not initialized")
        val clientId = resolveWebClientId()
            ?: return LeaderboardAuthResult.NotConfigured("Missing default_web_client_id")

        return try {
            signInWithGoogleIdOption(
                activityContext = activityContext,
                auth = auth,
                clientId = clientId,
                filterByAuthorizedAccounts = true,
                autoSelectEnabled = true
            )
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled: ${e.message}", e)
            LeaderboardAuthResult.Cancelled
        } catch (ce: CancellationException) {
            throw ce
        } catch (firstAttemptError: GetCredentialException) {
            Log.w(
                TAG,
                "Authorized-only Google Sign-In unavailable (${firstAttemptError::class.java.simpleName}), falling back to full account chooser",
                firstAttemptError
            )
            try {
                signInWithGoogleIdOption(
                    activityContext = activityContext,
                    auth = auth,
                    clientId = clientId,
                    filterByAuthorizedAccounts = false,
                    autoSelectEnabled = false
                )
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In cancelled: ${e.message}", e)
                LeaderboardAuthResult.Cancelled
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google account available for sign-in: ${e.message}", e)
                LeaderboardAuthResult.NoAccountAvailable
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: GetCredentialException) {
                Log.e(TAG, "Credential Manager error during sign-in fallback", e)
                LeaderboardAuthResult.Error(formatErrorDetail(e, "Sign in failed"))
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In fallback failed", e)
                LeaderboardAuthResult.Error(formatErrorDetail(e, "Sign in failed"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            LeaderboardAuthResult.Error(formatErrorDetail(e, "Sign in failed"))
        }
    }

    /**
     * Switches Google account by clearing Credential Manager state, signing out of Firebase Auth,
     * and launching `GetGoogleIdOption` with `setFilterByAuthorizedAccounts(false)` so the full
     * account chooser is presented. Local Room/DataStore study progress is never modified.
     */
    suspend fun switchAccount(activityContext: Context): LeaderboardAuthResult {
        val auth = getFirebaseAuthOrNull()
            ?: return LeaderboardAuthResult.NotConfigured("FirebaseApp not initialized")
        val clientId = resolveWebClientId()
            ?: return LeaderboardAuthResult.NotConfigured("Missing default_web_client_id")

        withContext(NonCancellable) {
            clearCredentialStateSafely()
            runCatching { auth.signOut() }
            _authState.value = null
        }

        return try {
            signInWithGoogleIdOption(
                activityContext = activityContext,
                auth = auth,
                clientId = clientId,
                filterByAuthorizedAccounts = false,
                autoSelectEnabled = false
            )
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Account switch cancelled: ${e.message}", e)
            LeaderboardAuthResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available for account switch: ${e.message}", e)
            LeaderboardAuthResult.NoAccountAvailable
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager error during account switch", e)
            LeaderboardAuthResult.Error(formatErrorDetail(e, "Account switch failed"))
        } catch (e: Exception) {
            Log.e(TAG, "Google account switch failed", e)
            LeaderboardAuthResult.Error(formatErrorDetail(e, "Account switch failed"))
        }
    }

    /**
     * Signs out of Firebase Auth and clears Credential Manager state without touching any local
     * Room or DataStore study progress.
     */
    suspend fun signOut() {
        withContext(NonCancellable) {
            clearCredentialStateSafely()
            getFirebaseAuthOrNull()?.let { auth ->
                runCatching { auth.signOut() }
            }
            _authState.value = null
        }
    }

    internal fun resolveWebClientId(): String? {
        val resId = appContext.resources.getIdentifier(
            "default_web_client_id",
            "string",
            appContext.packageName
        )
        if (resId == 0) return null
        return runCatching { appContext.getString(resId) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private suspend fun signInWithGoogleIdOption(
        activityContext: Context,
        auth: FirebaseAuth,
        clientId: String,
        filterByAuthorizedAccounts: Boolean,
        autoSelectEnabled: Boolean
    ): LeaderboardAuthResult {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(autoSelectEnabled)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val credentialManager = CredentialManager.create(activityContext)
        val credentialResponse = credentialManager.getCredential(
            context = activityContext,
            request = request
        )
        val credential = credentialResponse.credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return LeaderboardAuthResult.Error("Unsupported credential type")
        }

        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
        val authResult = withContext(ioDispatcher) {
            auth.signInWithCredential(firebaseCredential).awaitTask()
        }
        val firebaseUser = authResult.user ?: auth.currentUser
            ?: return LeaderboardAuthResult.Error("Signed-in user unavailable")

        val mappedUser = firebaseUser.toLeaderboardAuthUser(fallbackName = googleCredential.displayName)
        // Seed display name only if user has never saved a custom leaderboardDisplayName.
        val seedName = mappedUser.displayName
        if (!seedName.isNullOrBlank()) {
            withContext(ioDispatcher) {
                dataStore?.seedLeaderboardDisplayNameIfBlank(seedName)
            }
        }
        _authState.value = mappedUser
        return LeaderboardAuthResult.Success(mappedUser)
    }

    private suspend fun clearCredentialStateSafely() {
        if (!isFirebaseConfigured()) return
        runCatching {
            withTimeoutOrNull(CLEAR_CREDENTIAL_TIMEOUT_MS) {
                val credentialManager = CredentialManager.create(appContext)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
        }.onFailure { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Failed to clear Credential Manager state: ${error.message}")
        }
    }

    private fun attachAuthListenerIfConfigured() {
        val auth = getFirebaseAuthOrNull() ?: return
        if (authStateListener != null) return
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            _authState.value = firebaseAuth.currentUser?.toLeaderboardAuthUser()
        }
        authStateListener = listener
        runCatching { auth.addAuthStateListener(listener) }
    }

    private fun readCurrentUser(): LeaderboardAuthUser? {
        return getFirebaseAuthOrNull()?.currentUser?.toLeaderboardAuthUser()
    }

    private fun getFirebaseAuthOrNull(): FirebaseAuth? {
        if (!isFirebaseConfigured()) return null
        return runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }

    private fun FirebaseUser.toLeaderboardAuthUser(fallbackName: String? = null): LeaderboardAuthUser {
        return LeaderboardAuthUser(
            uid = uid,
            displayName = displayName?.takeIf { it.isNotBlank() } ?: fallbackName?.takeIf { it.isNotBlank() },
            email = email?.takeIf { it.isNotBlank() }
        )
    }

    private fun formatErrorDetail(error: Throwable, fallback: String): String {
        val className = error::class.java.simpleName.takeIf { it.isNotBlank() } ?: "Error"
        val rawMessage = error.localizedMessage ?: error.message
        val cleanedMessage = rawMessage
            ?.replace('\r', ' ')
            ?.replace('\n', ' ')
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val combined = if (cleanedMessage != null) "$className: $cleanedMessage" else className
        return combined.ifBlank { fallback }.take(MAX_ERROR_DETAIL_LENGTH)
    }

    companion object {
        private const val TAG = "LeaderboardAuth"
        private const val CLEAR_CREDENTIAL_TIMEOUT_MS = 2_000L
        private const val MAX_ERROR_DETAIL_LENGTH = 160
    }
}
