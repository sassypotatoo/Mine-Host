package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * F98 manifest contract: the merged manifest must keep only MineHost's in-scope
 * permissions/components and must not inherit Anvil's excluded Google, Firebase,
 * ads or Play Billing components.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ManifestContractTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun mergedManifestKeepsInScopePermissionsAndDropsExcludedOnes() {
        val requested = requestedPermissions()
        val required = setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.WAKE_LOCK",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_WIFI_MULTICAST_STATE",
        )
        required.forEach { permission ->
            assertTrue("Missing in-scope permission: $permission", permission in requested)
        }

        val excluded = setOf(
            "com.android.vending.BILLING",
            "android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.POST_PROMOTED_NOTIFICATIONS",
            "com.google.android.gms.permission.AD_ID",
            "com.google.android.c2dm.permission.RECEIVE",
            "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
            "android.permission.ACCESS_ADSERVICES_AD_ID",
            "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
            "android.permission.ACCESS_ADSERVICES_TOPICS",
            "com.google.android.providers.gsf.permission.READ_GSERVICES",
            "android.permission.USE_BIOMETRIC",
            "android.permission.USE_FINGERPRINT",
            "com.armmc.mobile.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        excluded.forEach { permission ->
            assertFalse("Excluded permission merged into manifest: $permission", permission in requested)
        }
    }

    @Test
    fun mergedManifestContainsNoExcludedGoogleFirebaseAdsOrAnvilComponents() {
        val names = componentNames()
        val forbiddenPrefixes = listOf(
            "com.google.firebase.",
            "com.google.android.gms.",
            "com.google.android.play.core.",
            "androidx.credentials.playservices.",
            "com.android.billingclient.",
            "com.armmc.",
        )
        val violations = names.filter { name -> forbiddenPrefixes.any(name::startsWith) }
        assertTrue(
            "Excluded components present in merged manifest: $violations",
            violations.isEmpty(),
        )
    }

    @Suppress("DEPRECATION")
    private fun requestedPermissions(): Set<String> {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        return info.requestedPermissions.orEmpty().toSet()
    }

    @Suppress("DEPRECATION")
    private fun componentNames(): List<String> {
        val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS
        val info = context.packageManager.getPackageInfo(context.packageName, flags)
        return buildList {
            info.activities.orEmpty().forEach { add(it.name) }
            info.services.orEmpty().forEach { add(it.name) }
            info.receivers.orEmpty().forEach { add(it.name) }
            info.providers.orEmpty().forEach { add(it.name) }
        }
    }
}
