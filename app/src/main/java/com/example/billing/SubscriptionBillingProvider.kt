package com.example.billing

import com.example.auth.BackendFeatureUnavailableException

/**
 * Client-side contract for the subscription catalog, purchases and restore flow.
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC loads Stripe/Play plan prices and trial metadata from its backend and
 * completes purchases through Google Play Billing / Stripe. MineHost has neither a
 * billing backend nor an entitlement store yet. The recovered subscription screen is
 * compiled in ahead of launch and calls this contract; while
 * [UnavailableSubscriptionBillingProvider] is bound the catalog request fails and the
 * screen shows the recovered "Unavailable" price labels, never invented prices or a
 * fake active subscription.
 */
data class SubscriptionPlanOffer(
    val id: String,
    val priceLabel: String,
    val subtitle: String? = null,
    val bandLabel: String? = null,
    val trialLabel: String? = null,
)

data class SubscriptionPromoOffer(
    val chip: String,
    val percentLabel: String,
    val title: String,
    val subtitle: String,
    val endsAtMillis: Long,
)

data class TrialTimelineDetails(
    val todayText: String,
    val reminderText: String,
    val chargeText: String,
)

data class SubscriptionCatalog(
    val monthly: SubscriptionPlanOffer,
    val yearly: SubscriptionPlanOffer,
    val discountBadge: String? = null,
    val billingInfo: String? = null,
    val promoRenewalNote: String? = null,
    val promo: SubscriptionPromoOffer? = null,
    val trialTimeline: TrialTimelineDetails? = null,
)

sealed interface SubscriptionRestoreResult {
    data object Restored : SubscriptionRestoreResult
    data object NoActiveSubscription : SubscriptionRestoreResult
}

interface SubscriptionBillingProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /** Loads plan prices, trial details and any active promotion. */
    suspend fun catalog(): Result<SubscriptionCatalog>

    /** Purchases the selected plan id (for example `stripe-yearly`). */
    suspend fun purchase(planId: String): Result<Unit>

    /** Restores previous purchases / entitlements from the store. */
    suspend fun restorePurchases(): Result<SubscriptionRestoreResult>
}

/**
 * Default implementation that is intentionally unavailable.
 *
 * No catalog, purchase or restore succeeds and nothing reports an entitlement.
 */
object UnavailableSubscriptionBillingProvider : SubscriptionBillingProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Subscriptions are not connected in this build yet. " +
            "They will be connected for production launch; no purchase or restore can be made right now."

    private fun unavailable(): BackendFeatureUnavailableException =
        BackendFeatureUnavailableException(unavailableReason)

    override suspend fun catalog(): Result<SubscriptionCatalog> = Result.failure(unavailable())

    override suspend fun purchase(planId: String): Result<Unit> = Result.failure(unavailable())

    override suspend fun restorePurchases(): Result<SubscriptionRestoreResult> = Result.failure(unavailable())
}