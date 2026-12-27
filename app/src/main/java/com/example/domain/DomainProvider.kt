package com.example.domain

/**
 * Client-side contract for the remote public address / custom subdomain service.
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC claims tunnel addresses and custom subdomains through api.anvil-mc.com and
 * stores them in Firestore. MineHost has no hosted address/domain backend yet, so the
 * recovered ChangeSubdomain and ClaimAddress screens are ported ahead of it and call
 * this contract. While [UnavailableDomainProvider] is bound every call fails honestly
 * and no address is shown as claimed.
 */
data class DomainRegion(
    val id: String,
    val label: String,
    val locality: String,
)

data class DomainAvailability(
    val available: Boolean,
    val reason: String? = null,
)

data class ClaimedDomain(
    val subdomain: String,
    val regionId: String,
    val address: String,
)

interface DomainProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /** The public suffix used for claimed addresses, or null when no service is configured. */
    val addressSuffix: String?

    /** Regions offered by the claim service. */
    suspend fun regions(): Result<List<DomainRegion>>

    /** Checks whether [subdomain] is available for claiming. */
    suspend fun checkAvailability(subdomain: String): Result<DomainAvailability>

    /** Claims a new public address. */
    suspend fun claimAddress(subdomain: String, regionId: String): Result<ClaimedDomain>

    /** Changes the subdomain/region of an existing claimed address. */
    suspend fun changeSubdomain(subdomain: String, regionId: String): Result<ClaimedDomain>

    /** Reads the currently claimed address, or null when none is claimed. */
    suspend fun currentAddress(): Result<ClaimedDomain?>
}

/**
 * Default implementation that is intentionally unavailable.
 *
 * No address can be checked, claimed or changed until a real domain backend is bound.
 */
object UnavailableDomainProvider : DomainProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Custom addresses are not connected in this build yet. " +
            "They will be connected for production launch; no address can be claimed right now."
    override val addressSuffix: String? = null

    private fun unavailable(): com.example.auth.BackendFeatureUnavailableException =
        com.example.auth.BackendFeatureUnavailableException(unavailableReason)

    override suspend fun regions(): Result<List<DomainRegion>> = Result.failure(unavailable())

    override suspend fun checkAvailability(subdomain: String): Result<DomainAvailability> =
        Result.failure(unavailable())

    override suspend fun claimAddress(subdomain: String, regionId: String): Result<ClaimedDomain> =
        Result.failure(unavailable())

    override suspend fun changeSubdomain(subdomain: String, regionId: String): Result<ClaimedDomain> =
        Result.failure(unavailable())

    override suspend fun currentAddress(): Result<ClaimedDomain?> = Result.failure(unavailable())
}
