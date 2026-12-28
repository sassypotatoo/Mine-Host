package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.deeplink.DeepLinkRoute
import com.example.deeplink.deepLinkConfig
import com.example.deeplink.toDeepLinkRoute
import com.example.referral.ReferralCode
import com.example.ui.navigation.MineHostDestination
import com.example.ui.navigation.MineHostNavHost
import com.example.ui.navigation.rememberMineHostAppState
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.screens.changelog.ChangelogHost
import com.example.ui.setup.AnvilSetupPermissionsSheet
import com.example.ui.theme.MyApplicationTheme
import com.example.widget.ServerWidgetProvider
import com.example.referral.ReferralStore

/** What an incoming launch asked MineHost to do, resolved once per arrival. */
private sealed interface PendingEntry {
    /** A widget tap or a `/server/<id>` link. [openBackups] keeps `/backups/<id>` distinct. */
    data class Server(val serverId: String, val openBackups: Boolean) : PendingEntry

    /** A `/r/<code>` link that passed [com.example.referral.ReferralCode]'s format check. */
    data class Referral(val code: String) : PendingEntry
}

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val mineHostApplication: MineHostApplication
        get() = application as MineHostApplication

    /**
     * Work an incoming launch asked for. Held in Compose state so it is consumed exactly once —
     * on a cold start from [onCreate] and on a warm one from [onNewIntent], since this activity is
     * `singleTop`. Two sources feed it: a home-screen widget tap, and a deep link.
     */
    private val pendingEntry = mutableStateOf<PendingEntry?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        pendingEntry.value = pendingEntryFrom(intent)
        // The OAuth callback is claimed by the auth manager, which consumes the intent itself.
        mineHostApplication.authManager.handleDeepLink(intent)
        enableEdgeToEdge()
        setContent {
            val appSettings by viewModel.appSettings.collectAsState()
            val authState by viewModel.authState.collectAsState()
            val pendingSetupPermissions by viewModel.pendingSetupPermissions.collectAsState()
            val context = LocalContext.current
            MyApplicationTheme(darkTheme = appSettings.darkMode) {
                var onboardingCompleted by remember {
                    mutableStateOf(mineHostApplication.onboardingStore.isCompleted())
                }
                if (!onboardingCompleted) {
                    OnboardingScreen(
                        authState = authState,
                        onGoogleSignIn = {
                            viewModel.createGoogleLoginIntent().fold(
                                onSuccess = { context.startActivity(it) },
                                onFailure = {
                                    viewModel.showMessage(
                                        it.message ?: "Unable to start Google sign-in"
                                    )
                                },
                            )
                        },
                        onComplete = {
                            mineHostApplication.onboardingStore.markCompleted()
                            onboardingCompleted = true
                        },
                    )
                } else {
                    val appState = rememberMineHostAppState()
                    val entry by pendingEntry
                    LaunchedEffect(entry) {
                        val target = entry ?: return@LaunchedEffect
                        when (target) {
                            is PendingEntry.Server -> {
                                viewModel.selectServer(target.serverId)
                                if (target.openBackups) {
                                    appState.navController.navigate(
                                        MineHostDestination.ServerBackupManager.createRoute(target.serverId)
                                    )
                                } else {
                                    appState.navController.navigate(
                                        MineHostDestination.ServerOverview.createRoute(target.serverId)
                                    )
                                }
                            }
                            is PendingEntry.Referral -> {
                                mineHostApplication.referralStore.capture(target.code)
                                appState.navController.navigate(MineHostDestination.Account.route)
                            }
                        }
                        pendingEntry.value = null
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            MineHostNavHost(
                                appState = appState,
                                viewModel = viewModel,
                            )
                        }
                        pendingSetupPermissions?.let { pending ->
                            AnvilSetupPermissionsSheet(
                                pending = pending,
                                onComplete = { viewModel.onSetupPermissionsCompleted() },
                            )
                        }
                        ChangelogHost(
                            viewModel = viewModel,
                            onRequireSignIn = {
                                appState.navController.navigate(MineHostDestination.Account.route)
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        mineHostApplication.authManager.handleDeepLink(intent)
        pendingEntry.value = pendingEntryFrom(intent)
    }

    /**
     * Resolves an intent widget tap first (it carries an explicit server id), then falls back to
     * the deep-link router. An unrecognised link yields null, so normal launches are untouched.
     */
    private fun pendingEntryFrom(intent: Intent?): PendingEntry? {
        val widgetServerId = intent?.getStringExtra(ServerWidgetProvider.EXTRA_OPEN_SERVER_ID)
        if (!widgetServerId.isNullOrBlank()) {
            return PendingEntry.Server(serverId = widgetServerId, openBackups = false)
        }
        return when (val route = intent?.data.toDeepLinkRoute(deepLinkConfig)) {
            is DeepLinkRoute.Referral -> PendingEntry.Referral(route.code)
            is DeepLinkRoute.OpenServer -> PendingEntry.Server(route.serverId, openBackups = false)
            is DeepLinkRoute.OpenBackups -> PendingEntry.Server(route.serverId, openBackups = true)
            is DeepLinkRoute.InvalidReferral -> {
                viewModel.showMessage(
                    "That referral link is not a valid code. Expected 4-12 letters or digits."
                )
                null
            }
            DeepLinkRoute.Ignored -> null
        }
    }
}