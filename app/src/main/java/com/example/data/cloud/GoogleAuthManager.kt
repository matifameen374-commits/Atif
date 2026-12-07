package com.example.data.cloud

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.MutableContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.example.data.preferences.AppPreferencesRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.SecureRandom
import android.util.Base64
import kotlin.coroutines.resume

sealed interface GoogleSignInOutcome {
    data class SignedIn(val email: String, val displayName: String?) : GoogleSignInOutcome
    data class Cancelled(val message: String) : GoogleSignInOutcome
    data class Failed(val reason: String) : GoogleSignInOutcome
}

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String, val email: String?) : DriveAuthOutcome
    data class NeedsResolution(val intentSender: IntentSender) : DriveAuthOutcome
    data class Failed(val reason: String) : DriveAuthOutcome
}

class GoogleAuthManager(
    private val context: Context,
    private val preferencesRepository: AppPreferencesRepository
) {
    companion object {
        val REQUIRED_SCOPES: List<Scope> = listOf(
            Scope("https://www.googleapis.com/auth/drive.file"),
            Scope("openid"),
            Scope("https://www.googleapis.com/auth/userinfo.email"),
            Scope("https://www.googleapis.com/auth/userinfo.profile")
        )
    }

    private val credentialManager = CredentialManager.create(context)
    private val httpClient = OkHttpClient()

    @Volatile
    private var cachedAccessToken: String? = null

    @Volatile
    private var cachedTokenObtainedAtMillis: Long = 0L

    fun hasOAuthClientConfigured(): Boolean = BuildConfig.GOOGLE_OAUTH_CLIENT_ID.isNotBlank()

    suspend fun signInWithGoogle(
        activity: Activity,
        forceAccountChooser: Boolean
    ): GoogleSignInOutcome {
        val clientId = BuildConfig.GOOGLE_OAUTH_CLIENT_ID
        if (clientId.isBlank()) {
            return GoogleSignInOutcome.Failed(
                "OAuth Web Client ID is not configured in BuildConfig.GOOGLE_OAUTH_CLIENT_ID."
            )
        }

        val mutableContext = MutableContextWrapper(activity)
        if (forceAccountChooser) {
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
        }

        val nonce = generateSecureNonce()
        return try {
            val option = if (forceAccountChooser) {
                GetSignInWithGoogleOption.Builder(clientId)
                    .setNonce(nonce)
                    .build()
            } else {
                GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .setNonce(nonce)
                    .build()
            }

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()

            val response = credentialManager.getCredential(
                context = mutableContext,
                request = request
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val email = googleCred.id
                val displayName = googleCred.displayName
                preferencesRepository.saveGoogleAccount(email, displayName)
                GoogleSignInOutcome.SignedIn(email, displayName)
            } else {
                GoogleSignInOutcome.Failed("Unexpected credential type returned by Credential Manager.")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled("Google sign-in was cancelled.")
        } catch (e: NoCredentialException) {
            // Fallback to explicit Sign in with Google bottom sheet if no accounts matched filter
            if (!forceAccountChooser) {
                signInWithGoogle(activity, forceAccountChooser = true)
            } else {
                GoogleSignInOutcome.Failed(
                    "No Google account available on this device (${e.message ?: "NoCredentialException"})."
                )
            }
        } catch (t: Throwable) {
            GoogleSignInOutcome.Failed(
                t.message ?: "Unable to sign in with Google."
            )
        }
    }

    suspend fun authorizeGoogleDrive(contextForAuth: Context = context): DriveAuthOutcome {
        return suspendCancellableCoroutine { continuation ->
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(REQUIRED_SCOPES)
                .build()

            Identity.getAuthorizationClient(contextForAuth)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (result.hasResolution()) {
                        val pendingIntent = result.pendingIntent
                        if (pendingIntent != null) {
                            continuation.resume(DriveAuthOutcome.NeedsResolution(pendingIntent.intentSender))
                        } else {
                            continuation.resume(DriveAuthOutcome.Failed("Authorization requires consent but PendingIntent was null."))
                        }
                    } else {
                        val token = result.accessToken
                        if (!token.isNullOrBlank()) {
                            cachedAccessToken = token
                            cachedTokenObtainedAtMillis = System.currentTimeMillis()
                            continuation.resume(DriveAuthOutcome.Authorized(token, null))
                        } else {
                            continuation.resume(DriveAuthOutcome.Failed("No access token returned by Google AuthorizationClient."))
                        }
                    }
                }
                .addOnFailureListener { exc ->
                    continuation.resume(
                        DriveAuthOutcome.Failed(
                            exc.message ?: "Google Drive authorization failed."
                        )
                    )
                }
        }
    }

    suspend fun handleAuthorizationIntentResult(data: Intent?): DriveAuthOutcome {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                DriveAuthOutcome.Failed("Google Drive consent was not granted.")
            } else {
                cachedAccessToken = token
                cachedTokenObtainedAtMillis = System.currentTimeMillis()
                val userInfo = fetchUserInfo(token)
                if (userInfo?.first != null) {
                    preferencesRepository.saveGoogleAccount(userInfo.first!!, userInfo.second)
                }
                preferencesRepository.setDriveAuthorized(granted = true)
                DriveAuthOutcome.Authorized(token, userInfo?.first)
            }
        } catch (t: Throwable) {
            DriveAuthOutcome.Failed(t.message ?: "Authorization intent failed.")
        }
    }

    suspend fun acquireAccessTokenSilently(): Result<String> {
        val now = System.currentTimeMillis()
        val cached = cachedAccessToken
        if (!cached.isNullOrBlank() && (now - cachedTokenObtainedAtMillis) < 45 * 60 * 1000L) {
            return Result.success(cached)
        }
        return when (val outcome = authorizeGoogleDrive(context)) {
            is DriveAuthOutcome.Authorized -> Result.success(outcome.accessToken)
            is DriveAuthOutcome.NeedsResolution -> Result.failure(
                IllegalStateException("Google Drive re-authorization required in app.")
            )
            is DriveAuthOutcome.Failed -> Result.failure(
                IllegalStateException(outcome.reason)
            )
        }
    }

    suspend fun fetchAndSaveUserInfo(accessToken: String): Pair<String, String?>? {
        val info = fetchUserInfo(accessToken)
        if (info?.first != null) {
            preferencesRepository.saveGoogleAccount(info.first!!, info.second)
            return info.first!! to info.second
        }
        return null
    }

    suspend fun disconnectAccount() {
        cachedAccessToken = null
        cachedTokenObtainedAtMillis = 0L
        runCatching {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
        preferencesRepository.disconnectGoogleAccount()
    }

    private suspend fun fetchUserInfo(accessToken: String): Pair<String?, String?>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/oauth2/v3/userinfo")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val email = json.optString("email").takeIf { it.isNotBlank() }
                    val name = json.optString("name").takeIf { it.isNotBlank() }
                    email to name
                }
            }.getOrNull()
        }

    private fun generateSecureNonce(byteLength: Int = 24): String {
        val bytes = ByteArray(byteLength)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }
}
