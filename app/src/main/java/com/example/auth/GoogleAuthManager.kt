package com.example.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import com.example.security.EncryptedPreferences
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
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
import java.util.concurrent.TimeUnit
import java.util.Base64

/**
 * Generates a random base64url-encoded string of the specified length in bytes.
 * Used for PKCE (Proof Key for Code Exchange) flow.
 */
fun generateRandomBase64Url(length: Int): String {
    val random = SecureRandom(length)
    return Base64.encodeToString(
        random.generateSeed(length),
        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
    ).trim()
}

/**
 * Google Sign-In integration using Google Play Services + Firebase Auth.
 *
 * Flow:
 *   1. `signInWithGoogleIntent()` creates a Google Sign-In intent
 *   2. User selects account and consents
 *   3. `handleSignInResult()` extracts the Google ID token
 *   4. `signInWithCredential()` signs in with Firebase Auth
 *
 * Anvil MC reference: Google ID token via Google Play Services; no email/password paths.
 * The Login/SignUp/LinkAccount UI fields funnel to Google credential.
 */
class GoogleAuthManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val googleSignInClient: GoogleSignInClient = GoogleSignIn.getClient(
        context.applicationContext,
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim())
            .build(),
    ),
) : AuthProvider {
    private val applicationContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secureStore = EncryptedPreferences(applicationContext, "google_auth")

    private val projectUrl: String = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    private val publishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()
    private val configuredRedirectUri: Uri = Uri.parse(BuildConfig.MINEHOST_AUTH_REDIRECT_URI.trim())

    private val _state = MutableStateFlow<GoogleAuthState>(initialState())
    val state: StateFlow<GoogleAuthState> = _state.asStateFlow()

    val redirectUri: String = configuredRedirectUri.toString()

    override val isConfigured: Boolean
        get() = missingConfiguration().isEmpty() && isGooglePlayServicesAvailable()

    override val unavailableReason: String?
        get() = missingConfiguration().firstOrNull() ?: "Google Play Services not available on this device"

    override val currentAccountId: String?
        get() = (_state.value as? GoogleAuthState.SignedIn)?.accountId

    init {
        if (isConfigured) restoreSession()
    }

    /** Creates a one-time PKCE URL for Google OAuth flow. */
    @Suppress("MemberVisibilityCanBePrivate")
    fun createGoogleLoginUri(): Result<String> {
        val missing = missingConfiguration()
        if (missing.isNotEmpty()) {
            _state.value = GoogleAuthState.NotConfigured(missing)
            return Result.failure(IllegalStateException(missing.joinToString()))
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
        _state.value = GoogleAuthState.Authorizing()

        val authUrl = "${projectUrl}/auth/v1/authorize" +
            "?provider=google" +
            "&redirect_to=${Uri.encode(redirectUri)}" +
            "&code_challenge=${Uri.encode(challenge)}" +
            "&code_challenge_method=s256" +
            "&state=${Uri.encode(oauthState)}"

        return Result.success(authUrl)
    }

    /** Creates an intent to launch the Google sign-in flow. */
    override fun signInWithGoogleIntent(): Result<Intent> = runCatching {
        ensureConfigured()
        googleSignInClient.signInIntent
    }

    /** Handles the signed-in result from the Google Sign-In activity. */
    fun handleSignInResult(requestCode: Int, resultData: Intent?): Result<GoogleAuthState> = runCatching {
        val signInResult = GoogleSignIn.getSignInResultFromIntent(resultData)
            ?: throw IllegalArgumentException("No sign-in result data")

        when (val status = signInResult.status.statusCode) {
            com.google.android.gms.common.api.Status.SUCCESS -> {
                val account: GoogleSignInAccount = signInResult.signInAccount
                    ?: throw FirebaseAuthException(
                        FirebaseAuthException.ERROR_USER_NULL,
                        "Google Sign-In account is null",
                        null,
                    )

                val idToken = account.idToken
                    ?: throw FirebaseAuthException(
                        FirebaseAuthException.ERROR_MISSING_TOKEN,
                        "Google Sign-In account has no ID token",
                        null,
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
                }.addOnFailureListener { error ->
                    _state.value = GoogleAuthState.Error(error.userMessage())
                }

                GoogleAuthState.SignedIn(
                    accountId = account.email ?: "unknown",
                    displayName = account.displayName,
                    photoUrl = account.photoUrl?.toString(),
                    idToken = idToken,
                )
            }
            else -> throw IllegalStateException("Google Sign-In failed: ${signInResult.status.statusCode}")
        }.onFailure { error ->
            _state.value = GoogleAuthState.Error(error.userMessage())
        }
    }

    /** Handles an auth callback deep link. Returns true only for an exact URI match. */
    override fun handleAuthCallback(intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        if (!isGoogleAuthCallback(uri)) return false

        val authError = uri.getQueryParameter("error_description")
            ?: uri.getQueryParameter("error")
        if (!authError.isNullOrBlank()) {
            clearPendingPkce()
            _state.value = GoogleAuthState.Error(authError)
            return true
        }

        val expectedState = secureStore.getString(KEY_OAUTH_STATE)
        val returnedState = uri.getQueryParameter("state")
        if (expectedState.isNullOrBlank() || returnedState.isNullOrBlank() || expectedState != returnedState) {
            clearPendingPkce()
            _state.value = GoogleAuthState.Error("The Google sign-in callback could not be verified. Start sign-in again.")
            return true
        }

        val code = uri.getQueryParameter("code")
        if (code.isNullOrBlank()) {
            clearPendingPkce()
            _state.value = GoogleAuthState.Error("Google callback did not contain an authorization code.")
            return true
        }

        scope.launch { exchangeCodeForSession(code) }
        return true
    }

    /** Signs the current user out of Google and Firebase. */
    override suspend fun signOut(): AuthResult = runCatching {
        firebaseAuth.signOut()
        googleSignInClient.signOut()
        clearLocalSession()
        AuthResult.SignedIn
    }.getOrElse {
        _state.value = GoogleAuthState.Error(it.userMessage())
        AuthResult.Failure(it.userMessage(), it)
    }

    override suspend fun linkAccount(provider: AuthProviderType): AuthResult = runCatching {
        ensureConfigured()
        when (provider) {
            AuthProviderType.GOOGLE -> {
                // TODO: Implement account linking flow
                AuthResult.SignedIn // Placeholder - actual linking requires UI flow
            }
        }
    }.getOrElse {
        AuthResult.Failure(it.userMessage(), it)
    }

    override suspend fun unlinkAccount(provider: AuthProviderType): AuthResult = runCatching {
        ensureConfigured()
        when (provider) {
            AuthProviderType.GOOGLE -> AuthResult.SignedOut
        }
    }.getOrElse {
        AuthResult.Failure(it.userMessage(), it)
    }

    override fun signInUri(): Uri? {
        return try {
            check(configurationIsValid()) { "Google auth configuration is invalid" }
            configuredRedirectUri
        } catch (_: Exception) {
            null
        }
    }

    private fun configurationIsValid(): Boolean = missingConfiguration().isEmpty()

    private suspend fun exchangeCodeForSession(code: String) {
        val verifier = secureStore.getString(KEY_PKCE_VERIFIER)
        val createdAt = secureStore.getString(KEY_PKCE_CREATED_AT)?.toLongOrNull()
        if (verifier.isNullOrBlank() || createdAt == null ||
            System.currentTimeMillis() - createdAt > PKCE_MAX_AGE_MS
        ) {
            clearPendingPkce()
            _state.value = GoogleAuthState.Error("The login request expired. Start Google sign-in again.")
            return
        }

        val body = JSONObject()
            .put("auth_code", code)
            .put("code_verifier", verifier)
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)

        val request = Request.Builder()
            .url("${projectUrl}/auth/v1/token?grant_type=pkce")
            .post(body)
            .header("apikey", publishableKey)
            .header("Content-Type", "application/json")
            .build()

        val result = runCatching {
            httpClient.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val parsed = runCatching { JSONObject(text) }.getOrNull()
                    val message = parsed?.optString("msg")?.takeIf { it.isNotBlank() }
                        ?: parsed?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: parsed?.optString("error_description")?.takeIf { it.isNotBlank() }
                        ?: parsed?.optString("error")?.takeIf { it.isNotBlank() }
                        ?: "Google auth request failed with HTTP ${response.code}."
                    throw RuntimeException(SupabaseAuthException(response.code, message))
                }
                if (text.isNotBlank()) JSONObject(text) else JSONObject()
            }
        }.mapCatching { json ->
            GoogleAuthSession.fromSupabase(json)
        }

        clearPendingPkce()
        result.onSuccess { session ->
            secureStore.putString(KEY_SESSION, JSONObject()
                .put("accountId", session.userEmail)
                .put("displayName", session.displayName ?: "")
                .put("photoUrl", session.photoUrl ?: "")
                .put("idToken", session.idToken ?: "")
                .toString())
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

    fun clearLocalSession() {
        secureStore.remove(KEY_SESSION)
        clearPendingPkce()
        _state.value = if (isConfigured) GoogleAuthState.SignedOut else initialState()
    }

    private fun clearPendingPkce() {
        secureStore.remove(KEY_PKCE_VERIFIER)
        secureStore.remove(KEY_OAUTH_STATE)
        secureStore.remove(KEY_PKCE_CREATED_AT)
    }

    private fun initialState(): GoogleAuthState {
        val missing = missingConfiguration()
        return if (missing.isEmpty()) GoogleAuthState.SignedOut else GoogleAuthState.NotConfigured(missing)
    }

    private fun missingConfiguration(): List<String> = buildList {
        val parsedUrl = Uri.parse(projectUrl)
        if (parsedUrl.scheme != "https" ||
            parsedUrl.host.isNullOrBlank() ||
            projectUrl.contains("your-project", ignoreCase = true)
        ) {
            add("SUPABASE_URL")
        }

        if (!isValidPublishableKey(publishableKey)) {
            add("SUPABASE_PUBLISHABLE_KEY")
        }

        val redirectScheme = configuredRedirectUri.scheme.orEmpty().lowercase()
        val validRedirect = when (redirectScheme) {
            "https" ->
                !configuredRedirectUri.host.isNullOrBlank() &&
                    !configuredRedirectUri.host.orEmpty().contains("example", ignoreCase = true) &&
                    !configuredRedirectUri.path.isNullOrBlank()
            "minehost" ->
                configuredRedirectUri.host == "auth" && configuredRedirectUri.path == "/callback"
            else -> false
        }

        if (!validRedirect) {
            add("MINEHOST_AUTH_REDIRECT_URI")
        }
    }

    private fun ensureConfigured() {
        val missing = missingConfiguration()
        check(missing.isEmpty()) { "Google auth configuration is missing: ${missing.joinToString()}" }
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

    private fun isGoogleAuthCallback(uri: Uri): Boolean {
        return uri.scheme.equals(configuredRedirectUri.scheme, ignoreCase = true) &&
            uri.host.equals(configuredRedirectUri.host, ignoreCase = true) &&
            uri.path == configuredRedirectUri.path
    }

    private fun isGooglePlayServicesAvailable(): Boolean {
        val availability = com.google.android.gms.common.GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(applicationContext)
        return availability == com.google.android.gms.common.ConnectionResult.SUCCESS
    }

    private fun restoreSession() {
        scope.launch {
            val stored = secureStore.getString(KEY_SESSION)
            if (stored.isNullOrBlank()) {
                _state.value = GoogleAuthState.SignedOut
                return@launch
            }
            val session = runCatching { JSONObject(stored) }.getOrNull()
            if (session == null) {
                secureStore.remove(KEY_SESSION)
                _state.value = GoogleAuthState.SignedOut
                return@launch
            }
            _state.value = GoogleAuthState.SignedIn(
                accountId = session.optString("accountId", "unknown"),
                displayName = session.optString("displayName", null),
                photoUrl = session.optString("photoUrl", null).takeIf { it.isNotBlank() },
                idToken = session.optString("idToken", null),
            )
        }
    }

    private fun Throwable.userMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    companion object {
        private const val KEY_SESSION = "session"
        private const val KEY_PKCE_VERIFIER = "pkce_verifier"
        private const val KEY_OAUTH_STATE = "oauth_state"
        private const val KEY_PKCE_CREATED_AT = "pkce_created_at"
        private const val PKCE_MAX_AGE_MS = 10 * 60 * 1000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

/** Sealed class representing Google auth state. */
sealed class GoogleAuthState {
    /** Sign-in is not configured because required fields are missing. */
    data class NotConfigured(val reasons: List<String>) : GoogleAuthState()

    /** Currently signed in with Google. */
    data class SignedIn(
        val accountId: String,
        val displayName: String?,
        val photoUrl: String?,
        val idToken: String?,
    ) : GoogleAuthState()

    /** No Google account is signed in. */
    object SignedOut : GoogleAuthState()

    /** Sign-in flow is in progress. */
    object Authorizing : GoogleAuthState()

    /** An error occurred during sign-in. */
    data class Error(val message: String) : GoogleAuthState()
}

/** Session data captured from Google auth. */
data class GoogleAuthSession(
    val userEmail: String,
    val displayName: String?,
    val photoUrl: String?,
    val idToken: String?,
) {
    companion object {
        fun fromSupabase(json: JSONObject): GoogleAuthSession {
            return GoogleAuthSession(
                userEmail = json.optString("user_email", json.optString("aud", json.optString("access_token", ""))),
                displayName = json.optString("display_name", null),
                photoUrl = json.optString("photo_url", null).takeIf { it.isNotBlank() },
                idToken = json.optString("id_token", null),
            )
        }
    }
}