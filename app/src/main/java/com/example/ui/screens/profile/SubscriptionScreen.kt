package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.backend.BackendRegistry
import com.example.billing.SubscriptionCatalog
import com.example.billing.SubscriptionPlanOffer
import com.example.billing.SubscriptionPromoOffer
import com.example.billing.SubscriptionRestoreResult
import com.example.billing.TrialTimelineDetails
import com.example.referral.ReferralApplyResult
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Recreated Anvil subscription screen (fragment_subscription.xml + view_trial_timeline.xml
 * + view_referral_code_entry.xml) backed by the real MineHost entitlement contract.
 *
 * Plan prices, trial timeline, promotional header and referral rewards come from the
 * production billing/referral backends. Until those are bound (BackendRegistry defaults),
 * the plan prices show the recovered "Unavailable" state, the trial/promo sections stay
 * hidden (no fabricated offer), and every purchase/restore/apply action surfaces the
 * honest backend-unavailable message instead of faking a subscription or reward.
 */
@Composable
fun SubscriptionScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val unavailablePrice = stringResource(R.string.subscription_price_unavailable)
    val referralProvider = BackendRegistry.referralRewards

    var selectedPlan by rememberSaveable { mutableStateOf(SubscriptionPresentation.DEFAULT_PLAN) }
    var catalog by remember { mutableStateOf<SubscriptionCatalog?>(null) }
    var catalogFailed by remember { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf<String?>(null) }
    var referralExpanded by rememberSaveable { mutableStateOf(false) }
    var referralInput by rememberSaveable { mutableStateOf("") }
    var referralError by remember { mutableStateOf<String?>(null) }
    var referralApplied by remember { mutableStateOf<ReferralApplyResult?>(null) }
    var referralBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        BackendRegistry.subscriptionBilling.catalog().fold(
            onSuccess = {
                catalog = it
                catalogFailed = false
            },
            onFailure = {
                catalog = null
                catalogFailed = true
            },
        )
    }

    fun purchase() {
        if (busyAction != null) return
        busyAction = "purchase"
        scope.launch {
            val result = BackendRegistry.subscriptionBilling.purchase(
                SubscriptionPresentation.selectedPlanId(selectedPlan),
            )
            busyAction = null
            result.fold(
                onSuccess = {
                    viewModel.showMessage(context.getString(R.string.subscription_purchase_success))
                },
                onFailure = { failure ->
                    viewModel.showMessage(failure.message ?: context.getString(R.string.subscription_unable_load_pricing))
                },
            )
        }
    }

    fun restore() {
        if (busyAction != null) return
        busyAction = "restore"
        scope.launch {
            val result = BackendRegistry.subscriptionBilling.restorePurchases()
            busyAction = null
            result.fold(
                onSuccess = { outcome ->
                    when (outcome) {
                        SubscriptionRestoreResult.Restored ->
                            viewModel.showMessage(context.getString(R.string.subscription_restore_success))
                        SubscriptionRestoreResult.NoActiveSubscription ->
                            viewModel.showMessage(context.getString(R.string.subscription_no_active_subscription))
                    }
                },
                onFailure = { failure ->
                    viewModel.showMessage(failure.message ?: context.getString(R.string.subscription_unable_load_pricing))
                },
            )
        }
    }

    fun submitReferral() {
        if (referralBusy) return
        val code = SubscriptionPresentation.normalizedReferralCode(referralInput)
        if (!SubscriptionPresentation.isValidReferralCode(code)) {
            referralError = context.getString(R.string.referral_error_invalid_code)
            return
        }
        referralError = null
        referralBusy = true
        scope.launch {
            val result = referralProvider.applyCode(code)
            referralBusy = false
            result.fold(
                onSuccess = { applied ->
                    referralApplied = applied
                    referralExpanded = false
                    referralInput = ""
                    viewModel.showMessage(context.getString(R.string.referral_code_applied_toast, applied.code))
                },
                onFailure = { failure ->
                    referralError = failure.message ?: context.getString(R.string.referral_error_generic)
                },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 160.dp),
        ) {
            SubscriptionHeader(
                onBack = onBack,
                onHelp = { viewModel.showMessage(context.getString(R.string.subscription_help_coming_soon)) },
            )

            catalog?.promo?.let { promo ->
                PromoHeader(promo)
            }

            Text(
                text = stringResource(R.string.onboarding_choose_plan),
                style = AnvilTextStyles.SectionLabel.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 1.1.sp,
                ),
                color = colors.secondaryText,
                modifier = Modifier.padding(start = 20.dp, top = 28.dp),
            )

            val monthly = catalog?.monthly
            val yearly = catalog?.yearly
            PlanCards(
                monthly = monthly,
                yearly = yearly,
                selectedPlan = selectedPlan,
                unavailablePrice = unavailablePrice,
                discountBadge = catalog?.discountBadge,
                onSelect = { selectedPlan = it },
            )

            if (catalogFailed) {
                Text(
                    text = stringResource(R.string.subscription_unable_load_pricing),
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
                )
            }

            catalog?.promoRenewalNote?.let { note ->
                Text(
                    text = note,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 10.dp),
                )
            }

            catalog?.billingInfo?.let { info ->
                Text(
                    text = info,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                    modifier = Modifier.padding(start = 20.dp, top = 10.dp),
                )
            }

            catalog?.trialTimeline?.let { timeline ->
                TrialTimelineSection(
                    timeline = timeline,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
                )
            }

            ReferralEntrySection(
                expanded = referralExpanded,
                input = referralInput,
                busy = referralBusy,
                error = referralError,
                applied = referralApplied,
                helper = if (!referralProvider.isConfigured) referralProvider.unavailableReason else null,
                onToggle = {
                    referralExpanded = !referralExpanded
                    referralError = null
                },
                onInputChange = { raw ->
                    referralInput = raw.uppercase().take(12)
                    referralError = null
                },
                onSubmit = { submitReferral() },
            )

            FeaturesHeader()
            PremiumFeaturesCard()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_terms_of_service).uppercase(),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, letterSpacing = 0.55.sp),
                    color = colors.secondaryText,
                    modifier = Modifier
                        .clickable {
                            viewModel.showMessage("Terms of Service is not available in this build.")
                        }
                        .padding(4.dp),
                )
                Text(
                    text = "•",
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Text(
                    text = stringResource(R.string.label_privacy_policy).uppercase(),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, letterSpacing = 0.55.sp),
                    color = colors.secondaryText,
                    modifier = Modifier
                        .clickable {
                            viewModel.showMessage("Privacy Policy is not available in this build.")
                        }
                        .padding(4.dp),
                )
            }
        }

        // Recovered buttonGradient (gradient_button_fade): transparent top to background bottom.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(colors.background.copy(alpha = 0f), colors.background),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = { purchase() },
                enabled = busyAction == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.highlight,
                    contentColor = Color.Black,
                    disabledContainerColor = colors.highlight.copy(alpha = 0.6f),
                    disabledContentColor = Color.Black.copy(alpha = 0.6f),
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            ) {
                if (busyAction == "purchase") {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.Black,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.upgrade_to_supporter),
                        style = AnvilTextStyles.Button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_arrow_forward),
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.subscription_restore_purchases),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.secondaryText,
                modifier = Modifier
                    .clickable(enabled = busyAction == null) { restore() }
                    .padding(8.dp),
            )
        }
    }
}

@Composable
private fun SubscriptionHeader(
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.125f),
                            Color.White.copy(alpha = 0.0625f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_close),
                        contentDescription = stringResource(R.string.cd_close),
                        tint = colors.primaryText,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clickable(onClick = onHelp)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.subscription_help),
                        style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                        color = colors.secondaryText,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.highlightTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_crown),
                    contentDescription = stringResource(R.string.subscription_crown_icon_desc),
                    tint = colors.highlight,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.onboarding_premium_eyebrow),
                style = AnvilTextStyles.SectionLabel.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 1.65.sp,
                ),
                color = colors.highlight,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.subscription_title),
                style = AnvilTextStyles.ScreenTitle.copy(
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.primaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.subscription_subtitle),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}

@Composable
private fun PromoHeader(promo: SubscriptionPromoOffer) {
    val colors = AnvilThemeTokens.colors
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(promo.endsAtMillis) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val countdown = SubscriptionPresentation.countdown(promo.endsAtMillis - nowMillis)
    val colonStyle = AnvilTextStyles.Body.copy(
        fontSize = 30.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
    )
    val digitStyle = AnvilTextStyles.Body.copy(
        fontSize = 30.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    )
    val unitStyle = AnvilTextStyles.SectionLabel.copy(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.8.sp,
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        listOf(
                            colors.accent.copy(alpha = 0.20f),
                            colors.accent.copy(alpha = 0.0625f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(1.5.dp)
                        .background(colors.accent),
                )
                Text(
                    text = promo.chip,
                    style = AnvilTextStyles.SectionLabel.copy(
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        letterSpacing = 3.1.sp,
                    ),
                    color = colors.primaryText,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(1.5.dp)
                        .background(colors.accent),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = promo.percentLabel,
                style = AnvilTextStyles.ScreenTitle.copy(
                    fontSize = 64.sp,
                    lineHeight = 66.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-2.56).sp,
                ),
                color = colors.accent,
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = promo.title,
                style = AnvilTextStyles.Hero.copy(fontSize = 24.sp, lineHeight = 28.sp),
                color = colors.primaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = promo.subtitle,
                style = AnvilTextStyles.HeroSubtitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(
                    if (countdown.days == 0L) R.string.promo_bf_last_day_label else R.string.promo_bf_offer_ends,
                ).uppercase(),
                style = AnvilTextStyles.SectionLabel.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 1.54.sp,
                ),
                color = colors.secondaryText,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CountdownColumn(
                    value = SubscriptionPresentation.twoDigits(countdown.days),
                    unit = stringResource(R.string.promo_bf_unit_days),
                    digitStyle = digitStyle,
                    unitStyle = unitStyle,
                )
                Text(":", style = colonStyle, color = colors.accent, modifier = Modifier.padding(horizontal = 2.dp))
                CountdownColumn(
                    value = SubscriptionPresentation.twoDigits(countdown.hours),
                    unit = stringResource(R.string.promo_bf_unit_hours),
                    digitStyle = digitStyle,
                    unitStyle = unitStyle,
                )
                Text(":", style = colonStyle, color = colors.accent, modifier = Modifier.padding(horizontal = 2.dp))
                CountdownColumn(
                    value = SubscriptionPresentation.twoDigits(countdown.minutes),
                    unit = stringResource(R.string.promo_bf_unit_minutes),
                    digitStyle = digitStyle,
                    unitStyle = unitStyle,
                )
                Text(":", style = colonStyle, color = colors.accent, modifier = Modifier.padding(horizontal = 2.dp))
                CountdownColumn(
                    value = SubscriptionPresentation.twoDigits(countdown.seconds),
                    unit = stringResource(R.string.promo_bf_unit_seconds),
                    digitStyle = digitStyle,
                    unitStyle = unitStyle,
                )
            }
        }
    }
}

@Composable
private fun CountdownColumn(
    value: String,
    unit: String,
    digitStyle: androidx.compose.ui.text.TextStyle,
    unitStyle: androidx.compose.ui.text.TextStyle,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier.width(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = value, style = digitStyle, color = colors.primaryText, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(
            text = unit.uppercase(),
            style = unitStyle,
            color = colors.secondaryText,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlanCards(
    monthly: SubscriptionPlanOffer?,
    yearly: SubscriptionPlanOffer?,
    selectedPlan: SubscriptionPresentation.PlanSelection,
    unavailablePrice: String,
    discountBadge: String?,
    onSelect: (SubscriptionPresentation.PlanSelection) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        PlanCard(
            label = stringResource(R.string.onboarding_plan_monthly),
            offer = monthly,
            selected = selectedPlan == SubscriptionPresentation.PlanSelection.MONTHLY,
            unavailablePrice = unavailablePrice,
            selectDescription = stringResource(R.string.subscription_select_monthly),
            onClick = { onSelect(SubscriptionPresentation.PlanSelection.MONTHLY) },
            modifier = Modifier.weight(1f),
        )
        Box(modifier = Modifier.weight(1f)) {
            PlanCard(
                label = stringResource(R.string.onboarding_plan_yearly),
                offer = yearly,
                selected = selectedPlan == SubscriptionPresentation.PlanSelection.YEARLY,
                unavailablePrice = unavailablePrice,
                selectDescription = stringResource(R.string.subscription_select_yearly),
                onClick = { onSelect(SubscriptionPresentation.PlanSelection.YEARLY) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (!discountBadge.isNullOrBlank()) {
                Text(
                    text = discountBadge,
                    style = AnvilTextStyles.SectionLabel.copy(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.8.sp,
                    ),
                    color = AnvilThemeTokens.colors.highlight,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-10).dp)
                        .clip(RoundedCornerShape(50))
                        .background(AnvilThemeTokens.colors.highlight.copy(alpha = 0.2f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun PlanCard(
    label: String,
    offer: SubscriptionPlanOffer?,
    selected: Boolean,
    unavailablePrice: String,
    selectDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.card)
            .border(2.dp, if (selected) colors.highlight else colors.border, shape)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = AnvilTextStyles.SectionLabel.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.88.sp,
                    ),
                    color = colors.secondaryText,
                    modifier = Modifier.weight(1f),
                )
                RadioIndicator(selected = selected, description = selectDescription)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = SubscriptionPresentation.priceLabel(offer, unavailablePrice),
                style = AnvilTextStyles.ScreenTitle.copy(
                    fontSize = 22.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp,
                ),
                color = colors.primaryText,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            SubscriptionPresentation.subtitle(offer)?.let { subtitle ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                    color = colors.secondaryText,
                )
            }
        }
        SubscriptionPresentation.bandLabel(offer)?.let { band ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 2.dp, bottom = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.cardTinted)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = band,
                    style = AnvilTextStyles.BodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.72.sp,
                    ),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                )
            }
        }
        SubscriptionPresentation.trialLabel(offer)?.let { trial ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 2.dp, bottom = 2.dp)
                    .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                    .background(colors.highlight)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = trial,
                    style = AnvilTextStyles.BodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.72.sp,
                    ),
                    color = colors.card,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RadioIndicator(selected: Boolean, description: String) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) colors.highlight else Color.Transparent)
            .border(2.dp, if (selected) colors.highlight else colors.border, CircleShape)
            .semanticsRadio(selected, description),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.card),
            )
        }
    }
}

private fun Modifier.semanticsRadio(selected: Boolean, description: String): Modifier =
    this.then(
        Modifier.semantics {
            this.contentDescription = description
            this.selected = selected
        },
    )

@Composable
private fun TrialTimelineSection(
    timeline: TrialTimelineDetails,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.trial_timeline_header),
            style = AnvilTextStyles.SectionLabel.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 1.1.sp,
            ),
            color = colors.secondaryText,
            modifier = Modifier.padding(start = 6.dp),
        )
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.card)
                .padding(14.dp),
        ) {
            TrialTimelineRow(
                text = timeline.todayText,
                iconRes = R.drawable.anvil_ic_crown,
                active = true,
                showLine = true,
                lineColor = colors.highlight,
            )
            TrialTimelineRow(
                text = timeline.reminderText,
                iconRes = R.drawable.anvil_ic_notifications,
                active = false,
                showLine = true,
                lineColor = colors.border,
            )
            TrialTimelineRow(
                text = timeline.chargeText,
                iconRes = R.drawable.anvil_ic_star,
                active = false,
                showLine = false,
                lineColor = colors.border,
            )
        }
    }
}

@Composable
private fun TrialTimelineRow(
    text: String,
    iconRes: Int,
    active: Boolean,
    showLine: Boolean,
    lineColor: Color,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        Column(
            modifier = Modifier
                .width(22.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (active) colors.highlight else colors.card)
                    .border(2.dp, if (active) colors.highlight else colors.highlight, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (active) colors.card else colors.highlight,
                    modifier = Modifier.size(12.dp),
                )
            }
            if (showLine) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp)
                        .width(2.dp)
                        .background(lineColor),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
            color = colors.secondaryText,
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp, bottom = if (showLine) 16.dp else 0.dp),
        )
    }
}

@Composable
private fun ReferralEntrySection(
    expanded: Boolean,
    input: String,
    busy: Boolean,
    error: String?,
    applied: ReferralApplyResult?,
    helper: String?,
    onToggle: () -> Unit,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 2.dp),
    ) {
        if (applied != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.button)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_check_circle),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.referral_code_applied, applied.code, applied.bonusDays),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = colors.primaryText,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.referral_have_code_link),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.primaryText,
                textAlign = TextAlign.Center,
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
            ) {
                Text(
                    text = stringResource(R.string.referral_have_code),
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.button)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = input,
                            onValueChange = onInputChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = AnvilTextStyles.Body.copy(
                                fontSize = 15.sp,
                                color = colors.primaryText,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (input.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.referral_code_hint),
                                            style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                                            color = colors.secondaryText,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.height(38.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            val enabled = SubscriptionPresentation.isReferralSubmittable(input)
                            Box(
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(30.dp))
                                    .background(colors.button)
                                    .border(1.dp, colors.border, RoundedCornerShape(30.dp))
                                    .clickable(enabled = enabled, onClick = onSubmit)
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.referral_apply),
                                    style = AnvilTextStyles.Button.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (enabled) colors.accent else colors.secondaryText,
                                )
                            }
                        }
                    }
                }
                if (!helper.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = helper,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = colors.secondaryText,
                    )
                }
                if (!error.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = error,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = colors.danger,
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun FeaturesHeader() {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier.padding(start = 20.dp, top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_crown),
            contentDescription = stringResource(R.string.subscription_star_icon_desc),
            tint = colors.highlight,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.subscription_whats_included).uppercase(),
            style = AnvilTextStyles.SectionLabel.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 1.1.sp,
            ),
            color = colors.secondaryText,
        )
    }
}

@Composable
private fun PremiumFeaturesCard() {
    val colors = AnvilThemeTokens.colors
    val discordColor = Color(0xFF5865F2)
    val features = listOf(
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_link,
            title = stringResource(R.string.profile_custom_subdomain),
            description = stringResource(R.string.subscription_feature_subdomain_desc),
            iconDescription = stringResource(R.string.subscription_globe_icon_desc),
            containerColor = colors.highlightTint,
            tint = colors.highlight,
        ),
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_video,
            title = stringResource(R.string.subscription_feature_no_ads),
            description = stringResource(R.string.subscription_feature_no_ads_desc),
            iconDescription = stringResource(R.string.subscription_feature_no_ads),
            containerColor = colors.highlightTint,
            tint = colors.highlight,
        ),
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_shield,
            title = stringResource(R.string.subscription_feature_ddos),
            description = stringResource(R.string.subscription_feature_ddos_desc),
            iconDescription = stringResource(R.string.subscription_shield_icon_desc),
            containerColor = colors.highlightTint,
            tint = colors.highlight,
        ),
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_timer,
            title = stringResource(R.string.subscription_feature_priority),
            description = stringResource(R.string.subscription_feature_priority_desc),
            iconDescription = stringResource(R.string.subscription_timer_icon_desc),
            containerColor = colors.highlightTint,
            tint = colors.highlight,
        ),
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_web_dashboard,
            title = stringResource(R.string.profile_web_dashboard),
            description = stringResource(R.string.subscription_feature_dashboard_desc),
            iconDescription = stringResource(R.string.subscription_dashboard_icon_desc),
            containerColor = colors.highlightTint,
            tint = colors.highlight,
        ),
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_contrast,
            title = stringResource(R.string.subscription_feature_themes),
            description = stringResource(R.string.subscription_feature_themes_desc),
            iconDescription = stringResource(R.string.subscription_themes_icon_desc),
            containerColor = colors.highlightTint,
            tint = colors.highlight,
        ),
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_stack,
            title = stringResource(R.string.subscription_feature_java),
            description = stringResource(R.string.subscription_feature_java_desc),
            iconDescription = stringResource(R.string.subscription_java_icon_desc),
            containerColor = colors.highlightTint,
            tint = colors.highlight,
        ),
        FeatureInfo(
            iconRes = R.drawable.anvil_ic_discord,
            title = stringResource(R.string.subscription_feature_discord),
            description = stringResource(R.string.subscription_feature_discord_desc),
            iconDescription = stringResource(R.string.subscription_discord_icon_desc),
            containerColor = Color(0x1A5865F2),
            tint = discordColor,
        ),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card),
    ) {
        features.forEachIndexed { index, feature ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(feature.containerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(feature.iconRes),
                        contentDescription = feature.iconDescription,
                        tint = feature.tint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = feature.title,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = feature.description,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = colors.secondaryText,
                    )
                }
            }
            if (index < features.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 74.dp)
                        .height(1.dp)
                        .background(colors.border),
                )
            }
        }
    }
}

private data class FeatureInfo(
    val iconRes: Int,
    val title: String,
    val description: String,
    val iconDescription: String,
    val containerColor: Color,
    val tint: Color,
)