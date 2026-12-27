package com.example.ui.screens.transfer

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.R
import com.example.transfer.DiscoveredTransfer
import com.example.transfer.PhoneTransferManager
import com.example.transfer.PhoneTransferReceiveState
import com.example.transfer.PhoneTransferSendState
import com.example.ui.components.AnvilConfirmDialog
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilTextInputDialog
import com.example.ui.components.AnvilTopBar
import com.example.ui.components.ConfettiView
import com.example.ui.components.HaloFrameLayout
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Anvil MC phone-to-phone transfer parity screen (fragment_phone_transfer.xml,
 * item_transfer_stat.xml, PhoneTransferAnimView, PhoneTransferFragment.smali).
 *
 * Wiring stays the real [PhoneTransferManager]: NSD advertising/discovery, one-time pairing
 * code, verified archive streaming, and local profile import. Role comes from the route:
 * a serverId opens SEND, no serverId opens RECEIVE, matching the recovered fragment bundle
 * contract. Recovered UI gaps are limited to protocol differences documented in the tracker
 * (receiver discovers senders in MineHost; no selective mods/plugins copy prompt exists).
 */
@Composable
fun PhoneTransferScreen(
    viewModel: MainViewModel,
    serverId: String? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as MineHostApplication
    val colors = AnvilThemeTokens.colors
    val scope = rememberCoroutineScope()
    val manager = remember(app) {
        PhoneTransferManager(
            context = app,
            profileRepository = app.profileRepository,
            scope = scope,
        )
    }
    DisposableEffect(manager) {
        onDispose { manager.close() }
    }

    val role = if (serverId.isNullOrBlank()) TransferRole.RECEIVE else TransferRole.SEND
    val sendState by manager.sendState.collectAsState()
    val receiveState by manager.receiveState.collectAsState()
    val devices by manager.devices.collectAsState()

    var sendPeerName by remember { mutableStateOf<String?>(null) }
    var pendingDevice by remember { mutableStateOf<DiscoveredTransfer?>(null) }
    var stopConfirmAction by remember { mutableStateOf<TransferAction?>(null) }
    var removeConfirm by remember { mutableStateOf(false) }
    var confettiOn by remember { mutableStateOf(false) }

    LaunchedEffect(role, serverId) {
        if (role == TransferRole.SEND) {
            serverId?.let(manager::startSend)
        } else {
            manager.startDiscovery()
        }
    }
    LaunchedEffect(sendState) {
        when (val state = sendState) {
            is PhoneTransferSendState.Packaging,
            is PhoneTransferSendState.Waiting -> sendPeerName = null
            is PhoneTransferSendState.Connected -> sendPeerName = state.deviceName
            else -> Unit
        }
    }

    val presentation = if (role == TransferRole.SEND) {
        PhoneTransferPresentation.forSend(sendState, sendPeerName)
    } else {
        PhoneTransferPresentation.forReceive(
            state = receiveState,
            deviceNames = devices.map { it.displayName },
        )
    }

    LaunchedEffect(presentation.showConfetti) {
        confettiOn = presentation.showConfetti
    }

    val progressKey: String?
    val doneBytes: Long
    val totalBytes: Long
    when {
        role == TransferRole.SEND && sendState is PhoneTransferSendState.Packaging -> {
            val state = sendState as PhoneTransferSendState.Packaging
            progressKey = "send-pack:${state.serverName}"
            doneBytes = 0L
            totalBytes = 0L
        }
        role == TransferRole.SEND && sendState is PhoneTransferSendState.Sending -> {
            val state = sendState as PhoneTransferSendState.Sending
            progressKey = "send:${state.serverName}"
            doneBytes = state.sentBytes
            totalBytes = state.totalBytes
        }
        role == TransferRole.RECEIVE && receiveState is PhoneTransferReceiveState.Receiving -> {
            val state = receiveState as PhoneTransferReceiveState.Receiving
            progressKey = "recv:${state.serverName}"
            doneBytes = state.receivedBytes
            totalBytes = state.totalBytes
        }
        role == TransferRole.RECEIVE && receiveState is PhoneTransferReceiveState.Importing -> {
            val state = receiveState as PhoneTransferReceiveState.Importing
            progressKey = "restore:${state.serverName}"
            doneBytes = 0L
            totalBytes = 0L
        }
        else -> {
            progressKey = null
            doneBytes = 0L
            totalBytes = 0L
        }
    }

    val meter = remember(role) { TransferMeter() }
    val lastProgressKey = remember(role) { arrayOfNulls<String>(1) }
    var snapshot by remember(role) { mutableStateOf<TransferProgressSnapshot?>(null) }
    LaunchedEffect(progressKey, doneBytes, totalBytes) {
        if (progressKey == null) {
            meter.reset()
            lastProgressKey[0] = null
            snapshot = null
        } else {
            if (lastProgressKey[0] != progressKey) {
                meter.reset()
                lastProgressKey[0] = progressKey
            }
            snapshot = meter.record(System.currentTimeMillis(), doneBytes, totalBytes)
        }
    }

    val formatBytes: (Long) -> String = remember(context) {
        { bytes -> Formatter.formatShortFileSize(context, bytes) }
    }

    fun performCancel(action: TransferAction?) {
        when (action) {
            TransferAction.CANCEL_SEND, TransferAction.CLOSE -> manager.stopSend()
            TransferAction.CANCEL_RECEIVE -> {
                manager.resetReceive()
                manager.stopDiscovery()
            }
            else -> Unit
        }
        onBack()
    }

    fun handleSecondary(action: TransferAction?) {
        when (action) {
            TransferAction.CANCEL_SEND,
            TransferAction.CANCEL_RECEIVE -> {
                if (presentation.phase == TransferPhase.PAIRING ||
                    presentation.phase == TransferPhase.MOVING
                ) {
                    stopConfirmAction = action
                } else {
                    performCancel(action)
                }
            }
            TransferAction.CLOSE -> performCancel(action)
            else -> Unit
        }
    }

    fun handlePrimary(action: TransferAction?) {
        when (action) {
            TransferAction.DONE -> {
                manager.stopSend()
                manager.resetReceive()
                manager.stopDiscovery()
                onBack()
            }
            TransferAction.RETRY_SEND -> {
                sendPeerName = null
                serverId?.let(manager::startSend)
            }
            TransferAction.RETRY_RECEIVE -> {
                manager.resetReceive()
                manager.startDiscovery()
            }
            TransferAction.REMOVE_LOCAL -> removeConfirm = true
            else -> Unit
        }
    }

    val pairingDevice = pendingDevice
    if (pairingDevice != null) {
        AnvilTextInputDialog(
            title = "Pair with ${pairingDevice.displayName}",
            hint = "Pairing code",
            confirmLabel = "Receive",
            iconRes = R.drawable.anvil_ic_smartphone,
            confirmEnabled = { input ->
                input.trim().length == 6 && input.trim().all(Char::isDigit)
            },
            onConfirm = { code ->
                pendingDevice = null
                manager.stopDiscovery()
                manager.receive(pairingDevice, code.trim())
            },
            onDismiss = { pendingDevice = null },
        )
    }

    val pendingStop = stopConfirmAction
    if (pendingStop != null) {
        AnvilConfirmDialog(
            title = "Stop the transfer?",
            message = if (pendingStop == TransferAction.CANCEL_SEND) {
                "Nothing is lost: the server stays on this phone."
            } else {
                "The server stays on the other phone. You can try again any time."
            },
            confirmLabel = "Stop transfer",
            iconRes = R.drawable.anvil_ic_stop,
            onConfirm = {
                stopConfirmAction = null
                performCancel(pendingStop)
            },
            onDismiss = { stopConfirmAction = null },
        )
    }

    if (removeConfirm) {
        val destination = sendPeerName?.takeIf { it.isNotBlank() } ?: "the other phone"
        AnvilConfirmDialog(
            title = "Remove from this phone?",
            message = "This removes the server profile and its files from this phone. The copy on $destination is not affected.",
            confirmLabel = "Remove from this phone",
            onConfirm = {
                removeConfirm = false
                serverId?.let { viewModel.deleteServer(it, deleteFiles = true) }
                onBack()
            },
            onDismiss = { removeConfirm = false },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(Modifier.fillMaxSize()) {
            AnvilTopBar(
                title = "Transfer server",
                onBack = onBack,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val viewportHeight = maxHeight
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .heightIn(min = viewportHeight)
                            .padding(top = 12.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PhoneTransferAnim(
                            mode = presentation.animMode,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = presentation.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 0.dp)
                                .padding(top = 16.dp),
                            style = AnvilTextStyles.ScreenTitle.copy(
                                fontSize = 24.sp,
                                lineHeight = 30.sp,
                            ),
                            color = colors.contrast,
                        )
                        Text(
                            text = presentation.body,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 8.dp),
                            style = AnvilTextStyles.HeroSubtitle.copy(
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                            ),
                            color = colors.secondaryText,
                        )

                        if (presentation.steps.isNotEmpty()) {
                            TransferStepsCard(
                                steps = presentation.steps,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 20.dp),
                            )
                        }

                        if (presentation.showPeers && role == TransferRole.RECEIVE) {
                            Text(
                                text = "PHONES NEARBY",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, end = 24.dp, top = 24.dp),
                                style = AnvilTextStyles.SectionLabel.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    letterSpacing = 0.96.sp,
                                ),
                                color = colors.secondaryText,
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 0.dp)
                                    .padding(top = 8.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.card)
                                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                                    .padding(vertical = 4.dp),
                            ) {
                                devices.forEachIndexed { index, device ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { pendingDevice = device }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.anvil_ic_smartphone),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp),
                                            tint = colors.accent,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = device.displayName,
                                                style = AnvilTextStyles.Body.copy(
                                                    fontSize = 15.sp,
                                                    lineHeight = 20.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = colors.primaryText,
                                            )
                                            Text(
                                                text = device.host.hostAddress.orEmpty(),
                                                style = AnvilTextStyles.BodySmall.copy(
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                ),
                                                color = colors.secondaryText,
                                            )
                                        }
                                        Text(
                                            text = "Receive",
                                            style = AnvilTextStyles.Body.copy(
                                                fontSize = 14.sp,
                                                lineHeight = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = colors.accent,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = colors.secondaryText,
                                        )
                                    }
                                    if (index < devices.lastIndex) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                                .height(1.dp)
                                                .background(colors.border),
                                        )
                                    }
                                }
                            }
                        }

                        val code = presentation.pairingCode
                        if (!code.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, end = 24.dp, top = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Pairing code:",
                                    style = AnvilTextStyles.Body.copy(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.accent,
                                )
                                code.take(6).forEach { digit ->
                                    Box(
                                        modifier = Modifier
                                            .size(width = 28.dp, height = 38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.cardTinted)
                                            .border(1.dp, colors.border, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = digit.toString(),
                                            style = AnvilTextStyles.CardTitle.copy(
                                                fontSize = 19.sp,
                                                lineHeight = 24.sp,
                                            ),
                                            color = colors.contrast,
                                        )
                                    }
                                }
                            }
                        }

                        if (presentation.progressActive) {
                            val current = snapshot ?: TransferProgressSnapshot(
                                percent = null,
                                speedBytesPerSecond = null,
                                etaSeconds = null,
                                fraction = null,
                                doneBytes = doneBytes,
                                totalBytes = totalBytes,
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 20.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.cardElevated)
                                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TransferStat(
                                        iconRes = R.drawable.anvil_ic_download,
                                        label = "Progress",
                                        value = PhoneTransferPresentation.percentText(current.percent),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        Modifier
                                            .width(1.dp)
                                            .height(32.dp)
                                            .background(colors.border),
                                    )
                                    TransferStat(
                                        iconRes = R.drawable.anvil_ic_lucide_activity,
                                        label = "Speed",
                                        value = PhoneTransferPresentation.speedText(
                                            current.speedBytesPerSecond,
                                            formatBytes,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        Modifier
                                            .width(1.dp)
                                            .height(32.dp)
                                            .background(colors.border),
                                    )
                                    TransferStat(
                                        iconRes = R.drawable.anvil_ic_timer,
                                        label = "Time left",
                                        value = PhoneTransferPresentation.etaText(current.etaSeconds),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                val fraction = current.fraction
                                if (fraction != null) {
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp)
                                            .height(4.dp),
                                        color = colors.accent,
                                        trackColor = colors.border,
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp)
                                            .height(4.dp),
                                        color = colors.accent,
                                        trackColor = colors.border,
                                    )
                                }
                                Text(
                                    text = PhoneTransferPresentation.progressText(
                                        current.doneBytes,
                                        current.totalBytes,
                                        formatBytes,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp),
                                    style = AnvilTextStyles.Body.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                    ),
                                    color = colors.secondaryText,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        val filesText = presentation.filesText
                        if (!filesText.isNullOrBlank()) {
                            Text(
                                text = filesText,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 16.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.card)
                                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                                    .padding(16.dp),
                                style = AnvilTextStyles.Body.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                ),
                                color = colors.primaryText,
                            )
                        }

                        Spacer(Modifier.height(24.dp))

                        val primaryLabel = presentation.primaryLabel
                        val primaryAction = presentation.primaryAction
                        if (primaryLabel != null && primaryAction != null) {
                            HaloFrameLayout(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 0.dp),
                                cornerRadius = 28.dp,
                                haloColor = colors.accent,
                                haloPadding = 10.dp,
                            ) {
                                AnvilPrimaryButton(
                                    text = primaryLabel,
                                    onClick = { handlePrimary(primaryAction) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp),
                                )
                            }
                        }

                        val dangerLabel = presentation.dangerLabel
                        val dangerAction = presentation.dangerAction
                        if (dangerLabel != null && dangerAction != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 4.dp)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .border(1.dp, colors.border, RoundedCornerShape(26.dp))
                                    .background(colors.card)
                                    .clickable { handlePrimary(dangerAction) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = dangerLabel,
                                    style = AnvilTextStyles.Button.copy(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                    ),
                                    color = colors.secondaryText,
                                )
                            }
                        }

                        val secondaryLabel = presentation.secondaryLabel
                        val secondaryAction = presentation.secondaryAction
                        if (secondaryLabel != null && secondaryAction != null) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 24.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable { handleSecondary(secondaryAction) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = secondaryLabel,
                                    style = AnvilTextStyles.Body.copy(
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                    ),
                                    color = colors.secondaryText,
                                )
                            }
                        }
                    }
                }

                ConfettiView(
                    modifier = Modifier.matchParentSize(),
                    visible = confettiOn,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.border),
                )
            }
        }
    }
}

@Composable
private fun TransferStepsCard(
    steps: List<TransferStep>,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(vertical = 6.dp),
    ) {
        steps.forEachIndexed { index, step ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardTinted),
                    contentAlignment = Alignment.Center,
                ) {
                    val icon = when {
                        step.title.contains("+") -> R.drawable.anvil_ic_add
                        step.title.startsWith("Open") -> R.drawable.anvil_ic_cog
                        else -> R.drawable.anvil_ic_smartphone
                    }
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = colors.accent,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = step.title,
                        style = AnvilTextStyles.Body.copy(
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.primaryText,
                    )
                    val detail = step.detail
                    if (!detail.isNullOrBlank()) {
                        Text(
                            text = detail,
                            modifier = Modifier.padding(top = 2.dp),
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                            ),
                            color = colors.secondaryText,
                        )
                    }
                }
            }
            if (index < steps.lastIndex) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(1.dp)
                        .background(colors.border),
                )
            }
        }
    }
}

@Composable
private fun TransferStat(
    iconRes: Int,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = colors.secondaryText,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = AnvilTextStyles.Body.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.33.sp,
                ),
                color = colors.secondaryText,
                maxLines = 1,
            )
        }
        Text(
            text = value,
            modifier = Modifier.padding(top = 3.dp),
            style = AnvilTextStyles.CardTitle.copy(
                fontSize = 18.sp,
                lineHeight = 23.sp,
            ),
            color = colors.contrast,
            maxLines = 1,
        )
    }
}
