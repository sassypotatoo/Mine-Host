package com.example.ui.screens.profile

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.auth.AuthState
import com.example.deeplink.referralLink
import com.example.referral.ReferralStore
import com.example.ui.components.*
import com.example.ui.theme.MineHostBackgroundBottom
import com.example.ui.theme.MineHostBackgroundTop
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostRed
import com.example.ui.theme.BlueSoft
import com.example.ui.theme.MineHostTextSecondary
import com.example.ui.navigation.MineHostDestination

@Composable
fun AccountScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val mineHostApplication = context.applicationContext as MineHostApplication
    val referralStore = mineHostApplication.referralStore
    val attribution by { referralStore.attribution.collectAsState() }
    val authState by viewModel.authState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MineHostBackgroundTop, MineHostBackgroundBottom)))
            .padding(horizontal = 16.dp),
    ) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MineHostPageTitle("Account", "Real Supabase and Google authentication status.")
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PastelIcon(Icons.Outlined.AccountCircle, MineHostBlue, BlueSoft, size = 58.dp)
                    when (val state = authState) {
                        is AuthState.NotConfigured -> {
                            Text("Authentication not configured", style = MaterialTheme.typography.titleLarge)
                            Text("Missing: ${state.missing.joinToString()}", color = MineHostTextSecondary)
                        }
                        AuthState.SignedOut -> {
                            Text("Signed out", style = MaterialTheme.typography.titleLarge)
                            Text("Sign in with Google through the configured Supabase project.", color = MineHostTextSecondary)
                            MineHostButton(
                                text = "Sign in with Google",
                                icon = Icons.Outlined.Login,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.createGoogleLoginIntent().fold(
                                        onSuccess = { context.startActivity(it) },
                                        onFailure = { viewModel.showMessage(it.message ?: "Unable to start Google sign-in") },
                                    )
                                },
                            )
                        }
                        is AuthState.Authorizing -> {
                            Text("Waiting for Google sign-in…", style = MaterialTheme.typography.titleLarge)
                            Text("Return to MineHost after completing the browser flow.", color = MineHostTextSecondary)
                        }
                        is AuthState.SignedIn -> {
                            Text(state.session.user.displayName ?: state.session.user.email ?: "Signed-in user", style = MaterialTheme.typography.titleLarge)
                            state.session.user.email?.let { Text(it, color = MineHostTextSecondary) }
                            MineHostButton(
                                text = "Sign out",
                                icon = Icons.Outlined.Logout,
                                modifier = Modifier.fillMaxWidth(),
                                outlined = true,
                                onClick = viewModel::signOut,
                            )
                        }
                        is AuthState.Error -> {
                            Text("Authentication error", style = MaterialTheme.typography.titleLarge, color = MineHostRed)
                            Text(state.message, color = MineHostTextSecondary)
                            MineHostButton(
                                text = "Try Google sign-in again",
                                icon = Icons.Outlined.Security,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.createGoogleLoginIntent().fold(
                                        onSuccess = { context.startActivity(it) },
                                        onFailure = { viewModel.showMessage(it.message ?: "Unable to restart sign-in") },
                                    )
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PastelIcon(Icons.Outlined.Share, MineHostBlue, BlueSoft, size = 58.dp)
                    Text("Referral", style = MaterialTheme.typography.titleLarge)
                    val code = attribution.code.toString()
                    if (code.isNullOrBlank()) {
                        Text(
                            "No referral code captured yet. Open a referral link to attribute your install.",
                            color = MineHostTextSecondary,
                        )
                    } else {
                        Text("Your code: $code", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Share this link with a friend: ${referralLink(BuildConfig.MINEHOST_APP_LINKS_HOST, code)}",
                            color = MineHostTextSecondary,
                        )
                        MineHostButton(
                            text = "Share referral link",
                            icon = Icons.Outlined.Share,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val link = referralLink(BuildConfig.MINEHOST_APP_LINKS_HOST, code)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Join me on MineHost using my referral code $code:\n$link")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share referral code"))
                            },
                        )
                    }
                    Text(
                        "Attribution only: this records which referral link led to your install. It grants no credit, entitlement or subscription.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            mineHostApplication.tutorialStore.requestReplay()
                            viewModel.showMessage("The guided tour starts the next time you open server creation")
                        }
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PastelIcon(Icons.Outlined.HelpOutline, MineHostBlue, BlueSoft, size = 40.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Guided tour", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Walk through server creation again",
                            color = MineHostTextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}