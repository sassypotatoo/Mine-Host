package com.example.updates

/**
 * Client-side contract for app update checks and in-app update distribution.
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC checks a remote version endpoint and shows required/optional update screens
 * with an in-app APK download. MineHost has no update distribution backend or hosting
 * yet (the app is built through CI). The recovered update layouts are ported ahead of
 * that backend and call this contract; while [UnavailableAppUpdateProvider] is bound no
 * update is reported and no download is started.
 */
data class AppUpdateInfo(
    val required: Boolean,
    val latestVersionName: String?,
    val downloadUrl: String?,
    val notes: String?,
)

interface AppUpdateProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /** Checks whether a newer version is available. */
    suspend fun checkForUpdate(): Result<AppUpdateInfo>

    /** Downloads and installs [update] using the platform package installer. */
    suspend fun downloadAndInstall(
        update: AppUpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): Result<Unit>
}

/**
 * Default implementation that is intentionally unavailable.
 *
 * Update checks fail honestly instead of fabricating a required update or a version.
 */
object UnavailableAppUpdateProvider : AppUpdateProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "In-app updates are not connected in this build yet. " +
            "They will be connected for production launch."

    private fun unavailable(): com.example.auth.BackendFeatureUnavailableException =
        com.example.auth.BackendFeatureUnavailableException(unavailableReason)

    override suspend fun checkForUpdate(): Result<AppUpdateInfo> = Result.failure(unavailable())

    override suspend fun downloadAndInstall(
        update: AppUpdateInfo,
        onProgress: (Int) -> Unit,
    ): Result<Unit> = Result.failure(unavailable())
}
