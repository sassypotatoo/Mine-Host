package com.example.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.MainViewModel
import com.example.R
import com.example.backend.BackendRegistry
import com.example.deeplink.referralLink
import com.example.referral.ReferralApplyResult
import com.example.referral.ReferralSummary
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recreated offline_ads_dialog.xml (AdMob offline fallback dialog).
 *
 * MineHost does not integrate ads, so this component is recreated for parity but is
 * intentionally not triggered by any MineHost flow. It never invents an advertiser
 * name or offline-session state; callers must supply real content.
 */
@Composable
fun OfflineAdsDialog(
    onDismissRequest: () -> Unit,
    advertiserName: String? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .clickable(onClick = onDismissRequest)
                    .padding(horizontal = 24.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_offline_icon),
                    contentDescription = stringResource(R.string.offline_dialog_image_description),
                    tint = Color.Unspecified,
                    modifier = Modifier.size(42.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.offline_dialog_text),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                )
                if (!advertiserName.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = advertiserName,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                        color = Color(0xFF757575),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * Recreated dialog_anonymous_logout.xml ("Lose your subscription/preferences?").
 *
 * MineHost has no guest subscription storage and no guest logout entry point, so this
 * reusable sheet is not triggered by a fake flow; it is ready for a real anonymous
 * account state when one exists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnonymousLogoutDialog(
    subscriptionActive: Boolean,
    onLinkAccount: () -> Unit,
    onSignOutAnyway: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.card,
        contentColor = colors.contrast,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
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
                    .size(72.dp)
                    .background(colors.cardTinted, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_logout),
                    contentDescription = null,
                    tint = colors.secondaryText,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(
                    if (subscriptionActive) R.string.profile_lose_subscription_title
                    else R.string.profile_lose_preferences_title,
                ),
                style = AnvilTextStyles.Hero.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    letterSpacing = 0.sp,
                ),
                color = colors.contrast,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(
                    if (subscriptionActive) R.string.profile_lose_subscription_desc
                    else R.string.profile_lose_preferences_desc,
                ),
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 21.sp),
                color = colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onLinkAccount,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.highlight,
                    contentColor = colors.background,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_link),
                    contentDescription = null,
                    tint = colors.background,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Link Account",
                    style = AnvilTextStyles.Button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    color = colors.background,
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onSignOutAnyway,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = colors.primaryText,
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
            ) {
                Text(
                    text = "Sign Out Anyway",
                    style = AnvilTextStyles.Button.copy(fontSize = 15.sp),
                    color = colors.primaryText,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.action_cancel),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.secondaryText,
                modifier = Modifier
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

/**
 * Recreated dialog_referral.xml (Invite friends).
 *
 * Loads the signed-in account's referral summary from BackendRegistry.referralRewards.
 * While the pending provider is bound no code, progress or reward is shown: the load
 * error is displayed honestly. Code creation, apply, copy and share only run on/with
 * real provider data.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferralDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onManageSubscription: () -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val provider = BackendRegistry.referralRewards
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<ReferralSummary?>(null) }
    var ownCode by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var codeInput by remember { mutableStateOf("") }
    var applying by remember { mutableStateOf(false) }
    var applied by remember { mutableStateOf<ReferralApplyResult?>(null) }

    LaunchedEffect(provider) {
        loading = true
        loadError = null
        provider.summary().fold(
            onSuccess = { result ->
                loading = false
                summary = result
                ownCode = result.code
            },
            onFailure = { failure ->
                loading = false
                loadError = failure.message?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.referral_error_load)
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.card,
        contentColor = colors.contrast,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.referral_sheet_title),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 23.sp),
                color = colors.primaryText,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.referral_sheet_subtitle),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = colors.secondaryText,
            )

            if (loading) {
                Spacer(Modifier.height(24.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = colors.secondaryText,
                    )
                }
            } else if (loadError != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = loadError.orEmpty(),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (summary != null) {
                val info = summary ?: ReferralSummary(null, 0, 0, null, false)

                if (info.lifetimeReward) {
                    Spacer(Modifier.height(18.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.cardElevated, RoundedCornerShape(14.dp))
                            .border(1.dp, colors.gold, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.referral_lifetime_title),
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp),
                            color = colors.primaryText,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.referral_lifetime_desc),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                            color = colors.secondaryText,
                        )
                        if (!info.rewardStatus.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.profile_manage_subscription),
                                style = AnvilTextStyles.Button.copy(fontSize = 13.sp),
                                color = colors.primaryText,
                                modifier = Modifier
                                    .background(colors.button, RoundedCornerShape(15.dp))
                                    .border(1.dp, colors.border, RoundedCornerShape(15.dp))
                                    .clickable(onClick = onManageSubscription)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.referral_your_code),
                    style = AnvilTextStyles.SectionLabel.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 1.1.sp,
                    ),
                    color = colors.secondaryText,
                )

                val code = ownCode
                if (code.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (creating) return@Button
                            creating = true
                            actionError = null
                            scope.launch {
                                provider.createCode().fold(
                                    onSuccess = { created ->
                                        creating = false
                                        ownCode = created
                                    },
                                    onFailure = { failure ->
                                        creating = false
                                        actionError = failure.message?.takeIf { it.isNotBlank() }
                                            ?: context.getString(R.string.referral_error_generic)
                                    },
                                )
                            }
                        },
                        enabled = !creating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(27.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.highlight,
                            contentColor = colors.primaryText,
                        ),
                    ) {
                        if (creating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = colors.primaryText,
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_star),
                                contentDescription = null,
                                tint = colors.primaryText,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.referral_create_code),
                                style = AnvilTextStyles.Button.copy(fontSize = 15.sp),
                                color = colors.primaryText,
                            )
                        }
                    }
                } else {
                    val link = referralLink(BuildConfig.MINEHOST_APP_LINKS_HOST, code)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.button, RoundedCornerShape(12.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = code,
                                style = AnvilTextStyles.CardTitle.copy(
                                    fontSize = 24.sp,
                                    lineHeight = 29.sp,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 4.sp,
                                ),
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = link,
                                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                                color = colors.secondaryText,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_copy),
                            contentDescription = stringResource(R.string.share_copy),
                            tint = colors.secondaryText,
                            modifier = Modifier
                                .size(36.dp)
                                .clickable {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("referral code", code))
                                    viewModel.showMessage(context.getString(R.string.referral_code_copied))
                                }
                                .padding(8.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val shareText = context.getString(R.string.referral_share_text_minehost, code, link)
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    shareIntent,
                                    context.getString(R.string.share_send),
                                ),
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(27.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.highlight,
                            contentColor = colors.primaryText,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_share),
                            contentDescription = null,
                            tint = colors.primaryText,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.share_send),
                            style = AnvilTextStyles.Button.copy(fontSize = 15.sp),
                            color = colors.primaryText,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.referral_how_it_works),
                    style = AnvilTextStyles.SectionLabel.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 1.1.sp,
                    ),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(12.dp))
                ReferralStep(1, R.string.referral_step1_title, R.string.referral_step1_desc)
                Spacer(Modifier.height(14.dp))
                ReferralStep(2, R.string.referral_step2_title, R.string.referral_step2_desc)
                Spacer(Modifier.height(14.dp))
                ReferralStep(3, R.string.referral_step3_title, R.string.referral_step3_desc, crown = true)

                if (info.target > 0) {
                    Spacer(Modifier.height(24.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.cardElevated, RoundedCornerShape(12.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.referral_progress_label),
                                style = AnvilTextStyles.SectionLabel.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    letterSpacing = 1.1.sp,
                                ),
                                color = colors.secondaryText,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(
                                    R.string.referral_progress_count,
                                    info.completed,
                                    info.target,
                                ),
                                style = AnvilTextStyles.Body.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.primaryText,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            repeat(info.target) { index ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .background(
                                            if (index < info.completed) colors.accent else colors.border,
                                            RoundedCornerShape(3.dp),
                                        ),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.referral_step3_desc),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = colors.secondaryText,
                        )
                        val status = info.rewardStatus
                        if (!status.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(R.drawable.anvil_ic_check_circle),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = status,
                                    style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                    color = colors.primaryText,
                                )
                            }
                        }
                    }
                }

                if (applied == null) {
                    Spacer(Modifier.height(24.dp))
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
                            .background(colors.button, RoundedCornerShape(12.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = codeInput,
                            onValueChange = {
                                codeInput = SubscriptionPresentation.normalizedReferralCode(it).take(12)
                                actionError = null
                            },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = AnvilTextStyles.Body.fontFamily,
                                fontSize = 15.sp,
                                color = colors.primaryText,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                autoCorrectEnabled = false,
                            ),
                            decorationBox = { inner ->
                                if (codeInput.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.referral_code_hint),
                                        style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                                        color = colors.secondaryText,
                                    )
                                }
                                inner()
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (applying) return@Button
                                val normalized = SubscriptionPresentation.normalizedReferralCode(codeInput)
                                if (!SubscriptionPresentation.isValidReferralCode(normalized)) {
                                    actionError = context.getString(R.string.referral_error_invalid_code)
                                    return@Button
                                }
                                applying = true
                                actionError = null
                                scope.launch {
                                    provider.applyCode(normalized).fold(
                                        onSuccess = { result ->
                                            applying = false
                                            applied = result
                                            codeInput = ""
                                            viewModel.showMessage(
                                                context.getString(
                                                    R.string.referral_code_applied_toast,
                                                    result.code,
                                                ),
                                            )
                                        },
                                        onFailure = { failure ->
                                            applying = false
                                            actionError = failure.message?.takeIf { it.isNotBlank() }
                                                ?: context.getString(R.string.referral_error_generic)
                                        },
                                    )
                                }
                            },
                            enabled = !applying && SubscriptionPresentation.isReferralSubmittable(codeInput),
                            modifier = Modifier.height(38.dp),
                            shape = RoundedCornerShape(19.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.button,
                                contentColor = colors.primaryText,
                                disabledContainerColor = colors.button,
                                disabledContentColor = colors.secondaryText,
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                        ) {
                            if (applying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primaryText,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.referral_apply),
                                    style = AnvilTextStyles.Button.copy(fontSize = 13.sp),
                                    color = colors.primaryText,
                                )
                            }
                        }
                    }
                    if (!actionError.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = actionError.orEmpty(),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                            color = colors.danger,
                        )
                    }
                } else {
                    Spacer(Modifier.height(24.dp))
                    val result = applied
                    if (result != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.cardElevated, RoundedCornerShape(12.dp))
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
                                text = context.getString(
                                    R.string.referral_code_applied,
                                    result.code,
                                    result.bonusDays,
                                ),
                                style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                                color = colors.primaryText,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.referral_terms),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun ReferralStep(
    number: Int,
    titleRes: Int,
    descriptionRes: Int,
    crown: Boolean = false,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(
                    if (crown) colors.gold.copy(alpha = 0.18f) else colors.cardElevated,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (crown) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_crown),
                    contentDescription = null,
                    tint = colors.gold,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text(
                    text = number.toString(),
                    style = AnvilTextStyles.Body.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.primaryText,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(titleRes),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = colors.contrast,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(descriptionRes),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
            )
        }
    }
}
