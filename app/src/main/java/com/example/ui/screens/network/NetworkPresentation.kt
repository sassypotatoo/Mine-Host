package com.example.ui.screens.network

import com.example.friends.ServerRole
import com.example.tunnel.TunnelStatus
import com.example.tunnel.TunnelUiStatus
import com.example.tunnel.toUiStatus

/**
 * Pure presentation helpers for MineHost's network and friend-access screen.
 * Every value maps real FRP tunnel and friend-access state; nothing is fabricated.
 */
object NetworkPresentation {
    const val TITLE = "Network & Friends"
    const val SUBTITLE = "Self-hosted FRP tunnel and friend access"
    const val TUNNEL_TITLE = "FRP UDP tunnel"
    const val FRIEND_TITLE = "Friend access"
    const val EMPTY_MEMBERS = "No friends have access yet."
    const val EMPTY_INVITATIONS = "No invitations yet."
    const val NOT_CONFIGURED = "Supabase/Google login is not configured. Friend access remains disabled."
    const val SIGN_IN_REQUIRED = "Sign in from Account before enabling friend access."
    const val CHECKSUM_HINT = "Enter the 64-character SHA-256 checksum of the FRPC publisher binary."

    val INVITABLE_ROLES: List<ServerRole> = listOf(ServerRole.ADMIN, ServerRole.OPERATOR, ServerRole.VIEWER)

    fun tunnelStateLabel(status: TunnelStatus): String = when (status.toUiStatus()) {
        TunnelUiStatus.DISCONNECTED -> "Disconnected"
        TunnelUiStatus.WAITING_FOR_STARTUP -> "Waiting for startup"
        TunnelUiStatus.CONNECTING -> "Connecting"
        TunnelUiStatus.CONNECTED -> "Connected"
        TunnelUiStatus.RECONNECTING -> "Reconnecting"
        TunnelUiStatus.FAILED -> "Failed"
    }

    fun canStartTunnel(status: TunnelStatus): Boolean =
        status == TunnelStatus.STOPPED || status == TunnelStatus.ERROR

    fun canStopTunnel(status: TunnelStatus): Boolean =
        status != TunnelStatus.STOPPED && status != TunnelStatus.STOPPING && status != TunnelStatus.CONNECTING

    fun checksumValid(input: String): Boolean = input.trim().matches(Regex("[a-fA-F0-9]{64}"))

    fun inviteEnabled(remoteAccessEnabled: Boolean, email: String): Boolean =
        remoteAccessEnabled && email.isNotBlank()

    fun roleLabel(role: ServerRole): String = when (role) {
        ServerRole.OWNER -> "Owner"
        ServerRole.ADMIN -> "Admin"
        ServerRole.OPERATOR -> "Operator"
        ServerRole.VIEWER -> "Viewer"
    }

    fun memberLabel(userId: String, role: ServerRole): String =
        userId.take(8) + " • " + roleLabel(role)

    fun invitationLabel(email: String, role: ServerRole, status: String): String =
        email + " • " + roleLabel(role) + " • " + status

    fun publicAddressLabel(address: String?): String = address?.takeIf { it.isNotBlank() } ?: "No public address reported"

    fun latencyLabel(latencyMs: Long?): String? = latencyMs?.let { "Relay latency: " + it + " ms" }
}
