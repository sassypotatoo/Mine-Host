package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.auth.AuthState
import com.example.auth.AuthResult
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
    val authState by viewModel.authState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MineHostBackgroundTop, MineHostBackgroundBottom)))
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        MineHostPageTitle("Sign In", "Configure authentication to access MineHost features.")

        GlassCard(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                PastelIcon(Icons.Outlined.AccountCircle, MineHostBlue, BlueSoft, size = 58.dp)

                when (val state = authState) {
                    is AuthState.NotConfigured -> {
                        Column {
                            Text("Authentication not configured", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Missing: ${state.missing.joinToString()}",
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

                    is AuthState.Authorizing -> {
                        Column {
                            Text("Waiting for Google sign-in...", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Return to MineHost after completing the browser flow.",
                                color = MineHostTextSecondary
                            )
                        }
                    }

                    is AuthState.SignedIn -> {
                        val email = state.session.user.email
                        Column {
                            Text(
                                email ?: "Signed in",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(email, color = MineHostTextSecondary)

                            MineHostButton(
                                text = "Sign out",
                                icon = Icons.Outlined.Logout,
                                modifier = Modifier.fillMaxWidth(),
                                outlined = true,
                                onClick = {
                                    viewModel.signOut()
                                }
                            )
                        }
                    }

                    is AuthState.SignedOut -> {
                        Column {
                            Text("Not signed in", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Sign in with your Google account linked to the Supabase backend.",
                                color = MineHostTextSecondary
                            )
                            MineHostButton(
                                text = "Sign in with Google",
                                icon = Icons.Outlined.Login,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.createGoogleLoginIntent().fold(
                                        onSuccess = { intent -> context.startActivity(intent) },
                                        onFailure = { viewModel.showMessage(it.message ?: "Unable to start sign-in") }
                                    )
                                }
                            )
                        }
                    }

                    is AuthState.Error -> {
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