package com.example.ui.screens.profile

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.R
import com.example.auth.AuthState
import com.example.backend.BackendRegistry
import com.example.feedback.FeedbackDeviceInfo
import com.example.server.isBlocking
import com.example.ui.components.AnvilCard
import com.example.ui.screens.feedback.FeedbackSheet
import com.example.ui.screens.transfer.PcTransferSheet
import com.example.ui.screens.webdashboard.WebDashboardSheet
import com.example.ui.components.AnvilChip
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import com.example.updates.AppUpdateInfo
import com.example.updates.AppUpdateRequiredScreen
import com.example.updates.AppUpdateSheet
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Recreated Anvil profile screen (fragment_profile.xml) backed by real MineHost state.
 * Rows that need backends MineHost does not have (web dashboard, storage cleanup, feedback,
 * Discord role, account deletion, premium subscription) use provider-gated sheets or honest
 * messaging instead of faked data; local rows are wired to real screens.
 */
@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onNavigateToAppSettings: () -> Unit,
    onNavigateToAccount: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onRequestTutorialReplay: () -> Unit = {},
    onNavigateToFaqLicenses: () -> Unit = {},
    onNavigateToBackups: () -> Unit = {},
    onNavigateToSignUp: () -> Unit = {},
    onNavigateToLinkAccount: () -> Unit = {},
    onNavigateToSubscription: () -> Unit = {},
    onNavigateToChangeSubdomain: () -> Unit = {},
    onNavigateToClaimAddress: () -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val authState by viewModel.authState.collectAsState()
    val settings by viewModel.appSettings.collectAsState()
    val identity = ProfilePresentation.identity(authState)
    val serverStatus by viewModel.status.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val pcTransferState by BackendRegistry.pcTransfer.snapshot.collectAsState()
    val scope = rememberCoroutineScope()
    var showThemeSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var showPcTransferSheet by remember { mutableStateOf(false) }
    var showWebDashboardSheet by remember { mutableStateOf(false) }
    var showFeedbackSheet by remember { mutableStateOf(false) }
    val signedInEmail = (authState as? AuthState.SignedIn)
        ?.session?.user?.email?.trim()?.takeIf { it.isNotEmpty() }
    val feedbackDeviceInfo = remember(profiles) {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        val phoneModel = when {
            manufacturer.isNotEmpty() && model.isNotEmpty() &&
                !model.startsWith(manufacturer, ignoreCase = true) -> "$manufacturer $model"
            model.isNotEmpty() -> model
            manufacturer.isNotEmpty() -> manufacturer
            else -> null
        }
        FeedbackDeviceInfo(
            phoneModel = phoneModel,
            androidVersion = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS?.firstOrNull(),
            localeLanguageTag = Locale.getDefault().toLanguageTag(),
            serverTypes = profiles.map { it.engineId }.filter { it.isNotBlank() }.distinct(),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Recovered 60dp header strip with bg_profile_header_overlay fade.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(114.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .background(colors.border),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, colors.background),
                            ),
                        ),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 26.dp)
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(colors.card),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_person),
                    contentDescription = "Profile",
                    tint = colors.secondaryText,
                    modifier = Modifier.size(44.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = identity.title,
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
            color = colors.primaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = identity.provider,
            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(10.dp))
        AnvilChip(
            text = ProfilePresentation.LOCAL_TIER_BADGE,
            containerColor = colors.cardTinted,
            borderColor = colors.border,
            textColor = colors.secondaryText,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            // Recovered accountStatusCard: honest local-build status, no upgrade flow exists.
            AnvilCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                contentPadding = PaddingValues(20.dp),
            ) {
                Text(
                    text = ProfilePresentation.ACCOUNT_STATUS_LABEL,
                    style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.0.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = ProfilePresentation.LOCAL_BUILD_TITLE,
                    style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = ProfilePresentation.LOCAL_BUILD_DESC,
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.border),
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_info),
                        contentDescription = null,
                        tint = colors.secondaryText,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (identity.signedIn) {
                            "Signed in with Google via Supabase"
                        } else {
                            "Optional Google sign-in is not required for local servers"
                        },
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            SectionLabel("ACCOUNT")
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
            ) {
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_email,
                    title = ProfilePresentation.SIGN_IN_METHOD_TITLE,
                    subtitle = identity.provider,
                    onClick = onNavigateToAccount,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_person,
                    title = "Account",
                    subtitle = if (identity.signedIn) "Manage your signed-in account" else "Google sign-in and referral attribution",
                    onClick = onNavigateToAccount,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_crown,
                    title = "Upgrade to Premium",
                    subtitle = "Subscription plans and referral code (backend pending)",
                    onClick = onNavigateToSubscription,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_globe,
                    title = context.getString(R.string.profile_custom_subdomain),
                    subtitle = context.getString(R.string.profile_subdomain_address) + " (backend pending)",
                    onClick = onNavigateToChangeSubdomain,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_location_pin,
                    title = context.getString(R.string.claim_address_title),
                    subtitle = "Permanent custom server IP (backend pending)",
                    onClick = onNavigateToClaimAddress,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_person,
                    title = "Create account",
                    subtitle = "Email sign-up UI (backend pending)",
                    onClick = onNavigateToSignUp,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_key,
                    title = "Link account",
                    subtitle = "Keep your subscription across devices (backend pending)",
                    onClick = onNavigateToLinkAccount,
                )
                CardDivider()
                ProfileRow(
                    vector = Icons.Outlined.Notifications,
                    title = "Notifications",
                    subtitle = "Server, crash, backup, and plugin alerts",
                    onClick = onNavigateToNotifications,
                )
            }

            SectionLabel("SETTINGS")
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
            ) {
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_web_dashboard,
                    title = ProfilePresentation.WEB_DASHBOARD_TITLE,
                    subtitle = ProfilePresentation.WEB_DASHBOARD_DESC,
                    trailingIconRes = R.drawable.anvil_ic_open_in_new,
                    onClick = { showWebDashboardSheet = true },
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_cloud_upload,
                    title = ProfilePresentation.BACKUPS_TITLE,
                    subtitle = ProfilePresentation.LOCAL_BACKUPS_DESC,
                    onClick = onNavigateToBackups,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_bench_storage,
                    title = ProfilePresentation.STORAGE_TITLE,
                    subtitle = ProfilePresentation.STORAGE_DESC,
                    onClick = { viewModel.showMessage(ProfilePresentation.STORAGE_UNAVAILABLE) },
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_monitor,
                    title = ProfilePresentation.TRUSTED_COMPUTERS_TITLE,
                    subtitle = ProfilePresentation.trustedComputersSubtitle(pcTransferState.configured),
                    onClick = { showPcTransferSheet = true },
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_globe,
                    title = "Language",
                    subtitle = ProfilePresentation.currentLanguageName(settings.language),
                    onClick = { showLanguageSheet = true },
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_contrast,
                    title = "Theme",
                    subtitle = ProfilePresentation.currentThemeName(settings.darkMode),
                    onClick = { showThemeSheet = true },
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_settings,
                    title = "App settings",
                    subtitle = "Engine updates and destructive-action confirmation",
                    onClick = onNavigateToAppSettings,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_compass,
                    title = "Guided tour",
                    subtitle = "Walk through setting up a server",
                    onClick = {
                        (context.applicationContext as? MineHostApplication)?.tutorialStore?.requestReplay()
                        onRequestTutorialReplay()
                    },
                )
            }

            SectionLabel("SUPPORT")
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
            ) {
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_feedback,
                    title = ProfilePresentation.SEND_FEEDBACK_TITLE,
                    subtitle = ProfilePresentation.SEND_FEEDBACK_DESC,
                    verticalPadding = 14.dp,
                    onClick = { showFeedbackSheet = true },
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_search,
                    title = "FAQ & Help",
                    verticalPadding = 14.dp,
                    onClick = onNavigateToFaqLicenses,
                )
                CardDivider()
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_document,
                    title = "Legal & Licenses",
                    verticalPadding = 14.dp,
                    onClick = onNavigateToFaqLicenses,
                )
            }

            SectionLabel("APP")
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
            ) {
                ProfileRow(
                    iconRes = R.drawable.anvil_ic_update,
                    title = context.getString(R.string.profile_check_for_updates),
                    subtitle = ProfilePresentation.versionLabel(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    onClick = {
                        if (!checkingUpdate) {
                            checkingUpdate = true
                            scope.launch {
                                val result = BackendRegistry.appUpdates.checkForUpdate()
                                checkingUpdate = false
                                result.fold(
                                    onSuccess = { info ->
                                        val latest = info.latestVersionName?.trim().orEmpty()
                                        if (latest.isEmpty() || latest == BuildConfig.VERSION_NAME) {
                                            viewModel.showMessage(
                                                context.getString(
                                                    R.string.profile_latest_version,
                                                    BuildConfig.VERSION_NAME,
                                                ),
                                            )
                                        } else {
                                            pendingUpdate = info
                                        }
                                    },
                                    onFailure = { failure ->
                                        viewModel.showMessage(
                                            failure.message?.takeIf { it.isNotBlank() }
                                                ?: context.getString(R.string.profile_update_check_failed),
                                        )
                                    },
                                )
                            }
                        }
                    },
                )
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .clickable {
                        if (identity.signedIn) viewModel.signOut() else onNavigateToAccount()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ProfilePresentation.footerActionLabel(identity.signedIn),
                    style = AnvilTextStyles.Button.copy(fontSize = 15.sp),
                    color = colors.primaryText,
                )
            }

            if (ProfilePresentation.deleteAccountVisible(identity.signedIn)) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = ProfilePresentation.DELETE_ACCOUNT,
                    style = AnvilTextStyles.Button.copy(fontSize = 13.sp),
                    color = colors.danger,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.showMessage(ProfilePresentation.DELETE_ACCOUNT_UNAVAILABLE)
                        }
                        .padding(8.dp),
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = ProfilePresentation.versionLabel(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                color = colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showThemeSheet) {
        AnvilThemeSelectorSheet(
            darkMode = settings.darkMode,
            onSelect = { dark ->
                viewModel.updateAppSettings(settings.copy(darkMode = dark))
            },
            onDismiss = { showThemeSheet = false },
        )
    }
    if (showLanguageSheet) {
        AnvilLanguageSelectorSheet(
            currentLanguage = settings.language,
            onSelect = { language ->
                viewModel.updateAppSettings(settings.copy(language = language))
            },
            onDismiss = { showLanguageSheet = false },
        )
    }
    if (showPcTransferSheet) {
        PcTransferSheet(
            onDismissRequest = { showPcTransferSheet = false },
            initialShowTrusted = true,
        )
    }
    if (showWebDashboardSheet) {
        WebDashboardSheet(
            onDismissRequest = { showWebDashboardSheet = false },
            onLinkAccount = onNavigateToLinkAccount,
            onOpenPremium = onNavigateToSubscription,
        )
    }
    if (showFeedbackSheet) {
        FeedbackSheet(
            signedInEmail = signedInEmail,
            logs = logs,
            deviceInfo = feedbackDeviceInfo,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            onDismissRequest = { showFeedbackSheet = false },
            onRequireSignIn = onNavigateToAccount,
            source = "profile",
        )
    }
    val update = pendingUpdate
    if (update != null) {
        if (update.required) {
            AppUpdateRequiredScreen(
                update = update,
                currentVersionName = BuildConfig.VERSION_NAME,
                serverRunning = serverStatus.isBlocking(),
            )
        } else {
            AppUpdateSheet(
                update = update,
                currentVersionName = BuildConfig.VERSION_NAME,
                serverRunning = serverStatus.isBlocking(),
                onDismiss = { pendingUpdate = null },
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = text,
        style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.0.sp),
        color = colors.secondaryText,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun CardDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(AnvilThemeTokens.colors.border),
    )
}

@Composable
private fun ProfileRow(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    iconRes: Int? = null,
    vector: ImageVector? = null,
    trailingIconRes: Int = R.drawable.anvil_ic_arrow_forward,
    verticalPadding: Dp = 16.dp,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 16.dp, top = verticalPadding, bottom = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(22.dp),
            )
        } else if (vector != null) {
            Icon(
                imageVector = vector,
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = colors.primaryText,
                maxLines = if (subtitle == null) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = colors.secondaryText,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(trailingIconRes),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(18.dp),
        )
    }
}
