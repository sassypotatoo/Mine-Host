package com.example.ui.screens.profile

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.R
import com.example.auth.AuthState
import com.example.backend.BackendRegistry
import com.example.deeplink.referralLink
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilGoogleButton
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recreated Anvil login screen (fragment_login.xml). Google sign-in runs through the
 * real Supabase OAuth flow already wired in MineHost. The recovered email/password,
 * forgot-password and sign-up controls are present with local validation; their
 * backend is pending production wiring, so submissions show the honest unavailable
 * message instead of a fake session. The referral card keeps MineHost's real
 * attribution-only referral code.
 */
@Composable
fun AccountScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onNavigateToSignUp: () -> Unit = {},
    onNavigateToLinkAccount: () -> Unit = {},
    onNavigateToSubscription: () -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val mineHostApplication = context.applicationContext as MineHostApplication
    val referralStore = mineHostApplication.referralStore
    val attribution by referralStore.attribution.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var showReferralDialog by remember { mutableStateOf(false) }

    fun launchGoogle() {
        viewModel.createGoogleLoginIntent().fold(
            onSuccess = { context.startActivity(it) },
            onFailure = { formError = it.message ?: "Unable to start Google sign-in" },
        )
    }

    fun submitLogin() {
        if (submitting) return
        val validation = AuthFormPresentation.validateLogin(email, password)
        if (validation != null) {
            formError = validation
            return
        }
        formError = null
        submitting = true
        scope.launch {
            val result = BackendRegistry.emailAccounts.signIn(email.trim(), password)
            submitting = false
            result.fold(
                onSuccess = { viewModel.showMessage("Signed in as ${it.email}") },
                onFailure = { formError = it.message ?: "Sign-in failed." },
            )
        }
    }

    fun requestReset() {
        if (submitting) return
        val validation = AuthFormPresentation.validateResetEmail(email)
        if (validation != null) {
            formError = validation
            return
        }
        formError = null
        submitting = true
        scope.launch {
            val result = BackendRegistry.emailAccounts.requestPasswordReset(email.trim())
            submitting = false
            result.fold(
                onSuccess = { viewModel.showMessage("Password reset email sent") },
                onFailure = { formError = it.message ?: "Password reset failed." },
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
    ) {
        Box(
            modifier = Modifier
                .offset(x = (-12).dp, y = (-8).dp)
                .size(48.dp)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_arrow_back),
                contentDescription = stringResource(R.string.cd_back),
                tint = colors.contrast,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        // MineHost wordmark stands in for the recovered Anvil logo_text drawable.
        AnvilAuthWordmark()
        Spacer(Modifier.height(8.dp))
        Text(
            text = ProfilePresentation.WELCOME_TITLE,
            style = AnvilTextStyles.Hero,
            color = colors.primaryText,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = ProfilePresentation.LOGIN_SUBTITLE,
            style = AnvilTextStyles.HeroSubtitle,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(28.dp))

        when (val state = authState) {
            is AuthState.NotConfigured -> {
                AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = "Sign-in not configured",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Missing: ${state.missing.joinToString()}",
                        style = AnvilTextStyles.Body,
                        color = colors.secondaryText,
                    )
                }
            }
            AuthState.SignedOut -> {
                LoginFormSection(
                    email = email,
                    onEmailChange = { email = it; formError = null },
                    password = password,
                    onPasswordChange = { password = it; formError = null },
                    passwordVisible = passwordVisible,
                    onTogglePassword = { passwordVisible = !passwordVisible },
                    errorText = formError,
                    submitting = submitting,
                    onGoogle = { launchGoogle() },
                    onLogin = { submitLogin() },
                    onForgotPassword = { requestReset() },
                    onSignUp = onNavigateToSignUp,
                )
            }
            is AuthState.Authorizing -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                        trackColor = colors.border,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Waiting for Google sign-in…",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Complete the browser flow, then return to MineHost.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
            is AuthState.SignedIn -> {
                val user = state.session.user
                AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = user.displayName ?: user.email ?: "Signed in",
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 17.sp, lineHeight = 22.sp),
                        color = colors.primaryText,
                    )
                    user.email?.takeIf { it.isNotBlank() }?.let { emailAddress ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = emailAddress,
                            style = AnvilTextStyles.Body,
                            color = colors.secondaryText,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = ProfilePresentation.identity(state).provider,
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(16.dp))
                AnvilSecondaryButton(
                    text = "Sign out",
                    leadingIconRes = R.drawable.anvil_ic_logout,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = viewModel::signOut,
                )
                Spacer(Modifier.height(12.dp))
                AnvilSecondaryButton(
                    text = "Link account",
                    leadingIconRes = R.drawable.anvil_ic_key,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNavigateToLinkAccount,
                )
            }
            is AuthState.Error -> {
                LoginFormSection(
                    email = email,
                    onEmailChange = { email = it; formError = null },
                    password = password,
                    onPasswordChange = { password = it; formError = null },
                    passwordVisible = passwordVisible,
                    onTogglePassword = { passwordVisible = !passwordVisible },
                    errorText = formError ?: state.message,
                    submitting = submitting,
                    onGoogle = { launchGoogle() },
                    onLogin = { submitLogin() },
                    onForgotPassword = { requestReset() },
                    onSignUp = onNavigateToSignUp,
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        AnvilCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(
                text = "REFERRAL",
                style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.0.sp),
                color = colors.secondaryText,
            )
            Spacer(Modifier.height(8.dp))
            val code = attribution.code
            if (code.isNullOrBlank()) {
                Text(
                    text = "No referral code captured yet. Open a referral link to attribute your install.",
                    style = AnvilTextStyles.Body,
                    color = colors.secondaryText,
                )
            } else {
                Text(
                    text = "Your code: $code",
                    style = AnvilTextStyles.CardTitle,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                val link = referralLink(BuildConfig.MINEHOST_APP_LINKS_HOST, code)
                Text(
                    text = link,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(12.dp))
                AnvilSecondaryButton(
                    text = "Share referral link",
                    leadingIconRes = R.drawable.anvil_ic_link,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Join me on MineHost using my referral code $code:\n$link")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share referral code"))
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Attribution only: this records which referral link led to your install. It grants no credit, entitlement or subscription.",
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
            Spacer(Modifier.height(12.dp))
            AnvilPrimaryButton(
                text = "Invite friends",
                leadingIconRes = R.drawable.anvil_ic_star,
                modifier = Modifier.fillMaxWidth(),
                onClick = { showReferralDialog = true },
            )
        }
    }

    if (showReferralDialog) {
        ReferralDialog(
            viewModel = viewModel,
            onDismiss = { showReferralDialog = false },
            onManageSubscription = {
                showReferralDialog = false
                onNavigateToSubscription()
            },
        )
    }
}

@Composable
private fun LoginFormSection(
    email: String,
    onEmailChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    passwordVisible: Boolean,
    onTogglePassword: () -> Unit,
    errorText: String?,
    submitting: Boolean,
    onGoogle: () -> Unit,
    onLogin: () -> Unit,
    onForgotPassword: () -> Unit,
    onSignUp: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        AnvilGoogleButton(
            text = stringResource(R.string.onboarding_p3_continue_google),
            iconRes = R.drawable.anvil_ic_google,
            modifier = Modifier.fillMaxWidth(),
            enabled = !submitting,
            onClick = onGoogle,
        )
        Spacer(Modifier.height(20.dp))
        AnvilAuthOrDivider()
        Spacer(Modifier.height(20.dp))
        AnvilAuthLabel(stringResource(R.string.label_email_address))
        Spacer(Modifier.height(8.dp))
        AnvilAuthField(
            value = email,
            onValueChange = onEmailChange,
            placeholder = stringResource(R.string.hint_email),
            leadingIconRes = R.drawable.anvil_ic_email,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            enabled = !submitting,
        )
        Spacer(Modifier.height(20.dp))
        AnvilAuthLabel(stringResource(R.string.label_password))
        Spacer(Modifier.height(8.dp))
        AnvilAuthField(
            value = password,
            onValueChange = onPasswordChange,
            placeholder = stringResource(R.string.hint_password),
            leadingIconRes = R.drawable.anvil_ic_shield,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            enabled = !submitting,
            trailingIcon = {
                AnvilPasswordToggle(
                    visible = passwordVisible,
                    onToggle = onTogglePassword,
                )
            },
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                text = stringResource(R.string.action_forgot_password),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.primaryText,
                modifier = Modifier.clickable(enabled = !submitting, onClick = onForgotPassword),
            )
        }
        if (errorText != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorText,
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = colors.danger,
            )
        }
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            AnvilPrimaryButton(
                text = stringResource(R.string.action_login),
                onClick = onLogin,
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth(),
            )
            if (submitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = colors.background,
                    trackColor = colors.background.copy(alpha = 0.25f),
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.login_no_account),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.secondaryText,
                modifier = Modifier.padding(end = 4.dp),
            )
            Text(
                text = stringResource(R.string.action_sign_up),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = colors.primaryText,
                modifier = Modifier.clickable(onClick = onSignUp),
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}
