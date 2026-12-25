package com.example.tunnel

import org.junit.Assert.assertEquals
import org.junit.Test

class TunnelUiStatusTest {
    @Test
    fun mapsEveryMineHostTunnelStatusToAnvilUiStatus() {
        assertEquals(TunnelUiStatus.DISCONNECTED, TunnelStatus.STOPPED.toUiStatus())
        assertEquals(TunnelUiStatus.DISCONNECTED, TunnelStatus.STOPPING.toUiStatus())
        assertEquals(TunnelUiStatus.WAITING_FOR_STARTUP, TunnelStatus.STARTING.toUiStatus())
        assertEquals(TunnelUiStatus.CONNECTING, TunnelStatus.CONNECTING.toUiStatus())
        assertEquals(TunnelUiStatus.CONNECTED, TunnelStatus.RUNNING.toUiStatus())
        assertEquals(TunnelUiStatus.RECONNECTING, TunnelStatus.RECONNECTING.toUiStatus())
        assertEquals(TunnelUiStatus.FAILED, TunnelStatus.ERROR.toUiStatus())
    }
}
