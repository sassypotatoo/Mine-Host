package com.example.files

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ShareFileProviderTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun sharesRealServerFileThroughRegisteredProvider() {
        val serverDir = File(context.filesDir, "servers/share-test").apply { mkdirs() }
        val file = File(serverDir, "server.properties").apply { writeText("online-mode=true\n") }

        val intent = ShareFileProvider.createShareIntent(context, file)

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val uri = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertEquals(ShareFileProvider.authority(context), uri!!.authority)
        assertTrue(uri.toString().startsWith("content://"))
        val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        assertEquals("online-mode=true\n", content)
    }

    @Test
    fun providerIsRegisteredAndUnexported() {
        val resolveInfo = context.packageManager.resolveContentProvider(
            ShareFileProvider.authority(context),
            0,
        )
        assertNotNull(resolveInfo)
        assertEquals(ShareFileProvider::class.java.name, resolveInfo!!.providerInfo.name)
        assertFalse(resolveInfo.providerInfo.exported)
    }

    @Test
    fun fileOutsideConfiguredRootsIsRejected() {
        val outside = File(context.filesDir, "outside.txt").apply { writeText("x") }
        val failed = runCatching { ShareFileProvider.uriFor(context, outside) }.isFailure
        assertTrue("Files outside share_file_paths must not be exposed", failed)
    }
}
