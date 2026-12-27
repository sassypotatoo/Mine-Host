package com.example.ui.screens.servers

import com.example.server.addons.MapViewerAddress

/**
 * Pure presentation and URL resolution for Anvil's map viewer (fragment_map_viewer.xml /
 * MapViewerFragment) and pre-generation map sheet (view_pregen_map.xml / Y1/t4).
 */
object MapViewerPresentation {
    const val TITLE = "Live world map"
    const val LOAD_ERROR = "Couldn't load the map. Make sure the server is running."
    const val NO_NETWORK = "No Wi-Fi connection found."
    const val RETRY = "Retry"
    const val RELOAD = "Reload"

    private val unusableHosts = setOf("0.0.0.0", "unknown", "not connected")

    /** Recovered title: bundle serverName when present, otherwise map_viewer_title. */
    fun title(serverName: String?): String =
        if (serverName.isNullOrBlank()) TITLE else serverName

    /** NetworkUtils uses sentinel strings when no usable Wi-Fi address is available. */
    fun sanitizeHost(localIpv4: String?): String? {
        val host = localIpv4?.trim().orEmpty()
        if (host.isEmpty()) return null
        if (host.lowercase() in unusableHosts) return null
        return host
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    /**
     * Maps to the squaremap URL. An existing per-server address override (saved by the older
     * MineHost map editor) still wins so previously configured servers keep working.
     */
    fun resolveUrl(
        localIpv4: String?,
        savedOverride: String?,
        hideCoordinates: Boolean,
    ): String? {
        val override = savedOverride?.trim().orEmpty()
        if (override.isNotEmpty()) return normalizeUrl(override)
        return MapViewerAddress.build(sanitizeHost(localIpv4), hideCoordinates)
    }

    /** The pre-generation sheet always hides coordinates (Y1/t4 passes true to J5.b). */
    fun pregenUrl(localIpv4: String?): String? =
        MapViewerAddress.build(sanitizeHost(localIpv4), hideCoordinates = true)
}
