package com.example.ui.screens.versions

/**
 * Copy/styling content recovered from:
 * - dialog_custom_jar_info.xml + strings custom_jar_info_*
 * - dialog_change_jar_warning.xml + strings change_jar_*
 * - dialog_server_jar_update.xml + strings server_update_*
 *
 * Kept pure so JVM tests can check the recovered copy and the engine-family risk
 * mapping without an Android runtime.
 */
object JarDialogPresentation {
    data class Notice(
        val title: String,
        val body: String,
        val warning: Boolean,
    )

    const val CUSTOM_JAR_TITLE = "Custom server JAR"
    const val CUSTOM_JAR_SUBTITLE =
        "Custom JAR lets you run your own server build instead of an automatically verified MineHost engine. Here's what to know before you continue."
    const val CUSTOM_JAR_CONFIRM = "Got it"

    // The recovered copy references Pumpkin and claims Spigot/Fabric testing; those product
    // claims are adapted to MineHost's real manual SHA-256 verification flow instead.
    val customJarNotices: List<Notice> = listOf(
        Notice(
            title = "HIGHER RAM USAGE",
            body = "Manually verified server builds can use significantly more RAM than MineHost's automatically verified engines. Make sure your device has enough memory.",
            warning = true,
        ),
        Notice(
            title = "MANUAL VERIFICATION",
            body = "MineHost imports the exact JAR only after you enter an independently obtained publisher SHA-256 and confirm it matches. Other server software may not work correctly.",
            warning = false,
        ),
        Notice(
            title = "PLUGINS & MODS",
            body = "Install plugins and mods by uploading files through the built-in file manager after creating your server.",
            warning = false,
        ),
    )

    const val CHANGE_JAR_TITLE = "Change server JAR?"
    const val CHANGE_JAR_SUBTITLE =
        "You can replace the JAR file for this server. Read the notes below before continuing."
    const val CHANGE_JAR_CONFIRM = "Select new JAR"
    const val CHANGE_JAR_CANCEL = "Cancel"

    val changeJarNotices: List<Notice> = listOf(
        Notice(
            title = "RECOMMENDED USE",
            body = "Only use this to update to a newer version of the same server software, for example upgrading Paper 1.21.1 to Paper 1.21.4. This is the safest way to use this feature.",
            warning = false,
        ),
        Notice(
            title = "RISK OF INCOMPATIBILITY",
            body = "Switching to a different type of server software (e.g. from Paper to a modded Fabric server) may cause your server to break. Existing world data, plugins, and config files may not be compatible with the new software.",
            warning = true,
        ),
    )

    const val UPDATE_TITLE_SUFFIX = "?"
    const val UPDATE_SUBTITLE =
        "The new engine build will be installed now while the server is stopped."
    const val UPDATE_RISK_LABEL = "BEFORE YOU UPDATE"
    const val UPDATE_BACKUP_LABEL = "MAKE A BACKUP FIRST"
    const val UPDATE_BACKUP_ADVICE =
        "Back up your world before updating so you can restore it if something goes wrong."
    const val UPDATE_CONFIRM = "Update server"
    const val UPDATE_CANCEL = "Cancel"
    const val UPDATE_ADDONS_LABEL = "Installed add-ons"

    const val UPDATE_RISK_VANILLA =
        "Updating to a new version can corrupt your world. Most worlds convert fine, but there is always a risk."
    const val UPDATE_RISK_PAPER =
        "Your plugins were built for your current version. They will likely break and need to be updated manually."
    const val UPDATE_RISK_MODS =
        "Your mods were built for your current version. They will very likely break and need to be updated manually."

    private val moddedEngines = setOf("java_fabric", "java_forge", "java_neoforge")

    fun updateTitle(versionName: String): String = "Update to $versionName$UPDATE_TITLE_SUFFIX"

    /**
     * Recovered dialog branches on the current server software: Paper uses the plugin risk,
     * modded engines use the mod risk, and everything else uses the vanilla/world risk.
     */
    fun updateRiskBody(engineId: String?): String = when {
        engineId == "java_paper" -> UPDATE_RISK_PAPER
        engineId in moddedEngines -> UPDATE_RISK_MODS
        else -> UPDATE_RISK_VANILLA
    }
}
