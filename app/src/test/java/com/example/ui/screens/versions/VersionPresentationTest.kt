package com.example.ui.screens.versions

import com.example.server.ServerStatus
import com.example.server.updates.DetectedEngineRelease
import com.example.server.updates.ReleaseVerificationStatus
import com.example.server.version.CompatibilityMode
import com.example.server.version.EngineReleaseChannel
import com.example.server.version.EngineVersion
import com.example.server.version.ReleaseChannel
import com.example.server.version.VersionSourceType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionPresentationTest {
    private val validSha = "a".repeat(64)

    private fun version(
        id: String = "paper-1.21.4",
        displayName: String = "PaperMC 1.21.4 (Build 42)",
        sha256: String? = validSha,
        historical: Boolean = false,
        recommended: Boolean = true,
        deprecated: Boolean = false,
        compatibilityMode: CompatibilityMode = CompatibilityMode.SINGLE_VERSION,
        supportedBedrockVersions: List<String> = listOf("1.21.4"),
        sourceType: VersionSourceType = VersionSourceType.GITHUB_RELEASE,
    ) = EngineVersion(
        id = id,
        engineId = "java_paper",
        versionName = displayName,
        displayName = displayName,
        channel = ReleaseChannel.STABLE,
        releaseChannel = EngineReleaseChannel.STABLE,
        downloadUrl = "https://example.invalid/build.jar",
        jarFileName = "server.jar",
        requiredJavaVersion = 21,
        compatibilityLabel = "1.21.4",
        recommended = recommended,
        supportedBedrockVersions = supportedBedrockVersions,
        compatibilityMode = compatibilityMode,
        historical = historical,
        deprecated = deprecated,
        sourceType = sourceType,
        sha256 = sha256,
    )

    private fun release(
        verificationStatus: ReleaseVerificationStatus = ReleaseVerificationStatus.DETECTED,
        artifactName: String? = "paper.jar",
        publishedAt: Long? = Instant.parse("2026-12-27T12:00:00Z").toEpochMilli(),
        firstDetectedAt: Long = Instant.parse("2026-12-27T12:00:00Z").toEpochMilli(),
    ) = DetectedEngineRelease(
        sourceId = "paper",
        engineId = "java_paper",
        engineName = "Paper",
        releaseName = "Paper 1.21.4 Build 42",
        releaseTag = "42",
        buildNumber = 42,
        artifactName = artifactName,
        artifactUrl = "https://example.invalid/build.jar",
        publishedAt = publishedAt,
        prerelease = false,
        firstDetectedAt = firstDetectedAt,
        lastCheckedAt = firstDetectedAt,
        verificationStatus = verificationStatus,
        verificationMessage = null,
    )

    @Test
    fun requiresManualShaOnlyAcceptsSixtyFourHexChars() {
        assertFalse(VersionPresentation.requiresManualSha(validSha))
        assertFalse(VersionPresentation.requiresManualSha("ABCDEF".repeat(10) + "ABCD"))
        assertTrue(VersionPresentation.requiresManualSha(null))
        assertTrue(VersionPresentation.requiresManualSha(""))
        assertTrue(VersionPresentation.requiresManualSha("   "))
        assertTrue(VersionPresentation.requiresManualSha("abc123"))
        assertTrue(VersionPresentation.requiresManualSha("g".repeat(64)))
    }

    @Test
    fun bedrockSupportLabelHandlesAutomaticExplicitAndUnknown() {
        assertEquals("Supports: 1.21.4", VersionPresentation.bedrockSupportLabel(version()))
        assertEquals(
            "Supports: 1.21.3, 1.21.4",
            VersionPresentation.bedrockSupportLabel(version(supportedBedrockVersions = listOf("1.21.3", "1.21.4"))),
        )
        assertEquals(
            "Supports: Unknown",
            VersionPresentation.bedrockSupportLabel(version(supportedBedrockVersions = emptyList())),
        )
        assertEquals(
            "Automatic version support",
            VersionPresentation.bedrockSupportLabel(version(compatibilityMode = CompatibilityMode.MULTI_VERSION)),
        )
    }

    @Test
    fun sourceLabelsCoverEverySourceType() {
        assertEquals("GitHub release", VersionPresentation.sourceLabel(VersionSourceType.GITHUB_RELEASE))
        assertEquals("Jenkins build", VersionPresentation.sourceLabel(VersionSourceType.JENKINS_BUILD))
        assertEquals("Maven artifact", VersionPresentation.sourceLabel(VersionSourceType.MAVEN_ARTIFACT))
        assertEquals("Rolling provider", VersionPresentation.sourceLabel(VersionSourceType.ROLLING_PROVIDER))
        assertEquals("User imported", VersionPresentation.sourceLabel(VersionSourceType.USER_IMPORTED))
        assertEquals("MineHost derived", VersionPresentation.sourceLabel(VersionSourceType.MINEHOST_DERIVED))
        assertEquals("Paper API", VersionPresentation.sourceLabel(VersionSourceType.PAPER_API))
    }

    @Test
    fun badgesAndMetaReflectFlagsAndChecksumRequirement() {
        assertEquals(
            listOf("Recommended", "GitHub release"),
            VersionPresentation.badges(version()),
        )
        assertEquals(
            listOf("Historical", "Deprecated", "Manual SHA required", "Jenkins build"),
            VersionPresentation.badges(
                version(
                    historical = true,
                    recommended = false,
                    deprecated = true,
                    sha256 = null,
                    sourceType = VersionSourceType.JENKINS_BUILD,
                ),
            ),
        )
        assertEquals("Recommended", VersionPresentation.cellMeta(version()))
        assertEquals(
            "Historical • Manual SHA",
            VersionPresentation.cellMeta(version(historical = true, recommended = false, sha256 = "abc")),
        )
        assertEquals(
            "Jenkins build",
            VersionPresentation.cellMeta(
                version(recommended = false, historical = false, deprecated = false, sourceType = VersionSourceType.JENKINS_BUILD),
            ),
        )
    }

    @Test
    fun downgradeAndSwitchRulesMatchLifecycleGates() {
        assertTrue(
            VersionPresentation.isDowngrade(
                current = version(historical = false),
                candidate = version(historical = true, recommended = false),
            ),
        )
        assertFalse(
            VersionPresentation.isDowngrade(
                current = version(historical = true),
                candidate = version(historical = true),
            ),
        )
        assertFalse(
            VersionPresentation.isDowngrade(
                current = null,
                candidate = version(historical = true),
            ),
        )
        assertTrue(VersionPresentation.canSwitch(null))
        assertTrue(VersionPresentation.canSwitch(ServerStatus.STOPPED))
        assertTrue(VersionPresentation.canSwitch(ServerStatus.FAILED))
        assertTrue(VersionPresentation.canSwitch(ServerStatus.CRASHED))
        assertFalse(VersionPresentation.canSwitch(ServerStatus.ONLINE))
        assertFalse(VersionPresentation.canSwitch(ServerStatus.STARTING))
        assertFalse(VersionPresentation.canSwitch(ServerStatus.STOPPING))
        assertFalse(VersionPresentation.canSwitch(ServerStatus.PREPARING))
        assertFalse(VersionPresentation.canSwitch(ServerStatus.DOWNLOADING))
    }

    @Test
    fun releaseStatusCopyAndMetadataLabels() {
        assertEquals(
            "New build detected. Minecraft compatibility has not yet been verified.",
            VersionPresentation.releaseStatusText(ReleaseVerificationStatus.DETECTED),
        )
        assertEquals(
            "Compatibility verification in progress...",
            VersionPresentation.releaseStatusText(ReleaseVerificationStatus.VERIFYING),
        )
        assertEquals(
            "Verified for supported MineHost use.",
            VersionPresentation.releaseStatusText(ReleaseVerificationStatus.VERIFIED),
        )
        assertEquals(
            "This build cannot currently run in MineHost.",
            VersionPresentation.releaseStatusText(ReleaseVerificationStatus.UNSUPPORTED),
        )
        assertEquals(
            "Release verification failed.",
            VersionPresentation.releaseStatusText(ReleaseVerificationStatus.FAILED),
        )
        assertEquals("Discovered: 2026-12-27", VersionPresentation.releaseDateLabel(release()))
        assertEquals(
            "Discovered: 2026-12-27",
            VersionPresentation.releaseDateLabel(
                release(
                    publishedAt = null,
                    firstDetectedAt = Instant.parse("2026-12-27T12:00:00Z").toEpochMilli(),
                ),
            ),
        )
        assertEquals("java_paper • paper.jar", VersionPresentation.releaseArtifactLabel(release()))
        assertEquals(
            "java_paper • Unknown artifact",
            VersionPresentation.releaseArtifactLabel(release(artifactName = null)),
        )
        val description = VersionPresentation.manualDescription(version(sha256 = null))
        assertTrue(description.contains("PaperMC 1.21.4 (Build 42)"))
        assertTrue(description.contains("SHA-256"))
    }
}
