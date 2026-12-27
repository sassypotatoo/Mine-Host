package com.example.ui.screens.versions

import com.example.server.ServerStatus
import com.example.server.updates.DetectedEngineRelease
import com.example.server.updates.ReleaseVerificationStatus
import com.example.server.version.CompatibilityMode
import com.example.server.version.EngineVersion
import com.example.server.version.VersionSourceType
import java.time.Instant
import java.time.ZoneId

/** Pure presentation helpers for the recovered Anvil version selector/dialog styling. */
object VersionPresentation {
    const val TITLE = "Version Manager"
    const val AVAILABLE_BUILDS_LABEL = "AVAILABLE BUILDS"
    const val DISCOVERY_LABEL = "ENGINE BUILD DISCOVERY"
    const val DOWNGRADE_TITLE = "Confirm Downgrade"
    const val DOWNGRADE_MESSAGE = "You are switching to an older engine build. This can cause world corruption or loss of plugin data. It is strongly recommended to create a backup first.\n\nContinue anyway?"
    const val DOWNGRADE_CONFIRM = "Downgrade"
    const val MANUAL_TITLE = "Manual engine verification"
    const val MANUAL_CONFIRM = "Choose exact JAR"
    const val STOPPED_REQUIRED = "Stop the server before changing its version"

    private val sha256Pattern = Regex("^[A-Fa-f0-9]{64}$")

    fun requiresManualSha(sha256: String?): Boolean =
        sha256?.trim()?.matches(sha256Pattern) != true

    fun bedrockSupportLabel(version: EngineVersion): String =
        if (version.compatibilityMode == CompatibilityMode.MULTI_VERSION) {
            "Automatic version support"
        } else {
            version.supportedBedrockVersions.takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
                ?.let { "Supports: $it" }
                ?: "Supports: Unknown"
        }

    fun sourceLabel(sourceType: VersionSourceType): String = when (sourceType) {
        VersionSourceType.GITHUB_RELEASE -> "GitHub release"
        VersionSourceType.JENKINS_BUILD -> "Jenkins build"
        VersionSourceType.MAVEN_ARTIFACT -> "Maven artifact"
        VersionSourceType.ROLLING_PROVIDER -> "Rolling provider"
        VersionSourceType.USER_IMPORTED -> "User imported"
        VersionSourceType.MINEHOST_DERIVED -> "MineHost derived"
        VersionSourceType.PAPER_API -> "Paper API"
    }

    fun badges(version: EngineVersion): List<String> = buildList {
        if (version.historical) add("Historical")
        if (version.recommended) add("Recommended")
        if (version.deprecated) add("Deprecated")
        if (requiresManualSha(version.sha256)) add("Manual SHA required")
        add(sourceLabel(version.sourceType))
    }

    fun cellMeta(version: EngineVersion): String = buildList {
        when {
            version.recommended -> add("Recommended")
            version.historical -> add("Historical")
            version.deprecated -> add("Deprecated")
        }
        if (requiresManualSha(version.sha256)) add("Manual SHA")
    }.joinToString(" • ").ifEmpty { sourceLabel(version.sourceType) }

    fun isDowngrade(current: EngineVersion?, candidate: EngineVersion): Boolean =
        candidate.historical && current?.historical == false

    fun canSwitch(status: ServerStatus?): Boolean =
        status == null ||
            status == ServerStatus.STOPPED ||
            status == ServerStatus.FAILED ||
            status == ServerStatus.CRASHED

    fun releaseStatusText(status: ReleaseVerificationStatus): String = when (status) {
        ReleaseVerificationStatus.DETECTED -> "New build detected. Minecraft compatibility has not yet been verified."
        ReleaseVerificationStatus.VERIFYING -> "Compatibility verification in progress..."
        ReleaseVerificationStatus.VERIFIED -> "Verified for supported MineHost use."
        ReleaseVerificationStatus.UNSUPPORTED -> "This build cannot currently run in MineHost."
        ReleaseVerificationStatus.FAILED -> "Release verification failed."
    }

    fun releaseDateLabel(release: DetectedEngineRelease): String {
        val millis = release.publishedAt ?: release.firstDetectedAt
        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        return "Discovered: $date"
    }

    fun releaseArtifactLabel(release: DetectedEngineRelease): String =
        "${release.engineId} • ${release.artifactName ?: "Unknown artifact"}"

    fun manualDescription(version: EngineVersion): String =
        "Automatic download is blocked because ${version.displayName} has no trusted publisher SHA-256 in the catalogue. Select the exact publisher JAR and enter a SHA-256 obtained independently from the publisher. MineHost will verify the file byte-for-byte and will not silently trust it."
}
