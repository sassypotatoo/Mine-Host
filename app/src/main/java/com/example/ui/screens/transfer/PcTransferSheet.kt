package com.example.ui.screens.transfer

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.backend.BackendRegistry
import com.example.transfer.PcTransferProvider
import com.example.ui.components.AnvilSwitch
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recovered `sheet_pc_transfer.xml` / `sheet_trusted_computers.xml` UI.
 *
 * Renders the handle, 52dp monitor tile, heading/subtitle, idle dashboard address + copy,
 * active session stop action, and trusted-computers panel. It is driven by a
 * [PcTransferProvider]; the default unavailable provider shows an honest explanation
 * instead of a dead dashboard address or fake session. Profile opens it directly on the
 * trusted-computers view for the recovered `trustedComputersRow`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PcTransferSheet(
    onDismissRequest: () -> Unit,
    provider: PcTransferProvider = BackendRegistry.pcTransfer,
    initialShowTrusted: Boolean = false,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val state by provider.snapshot.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showTrusted by remember { mutableStateOf(initialShowTrusted) }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 24.dp, start = 24.dp, end = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 18.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )

            if (!showTrusted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardTinted),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_monitor),
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            tint = colors.secondaryText,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Transfer to PC",
                            style = AnvilTextStyles.ToolbarTitle.copy(
                                fontSize = 20.sp,
                                lineHeight = 26.sp,
                            ),
                            color = colors.contrast,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = when {
                            state.activeSession != null && state.configured ->
                                "${state.activeSession!!.serverName} is open on ${state.activeSession!!.deviceName}"
                            !state.configured -> "Not available yet"
                            else -> null
                        }
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                modifier = Modifier.padding(top = 3.dp),
                                style = AnvilTextStyles.BodySmall.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                ),
                                color = colors.secondaryText,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                val active = state.activeSession
                if (active == null) {
                    if (state.configured) {
                        Text(
                            text = "Open the dashboard on your PC, choose this server and click Transfer files. Your phone and PC must be on the same Wi-Fi.",
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                            ),
                            color = colors.secondaryText,
                        )
                        val address = state.dashboardAddress
                        if (!address.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(38.dp))
                                    .background(colors.button)
                                    .border(1.dp, colors.border, RoundedCornerShape(38.dp))
                                    .padding(start = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SelectionContainer(Modifier.weight(1f)) {
                                    Text(
                                        text = address,
                                        style = AnvilTextStyles.Body.copy(
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                        ),
                                        color = colors.contrast,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(address))
                                        Toast.makeText(
                                            context,
                                            "Address copied",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.anvil_ic_copy),
                                        contentDescription = "Copy address",
                                        modifier = Modifier.size(20.dp),
                                        tint = colors.secondaryText,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = state.unavailableReason
                                ?: provider.unavailableReason
                                ?: "PC file transfer is not available in this build yet.",
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                            ),
                            color = colors.secondaryText,
                        )
                    }
                } else {
                    val status = active.statusLabel
                    if (!status.isNullOrBlank()) {
                        Text(
                            text = status,
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                            ),
                            color = colors.secondaryText,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                errorText = provider.stopActiveSession().exceptionOrNull()?.message
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                            .height(50.dp),
                        shape = RoundedCornerShape(50.dp),
                        border = BorderStroke(1.dp, colors.danger),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.danger),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_stop),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = colors.danger,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Stop",
                            style = AnvilTextStyles.Button.copy(
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                            ),
                            color = colors.danger,
                        )
                    }
                }

                val currentError = errorText
                if (!currentError.isNullOrBlank()) {
                    Text(
                        text = currentError,
                        modifier = Modifier.padding(top = 12.dp),
                        style = AnvilTextStyles.BodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        color = colors.danger,
                    )
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                        .height(1.dp)
                        .background(colors.border),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            errorText = null
                            showTrusted = true
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Trusted computers",
                        modifier = Modifier.weight(1f),
                        style = AnvilTextStyles.CardTitle.copy(
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                        ),
                        color = colors.contrast,
                    )
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_arrow_forward),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.secondaryText,
                    )
                }
            } else {
                Text(
                    text = "Trusted computers",
                    style = AnvilTextStyles.ToolbarTitle.copy(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                    ),
                    color = colors.contrast,
                )
                Text(
                    text = "These computers open your server files without asking. Remove one to be asked again.",
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    style = AnvilTextStyles.BodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                    color = colors.secondaryText,
                )
                if (state.trustedComputers.isEmpty()) {
                    Text(
                        text = "No remembered computers yet.",
                        modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
                        style = AnvilTextStyles.Body.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        ),
                        color = colors.secondaryText,
                    )
                } else {
                    state.trustedComputers.forEach { computer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = computer.name,
                                    style = AnvilTextStyles.Body.copy(
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.contrast,
                                )
                                val lastUsed = computer.lastUsedLabel
                                if (!lastUsed.isNullOrBlank()) {
                                    Text(
                                        text = "Last used $lastUsed",
                                        style = AnvilTextStyles.BodySmall.copy(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                        ),
                                        color = colors.secondaryText,
                                    )
                                }
                            }
                            Text(
                                text = "Remove",
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = state.configured) {
                                        scope.launch {
                                            errorText = provider
                                                .removeTrustedComputer(computer.id)
                                                .exceptionOrNull()
                                                ?.message
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                style = AnvilTextStyles.Body.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (state.configured) colors.danger else colors.secondaryText,
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(1.dp)
                        .background(colors.border),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Allow requests from the dashboard",
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.contrast,
                        )
                        Text(
                            text = "When off, every request is refused",
                            modifier = Modifier.padding(top = 2.dp),
                            style = AnvilTextStyles.BodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            ),
                            color = colors.secondaryText,
                        )
                    }
                    AnvilSwitch(
                        checked = state.allowDashboardRequests,
                        enabled = state.configured,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                errorText = provider
                                    .setAllowDashboardRequests(enabled)
                                    .exceptionOrNull()
                                    ?.message
                            }
                        },
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Allow starting from the dashboard",
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.contrast,
                        )
                        Text(
                            text = "Works even when the app is closed",
                            modifier = Modifier.padding(top = 2.dp),
                            style = AnvilTextStyles.BodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            ),
                            color = colors.secondaryText,
                        )
                    }
                    AnvilSwitch(
                        checked = state.allowRemoteStart,
                        enabled = state.configured,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                errorText = provider
                                    .setAllowRemoteStart(enabled)
                                    .exceptionOrNull()
                                    ?.message
                            }
                        },
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                if (!state.configured) {
                    Text(
                        text = state.unavailableReason
                            ?: provider.unavailableReason
                            ?: "PC file transfer is not available in this build yet.",
                        modifier = Modifier.padding(top = 12.dp),
                        style = AnvilTextStyles.BodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        ),
                        color = colors.secondaryText,
                    )
                }
                val currentError = errorText
                if (!currentError.isNullOrBlank()) {
                    Text(
                        text = currentError,
                        modifier = Modifier.padding(top = 12.dp),
                        style = AnvilTextStyles.BodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        color = colors.danger,
                    )
                }
            }
        }
    }
}
