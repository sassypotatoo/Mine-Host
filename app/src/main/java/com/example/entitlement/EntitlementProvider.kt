package com.example.entitlement

/**
 * Client-side interface for subscription, payment and entitlement gating.
 *
 * IMPLEMENTATION STATUS: DEFERRED.
 *
 * Anvil MC implements this end-to-end against Stripe + Firestore:
 *   - Customer portal via backend session (`api.anvil-mc.com/api/stripe/create-portal-session`)
 *     and checkout (`LB1/t`). Entitlements read from Firestore `users/{uid}`.
 *   - SKUs `stripe-yearly` (default) / `stripe-monthly`.
 *   - Feature gating flags: `claim_ip`, `theme`, `tunnel_expired`, `ai_limit`, `voice_chat`.
 *   - No Google Play Billing client; no `com.android.vending.BILLING`.
 *   - `TrialReminder$Receiver` / `PromoReminder$Receiver` alarm receivers re-arm on
 *     BOOT_COMPLETED / MY_PACKAGE_REPLACED.
 *
 * MineHost does NOT yet have Stripe credentials, a backend checkout/portal session
 * endpoint, or an entitlement store. Until that infrastructure exists this interface
 * is deliberately unimplemented: [isConfigured] is false and every [entitled]/[gate]
 * call returns [EntitlementResult.Unavailable] with an actionable reason. No UI is
 * allowed to show entitlements as active.
 *
 * The interface is prepared so that when a billing backend + entitlement store are
 * provisioned, a single implementation can be swapped in (e.g. via DI or a provider
 * registry) without touching feature-gating call sites.
 */
sealed class EntitlementResult {
    object Entitled : EntitlementResult()
    data class NotEntitled(val requiredFeature: EntitlementFeature) : EntitlementResult()
    object AlreadyEntitled : EntitlementResult()
    data class Unavailable(val reason: String) : EntitlementResult()
    data class Failure(val message: String, val cause: Throwable? = null) : EntitlementResult()
}

/**
 * Entitlement features recovered from Anvil's `SubscriptionFragment` gating logic.
 */
enum class EntitlementFeature {
    CLAIM_IP,
    THEME,
    TUNNEL_EXPIRED,
    AI_LIMIT,
    VOICE_CHAT
}

/**
 * Contract for an entitlement provider (Stripe/Firestore in Anvil).
 *
 * All suspending methods are safe to call from any coroutine context. An
 * implementation MUST NOT fabricate entitlements or report paid features as active
 * without a real backend entitlement record.
 */
interface EntitlementProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /**
     * Checks whether the current user is entitled to [feature].
     * Returns [EntitlementResult.Entitled] only when a real entitlement record exists.
     */
    suspend fun entitled(feature: EntitlementFeature): EntitlementResult

    /** Opens the customer portal/checkout for managing the subscription (Stripe portal session). */
    suspend fun openSubscriptionManagement(): EntitlementResult

    /** Refreshes entitlements from the backend store. */
    suspend fun refreshEntitlements(): EntitlementResult

    /** Whether a specific feature gate is currently blocking the user. */
    fun isGated(feature: EntitlementFeature): Boolean
}

/**
 * Default in-memory implementation that is intentionally unavailable.
 *
 * Use this until Stripe credentials, a checkout/portal backend, and an entitlement
 * store are provisioned. Every call returns [EntitlementResult.Unavailable] with an
 * actionable reason, so callers and UI can surface an honest "entitlements not
 * configured" state instead of gating features on fabricated records.
 */
object UnavailableEntitlementProvider : EntitlementProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Subscription and entitlements are not configured. Provision Stripe credentials, " +
        "a checkout/portal backend, and an entitlement store, then bind an " +
        "EntitlementProvider implementation."

    override suspend fun entitled(feature: EntitlementFeature): EntitlementResult =
        EntitlementResult.Unavailable(unavailableReason)

    override suspend fun openSubscriptionManagement(): EntitlementResult =
        EntitlementResult.Unavailable(unavailableReason)

    override suspend fun refreshEntitlements(): EntitlementResult =
        EntitlementResult.Unavailable(unavailableReason)

    override fun isGated(feature: EntitlementFeature): Boolean =
        false // No real entitlement store -> never block on a fabricated gate.
}
