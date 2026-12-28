package com.example.ui.screens.dashboard

import com.example.server.ServerStatus

/** Recovered stats-switcher cards from item_server_card.xml. */
enum class DashboardStatsCard {
    LIVE,
    OFFLINE,
    SAVING,
    NONE,
}

/**
 * Pure state selection for the recovered dashboard server card stats switcher.
 *
 * W3.N switches between liveStatsCard (1), offlineStatsCard (2) and savingStatsCard (3),
 * hides the stats panel for sleeping servers, and W3.e hides the offline card (W3.A) when
 * there is no stored last-online history.
 */
object DashboardStatsPresentation {
    /** Recovered string jar_server_notification_stopping_text. */
    const val SAVING_TITLE = "Saving your world…"

    /** Recovered fade timings in W3.N: 0x104ms in, 0xb4ms out. */
    const val FADE_IN_MS = 260
    const val FADE_OUT_MS = 180

    /** Recovered strings stat_label_last_online / stat_label_peak / stat_label_world. */
    const val LAST_ONLINE_LABEL = "Last online"
    const val PEAK_LABEL = "Peak"
    const val WORLD_LABEL = "World"

    /** Recovered strings stat_value_just_now / stat_value_unavailable and 0xea60 threshold. */
    const val JUST_NOW = "Just now"
    const val UNAVAILABLE = "-"
    const val JUST_NOW_THRESHOLD_MS = 60_000L

    fun cardFor(
        status: ServerStatus,
        isSleeping: Boolean,
        lastOnlineAtMillis: Long = 0L,
    ): DashboardStatsCard = when {
        status == ServerStatus.STOPPING -> DashboardStatsCard.SAVING
        isSleeping -> DashboardStatsCard.NONE
        status == ServerStatus.STOPPED ->
            if (lastOnlineAtMillis > 0L) DashboardStatsCard.OFFLINE else DashboardStatsCard.NONE
        else -> DashboardStatsCard.LIVE
    }

    /** Recovered W3.e: "Just now" when now - lastOnline < 60_000ms. */
    fun isJustNow(nowMillis: Long, lastOnlineAtMillis: Long): Boolean =
        lastOnlineAtMillis > 0L && nowMillis - lastOnlineAtMillis < JUST_NOW_THRESHOLD_MS

    fun formatPeakPlayers(peakPlayers: Int): String = peakPlayers.coerceAtLeast(0).toString()

    /** Recovered content description join over "Last online <value>" and "Peak <value>". */
    fun contentDescription(lastOnlineText: String, peakText: String): String =
        "$LAST_ONLINE_LABEL $lastOnlineText, $PEAK_LABEL $peakText"
}
