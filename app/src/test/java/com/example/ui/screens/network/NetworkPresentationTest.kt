package com.example.ui.screens.network

import com.example.friends.ServerRole
import com.example.tunnel.TunnelStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkPresentationTest {
    @Test
    fun tunnelStateLabelsCoverEveryStatus() {
        assertEquals("Disconnected", NetworkPresentation.tunnelStateLabel(TunnelStatus.STOPPED))
        assertEquals("Disconnected", NetworkPresentation.tunnelStateLabel(TunnelStatus.STOPPING))
        assertEquals("Waiting for startup", NetworkPresentation.tunnelStateLabel(TunnelStatus.STARTING))
        assertEquals("Connecting", NetworkPresentation.tunnelStateLabel(TunnelStatus.CONNECTING))
        assertEquals("Connected", NetworkPresentation.tunnelStateLabel(TunnelStatus.RUNNING))
        assertEquals("Reconnecting", NetworkPresentation.tunnelStateLabel(TunnelStatus.RECONNECTING))
        assertEquals("Failed", NetworkPresentation.tunnelStateLabel(TunnelStatus.ERROR))
    }

    @Test
    fun startAndStopAvailabilityMatchesTunnelLifecycle() {
        assertTrue(NetworkPresentation.canStartTunnel(TunnelStatus.STOPPED))
        assertTrue(NetworkPresentation.canStartTunnel(TunnelStatus.ERROR))
        assertFalse(NetworkPresentation.canStartTunnel(TunnelStatus.RUNNING))
        assertFalse(NetworkPresentation.canStartTunnel(TunnelStatus.CONNECTING))

        assertFalse(NetworkPresentation.canStopTunnel(TunnelStatus.STOPPED))
        assertFalse(NetworkPresentation.canStopTunnel(TunnelStatus.STOPPING))
        assertFalse(NetworkPresentation.canStopTunnel(TunnelStatus.CONNECTING))
        assertTrue(NetworkPresentation.canStopTunnel(TunnelStatus.RUNNING))
        assertTrue(NetworkPresentation.canStopTunnel(TunnelStatus.ERROR))
    }

    @Test
    fun checksumRequiresSixtyFourHexCharacters() {
        assertTrue(NetworkPresentation.checksumValid("a".repeat(64)))
        assertTrue(NetworkPresentation.checksumValid("  " + "A1b2".repeat(16) + "  "))
        assertFalse(NetworkPresentation.checksumValid("a".repeat(63)))
        assertFalse(NetworkPresentation.checksumValid("z".repeat(64)))
        assertFalse(NetworkPresentation.checksumValid(""))
    }

    @Test
    fun inviteRequiresRemoteAccessAndEmail() {
        assertTrue(NetworkPresentation.inviteEnabled(true, "friend@example.com"))
        assertFalse(NetworkPresentation.inviteEnabled(false, "friend@example.com"))
        assertFalse(NetworkPresentation.inviteEnabled(true, "  ".trim()))
    }

    @Test
    fun roleAndMemberLabelsAreHumanReadable() {
        assertEquals("Owner", NetworkPresentation.roleLabel(ServerRole.OWNER))
        assertEquals("Admin", NetworkPresentation.roleLabel(ServerRole.ADMIN))
        assertEquals("Operator", NetworkPresentation.roleLabel(ServerRole.OPERATOR))
        assertEquals("Viewer", NetworkPresentation.roleLabel(ServerRole.VIEWER))
        assertEquals("12345678 • Admin", NetworkPresentation.memberLabel("12345678-abcd", ServerRole.ADMIN))
        assertEquals("friend@example.com • Viewer • pending", NetworkPresentation.invitationLabel("friend@example.com", ServerRole.VIEWER, "pending"))
        assertEquals(listOf(ServerRole.ADMIN, ServerRole.OPERATOR, ServerRole.VIEWER), NetworkPresentation.INVITABLE_ROLES)
    }

    @Test
    fun publicAddressAndLatencyAreHonestWhenMissing() {
        assertEquals("play.example.test", NetworkPresentation.publicAddressLabel("play.example.test"))
        assertEquals("No public address reported", NetworkPresentation.publicAddressLabel("   "))
        assertEquals("No public address reported", NetworkPresentation.publicAddressLabel(null))
        assertEquals("Relay latency: 42 ms", NetworkPresentation.latencyLabel(42L))
        assertNull(NetworkPresentation.latencyLabel(null))
    }
}
