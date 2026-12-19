package com.example.auth

import android.content.Intent
import android.net.Uri

/**
 * Client-side interface for authentication and account linking.
 *
 * IMPLEMENTATION STATUS: DEFERRED (Google login / account linking).
 *
 * Anvil MC implements this end-to-end against Firebase Auth + Google Sign-In:
 *   - Google ID token via androidx.credentials; no email/password paths (the
 *     Login/SignUp/LinkAccount UI fields funnel to Google credential).
 *   - `LoginFragment` / `SignUpFragment` / `LinkAccountFragment` use FirebaseAuth
 *     + Google ID token + Stripe premium page.
 *   - GenericIdpActivity / SignInHubActivity handle the Google IDP flow.
 *   - Current-user via `ProfileFragment.g0` FirebaseAuth.
 *
 * MineHost uses Supabase PKCE auth ([SupabaseAuthManager]) and keeps it. Google
 * login via a separate Firebase/Google provider is NOT wired yet because there are
 * no Google OAuth client credentials, no Firebase project, and no account-linking
 * backend. Until that infrastructure exists this interface is deliberately
 * unimplemented: [isConfigured] is false and [signInWithGoogle]/[linkGoogleAccount]
 * return [AuthResult.Unavailable]. No UI is allowed to show Google login as working.
 *
 * The interface is prepared so that when Google OAuth/Firebase credentials and an
 * account-linking backend are provisioned, a single implementation can be swapped in
 * alongside the existing Supabase PKCE path.
 */
sealed class AuthResult {
    object SignedIn : AuthResult()
    object AlreadySignedIn : AuthResult()
    object SignedOut : AuthResult()
    data class Linked(val provider: String) : AuthResult()
    object AlreadyLinked : AuthResult()
    data class Unavailable(val reason: String) : AuthResult()
    data class Failure(val message: String, val cause: Throwable? = null) : AuthResult()
}

/**
 * External identity providers recovered from Anvil's auth flow.
 */
enum class AuthProviderType {
    GOOGLE
}

/**
 * Contract for an auth provider (Firebase/Google in Anvil; Supabase PKCE in MineHost).
 *
 * All suspending methods are safe to call from any coroutine context. An
 * implementation MUST not fabricate sessions or tokens, and must not report an
 * account as linked without a real identity-provider confirmation.
 */
interface AuthProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /** The currently signed-in external account id, or null when unsigned. */
    val currentAccountId: String?

    /**
     * Starts a Google sign-in flow. Returns an intent the caller should launch,
     * or [AuthResult.Unavailable] when Google credentials are not provisioned.
     */
    fun signInWithGoogleIntent(): Result<Intent>

    /** Handles an auth callback deep link. Returns true only for an exact URI match. */
    fun handleAuthCallback(intent: Intent?): Boolean

    /**
     * Links the current user's account to [provider]. Returns [AuthResult.Linked]
     * only when the identity provider confirms the link.
     */
    suspend fun linkAccount(provider: AuthProviderType): AuthResult

    /** Unlinks [provider] from the current user's account. */
    suspend fun unlinkAccount(provider: AuthProviderType): AuthResult

    /** Signs the current user out of this provider. */
    suspend fun signOut(): AuthResult

    /** The deep-link URI to open for signing in, or null when not configured. */
    fun signInUri(): Uri?
}

/**
 * Default in-memory implementation that is intentionally unavailable.
 *
 * Use this until Google OAuth/Firebase credentials and an account-linking backend
 * are provisioned. Every call returns [AuthResult.Unavailable] with an actionable
 * reason, so callers and UI can surface an honest "Google login not configured"
 * state instead of pretending sign-in works.
 */
object UnavailableAuthProvider : AuthProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Google login and account linking are not configured. Provision Google OAuth " +
        "client credentials, a Firebase/IdP project, and an account-linking backend, " +
        "then bind an AuthProvider implementation. MineHost's Supabase PKCE path " +
        "remains the configured auth method in the meantime."

    override val currentAccountId: String? = null

    override fun signInWithGoogleIntent(): Result<Intent> =
        Result.failure(IllegalStateException(unavailableReason))

    override fun handleAuthCallback(intent: Intent?): Boolean = false

    override suspend fun linkAccount(provider: AuthProviderType): AuthResult =
        AuthResult.Unavailable(unavailableReason)

    override suspend fun unlinkAccount(provider: AuthProviderType): AuthResult =
        AuthResult.Unavailable(unavailableReason)

    override suspend fun signOut(): AuthResult =
        AuthResult.Unavailable(unavailableReason)

    override fun signInUri(): Uri? = null
}
