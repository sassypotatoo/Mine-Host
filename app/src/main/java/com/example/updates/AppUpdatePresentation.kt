package com.example.updates

/**
 * Pure presentation helpers recovered from Anvil's app update flow
 * (screen_app_update_required.xml, sheet_app_update.xml, view_app_update_progress.xml).
 */
object AppUpdatePresentation {

    enum class Mode { REQUIRED, OPTIONAL }

    fun mode(info: AppUpdateInfo): Mode =
        if (info.required) Mode.REQUIRED else Mode.OPTIONAL

    /** Recovered app_update_version_change: "v%s → v%s", or null when no version is known. */
    fun versionChange(currentVersionName: String, latestVersionName: String?): String? {
        val latest = latestVersionName?.trim().orEmpty()
        if (latest.isEmpty()) return null
        return "v$currentVersionName → v$latest"
    }

    /** Download progress clamped to 0..100. */
    fun clampProgress(percent: Int): Int = percent.coerceIn(0, 100)

    /** Progress fraction for the linear progress indicator. */
    fun progressFraction(percent: Int): Float = clampProgress(percent) / 100f

    /** Whether the download button should read "Try again" after a failure. */
    fun primaryButtonLabelRes(hasError: Boolean): Int =
        if (hasError) com.example.R.string.app_update_try_again
        else com.example.R.string.app_update_now
}
