package com.example.ui.screens.dashboard

import com.example.server.ServerStatus

/** Recovered stats-switcher cards from item_server_card.xml. */
enum class DashboardStatsCard {
    LIVE,
    SAVING,
    NONE,
}

/**
 * Pure state selection for the recovered dashboard server card stats switcher.
 *
 * W3.smali switches to savingStatsCard (state 3) while the server is STOPPING, shows the
 * liveStatsCard while active, and hides the stats panel for stopped/sleeping servers.
 */
object DashboardStatsPresentation {
    /** Recovered string jar_server_notification_stopping_text. */
    const val SAVING_TITLE = "Saving your world…"

    /** Recovered fade timings in W3.N: 0x104ms in, 0xb4ms out. */
    const val FADE_IN_MS = 260
    const val FADE_OUT_MS = 180

    fun cardFor(status: ServerStatus, isSleeping: Boolean): DashboardStatsCard = when {
        status == ServerStatus.STOPPING -> DashboardStatsCard.SAVING
        status == ServerStatus.STOPPED || isSleeping -> DashboardStatsCard.NONE
        else -> DashboardStatsCard.LIVE
    }
}
