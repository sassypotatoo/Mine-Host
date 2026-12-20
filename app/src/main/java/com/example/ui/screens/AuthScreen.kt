package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.auth.GoogleAuthState
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostButton
import com.example.ui.components.MineHostPageTitle
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.PastelIcon
import com.example.ui.theme.MineHostBackgroundTop
import com.example.ui.theme.MineHostBackgroundBottom
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.BlueSoft
import com.example.ui.theme.MineHostRed
import com.example.ui.theme.MineHostTextSecondary

@Composable
fun AuthScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val mineHostApplication = context.applicationContext as MineHostApplication
    val authState by viewModel.authState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MineHostBackgroundTop, MineHostBackgroundBottom)))
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        MineHostPageTitle("Sign In", "Configure Google authentication to proceed.")

        GlassCard(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                PastelIcon(Icons.Outlined.AccountCircle, MineHostBlue, BlueSoft, size = 58.dp)

                when (val state = authState) {
                    is GoogleAuthState.NotConfigured -> {
                        Column {
                            Text("Authentication not configured", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Missing: ${state.reasons.joinToString()}",
                                color = MineHostTextSecondary
                            )
                            MineHostButton(
                                text = "Configure Google Auth",
                                icon = Icons.Outlined.Login,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.createGoogleLoginIntent().fold(
                                        onSuccess = { intent -> context.startActivity(intent) },
                                        onFailure = { viewModel.showMessage(it.message ?: "Unable to configure Google auth") }
                                    )
                                }
                            )
                        }
                    }

                    is GoogleAuthState.Authorizing -> {
                        Column {
                            Text("Waiting for Google sign-in...", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Return to MineHost after completing the browser flow.",
                                color = MineHostTextSecondary
                            )
                        }
                    }

                    is GoogleAuthState.SignedIn -> {
                        Column {
                            Text(
                                state.accountId ?: "Signed in",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(state.accountId ?: "", color = MineHostTextSecondary)

                            MineHostButton(
                                text = "Sign out",
                                icon = Icons.Outlined.Logout,
                                modifier = Modifier.fillMaxWidth(),
                                outlined = true,
                                onClick = viewModel::signOut
                            )
                        }
                    }

                    is GoogleAuthState.Error -> {
                        Column {
                            Text(
                                "Authentication error",
                                style = MaterialTheme.typography.titleLarge,
                                color = MineHostRed
                            )
                            Text(state.message, color = MineHostTextSecondary)
                            MineHostButton(
                                text = "Try Google sign-in again",
                                icon = Icons.Outlined.Security,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.createGoogleLoginIntent().fold(
                                        onSuccess = { intent -> context.startActivity(intent) },
                                        onFailure = { viewModel.showMessage(it.message ?: "Unable to restart sign-in") }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        GlassCard(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PastelIcon(Icons.Outlined.HelpOutline, MineHostBlue, BlueSoft, size = 40.dp)
                    Column {
                        Text("About MineHost", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Sign in with your Google account linked to the Supabase backend.",
                            color = MineHostTextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}