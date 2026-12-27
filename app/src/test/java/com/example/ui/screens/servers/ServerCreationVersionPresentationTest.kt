package com.example.ui.screens.servers

import com.example.server.version.CompatibilityMode
import com.example.server.version.EngineVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerCreationVersionPresentationTest {
    private fun version(
        id: String,
        engineId: String,
        versionName: String = id,
        compatibilityMode: CompatibilityMode = CompatibilityMode.SINGLE_VERSION,
        recommendedBedrockVersion: String? = null,
        supportedBedrockVersions: List<String> = emptyList(),
        minimumSupportedBedrockVersion: String? = null,
        maximumSupportedBedrockVersion: String? = null,
        compatibilityLabel: String = "Minecraft Java Edition",
        displayName: String = versionName,
        available: Boolean = true,
    ) = EngineVersion(
        id = id,
        engineId = engineId,
        versionName = versionName,
        displayName = displayName,
        channel = com.example.server.version.ReleaseChannel.STABLE,
        downloadUrl = "https://example.invalid/$id.jar",
        jarFileName = "server.jar",
        requiredJavaVersion = 17,
        compatibilityLabel = compatibilityLabel,
        recommended = false,
        supportedBedrockVersions = supportedBedrockVersions,
        recommendedBedrockVersion = recommendedBedrockVersion,
        compatibilityMode = compatibilityMode,
        minimumSupportedBedrockVersion = minimumSupportedBedrockVersion,
        maximumSupportedBedrockVersion = maximumSupportedBedrockVersion,
        available = available,
    )

    @Test
    fun recoveredPickerCopyMatchesStringsResources() {
        assertEquals("Select Minecraft version", ServerCreationVersionPresentation.PICKER_TITLE)
        assertEquals(
            "Select a version. The server will be set up automatically on first start.",
            ServerCreationVersionPresentation.PICKER_SUBTITLE,
        )
        assertEquals("Minecraft version", ServerCreationVersionPresentation.FIELD_LABEL)
        assertEquals("Pick the version you want to play", ServerCreationVersionPresentation.FIELD_HINT)
        assertEquals("Choose", ServerCreationVersionPresentation.CHOOSE_LABEL)
    }

    @Test
    fun paperIsExcludedFromStaticFullSetupPicker() {
        assertFalse(ServerCreationVersionPresentation.supportsPicker("java_paper"))
        assertTrue(ServerCreationVersionPresentation.supportsPicker("java_vanilla"))
        val paper = version(
            id = "java_paper:api",
            engineId = "java_paper",
            versionName = "PaperMC API",
            displayName = "PaperMC",
            compatibilityMode = CompatibilityMode.MULTI_VERSION,
            recommendedBedrockVersion = "AUTO",
        )
        assertTrue(
            ServerCreationVersionPresentation.selectableVersions(listOf(paper), "java_paper").isEmpty(),
        )
    }

    @Test
    fun selectableVersionsFiltersEngineAndUnavailableBuildsInCatalogOrder() {
        val list = listOf(
            version(
                id = "java_vanilla:26.2",
                engineId = "java_vanilla",
                versionName = "Vanilla 26.2",
                recommendedBedrockVersion = "26.2",
                supportedBedrockVersions = listOf("26.2"),
            ),
            version(
                id = "java_vanilla:26.1",
                engineId = "java_vanilla",
                versionName = "Vanilla 26.1",
                recommendedBedrockVersion = "26.1",
                available = false,
            ),
            version(
                id = "java_fabric:26.2",
                engineId = "java_fabric",
                versionName = "Fabric 26.2",
                recommendedBedrockVersion = "26.2",
                supportedBedrockVersions = listOf("26.2"),
            ),
        )
        val options = ServerCreationVersionPresentation.selectableVersions(list, "java_vanilla")
        assertEquals(listOf("java_vanilla:26.2"), options.map { it.version.id })
        assertEquals("26.2", options.single().label)
    }

    @Test
    fun versionLabelsUseMinecraftVersionOrMultiVersionRange() {
        val single = version(
            id = "bedrock_power_nukkit_x:2.0.0",
            engineId = "bedrock_power_nukkit_x",
            versionName = "2.0.0",
            recommendedBedrockVersion = "1.26.30",
            supportedBedrockVersions = listOf("1.26.30"),
        )
        assertEquals("1.26.30", ServerCreationVersionPresentation.versionLabel(single))

        val range = version(
            id = "cloudburst:1241",
            engineId = "bedrock_cloudburst_nukkit",
            versionName = "1241",
            compatibilityMode = CompatibilityMode.MULTI_VERSION,
            recommendedBedrockVersion = "AUTO",
            minimumSupportedBedrockVersion = "1.20.70",
            maximumSupportedBedrockVersion = "1.26.30",
            compatibilityLabel = "Bedrock 1.20.70",
            displayName = "Cloudburst Nukkit Build 1241",
        )
        assertEquals("1.20.70 - 1.26.30", ServerCreationVersionPresentation.versionLabel(range))

        val supportedList = version(
            id = "bedrock_nukkit:4508",
            engineId = "bedrock_nukkit",
            recommendedBedrockVersion = "1.26.30",
            supportedBedrockVersions = listOf("1.26.30", "1.26.50"),
        )
        assertEquals("1.26.30", ServerCreationVersionPresentation.versionLabel(supportedList))

        val fallback = version(
            id = "nukkit-mot:1361",
            engineId = "nukkit-mot",
            versionName = "Master Build 1361",
            compatibilityMode = CompatibilityMode.MULTI_VERSION,
            recommendedBedrockVersion = "AUTO",
            compatibilityLabel = "",
            displayName = "Nukkit-MOT Master Build 1361",
        )
        assertEquals("Nukkit-MOT Master Build 1361", ServerCreationVersionPresentation.versionLabel(fallback))
    }

    @Test
    fun selectionMapsEngineVersionAndBedrockVersion() {
        val single = version(
            id = "java_fabric:26.2",
            engineId = "java_fabric",
            recommendedBedrockVersion = "26.2",
        )
        assertEquals(
            ServerCreationVersionSelection("java_fabric:26.2", "26.2"),
            ServerCreationVersionPresentation.selectionFor(single),
        )

        val multi = version(
            id = "cloudburst:1241",
            engineId = "bedrock_cloudburst_nukkit",
            compatibilityMode = CompatibilityMode.MULTI_VERSION,
            recommendedBedrockVersion = "AUTO",
        )
        assertEquals(
            ServerCreationVersionSelection("cloudburst:1241", "AUTO"),
            ServerCreationVersionPresentation.selectionFor(multi),
        )

        val noRecommended = version(
            id = "bedrock_nukkit:4508",
            engineId = "bedrock_nukkit",
            supportedBedrockVersions = listOf("1.26.30", "1.26.50"),
        )
        assertEquals(
            ServerCreationVersionSelection("bedrock_nukkit:4508", "1.26.30"),
            ServerCreationVersionPresentation.selectionFor(noRecommended),
        )
    }

    @Test
    fun selectedLabelPrefersMatchingOptionAndSkipsAutoPlaceholder() {
        val single = version(
            id = "java_vanilla:26.2",
            engineId = "java_vanilla",
            recommendedBedrockVersion = "26.2",
        )
        val option = ServerCreationVersionOption(single, "26.2")
        assertEquals(
            "26.2",
            ServerCreationVersionPresentation.selectedLabel(listOf(option), single.id, "26.2"),
        )
        assertEquals(
            "1.26.30",
            ServerCreationVersionPresentation.selectedLabel(emptyList(), "missing", "1.26.30"),
        )
        assertNull(
            ServerCreationVersionPresentation.selectedLabel(emptyList(), "missing", "AUTO"),
        )
    }
}
