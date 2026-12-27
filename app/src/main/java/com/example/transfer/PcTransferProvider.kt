package com.example.transfer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * PC-transfer contract recovered from `c8/b.O(Context, String)` (sheet_pc_transfer,
 * sheet_trusted_computers, PcTransferService, PcTransferApproval).
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC routes PC requests through `dashboard.anvil-mc.com`, a device relay, and a
 * desktop transfer service. MineHost does not have that backend or a PC transport yet, so
 * the default provider below never opens a session, never lists a fake remembered computer,
 * and returns an explanatory failure for every mutating action. The recovered sheet UI is
 * ready to bind to a real provider later without touching the screen.
 */
data class TrustedComputer(
    val id: String,
    val name: String,
    val lastUsedLabel: String? = null,
)

data class PcTransferActiveSession(
    val serverName: String,
    val deviceName: String,
    val statusLabel: String? = null,
)

data class PcTransferSnapshot(
    val configured: Boolean,
    val unavailableReason: String?,
    val dashboardAddress: String?,
    val activeSession: PcTransferActiveSession?,
    val trustedComputers: List<TrustedComputer>,
    val allowDashboardRequests: Boolean,
    val allowRemoteStart: Boolean,
)

interface PcTransferProvider {
    val isConfigured: Boolean
    val unavailableReason: String?
    val snapshot: StateFlow<PcTransferSnapshot>

    suspend fun stopActiveSession(): Result<Unit>
    suspend fun removeTrustedComputer(computerId: String): Result<Unit>
    suspend fun setAllowDashboardRequests(enabled: Boolean): Result<Unit>
    suspend fun setAllowRemoteStart(enabled: Boolean): Result<Unit>
}

object UnavailablePcTransferProvider : PcTransferProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "PC file transfer isn't connected in this build yet. It needs the Anvil-MC " +
            "dashboard relay and desktop transfer service."

    private val unavailableSnapshot = PcTransferSnapshot(
        configured = false,
        unavailableReason = unavailableReason,
        dashboardAddress = null,
        activeSession = null,
        trustedComputers = emptyList(),
        allowDashboardRequests = false,
        allowRemoteStart = false,
    )

    private val _snapshot = MutableStateFlow(unavailableSnapshot)
    override val snapshot: StateFlow<PcTransferSnapshot> = _snapshot.asStateFlow()

    private fun unavailable(): com.example.auth.BackendFeatureUnavailableException =
        com.example.auth.BackendFeatureUnavailableException(unavailableReason)

    override suspend fun stopActiveSession(): Result<Unit> = Result.failure(unavailable())

    override suspend fun removeTrustedComputer(computerId: String): Result<Unit> =
        Result.failure(unavailable())

    override suspend fun setAllowDashboardRequests(enabled: Boolean): Result<Unit> =
        Result.failure(unavailable())

    override suspend fun setAllowRemoteStart(enabled: Boolean): Result<Unit> =
        Result.failure(unavailable())
}
