package com.example.webdashboard

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Web-dashboard contract recovered from X1/a1.a(...) (sheet_web_dashboard,
 * item_web_dashboard_feature, web_dash_* strings).
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC opens dashboard.anvil-mc.com, reads a Firebase trial status and signs in with
 * Google/email. MineHost has no dashboard relay, account backend or subscription backend,
 * so the default provider below exposes no fake address, account, plan or trial and the
 * sheet shows the recovered feature list with an honest unavailable explanation. A future
 * real provider can bind through BackendRegistry without changing the screen.
 */
enum class WebDashboardPlanState { NONE, TRIAL, LOCKED }

data class WebDashboardPlanInfo(
    val state: WebDashboardPlanState = WebDashboardPlanState.NONE,
    val trialRemainingMinutes: Int = 0,
)

data class WebDashboardSnapshot(
    val configured: Boolean,
    val unavailableReason: String?,
    val dashboardAddress: String?,
    val dashboardUrl: String?,
    val signedIn: Boolean,
    val accountLabel: String?,
    val accountProvider: String?,
    val plan: WebDashboardPlanInfo,
)

interface WebDashboardProvider {
    val isConfigured: Boolean
    val unavailableReason: String?
    val snapshot: StateFlow<WebDashboardSnapshot>
}

object UnavailableWebDashboardProvider : WebDashboardProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "The web dashboard isn't connected in this build yet. It needs a MineHost " +
            "dashboard relay and account backend."

    private val unavailableSnapshot = WebDashboardSnapshot(
        configured = false,
        unavailableReason = unavailableReason,
        dashboardAddress = null,
        dashboardUrl = null,
        signedIn = false,
        accountLabel = null,
        accountProvider = null,
        plan = WebDashboardPlanInfo(),
    )

    private val _snapshot = MutableStateFlow(unavailableSnapshot)
    override val snapshot: StateFlow<WebDashboardSnapshot> = _snapshot.asStateFlow()
}
