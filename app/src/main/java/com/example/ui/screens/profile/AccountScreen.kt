package com.example.ui.screens.profile

import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.R
import com.example.auth.AuthState
import com.example.deeplink.referralLink
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilGoogleButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recreated Anvil login screen (fragment_login.xml) backed by the real Supabase OAuth flow
 * already wired in MineHost. The recovered email/password, forgot-password and sign-up
 * controls have no backend in this build, so they are replaced by an honest note instead of
 * non-functional fields. The referral card keeps MineHost's real attribution-only referral code.
 */
@Composable
fun AccountScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val mineHostApplication = context.applicationContext as MineHostApplication
    val referralStore = mineHostApplication.referralStore
    val attribution by referralStore.attribution.collectAsState()
    val authState by viewModel.authState.collectAsState()

    fun launchGoogle() {
        viewModel.createGoogleLoginIntent().fold(
            onSuccess = { context.startActivity(it) },
            onFailure = { viewModel.showMessage(it.message ?: "Unable to start Google sign-in") },
        )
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
                .size(48.dp)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_arrow_back),
                contentDescription = "Back",
                tint = colors.contrast,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        // MineHost wordmark stands in for the recovered Anvil logo_text drawable.
        Text(
            text = "MineHost",
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 18.sp, letterSpacing = 0.6.sp),
            color = colors.primaryText,
        )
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
                AnvilGoogleButton(
                    text = "Continue with Google",
                    iconRes = R.drawable.anvil_ic_google,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { launchGoogle() },
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Email and password sign-in is not available in this build. Google sign-in through the configured Supabase project is the only supported method.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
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
                    user.email?.takeIf { it.isNotBlank() }?.let { email ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = email,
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
            }
            is AuthState.Error -> {
                Text(
                    text = state.message,
                    style = AnvilTextStyles.Body,
                    color = colors.danger,
                )
                Spacer(Modifier.height(16.dp))
                AnvilGoogleButton(
                    text = "Try Google sign-in again",
                    iconRes = R.drawable.anvil_ic_google,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { launchGoogle() },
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
        }
    }
}
