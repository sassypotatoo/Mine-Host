package com.example.ui.screens.servers

import com.example.server.version.CompatibilityMode
import com.example.server.version.EngineVersion

/**
 * Recovered version picker copy and MineHost catalog mapping.
 *
 * Evidence: anvil-decode/res/layout/sheet_version_picker.xml,
 * anvil-decode/smali/T1/b.smali (g), values/strings.xml,
 * fragment_create_server.xml and fragment_quick_setup.xml.
 *
 * The recovered sheet title is always "Select Minecraft version". MineHost's
 * full-setup catalog lists engine builds rather than only client versions, so
 * single-version builds show their Minecraft version and multi-version builds
 * show the supported Minecraft version range.
 */
data class ServerCreationVersionOption(
    val version: EngineVersion,
    val label: String,
)

data class ServerCreationVersionSelection(
    val engineVersionId: String,
    val bedrockVersion: String,
)

object ServerCreationVersionPresentation {
    const val PICKER_TITLE = "Select Minecraft version"
    const val PICKER_SUBTITLE = "Select a version. The server will be set up automatically on first start."
    const val FIELD_LABEL = "Minecraft version"
    const val FIELD_HINT = "Pick the version you want to play"
    const val CHOOSE_LABEL = "Choose"

    private const val PAPER_ENGINE_ID = "java_paper"

    /**
     * Paper's full-setup versions come from the live PaperMC API in the guided
     * flow. The static full-setup catalog only carries the "PaperMC API"
     * resolver placeholder, which must not be shown as a Minecraft version.
     */
    fun supportsPicker(engineId: String): Boolean = engineId != PAPER_ENGINE_ID

    fun selectableVersions(
        versions: List<EngineVersion>,
        engineId: String,
    ): List<ServerCreationVersionOption> {
        if (!supportsPicker(engineId)) return emptyList()
        return versions
            .filter { it.engineId == engineId && it.available }
            .map { ServerCreationVersionOption(version = it, label = versionLabel(it)) }
    }

    fun versionLabel(version: EngineVersion): String {
        val recommended = version.recommendedBedrockVersion
            ?.takeIf { it.isNotBlank() && !it.equals("AUTO", ignoreCase = true) }
        return when (version.compatibilityMode) {
            CompatibilityMode.SINGLE_VERSION -> recommended
                ?: version.supportedBedrockVersions.firstOrNull { it.isNotBlank() }
                ?: version.versionName
            CompatibilityMode.MULTI_VERSION -> {
                val min = version.minimumSupportedBedrockVersion?.takeIf { it.isNotBlank() }
                val max = version.maximumSupportedBedrockVersion?.takeIf { it.isNotBlank() }
                when {
                    min != null && max != null && min != max -> "$min - $max"
                    version.supportedBedrockVersions.isNotEmpty() ->
                        version.supportedBedrockVersions
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString(" / ")
                    max != null -> max
                    min != null -> min
                    else -> recommended
                        ?: version.compatibilityLabel.takeIf { it.isNotBlank() }
                        ?: version.displayName
                }
            }
            CompatibilityMode.UNKNOWN -> recommended ?: version.versionName
        }
    }

    fun selectionFor(version: EngineVersion): ServerCreationVersionSelection {
        val bedrock = version.recommendedBedrockVersion?.takeIf { it.isNotBlank() }
            ?: version.supportedBedrockVersions.firstOrNull { it.isNotBlank() }
            ?: ""
        return ServerCreationVersionSelection(
            engineVersionId = version.id,
            bedrockVersion = bedrock,
        )
    }

    fun selectedLabel(
        options: List<ServerCreationVersionOption>,
        selectedEngineVersionId: String?,
        bedrockVersion: String?,
    ): String? {
        options.firstOrNull { it.version.id == selectedEngineVersionId }
            ?.let { return it.label }
        return bedrockVersion
            ?.takeIf { it.isNotBlank() && !it.equals("AUTO", ignoreCase = true) }
    }
}
