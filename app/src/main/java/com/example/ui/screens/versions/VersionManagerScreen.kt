package com.example.ui.screens.versions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.R
import com.example.server.ServerStatus
import com.example.server.template.ServerTemplate
import com.example.server.updates.DetectedEngineRelease
import com.example.server.updates.ReleaseVerificationStatus
import com.example.server.version.EngineVersion
import com.example.ui.components.AnvilBannerCard
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChangeJarWarningSheet
import com.example.ui.components.AnvilConfirmDialog
import com.example.ui.components.AnvilDialog
import com.example.ui.components.AnvilIconButton
import com.example.ui.components.AnvilIconContainer
import com.example.ui.components.AnvilServerJarUpdateSheet
import com.example.ui.components.AnvilSkeleton
import com.example.ui.components.AnvilTextInput
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Version manager using the recovered Anvil build selector styling (bg_version_button_normal /
 * bg_version_button_selected 14dp radius cards with 1dp/2dp accent selection stroke,
 * dialog_mc_version_picker / skeleton_version_grid / skeleton_version_row) over MineHost's real
 * catalogue, downgrade warning, manual SHA verification, discovery and installer flows.
 */
@Composable
fun VersionManagerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    serverId: String? = null,
) {
    val colors = AnvilThemeTokens.colors
    val active by viewModel.activeTemplate.collectAsStateWithLifecycle()
    val activeVersion by viewModel.activeEngineVersion.collectAsStateWithLifecycle()
    val selectedServerId by viewModel.selectedServerId.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val runtimeStates by viewModel.runtimeStates.collectAsStateWithLifecycle()
    val isChecking by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()
    val detectionError by viewModel.updatesCheckError.collectAsStateWithLifecycle()
    val detectedReleases by viewModel.detectedReleases.collectAsStateWithLifecycle()
    val operationInProgress by viewModel.operationInProgress.collectAsStateWithLifecycle()

    val ownerId = serverId ?: selectedServerId
    val status = ownerId?.let { runtimeStates[it]?.status } ?: ServerStatus.STOPPED
    val profile = profiles.firstOrNull { it.id == ownerId }
    LaunchedEffect(ownerId) {
        if (serverId != null) ownerId?.let { viewModel.selectServer(it) }
    }

    val context = LocalContext.current
    val versionCatalog = (context.applicationContext as? MineHostApplication)?.catalogRepository

    var showDowngradeWarning by remember { mutableStateOf<EngineVersion?>(null) }
    var pendingChangeJarVersion by remember { mutableStateOf<EngineVersion?>(null) }
    var pendingUpdateVersion by remember { mutableStateOf<EngineVersion?>(null) }
    var manualVerificationVersion by remember { mutableStateOf<EngineVersion?>(null) }
    var manualChecksum by remember { mutableStateOf("") }

    val manualJarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val version = manualVerificationVersion
        if (uri != null && version != null) {
            viewModel.importManuallyVerifiedEngineJar(
                uri = uri,
                targetVersionId = version.id,
                expectedSha256 = manualChecksum,
                serverId = ownerId,
            )
        }
        manualVerificationVersion = null
        manualChecksum = ""
    }

    val beginVersionInstall: (EngineVersion, Boolean) -> Unit = { version, confirmUpdate ->
        if (!VersionPresentation.requiresManualSha(version.sha256)) {
            if (
                confirmUpdate &&
                ownerId != null &&
                !VersionPresentation.isDowngrade(activeVersion, version)
            ) {
                pendingUpdateVersion = version
            } else {
                viewModel.setEngineVersion(version, ownerId)
            }
        } else if (ownerId != null) {
            pendingChangeJarVersion = version
        } else {
            manualChecksum = ""
            manualVerificationVersion = version
        }
    }

    val onSelectBuild: (EngineVersion) -> Unit = { version ->
        if (!VersionPresentation.canSwitch(status)) {
            viewModel.showMessage(VersionPresentation.STOPPED_REQUIRED)
        } else if (VersionPresentation.isDowngrade(activeVersion, version)) {
            showDowngradeWarning = version
        } else {
            beginVersionInstall(version, true)
        }
    }

    // Removed automatic refresh on opening to respect cooldown and single-flight rules (Part 3)
    val builds = remember(active.id, active.available, versionCatalog) {
        if (active.available && versionCatalog != null) {
            versionCatalog.getVersionsForEngine(active.id).filter { it.available }
        } else {
            emptyList()
        }
    }
    val buildRows = remember(builds) {
        builds.sortedByDescending { it.recommended }.chunked(2)
    }

    showDowngradeWarning?.let { version ->
        AnvilConfirmDialog(
            title = VersionPresentation.DOWNGRADE_TITLE,
            message = VersionPresentation.DOWNGRADE_MESSAGE,
            confirmLabel = VersionPresentation.DOWNGRADE_CONFIRM,
            onConfirm = {
                showDowngradeWarning = null
                beginVersionInstall(version, false)
            },
            onDismiss = { showDowngradeWarning = null },
            iconRes = R.drawable.anvil_ic_warning,
            danger = true,
        )
    }

    pendingChangeJarVersion?.let { version ->
        AnvilChangeJarWarningSheet(
            onSelectJar = {
                pendingChangeJarVersion = null
                manualChecksum = ""
                manualVerificationVersion = version
            },
            onDismissRequest = { pendingChangeJarVersion = null },
        )
    }

    pendingUpdateVersion?.let { version ->
        AnvilServerJarUpdateSheet(
            versionName = version.versionName,
            riskBody = JarDialogPresentation.updateRiskBody(version.engineId),
            onConfirm = {
                pendingUpdateVersion = null
                viewModel.setEngineVersion(version, ownerId)
            },
            onDismissRequest = { pendingUpdateVersion = null },
        )
    }

    manualVerificationVersion?.let { version ->
        AnvilDialog(
            title = VersionPresentation.MANUAL_TITLE,
            onDismissRequest = {
                manualVerificationVersion = null
                manualChecksum = ""
            },
            confirmLabel = VersionPresentation.MANUAL_CONFIRM,
            onConfirm = {
                manualJarLauncher.launch(
                    arrayOf(
                        "application/java-archive",
                        "application/x-java-archive",
                        "application/octet-stream",
                    )
                )
            },
            message = VersionPresentation.manualDescription(version),
            dismissLabel = "Cancel",
            onDismiss = {
                manualVerificationVersion = null
                manualChecksum = ""
            },
            confirmEnabled = !VersionPresentation.requiresManualSha(manualChecksum),
        ) {
            AnvilTextInput(
                value = manualChecksum,
                onValueChange = { value ->
                    manualChecksum = value.filter { it.isLetterOrDigit() }.take(64)
                },
                label = "Publisher SHA-256",
                placeholder = "64 hexadecimal characters",
                singleLine = true,
                isError = manualChecksum.isNotEmpty() && VersionPresentation.requiresManualSha(manualChecksum),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${manualChecksum.length}/64 hexadecimal characters",
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        AnvilTopBar(
            title = VersionPresentation.TITLE,
            subtitle = profile?.name ?: active.name,
            onBack = onBack,
            actions = {
                if (isChecking) {
                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent,
                        )
                    }
                } else {
                    AnvilIconButton(
                        iconRes = R.drawable.anvil_ic_refresh,
                        contentDescription = "Refresh engine builds",
                        onClick = { viewModel.refreshEngineVersions() },
                        enabled = !isChecking && !operationInProgress,
                        size = 40.dp,
                        corner = 12.dp,
                        iconSize = 18.dp,
                    )
                }
            },
        )
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.border))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "active_engine") {
                ActiveEngineCard(
                    active = active,
                    activeVersion = activeVersion,
                )
            }

            item(key = "builds_header") {
                Text(
                    text = VersionPresentation.AVAILABLE_BUILDS_LABEL,
                    style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                )
            }

            if (!VersionPresentation.canSwitch(status)) {
                item(key = "running_banner") {
                    AnvilBannerCard(
                        iconRes = R.drawable.anvil_ic_warning,
                        title = "Server is not stopped",
                        subtitle = VersionPresentation.STOPPED_REQUIRED,
                        iconContainerColor = colors.setupOrangeTint,
                        iconTint = colors.warn,
                    )
                }
            }

            when {
                !active.available -> {
                    item(key = "engine_unavailable") {
                        AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                            Text(
                                text = active.unavailableReason
                                    ?: "This engine is not available in the version catalogue.",
                                style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                                color = colors.secondaryText,
                            )
                        }
                    }
                }
                builds.isEmpty() -> {
                    item(key = "no_builds") {
                        AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                            Text(
                                text = "No verified builds found for this engine.",
                                style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                                color = colors.secondaryText,
                            )
                        }
                    }
                }
                else -> {
                    items(count = buildRows.size) { index ->
                        val row = buildRows[index]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { version ->
                                BuildCell(
                                    version = version,
                                    selected = version.id == activeVersion?.id,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelectBuild(version) },
                                )
                            }
                            if (row.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item(key = "builds_note") {
                Text(
                    text = "Switching builds requires the server to be stopped. Historical builds may not support all plugins. Builds marked \"Manual SHA\" require the exact publisher JAR and an independently obtained SHA-256 before installation.",
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }

            item(key = "discovery_header") {
                Text(
                    text = VersionPresentation.DISCOVERY_LABEL,
                    style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                )
            }

            item(key = "discovery_hint") {
                Text(
                    text = "Automatically discovered builds from official sources. Verification is required before they appear in the Minecraft version selector.",
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }

            if (detectionError != null) {
                item(key = "detection_error") {
                    AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AnvilIconContainer(
                                iconRes = R.drawable.anvil_ic_error,
                                size = 30.dp,
                                corner = 10.dp,
                                iconSize = 16.dp,
                                containerColor = colors.setupRedTint,
                                tint = colors.danger,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = detectionError.orEmpty(),
                                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                                color = colors.danger,
                            )
                        }
                    }
                }
            }

            when {
                isChecking && detectedReleases.isEmpty() -> {
                    items(count = 3) { DiscoverySkeletonCard() }
                }
                detectedReleases.isEmpty() -> {
                    item(key = "no_releases") {
                        AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                            Text(
                                text = if (isChecking) {
                                    "Checking for new builds..."
                                } else {
                                    "No new builds discovered yet. Use the refresh icon to scan official sources."
                                },
                                style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                                color = colors.secondaryText,
                            )
                        }
                    }
                }
                else -> {
                    items(count = detectedReleases.size) { index ->
                        val release = detectedReleases[index]
                        DetectedReleaseCard(
                            release = release,
                            onVerify = { viewModel.verifyRelease(release) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveEngineCard(
    active: ServerTemplate,
    activeVersion: EngineVersion?,
) {
    val colors = AnvilThemeTokens.colors
    AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnvilIconContainer(
                iconRes = R.drawable.anvil_ic_bolt,
                size = 48.dp,
                corner = 14.dp,
                iconSize = 24.dp,
                containerColor = colors.setupOrangeTint,
                tint = colors.setupOrange,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ACTIVE PROFILE ENGINE",
                    style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = active.name,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp),
                    color = colors.contrast,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                if (activeVersion != null) {
                    Text(
                        text = activeVersion.displayName,
                        style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                        color = colors.primaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = VersionPresentation.bedrockSupportLabel(activeVersion),
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                        color = colors.secondaryText,
                    )
                } else {
                    Text(
                        text = "No active engine build recorded for this server.",
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }
        if (activeVersion != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VersionPresentation.badges(activeVersion).forEach { badge ->
                    MetaBadge(text = badge, tint = badgeTint(badge, colors))
                }
            }
        }
    }
}

private fun badgeTint(badge: String, colors: com.example.ui.theme.AnvilColors): Color = when (badge) {
    "Recommended" -> colors.accent
    "Historical" -> colors.warn
    "Deprecated" -> colors.danger
    "Manual SHA required" -> colors.warn
    else -> colors.secondaryText
}

@Composable
private fun MetaBadge(
    text: String,
    tint: Color,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(colors.cardTinted)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = AnvilTextStyles.BodySmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun BuildCell(
    version: EngineVersion,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.highlightTint else colors.card)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = shape,
            )
            .clickable(enabled = !selected, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = version.versionName,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = if (selected) colors.accent else colors.contrast,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_check),
                    contentDescription = "Active build",
                    modifier = Modifier.size(16.dp),
                    tint = colors.accent,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = VersionPresentation.bedrockSupportLabel(version),
            style = AnvilTextStyles.BodySmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = colors.secondaryText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = VersionPresentation.cellMeta(version),
            style = AnvilTextStyles.BodySmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = if (selected) colors.accent else colors.secondaryText,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Active",
                style = AnvilTextStyles.SectionLabel.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
                color = colors.accent,
            )
        }
    }
}

@Composable
private fun DetectedReleaseCard(
    release: DetectedEngineRelease,
    onVerify: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val statusColor = releaseStatusColor(release.verificationStatus, colors)
    AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(colors.cardTinted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(releaseStatusIcon(release.verificationStatus)),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = statusColor,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = release.releaseName,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = colors.contrast,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (release.prerelease) {
                        Spacer(Modifier.width(6.dp))
                        MetaBadge(text = "Prerelease", tint = colors.warn)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = VersionPresentation.releaseArtifactLabel(release),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = VersionPresentation.releaseStatusText(release.verificationStatus),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                            color = statusColor,
                        )
                        val verificationMessage = release.verificationMessage
                        if (!verificationMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = verificationMessage,
                                style = AnvilTextStyles.BodySmall.copy(fontSize = 10.sp),
                                color = colors.secondaryText,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = VersionPresentation.releaseDateLabel(release),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 10.sp),
                            color = colors.secondaryText,
                        )
                    }
                    when (release.verificationStatus) {
                        ReleaseVerificationStatus.DETECTED -> {
                            Spacer(Modifier.width(8.dp))
                            CompactPillButton(
                                label = "Verify",
                                tint = colors.accent,
                                onClick = onVerify,
                            )
                        }
                        ReleaseVerificationStatus.FAILED -> {
                            Spacer(Modifier.width(8.dp))
                            CompactPillButton(
                                label = "Retry",
                                tint = colors.danger,
                                onClick = onVerify,
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPillButton(
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(colors.highlightTint)
            .border(1.dp, tint, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun DiscoverySkeletonCard() {
    AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            AnvilSkeleton(modifier = Modifier.size(38.dp), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                AnvilSkeleton(modifier = Modifier.fillMaxWidth(0.65f).height(13.dp))
                Spacer(Modifier.height(8.dp))
                AnvilSkeleton(modifier = Modifier.fillMaxWidth(0.5f).height(10.dp))
                Spacer(Modifier.height(10.dp))
                AnvilSkeleton(modifier = Modifier.fillMaxWidth().height(10.dp))
                Spacer(Modifier.height(6.dp))
                AnvilSkeleton(modifier = Modifier.fillMaxWidth(0.7f).height(10.dp))
            }
        }
    }
}

private fun releaseStatusIcon(status: ReleaseVerificationStatus): Int = when (status) {
    ReleaseVerificationStatus.DETECTED -> R.drawable.anvil_ic_info
    ReleaseVerificationStatus.VERIFYING -> R.drawable.anvil_ic_clock
    ReleaseVerificationStatus.VERIFIED -> R.drawable.anvil_ic_check_circle
    ReleaseVerificationStatus.UNSUPPORTED -> R.drawable.anvil_ic_warning
    ReleaseVerificationStatus.FAILED -> R.drawable.anvil_ic_error
}

private fun releaseStatusColor(
    status: ReleaseVerificationStatus,
    colors: com.example.ui.theme.AnvilColors,
): Color = when (status) {
    ReleaseVerificationStatus.VERIFIED -> colors.accent
    ReleaseVerificationStatus.UNSUPPORTED -> colors.warn
    ReleaseVerificationStatus.FAILED -> colors.danger
    ReleaseVerificationStatus.VERIFYING -> colors.secondaryText
    ReleaseVerificationStatus.DETECTED -> colors.secondaryText
}
