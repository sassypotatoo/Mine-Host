package com.example.server.setup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/** Real permission snapshot captured before a UI-initiated server start. */
data class SetupPermissionFlags(
    val notificationsMissing: Boolean,
    val batteryMissing: Boolean,
    val vpnActive: Boolean,
)

enum class SetupPermissionStep(val pageIndex: Int) {
    INTRO(0),
    NOTIFICATIONS(1),
    BATTERY(2),
    VPN(3),
}

sealed interface SetupPermissionsDecision {
    data object Start : SetupPermissionsDecision
    data class ShowSheet(
        val startStep: SetupPermissionStep,
        val flags: SetupPermissionFlags,
    ) : SetupPermissionsDecision
}

/** The server start that is waiting for the setup-permissions sheet to finish. */
data class PendingSetupPermissions(
    val serverId: String,
    val startStep: SetupPermissionStep,
    val flags: SetupPermissionFlags,
)

/**
 * Ported from ServersFragment.t1 / J4 / F4 / q4 / y0:
 * - completed: only re-check battery + VPN.
 * - not completed: show the intro when notifications or battery exemption are missing;
 *   otherwise fall through to the same battery + VPN check (without marking completed).
 */
object SetupPermissionsLogic {
    fun plan(
        completed: Boolean,
        notificationsGranted: Boolean,
        ignoringBatteryOptimizations: Boolean,
        vpnActive: Boolean,
    ): SetupPermissionsDecision {
        val flags = SetupPermissionFlags(
            notificationsMissing = !notificationsGranted,
            batteryMissing = !ignoringBatteryOptimizations,
            vpnActive = vpnActive,
        )
        if (!completed && (flags.notificationsMissing || flags.batteryMissing)) {
            return SetupPermissionsDecision.ShowSheet(SetupPermissionStep.INTRO, flags)
        }
        if (flags.batteryMissing) {
            return SetupPermissionsDecision.ShowSheet(
                SetupPermissionStep.BATTERY,
                SetupPermissionFlags(
                    notificationsMissing = false,
                    batteryMissing = true,
                    vpnActive = vpnActive,
                ),
            )
        }
        if (vpnActive) {
            return SetupPermissionsDecision.ShowSheet(
                SetupPermissionStep.VPN,
                SetupPermissionFlags(
                    notificationsMissing = false,
                    batteryMissing = false,
                    vpnActive = true,
                ),
            )
        }
        return SetupPermissionsDecision.Start
    }

    /** Intro "Let's Go": notifications -> battery -> VPN -> complete. */
    fun nextAfterIntro(flags: SetupPermissionFlags): SetupPermissionStep? = when {
        flags.notificationsMissing -> SetupPermissionStep.NOTIFICATIONS
        flags.batteryMissing -> SetupPermissionStep.BATTERY
        flags.vpnActive -> SetupPermissionStep.VPN
        else -> null
    }

    /** Notification result: battery exemption is checked live, VPN uses the captured flag. */
    fun nextAfterNotifications(
        ignoringBatteryOptimizations: Boolean,
        vpnActive: Boolean,
    ): SetupPermissionStep? = when {
        !ignoringBatteryOptimizations -> SetupPermissionStep.BATTERY
        vpnActive -> SetupPermissionStep.VPN
        else -> null
    }

    /** Battery settings result: only the captured VPN flag decides the next page. */
    fun nextAfterBattery(vpnActive: Boolean): SetupPermissionStep? =
        if (vpnActive) SetupPermissionStep.VPN else null
}

/** MineHost-owned equivalent of Anvil's shared preference flag. */
class ServerSetupPermissions(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isCompleted(): Boolean = prefs.getBoolean(KEY_COMPLETED, false)

    fun markCompleted() {
        prefs.edit().putBoolean(KEY_COMPLETED, true).apply()
    }

    companion object {
        const val PREFS_NAME = "minehost_setup_permissions"
        const val KEY_COMPLETED = "setup_permissions_completed"
    }
}

/**
 * Anvil checks POST_NOTIFICATIONS only on Android 13+; older releases treat notifications
 * as available because the runtime permission does not exist.
 */
fun isNotificationPermissionGranted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return false
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

fun isVpnActive(context: Context): Boolean {
    val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
    val networks = connectivityManager.allNetworks
    for (network in networks) {
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: continue
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true
    }
    return false
}

fun batteryOptimizationIntent(context: Context): Intent =
    Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    )
