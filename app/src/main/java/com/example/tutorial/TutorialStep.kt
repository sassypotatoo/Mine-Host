package com.example.tutorial

/**
 * One step of the guided tour over the server-creation wizard.
 *
 * Ported from Anvil MC's spotlight tutorial (`TutorialController c2/e` + `SpotlightScrimView`
 * cutout + `TutorialOverlayView`, ~20 `tutorial_*` strings). Anvil walked the whole app's tab
 * bar; MineHost's gap matrix scopes this to the creation wizard, so [step] is the wizard step the
 * card describes and [anchorKey] names the layout node the spotlight draws its cutout around.
 *
 * Keeping the copy here — pure data, no UI imports — makes the whole script unit-testable without
 * Robolectric or a device.
 */
data class TutorialStep(
    /** Which wizard step this card belongs to. */
    val stepId: String,
    /** Short heading shown in the coachmark card. */
    val title: String,
    /** One or two sentences explaining the step and what to do. */
    val message: String,
    /** Key of the layout node to spotlight. See [TutorialAnchor]. */
    val anchorKey: String,
)

/** Stable keys for the layout nodes the spotlight can highlight. */
object TutorialAnchor {
    const val WIZARD_CARD = "wizard_card"
    const val PROGRESS = "wizard_progress"
    const val PRIMARY_ACTION = "wizard_primary_action"
    const val QUICK_SETUP_PAGE = "quick_setup_page"
}

/**
 * The tour script: one [TutorialStep] per [com.example.ui.servercreation.WizardStep], in wizard
 * order. [TutorialStep.stepId] values match `WizardStep.name`, which is how the overlay picks the
 * card for the step the user is currently on.
 */
object WizardTutorialScript {

    val steps: List<TutorialStep> = listOf(
        TutorialStep(
            stepId = "BASICS",
            title = "Name your server",
            message = "Give it a name you'll recognise in the list, and add an optional description for anyone you invite.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "MOTD",
            title = "Set your MOTD",
            message = "The message players see in the multiplayer server list — add a welcome line, an optional second line, and a color code.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "GAMEMODE",
            title = "Choose a gamemode",
            message = "Pick the world type for your server: OneBlock, SkyBlock, CaveBlock, or Acid Island.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "EDITION",
            title = "Pick an edition",
            message = "Bedrock works on phones, consoles and Windows. Java Edition is needed for most PC mods and plugins.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "VERSION",
            title = "Choose a version",
            message = "Newer versions get the latest features; older ones run on weaker devices and keep older mods working.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "ENGINE",
            title = "Select an engine",
            message = "This is the software that runs your world. The recommended option is a good default — you can change it later.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "WORLD",
            title = "Set up your world",
            message = "Start fresh or pick a world type, difficulty and seed. A seed means everyone you invite gets the same world.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "DATAPACKS",
            title = "Add a welcome pack",
            message = "The welcome datapack greets your players the first time they join. Leave it on for a friendly start, or turn it off to begin with a plain world.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "PERFORMANCE",
            title = "Tune performance",
            message = "More RAM allows more players, but too much can slow your device. The Balanced profile suits most phones.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "NETWORK",
            title = "Decide who can join",
            message = "Local Only keeps the server on your Wi-Fi. Check the network screen later for tunnels and the address to share.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
        TutorialStep(
            stepId = "REVIEW",
            title = "Review and create",
            message = "Check the summary, then create your server. It appears in your list and can be edited any time.",
            anchorKey = TutorialAnchor.WIZARD_CARD,
        ),
    )

    /**
     * The card for [stepId], or null when the step has no script entry (which would make the
     * overlay skip it rather than show an empty card).
     */
    fun stepFor(stepId: String): TutorialStep? = steps.firstOrNull { it.stepId == stepId }
}