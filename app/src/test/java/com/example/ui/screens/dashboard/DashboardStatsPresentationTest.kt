package com.example.ui.screens.dashboard

import com.example.server.ServerStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardStatsPresentationTest {

    @Test
    fun stoppingShowsSavingCard() {
        assertEquals(
            DashboardStatsCard.SAVING,
            DashboardStatsPresentation.cardFor(ServerStatus.STOPPING, isSleeping = false),
        )
    }

    @Test
    fun stoppedAndSleepingHideStatsPanel() {
        assertEquals(
            DashboardStatsCard.NONE,
            DashboardStatsPresentation.cardFor(ServerStatus.STOPPED, isSleeping = false),
        )
        assertEquals(
            DashboardStatsCard.NONE,
            DashboardStatsPresentation.cardFor(ServerStatus.SLEEPING, isSleeping = true),
        )
    }

    @Test
    fun activeStatesKeepLiveStatsCard() {
        listOf(
            ServerStatus.PREPARING,
            ServerStatus.DOWNLOADING,
            ServerStatus.STARTING,
            ServerStatus.PROCESS_STARTED,
            ServerStatus.NETWORK_READY,
            ServerStatus.ENGINE_READY,
            ServerStatus.WORLD_PROVISIONALLY_LOADED,
            ServerStatus.WORLD_VERIFIED,
            ServerStatus.ONLINE,
            ServerStatus.CRASHED,
            ServerStatus.FAILED,
            ServerStatus.WORLD_LOAD_FAILED,
            ServerStatus.PORT_MISMATCH,
            ServerStatus.PROTOCOL_MISMATCH,
        ).forEach { status ->
            assertEquals(
                "Expected live stats for $status",
                DashboardStatsCard.LIVE,
                DashboardStatsPresentation.cardFor(status, isSleeping = false),
            )
        }
    }

    @Test
    fun recoveredCopyAndFadeTimings() {
        assertEquals("Saving your world…", DashboardStatsPresentation.SAVING_TITLE)
        assertEquals(260, DashboardStatsPresentation.FADE_IN_MS)
        assertEquals(180, DashboardStatsPresentation.FADE_OUT_MS)
    }
}
