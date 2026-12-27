package com.example.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.backend.BackendRegistry
import com.example.domain.ClaimedDomain
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Recreated Anvil "Claim custom IP" screen (fragment_claim_address.xml).
 *
 * Validates the subdomain locally with the recovered rules, checks availability
 * through BackendRegistry.domains and only enables the claim CTA after a real
 * availability confirmation. With the pending domain backend bound every check
 * and claim fails honestly and the success screen is never shown with fake data.
 */
@Composable
fun ClaimAddressScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onCreateServer: () -> Unit = onBack,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val provider = BackendRegistry.domains

    var input by rememberSaveable { mutableStateOf("") }
    var selectedRegionId by rememberSaveable { mutableStateOf(DomainPresentation.RegionOption.US.id) }
    var availability by remember { mutableStateOf<ClaimAvailability>(ClaimAvailability.Unknown) }
    var checking by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var claiming by remember { mutableStateOf(false) }
    var claimError by remember { mutableStateOf<String?>(null) }
    var claimed by remember { mutableStateOf<ClaimedDomain?>(null) }

    val selectedRegion = DomainPresentation.RegionOption.fromId(selectedRegionId)
        ?: DomainPresentation.RegionOption.US
    val suffix = provider.addressSuffix?.let {
        if (it.startsWith(".")) it else ".$it"
    } ?: stringResource(R.string.claim_address_suffix)

    val validation = DomainPresentation.validate(input)
    val available = availability as? ClaimAvailability.Available

    LaunchedEffect(input) {
        if (validation != DomainPresentation.SubdomainValidation.Valid) {
            availability = ClaimAvailability.Unknown
            checking = false
            return@LaunchedEffect
        }
        availability = ClaimAvailability.Checking
        checking = true
        delay(400)
        val subdomain = DomainPresentation.normalizeInput(input)
        provider.checkAvailability(subdomain).fold(
            onSuccess = { result ->
                checking = false
                availability = if (result.available) {
                    ClaimAvailability.Available(
                        DomainPresentation.fullAddress(subdomain, provider.addressSuffix),
                    )
                } else {
                    ClaimAvailability.Unavailable(
                        result.reason?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.claim_address_taken),
                    )
                }
            },
            onFailure = { failure ->
                checking = false
                availability = ClaimAvailability.Error(
                    failure.message?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.claim_address_check_failed),
                )
            },
        )
    }

    fun submitClaim() {
        if (claiming) return
        val subdomain = DomainPresentation.normalizeInput(input)
        claiming = true
        claimError = null
        scope.launch {
            provider.claimAddress(subdomain, selectedRegion.id).fold(
                onSuccess = { domain ->
                    claiming = false
                    confirming = false
                    claimed = domain
                    viewModel.showMessage(context.getString(R.string.claim_address_attached_title))
                },
                onFailure = { failure ->
                    claiming = false
                    claimError = failure.message?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.claim_address_claim_failed)
                },
            )
        }
    }

    if (confirming) {
        ClaimAddressConfirmDialog(
            address = DomainPresentation.fullAddress(
                DomainPresentation.normalizeInput(input),
                provider.addressSuffix,
            ),
            region = selectedRegion,
            claiming = claiming,
            error = claimError,
            onConfirm = { submitClaim() },
            onDismiss = {
                if (!claiming) {
                    confirming = false
                    claimError = null
                }
            },
        )
    }

    val domain = claimed
    if (domain != null) {
        ClaimedAddressSuccess(
            domain = domain,
            onCopy = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("server address", domain.address))
                viewModel.showMessage(context.getString(R.string.claim_address_copied))
            },
            onCreateServer = onCreateServer,
            onDone = onBack,
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // Recovered bg_claim_glow: top-centered soft highlight glow.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(colors.highlight.copy(alpha = 0.12f), Color.Transparent),
                    ),
                ),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.anvil_logo_text),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier
                        .height(20.dp)
                        .width(117.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.claim_address_skip),
                    style = AnvilTextStyles.Button.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        letterSpacing = 1.sp,
                    ),
                    color = colors.secondaryText,
                    modifier = Modifier
                        .clickable { onBack() }
                        .padding(8.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 15.dp, bottom = 60.dp),
            ) {
                Text(
                    text = stringResource(R.string.claim_address_title),
                    style = AnvilTextStyles.Hero.copy(
                        fontFamily = AnvilTextStyles.Hero.fontFamily,
                        fontSize = 32.sp,
                        lineHeight = 34.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.claim_address_subtitle),
                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(24.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.card, RoundedCornerShape(20.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.claim_address_label),
                        style = AnvilTextStyles.SectionLabel.copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            letterSpacing = 1.1.sp,
                        ),
                        color = colors.secondaryText,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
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
                                fontSize = 17.sp,
                                lineHeight = 22.sp,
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
                                        text = stringResource(R.string.claim_address_input_hint),
                                        style = TextStyle(
                                            fontFamily = AnvilTextStyles.Body.fontFamily,
                                            fontSize = 17.sp,
                                            lineHeight = 22.sp,
                                        ),
                                        color = colors.secondaryText,
                                    )
                                }
                                inner()
                            },
                        )
                        Text(
                            text = suffix,
                            style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                            color = colors.secondaryText,
                        )
                    }

                    val availabilityText: String
                    val availabilityColor: Color
                    val currentAvailability = availability
                    when {
                        checking -> {
                            availabilityText = stringResource(R.string.claim_address_checking)
                            availabilityColor = colors.secondaryText
                        }
                        currentAvailability is ClaimAvailability.Available -> {
                            availabilityText = stringResource(
                                R.string.claim_address_available,
                                DomainPresentation.normalizeInput(input),
                            )
                            availabilityColor = colors.highlight
                        }
                        currentAvailability is ClaimAvailability.Unavailable -> {
                            availabilityText = currentAvailability.reason
                            availabilityColor = colors.danger
                        }
                        currentAvailability is ClaimAvailability.Error -> {
                            availabilityText = currentAvailability.message
                            availabilityColor = colors.danger
                        }
                        validation is DomainPresentation.SubdomainValidation.Invalid &&
                            DomainPresentation.normalizeInput(input).isNotEmpty() -> {
                            availabilityText = stringResource(validation.error.messageRes)
                            availabilityColor = colors.danger
                        }
                        else -> {
                            availabilityText = stringResource(R.string.claim_address_hint_short)
                            availabilityColor = colors.secondaryText
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = availabilityText,
                        style = AnvilTextStyles.BodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = availabilityColor,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.claim_address_region_label),
                            style = AnvilTextStyles.SectionLabel.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 1.1.sp,
                            ),
                            color = colors.secondaryText,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.claim_address_ping_hint),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                            color = colors.secondaryText,
                        )
                    }

                    DomainPresentation.RegionOption.ordered.forEach { region ->
                        Spacer(Modifier.height(10.dp))
                        RegionCard(
                            region = region,
                            selected = region == selectedRegion,
                            onClick = { selectedRegionId = region.id },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x1AFF9800), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0x33FF9800), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_warning),
                        contentDescription = stringResource(R.string.cd_warning),
                        tint = colors.warn,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.claim_address_locked_title),
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp),
                            color = colors.primaryText,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.claim_address_locked_body),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 16.sp),
                            color = colors.secondaryText,
                        )
                    }
                }

                val unavailableReason = provider.unavailableReason?.takeIf { !provider.isConfigured }
                if (!unavailableReason.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.card, RoundedCornerShape(12.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_info),
                            contentDescription = null,
                            tint = colors.secondaryText,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = unavailableReason,
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                            color = colors.secondaryText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, colors.background),
                        ),
                    )
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
            ) {
                Button(
                    onClick = {
                        claimError = null
                        confirming = true
                    },
                    enabled = available != null && !checking && !claiming,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.highlight,
                        contentColor = Color.Black,
                        disabledContainerColor = colors.highlight.copy(alpha = 0.4f),
                        disabledContentColor = Color.Black.copy(alpha = 0.55f),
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
                            text = stringResource(R.string.claim_address_cta),
                            style = AnvilTextStyles.Button.copy(
                                fontSize = 15.sp,
                                letterSpacing = 0.9.sp,
                            ),
                            color = Color.Black,
                        )
                    }
                }
            }
        }
    }
}

private sealed interface ClaimAvailability {
    data object Unknown : ClaimAvailability
    data object Checking : ClaimAvailability
    data class Available(val address: String) : ClaimAvailability
    data class Unavailable(val reason: String) : ClaimAvailability
    data class Error(val message: String) : ClaimAvailability
}

@Composable
private fun RegionCard(
    region: DomainPresentation.RegionOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardElevated, RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.highlight else colors.border,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = region.flag,
            style = AnvilTextStyles.Body.copy(fontSize = 22.sp, lineHeight = 26.sp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(region.nameRes),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 19.sp),
                color = colors.primaryText,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = stringResource(region.locationRes),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
            )
        }
        // No real ping probe is implemented (and no claimed host exists while the
        // backend is unbound), so the recovered failed indicator is shown instead
        // of fabricating a latency or a BEST pill.
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(colors.border, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.claim_address_ping_failed),
            style = AnvilTextStyles.BodySmall.copy(
                fontFamily = AnvilTextStyles.Body.fontFamily,
                fontSize = 12.sp,
            ),
            color = colors.secondaryText,
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .border(
                    width = if (selected) 2.dp else 1.5.dp,
                    color = if (selected) colors.highlight else colors.secondaryText,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(colors.highlight, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun ClaimedAddressSuccess(
    domain: ClaimedDomain,
    onCopy: () -> Unit,
    onCreateServer: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 96.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .background(colors.highlight.copy(alpha = 0.18f), CircleShape)
                .border(1.dp, colors.highlight.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_check),
                contentDescription = null,
                tint = colors.highlight,
                modifier = Modifier.size(44.dp),
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.claim_address_success_title),
            style = AnvilTextStyles.Hero.copy(
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = 0.sp,
            ),
            color = colors.contrast,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.claim_address_success_subtitle),
            style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card, RoundedCornerShape(14.dp))
                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = domain.address,
                style = AnvilTextStyles.CardTitle.copy(
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                color = colors.highlight,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.claim_address_copy),
                style = AnvilTextStyles.Button.copy(fontSize = 12.sp, letterSpacing = 0.6.sp),
                color = colors.primaryText,
                modifier = Modifier
                    .background(colors.cardElevated, RoundedCornerShape(10.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onCopy)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card, RoundedCornerShape(14.dp))
                .border(1.dp, colors.highlight, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_bolt),
                contentDescription = null,
                tint = colors.highlight,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.claim_address_attached_title) + " " +
                    stringResource(R.string.claim_address_attached_body),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = colors.secondaryText,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.claim_address_dns_note),
            style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onCreateServer,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.highlight,
                contentColor = Color.Black,
            ),
        ) {
            Text(
                text = stringResource(R.string.claim_address_create_server),
                style = AnvilTextStyles.Button.copy(fontSize = 15.sp, letterSpacing = 0.9.sp),
                color = Color.Black,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.claim_address_got_it),
            style = AnvilTextStyles.Button.copy(fontSize = 13.sp, letterSpacing = 1.sp),
            color = colors.secondaryText,
            modifier = Modifier
                .clickable(onClick = onDone)
                .padding(10.dp),
        )
    }
}
