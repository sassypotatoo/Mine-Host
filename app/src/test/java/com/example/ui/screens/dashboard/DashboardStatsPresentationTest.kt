package com.example.ui.screens.dashboard

import com.example.server.ServerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun stoppedWithoutHistoryHidesStatsPanel() {
        assertEquals(
            DashboardStatsCard.NONE,
            DashboardStatsPresentation.cardFor(ServerStatus.STOPPED, isSleeping = false),
        )
    }

    @Test
    fun stoppedWithHistoryShowsOfflineCard() {
        assertEquals(
            DashboardStatsCard.OFFLINE,
            DashboardStatsPresentation.cardFor(
                ServerStatus.STOPPED,
                isSleeping = false,
                lastOnlineAtMillis = 1_700_000_000_000L,
            ),
        )
    }

    @Test
    fun sleepingHidesStatsPanelEvenWithHistory() {
        assertEquals(
            DashboardStatsCard.NONE,
            DashboardStatsPresentation.cardFor(
                ServerStatus.SLEEPING,
                isSleeping = true,
                lastOnlineAtMillis = 1_700_000_000_000L,
            ),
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
        assertEquals("Last online", DashboardStatsPresentation.LAST_ONLINE_LABEL)
        assertEquals("Peak", DashboardStatsPresentation.PEAK_LABEL)
        assertEquals("World", DashboardStatsPresentation.WORLD_LABEL)
        assertEquals("Just now", DashboardStatsPresentation.JUST_NOW)
        assertEquals("-", DashboardStatsPresentation.UNAVAILABLE)
        assertEquals(60_000L, DashboardStatsPresentation.JUST_NOW_THRESHOLD_MS)
    }

    @Test
    fun justNowThresholdMatchesRecoveredSixtySeconds() {
        val lastOnline = 1_000_000L
        assertTrue(DashboardStatsPresentation.isJustNow(lastOnline + 59_999L, lastOnline))
        assertFalse(DashboardStatsPresentation.isJustNow(lastOnline + 60_000L, lastOnline))
        assertFalse(DashboardStatsPresentation.isJustNow(lastOnline + 1_000L, 0L))
    }

    @Test
    fun offlineCardValuesAndAccessibilityDescription() {
        assertEquals("0", DashboardStatsPresentation.formatPeakPlayers(0))
        assertEquals("12", DashboardStatsPresentation.formatPeakPlayers(12))
        assertEquals("-1", DashboardStatsPresentation.formatPeakPlayers(-1))
        assertEquals(
            "Last online 2m ago, Peak 4",
            DashboardStatsPresentation.contentDescription("2m ago", "4"),
        )
    }
}
