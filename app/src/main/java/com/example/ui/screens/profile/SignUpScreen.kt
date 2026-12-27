package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.MainViewModel
import com.example.R
import com.example.backend.BackendRegistry
import com.example.ui.components.AnvilGoogleButton
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recreated Anvil sign-up screen (fragment_sign_up.xml), also used in linking mode
 * when opened from LinkAccountScreen. Local validation runs first; the account backend
 * is not connected yet, so submission returns the honest backend-unavailable message.
 */
@Composable
fun SignUpScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onNavigateToLogin: () -> Unit,
    isLinking: Boolean = false,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var tosAccepted by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    fun launchGoogle() {
        viewModel.createGoogleLoginIntent().fold(
            onSuccess = { context.startActivity(it) },
            onFailure = { errorText = it.message ?: "Unable to start Google sign-in" },
        )
    }

    fun submit() {
        if (submitting) return
        val validation = if (isLinking) {
            AuthFormPresentation.validateLink(email, password)
        } else {
            AuthFormPresentation.validateSignUp(email, password, tosAccepted)
        }
        if (validation != null) {
            errorText = validation
            return
        }
        errorText = null
        submitting = true
        scope.launch {
            val provider = BackendRegistry.emailAccounts
            val result = if (isLinking) {
                provider.linkAccount(email.trim(), password)
            } else {
                provider.signUp(email.trim(), password)
            }
            submitting = false
            result.fold(
                onSuccess = {
                    viewModel.showMessage(if (isLinking) "Account linked" else "Account created")
                },
                onFailure = { errorText = it.message ?: "Account request failed." },
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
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
        AnvilAuthWordmark()
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (isLinking) R.string.link_account_title else R.string.signup_title,
            ),
            style = AnvilTextStyles.Hero,
            color = colors.primaryText,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (isLinking) R.string.link_account_subtitle_preferences else R.string.signup_subtitle,
            ),
            style = AnvilTextStyles.HeroSubtitle,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(28.dp))

        AnvilGoogleButton(
            text = stringResource(R.string.onboarding_p3_continue_google),
            iconRes = R.drawable.anvil_ic_google,
            modifier = Modifier.fillMaxWidth(),
            onClick = { launchGoogle() },
        )

        Spacer(Modifier.height(20.dp))
        AnvilAuthOrDivider()

        Spacer(Modifier.height(20.dp))
        AnvilAuthLabel(stringResource(R.string.label_email_address))
        Spacer(Modifier.height(8.dp))
        AnvilAuthField(
            value = email,
            onValueChange = { email = it; errorText = null },
            placeholder = stringResource(R.string.hint_email_signup),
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
            onValueChange = { password = it; errorText = null },
            placeholder = stringResource(R.string.hint_password_signup),
            leadingIconRes = R.drawable.anvil_ic_shield,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            enabled = !submitting,
            trailingIcon = {
                AnvilPasswordToggle(
                    visible = passwordVisible,
                    onToggle = { passwordVisible = !passwordVisible },
                )
            },
        )

        if (errorText != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorText.orEmpty(),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = colors.danger,
            )
        }

        if (!isLinking) {
            Spacer(Modifier.height(16.dp))
            AnvilAuthCheckbox(
                checked = tosAccepted,
                onCheckedChange = { tosAccepted = it; errorText = null },
                text = stringResource(R.string.signup_tos_checkbox),
            )
        }

        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            AnvilPrimaryButton(
                text = stringResource(R.string.action_sign_up),
                onClick = { submit() },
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

        if (!isLinking) {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.signup_have_account),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(end = 4.dp),
                )
                Text(
                    text = stringResource(R.string.action_login),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    color = colors.primaryText,
                    modifier = Modifier.clickable(onClick = onNavigateToLogin),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.label_terms_of_service),
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
                modifier = Modifier.clickable {
                    viewModel.showMessage("Terms of Service is not available in this build.")
                },
            )
            Text(
                text = "·",
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                text = stringResource(R.string.label_privacy_policy),
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
                modifier = Modifier.clickable {
                    viewModel.showMessage("Privacy Policy is not available in this build.")
                },
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}
