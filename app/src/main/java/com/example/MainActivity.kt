package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.ui.navigation.MineHostDestination
import com.example.ui.navigation.MineHostNavHost
import com.example.ui.navigation.rememberMineHostAppState
import com.example.ui.theme.MyApplicationTheme
import com.example.widget.ServerWidgetProvider

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val mineHostApplication: MineHostApplication
        get() = application as MineHostApplication

    /**
     * Server a widget tap asked us to open. Held in Compose state so it is consumed once per
     * arrival — both from a cold start ([onCreate]) and a warm one ([onNewIntent], since this
     * activity is `singleTop`).
     */
    private val pendingOpenServerId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingOpenServerId.value = intent?.getStringExtra(ServerWidgetProvider.EXTRA_OPEN_SERVER_ID)
        mineHostApplication.authManager.handleDeepLink(intent)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val appState = rememberMineHostAppState()
                val requestedServerId by pendingOpenServerId
                LaunchedEffect(requestedServerId) {
                    // Read into a local val: a delegated property cannot be smart-cast.
                    val targetId = requestedServerId
                    if (!targetId.isNullOrBlank()) {
                        viewModel.selectServer(targetId)
                        appState.navController.navigate(
                            MineHostDestination.ServerOverview.createRoute(targetId)
                        )
                        pendingOpenServerId.value = null
                        intent.removeExtra(ServerWidgetProvider.EXTRA_OPEN_SERVER_ID)
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    MineHostNavHost(
                        appState = appState,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        mineHostApplication.authManager.handleDeepLink(intent)
        pendingOpenServerId.value = intent.getStringExtra(ServerWidgetProvider.EXTRA_OPEN_SERVER_ID)
    }
}