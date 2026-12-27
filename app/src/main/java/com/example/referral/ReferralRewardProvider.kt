package com.example.referral

/**
 * Client-side contract for the referral rewards backend.
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC tracks referral codes, milestones and free-month rewards in Firestore and
 * creates Stripe promo codes for completed referrals. MineHost keeps a local
 * attribution-only [ReferralStore] (which records the incoming code and nothing else).
 * The recovered referral dialog and code-entry UI are ported ahead of the rewards
 * backend and call this contract; while [UnavailableReferralRewardProvider] is bound
 * every call fails honestly and no referral progress or reward is shown.
 */
data class ReferralSummary(
    val code: String?,
    val completed: Int,
    val target: Int,
    val rewardStatus: String?,
    val lifetimeReward: Boolean,
)

/** Result of applying another account's referral code. */
data class ReferralApplyResult(
    val code: String,
    val bonusDays: Int,
)

interface ReferralRewardProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /** Loads the signed-in account's referral progress. */
    suspend fun summary(): Result<ReferralSummary>

    /** Creates a referral code for the current account. */
    suspend fun createCode(): Result<String>

    /** Applies another person's referral code to the current account. */
    suspend fun applyCode(code: String): Result<ReferralApplyResult>
}

/**
 * Default implementation that is intentionally unavailable.
 *
 * No code is created or applied and no reward is reported until the backend exists.
 */
object UnavailableReferralRewardProvider : ReferralRewardProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Referral rewards are not connected in this build yet. " +
            "They will be connected for production launch; referral links only record attribution locally."

    private fun unavailable(): com.example.auth.BackendFeatureUnavailableException =
        com.example.auth.BackendFeatureUnavailableException(unavailableReason)

    override suspend fun summary(): Result<ReferralSummary> = Result.failure(unavailable())

    override suspend fun createCode(): Result<String> = Result.failure(unavailable())

    override suspend fun applyCode(code: String): Result<ReferralApplyResult> = Result.failure(unavailable())
}
