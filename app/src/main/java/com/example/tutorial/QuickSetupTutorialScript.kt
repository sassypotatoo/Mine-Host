package com.example.tutorial

/**
 * Guided-tour script for MineHost's active Quick Setup wizard. Page ids match
 * [com.example.ui.servercreation.QuickSetupPage.name] in wizard order, and the copy describes
 * what each page actually does in this build (for example, Connect only offers local network
 * play because public tunnels are unavailable).
 */
object QuickSetupTutorialScript {

    val steps: List<TutorialStep> = listOf(
        TutorialStep(
            stepId = "NAME",
            title = "Name your server",
            message = "Give your server a name you will recognise, and add an optional description friends see in their server list.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "EDITION",
            title = "Pick who plays",
            message = "Choose Java, Bedrock, or both with cross-play. Cross-play needs Java software with Geyser support.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "SOFTWARE",
            title = "Choose server software",
            message = "Pick the engine that runs your world. Paper suits plugins, Fabric suits mods, and the recommended option is a good default.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "VERSION",
            title = "Choose a version",
            message = "Pick the Minecraft version for your server. Newer versions have the latest features; older ones may suit older devices or mods.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "RAM",
            title = "Set memory",
            message = "Choose how much of your phone's memory the server can use. Recommended fits most servers, and you can change this later.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "SETTINGS",
            title = "Tune your world",
            message = "Set gamemode, difficulty, world seed and server options such as online mode and the whitelist.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "ADDONS",
            title = "Add optional extras",
            message = "Enable extras such as Bedrock support, the live world map or world pre-generation. Add-ons install the first time the server starts.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "CONNECT",
            title = "Connect players",
            message = "Choose how players join. This build supports local network play; public internet tunnels are not available here.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
        TutorialStep(
            stepId = "SUMMARY",
            title = "Review and start",
            message = "Check the summary, agree to the Minecraft EULA if needed, then start your server. Everything can be changed later in settings.",
            anchorKey = TutorialAnchor.QUICK_SETUP_PAGE,
        ),
    )

    fun stepFor(stepId: String): TutorialStep? = steps.firstOrNull { it.stepId == stepId }
}
