package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recovered dialog_claim_address_confirm.xml ("Lock it in?").
 * Used by ClaimAddressScreen before a real claim call.
 */
@Composable
fun ClaimAddressConfirmDialog(
    address: String,
    region: DomainPresentation.RegionOption,
    claiming: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = { if (!claiming) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.claim_address_confirm_title),
                    style = AnvilTextStyles.Hero.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.claim_address_confirm_subtitle),
                    style = AnvilTextStyles.Body,
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                        .padding(16.dp),
                ) {
                    Text(
                        text = address,
                        style = AnvilTextStyles.Button.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            R.string.claim_address_confirm_region_no_ping,
                            region.flag,
                            stringResource(region.nameRes),
                        ),
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp),
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_warning),
                        contentDescription = stringResource(R.string.cd_warning),
                        tint = colors.warn,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.claim_address_confirm_changeable),
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                        color = colors.secondaryText,
                    )
                }
                if (!error.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = error,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp),
                        color = colors.danger,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onConfirm,
                    enabled = !claiming,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.highlight,
                        contentColor = Color.Black,
                        disabledContainerColor = colors.highlight.copy(alpha = 0.5f),
                        disabledContentColor = Color.Black.copy(alpha = 0.6f),
                    ),
                ) {
                    if (claiming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.claim_address_confirm_cta),
                            style = AnvilTextStyles.Button.copy(
                                fontSize = 15.sp,
                                letterSpacing = 0.9.sp,
                            ),
                            color = Color.Black,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.secondaryText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !claiming) { onDismiss() }
                        .padding(vertical = 14.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Recovered dialog_claim_confirm.xml ("Confirm Subdomain").
 * Shown by ChangeSubdomainScreen before calling the domain backend.
 */
@Composable
fun ClaimSubdomainConfirmDialog(
    subdomain: String,
    region: DomainPresentation.RegionOption,
    claiming: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = { if (!claiming) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(colors.setupAccent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_globe),
                        contentDescription = null,
                        tint = colors.card,
                        modifier = Modifier.size(36.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.dialog_claim_confirm_title),
                    style = AnvilTextStyles.Hero.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = 0.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.dialog_claim_confirm_subtitle),
                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Spacer(Modifier.height(24.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardTinted)
                        .padding(16.dp),
                ) {
                    Text(
                        text = subdomain,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp),
                        color = colors.contrast,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.claim_subdomain_region_format,
                            stringResource(DomainPresentation.pickerLabel(region.id)),
                        ),
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp),
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardTinted)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_info),
                        contentDescription = null,
                        tint = colors.warn,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.dialog_claim_confirm_notice),
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onConfirm,
                    enabled = !claiming,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.highlight,
                        contentColor = colors.card,
                        disabledContainerColor = colors.highlight.copy(alpha = 0.5f),
                        disabledContentColor = colors.card.copy(alpha = 0.6f),
                    ),
                ) {
                    if (claiming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = colors.card,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_check_circle),
                            contentDescription = null,
                            tint = colors.card,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.claim_address_confirm_cta),
                            style = AnvilTextStyles.Button,
                            color = colors.card,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.secondaryText,
                    modifier = Modifier
                        .clickable(enabled = !claiming) { onDismiss() }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Recovered dialog_claim_success.xml ("Subdomain Claimed!").
 * Only shown after a real successful claim result from the domain backend.
 */
@Composable
fun ClaimSubdomainSuccessDialog(
    subdomain: String,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(colors.setupAccent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check_circle),
                        contentDescription = null,
                        tint = colors.card,
                        modifier = Modifier.size(36.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.dialog_claim_success_title),
                    style = AnvilTextStyles.Hero.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = 0.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.dialog_claim_success_subtitle),
                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Spacer(Modifier.height(24.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardTinted)
                        .padding(16.dp),
                ) {
                    Text(
                        text = subdomain,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp),
                        color = colors.highlight,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardTinted)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_info),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.dialog_claim_success_notice),
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.highlight,
                        contentColor = colors.card,
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check_circle),
                        contentDescription = null,
                        tint = colors.card,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.dialog_claim_success_cta),
                        style = AnvilTextStyles.Button,
                        color = colors.card,
                    )
                }
            }
        }
    }
}
