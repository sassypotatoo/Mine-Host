package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.backend.BackendRegistry
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Recreated Anvil "Change your subdomain" screen (fragment_change_subdomain.xml).
 *
 * Reads the current address, validates the subdomain locally using the recovered
 * rules, checks availability through BackendRegistry.domains and only enables the
 * update action after a real availability confirmation. With the pending domain
 * backend bound, every domain call fails honestly and no address change is faked.
 */
@Composable
fun ChangeSubdomainScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val provider = BackendRegistry.domains

    var input by rememberSaveable { mutableStateOf("") }
    var selectedRegionId by rememberSaveable { mutableStateOf(DomainPresentation.RegionOption.US.id) }
    var currentAddress by remember { mutableStateOf<com.example.domain.ClaimedDomain?>(null) }
    var availability by remember { mutableStateOf<DomainAvailabilityState>(DomainAvailabilityState.Unknown) }
    var checking by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }
    var successAddress by remember { mutableStateOf<String?>(null) }

    val selectedRegion = DomainPresentation.RegionOption.fromId(selectedRegionId)
        ?: DomainPresentation.RegionOption.US

    LaunchedEffect(provider) {
        provider.currentAddress().fold(
            onSuccess = { claimed ->
                currentAddress = claimed
                if (claimed != null) {
                    DomainPresentation.RegionOption.fromId(claimed.regionId)?.let {
                        selectedRegionId = it.id
                    }
                }
            },
            onFailure = { currentAddress = null },
        )
    }

    val validation = DomainPresentation.validate(input)
    val available = availability as? DomainAvailabilityState.Available

    LaunchedEffect(input) {
        if (validation != DomainPresentation.SubdomainValidation.Valid) {
            availability = DomainAvailabilityState.Unknown
            checking = false
            return@LaunchedEffect
        }
        availability = DomainAvailabilityState.Checking
        checking = true
        delay(400)
        val subdomain = DomainPresentation.normalizeInput(input)
        provider.checkAvailability(subdomain).fold(
            onSuccess = { result ->
                checking = false
                availability = if (result.available) {
                    DomainAvailabilityState.Available(
                        DomainPresentation.fullAddress(subdomain, provider.addressSuffix),
                    )
                } else {
                    DomainAvailabilityState.Unavailable(
                        result.reason?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.claim_address_taken),
                    )
                }
            },
            onFailure = { failure ->
                checking = false
                availability = DomainAvailabilityState.Error(
                    failure.message?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.claim_address_check_failed),
                )
            },
        )
    }

    fun submitUpdate() {
        if (updating) return
        val subdomain = DomainPresentation.normalizeInput(input)
        updating = true
        scope.launch {
            provider.changeSubdomain(subdomain, selectedRegion.id).fold(
                onSuccess = { claimed ->
                    updating = false
                    confirming = false
                    successAddress = claimed.address
                },
                onFailure = { failure ->
                    updating = false
                    confirming = false
                    availability = DomainAvailabilityState.Error(
                        failure.message?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.claim_address_claim_failed),
                    )
                },
            )
        }
    }

    if (successAddress != null) {
        ClaimSubdomainSuccessDialog(
            subdomain = successAddress ?: "",
            onDismiss = {
                successAddress = null
                onBack()
            },
        )
    }

    if (confirming) {
        ClaimSubdomainConfirmDialog(
            subdomain = DomainPresentation.fullAddress(
                DomainPresentation.normalizeInput(input),
                provider.addressSuffix,
            ),
            region = selectedRegion,
            claiming = updating,
            onConfirm = { submitUpdate() },
            onDismiss = { if (!updating) confirming = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Icon(
            painter = painterResource(R.drawable.anvil_ic_globe),
            contentDescription = stringResource(R.string.profile_update_domain),
            tint = colors.highlight,
            modifier = Modifier.size(80.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.change_subdomain_title),
            style = AnvilTextStyles.Hero.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = 0.sp),
            color = colors.contrast,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.change_subdomain_subtitle),
            style = AnvilTextStyles.Body,
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(32.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card, RoundedCornerShape(16.dp))
                .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                .padding(20.dp),
        ) {
            Text(
                text = stringResource(R.string.change_subdomain_label_new),
                style = AnvilTextStyles.SectionLabel.copy(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    letterSpacing = 1.sp,
                ),
                color = colors.secondaryText,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(colors.button, RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = DomainPresentation.normalizeInput(it) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = AnvilTextStyles.Body.fontFamily,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        color = colors.primaryText,
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    decorationBox = { inner ->
                        if (input.isEmpty()) {
                            Text(
                                text = stringResource(R.string.change_subdomain_hint),
                                style = TextStyle(
                                    fontFamily = AnvilTextStyles.Body.fontFamily,
                                    fontSize = 18.sp,
                                    lineHeight = 24.sp,
                                ),
                                color = colors.secondaryText,
                            )
                        }
                        inner()
                    },
                )
                Text(
                    text = stringResource(R.string.change_subdomain_suffix),
                    style = AnvilTextStyles.Button.copy(fontSize = 16.sp),
                    color = colors.primaryText,
                )
            }

            val statusText: String?
            val statusColor: Color
            val statusIcon: Int?
            val currentAvailability = availability
            when {
                checking -> {
                    statusText = null
                    statusColor = colors.secondaryText
                    statusIcon = null
                }
                currentAvailability is DomainAvailabilityState.Available -> {
                    statusText = stringResource(
                        R.string.claim_subdomain_available,
                        DomainPresentation.normalizeInput(input),
                    )
                    statusColor = colors.highlight
                    statusIcon = R.drawable.anvil_ic_check_circle
                }
                currentAvailability is DomainAvailabilityState.Unavailable -> {
                    statusText = currentAvailability.reason
                    statusColor = colors.danger
                    statusIcon = R.drawable.anvil_ic_warning
                }
                currentAvailability is DomainAvailabilityState.Error -> {
                    statusText = currentAvailability.message
                    statusColor = colors.secondaryText
                    statusIcon = R.drawable.anvil_ic_info
                }
                validation is DomainPresentation.SubdomainValidation.Invalid &&
                    DomainPresentation.normalizeInput(input).isNotEmpty() -> {
                    statusText = stringResource(validation.error.messageRes)
                    statusColor = colors.danger
                    statusIcon = R.drawable.anvil_ic_warning
                }
                currentAddress != null -> {
                    statusText = stringResource(
                        R.string.change_subdomain_keep_current,
                        currentAddress?.subdomain.orEmpty(),
                    )
                    statusColor = colors.secondaryText
                    statusIcon = null
                }
                else -> {
                    statusText = provider.unavailableReason.takeIf { !provider.isConfigured }
                    statusColor = colors.secondaryText
                    statusIcon = if (!provider.isConfigured) R.drawable.anvil_ic_info else null
                }
            }

            if (checking) {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
            } else if (!statusText.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (statusIcon != null) {
                        Icon(
                            painter = painterResource(statusIcon),
                            contentDescription = stringResource(R.string.cd_availability_status),
                            tint = if (statusIcon == R.drawable.anvil_ic_check_circle) colors.primaryText else statusColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = statusText,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = statusColor,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.claim_subdomain_label_region),
                style = AnvilTextStyles.SectionLabel.copy(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    letterSpacing = 1.sp,
                ),
                color = colors.secondaryText,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RegionRadioLabel(
                    label = stringResource(R.string.claim_subdomain_region_us),
                    selected = selectedRegion == DomainPresentation.RegionOption.US,
                    onClick = { selectedRegionId = DomainPresentation.RegionOption.US.id },
                    modifier = Modifier.weight(1f),
                )
                RegionRadioLabel(
                    label = stringResource(R.string.claim_subdomain_region_eu),
                    selected = selectedRegion == DomainPresentation.RegionOption.EU,
                    onClick = { selectedRegionId = DomainPresentation.RegionOption.EU.id },
                    modifier = Modifier.weight(1f),
                )
                RegionRadioLabel(
                    label = stringResource(R.string.claim_subdomain_region_sg),
                    selected = selectedRegion == DomainPresentation.RegionOption.SG,
                    onClick = { selectedRegionId = DomainPresentation.RegionOption.SG.id },
                    modifier = Modifier.weight(1f),
                )
                RegionRadioLabel(
                    label = stringResource(R.string.claim_subdomain_region_br),
                    selected = selectedRegion == DomainPresentation.RegionOption.BR,
                    onClick = { selectedRegionId = DomainPresentation.RegionOption.BR.id },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x1AFF9800), RoundedCornerShape(12.dp))
                .border(1.dp, Color(0x33FF9800), RoundedCornerShape(12.dp))
                .padding(16.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_warning),
                contentDescription = stringResource(R.string.cd_warning),
                tint = Color(0xFFFF9800),
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.change_subdomain_warning_title),
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp),
                    color = Color(0xFFFF9800),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.change_subdomain_warning_text),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = colors.secondaryText,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card, RoundedCornerShape(16.dp))
                .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_clock),
                contentDescription = stringResource(R.string.cd_dns_info),
                tint = colors.primaryText,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.claim_subdomain_dns_title),
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.change_subdomain_dns_text),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = colors.secondaryText,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = { confirming = true },
                enabled = available != null && !checking && !updating,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.highlight,
                    contentColor = Color.Black,
                    disabledContainerColor = colors.highlight.copy(alpha = 0.4f),
                    disabledContentColor = Color.Black.copy(alpha = 0.55f),
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_check_circle),
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.change_subdomain_update_button),
                    style = AnvilTextStyles.Button,
                    color = Color.Black,
                )
            }
            if (updating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    color = colors.primaryText,
                    strokeWidth = 3.dp,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.action_cancel),
            style = AnvilTextStyles.BodySmall.copy(fontSize = 14.sp),
            color = colors.secondaryText,
            modifier = Modifier
                .clickable(enabled = !updating) { onBack() }
                .padding(horizontal = 24.dp, vertical = 12.dp),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
    }
}

private sealed interface DomainAvailabilityState {
    data object Unknown : DomainAvailabilityState
    data object Checking : DomainAvailabilityState
    data class Available(val address: String) : DomainAvailabilityState
    data class Unavailable(val reason: String) : DomainAvailabilityState
    data class Error(val message: String) : DomainAvailabilityState
}

@Composable
private fun RegionRadioLabel(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = modifier
            .height(56.dp)
            .background(colors.button, RoundedCornerShape(8.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.highlight else colors.border,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AnvilTextStyles.Button.copy(fontSize = 14.sp),
            color = if (selected) colors.primaryText else colors.secondaryText,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
