package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.MineHostApplication
import com.example.server.ServerStatus

/**
 * F41a / Anvil A-115: executes the notification "Allow" action for a whitelist join request.
 * The whitelist change is only sent to a live, online runtime; nothing is faked offline.
 */
class JoinRequestActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALLOW_JOIN_REQUEST) return
        val serverId = intent.getStringExtra(EXTRA_SERVER_ID)?.takeIf { it.isNotBlank() } ?: return
        val rawName = intent.getStringExtra(EXTRA_PLAYER_NAME) ?: return
        val playerName = safePlayerName(rawName) ?: return
        val application = context.applicationContext as? MineHostApplication ?: return

        val status = application.serverManager.getStatus(serverId)
        if (status == ServerStatus.ONLINE) {
            val argument = if (playerName.any(Char::isWhitespace)) "\"$playerName\"" else playerName
            application.serverManager.sendCommand(serverId, "whitelist add $argument")
            NotificationManagerCompat.from(context)
                .cancel(MineHostNotificationManager.joinRequestNotificationId(serverId, playerName))
        }
    }

    private fun safePlayerName(raw: String): String? {
        val cleaned = raw.replace(Regex("[\\r\\n\\u0000\"]"), "").trim()
        if (cleaned.isEmpty() || cleaned.length > 16) return null
        if (!cleaned.all { it.isLetterOrDigit() || it in setOf('_', ' ', '.', '-') }) return null
        return cleaned
    }

    companion object {
        const val ACTION_ALLOW_JOIN_REQUEST = "com.example.action.ALLOW_JOIN_REQUEST"
        const val EXTRA_SERVER_ID = "server_id"
        const val EXTRA_PLAYER_NAME = "player_name"
    }
}
