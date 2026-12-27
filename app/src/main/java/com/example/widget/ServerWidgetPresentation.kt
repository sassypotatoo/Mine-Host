package com.example.widget

import com.example.server.ServerStatus
import com.example.server.canStart
import com.example.server.isTransitioning

/** What the widget's circular action button should do for the current runtime state. */
internal enum class WidgetActionKind {
    START,
    STOP,
    STOP_CONFIRM,
    OPEN_APP,
}

/**
 * Resolves which server a widget should show.
 *
 * An explicit per-widget selection wins while that profile still exists. Otherwise the widget
 * behaves like Anvil's "Automatic" option: the running server, then the currently selected
 * server, then the most recently started profile, then the first profile. Pure so the fallback
 * order is unit-tested without Android widget infrastructure.
 */
internal fun chooseWidgetServerId(
    configuredServerId: String?,
    profileIds: List<String>,
    runningServerId: String?,
    selectedServerId: String?,
    recentlyStartedServerId: String?,
): String? {
    if (profileIds.isEmpty()) return null
    if (!configuredServerId.isNullOrBlank() && configuredServerId in profileIds) return configuredServerId
    if (!runningServerId.isNullOrBlank() && runningServerId in profileIds) return runningServerId
    if (!selectedServerId.isNullOrBlank() && selectedServerId in profileIds) return selectedServerId
    if (!recentlyStartedServerId.isNullOrBlank() && recentlyStartedServerId in profileIds) {
        return recentlyStartedServerId
    }
    return profileIds.first()
}

/** Action state for the widget given the live runtime status and current player count. */
internal fun ServerStatus.widgetActionKind(playerCount: Int): WidgetActionKind = when {
    this == ServerStatus.ONLINE && playerCount > 0 -> WidgetActionKind.STOP_CONFIRM
    this == ServerStatus.ONLINE -> WidgetActionKind.STOP
    canStart() -> WidgetActionKind.START
    else -> WidgetActionKind.OPEN_APP
}
