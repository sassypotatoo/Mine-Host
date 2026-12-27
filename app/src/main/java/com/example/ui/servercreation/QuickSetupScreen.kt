package com.example.ui.servercreation

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.R
import com.example.data.ServerEdition
import com.example.server.addons.ServerAddonSupport
import com.example.server.engine.WorldSeedMode
import com.example.server.template.TemplateRegistry
import com.example.server.version.EngineInstallability
import com.example.ui.components.AnvilBackdrop
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilSwitch
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.tutorial.QuickSetupTutorialScript
import com.example.tutorial.SpotlightTarget
import com.example.tutorial.TutorialSpotlightOverlay
import com.example.tutorial.TutorialStore
import com.example.tutorial.nextTourStepId
import com.example.tutorial.previousTourStepId
import com.example.tutorial.resolveTourUiState
import com.example.tutorial.toSpotlightTarget
import com.example.ui.theme.AnvilThemeTokens
import com.example.world.SeedParseResult
import com.example.world.WorldSeedParser
import kotlinx.coroutines.flow.MutableStateFlow

// ---------------------------------------------------------------------------
// Anvil Quick Setup shell (fragment_quick_setup.xml + QuickSetupFragment)
// Page order recovered from QuickSetupFragment / ViewFlipper children.
// ---------------------------------------------------------------------------

private const val QUICK_SETUP_EULA_ERROR = "You must agree to the Minecraft EULA to continue"
private const val QUICK_SETUP_EULA_URL = "https://minecraft.net/eula"

private val quickSetupGroupLabels = listOf("Basics", "Software", "Settings", "Launch")

internal enum class QuickSetupPage(val group: Int, val label: String) {
    NAME(0, "Name"),
    EDITION(0, "Edition"),
    SOFTWARE(1, "Software"),
    VERSION(1, "Version"),
    RAM(2, "Memory"),
    SETTINGS(2, "Settings"),
    ADDONS(3, "Add-ons"),
    CONNECT(3, "Connect"),
    SUMMARY(3, "Summary"),
}

@Composable
fun QuickSetupScreen(
    mainViewModel: MainViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
    isGamemodeMode: Boolean = false,
    gamemodeType: String? = null,
    gamemodeName: String? = null,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val wizardViewModel: CreateServerWizardViewModel = viewModel()

    LaunchedEffect(isGamemodeMode, gamemodeType) {
        wizardViewModel.initializeQuickSetup(isGamemodeMode, gamemodeType)
    }

    val draft by wizardViewModel.draft.collectAsState()
    val availableEngineIds by wizardViewModel.availableEngineIds.collectAsState()
    val manualVerificationEngineIds by wizardViewModel.manualVerificationEngineIds.collectAsState()
    val versionOptions by wizardViewModel.bedrockVersionOptions.collectAsState()
    val bedrockVersionOptions = versionOptions
    val dynamicState by wizardViewModel.dynamicVersionState.collectAsState()
    val operationMessage by wizardViewModel.operationMessage.collectAsState()
    val saveResult by mainViewModel.saveResult.collectAsState()
    val operationInProgress by mainViewModel.operationInProgress.collectAsState()

    var pageIndex by rememberSaveable { mutableStateOf(0) }
    var editionChoice by rememberSaveable { mutableStateOf(if (isGamemodeMode) "JAVA" else "EVERYONE") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    val page = QuickSetupPage.entries[pageIndex.coerceIn(0, QuickSetupPage.entries.lastIndex)]
    val engineId = draft.engine?.id
    val isJavaEngine = TemplateRegistry.isJavaEditionEngine(engineId)
    val isJava = isJavaEngine

    // Guided tour: optional store fallback keeps the screen renderable outside MineHostApplication.
    val tutorialStore: TutorialStore? = remember(context) {
        (context.applicationContext as? MineHostApplication)?.tutorialStore
    }
    val hasSeenTutorialFlow = remember(tutorialStore) {
        tutorialStore?.hasSeenTutorial ?: MutableStateFlow(true)
    }
    val replayRequestsFlow = remember(tutorialStore) {
        tutorialStore?.replayRequests ?: MutableStateFlow(0)
    }
    val hasSeenTutorial by hasSeenTutorialFlow.collectAsState()
    val replayRequests by replayRequestsFlow.collectAsState()
    var tourActive by remember { mutableStateOf(false) }
    var quickSetupPageBounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(hasSeenTutorial) {
        if (!hasSeenTutorial) tourActive = true
    }
    LaunchedEffect(replayRequests) {
        if (replayRequests > 0) {
            tutorialStore?.consumeReplayRequest()
            tourActive = true
        }
    }

    val tourUiState = resolveTourUiState(
        script = QuickSetupTutorialScript.steps,
        currentStepId = page.name,
        active = tourActive,
    )

    fun endTour() {
        tourActive = false
        tutorialStore?.markSeen()
    }

    val installability = remember(draft.engineVersionId, engineId, manualVerificationEngineIds) {
        wizardViewModel.selectedInstallability()
    }

    LaunchedEffect(operationMessage) {
        operationMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(saveResult) {
        when (val result = saveResult) {
            is MainViewModel.SaveServerResult.Success -> {
                mainViewModel.clearSaveResult()
                onDone()
            }
            is MainViewModel.SaveServerResult.Failure -> {
                localError = result.message
                mainViewModel.clearSaveResult()
            }
            null -> Unit
        }
    }

    fun goToPage(index: Int) {
        val target = index.coerceIn(0, QuickSetupPage.entries.lastIndex)
        if (target == page.ordinal) return
        localError = null
        pageIndex = target
    }

    fun goBack() {
        if (page.ordinal > 0) {
            goToPage(page.ordinal - 1)
        } else {
            onBack()
        }
    }

    fun showUnavailable(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun applyEdition(choice: String) {
        if (isGamemodeMode && choice != "JAVA") {
            showUnavailable("Gamemode setup uses Java Edition only")
            return
        }
        editionChoice = choice
        localError = null
        val currentEngine = draft.engine?.id
        when (choice) {
            "BEDROCK" -> {
                wizardViewModel.updateDraft {
                    it.copy(
                        edition = ServerEdition.BEDROCK,
                        geyserEnabled = false,
                        mapEnabled = false,
                        skinsRestorerEnabled = false,
                        pregenEnabled = false,
                        optimizedConfig = false,
                    )
                }
                val engineStillValid = currentEngine != null &&
                    !TemplateRegistry.isJavaEditionEngine(currentEngine) &&
                    availableEngineIds.contains(currentEngine)
                if (!engineStillValid) {
                    val target = "bedrock_power_nukkit_x"
                    if (availableEngineIds.contains(target)) {
                        TemplateRegistry.getTemplate(target)?.let { wizardViewModel.selectEngine(it) }
                        wizardViewModel.updateDraft {
                            it.copy(
                                geyserEnabled = false,
                                mapEnabled = false,
                                skinsRestorerEnabled = false,
                                pregenEnabled = false,
                                optimizedConfig = false,
                            )
                        }
                    } else {
                        wizardViewModel.updateDraft {
                            it.copy(engine = null, engineVersionId = null, bedrockVersion = null)
                        }
                    }
                }
            }
            else -> {
                val wantCrossplay = choice == "EVERYONE"
                val engineSupportsCrossplay = currentEngine != null &&
                    TemplateRegistry.isJavaEditionEngine(currentEngine) &&
                    ServerAddonSupport.geyserPlatform(currentEngine) != null
                wizardViewModel.updateDraft {
                    it.copy(
                        edition = ServerEdition.JAVA,
                        geyserEnabled = wantCrossplay && engineSupportsCrossplay,
                    )
                }
                val engineStillValid = currentEngine != null &&
                    TemplateRegistry.isJavaEditionEngine(currentEngine) &&
                    availableEngineIds.contains(currentEngine) &&
                    (!wantCrossplay || ServerAddonSupport.geyserPlatform(currentEngine) != null)
                if (!engineStillValid) {
                    val target = "java_paper"
                    if (availableEngineIds.contains(target)) {
                        TemplateRegistry.getTemplate(target)?.let { wizardViewModel.selectEngine(it) }
                        wizardViewModel.updateDraft { it.copy(geyserEnabled = wantCrossplay) }
                    } else {
                        wizardViewModel.updateDraft {
                            it.copy(engine = null, engineVersionId = null, bedrockVersion = null)
                        }
                    }
                }
            }
        }
    }

    fun selectSoftware(selectedEngineId: String, optimized: Boolean) {
        val template = TemplateRegistry.getTemplate(selectedEngineId) ?: run {
            showUnavailable("This server software is not available in this build")
            return
        }
        if (!availableEngineIds.contains(selectedEngineId)) {
            showUnavailable("${template.name} is not available right now")
            return
        }
        val selectedIsJava = TemplateRegistry.isJavaEditionEngine(selectedEngineId)
        if (editionChoice == "BEDROCK" && selectedIsJava) {
            showUnavailable("Pick a Bedrock server software for Bedrock Edition")
            return
        }
        if (editionChoice != "BEDROCK" && !selectedIsJava) {
            showUnavailable("Pick a Java server software for Java Edition")
            return
        }
        if (editionChoice == "EVERYONE" && ServerAddonSupport.geyserPlatform(selectedEngineId) == null) {
            showUnavailable(ServerAddonSupport.GEYSER_UNSUPPORTED_MESSAGE)
            return
        }
        if (isGamemodeMode && selectedEngineId != "java_paper") {
            showUnavailable("Gamemode setup uses Paper only")
            return
        }
        wizardViewModel.selectEngine(template)
        val supportsGeyser = selectedIsJava &&
            editionChoice == "EVERYONE" &&
            ServerAddonSupport.geyserPlatform(selectedEngineId) != null &&
            !isGamemodeMode
        wizardViewModel.updateDraft {
            it.copy(
                optimizedConfig = optimized && selectedEngineId == "java_fabric",
                geyserEnabled = supportsGeyser,
                mapEnabled = it.mapEnabled && ServerAddonSupport.mapPlatform(selectedEngineId) != null,
                skinsRestorerEnabled = it.skinsRestorerEnabled && ServerAddonSupport.skinsAddon(selectedEngineId) != null,
                pregenEnabled = it.pregenEnabled && selectedIsJava,
            )
        }
        localError = null
    }

    val editionMatchesDraft = when (editionChoice) {
        "BEDROCK" -> draft.edition == ServerEdition.BEDROCK
        else -> draft.edition == ServerEdition.JAVA
    }

    val softwareValid = engineId != null &&
        availableEngineIds.contains(engineId) &&
        (if (editionChoice == "BEDROCK") !isJavaEngine else isJavaEngine) &&
        (editionChoice != "EVERYONE" || ServerAddonSupport.geyserPlatform(engineId) != null) &&
        (!isGamemodeMode || engineId == "java_paper")

    val candidateVersions = if (engineId == "java_paper") {
        when (val state = dynamicState) {
            is CreateServerWizardViewModel.DynamicVersionState.LOADED -> state.versions
            else -> bedrockVersionOptions
        }
    } else {
        bedrockVersionOptions
    }
    val versionValid = engineId != null && draft.bedrockVersion?.let { version ->
        version.isNotBlank() &&
            !version.equals("AUTO", ignoreCase = true) &&
            candidateVersions.any { it.bedrockVersion == version }
    } == true
    val installValid = when (installability) {
        EngineInstallability.AUTOMATIC_DOWNLOAD -> true
        EngineInstallability.MANUAL_VERIFICATION_REQUIRED -> draft.manualEngineInstallAcknowledged &&
            draft.manualEngineJarUri != null &&
            draft.manualEngineSha256.matches(Regex("^[A-Fa-f0-9]{64}$"))
        EngineInstallability.UNAVAILABLE -> false
    }

    val canProceed: Boolean = when (page) {
        QuickSetupPage.NAME -> draft.serverName.isNotBlank()
        QuickSetupPage.EDITION -> draft.edition != null && editionMatchesDraft
        QuickSetupPage.SOFTWARE -> softwareValid
        QuickSetupPage.VERSION -> softwareValid && versionValid && installValid
        QuickSetupPage.RAM -> true
        QuickSetupPage.SETTINGS -> if (draft.worldSeedMode == WorldSeedMode.CUSTOM) {
            WorldSeedParser.parse(draft.seedInput) is SeedParseResult.Valid
        } else {
            true
        }
        QuickSetupPage.ADDONS, QuickSetupPage.CONNECT -> true
        QuickSetupPage.SUMMARY -> draft.serverName.isNotBlank() &&
            draft.edition != null &&
            editionMatchesDraft &&
            softwareValid &&
            versionValid &&
            installValid
    }

    BackHandler(enabled = !operationInProgress) {
        if (tourUiState.hasStep) {
            endTour()
        } else {
            goBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
    AnvilBackdrop(showGrid = false, showGlow = false) {
        Column(Modifier.fillMaxSize()) {
            AnvilTopBar(
                title = if (isGamemodeMode) "Gamemode setup" else "Create server",
                onBack = { goBack() },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                quickSetupGroupLabels.forEachIndexed { index, label ->
                    val active = page.group == index
                    val done = index < page.group
                    AnvilChip(
                        text = label,
                        selected = active,
                        containerColor = if (done) colors.card else colors.button,
                        textColor = when {
                            active -> colors.accent
                            done -> colors.primaryText
                            else -> colors.secondaryText
                        },
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border)

            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        (slideInHorizontally { width -> width / 5 } + fadeIn()) togetherWith
                            (slideOutHorizontally { width -> -width / 5 } + fadeOut())
                    } else {
                        (slideInHorizontally { width -> -width / 5 } + fadeIn()) togetherWith
                            (slideOutHorizontally { width -> width / 5 } + fadeOut())
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { coordinates ->
                        val pos = coordinates.localToRoot(Offset.Zero)
                        quickSetupPageBounds = Rect(
                            left = pos.x,
                            top = pos.y,
                            right = pos.x + coordinates.size.width,
                            bottom = pos.y + coordinates.size.height,
                        )
                    },
                label = "quick_setup_page",
            ) { currentPage ->
                Box(Modifier.fillMaxSize()) {
                    when (currentPage) {
                        QuickSetupPage.NAME -> QuickSetupNamePage(draft, wizardViewModel)
                        QuickSetupPage.EDITION -> QuickSetupEditionPage(
                            editionChoice = editionChoice,
                            gamemodeMode = isGamemodeMode,
                            onSelect = { choice -> applyEdition(choice) },
                            onUnavailable = { message -> showUnavailable(message) },
                        )
                        QuickSetupPage.SOFTWARE -> QuickSetupSoftwarePage(
                            draft = draft,
                            editionChoice = editionChoice,
                            gamemodeMode = isGamemodeMode,
                            gamemodeName = gamemodeName,
                            availableEngineIds = availableEngineIds,
                            onSelectEngine = { id, optimized -> selectSoftware(id, optimized) },
                            onUnavailable = { message -> showUnavailable(message) },
                        )
                        QuickSetupPage.VERSION -> QuickSetupVersionPage(
                            draft = draft,
                            wizardViewModel = wizardViewModel,
                            dynamicState = dynamicState,
                            versionOptions = bedrockVersionOptions,
                            installability = installability,
                            gamemodeMode = isGamemodeMode,
                            gamemodeName = gamemodeName,
                            onUnavailable = { message -> showUnavailable(message) },
                        )
                        QuickSetupPage.RAM -> QuickSetupMemoryPage(draft, wizardViewModel)
                        QuickSetupPage.SETTINGS -> QuickSetupSettingsPage(draft, wizardViewModel)
                        QuickSetupPage.ADDONS -> QuickSetupAddonsPage(
                            draft = draft,
                            wizardViewModel = wizardViewModel,
                            editionChoice = editionChoice,
                            onEditionChoiceChange = { choice -> editionChoice = choice },
                            gamemodeMode = isGamemodeMode,
                        )
                        QuickSetupPage.CONNECT -> QuickSetupConnectPage(
                            draft = draft,
                            wizardViewModel = wizardViewModel,
                            onUnavailable = { message -> showUnavailable(message) },
                        )
                        QuickSetupPage.SUMMARY -> QuickSetupSummaryPage(
                            draft = draft,
                            editionChoice = editionChoice,
                            gamemodeMode = isGamemodeMode,
                            gamemodeName = gamemodeName,
                            onNavigate = { index -> goToPage(index) },
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            ) {
                if (page == QuickSetupPage.SUMMARY && isJava) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "I agree to the Minecraft EULA",
                                style = AnvilTextStyles.CardTitle.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "minecraft.net/eula",
                                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                                color = colors.accent,
                                modifier = Modifier.clickable {
                                    runCatching { uriHandler.openUri(QUICK_SETUP_EULA_URL) }
                                        .onFailure {
                                            Toast.makeText(context, "Could not open the EULA link", Toast.LENGTH_SHORT).show()
                                        }
                                },
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        AnvilSwitch(
                            checked = draft.minecraftEulaAccepted,
                            onCheckedChange = { checked ->
                                wizardViewModel.updateDraft { it.copy(minecraftEulaAccepted = checked) }
                                if (checked && localError == QUICK_SETUP_EULA_ERROR) {
                                    localError = null
                                }
                            },
                        )
                    }
                }

                val errorText = localError
                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        style = AnvilTextStyles.BodySmall,
                        color = colors.danger,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }

                val buttonLabel = when {
                    page == QuickSetupPage.SUMMARY && isGamemodeMode -> "Setup server"
                    page == QuickSetupPage.SUMMARY -> "Start server"
                    else -> "Next"
                }
                val buttonEnabled = canProceed && !operationInProgress

                OutlinedButton(
                    onClick = {
                        if (page == QuickSetupPage.SUMMARY) {
                            if (isJava && !draft.minecraftEulaAccepted) {
                                localError = QUICK_SETUP_EULA_ERROR
                            } else if (canProceed) {
                                localError = null
                                wizardViewModel.createServer(mainViewModel)
                            }
                        } else if (canProceed) {
                            goToPage(page.ordinal + 1)
                        }
                    },
                    enabled = buttonEnabled,
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.button,
                        contentColor = colors.primaryText,
                        disabledContainerColor = colors.button.copy(alpha = 0.5f),
                        disabledContentColor = colors.secondaryText,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                ) {
                    if (operationInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colors.primaryText,
                        )
                    } else {
                        Text(
                            text = buttonLabel,
                            style = AnvilTextStyles.Button.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (buttonEnabled) colors.primaryText else colors.secondaryText,
                        )
                    }
                }
            }
        }
    }

        val tourStep = tourUiState.step
        TutorialSpotlightOverlay(
            step = tourStep ?: QuickSetupTutorialScript.steps.first(),
            stepIndex = tourUiState.stepIndex,
            totalSteps = tourUiState.totalSteps,
            target = quickSetupPageBounds?.toSpotlightTarget() ?: SpotlightTarget.None,
            visible = tourUiState.hasStep,
            isFirstStep = tourUiState.isFirstStep,
            isLastStep = tourUiState.isLastStep,
            onNext = {
                val next = nextTourStepId(QuickSetupTutorialScript.steps, page.name)
                val targetPage = QuickSetupPage.entries.firstOrNull { it.name == next }
                if (next == null || targetPage == null) {
                    endTour()
                } else {
                    goToPage(targetPage.ordinal)
                }
            },
            onBack = {
                val previous = previousTourStepId(QuickSetupTutorialScript.steps, page.name)
                val targetPage = QuickSetupPage.entries.firstOrNull { it.name == previous }
                if (previous == null || targetPage == null) {
                    endTour()
                } else {
                    goToPage(targetPage.ordinal)
                }
            },
            onSkip = { endTour() },
            onFinish = { endTour() },
        )
    }
}

// ---------------------------------------------------------------------------
// Anvil gamemode chooser (fragment_gamemode_selection.xml)
// ---------------------------------------------------------------------------

@Composable
fun GamemodeSelectionScreen(
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = AnvilThemeTokens.colors

    AnvilBackdrop(showGrid = false, showGlow = false) {
        Column(Modifier.fillMaxSize()) {
            AnvilTopBar(title = "Gamemode setup", onBack = onBack)
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp),
            ) {
                Text(
                    text = "Choose a gamemode",
                    style = AnvilTextStyles.ScreenTitle.copy(
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Select a game type for your server.",
                    style = AnvilTextStyles.Body,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(20.dp))
                AnvilCard(contentPadding = PaddingValues(0.dp)) {
                    anvilGamemodeOptions.forEachIndexed { index, option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(option.id) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(option.iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = option.name,
                                    style = AnvilTextStyles.CardTitle.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primaryText,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = option.description,
                                    style = AnvilTextStyles.BodySmall,
                                    color = colors.secondaryText,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_arrow_forward),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.secondaryText,
                            )
                        }
                        if (index != anvilGamemodeOptions.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = colors.border)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                AnvilCard(
                    containerColor = colors.cardTinted,
                    borderColor = colors.border,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Text(
                        text = "Gamemode add-on files",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "BentoBox and the gamemode addon are not downloaded automatically in this build. After the server is created, place the BentoBox addon JAR files in the server's plugins/BentoBox/addons folder to finish setup.",
                        style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}
