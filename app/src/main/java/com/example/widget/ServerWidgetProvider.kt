package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.widget.RemoteViews
import com.example.MineHostApplication
import com.example.R
import com.example.data.ServerProfile
import com.example.server.NetworkUtils
import com.example.server.ServerManager
import com.example.server.ServerStatus
import com.example.server.isTransitioning
import com.example.server.template.TemplateRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MineHost home-screen server widget.
 *
 * Design parity with Anvil MC's `ServerWidgetProvider` (configure-able per server; a START/STOP
 * toggle, an address copy tap, and a manual refresh; push-updated rather than polled, with
 * `updatePeriodMillis` only as a safety net), adapted to MineHost's own storage and engines:
 * - the selected server is stored in `server_widget_prefs` (see [ServerWidgetContract]);
 * - actions arrive back here as explicit intents, so the provider — not a separate receiver —
 *   owns every side effect and every repaint;
 * - work happens off the main thread via `goAsync()`, because [ServerManager.startServer] is a
 *   suspend call that must not block the broadcast.
 *
 * RemoteViews compatibility: this app's minSdk is 26, so every property that has no
 * RemoteViews-annotated setter before API 31 (text colour, background, enabled state) is applied
 * through `RemoteViews.setInt`/`setBoolean`, which reflectively target the underlying View
 * methods and work on every supported API level.
 */
class ServerWidgetProvider : AppWidgetProvider() {

    companion object {
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private const val STANDARD_MIN_WIDTH_DP = 180

        /** Extra used when a widget tap opens the app straight onto a server. */
        const val EXTRA_OPEN_SERVER_ID = "com.example.widget.extra.OPEN_SERVER_ID"

        /**
         * Rebuilds every configured widget from current engine truth.
         *
         * Safe to call from anywhere in the app (status changes, start/stop completion) and from
         * the system ([onUpdate]); a block of this rebuild is idempotent.
         */
        fun refreshAll(context: Context) {
            val app = context.applicationContext as? MineHostApplication ?: return
            val manager = AppWidgetManager.getInstance(context)
            for (appWidgetId in ServerWidgetContract.widgetIds(context)) {
                val serverId = ServerWidgetContract.serverIdFor(context, appWidgetId) ?: continue
                val profile = app.profileRepository.profiles.value.firstOrNull { it.id == serverId } ?: continue
                updateWidget(manager, context, appWidgetId, profile, app.serverManager)
            }
        }

        private fun updateWidget(
            manager: AppWidgetManager,
            context: Context,
            appWidgetId: Int,
            profile: ServerProfile,
            serverManager: ServerManager,
        ) {
            val status = serverManager.getStatus(profile.id)
            val views = buildRemoteViews(context, appWidgetId, profile, serverManager, status)
            manager.updateAppWidget(appWidgetId, views)
        }

        private fun buildRemoteViews(
            context: Context,
            appWidgetId: Int,
            profile: ServerProfile,
            serverManager: ServerManager,
            status: ServerStatus,
        ): RemoteViews {
            val manager = AppWidgetManager.getInstance(context)
            val minWidth = manager.getAppWidgetOptions(appWidgetId)
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, STANDARD_MIN_WIDTH_DP)
            return if (minWidth < STANDARD_MIN_WIDTH_DP) {
                buildSmallRemoteViews(context, appWidgetId, profile, serverManager, status)
            } else {
                buildStandardRemoteViews(context, appWidgetId, profile, serverManager, status)
            }
        }

        private fun buildStandardRemoteViews(
            context: Context,
            appWidgetId: Int,
            profile: ServerProfile,
            serverManager: ServerManager,
            status: ServerStatus,
        ): RemoteViews {
            val style = status.widgetStyle()
            val views = RemoteViews(context.packageName, R.layout.widget_server).apply {
                setTextViewText(R.id.widget_server_name, profile.name)
                setTextViewText(R.id.widget_status, context.getString(style.labelRes))
                setInt(R.id.widget_status, "setBackgroundResource", style.pillRes)
                setInt(R.id.widget_status, "setTextColor", style.textColor)

                applyToggle(this, context, appWidgetId, profile, status)

                setOnClickPendingIntent(
                    R.id.widget_action_refresh,
                    actionIntent(context, appWidgetId, profile.id, ServerWidgetContract.ACTION_REFRESH)
                )
                setOnClickPendingIntent(
                    R.id.widget_action_copy,
                    actionIntent(context, appWidgetId, profile.id, ServerWidgetContract.ACTION_COPY_ADDRESS)
                )

                // Tapping the header or detail row opens the server in the app.
                val openIntent = actionIntent(context, appWidgetId, profile.id, ServerWidgetContract.ACTION_OPEN_SERVER)
                setOnClickPendingIntent(R.id.widget_header_row, openIntent)
                setOnClickPendingIntent(R.id.widget_detail, openIntent)
            }
            fillDetail(views, context, profile, serverManager, status)
            return views
        }

        private fun buildSmallRemoteViews(
            context: Context,
            appWidgetId: Int,
            profile: ServerProfile,
            serverManager: ServerManager,
            status: ServerStatus,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_server_small).apply {
                setTextViewText(R.id.widget_server_name, profile.name)
                setInt(R.id.widget_status, "setBackgroundResource", status.widgetStyle().pillRes)
                setTextViewText(R.id.widget_status, context.getString(status.widgetStyle().labelRes))
                setInt(R.id.widget_status, "setTextColor", status.widgetStyle().textColor)

                applyToggle(this, context, appWidgetId, profile, status)

                setOnClickPendingIntent(R.id.widget_icon, actionIntent(context, appWidgetId, profile.id, ServerWidgetContract.ACTION_OPEN_SERVER))
            }
            return views
        }

        /** Shared toggle-button styling and click wiring for both widget sizes. */
        private fun applyToggle(
            views: RemoteViews,
            context: Context,
            appWidgetId: Int,
            profile: ServerProfile,
            status: ServerStatus,
        ) {
            val wantsStart = status.widgetToggleWantsStart()
            val enabled = status.widgetToggleEnabled()
            views.setTextViewText(
                R.id.widget_action_toggle,
                context.getString(if (wantsStart) R.string.widget_action_start else R.string.widget_action_stop)
            )
            views.setBoolean(R.id.widget_action_toggle, "setEnabled", enabled)
            views.setInt(
                R.id.widget_action_toggle,
                "setBackgroundResource",
                if (enabled) R.drawable.widget_button_background else R.drawable.widget_button_background_disabled
            )
            views.setOnClickPendingIntent(
                R.id.widget_action_toggle,
                actionIntent(context, appWidgetId, profile.id, ServerWidgetContract.ACTION_TOGGLE)
            )
        }

        /** Fills the shared detail row: engine, uptime, players, and the LAN address when online. */
        private fun fillDetail(
            views: RemoteViews,
            context: Context,
            profile: ServerProfile,
            serverManager: ServerManager,
            status: ServerStatus,
        ) {
            val engine = TemplateRegistry.ALL_TEMPLATES.find { it.id == profile.engineId }
            val detail = buildString {
                append(engine?.name ?: profile.engineId)
                if (status == ServerStatus.ONLINE) {
                    append(" • ")
                    append(context.getString(R.string.widget_players_count, serverManager.getPlayerNames(profile.id).size, profile.maxPlayers))
                    formatWidgetUptime(serverManager.getRuntimeSnapshot(profile.id).uptimeMillis)?.let {
                        append(" • ")
                        append(it)
                    }
                }
            }
            views.setTextViewText(R.id.widget_detail, detail)

            val address = serverAddressFor(context, profile, serverManager, status)
            if (address != null) {
                views.setTextViewText(R.id.widget_address, address)
                views.setViewVisibility(R.id.widget_address, android.view.View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_address, android.view.View.GONE)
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
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                flags = flags or PendingIntent.FLAG_IMMUTABLE
            }
            return PendingIntent.getBroadcast(context, (appWidgetId.toString() + action).hashCode(), intent, flags)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // A cold process has no loaded profiles yet; the application loads them in onCreate, so
        // wait for that instead of rendering an empty card.
        val app = context.applicationContext as? MineHostApplication ?: return
        val pendingResult = goAsync()
        widgetScope.launch {
            try {
                app.profileRepository.loadProfiles()
                for (appWidgetId in appWidgetIds) {
                    val serverId = ServerWidgetContract.serverIdFor(context, appWidgetId) ?: continue
                    val profile = withContext(Dispatchers.IO) {
                        app.profileRepository.profiles.value.firstOrNull { it.id == serverId }
                    } ?: continue
                    updateWidget(appWidgetManager, context, appWidgetId, profile, app.serverManager)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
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
        app.profileRepository.loadProfiles()
        val serverId = intent.getStringExtra(ServerWidgetContract.EXTRA_SERVER_ID)
        val appWidgetId = intent.getIntExtra(ServerWidgetContract.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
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
            ServerWidgetContract.ACTION_TOGGLE -> toggleServer(app.serverManager, profile)
        }

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && profile != null) {
            updateWidget(AppWidgetManager.getInstance(context), context, appWidgetId, profile, app.serverManager)
        } else {
            refreshAll(context)
        }
    }

    private suspend fun toggleServer(serverManager: ServerManager, profile: ServerProfile?) {
        if (profile == null) return
        val status = serverManager.getStatus(profile.id)
        if (status.widgetToggleWantsStart()) {
            serverManager.startServer(profile.id, profile.memoryMb)
        } else if (status == ServerStatus.ONLINE || status.isTransitioning()) {
            serverManager.stopServer(profile.id)
        }
    }

    private fun copyAddress(context: Context, app: MineHostApplication, profile: ServerProfile?) {
        if (profile == null) return
        val status = app.serverManager.getStatus(profile.id)
        val address = serverAddressFor(context, profile, app.serverManager, status)
            ?: "${NetworkUtils.getLocalIpAddress(context).ifBlank { return }}:${profile.port}"
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.widget_address_label), address))
        android.widget.Toast.makeText(
            context,
            context.getString(R.string.widget_address_copied, address),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun launchApp(context: Context, serverId: String?) {
        val intent = Intent(context, com.example.MainActivity::class.java).apply {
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

/** Elapsed uptime such as "1h 4m" / "42m" / "12s"; null when the snapshot has no start time. */
internal fun formatWidgetUptime(uptimeMillis: Long?): String? {
    if (uptimeMillis == null || uptimeMillis <= 0L) return null
    return DateUtils.formatElapsedTime(uptimeMillis / 1000L)
}