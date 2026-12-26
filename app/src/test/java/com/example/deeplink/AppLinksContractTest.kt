package com.example.deeplink

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.BuildConfig
import com.example.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLinksContractTest {

    @Test
    fun referralLinkResolvesMainActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val link = Uri.parse("https://${BuildConfig.MINEHOST_APP_LINKS_HOST}/r/ABCD1234")
        val intent = Intent(Intent.ACTION_VIEW, link).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        val matches = context.packageManager.queryIntentActivities(intent, 0)

        assertTrue(
            "Referral deep link is not routed to MainActivity",
            matches.any { resolveInfo ->
                resolveInfo.activityInfo.name == MainActivity::class.java.name
            },
        )
    }

    @Test
    fun serverLinkResolvesMainActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val link = Uri.parse("https://${BuildConfig.MINEHOST_APP_LINKS_HOST}/server/srv_123")
        val intent = Intent(Intent.ACTION_VIEW, link).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        val matches = context.packageManager.queryIntentActivities(intent, 0)

        assertTrue(
            "Server deep link is not routed to MainActivity",
            matches.any { resolveInfo ->
                resolveInfo.activityInfo.name == MainActivity::class.java.name
            },
        )
    }

    @Test
    fun localDeeplinkEntryResolvesMainActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val link = Uri.parse("https://${BuildConfig.MINEHOST_APP_LINKS_HOST}/deeplink")
        val intent = Intent(Intent.ACTION_VIEW, link).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        val matches = context.packageManager.queryIntentActivities(intent, 0)

        assertTrue(
            "Local /deeplink route is not routed to MainActivity",
            matches.any { resolveInfo ->
                resolveInfo.activityInfo.name == MainActivity::class.java.name
            },
        )
    }

    @Test
    fun backupsLinkResolvesMainActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val link = Uri.parse("https://${BuildConfig.MINEHOST_APP_LINKS_HOST}/backups/srv_123")
        val intent = Intent(Intent.ACTION_VIEW, link).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        val matches = context.packageManager.queryIntentActivities(intent, 0)

        assertTrue(
            "Backups deep link is not routed to MainActivity",
            matches.any { resolveInfo ->
                resolveInfo.activityInfo.name == MainActivity::class.java.name
            },
        )
    }
}
