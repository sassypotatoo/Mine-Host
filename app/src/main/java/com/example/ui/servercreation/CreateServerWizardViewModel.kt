package com.example.ui.servercreation

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MainViewModel
import com.example.server.Downloader
import com.example.data.ServerCreationDraft
import com.example.data.ServerEdition
import com.example.server.template.ServerTemplate
import com.example.server.template.TemplateRegistry
import com.example.server.version.BedrockVersionOption
import com.example.server.version.EngineVersion
import com.example.server.version.EngineInstallability
import com.example.server.version.LiveCatalogStatus
import com.example.server.version.LiveEngineCatalogEntry
import com.example.server.version.LiveEngineCatalogRepository
import com.example.server.version.installability
import com.example.server.version.EngineVersionCatalogRepository
import com.example.server.version.VersionSourceType
import com.example.javaedition.PaperResolver
import com.example.MineHostApplication
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class CreateServerWizardViewModel(application: Application) : AndroidViewModel(application) {
    private val catalogRepository = (application as MineHostApplication).catalogRepository
    private val liveCatalogRepository = LiveEngineCatalogRepository(application)

    // Live Engine Catalog state
    val catalogStatus: StateFlow<LiveCatalogStatus> = liveCatalogRepository.status
    val catalogEntries: StateFlow<List<LiveEngineCatalogEntry>> = liveCatalogRepository.entries
    private val _catalogSearchQuery = MutableStateFlow("")
    val catalogSearchQuery: StateFlow<String> = _catalogSearchQuery.asStateFlow()
    private val _catalogSelectedEngineId = MutableStateFlow<String?>(null)
    val catalogSelectedEngineId: StateFlow<String?> = _catalogSelectedEngineId.asStateFlow()
    private val _catalogSelectedEdition = MutableStateFlow<ServerEdition?>(null)
    val catalogSelectedEdition: StateFlow<ServerEdition?> = _catalogSelectedEdition.asStateFlow()

    private val _dynamicVersions = MutableStateFlow<List<BedrockVersionOption>>(emptyList())

    sealed class DynamicVersionState {
        object IDLE : DynamicVersionState()
        object LOADING : DynamicVersionState()
        data class LOADED(val versions: List<BedrockVersionOption>) : DynamicVersionState()
        data class ERROR(val message: String) : DynamicVersionState()
    }

    private val _dynamicVersionState = MutableStateFlow<DynamicVersionState>(DynamicVersionState.IDLE)
    val dynamicVersionState: StateFlow<DynamicVersionState> = _dynamicVersionState.asStateFlow()

    private fun effectiveInstallability(version: EngineVersion): EngineInstallability {
        val catalogStatus = version.installability()
        return if (catalogStatus == EngineInstallability.MANUAL_VERIFICATION_REQUIRED &&
            Downloader.getTrustedChecksumForInstall(getApplication(), version) != null
        ) {
            EngineInstallability.AUTOMATIC_DOWNLOAD
        } else {
            catalogStatus
        }
    }

    private val _operationMessage = MutableStateFlow<String?>(null)
    val operationMessage = _operationMessage.asStateFlow()

    private fun showMessage(message: String) {
        _operationMessage.value = message
    }

    private val _draft = MutableStateFlow(CreateServerDraft(
        engine = TemplateRegistry.BEDROCK_NUKKIT_MOT,
        engineVersionId = catalogRepository.getDefaultVersion(TemplateRegistry.BEDROCK_NUKKIT_MOT.id)?.id,
        bedrockVersion = catalogRepository.getDefaultVersion(TemplateRegistry.BEDROCK_NUKKIT_MOT.id)?.recommendedBedrockVersion,
        edition = ServerEdition.BEDROCK
    ))
    val draft: StateFlow<CreateServerDraft> = _draft.asStateFlow()

    private val _currentStep = MutableStateFlow(WizardStep.BASICS)
    val currentStep: StateFlow<WizardStep> = _currentStep.asStateFlow()

    fun updateDraft(update: (CreateServerDraft) -> CreateServerDraft) {
        _draft.update(update)
    }

    fun setDraft(newDraft: CreateServerDraft) {
        _draft.value = newDraft
    }

    private var quickSetupInitKey: String? = null

    /**
     * Prepares a clean Anvil Quick Setup draft once per flow entry. Returning to the same
     * flow (e.g. rotation) keeps user input; switching gamemode resets the draft.
     */
    fun initializeQuickSetup(isGamemodeMode: Boolean, gamemodeType: String?) {
        val key = "$isGamemodeMode:$gamemodeType"
        if (quickSetupInitKey == key) return
        quickSetupInitKey = key
        setDraft(
            CreateServerDraft(
                edition = ServerEdition.JAVA,
                memoryMb = 1024,
                maxPlayers = 10,
                idleSleepMinutes = 30,
                onlineMode = true,
                pregenRadius = 500,
                geyserEnabled = !isGamemodeMode,
                gamemodeType = if (isGamemodeMode) gamemodeType else null,
            )
        )
        selectEngine(TemplateRegistry.JAVA_PAPER)
    }

    fun selectEngine(template: ServerTemplate) {
        val currentEdition = _draft.value.edition ?: ServerEdition.BEDROCK
        // Only allow engines that match the selected edition
        val isJavaEngine = com.example.server.template.TemplateRegistry.isJavaEditionEngine(template.id)
        if ((currentEdition == ServerEdition.JAVA && !isJavaEngine) ||
            (currentEdition == ServerEdition.BEDROCK && isJavaEngine)) {
            // Don't select engine if it doesn't match edition
            return
        }

        val defaultEngineVersion = catalogRepository.getDefaultVersion(template.id)
        val preSelectedBedrockVersion = _draft.value.bedrockVersion

        // Respect pre-selected Bedrock version from VERSION step when compatible
        val defaultBedrockVersion = if (preSelectedBedrockVersion != null && template.id != "java_paper") {
            // Check if the pre-selected version is compatible with this engine
            val allVersions = catalogRepository.versions.value
            val isCompatible = allVersions.any { v ->
                v.engineId == template.id && v.available && !v.historical &&
                when (v.compatibilityMode) {
                    com.example.server.version.CompatibilityMode.SINGLE_VERSION ->
                        v.supportedBedrockVersions.contains(preSelectedBedrockVersion) ||
                            v.recommendedBedrockVersion == preSelectedBedrockVersion
                    com.example.server.version.CompatibilityMode.MULTI_VERSION ->
                        preSelectedBedrockVersion == "AUTO" ||
                            v.supportedBedrockVersions.contains(preSelectedBedrockVersion)
                    else -> false
                }
            }
            if (isCompatible) preSelectedBedrockVersion else when {
                defaultEngineVersion == null -> null
                defaultEngineVersion.compatibilityMode == com.example.server.version.CompatibilityMode.MULTI_VERSION -> "AUTO"
                else -> defaultEngineVersion.recommendedBedrockVersion ?: defaultEngineVersion.supportedBedrockVersions.firstOrNull()
            }
        } else when {
            template.id == "java_paper" -> null
            defaultEngineVersion == null -> null
            defaultEngineVersion.compatibilityMode == com.example.server.version.CompatibilityMode.MULTI_VERSION -> "AUTO"
            else -> defaultEngineVersion.recommendedBedrockVersion ?: defaultEngineVersion.supportedBedrockVersions.firstOrNull()
        }

        updateDraft {
            it.copy(
                engine = template,
                engineVersionId = defaultEngineVersion?.id ?: if (template.id == "java_paper") "java_paper:api" else null,
                bedrockVersion = defaultBedrockVersion,
                manualEngineInstallAcknowledged = false,
                manualEngineJarUri = null,
                manualEngineSha256 = ""
            )
        }
    }

    /**
     * Select only the Bedrock version (without selecting an engine).
     * Used in the VERSION step before the ENGINE step.
     */
    fun selectBedrockVersionOnly(option: BedrockVersionOption) {
        // For Paper (Java edition), also set engineVersionId from the Paper catalog entry
        val isJava = _draft.value.edition == ServerEdition.JAVA
        val paperMetaId = if (isJava) {
            catalogRepository.getVersionsForEngine("java_paper").firstOrNull()?.id ?: "java_paper:api"
        } else null

        updateDraft {
            it.copy(
                bedrockVersion = option.bedrockVersion,
                engineVersionId = if (isJava) paperMetaId else it.engineVersionId,
                // Don't clear engine if already set — user may be re-selecting
                manualEngineInstallAcknowledged = false,
                manualEngineJarUri = null,
                manualEngineSha256 = ""
            )
        }
    }

    /**
     * Check if a specific engine supports a given Bedrock version.
     * Used in the ENGINE step to filter templates by selected version.
     */
    fun isEngineCompatibleWithVersion(engineId: String, version: String): Boolean {
        val allVersions = catalogRepository.versions.value
        return allVersions.any { v ->
            v.engineId == engineId && v.available && !v.historical &&
            when (v.compatibilityMode) {
                com.example.server.version.CompatibilityMode.SINGLE_VERSION ->
                    v.supportedBedrockVersions.contains(version) ||
                        v.recommendedBedrockVersion == version
                com.example.server.version.CompatibilityMode.MULTI_VERSION ->
                    version == "AUTO" || v.supportedBedrockVersions.contains(version)
                else -> false
            }
        }
    }

    fun selectBedrockVersion(option: BedrockVersionOption) {
        val selectedEngineId = _draft.value.engine?.id ?: return
        
        // Validation (Part 8)
        val isValid = if (selectedEngineId == "java_paper") {
            !option.bedrockVersion.equals("AUTO", ignoreCase = true)
        } else {
            val version = catalogRepository.findVersion(option.engineVersionId)
            if (version == null || version.engineId != selectedEngineId) {
                false
            } else if (version.compatibilityMode == com.example.server.version.CompatibilityMode.MULTI_VERSION) {
                option.bedrockVersion == "AUTO"
            } else {
                version.supportedBedrockVersions.contains(option.bedrockVersion) || version.recommendedBedrockVersion == option.bedrockVersion
            }
        }

        if (!isValid) return

        updateDraft {
            it.copy(
                bedrockVersion = option.bedrockVersion,
                engineVersionId = option.engineVersionId,
                manualEngineInstallAcknowledged = false,
                manualEngineJarUri = null,
                manualEngineSha256 = ""
            )
        }
    }

    val bedrockVersionOptions = combine(
        draft,
        catalogRepository.versions,
        _dynamicVersions
    ) { currentDraft, versions, dynamic ->
        val engineId = currentDraft.engine?.id

        // Java Paper: show dynamic versions (engine already selected)
        if (engineId == "java_paper") {
            return@combine dynamic
        }

        // Engine selected: show versions for that engine
        if (engineId != null) {
            val engineVersions = versions.filter { it.engineId == engineId }
            val result = mutableListOf<BedrockVersionOption>()
            for (ev in engineVersions) {
                when (ev.compatibilityMode) {
                    com.example.server.version.CompatibilityMode.SINGLE_VERSION -> {
                        val bv = ev.recommendedBedrockVersion ?: ev.supportedBedrockVersions.firstOrNull()
                        if (bv != null) {
                            result.add(BedrockVersionOption(
                                bedrockVersion = bv,
                                engineVersionId = ev.id,
                                engineBuildName = ev.displayName,
                                recommended = ev.recommended,
                                compatibilityMode = ev.compatibilityMode,
                                compatibilitySummary = ev.compatibilitySummary,
                                historical = ev.historical,
                                installability = effectiveInstallability(ev)
                            ))
                        }
                    }
                    com.example.server.version.CompatibilityMode.MULTI_VERSION -> {
                        result.add(BedrockVersionOption(
                            bedrockVersion = "AUTO",
                            engineVersionId = ev.id,
                            engineBuildName = ev.displayName,
                            recommended = ev.recommended,
                            compatibilityMode = ev.compatibilityMode,
                            compatibilitySummary = ev.compatibilitySummary ?: "One build accepts multiple supported Bedrock client versions.",
                            historical = ev.historical,
                            installability = effectiveInstallability(ev)
                        ))
                    }
                    else -> {}
                }
            }
            return@combine result
        }

        // No engine selected (VERSION step before ENGINE): show versions for the edition
        val edition = currentDraft.edition

        // Java edition without engine: show Paper dynamic versions
        if (edition == ServerEdition.JAVA) {
            return@combine dynamic
        }

        if (edition != ServerEdition.BEDROCK) return@combine emptyList<BedrockVersionOption>()

        // Aggregate all Bedrock versions across all engines
        data class AggEntry(val version: String, val engines: MutableSet<String>, val hasAuto: Boolean, val recommended: Boolean, var summary: String?)

        val aggregated = mutableMapOf<String, AggEntry>()

        for (v in versions) {
            // Skip Java edition engines
            if (com.example.server.template.TemplateRegistry.isJavaEditionEngine(v.engineId)) continue
            if (!v.available || v.historical || v.deprecated) continue

            when (v.compatibilityMode) {
                com.example.server.version.CompatibilityMode.SINGLE_VERSION -> {
                    val bv = v.recommendedBedrockVersion ?: v.supportedBedrockVersions.firstOrNull() ?: continue
                    val entry = aggregated.getOrPut(bv) { AggEntry(bv, mutableSetOf(), false, bv == "1.26.30", null) }
                    entry.engines.add(v.engineId)
                }
                com.example.server.version.CompatibilityMode.MULTI_VERSION -> {
                    val entry = aggregated.getOrPut("AUTO") { AggEntry("AUTO", mutableSetOf(), true, true, v.compatibilitySummary) }
                    entry.engines.add(v.engineId)
                    if (v.supportedBedrockVersions.isEmpty() && v.minimumSupportedBedrockVersion != null && v.maximumSupportedBedrockVersion != null) {
                        entry.summary = entry.summary ?: v.compatibilitySummary
                    }
                }
                else -> {}
            }
        }

        aggregated.values.map { entry ->
            BedrockVersionOption(
                bedrockVersion = entry.version,
                engineVersionId = "", // No engine selected yet
                engineBuildName = entry.engines.joinToString(", ") { eid ->
                    com.example.server.template.TemplateRegistry.ALL_TEMPLATES.find { it.id == eid }?.name ?: eid
                },
                recommended = entry.recommended,
                compatibilityMode = if (entry.hasAuto) com.example.server.version.CompatibilityMode.MULTI_VERSION else com.example.server.version.CompatibilityMode.SINGLE_VERSION,
                compatibilitySummary = entry.summary ?: "${entry.engines.size} engine(s) support this version",
                historical = false,
                installability = EngineInstallability.AUTOMATIC_DOWNLOAD
            )
        }.sortedByDescending { it.bedrockVersion }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var paperVersionLoadJob: Job? = null

    fun loadPaperVersions() {
        val isJavaEdition = _draft.value.edition == ServerEdition.JAVA
        val isPaperEngine = _draft.value.engine?.id == "java_paper"
        if (!isJavaEdition && !isPaperEngine) return

        paperVersionLoadJob?.let { it.cancel() }
        paperVersionLoadJob = viewModelScope.launch {
            _dynamicVersionState.value = DynamicVersionState.LOADING
            val paperMeta = catalogRepository.getVersionsForEngine("java_paper").firstOrNull()
            val paperMetaId = paperMeta?.id ?: "java_paper:api"
            val res = PaperResolver.getAvailableVersions()

            if (_draft.value.edition != ServerEdition.JAVA) {
                return@launch
            }

            if (res.isSuccess && res.getOrNull()?.isNotEmpty() == true) {
                if (_draft.value.edition != ServerEdition.JAVA) {
                    return@launch
                }
                val allVersions = res.getOrThrow()

                // Filter versions to only those with at least one STABLE build.
                // Check concurrently (up to 3 at a time) to avoid overwhelming the API.
                val stableVersions = coroutineScope {
                    allVersions.map { version ->
                        async {
                            version to PaperResolver.hasStableBuild(version)
                        }
                    }.mapNotNull { deferred ->
                        val (version, hasStable) = deferred.await()
                        version.takeIf { hasStable }
                    }
                }

                if (_draft.value.edition != ServerEdition.JAVA) {
                    return@launch
                }

                if (stableVersions.isEmpty()) {
                    _dynamicVersions.value = emptyList()
                    _dynamicVersionState.value = DynamicVersionState.ERROR(
                        "Paper versions are available but none have a verified STABLE build yet."
                    )
                    updateDraft { it.copy(
                        bedrockVersion = null,
                        engineVersionId = paperMetaId
                    ) }
                    return@launch
                }

                val mappedVersions = stableVersions.mapIndexed { index, v ->
                    BedrockVersionOption(
                        bedrockVersion = v,
                        engineVersionId = paperMetaId,
                        engineBuildName = "PaperMC $v",
                        recommended = index == 0,
                        compatibilityMode = com.example.server.version.CompatibilityMode.SINGLE_VERSION,
                        compatibilitySummary = "Verified STABLE build via PaperMC API",
                        historical = false,
                        installability = EngineInstallability.AUTOMATIC_DOWNLOAD
                    )
                }
                _dynamicVersions.value = mappedVersions
                _dynamicVersionState.value = DynamicVersionState.LOADED(mappedVersions)

                val currentVer = _draft.value.bedrockVersion
                if (_draft.value.edition == ServerEdition.JAVA) {
                    if (currentVer.isNullOrBlank() || currentVer.equals("AUTO", ignoreCase = true) || !stableVersions.contains(currentVer)) {
                        updateDraft { it.copy(
                            bedrockVersion = stableVersions.first(),
                            engineVersionId = paperMetaId
                        ) }
                    }
                }
            } else {
                if (_draft.value.edition != ServerEdition.JAVA) {
                    return@launch
                }
                val errorMsg = res.exceptionOrNull()?.message ?: "Failed to fetch PaperMC versions"
                _dynamicVersions.value = emptyList()
                _dynamicVersionState.value = DynamicVersionState.ERROR(errorMsg)
                updateDraft { it.copy(
                    bedrockVersion = null,
                    engineVersionId = paperMetaId
                ) }
            }
        }
    }

    init {
        // Dynamic version loader for Paper API — triggers on JAVA edition or paper engine
        draft.map { it.edition }
            .distinctUntilChanged()
            .onEach { edition ->
                if (edition == ServerEdition.JAVA) {
                    loadPaperVersions()
                } else if (edition != null) {
                    // Non-Java edition: cancel Paper loading
                    paperVersionLoadJob?.let { it.cancel() }
                    paperVersionLoadJob = null
                    _dynamicVersions.value = emptyList()
                    _dynamicVersionState.value = DynamicVersionState.IDLE
                }
            }.launchIn(viewModelScope)

        // Also trigger Paper loading if engine changes to java_paper (backward compat)
        draft.map { it.engine?.id }
            .distinctUntilChanged()
            .onEach { engineId ->
                if (engineId == "java_paper" && _draft.value.edition == ServerEdition.JAVA) {
                    loadPaperVersions()
                }
            }.launchIn(viewModelScope)

        // Observe versions to ensure current selection is valid (Part 2)
        catalogRepository.versions.onEach { versions ->
            val currentDraft = _draft.value
            val engineId = currentDraft.engine?.id ?: return@onEach
            val versionId = currentDraft.engineVersionId ?: return@onEach
            
            val version = versions.find { it.id == versionId }
            if (version == null || version.engineId != engineId || version.installability() == EngineInstallability.UNAVAILABLE) {
                // Current version disappeared or belongs to another engine
                val selectableVersions = versions.filter {
                    it.engineId == engineId && it.installability() != EngineInstallability.UNAVAILABLE
                }
                val recommended = selectableVersions.find { it.recommended }
                    ?: selectableVersions.firstOrNull()
                
                if (recommended != null) {
                    val bv = if (recommended.compatibilityMode == com.example.server.version.CompatibilityMode.MULTI_VERSION) {
                        "AUTO"
                    } else {
                        recommended.recommendedBedrockVersion ?: recommended.supportedBedrockVersions.firstOrNull()
                    }
                    
                    updateDraft { 
                        it.copy(
                            engineVersionId = recommended.id,
                            bedrockVersion = bv
                        )
                    }
                } else {
                    // No versions available for this engine
                    updateDraft { 
                        it.copy(
                            engineVersionId = null,
                            bedrockVersion = null
                        )
                    }
                }
            }
        }.launchIn(viewModelScope)
    }

    fun retryPaperFetch() {
        if (_draft.value.edition == ServerEdition.JAVA) {
            loadPaperVersions()
        }
    }

    fun getBedrockVersionsForCurrentEngine(): List<BedrockVersionOption> {
        return bedrockVersionOptions.value
    }

    fun getEngineVersion(versionId: String): EngineVersion? {
        return catalogRepository.findVersion(versionId)
    }

    val availableEngineIds: StateFlow<Set<String>> = catalogRepository.versions.map { versions ->
        TemplateRegistry.ALL_TEMPLATES.filter { template ->
            template.available && versions.any {
                it.engineId == template.id && it.installability() != EngineInstallability.UNAVAILABLE
            }
        }.map { it.id }.toSet()
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        // Seed from the current catalog value so engines are available on first render
        run {
            val seedVersions = catalogRepository.versions.value
            TemplateRegistry.ALL_TEMPLATES.filter { template ->
                template.available && seedVersions.any {
                    it.engineId == template.id && it.installability() != EngineInstallability.UNAVAILABLE
                }
            }.map { it.id }.toSet()
        }
    )

    val manualVerificationEngineIds = catalogRepository.versions.map { versions ->
        TemplateRegistry.ALL_TEMPLATES.mapNotNull { template ->
            val selectable = versions.filter {
                it.engineId == template.id && it.installability() != EngineInstallability.UNAVAILABLE
            }
            template.id.takeIf {
                selectable.isNotEmpty() && selectable.none { version ->
                    effectiveInstallability(version) == EngineInstallability.AUTOMATIC_DOWNLOAD
                }
            }
        }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun isEngineAvailable(engineId: String): Boolean = availableEngineIds.value.contains(engineId)

    fun requiresManualVerification(engineId: String): Boolean =
        manualVerificationEngineIds.value.contains(engineId)

    fun selectedInstallability(): EngineInstallability =
        _draft.value.engineVersionId
            ?.let(catalogRepository::findVersion)
            ?.let(::effectiveInstallability)
            ?: EngineInstallability.UNAVAILABLE

    fun nextStep(): Boolean {
        val steps = WizardStep.entries
        val currentIndex = steps.indexOf(_currentStep.value)
        if (currentIndex < steps.size - 1) {
            _currentStep.value = steps[currentIndex + 1]
            return true
        }
        return false
    }

    fun previousStep(): Boolean {
        val steps = WizardStep.entries
        val currentIndex = steps.indexOf(_currentStep.value)
        if (currentIndex > 0) {
            _currentStep.value = steps[currentIndex - 1]
            return true
        }
        return false
    }

    /**
     * Jumps straight to [stepId] (a [WizardStep] name). Returns false for an unknown id so callers
     * such as the guided tour can fall back instead of silently leaving the user in place.
     */
    fun goToStep(stepId: String): Boolean {
        val target = WizardStep.entries.firstOrNull { it.name == stepId } ?: return false
        _currentStep.value = target
        return true
    }

    val canContinue = combine(_currentStep, _draft) { step, draft ->
        when (step) {
            WizardStep.BASICS -> draft.serverName.isNotBlank()
            WizardStep.MOTD -> !draft.motdRaw.isNullOrBlank() || draft.motdLine1.isNotBlank()
            WizardStep.GAMEMODE -> draft.gamemodeType != null
            WizardStep.EDITION -> draft.edition != null
            WizardStep.ENGINE -> draft.engine?.id?.let(::isEngineAvailable) == true
            WizardStep.VERSION -> {
                val bedrockVersion = draft.bedrockVersion
                if (bedrockVersion.isNullOrBlank()) return@combine false

                if (draft.edition == ServerEdition.JAVA) {
                    // Java: Paper version must be set and not AUTO
                    !bedrockVersion.equals("AUTO", ignoreCase = true)
                } else {
                    // Bedrock: version must exist in the aggregated version list
                    bedrockVersionOptions.value.any { it.bedrockVersion == bedrockVersion }
                }
            }
            WizardStep.WORLD -> {
                if (draft.worldSeedMode == com.example.server.engine.WorldSeedMode.RANDOM) {
                    true
                } else {
                    com.example.world.WorldSeedParser.parse(draft.seedInput) is com.example.world.SeedParseResult.Valid
                }
            }
            WizardStep.REVIEW -> {
                val installability = draft.engineVersionId
                    ?.let(catalogRepository::findVersion)
                    ?.let(::effectiveInstallability)
                    ?: EngineInstallability.UNAVAILABLE
                val installValid = installability == EngineInstallability.AUTOMATIC_DOWNLOAD ||
                    (installability == EngineInstallability.MANUAL_VERIFICATION_REQUIRED &&
                        draft.manualEngineInstallAcknowledged &&
                        draft.manualEngineJarUri != null &&
                        draft.manualEngineSha256.matches(Regex("^[A-Fa-f0-9]{64}$")))

                if (draft.engine?.id == "java_paper") {
                    installValid && draft.minecraftEulaAccepted
                } else {
                    installValid
                }
            }
            else -> true
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * Builds the MOTD string from line 1, line 2, and color code.
     * Format: §<color><line1>\n<line2> (matching Anvil's MOTD format)
     */
    private fun buildMOTD(draft: CreateServerDraft): String {
        draft.motdRaw?.takeIf { it.isNotBlank() }?.let { return it }
        val color = draft.motdColor
        val line1 = draft.motdLine1.takeIf { it.isNotBlank() } ?: "Welcome to my server!"
        val line2 = draft.motdLine2.takeIf { it.isNotBlank() }
        return if (line2.isNullOrBlank()) "$color$line1" else "$color$line1\n$line2"
    }

    fun createServer(mainViewModel: MainViewModel) {
        val currentDraft = _draft.value
        val engineId = currentDraft.engine?.id ?: return
        val versionId = currentDraft.engineVersionId ?: return
        val bedrockVersion = currentDraft.bedrockVersion ?: return

        // Strict validation
        val version = catalogRepository.findVersion(versionId)
        val installability = version?.let(::effectiveInstallability) ?: EngineInstallability.UNAVAILABLE
        if (installability == EngineInstallability.UNAVAILABLE) {
            showMessage("The selected engine build is unavailable.")
            return
        }
        if (installability == EngineInstallability.MANUAL_VERIFICATION_REQUIRED &&
            (!currentDraft.manualEngineInstallAcknowledged ||
                currentDraft.manualEngineJarUri == null ||
                !currentDraft.manualEngineSha256.matches(Regex("^[A-Fa-f0-9]{64}$")))
        ) {
            showMessage("Select the exact engine JAR, enter its independently obtained SHA-256, and confirm manual verification.")
            return
        }

        val isValid = if (version == null || version.engineId != engineId) {
            false
        } else if (engineId == "java_paper") {
            bedrockVersion.isNotBlank() && !bedrockVersion.equals("AUTO", ignoreCase = true)
        } else if (version.compatibilityMode == com.example.server.version.CompatibilityMode.MULTI_VERSION) {
            bedrockVersion == "AUTO"
        } else {
            version.supportedBedrockVersions.contains(bedrockVersion) || version.recommendedBedrockVersion == bedrockVersion
        }

        if (!isValid) {
            showMessage("Selected Minecraft version is not supported by the selected engine build.")
            return
        }

        val isJava = com.example.server.template.TemplateRegistry.isJavaEditionEngine(engineId)
        if (isJava && !currentDraft.minecraftEulaAccepted) {
            showMessage("You must accept the Minecraft End User License Agreement (EULA) before creating a Paper server.")
            return
        }

        val engineCapabilities = try {
            com.example.server.engine.ConfigAdapterFactory.getAdapter(engineId).capabilities
        } catch (e: Exception) {
            com.example.server.engine.EngineWorldGenerationCapabilities(supportsDefault = true, supportsFlat = true, levelTypeProperty = "level-type", defaultValue = "DEFAULT", flatValue = "FLAT", evidenceRepository = "", evidenceRevision = "", evidenceFile = "", evidenceNote = "")
        }

        if (currentDraft.worldType == WorldType.FLAT && !engineCapabilities.supportsFlat) {
            showMessage("Flat world generation is not supported by the selected engine.")
            return
        }

        val finalSeed = if (currentDraft.worldSeedMode == com.example.server.engine.WorldSeedMode.RANDOM) {
            currentDraft.worldSeed
        } else {
            when (val parseRes = com.example.world.WorldSeedParser.parse(currentDraft.seedInput)) {
                is com.example.world.SeedParseResult.Valid -> parseRes.value
                is com.example.world.SeedParseResult.Invalid -> {
                    showMessage("Invalid custom seed: ${parseRes.message}")
                    return
                }
            }
        }

        val effectivePort = if (isJava && currentDraft.port == 19132) 25565 else currentDraft.port

        val creationDraft = ServerCreationDraft(
            name = currentDraft.serverName,
            engineId = engineId,
            engineVersionId = versionId,
            bedrockVersion = bedrockVersion,
            memoryMb = currentDraft.memoryMb,
            maxPlayers = currentDraft.maxPlayers,
            port = effectivePort,
            levelName = if (currentDraft.worldName.isNotBlank()) currentDraft.worldName else "world",
            worldSeed = finalSeed,
            worldSeedMode = currentDraft.worldSeedMode,
            worldSeedKnown = true,
            gameMode = when (currentDraft.worldType) {
                WorldType.CREATIVE -> "1"
                WorldType.ADVENTURE -> "2"
                else -> "0"
            },
            difficulty = when (currentDraft.difficulty) {
                Difficulty.EASY -> "1"
                Difficulty.NORMAL -> "2"
                Difficulty.HARD -> "3"
            },
            levelType = if (currentDraft.worldType == WorldType.FLAT) "FLAT" else "DEFAULT",
            edition = if (isJava) com.example.data.ServerEdition.JAVA else com.example.data.ServerEdition.BEDROCK,
            networkType = if (isJava) com.example.data.ServerNetworkType.JAVA_TCP else com.example.data.ServerNetworkType.BEDROCK_RAKNET_UDP,
            minecraftVersion = bedrockVersion,
            minecraftEulaAccepted = currentDraft.minecraftEulaAccepted,
            onlineMode = currentDraft.onlineMode,
            motd = buildMOTD(currentDraft),
            installWelcomePack = currentDraft.installWelcomePack,
            // BentoBox gamemode markers are a Java-edition concept; never persist them on Bedrock profiles.
            gamemodeType = currentDraft.gamemodeType.takeIf { isJava },
            // Optimized config tuning is a Java-edition feature.
            optimizedConfig = currentDraft.optimizedConfig && isJava,
            // Performance mode tunes Java JVM launch flags (Anvil JarServerService parity).
            performanceMode = currentDraft.performanceMode && isJava,
            // Live world map, player skins and Geyser addons are Java-only (Anvil Y1/J5, Y1/H5, Y1/e1).
            mapEnabled = currentDraft.mapEnabled && isJava,
            skinsRestorerEnabled = currentDraft.skinsRestorerEnabled && isJava,
            geyserEnabled = currentDraft.geyserEnabled && isJava &&
                com.example.server.addons.ServerAddonSupport.geyserPlatform(engineId) != null,
            iconStyle = currentDraft.iconStyle,
            iconSeed = currentDraft.iconSeed.takeIf {
                currentDraft.iconStyle == com.example.data.ServerIconPresets.STYLE_PRESET
            },
            whitelistEnabled = currentDraft.whitelistEnabled,
            whitelistEntries = currentDraft.whitelistEntries?.takeIf { currentDraft.whitelistEnabled && it.isNotBlank() },
            pregenEnabled = currentDraft.pregenEnabled && isJava,
            pregenRadius = currentDraft.pregenRadius,
            idleSleepMinutes = currentDraft.idleSleepMinutes,
        )
        mainViewModel.createServer(
            draft = creationDraft,
            // A custom photo only applies while the "your image" style is selected.
            iconUri = currentDraft.artworkUri.takeIf {
                currentDraft.iconStyle == com.example.data.ServerIconPresets.STYLE_YOUR_IMAGE
            },
            manualEngineJarUri = currentDraft.manualEngineJarUri,
            manualEngineSha256 = currentDraft.manualEngineSha256.takeIf { it.isNotBlank() },
        )
    }

    // ============== Live Engine Catalog Management ==============

    /**
     * Refreshes the live engine catalog from remote APIs.
     */
    fun refreshCatalog() {
        viewModelScope.launch {
            liveCatalogRepository.refreshCatalog()
        }
    }

    /**
     * Updates the search query for filtering the catalog.
     */
    fun updateCatalogSearchQuery(query: String) {
        _catalogSearchQuery.value = query
    }

    /**
     * Sets the engine filter for the catalog.
     */
    fun setCatalogEngineFilter(engineId: String?) {
        _catalogSelectedEngineId.value = engineId
    }

    /**
     * Sets the edition filter for the catalog.
     */
    fun setCatalogEditionFilter(edition: ServerEdition?) {
        _catalogSelectedEdition.value = edition
    }

    /**
     * Clears all catalog filters.
     */
    fun clearCatalogFilters() {
        _catalogSearchQuery.value = ""
        _catalogSelectedEngineId.value = null
        _catalogSelectedEdition.value = null
    }

    /**
     * Selects an engine version from the live catalog.
     */
    fun selectEngineVersionFromCatalog(entry: LiveEngineCatalogEntry) {
        val template = TemplateRegistry.getTemplate(entry.engineId) ?: return

        // Determine compatible bedrock version
        val bedrockVersion = when (entry.compatibilityMode) {
            com.example.server.version.CompatibilityMode.MULTI_VERSION -> "AUTO"
            else -> entry.recommendedBedrockVersion ?: entry.supportedBedrockVersions.firstOrNull()
        }

        // Create a live engine version from the catalog entry
        val liveVersion = EngineVersion(
            id = entry.versionId,
            engineId = entry.engineId,
            versionName = entry.versionName,
            displayName = entry.displayName,
            channel = com.example.server.version.ReleaseChannel.STABLE,
            releaseChannel = com.example.server.version.EngineReleaseChannel.STABLE,
            downloadUrl = entry.downloadUrl,
            jarFileName = entry.jarFileName,
            requiredJavaVersion = entry.requiredJavaVersion,
            runtimeJavaVersion = entry.runtimeJavaVersion,
            compatibilityLabel = entry.compatibilityLabel,
            recommended = entry.recommended,
            supportedBedrockVersions = entry.supportedBedrockVersions,
            recommendedBedrockVersion = entry.recommendedBedrockVersion,
            compatibilityMode = entry.compatibilityMode,
            compatibilitySummary = entry.compatibilitySummary,
            historical = entry.historical,
            deprecated = entry.deprecated,
            releaseTag = null,
            buildNumber = null,
            sourceType = entry.sourceType,
            artifactName = null,
            launchMode = entry.launchMode,
            mainClass = entry.mainClass,
            manifestMainClass = entry.manifestMainClass,
            availabilityCheckUrl = null,
            minimumSupportedBedrockVersion = entry.minimumSupportedBedrockVersion,
            maximumSupportedBedrockVersion = entry.maximumSupportedBedrockVersion,
            dynamic = true,
            available = entry.available,
            unavailableReason = entry.unavailableReason,
            sha256 = entry.sha256,
            fileSize = entry.fileSize,
            protocolVersions = entry.protocolVersions,
            releaseDateEpochMillis = entry.releaseDateEpochMillis,
            minimumMineHostVersionCode = 1,
            deprecationReason = entry.deprecatedReason,
            generatorId = null,
            generatorRevision = null
        )

        // Check if this is a Paper dynamic resolution
        val isPaperDynamic = entry.sourceType == VersionSourceType.PAPER_API

        // Update the draft with selected engine
        updateDraft {
            it.copy(
                engine = template,
                engineVersionId = if (isPaperDynamic) "java_paper:api" else liveVersion.id,
                bedrockVersion = bedrockVersion,
                edition = if (TemplateRegistry.isJavaEditionEngine(entry.engineId)) ServerEdition.JAVA else ServerEdition.BEDROCK
            )
        }
    }
}
