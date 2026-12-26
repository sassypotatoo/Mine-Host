package com.example.marketplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.OperationResult
import io.mockk.mockk
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies the bundled MineHost marketplace catalogue: its MineHost-authored starter
 * server templates must parse through the real repository and install from the APK
 * asset after SHA-256 and size verification, without network access.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MarketplaceBundledCatalogTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun bundledCatalogLoadsStarterTemplatesAndJavaSeedCompatibility() {
        File(context.filesDir, "marketplace-catalog/catalog.json").delete()
        val repository = MarketplaceCatalogRepository(context)
        val catalog = repository.load().getOrThrow()

        assertEquals(MarketplaceCatalogRepository.CatalogSource.BUNDLED, repository.catalogSource())
        assertFalse(repository.isCatalogEmpty())

        val templates = catalog.items.filter { it.category == MarketplaceCategory.SERVER_TEMPLATE }
        assertEquals(7, templates.size)
        templates.forEach { item ->
            assertTrue("${item.itemId} missing bundled asset path", item.assetPath?.startsWith("marketplace/templates/") == true)
            assertTrue("${item.itemId} missing SHA-256", item.sha256?.length == 64)
            assertTrue("${item.itemId} missing file size", (item.fileSize ?: 0L) > 0L)
            assertNotNull("${item.itemId} missing compatibility", item.compatibility["java_paper"])
            assertNotNull("${item.itemId} missing compatibility", item.compatibility["bedrock_power_nukkit"])
        }

        val javaTemplate = templates.first { it.itemId == "minehost.template.java_paper.starter" }
        assertEquals(com.example.plugins.CompatibilityState.COMPATIBLE, javaTemplate.compatibility["java_paper"]?.state)
        assertEquals(com.example.plugins.CompatibilityState.UNSUPPORTED, javaTemplate.compatibility["java_vanilla"]?.state)

        catalog.items.filter { it.category == MarketplaceCategory.SEED }.forEach { seed ->
            listOf("java_paper", "java_vanilla", "java_fabric").forEach { engine ->
                assertNotNull("Seed ${seed.itemId} missing compatibility for $engine", seed.compatibility[engine])
            }
        }
    }

    @Test
    fun bundledTemplateInstallsFromAssetsWithBackupAndVerification() {
        File(context.filesDir, "marketplace-catalog/catalog.json").delete()
        val repository = MarketplaceCatalogRepository(context)
        val catalog = repository.load().getOrThrow()
        val item = catalog.items.first { it.itemId == "minehost.template.java_paper.starter" }
        val serverRoot = File(context.filesDir, UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            var backups = 0
            val installer = MarketplaceInstaller(context, mockk(relaxed = true))
            val request = MarketplaceInstaller.RequestContext(
                serverUuid = serverRoot.name,
                engineId = "java_paper",
                engineVersionId = "1.21.4",
                minecraftVersion = "1.21.4",
                javaVersion = 21,
                serverRoot = serverRoot,
                createBackup = { backups++; OperationResult(true, "backup ok") },
                serverStopped = true,
            )
            val result = installer.install(item, catalog, request)
            assertTrue("Bundled template install failed: $result", result is MarketplaceInstaller.Result.Success)
            assertEquals(1, backups)
            val properties = File(serverRoot, "server.properties").readText()
            assertTrue(properties.contains("motd=MineHost Starter Server"))
            assertTrue(properties.contains("server-port=25565"))
        } finally {
            serverRoot.deleteRecursively()
        }
    }

    @Test
    fun bundledTemplateIsRejectedForAnotherEngine() {
        File(context.filesDir, "marketplace-catalog/catalog.json").delete()
        val repository = MarketplaceCatalogRepository(context)
        val catalog = repository.load().getOrThrow()
        val item = catalog.items.first { it.itemId == "minehost.template.java_paper.starter" }
        val serverRoot = File(context.filesDir, UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            val installer = MarketplaceInstaller(context, mockk(relaxed = true))
            val request = MarketplaceInstaller.RequestContext(
                serverUuid = serverRoot.name,
                engineId = "java_vanilla",
                engineVersionId = "1.21.4",
                minecraftVersion = "1.21.4",
                javaVersion = 21,
                serverRoot = serverRoot,
                createBackup = { OperationResult(true, "backup ok") },
                serverStopped = true,
            )
            val result = installer.install(item, catalog, request)
            assertTrue(result is MarketplaceInstaller.Result.Failure)
            assertFalse(File(serverRoot, "server.properties").exists())
        } finally {
            serverRoot.deleteRecursively()
        }
    }
}
