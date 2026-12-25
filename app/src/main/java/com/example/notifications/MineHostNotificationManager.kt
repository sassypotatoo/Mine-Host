package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.data.NotificationSettingsState
import java.util.Calendar

/**
 * Local-only notifications for the real server process and backup jobs.
 * This class does not contact any cloud account or marketplace service.
 */
class MineHostNotificationManager(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        // Channel creation moved to MineHostApplication onCreate
    }

    fun notifyServerProblem(
        title: String,
        message: String,
        settings: NotificationSettingsState,
        critical: Boolean = true
    ): NotificationResult {
        if (critical && !settings.crashAlerts) return NotificationResult.SkippedDisabled
        if (!critical && !settings.serverOfflineAlerts) return NotificationResult.SkippedDisabled
        return post(
            id = SERVER_ALERT_ID,
            title = title,
            message = message,
            settings = settings,
            critical = critical
        )
    }

    fun cancelServerProblem() {
        manager.cancel(SERVER_ALERT_ID)
    }

    fun notifyBackupCompleted(message: String, settings: NotificationSettingsState): NotificationResult {
        if (!settings.backupReminders) return NotificationResult.SkippedDisabled
        return post(
            id = BACKUP_ALERT_ID,
            title = "MineHost backup completed",
            message = message,
            settings = settings,
            critical = false
        )
    }

    /**
     * F40 / Anvil A-114: local notification when a player joins a server with the option on.
     * Anvil title = "<player> joined", body = server name. The notification ID is per-server
     * because MineHost can run several servers at once (Anvil's fixed 8851 assumes one service).
     */
    fun notifyPlayerJoined(
        serverName: String,
        playerName: String,
        serverId: String,
        settings: NotificationSettingsState,
        firstTime: Boolean = false,
    ): NotificationResult = notifyPlayerJoinedBatch(
        serverId = serverId,
        serverName = serverName,
        playerNames = listOf(playerName),
        firstTime = firstTime,
        settings = settings,
    )

    /**
     * F40 / Anvil H1/j flush copy: the title is "<last> +N joined" when a batch
     * contains more than one name, "<name> joined for the first time" for a
     * single new roster player, otherwise "<name> joined"; the body is the server name.
     */
    fun notifyPlayerJoinedBatch(
        serverId: String,
        serverName: String,
        playerNames: List<String>,
        firstTime: Boolean,
        settings: NotificationSettingsState,
    ): NotificationResult {
        if (!settings.playerJoinAlerts) return NotificationResult.SkippedDisabled
        if (playerNames.isEmpty()) return NotificationResult.SkippedDisabled
        val lastName = playerNames.last()
        val title = when {
            playerNames.size > 1 -> "$lastName +${playerNames.size - 1} joined"
            firstTime -> "${playerNames.single()} joined for the first time"
            else -> "${playerNames.single()} joined"
        }
        return post(
            id = joinNotificationId(serverId, lastName),
            title = title,
            message = serverName,
            settings = settings,
            critical = false,
            channelId = PLAYER_ACTIVITY_CHANNEL,
        )
    }

    /**
     * F41a / Anvil A-115: whitelist rejection notice with a one-tap Allow action. Like Anvil,
     * the action is always shown; the receiver ignores it unless the runtime is live. The body
     * uses Anvil's copy (server name · not on the whitelist) and warns only for offline-mode
     * servers without a Floodgate UUID.
     */
    fun notifyJoinRequest(
        serverId: String,
        serverName: String,
        playerName: String,
        offlineModeWarning: Boolean,
        settings: NotificationSettingsState,
        playerUuid: String? = null,
        titlePlayerName: String = playerName,
    ): NotificationResult {
        if (!settings.joinRequestAlerts) return NotificationResult.SkippedDisabled
        val id = joinRequestNotificationId(serverId, playerName)
        val intent = android.content.Intent(context, JoinRequestActionReceiver::class.java).apply {
            action = JoinRequestActionReceiver.ACTION_ALLOW_JOIN_REQUEST
            putExtra(JoinRequestActionReceiver.EXTRA_SERVER_ID, serverId)
            putExtra(JoinRequestActionReceiver.EXTRA_PLAYER_NAME, playerName)
            if (playerUuid != null) {
                putExtra(JoinRequestActionReceiver.EXTRA_PLAYER_UUID, playerUuid)
            }
        }
        val pendingIntent = android.app.PendingIntent.getBroadcast(
            context,
            id,
            intent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val actions = listOf(NotificationCompat.Action(0, "Allow", pendingIntent))
        val message = if (offlineModeWarning) {
            "$serverName · not on the whitelist. Names aren't checked here, so only allow people you know."
        } else {
            "$serverName · not on the whitelist"
        }
        return post(
            id = id,
            title = "$titlePlayerName wants to join",
            message = message,
            settings = settings,
            critical = false,
            actions = actions,
            channelId = JOIN_REQUESTS_CHANNEL,
        )
    }

    fun notifyNewBuild(id: Int, engineId: String, releaseName: String, settings: NotificationSettingsState): NotificationResult {
        // Notification for new engine builds detected
        return post(
            id = id,
            title = "New $engineId build detected",
            message = "New build $releaseName detected. Compatibility verification is pending.",
            settings = settings,
            critical = false
        )
    }

    private fun post(
        id: Int,
        title: String,
        message: String,
        settings: NotificationSettingsState,
        critical: Boolean,
        actions: List<NotificationCompat.Action> = emptyList(),
        channelId: String = CHANNEL_ID,
    ): NotificationResult {
        if (!manager.areNotificationsEnabled()) return NotificationResult.SkippedPermissionDenied
        val quiet = settings.quietHoursEnabled && isQuietHours() && !critical
        
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pendingIntent = android.app.PendingIntent.getActivity(
            context,
            id,
            intent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(if (critical) android.R.drawable.stat_notify_error else android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(if (critical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)

        actions.forEach { builder.addAction(it) }
        if (quiet || !settings.sound) builder.setSilent(true)
        if (!quiet && settings.vibration) builder.setVibrate(longArrayOf(0L, 180L, 90L, 180L))
        else builder.setVibrate(longArrayOf(0L))

        return try {
            manager.notify(id, builder.build())
            NotificationResult.Posted
        } catch (e: Exception) {
            NotificationResult.Failed(e.message ?: "Unknown error")
        }
    }

    sealed class NotificationResult {
        object Posted : NotificationResult()
        object SkippedDisabled : NotificationResult()
        object SkippedPermissionDenied : NotificationResult()
        data class Failed(val message: String) : NotificationResult()
    }

    private fun isQuietHours(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 22 || hour < 7
    }

    companion object {
        const val CHANNEL_ID = "minehost_local_server_alerts"
        const val PLAYER_ACTIVITY_CHANNEL = "player_activity_channel"
        const val JOIN_REQUESTS_CHANNEL = "join_requests_channel"
        const val SERVER_ALERT_ID = 4101
        const val BACKUP_ALERT_ID = 4102
        const val NEW_BUILD_ALERT_ID = 4103
        const val PLAYER_JOIN_BASE_ID = 20000
        const val JOIN_REQUEST_BASE_ID = 40000

        fun joinNotificationId(serverId: String, playerName: String): Int =
            PLAYER_JOIN_BASE_ID + ((serverId + ":" + playerName.lowercase()).hashCode() and 0x3FFF)

        fun joinRequestNotificationId(serverId: String, playerName: String): Int =
            JOIN_REQUEST_BASE_ID + ((serverId + ":" + playerName.lowercase()).hashCode() and 0x3FFF)
        
        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val system = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MineHost server alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Local Minecraft server status and backup alerts"
                enableVibration(true)
            }
            system.createNotificationChannel(channel)
            system.createNotificationChannel(
                NotificationChannel(
                    PLAYER_ACTIVITY_CHANNEL,
                    "Player activity",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "When someone joins a server that has this turned on"
                    setShowBadge(false)
                }
            )
            system.createNotificationChannel(
                NotificationChannel(
                    JOIN_REQUESTS_CHANNEL,
                    "Join requests",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "When the whitelist turns someone away, allow them with one tap"
                    setShowBadge(false)
                }
            )
        }
    }
}
