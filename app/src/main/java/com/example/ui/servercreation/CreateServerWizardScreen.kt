package com.example.ui.servercreation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.tutorial.SpotlightTarget
import com.example.tutorial.TutorialSpotlightOverlay
import com.example.tutorial.TutorialStore
import com.example.tutorial.WizardTourUiState
import com.example.tutorial.WizardTutorialScript
import com.example.tutorial.nextTourStepId
import com.example.tutorial.previousTourStepId
import com.example.tutorial.resolveTourUiState
import com.example.tutorial.toSpotlightTarget
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.ui.components.GridBackdropView
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.servercreation.components.WizardBottomBar
import com.example.ui.servercreation.components.WizardCard
import com.example.ui.servercreation.components.WizardProgressIndicator
import com.example.ui.servercreation.steps.BasicsStep
import com.example.ui.servercreation.steps.DatapackStep
import com.example.ui.servercreation.steps.EditionStep
import com.example.ui.servercreation.steps.EngineStep
import com.example.ui.servercreation.steps.GamemodeSelectionStep
import com.example.ui.servercreation.steps.MotdStep
import com.example.ui.servercreation.steps.NetworkStep
import com.example.ui.servercreation.steps.PerformanceStep
import com.example.ui.servercreation.steps.ReviewStep
import com.example.ui.servercreation.steps.VersionStep
import com.example.ui.servercreation.steps.WorldStep

@Composable
fun CreateServerWizardScreen(
    mainViewModel: MainViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
    initialStep: String? = null
) {
    val wizardViewModel: CreateServerWizardViewModel = viewModel()
    val draft by wizardViewModel.draft.collectAsState()
    val currentStep by wizardViewModel.currentStep.collectAsState()
    var initialStepApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialStep) {
        if (!initialStepApplied && initialStep != null) {
            initialStepApplied = true
            wizardViewModel.goToStep(initialStep)
        }
    }
    val canContinue by wizardViewModel.canContinue.collectAsState()
    val bedrockVersionOptions by wizardViewModel.bedrockVersionOptions.collectAsState()
    val operationMessage by wizardViewModel.operationMessage.collectAsState()
    
    val saveResult by mainViewModel.saveResult.collectAsState()
    val operationInProgress by mainViewModel.operationInProgress.collectAsState()

    LaunchedEffect(saveResult) {
        if (saveResult is MainViewModel.SaveServerResult.Success) {
            mainViewModel.clearSaveResult()
            onDone()
        }
    }

    BackHandler(enabled = !operationInProgress) {
        if (!wizardViewModel.previousStep()) {
            onBack()
        }
    }

    val availableEngineIds by wizardViewModel.availableEngineIds.collectAsState()
    val manualVerificationEngineIds by wizardViewModel.manualVerificationEngineIds.collectAsState()

    // The store is optional so the screen still renders if hosted outside MineHostApplication
    // (tests, previews); a missing store means "already seen, never replay".
    val tutorialContext = LocalContext.current
    val tutorialStore: TutorialStore? = remember(tutorialContext) {
        (tutorialContext.applicationContext as? MineHostApplication)?.tutorialStore
    }
    val hasSeenTutorial by (tutorialStore?.hasSeenTutorial ?: MutableStateFlow(true)).collectAsState()
    val replayRequests by (tutorialStore?.replayRequests ?: MutableStateFlow(0)).collectAsState()

    // The tour rides the wizard's own step index, so it stays in sync when the user navigates.
    var tourActive by remember { mutableStateOf(false) }
    var wizardCardBounds by remember { mutableStateOf<Rect?>(null) }

    // Auto-present the tour on a first visit to the wizard, never again afterwards.
    LaunchedEffect(hasSeenTutorial) {
        if (!hasSeenTutorial) tourActive = true
    }

    // A replay request from anywhere in the app (the "Guided tour" row) restarts it.
    LaunchedEffect(replayRequests) {
        if (replayRequests > 0) {
            tutorialStore?.consumeReplayRequest()
            tourActive = true
        }
    }

    val tourUiState: WizardTourUiState = resolveTourUiState(
        script = WizardTutorialScript.steps,
        currentStepId = currentStep.name,
        active = tourActive,
    )
    // Every script step anchors on the wizard card, so one rect drives the cutout. Until the bounds
    // are measured (first frame) there is no hole to cut, which correctly reads as "dimmed".
    val spotlightTarget: SpotlightTarget = wizardCardBounds?.toSpotlightTarget() ?: SpotlightTarget.None

    fun endTour() {
        tourActive = false
        tutorialStore?.markSeen()
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .background(WizardTheme.Background)
            ) {
                MineHostBrandHeader(
                    showBack = true,
                    onBack = {
                        if (operationInProgress) return@MineHostBrandHeader
                        if (!wizardViewModel.previousStep()) {
                            onBack()
                        }
                    },
                    compact = true,
                    showProfile = false,
                    showNotifications = false
                )
                
                Column(modifier = Modifier.padding(horizontal = WizardTheme.HorizontalPadding)) {
                    Spacer(Modifier.height(WizardTheme.HeaderToTitle))
                    Text(
                        "Create New Server",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = WizardTheme.PrimaryText,
                            fontSize = 22.sp
                        )
                    )
                    Spacer(Modifier.height(WizardTheme.TitleToSubtitle))
                    Text(
                        "Step ${currentStep.ordinal + 1} of ${WizardStep.entries.size} · ${currentStep.title}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = WizardTheme.PrimaryBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    )
                    Spacer(Modifier.height(WizardTheme.SubtitleToProgress))
                    WizardProgressIndicator(currentStep = currentStep)
                    
                    if (saveResult is MainViewModel.SaveServerResult.Failure) {
                        Text(
                            (saveResult as MainViewModel.SaveServerResult.Failure).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    if (operationMessage != null) {
                        Text(
                            operationMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    
                    Spacer(Modifier.height(WizardTheme.ProgressToMainCard))
                }
            }
        },
        bottomBar = {
            WizardBottomBar(
                onBack = {
                    if (operationInProgress) return@WizardBottomBar
                    if (!wizardViewModel.previousStep()) {
                        onBack()
                    }
                },
                onContinue = {
                    if (operationInProgress) return@WizardBottomBar
                    if (currentStep == WizardStep.REVIEW) {
                        wizardViewModel.createServer(mainViewModel)
                    } else {
                        wizardViewModel.nextStep()
                    }
                },
                backEnabled = currentStep.ordinal > 0 && !operationInProgress,
                continueEnabled = canContinue && !operationInProgress,
                isLastStep = currentStep == WizardStep.REVIEW,
                isLoading = operationInProgress
            )
        },
        containerColor = WizardTheme.Background
    ) { padding ->
        androidx.compose.runtime.key(currentStep) {
            val scrollState = rememberScrollState()
            
            Box(modifier = Modifier.fillMaxSize()) {
                GridBackdropView(
                    modifier = Modifier.matchParentSize(),
                    glowColor = WizardTheme.PrimaryBlue.copy(alpha = 0.06f),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(scrollState)
                        .padding(horizontal = WizardTheme.HorizontalPadding)
                ) {
                WizardCard(
                    modifier = Modifier.onGloballyPositioned { coordinates ->
                        val pos = coordinates.localToRoot(Offset.Zero)
                        wizardCardBounds = Rect(
                            left = pos.x,
                            top = pos.y,
                            right = pos.x + coordinates.size.width,
                            bottom = pos.y + coordinates.size.height,
                        )
                    },
                ) {
                    when (currentStep) {
                        WizardStep.BASICS -> BasicsStep(draft, wizardViewModel::setDraft)
                        WizardStep.MOTD -> MotdStep(draft, wizardViewModel::setDraft)
                        WizardStep.GAMEMODE -> GamemodeSelectionStep(draft, wizardViewModel::setDraft)
                        WizardStep.EDITION -> EditionStep(draft, wizardViewModel::setDraft)
                        WizardStep.VERSION -> {
                            val dynamicVersionState by wizardViewModel.dynamicVersionState.collectAsState()
                            VersionStep(
                                draft = draft,
                                bedrockVersions = bedrockVersionOptions,
                                dynamicVersionState = dynamicVersionState,
                                onRetryPaperFetch = wizardViewModel::retryPaperFetch,
                                onBedrockVersionSelected = wizardViewModel::selectBedrockVersionOnly
                            )
                        }
                        WizardStep.ENGINE -> EngineStep(
                            draft = draft,
                            isEngineAvailable = { availableEngineIds.contains(it) },
                            requiresManualVerification = { manualVerificationEngineIds.contains(it) },
                            isEngineCompatibleWithVersion = wizardViewModel::isEngineCompatibleWithVersion,
                            onEngineSelected = wizardViewModel::selectEngine
                        )
                        WizardStep.WORLD -> WorldStep(draft, wizardViewModel::setDraft)
                        WizardStep.DATAPACKS -> DatapackStep(draft, wizardViewModel::setDraft)
                        WizardStep.PERFORMANCE -> PerformanceStep(draft, wizardViewModel::setDraft)
                        WizardStep.NETWORK -> NetworkStep(draft, wizardViewModel::setDraft)
                        WizardStep.REVIEW -> ReviewStep(
                            draft = draft,
                            engineBuildName = draft.engineVersionId?.let { wizardViewModel.getEngineVersion(it)?.displayName } ?: "Unknown",
                            manualVerificationRequired = wizardViewModel.selectedInstallability() == com.example.server.version.EngineInstallability.MANUAL_VERIFICATION_REQUIRED,
                            onDraftUpdate = wizardViewModel::setDraft
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

        // The tour overlay decorates the wizard; every control below is only rendered while it
        // is showing a step, so a dismissed tour leaves the wizard exactly as it was.
        val tourStep = tourUiState.step
        TutorialSpotlightOverlay(
            step = tourStep ?: WizardTutorialScript.steps.first(),
            stepIndex = tourUiState.stepIndex,
            totalSteps = tourUiState.totalSteps,
            target = spotlightTarget,
            visible = tourUiState.hasStep,
            isFirstStep = tourUiState.isFirstStep,
            isLastStep = tourUiState.isLastStep,
            onNext = {
                val next = nextTourStepId(WizardTutorialScript.steps, currentStep.name)
                if (next == null || !wizardViewModel.goToStep(next)) {
                    endTour()
                }
            },
            onBack = {
                val previous = previousTourStepId(WizardTutorialScript.steps, currentStep.name)
                if (previous == null || !wizardViewModel.goToStep(previous)) {
                    endTour()
                }
            },
            onSkip = { endTour() },
            onFinish = { endTour() },
        )
    }
}
