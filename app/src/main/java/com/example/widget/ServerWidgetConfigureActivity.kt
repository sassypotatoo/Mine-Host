package com.example.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MineHostApplication
import com.example.data.ServerProfile
import com.example.ui.components.EmptyState

/**
 * Picker shown by the launcher when a MineHost widget is placed on the home screen.
 *
 * Mirrors Anvil MC's `ServerWidgetConfigureActivity`: it stores the chosen server under
 * `w_<appWidgetId>` and always returns `RESULT_OK` with the widget id (an Android requirement —
 * returning anything else cancels the placement). A widget can be re-picked afterwards because
 * the provider info declares `reconfigurable` + `configuration_optional`.
 */
class ServerWidgetConfigureActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        var appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            // Launched without a widget id (e.g. re-configure with no extras): nothing to bind to.
            finish()
            return
        }

        setResult(RESULT_CANCELED)

        setContent {
            MaterialTheme {
                val app = application as MineHostApplication
                val profiles by app.profileRepository.profiles.collectAsState()
                var selectedId by remember {
                    mutableStateOf(
                        ServerWidgetContract.serverIdFor(this, appWidgetId)
                            ?: profiles.firstOrNull()?.id
                    )
                }

                // Profiles load asynchronously in MineHostApplication.onCreate; once they
                // arrive, default to (or repair a moved/deleted selection to) the first profile
                // so "Place widget" is enabled without an extra tap.
                LaunchedEffect(profiles) {
                    if (profiles.isNotEmpty() && profiles.none { it.id == selectedId }) {
                        selectedId = profiles.first().id
                    }
                }

                ServerWidgetConfigureScreen(
                    profiles = profiles,
                    selectedId = selectedId,
                    onSelect = { selectedId = it },
                    onConfirm = {
                        ServerWidgetContract.setServerIdFor(this, appWidgetId, selectedId)
                        val result = intent.apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        }
                        setResult(RESULT_OK, result)
                        ServerWidgetProvider.refreshAll(this)
                        finish()
                    },
                    onCancel = { finish() }
                )
            }
        }
    }
}

@Composable
private fun ServerWidgetConfigureScreen(
    profiles: List<ServerProfile>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D0F14))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Choose a server",
                fontSize = 22.sp,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "This widget will show that server's status and let you start it or stop it.",
                fontSize = 13.sp,
                color = Color(0xB3FFFFFF),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(16.dp))

            if (profiles.isEmpty()) {
                EmptyState(
                    title = "No servers yet",
                    message = "Create a server in MineHost first, then place the widget again.",
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(profiles, key = { it.id }) { profile ->
                        ServerRow(
                            profile = profile,
                            selected = profile.id == selectedId,
                            onClick = { onSelect(profile.id) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Cancel",
                    color = Color(0xB3FFFFFF),
                    modifier = Modifier
                        .clickable { onCancel() }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = onConfirm, enabled = selectedId != null) {
                    Text("Place widget")
                }
            }
        }
    }
}

@Composable
private fun ServerRow(profile: ServerProfile, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x1AFFFFFF), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(profile.name, color = Color.White, fontSize = 15.sp)
            Text(
                text = "Port ${profile.port} • ${profile.memoryMb} MB",
                color = Color(0x99FFFFFF),
                fontSize = 12.sp
            )
        }
        if (profile.autoRestart) {
            Text("Auto-restart", color = Color(0x664CD964), fontSize = 11.sp)
        }
    }
}