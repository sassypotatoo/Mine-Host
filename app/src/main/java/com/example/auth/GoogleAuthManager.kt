package com.example.auth

import android.content.Context
import android.content.Intent
import android.util.Base64
import com.example.security.EncryptedPreferences
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Google Sign-In integration using Google Play Services + Firebase Auth.
 *
 * Flow:
 *   1. `signInWithGoogleIntent()` creates a Google Sign-In intent
 *   2. User selects account and consents
 *   3. `handleSignInResult()` extracts the Google ID token
 *   4. `signInWithCredential()` converts the token to a Firebase credential
 *   5. User is signed in with Firebase Auth
 *
 * Anvil MC reference: Google ID token via Google Play Services; no email/password paths.
 * The Login/SignUp/LinkAccount UI fields funnel to Google credential.
 */
class GoogleAuthManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build(),
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val googleSignInOptions: GoogleSignInOptions = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .build(),
) {
    private val applicationContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secureStore = EncryptedPreferences(applicationContext, "google_auth")

    private val _state = MutableStateFlow<GoogleAuthState>(initialState())
    val state: StateFlow<GoogleAuthState> = _state.asStateFlow()

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean
        get() = missingConfiguration().isEmpty() && isGooglePlayServicesAvailable()

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?
        get() = missingConfiguration().firstOrNull() ?: "Google Play Services not available on this device"

    init {
        if (isConfigured) restoreSession()
    }

    /** Returns the currently signed-in external account id, or null when unsigned. */
    val currentAccountId: String?
        get() = (_state.value as? GoogleAuthState.SignedIn)?.accountId

    /**
     * Starts a Google sign-in flow. Returns the launch intent,
     * or throws IllegalStateException when Google credentials are not configured.
     */
    fun signInWithGoogleIntent(): Intent =
        GoogleSignIn.getClient(applicationContext, googleSignInOptions).signInIntent

    /** Handles the signed-in result from the Google Sign-In activity. */
    fun handleSignInResult(requestCode: Int, resultData: Intent?): Result<GoogleAuthState> = runCatching {
        val signInResult = GoogleSignIn.getSignInResultFromIntent(resultData)
            ?: throw IllegalArgumentException("No sign-in result data")

        when (signInResult.isSuccess) {
            true -> {
                val account = signInResult.signInAccount
                    ?: throw FirebaseAuthException(
                        FirebaseAuthException.ERROR_USER_NOT_FOUND,
                        "Google Sign-In account is null",
                        null
                    )
                val idToken = account.idToken
                    ?: throw FirebaseAuthException(
                        FirebaseAuthException.ERROR_MISSING_TOKEN,
                        "Google Sign-In account has no ID token",
                        null
                    )

                val credential = GoogleAuthProvider.getCredential(idToken, null)
                firebaseAuth.signInWithCredential(credential).addOnSuccessListener { authResult ->
                    val user = authResult.user
                    if (user != null) {
                        _state.value = GoogleAuthState.SignedIn(
                            accountId = user.email ?: "unknown",
                            displayName = user.displayName,
                            photoUrl = user.photoUrl?.toString(),
                            idToken = idToken,
                        )
                    }
                }.addOnFailureListener { ex ->
                    _state.value = GoogleAuthState.Error(ex.userMessage())
                }

                authResult.user?.uid ?: throw FirebaseAuthException(
                    FirebaseAuthException.ERROR_INVALID_CREDENTIAL,
                    "Firebase sign-in succeeded but no user uid returned",
                    null
                )
            }
            false -> throw IllegalStateException("Google Sign-In failed: ${signInResult.status.message}")
        }
    }.onFailure { error ->
        _state.value = GoogleAuthState.Error(error.userMessage())
    }

    /** Signs the current user out of Google and Firebase. */
    suspend fun signOut(): Result<Unit> = runCatching {
        firebaseAuth.signOut()
        GoogleSignIn.getClient(applicationContext, googleSignInOptions).signOut()
        clearLocalSession()
        Result.success(Unit)
    }.onFailure { error ->
        _state.value = GoogleAuthState.Error(error.userMessage())
    }

    /** Handles an auth callback deep link. Returns true only for an exact URI match. */
    fun handleAuthCallback(intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        if (!isGoogleAuthCallback(uri)) return false

        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        val storedState = secureStore.getString("oauth_state")

        if (storedState.isNullOrBlank() || state.isNullOrBlank() || storedState != state) {
            clearPendingPkce()
            _state.value = GoogleAuthState.Error("The Google sign-in callback could not be verified. Start sign-in again.")
            return true
        }

        if (code.isNullOrBlank()) {
            clearPendingPkce()
            _state.value = GoogleAuthState.Error("Google callback did not contain an authorization code.")
            return true
        }

        scope.launch { exchangeCodeForSession(code) }
        return true
    }

    /** Handles the Google OAuth callback from the system browser (for Supabase backend). */
    private suspend fun exchangeCodeForSession(code: String) {
        val verifier = secureStore.getString("pkce_verifier")
        val createdAt = secureStore.getString("pkce_created_at")?.toLongOrNull()
        if (verifier.isNullOrBlank() || createdAt == null ||
            System.currentTimeMillis() - createdAt > 10 * 60 * 1000L
        ) {
            clearPendingPkce()
            _state.value = GoogleAuthState.Error("The login request expired. Start Google sign-in again.")
            return
        }

        val body = JSONObject()
            .put("auth_code", code)
            .put("code_verifier", verifier)
            .toString()
            .toRequestBody("application/json".toMediaType())

        val result = runCatching {
            executeJson(
                Request.Builder()
                    .url("${BuildConfig.SUPABASE_URL.trim().trimEnd('/')}/auth/v1/token?grant_type=pkce")
                    .post(body)
                    .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim())
                    .header("Content-Type", "application/json")
                    .build(),
            )
        }.mapCatching { GoogleAuthSession.fromJson(it) }

        clearPendingPkce()
        result.onSuccess { session ->
            _state.value = GoogleAuthState.SignedIn(
                accountId = session.userEmail,
                displayName = session.displayName,
                photoUrl = session.photoUrl,
                idToken = session.idToken,
            )
        }.onFailure { error ->
            _state.value = GoogleAuthState.Error(error.userMessage())
        }
    }

    private fun executeJson(request: Request, allowEmpty: Boolean = false): JSONObject {
        val response = httpClient.newCall(request).execute()
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val parsed = runCatching { JSONObject(text) }.getOrNull()
            val message = parsed?.optString("msg")?.takeIf { it.isNotBlank() }
                ?: parsed?.optString("message")?.takeIf { it.isNotBlank() }
                ?: parsed?.optString("error_description")?.takeIf { it.isNotBlank() }
                ?: parsed?.optString("error")?.takeIf { it.isNotBlank() }
                ?: "Google auth request failed with HTTP ${response.code}."
            throw SupabaseAuthException(response.code, message)
        }
        return when {
            text.isNotBlank() -> JSONObject(text)
            allowEmpty -> JSONObject()
            else -> JSONObject()
        }
    }

    fun clearLocalSession() {
        secureStore.remove("session")
        secureStore.remove("pkce_verifier")
        secureStore.remove("pkce_created_at")
        secureStore.remove("oauth_state")
        _state.value = initialState()
    }

    private fun clearPendingPkce() {
        secureStore.remove("pkce_verifier")
        secureStore.remove("pkce_created_at")
        secureStore.remove("oauth_state")
    }

    private fun initialState(): GoogleAuthState {
        val missing = missingConfiguration()
        return if (missing.isEmpty()) GoogleAuthState.SignedOut else GoogleAuthState.NotConfigured(missing)
    }

    private fun missingConfiguration(): List<String> = buildList {
        try {
            GoogleSignIn.getClient(applicationContext, googleSignInOptions)
        } catch (e: Exception) {
            add("Google Sign-In configuration invalid")
        }

        try {
            firebaseAuth.isInitialized
        } catch (e: Exception) {
            add("Firebase Auth not configured")
        }
    }

    private fun isGooglePlayServicesAvailable(): Boolean {
        val availability = com.google.android.gms.common.GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(applicationContext)
        return availability == com.google.android.gms.common.ConnectionResult.SUCCESS
    }

    private fun isGoogleAuthCallback(uri: Uri): Boolean {
        val redirectUri = Uri.parse("${BuildConfig.MINEHOST_AUTH_REDIRECT_URI.trim()}")
        return uri.scheme.equals(redirectUri.scheme, ignoreCase = true) &&
            uri.host.equals(redirectUri.host, ignoreCase = true) &&
            uri.path == redirectUri.path
    }

    /** Google auth callback URI scheme */
    companion object {
        private const val KEY_SESSION = "session"
        private const val KEY_PKCE_VERIFIER = "pkce_verifier"
        private const val KEY_OAUTH_STATE = "oauth_state"
        private const val KEY_PKCE_CREATED_AT = "pkce_created_at"
        private const val PKCE_MAX_AGE_MS = 10 * 60 * 1000L
    }

    private fun restoreSession() {
        scope.launch {
            val stored = secureStore.getString(KEY_SESSION)
            if (stored.isNullOrBlank()) {
                _state.value = GoogleAuthState.SignedOut
                return@launch
            }
            val session = runCatching { GoogleAuthSession.fromJson(JSONObject(stored)) }.getOrNull()
            if (session == null) {
                secureStore.remove(KEY_SESSION)
                _state.value = GoogleAuthState.SignedOut
                return@launch
            }
            _state.value = GoogleAuthState.SignedIn(
                accountId = session.userEmail,
                displayName = session.displayName,
                photoUrl = session.photoUrl,
                idToken = session.idToken,
            )
        }
    }

    /** Creates a one-time PKCE URL for Google OAuth flow. */
    fun createGoogleLoginUri(): Result<String> {
        val projectUrl = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
        val publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()
        val redirectUri = BuildConfig.MINEHOST_AUTH_REDIRECT_URI.trim()

        if (!isValidPublishableKey(publishableKey)) {
            return Result.failure(IllegalStateException("Supabase publishable key is not configured"))
        }

        val verifier = generateRandomBase64Url(64)
        val oauthState = generateRandomBase64Url(32)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )

        secureStore.putString(KEY_PKCE_VERIFIER, verifier)
        secureStore.putString(KEY_OAUTH_STATE, oauthState)
        secureStore.putString(KEY_PKCE_CREATED_AT, System.currentTimeMillis().toString())

        val authUrl = "$projectUrl/auth/v1/authorize" +
            "?provider=google" +
            "&redirect_to=$redirectUri" +
            "&code_challenge=$challenge" +
            "&code_challenge_method=s256" +
            "&state=$oauthState"

        return Result.success(authUrl)
    }

    /** Opens the Google OAuth flow in the system browser. */
    fun createGoogleLoginIntent(): Result<Intent> = createGoogleLoginUri().map { uri ->
        Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun generateRandomBase64Url(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun isValidPublishableKey(key: String): Boolean {
        if (key.startsWith("sb_publishable_") && key.length > 24) {
            return true
        }
        if (key.count { it == '.' } != 2) {
            return false
        }

        return runCatching {
            val payload = key.split('.')[1]
            val decoded = Base64.decode(
                payload,
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
            )
            val role = JSONObject(String(decoded, Charsets.UTF_8))
                .optString("role")
            role == "anon"
        }.getOrDefault(false)
    }
}

/** State of the Google authentication flow. */
sealed class GoogleAuthState {
    /** Not configured or missing credentials. */
    data class NotConfigured(val missing: List<String>) : GoogleAuthState()
    /** User is signed out. */
    data object SignedOut : GoogleAuthState()
    /** User is signed in. */
    data class SignedIn(
        val accountId: String,
        val displayName: String? = null,
        val photoUrl: String? = null,
        val idToken: String? = null,
    ) : GoogleAuthState()
    /** An error occurred. */
    data class Error(val message: String, val recoverable: Boolean = true) : GoogleAuthState()
}

/** Exception for Supabase auth errors. */
class SupabaseAuthException(
    val statusCode: Int,
    override val message: String,
) : Exception(message)

/** Helper extension for exception messages. */
private fun Throwable.userMessage(): String =
    message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

/** Session data for Google auth via Supabase. */
data class GoogleAuthSession(
    val userEmail: String,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val idToken: String? = null,
) {
    companion object {
        fun fromJson(json: JSONObject): GoogleAuthSession {
            val user = json.getJSONObject("user")
            val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
            return GoogleAuthSession(
                userEmail = user.getString("email"),
                displayName = metadata.optString("full_name").takeIf { it.isNotBlank() }
                    ?: metadata.optString("name").takeIf { it.isNotBlank() }
                    ?: user.optString("user_name").takeIf { it.isNotBlank() },
                photoUrl = metadata.optString("avatar_url").takeIf { it.isNotBlank() }
                    ?: metadata.optString("picture").takeIf { it.isNotBlank() },
                idToken = json.optString("id_token", null),
            )
        }
    }
}