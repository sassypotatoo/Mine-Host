package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.MineHostApplication
import com.example.server.ServerStatus
import com.example.server.whitelist.WhitelistAllowFlow
import java.io.File

/**
 * F41a / Anvil A-115: executes the notification "Allow" action for a whitelist join request.
 * The whitelist change is only sent to a live, online runtime; nothing is faked offline.
 *
 * The notification is cancelled only while the runtime is ONLINE (documented MineHost
 * deviation from Anvil's unconditional cancel) so an offline tap stays visible for retry.
 */
class JoinRequestActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALLOW_JOIN_REQUEST) return
        val serverId = intent.getStringExtra(EXTRA_SERVER_ID)?.takeIf { it.isNotBlank() } ?: return
        val playerName = intent.getStringExtra(EXTRA_PLAYER_NAME) ?: return
        val playerUuid = intent.getStringExtra(EXTRA_PLAYER_UUID)?.takeIf { it.isNotBlank() }
        val application = context.applicationContext as? MineHostApplication ?: return

        val status = application.serverManager.getStatus(serverId)
        if (status != ServerStatus.ONLINE) return

        NotificationManagerCompat.from(context)
            .cancel(MineHostNotificationManager.joinRequestNotificationId(serverId, playerName))

        val profile = application.profileRepository.profiles.value.firstOrNull { it.id == serverId }
            ?: return
        val outcome = WhitelistAllowFlow.allowPlayer(
            playerName = playerName,
            playerUuid = playerUuid,
            serverDir = File(profile.serverDirectory),
        )
        if (!outcome.allowed) return
        outcome.consoleCommands.forEach { command ->
            application.serverManager.sendCommand(serverId, command)
        }
        outcome.successLog?.let { line ->
            application.serverManager.emitConsoleLine(serverId, line)
        }
    }

    companion object {
        const val ACTION_ALLOW_JOIN_REQUEST = "com.example.action.ALLOW_JOIN_REQUEST"
        const val EXTRA_SERVER_ID = "server_id"
        const val EXTRA_PLAYER_NAME = "player_name"
        const val EXTRA_PLAYER_UUID = "player_uuid"
    }
}
