package com.example.widget

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.appwidget.AppWidgetManager
import com.example.R
import com.example.server.ServerStatus
import com.example.server.isBlocking
import com.example.server.isTransitioning
import com.example.server.canStart

/**
 * Contract for the MineHost home-screen server widget.
 *
 * Mirrors the Anvil MC widget design (`ServerWidgetProvider` + a configure activity whose
 * `widget_servers` pref maps `w_<appWidgetId> -> serverId`) but with MineHost's own storage and
 * engine model: the mapping lives in `server_widget_prefs` under `server_id_<appWidgetId>`, and
 * every action is delivered back to [ServerWidgetProvider] through an explicit [Intent].
 */
internal object ServerWidgetContract {

    const val PREFS_NAME = "server_widget_prefs"
    const val KEY_SERVER_ID_PREFIX = "server_id_"

    /** Widget component name; also the target of every action PendingIntent below. */
    fun providerComponent(context: Context): ComponentName =
        ComponentName(context, ServerWidgetProvider::class.java)

    const val ACTION_REFRESH = "com.example.widget.action.REFRESH"
    const val ACTION_TOGGLE = "com.example.widget.action.TOGGLE_SERVER"
    const val ACTION_COPY_ADDRESS = "com.example.widget.action.COPY_ADDRESS"
    const val ACTION_OPEN_SERVER = "com.example.widget.action.OPEN_SERVER"

    const val EXTRA_SERVER_ID = "com.example.widget.extra.SERVER_ID"
    const val EXTRA_APPWIDGET_ID = "com.example.widget.extra.APPWIDGET_ID"

    fun widgetPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun serverIdFor(context: Context, appWidgetId: Int): String? =
        widgetPrefs(context).getString("$KEY_SERVER_ID_PREFIX$appWidgetId", null)
            ?.takeIf { it.isNotBlank() }

    fun setServerIdFor(context: Context, appWidgetId: Int, serverId: String?) {
        widgetPrefs(context).edit().apply {
            if (serverId.isNullOrBlank()) {
                remove("$KEY_SERVER_ID_PREFIX$appWidgetId")
            } else {
                putString("$KEY_SERVER_ID_PREFIX$appWidgetId", serverId)
            }
        }.apply()
    }

    fun widgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(providerComponent(context))
    }
}

/** Visual styling attached to a status, chosen so the pill and text read at a glance. */
internal enum class WidgetStatusStyle(val labelRes: Int, val pillRes: Int, val textColor: Int) {
    ONLINE(R.string.widget_status_online, R.drawable.widget_status_online, 0xFF6EE7A0.toInt()),
    SLEEPING(R.string.widget_status_sleeping, R.drawable.widget_status_starting, 0xFF93C5FD.toInt()),
    STARTING(R.string.widget_status_starting, R.drawable.widget_status_starting, 0xFFFFD27A.toInt()),
    STOPPING(R.string.widget_status_stopping, R.drawable.widget_status_starting, 0xFFFFD27A.toInt()),
    STOPPED(R.string.widget_status_stopped, R.drawable.widget_status_stopped, 0xFFB3FFFFFF.toInt()),
    ERROR(R.string.widget_status_error, R.drawable.widget_status_error, 0xFFFF9A9A.toInt());
}

/** How a status should be presented on the widget. Pure function; trivial to unit test. */
internal fun ServerStatus.widgetStyle(): WidgetStatusStyle = when (this) {
    ServerStatus.ONLINE,
    ServerStatus.WORLD_VERIFIED -> WidgetStatusStyle.ONLINE
    ServerStatus.SLEEPING -> WidgetStatusStyle.SLEEPING
    ServerStatus.STOPPING -> WidgetStatusStyle.STOPPING
    ServerStatus.STOPPED -> WidgetStatusStyle.STOPPED
    ServerStatus.CRASHED,
    ServerStatus.FAILED,
    ServerStatus.WORLD_LOAD_FAILED,
    ServerStatus.PORT_MISMATCH,
    ServerStatus.PROTOCOL_MISMATCH -> WidgetStatusStyle.ERROR
    else -> WidgetStatusStyle.STARTING
}

/**
 * True while the widget's toggle button may be pressed. A blocking runtime (any transition or
 * ONLINE) is already owned by the app process, so the widget must not race it.
 */
internal fun ServerStatus.widgetToggleEnabled(): Boolean = !isBlocking() || canStart()

/** True when the widget's toggle button should offer a start (stopped / failed / crashed). */
internal fun ServerStatus.widgetToggleWantsStart(): Boolean = canStart()