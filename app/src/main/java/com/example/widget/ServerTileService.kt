package com.example.widget

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.MineHostApplication
import com.example.R
import com.example.data.ServerProfile
import com.example.server.ServerStatus
import com.example.server.canStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * MineHost Quick Settings tile.
 *
 * Parity with Anvil MC's `ServerTileService`: one tile bound to the app's active server whose
 * label is the server name, subtitle is the live status, and state is ACTIVE while online or
 * starting / UNAVAILABLE while stopping / INACTIVE otherwise. With no server to act on the tile
 * shows the app name and an honest "Create a server" subtitle and opens the app. Tapping toggles
 * the runtime (respecting the lock screen via [unlockAndRun]) and opens the app when no runtime
 * can be toggled. Unlike the Anvil original, the active server is resolved from MineHost's own
 * state (`selected_server_id`, falling back to the first profile) rather than a dedicated tile
 * target.
 */
class ServerTileService : TileService() {

    companion object {
        private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** Asks the system to re-query [tile]. Cheap enough to call on every status change. */
        fun requestRefresh(context: Context) {
            TileService.requestListeningState(
                context,
                ComponentName(context, ServerTileService::class.java)
            )
        }

        /** Shared with MainViewModel/ServerManager for "which server is active" resolution. */
        const val PREFS_NAME = "server_prefs"
        const val KEY_SELECTED_SERVER_ID = "selected_server_id"
    }

    private var currentServerId: String? = null

    override fun onStartListening() {
        super.onStartListening()
        val app = applicationContext as? MineHostApplication ?: return
        tileScope.launch {
            app.profileRepository.loadProfiles()
            currentServerId = resolveActiveServerId(app)
            render(app)
        }
    }

    /** Selected server if it still exists, else the oldest profile, else null. */
    private fun resolveActiveServerId(app: MineHostApplication): String? {
        val profiles = app.profileRepository.profiles.value
        if (profiles.isEmpty()) return null
        val selected = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_SERVER_ID, null)
        if (selected != null && profiles.any { it.id == selected }) return selected
        return profiles.first().id
    }

    private fun profileFor(app: MineHostApplication, serverId: String?): ServerProfile? =
        serverId?.let { id -> app.profileRepository.profiles.value.firstOrNull { it.id == id } }

    private fun render(app: MineHostApplication) {
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.app_icon_symbol)
        val profile = profileFor(app, currentServerId)
        if (profile == null) {
            val label = getString(R.string.app_name)
            val subtitleText = getString(R.string.widget_no_server)
            tile.state = Tile.STATE_INACTIVE
            tile.label = label
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = subtitleText
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.contentDescription = label + ", " + subtitleText
            }
            tile.updateTile()
            return
        }

        val status = app.serverManager.getStatus(profile.id)
        val statusText = getString(status.widgetStyle().labelRes)
        tile.label = profile.name
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = statusText
        }
        tile.state = when (status) {
            ServerStatus.ONLINE,
            ServerStatus.WORLD_VERIFIED,
            ServerStatus.PREPARING,
            ServerStatus.DOWNLOADING,
            ServerStatus.STARTING,
            ServerStatus.PROCESS_STARTED,
            ServerStatus.NETWORK_READY,
            ServerStatus.ENGINE_READY,
            ServerStatus.WORLD_PROVISIONALLY_LOADED -> Tile.STATE_ACTIVE
            ServerStatus.STOPPING -> Tile.STATE_UNAVAILABLE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.contentDescription = profile.name + ", " + statusText
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { handleClick() }
        } else {
            handleClick()
        }
    }

    private fun handleClick() {
        val app = applicationContext as? MineHostApplication ?: return
        val profile = profileFor(app, currentServerId)
        if (profile == null) {
            openApp()
            return
        }

        val status = app.serverManager.getStatus(profile.id)
        when {
            status == ServerStatus.ONLINE -> {
                tileScope.launch { app.serverManager.stopServer(profile.id) }
                render(app)
            }
            status.canStart() -> {
                // The coroutine outlives this callback only because startServer binds the
                // foreground service immediately; the tile already shows the transition.
                tileScope.launch {
                    app.profileRepository.loadProfiles()
                    app.serverManager.startServer(profile.id, profile.memoryMb)
                }
                render(app)
            }
            else -> render(app)
        }
    }

    /** Collapses the shade and opens MineHost on the bound server. */
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            currentServerId?.let { putExtra(ServerWidgetProvider.EXTRA_OPEN_SERVER_ID, it) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
