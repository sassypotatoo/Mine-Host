package com.example.ui.setup

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.server.setup.PendingSetupPermissions
import com.example.server.setup.SetupPermissionStep
import com.example.server.setup.SetupPermissionsLogic
import com.example.server.setup.batteryOptimizationIntent
import com.example.server.setup.isIgnoringBatteryOptimizations
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 1:1 port of dialog_setup_permissions.xml and the ServersFragment t1/J4/F4/q4 flow:
 * a non-cancelable four-page bottom sheet (intro, notifications, battery optimization, VPN)
 * using the real Android permission, battery-settings and connectivity APIs.
 */

private val SetupTitleStyle = TextStyle(
    fontFamily = AnvilSpaceGrotesk,
    fontWeight = FontWeight.Bold,
    fontSize = 26.sp,
)

private val SetupDescriptionStyle = TextStyle(
    fontFamily = AnvilSpaceGrotesk,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
)

private val SetupCardLabelStyle = TextStyle(
    fontFamily = AnvilSpaceGrotesk,
    fontWeight = FontWeight.Bold,
    fontSize = 14.sp,
)

private val SetupCardBodyStyle = TextStyle(
    fontFamily = AnvilSpaceGrotesk,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 19.sp,
)

private val SetupButtonStyle = TextStyle(
    fontFamily = AnvilSpaceGrotesk,
    fontWeight = FontWeight.Bold,
    fontSize = 16.sp,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnvilSetupPermissionsSheet(
    pending: PendingSetupPermissions,
    onComplete: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val flags = pending.flags

    var stepIndex by rememberSaveable(pending.startStep) {
        mutableStateOf(pending.startStep.pageIndex)
    }
    val step = SetupPermissionStep.entries.firstOrNull { it.pageIndex == stepIndex }
        ?: pending.startStep

    // Anvil calls BottomSheetDialog.setCancelable(false); the sheet only leaves on completion.
    var allowDismiss by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { allowDismiss },
    )
    val scope = rememberCoroutineScope()

    fun finishAndStart() {
        if (allowDismiss) return
        allowDismiss = true
        scope.launch {
            try {
                sheetState.hide()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Completion still proceeds if the dismiss animation cannot run.
            }
            onComplete()
        }
    }

    fun moveTo(next: SetupPermissionStep?) {
        if (next == null) finishAndStart() else stepIndex = next.pageIndex
    }

    fun advanceAfterNotifications() {
        moveTo(
            SetupPermissionsLogic.nextAfterNotifications(
                ignoringBatteryOptimizations = isIgnoringBatteryOptimizations(context),
                vpnActive = flags.vpnActive,
            )
        )
    }

    fun advanceAfterBattery() {
        moveTo(SetupPermissionsLogic.nextAfterBattery(flags.vpnActive))
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // The recovered result handler ignores the grant value and checks live battery state.
        advanceAfterNotifications()
    }

    val batteryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { _ ->
        advanceAfterBattery()
    }

    ModalBottomSheet(
        onDismissRequest = {},
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.card,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
                )
            }
            Spacer(Modifier.height(24.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (slideInHorizontally(animationSpec = tween(300)) { width -> width } togetherWith
                        slideOutHorizontally(animationSpec = tween(300)) { width -> -width })
                        .using(SizeTransform(clip = false))
                },
                contentAlignment = Alignment.TopCenter,
                label = "setup_permissions_step",
            ) { current ->
                when (current) {
                    SetupPermissionStep.INTRO -> SetupIntroPage(
                        onContinue = { moveTo(SetupPermissionsLogic.nextAfterIntro(flags)) },
                    )

                    SetupPermissionStep.NOTIFICATIONS -> SetupNotificationsPage(
                        onAllow = {
                            if (Build.VERSION.SDK_INT >= 33) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                advanceAfterNotifications()
                            }
                        },
                    )

                    SetupPermissionStep.BATTERY -> SetupBatteryPage(
                        onDisableBatteryOptimization = {
                            val intent = batteryOptimizationIntent(context)
                            try {
                                batteryLauncher.launch(intent)
                            } catch (_: Exception) {
                                // No settings handler: honour the recovered on-return transition.
                                advanceAfterBattery()
                            }
                        },
                    )

                    SetupPermissionStep.VPN -> SetupVpnPage(
                        onAcknowledge = { finishAndStart() },
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupIntroPage(onContinue: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    SetupPageLayout(
        circleColor = colors.setupAccent,
        iconRes = R.drawable.anvil_ic_party_popper,
        title = stringResource(R.string.setup_perm_step1_title),
        description = stringResource(R.string.setup_perm_step1_desc),
        activeDot = SetupPermissionStep.INTRO.pageIndex,
        cards = {
            SetupCard(
                iconRes = R.drawable.anvil_ic_notifications,
                iconTint = colors.accent,
            ) {
                Text(
                    text = stringResource(R.string.setup_perm_label_notifications),
                    style = SetupCardLabelStyle,
                    color = colors.accent,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.setup_perm_notifications_hint),
                    style = SetupCardBodyStyle,
                    color = colors.secondaryText,
                )
            }
            Spacer(Modifier.height(12.dp))
            SetupCard(
                iconRes = R.drawable.anvil_ic_battery_alert,
                iconTint = colors.warn,
            ) {
                Text(
                    text = stringResource(R.string.setup_perm_label_battery),
                    style = SetupCardLabelStyle,
                    color = colors.warn,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.setup_perm_battery_hint),
                    style = SetupCardBodyStyle,
                    color = colors.secondaryText,
                )
            }
        },
        buttonText = stringResource(R.string.setup_perm_btn_continue),
        buttonColor = colors.accent,
        buttonIconRes = R.drawable.anvil_ic_arrow_forward,
        buttonHeight = 56.dp,
        buttonIconAtEnd = true,
        onButtonClick = onContinue,
    )
}

@Composable
private fun SetupNotificationsPage(onAllow: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    SetupPageLayout(
        circleColor = colors.setupBlue,
        iconRes = R.drawable.anvil_ic_notifications,
        title = stringResource(R.string.setup_perm_step2_title),
        description = stringResource(R.string.setup_perm_step2_desc),
        activeDot = SetupPermissionStep.NOTIFICATIONS.pageIndex,
        cards = {
            SetupCard(
                iconRes = R.drawable.anvil_ic_info,
                iconTint = colors.setupBlue,
            ) {
                Text(
                    text = stringResource(R.string.setup_perm_step2_warning),
                    style = SetupCardBodyStyle,
                    color = colors.secondaryText,
                )
            }
        },
        buttonText = stringResource(R.string.setup_perm_step2_title),
        buttonColor = colors.setupBlue,
        buttonIconRes = R.drawable.anvil_ic_notifications,
        buttonHeight = 60.dp,
        buttonIconAtEnd = false,
        onButtonClick = onAllow,
    )
}

@Composable
private fun SetupBatteryPage(onDisableBatteryOptimization: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    SetupPageLayout(
        circleColor = colors.setupOrange,
        iconRes = R.drawable.anvil_ic_battery_alert,
        title = stringResource(R.string.setup_perm_step3_title),
        description = stringResource(R.string.setup_perm_step3_desc),
        activeDot = SetupPermissionStep.BATTERY.pageIndex,
        cards = {
            SetupCard(
                iconRes = R.drawable.anvil_ic_info,
                iconTint = colors.warn,
            ) {
                Text(
                    text = stringResource(R.string.setup_perm_step3_warning),
                    style = SetupCardBodyStyle,
                    color = colors.secondaryText,
                )
            }
        },
        buttonText = stringResource(R.string.setup_perm_btn_battery),
        buttonColor = colors.warn,
        buttonIconRes = R.drawable.anvil_ic_battery_alert,
        buttonHeight = 60.dp,
        buttonIconAtEnd = false,
        onButtonClick = onDisableBatteryOptimization,
    )
}

@Composable
private fun SetupVpnPage(onAcknowledge: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    SetupPageLayout(
        circleColor = colors.setupRed,
        iconRes = R.drawable.anvil_ic_vpn,
        title = stringResource(R.string.setup_perm_step4_title),
        description = stringResource(R.string.setup_perm_step4_desc),
        activeDot = SetupPermissionStep.VPN.pageIndex,
        cards = {
            SetupCard(
                iconRes = R.drawable.anvil_ic_info,
                iconTint = colors.setupRed,
            ) {
                Text(
                    text = stringResource(R.string.setup_perm_step4_warning),
                    style = SetupCardBodyStyle,
                    color = colors.secondaryText,
                )
            }
        },
        buttonText = stringResource(R.string.setup_perm_btn_vpn),
        buttonColor = colors.setupRed,
        buttonIconRes = R.drawable.anvil_ic_vpn,
        buttonHeight = 60.dp,
        buttonIconAtEnd = false,
        onButtonClick = onAcknowledge,
    )
}

@Composable
private fun SetupPageLayout(
    circleColor: Color,
    iconRes: Int,
    title: String,
    description: String,
    activeDot: Int,
    cards: @Composable () -> Unit,
    buttonText: String,
    buttonColor: Color,
    buttonIconRes: Int,
    buttonHeight: Dp,
    buttonIconAtEnd: Boolean,
    onButtonClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(circleColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = colors.card,
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = title,
            style = SetupTitleStyle,
            color = colors.contrast,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = description,
            modifier = Modifier.padding(horizontal = 16.dp),
            style = SetupDescriptionStyle,
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        cards()
        Spacer(Modifier.height(24.dp))
        SetupActionButton(
            text = buttonText,
            backgroundColor = buttonColor,
            iconRes = buttonIconRes,
            height = buttonHeight,
            iconAtEnd = buttonIconAtEnd,
            onClick = onButtonClick,
        )
        Spacer(Modifier.height(16.dp))
        SetupStepDots(activeIndex = activeDot)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SetupCard(
    iconRes: Int,
    iconTint: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardTinted, RoundedCornerShape(12.dp))
            .padding(16.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = iconTint,
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            content = content,
        )
    }
}

@Composable
private fun SetupActionButton(
    text: String,
    backgroundColor: Color,
    iconRes: Int,
    height: Dp,
    iconAtEnd: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(50.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = backgroundColor,
            contentColor = colors.card,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (!iconAtEnd) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = colors.card,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = SetupButtonStyle,
            color = colors.card,
        )
        if (iconAtEnd) {
            Spacer(Modifier.width(8.dp))
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = colors.card,
            )
        }
    }
}

@Composable
private fun SetupStepDots(activeIndex: Int) {
    val colors = AnvilThemeTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Start,
    ) {
        for (index in 0..3) {
            if (index > 0) Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (index == activeIndex) colors.contrast else Color(0x40FFFFFF),
                        shape = CircleShape,
                    ),
            )
        }
    }
}
