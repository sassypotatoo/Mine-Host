package com.example.ui.screens.changelog

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import com.example.MainViewModel
import com.example.auth.AuthState
import com.example.backend.BackendRegistry
import com.example.changelog.ChangelogEntry
import com.example.changelog.ChangelogPresentation
import com.example.changelog.ChangelogProvider
import com.example.feedback.feedbackDeviceInfoFromDevice
import com.example.ui.screens.feedback.FeedbackSheet

/**
 * Recovered post-update changelog host (X1/N.smali).
 *
 * Checks the configured [ChangelogProvider] for the current app version once per composition
 * and shows [ChangelogSheet] only when the provider returns a newer, unseen entry. Accepting
 * or dismissing stores the accepted version code in changelog prefs. The default provider is
 * unavailable, so no sheet is shown and nothing is fabricated.
 */
@Composable
fun ChangelogHost(
    viewModel: MainViewModel,
    onRequireSignIn: () -> Unit,
    provider: ChangelogProvider = BackendRegistry.changelog,
) {
    val context = LocalContext.current
    val authState by viewModel.authState.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(
            ChangelogPresentation.PREFS,
            Context.MODE_PRIVATE,
        )
    }
    var entry by remember { mutableStateOf<ChangelogEntry?>(null) }
    var showFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(provider, prefs) {
        if (!provider.isConfigured) return@LaunchedEffect
        if (entry != null) return@LaunchedEffect
        val lastSeen = prefs.getInt(ChangelogPresentation.LAST_SEEN_KEY, 0)
        provider.fetch(BuildConfig.VERSION_CODE).onSuccess { fetched ->
            if (ChangelogPresentation.shouldShow(fetched, lastSeen)) {
                entry = fetched
            }
        }
    }

    fun markSeen(accepted: ChangelogEntry) {
        val lastSeen = prefs.getInt(ChangelogPresentation.LAST_SEEN_KEY, 0)
        prefs.edit()
            .putInt(
                ChangelogPresentation.LAST_SEEN_KEY,
                ChangelogPresentation.nextLastSeen(lastSeen, accepted),
            )
            .apply()
    }

    val current = entry
    if (current != null && !showFeedback) {
        ChangelogSheet(
            entry = current,
            onDismissRequest = {
                markSeen(current)
                entry = null
            },
            onFeedback = {
                markSeen(current)
                entry = null
                showFeedback = true
            },
        )
    }

    if (showFeedback) {
        val signedInEmail = (authState as? AuthState.SignedIn)
            ?.session?.user?.email?.trim()?.takeIf { it.isNotEmpty() }
        val deviceInfo = remember(profiles) { feedbackDeviceInfoFromDevice(profiles) }
        FeedbackSheet(
            signedInEmail = signedInEmail,
            logs = logs,
            deviceInfo = deviceInfo,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            onDismissRequest = { showFeedback = false },
            onRequireSignIn = {
                showFeedback = false
                onRequireSignIn()
            },
            source = "changelog",
        )
    }
}
