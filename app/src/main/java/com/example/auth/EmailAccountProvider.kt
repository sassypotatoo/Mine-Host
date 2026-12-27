package com.example.auth

/**
 * Client-side contract for email/password account creation, sign-in, linking and
 * password reset.
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC implements these paths end-to-end against Firebase Auth email/password
 * and links them to its subscription account. MineHost currently uses Supabase PKCE
 * auth for Google only and has no email/password or account-linking backend yet.
 *
 * The recovered SignUp / LinkAccount / Login UI is ported ahead of that backend and
 * calls this contract. While [UnavailableEmailAccountProvider] is bound every call
 * returns an honest failure and the UI surfaces that message; it never fabricates an
 * account, session or success state. When the production backend is provisioned,
 * bind a real implementation through [com.example.backend.BackendRegistry].
 */
data class EmailAccountIdentity(
    val id: String,
    val email: String,
)

interface EmailAccountProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /** Creates a new email/password account. */
    suspend fun signUp(email: String, password: String): Result<EmailAccountIdentity>

    /** Signs in an existing email/password account. */
    suspend fun signIn(email: String, password: String): Result<EmailAccountIdentity>

    /** Links an email/password credential to the current account. */
    suspend fun linkAccount(email: String, password: String): Result<EmailAccountIdentity>

    /** Sends a password reset email. */
    suspend fun requestPasswordReset(email: String): Result<Unit>
}

/** Honest failure used by scaffolded backend contracts that are not connected yet. */
class BackendFeatureUnavailableException(message: String) : IllegalStateException(message)

/**
 * Default implementation that is intentionally unavailable.
 *
 * No method succeeds; the exact reason is returned so the ported screens can show an
 * honest message instead of pretending the account action worked.
 */
object UnavailableEmailAccountProvider : EmailAccountProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Email and password accounts are not connected in this build yet. " +
            "They will be connected for production launch; Google sign-in is the only working method right now."

    private fun unavailable(): BackendFeatureUnavailableException =
        BackendFeatureUnavailableException(unavailableReason)

    override suspend fun signUp(email: String, password: String): Result<EmailAccountIdentity> =
        Result.failure(unavailable())

    override suspend fun signIn(email: String, password: String): Result<EmailAccountIdentity> =
        Result.failure(unavailable())

    override suspend fun linkAccount(email: String, password: String): Result<EmailAccountIdentity> =
        Result.failure(unavailable())

    override suspend fun requestPasswordReset(email: String): Result<Unit> =
        Result.failure(unavailable())
}
