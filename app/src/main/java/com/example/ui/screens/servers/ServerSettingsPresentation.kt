package com.example.ui.screens.servers

data class OfflineRiskCalloutState(
    val warning: Boolean,
    val showWhitelistAction: Boolean,
)

/**
 * Pure presentation rules for the recovered Anvil server settings layout.
 * Kept free of Android resources so they are covered by JVM unit tests.
 */
object ServerSettingsPresentation {
    /**
     * Recovered view_offline_risk_callout has three states: hidden while online mode
     * verifies identities, warning plus "Turn on whitelist" while offline mode is open
     * to everyone, and the whitelist-protects info state while offline with whitelist on.
     */
    fun offlineRiskCallout(onlineMode: Boolean, whitelistEnabled: Boolean): OfflineRiskCalloutState? = when {
        onlineMode -> null
        whitelistEnabled -> OfflineRiskCalloutState(warning = false, showWhitelistAction = false)
        else -> OfflineRiskCalloutState(warning = true, showWhitelistAction = true)
    }

    fun gameModeChoices(): List<String> = listOf("survival", "creative", "adventure")

    fun difficultyChoices(): List<String> = listOf("peaceful", "easy", "normal", "hard")

    fun capitalize(value: String): String = value.replaceFirstChar { it.uppercase() }

    fun snapMemoryMb(value: Float): Int {
        val snapped = (value.toInt() / 64) * 64
        return snapped.coerceIn(384, 4096)
    }

    fun snapPregenRadius(value: Float): Int {
        val snapped = (value.toInt() / 100) * 100
        return snapped.coerceIn(100, 5000)
    }

    fun autoBackupKeep(value: Float): Int = value.toInt().coerceIn(1, 20)

    fun idleTimeoutEnabled(minutes: Int): Boolean = minutes > 0

    fun idleTimeoutAfterToggle(enabled: Boolean, currentMinutes: Int): Int = when {
        enabled && currentMinutes > 0 -> currentMinutes
        enabled -> 30
        else -> 0
    }

    fun canSave(
        canEdit: Boolean,
        operationInProgress: Boolean,
        serverName: String,
    ): Boolean = canEdit && !operationInProgress && serverName.isNotBlank()

    fun memoryLabel(memoryMb: Int): String = "$memoryMb MB"
}
