package com.example.ui.screens.network

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.auth.AuthState
import com.example.friends.ServerRole
import com.example.tunnel.TunnelStatus
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilIconContainer
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.components.AnvilSwitch
import com.example.ui.components.AnvilTextInput
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

@Composable
fun ServerNetworkAccessScreen(
    viewModel: MainViewModel,
    serverId: String,
    onBack: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val profiles by viewModel.profiles.collectAsState()
    val profile = profiles.firstOrNull { it.id == serverId }
    val tunnelStatuses by viewModel.tunnelStatusByServer.collectAsState()
    val tunnelHealthByServer by viewModel.tunnelHealthByServer.collectAsState()
    val tunnelStatus = tunnelStatuses[serverId] ?: TunnelStatus.STOPPED
    val tunnelHealth = tunnelHealthByServer[serverId]
    val authState by viewModel.authState.collectAsState()
    val membersByServer by viewModel.membersByServer.collectAsState()
    val invitationsByServer by viewModel.invitationsByServer.collectAsState()
    val members = membersByServer[serverId].orEmpty()
    val invitations = invitationsByServer[serverId].orEmpty()

    var frpsHost by remember { mutableStateOf("") }
    var frpsPort by remember { mutableStateOf("7000") }
    var remotePort by remember(profile?.port) { mutableStateOf((profile?.port ?: 19132).toString()) }
    var token by remember { mutableStateOf("") }
    var checksum by remember { mutableStateOf("") }
    var remoteAccessEnabled by remember(serverId) { mutableStateOf(viewModel.isRemoteAccessEnabled(serverId)) }
    var inviteEmail by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(ServerRole.VIEWER) }

    val binaryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.installTunnelBinary(uri, checksum, serverId)
    }

    LaunchedEffect(serverId, authState) {
        viewModel.selectServer(serverId)
        if (authState is AuthState.SignedIn) viewModel.refreshFriendAccess(serverId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnvilTopBar(
            title = profile?.name ?: NetworkPresentation.TITLE,
            subtitle = NetworkPresentation.SUBTITLE,
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            // FRP UDP tunnel card
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnvilIconContainer(
                        iconRes = R.drawable.anvil_ic_network,
                        size = 40.dp,
                        corner = 10.dp,
                        iconSize = 20.dp,
                        containerColor = colors.setupBlueTint,
                        tint = colors.setupBlue,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = NetworkPresentation.TUNNEL_TITLE,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp),
                        color = colors.primaryText,
                        modifier = Modifier.weight(1f),
                    )
                    val isFailed = tunnelStatus == TunnelStatus.ERROR
                    val isConnected = tunnelStatus == TunnelStatus.RUNNING
                    AnvilChip(
                        text = NetworkPresentation.tunnelStateLabel(tunnelStatus),
                        selected = isConnected,
                        containerColor = if (isFailed) colors.card else colors.button,
                        borderColor = if (isFailed) colors.danger else colors.border,
                        textColor = if (isFailed) colors.danger else colors.primaryText,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Public address",
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = NetworkPresentation.publicAddressLabel(tunnelHealth?.publicAddress),
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    color = colors.primaryText,
                )
                NetworkPresentation.latencyLabel(tunnelHealth?.latencyMs)?.let { latency ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = latency,
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
                tunnelHealth?.lastError?.takeIf { it.isNotBlank() }?.let { error ->
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_warning),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp).padding(top = 2.dp),
                            tint = colors.danger,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = error,
                            style = AnvilTextStyles.BodySmall,
                            color = colors.danger,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                AnvilTextInput(
                    value = frpsHost,
                    onValueChange = { frpsHost = it },
                    label = "FRPS host",
                )
                Spacer(Modifier.height(10.dp))
                AnvilTextInput(
                    value = frpsPort,
                    onValueChange = { frpsPort = it.filter(Char::isDigit) },
                    label = "FRPS port",
                )
                Spacer(Modifier.height(10.dp))
                AnvilTextInput(
                    value = remotePort,
                    onValueChange = { remotePort = it.filter(Char::isDigit) },
                    label = "Public UDP port",
                )
                Spacer(Modifier.height(10.dp))
                AnvilTextInput(
                    value = token,
                    onValueChange = { token = it },
                    label = "FRPS token",
                )
                Spacer(Modifier.height(10.dp))
                AnvilTextInput(
                    value = checksum,
                    onValueChange = { checksum = it.trim() },
                    label = "FRPC publisher SHA-256",
                    isError = checksum.isNotEmpty() && !NetworkPresentation.checksumValid(checksum),
                )
                Spacer(Modifier.height(12.dp))
                AnvilSecondaryButton(
                    text = "Install verified FRPC binary",
                    onClick = {
                        binaryPicker.launch(arrayOf("application/octet-stream", "application/x-executable"))
                    },
                    enabled = NetworkPresentation.checksumValid(checksum),
                    leadingIconRes = R.drawable.anvil_ic_cloud_upload,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnvilPrimaryButton(
                        text = "Start tunnel",
                        onClick = {
                            viewModel.startTunnel(
                                frpsHost = frpsHost,
                                frpsPort = frpsPort.toIntOrNull() ?: 0,
                                remoteUdpPort = remotePort.toIntOrNull() ?: 0,
                                token = token,
                                serverId = serverId,
                            )
                        },
                        enabled = NetworkPresentation.canStartTunnel(tunnelStatus),
                        modifier = Modifier.weight(1f),
                    )
                    AnvilSecondaryButton(
                        text = "Stop",
                        onClick = { viewModel.stopTunnel(serverId) },
                        enabled = NetworkPresentation.canStopTunnel(tunnelStatus),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Friend access card
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnvilIconContainer(
                        iconRes = R.drawable.anvil_ic_shield,
                        size = 40.dp,
                        corner = 10.dp,
                        iconSize = 20.dp,
                        containerColor = colors.highlightTint,
                        tint = colors.highlight,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = NetworkPresentation.FRIEND_TITLE,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp),
                        color = colors.primaryText,
                    )
                }
                Spacer(Modifier.height(12.dp))
                when (authState) {
                    is AuthState.SignedIn -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Remote access",
                                    style = AnvilTextStyles.CardTitle,
                                    color = colors.primaryText,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Every action is checked by UUID, role and RLS.",
                                    style = AnvilTextStyles.BodySmall,
                                    color = colors.secondaryText,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            AnvilSwitch(
                                checked = remoteAccessEnabled,
                                onCheckedChange = {
                                    remoteAccessEnabled = it
                                    viewModel.setRemoteAccessEnabled(serverId, it)
                                },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        AnvilTextInput(
                            value = inviteEmail,
                            onValueChange = { inviteEmail = it },
                            label = "Friend Google email",
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Role",
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                            color = colors.secondaryText,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NetworkPresentation.INVITABLE_ROLES.forEach { role ->
                                AnvilChip(
                                    text = NetworkPresentation.roleLabel(role),
                                    selected = inviteRole == role,
                                    onClick = { inviteRole = role },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        AnvilPrimaryButton(
                            text = "Invite friend",
                            onClick = { viewModel.inviteFriend(serverId, inviteEmail, inviteRole) },
                            enabled = NetworkPresentation.inviteEnabled(remoteAccessEnabled, inviteEmail),
                            leadingIconRes = R.drawable.anvil_ic_add,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        AnvilSecondaryButton(
                            text = "Refresh members",
                            onClick = { viewModel.refreshFriendAccess(serverId) },
                            leadingIconRes = R.drawable.anvil_ic_refresh,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Members (${members.size})",
                            style = AnvilTextStyles.SectionLabel.copy(fontSize = 12.sp),
                            color = colors.secondaryText,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (members.isEmpty()) {
                            Text(
                                text = NetworkPresentation.EMPTY_MEMBERS,
                                style = AnvilTextStyles.BodySmall,
                                color = colors.secondaryText,
                            )
                        } else {
                            members.forEach { member ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(colors.cardTinted),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.anvil_ic_person),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = colors.secondaryText,
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = NetworkPresentation.memberLabel(member.userId, member.role),
                                        style = AnvilTextStyles.Body,
                                        color = colors.primaryText,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (member.role != ServerRole.OWNER) {
                                        AnvilChip(
                                            text = "Remove",
                                            onClick = { viewModel.removeFriendAccess(serverId, member.userId) },
                                            containerColor = colors.card,
                                            borderColor = colors.border,
                                            textColor = colors.danger,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Invitations (${invitations.size})",
                            style = AnvilTextStyles.SectionLabel.copy(fontSize = 12.sp),
                            color = colors.secondaryText,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (invitations.isEmpty()) {
                            Text(
                                text = NetworkPresentation.EMPTY_INVITATIONS,
                                style = AnvilTextStyles.BodySmall,
                                color = colors.secondaryText,
                            )
                        } else {
                            invitations.forEach { invitation ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = NetworkPresentation.invitationLabel(
                                            invitation.invitedEmail,
                                            invitation.role,
                                            invitation.status,
                                        ),
                                        style = AnvilTextStyles.Body,
                                        color = colors.primaryText,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (invitation.status == "pending") {
                                        AnvilChip(
                                            text = "Revoke",
                                            onClick = { viewModel.revokeInvitation(serverId, invitation.id) },
                                            containerColor = colors.card,
                                            borderColor = colors.border,
                                            textColor = colors.danger,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is AuthState.NotConfigured -> {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_info),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp),
                                tint = colors.secondaryText,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = NetworkPresentation.NOT_CONFIGURED,
                                style = AnvilTextStyles.Body,
                                color = colors.secondaryText,
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_info),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp),
                                tint = colors.secondaryText,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = NetworkPresentation.SIGN_IN_REQUIRED,
                                style = AnvilTextStyles.Body,
                                color = colors.secondaryText,
                            )
                        }
                    }
                }
            }
        }
    }
}
