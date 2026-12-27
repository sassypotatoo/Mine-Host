package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.MineHostApplication
import com.example.R
import com.example.data.ServerEdition
import com.example.data.ServerProfile
import com.example.server.NetworkUtils
import com.example.server.ServerManager
import com.example.server.ServerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MineHost home-screen server widget.
 *
 * Visual and behavioral parity with Anvil MC's `ServerWidgetProvider`:
 * - a 1-row small layout (icon, name, status dot, circular start/stop action) and a resizable
 *   medium layout (address panel + players/uptime footer) selected when the widget is at least
 *   100dp tall, matching the recovered provider's height threshold;
 * - per-widget selection with an Automatic fallback (running, selected, recently started, first)
 *   and an "Add widget" configure screen;
 * - real runtime state only: address, player count and uptime are read from MineHost's own
 *   ServerManager; no placeholder statistics are shown when the server is offline.
 *
 * Actions arrive back here as explicit intents, so the provider — not a separate receiver — owns
 * every side effect and repaint. Work happens off the main thread via `goAsync()` because
 * [ServerManager.startServer]/[ServerManager.stopServer] are suspend calls.
 */
class ServerWidgetProvider : AppWidgetProvider() {

    companion object {
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private const val MEDIUM_MIN_HEIGHT_DP = 100
        private val statusObserverInstalled = AtomicBoolean(false)

        /** Extra used when a widget tap opens the app straight onto a server. */
        const val EXTRA_OPEN_SERVER_ID = "com.example.widget.extra.OPEN_SERVER_ID"

        /**
         * Refreshes placed widgets on every runtime status change for the lifetime of this app
         * process. MainViewModel also repaints widgets while its reconciliation loop runs; this
         * listener covers actions started from a widget when the UI process has no ViewModel yet,
         * so a STARTING widget settles to ONLINE or OFFLINE on its own.
         */
        private fun ensureStatusObserver(app: MineHostApplication) {
            if (!statusObserverInstalled.compareAndSet(false, true)) return
            app.serverManager.addStatusListener { _ ->
                if (ServerWidgetContract.widgetIds(app).isNotEmpty()) {
                    refreshAll(app)
                }
            }
        }

        /**
         * Rebuilds every configured widget from current engine truth.
         *
         * Safe to call from anywhere in the app (status changes, start/stop completion) and from
         * the system ([onUpdate]); a block of this rebuild is idempotent.
         */
        fun refreshAll(context: Context) {
            val app = context.applicationContext as? MineHostApplication ?: return
            val manager = AppWidgetManager.getInstance(context)
            val profiles = app.profileRepository.profiles.value
            for (appWidgetId in ServerWidgetContract.widgetIds(context)) {
                updateWidget(manager, context, app, appWidgetId, profiles)
            }
        }

        private fun updateWidget(
            manager: AppWidgetManager,
            context: Context,
            app: MineHostApplication,
            appWidgetId: Int,
            profiles: List<ServerProfile>,
        ) {
            val profile = resolveProfile(context, app, appWidgetId, profiles)
            val views = if (profile == null) {
                buildNoServerRemoteViews(context, appWidgetId)
            } else {
                buildRemoteViews(context, app, appWidgetId, profile)
            }
            manager.updateAppWidget(appWidgetId, views)
        }

        /**
         * Explicit selection when it still exists, otherwise the Automatic order from Anvil:
         * running server, selected server, most recently started profile, first profile.
         */
        private fun resolveProfile(
            context: Context,
            app: MineHostApplication,
            appWidgetId: Int,
            profiles: List<ServerProfile>,
        ): ServerProfile? {
            if (profiles.isEmpty()) return null
            val configured = ServerWidgetContract.serverIdFor(context, appWidgetId)
            val running = profiles.firstOrNull { app.serverManager.getStatus(it.id) == ServerStatus.ONLINE }?.id
            val selected = context.getSharedPreferences(ServerTileService.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(ServerTileService.KEY_SELECTED_SERVER_ID, null)
            val recent = profiles
                .filter { it.lastStartedAt != null }
                .maxByOrNull { it.lastStartedAt ?: 0L }
                ?.id
            val resolvedId = chooseWidgetServerId(
                configuredServerId = configured,
                profileIds = profiles.map { it.id },
                runningServerId = running,
                selectedServerId = selected,
                recentlyStartedServerId = recent,
            )
            return profiles.firstOrNull { it.id == resolvedId }
        }

        private fun isMedium(context: Context, appWidgetId: Int): Boolean {
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
            return options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) >= MEDIUM_MIN_HEIGHT_DP
        }

        private fun buildRemoteViews(
            context: Context,
            app: MineHostApplication,
            appWidgetId: Int,
            profile: ServerProfile,
        ): RemoteViews {
            val serverManager = app.serverManager
            val status = serverManager.getStatus(profile.id)
            val style = status.widgetStyle()
            val medium = isMedium(context, appWidgetId)
            val layout = if (medium) R.layout.widget_server else R.layout.widget_server_small
            val views = RemoteViews(context.packageName, layout)

            views.setImageViewResource(R.id.widget_icon, R.mipmap.ic_launcher)
            views.setTextViewText(R.id.widget_server_name, profile.name)
            views.setTextViewText(R.id.widget_status, context.getString(style.labelRes))
            views.setInt(R.id.widget_dot, "setColorFilter", style.dotColor)
            views.setInt(R.id.widget_status, "setTextColor", style.textColor)

            val openIntent = openAppPendingIntent(context, appWidgetId, profile.id)
            views.setOnClickPendingIntent(R.id.widget_root, openIntent)
            if (medium) {
                views.setOnClickPendingIntent(R.id.widget_header_row, openIntent)
            }

            applyAction(views, context, appWidgetId, profile, status, serverManager, openIntent)
            if (medium) {
                fillMediumDetails(views, context, appWidgetId, profile, status, serverManager, openIntent)
            }
            return views
        }

        private fun buildNoServerRemoteViews(context: Context, appWidgetId: Int): RemoteViews {
            val medium = isMedium(context, appWidgetId)
            val layout = if (medium) R.layout.widget_server else R.layout.widget_server_small
            val views = RemoteViews(context.packageName, layout)
            val style = WidgetStatusStyle.STOPPED

            views.setImageViewResource(R.id.widget_icon, R.mipmap.ic_launcher)
            views.setTextViewText(R.id.widget_server_name, context.getString(R.string.widget_no_server))
            views.setTextViewText(R.id.widget_status, context.getString(style.labelRes))
            views.setInt(R.id.widget_dot, "setColorFilter", style.dotColor)
            views.setInt(R.id.widget_status, "setTextColor", style.textColor)
            views.setViewVisibility(R.id.widget_action_toggle, View.GONE)

            val openIntent = openAppPendingIntent(context, appWidgetId, null)
            views.setOnClickPendingIntent(R.id.widget_root, openIntent)
            if (medium) {
                views.setOnClickPendingIntent(R.id.widget_header_row, openIntent)
                views.setViewVisibility(R.id.widget_address_pill_java, View.GONE)
                views.setViewVisibility(R.id.widget_address_pill_bedrock, View.GONE)
                views.setTextViewText(R.id.widget_address, context.getString(R.string.widget_never_started))
                views.setTextViewText(R.id.widget_address_hint, context.getString(R.string.widget_start_hint))
                views.setViewVisibility(R.id.widget_address_hint, View.VISIBLE)
                views.setViewVisibility(R.id.widget_copy_icon, View.GONE)
                views.setOnClickPendingIntent(R.id.widget_address_row, openIntent)

                views.setImageViewResource(R.id.widget_stat_icon1, R.drawable.anvil_ic_lucide_users)
                views.setImageViewResource(R.id.widget_stat_icon2, R.drawable.anvil_ic_clock)
                views.setInt(R.id.widget_stat_icon1, "setColorFilter", 0xB3FFFFFF.toInt())
                views.setInt(R.id.widget_stat_icon2, "setColorFilter", 0xB3FFFFFF.toInt())
                views.setTextViewText(R.id.widget_stat_label1, context.getString(R.string.widget_players_label))
                views.setTextViewText(R.id.widget_stat_label2, context.getString(R.string.widget_uptime))
                views.setTextViewText(R.id.widget_stat_value1, "—")
                views.setTextViewText(R.id.widget_stat_value2, "—")
                views.setViewVisibility(R.id.widget_uptime_value, View.GONE)
            }
            return views
        }

        /** Circular action button: start, stop, open-app guard, or hidden while transitioning. */
        private fun applyAction(
            views: RemoteViews,
            context: Context,
            appWidgetId: Int,
            profile: ServerProfile,
            status: ServerStatus,
            serverManager: ServerManager,
            openIntent: PendingIntent,
        ) {
            val playerCount = if (status == ServerStatus.ONLINE) {
                serverManager.getPlayerNames(profile.id).size
            } else {
                0
            }
            when (val kind = status.widgetActionKind(playerCount)) {
                WidgetActionKind.OPEN_APP -> {
                    views.setViewVisibility(R.id.widget_action_toggle, View.GONE)
                }
                WidgetActionKind.START,
                WidgetActionKind.STOP,
                WidgetActionKind.STOP_CONFIRM -> {
                    val wantsStart = kind == WidgetActionKind.START
                    views.setViewVisibility(R.id.widget_action_toggle, View.VISIBLE)
                    views.setImageViewResource(
                        R.id.widget_action_icon,
                        if (wantsStart) R.drawable.anvil_ic_play_solid else R.drawable.anvil_ic_stop_solid
                    )
                    views.setInt(
                        R.id.widget_action_icon,
                        "setColorFilter",
                        if (wantsStart) 0xFF43CC6D.toInt() else 0xFFFF5F56.toInt()
                    )
                    val description = context.getString(
                        if (wantsStart) R.string.widget_action_start else R.string.widget_action_stop,
                        profile.name
                    )
                    views.setContentDescription(R.id.widget_action_toggle, description)
                    val click = actionIntent(
                        context,
                        appWidgetId,
                        profile.id,
                        ServerWidgetContract.ACTION_TOGGLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_action_toggle, click)
                }
            }
        }

        private fun fillMediumDetails(
            views: RemoteViews,
            context: Context,
            appWidgetId: Int,
            profile: ServerProfile,
            status: ServerStatus,
            serverManager: ServerManager,
            openIntent: PendingIntent,
        ) {
            val javaEdition = profile.edition == ServerEdition.JAVA
            views.setViewVisibility(R.id.widget_address_pill_java, if (javaEdition) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_address_pill_bedrock, if (javaEdition) View.GONE else View.VISIBLE)

            val address = serverAddressFor(context, profile, serverManager, status)
            if (address != null) {
                views.setTextViewText(R.id.widget_address, address)
                views.setTextViewText(R.id.widget_address_hint, context.getString(R.string.widget_tap_to_copy))
                views.setViewVisibility(R.id.widget_address_hint, View.VISIBLE)
                views.setViewVisibility(R.id.widget_copy_icon, View.VISIBLE)
                views.setContentDescription(R.id.widget_address_row, context.getString(R.string.widget_tap_to_copy))
                views.setOnClickPendingIntent(
                    R.id.widget_address_row,
                    actionIntent(context, appWidgetId, profile.id, ServerWidgetContract.ACTION_COPY_ADDRESS)
                )
            } else {
                val labelRes = when {
                    status == ServerStatus.ONLINE -> R.string.widget_address_unavailable
                    profile.lastStartedAt == null -> R.string.widget_never_started
                    else -> R.string.widget_offline_no_address
                }
                views.setTextViewText(R.id.widget_address, context.getString(labelRes))
                if (status == ServerStatus.ONLINE) {
                    views.setViewVisibility(R.id.widget_address_hint, View.GONE)
                } else {
                    views.setTextViewText(R.id.widget_address_hint, context.getString(R.string.widget_start_hint))
                    views.setViewVisibility(R.id.widget_address_hint, View.VISIBLE)
                }
                views.setViewVisibility(R.id.widget_copy_icon, View.GONE)
                views.setOnClickPendingIntent(R.id.widget_address_row, openIntent)
            }

            views.setImageViewResource(R.id.widget_stat_icon1, R.drawable.anvil_ic_lucide_users)
            views.setImageViewResource(R.id.widget_stat_icon2, R.drawable.anvil_ic_clock)
            views.setInt(R.id.widget_stat_icon1, "setColorFilter", 0xB3FFFFFF.toInt())
            views.setInt(R.id.widget_stat_icon2, "setColorFilter", 0xB3FFFFFF.toInt())
            views.setTextViewText(R.id.widget_stat_label1, context.getString(R.string.widget_players_label))
            views.setTextViewText(R.id.widget_stat_label2, context.getString(R.string.widget_uptime))

            if (status == ServerStatus.ONLINE) {
                val players = serverManager.getPlayerNames(profile.id).size
                views.setTextViewText(
                    R.id.widget_stat_value1,
                    context.getString(R.string.widget_players_value, players, profile.maxPlayers)
                )
                val uptime = serverManager.getRuntimeSnapshot(profile.id).uptimeMillis
                if (uptime != null && uptime > 0L) {
                    views.setViewVisibility(R.id.widget_stat_value2, View.GONE)
                    views.setViewVisibility(R.id.widget_uptime_value, View.VISIBLE)
                    views.setChronometer(
                        R.id.widget_uptime_value,
                        SystemClock.elapsedRealtime() - uptime,
                        null,
                        true
                    )
                } else {
                    views.setViewVisibility(R.id.widget_stat_value2, View.VISIBLE)
                    views.setTextViewText(R.id.widget_stat_value2, "—")
                    views.setViewVisibility(R.id.widget_uptime_value, View.GONE)
                }
            } else {
                views.setTextViewText(R.id.widget_stat_value1, "—")
                views.setTextViewText(R.id.widget_stat_value2, "—")
                views.setViewVisibility(R.id.widget_stat_value2, View.VISIBLE)
                views.setViewVisibility(R.id.widget_uptime_value, View.GONE)
            }
        }

        private fun serverAddressFor(
            context: Context,
            profile: ServerProfile,
            serverManager: ServerManager,
            status: ServerStatus,
        ): String? {
            if (status != ServerStatus.ONLINE) return null
            val snapshot = serverManager.getRuntimeSnapshot(profile.id)
            val host = snapshot.lanAddress ?: NetworkUtils.getLocalIpAddress(context).ifBlank { null } ?: return null
            val port = snapshot.port ?: profile.port
            return "$host:$port"
        }

        private fun immutableFlags(): Int =
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_IMMUTABLE else 0

        private fun actionIntent(
            context: Context,
            appWidgetId: Int,
            serverId: String,
            action: String,
        ): PendingIntent {
            val intent = Intent(context, ServerWidgetProvider::class.java).apply {
                this.action = action
                putExtra(ServerWidgetContract.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(ServerWidgetContract.EXTRA_SERVER_ID, serverId)
            }
            return PendingIntent.getBroadcast(
                context,
                (appWidgetId.toString() + action).hashCode(),
                intent,
                immutableFlags()
            )
        }

        private fun openAppPendingIntent(context: Context, appWidgetId: Int, serverId: String?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                if (!serverId.isNullOrBlank()) {
                    putExtra(EXTRA_OPEN_SERVER_ID, serverId)
                }
            }
            return PendingIntent.getActivity(
                context,
                (appWidgetId.toString() + "open").hashCode(),
                intent,
                immutableFlags()
            )
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // A cold process has no loaded profiles yet; the application loads them in onCreate, so
        // wait for that instead of rendering an empty card.
        val app = context.applicationContext as? MineHostApplication ?: return
        ensureStatusObserver(app)
        val pendingResult = goAsync()
        widgetScope.launch {
            try {
                app.profileRepository.loadProfiles()
                val profiles = withContext(Dispatchers.IO) { app.profileRepository.profiles.value }
                for (appWidgetId in appWidgetIds) {
                    updateWidget(appWidgetManager, context, app, appWidgetId, profiles)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (appWidgetId in appWidgetIds) {
            ServerWidgetContract.setServerIdFor(context, appWidgetId, null)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: run {
            super.onReceive(context, intent)
            return
        }
        if (action == ServerWidgetContract.ACTION_REFRESH ||
            action == ServerWidgetContract.ACTION_TOGGLE ||
            action == ServerWidgetContract.ACTION_COPY_ADDRESS ||
            action == ServerWidgetContract.ACTION_OPEN_SERVER
        ) {
            val pendingResult = goAsync()
            widgetScope.launch {
                try {
                    handleAction(context, intent, action)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    private suspend fun handleAction(context: Context, intent: Intent, action: String) {
        val app = context.applicationContext as? MineHostApplication ?: return
        ensureStatusObserver(app)
        app.profileRepository.loadProfiles()
        val serverId = intent.getStringExtra(ServerWidgetContract.EXTRA_SERVER_ID)
        val appWidgetId = intent.getIntExtra(
            ServerWidgetContract.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val profile = withContext(Dispatchers.IO) {
            app.profileRepository.profiles.value.firstOrNull { it.id == serverId }
        }

        when (action) {
            ServerWidgetContract.ACTION_OPEN_SERVER -> {
                launchApp(context, serverId)
                return
            }
            ServerWidgetContract.ACTION_REFRESH -> {
                refreshAll(context)
                return
            }
            ServerWidgetContract.ACTION_COPY_ADDRESS -> {
                copyAddress(context, app, profile)
                refreshAll(context)
                return
            }
            ServerWidgetContract.ACTION_TOGGLE -> toggleServer(context, app.serverManager, profile)
        }

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && profile != null) {
            updateWidget(AppWidgetManager.getInstance(context), context, app, appWidgetId, listOf(profile))
        } else {
            refreshAll(context)
        }
    }

    private suspend fun toggleServer(context: Context, serverManager: ServerManager, profile: ServerProfile?) {
        if (profile == null) return
        val status = serverManager.getStatus(profile.id)
        val playerCount = if (status == ServerStatus.ONLINE) {
            serverManager.getPlayerNames(profile.id).size
        } else {
            0
        }
        when (status.widgetActionKind(playerCount)) {
            WidgetActionKind.START -> serverManager.startServer(profile.id, profile.memoryMb)
            WidgetActionKind.STOP -> serverManager.stopServer(profile.id)
            WidgetActionKind.STOP_CONFIRM -> {
                android.widget.Toast.makeText(
                    context,
                    context.getString(R.string.widget_players_online_toast),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                launchApp(context, profile.id)
            }
            WidgetActionKind.OPEN_APP -> Unit
        }
    }

    private fun copyAddress(context: Context, app: MineHostApplication, profile: ServerProfile?) {
        if (profile == null) return
        val status = app.serverManager.getStatus(profile.id)
        val address = serverAddressFor(context, profile, app.serverManager, status) ?: run {
            val host = NetworkUtils.getLocalIpAddress(context).ifBlank { return }
            host + ":" + profile.port
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.widget_address_label), address))
        android.widget.Toast.makeText(
            context,
            context.getString(R.string.widget_address_copied, address),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun launchApp(context: Context, serverId: String?) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            if (!serverId.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_SERVER_ID, serverId)
            }
        }
        context.startActivity(intent)
    }
}
