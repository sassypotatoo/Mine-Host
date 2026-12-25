package com.example.server.addons

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ServerAddonsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class FakeTransport(private val responses: Map<String, String>) : ModrinthTransport {
        val requested = mutableListOf<String>()
        override fun get(url: String): String? {
            requested += url
            return responses.entries.firstOrNull { url.contains(it.key) }?.value
        }
    }

    private fun versionBody(fileName: String, url: String, sha512: String? = null, primary: Boolean = true): String {
        val hashes = if (sha512 == null) "" else ",\"hashes\":{\"sha512\":\"$sha512\"}"
        return """[{"files":[{"filename":"$fileName","url":"$url","primary":$primary$hashes}]}]"""
    }

    @Test
    fun engineMappingMatchesAnvilLoadersAndFolders() {
        assertEquals(AddonPlatform.PAPER, ServerAddonSupport.mapPlatform("java_paper"))
        assertEquals(AddonPlatform.FABRIC, ServerAddonSupport.mapPlatform("java_fabric"))
        assertNull(ServerAddonSupport.mapPlatform("java_vanilla"))
        assertNull(ServerAddonSupport.mapPlatform("bedrock_power_nukkit_x"))

        val paperSkins = ServerAddonSupport.skinsAddon("java_paper")!!
        assertEquals("skinsrestorer", paperSkins.projectId)
        assertEquals("SkinsRestorer", paperSkins.displayName)
        assertEquals("/skin", paperSkins.command)
        assertEquals("plugins", paperSkins.platform.targetFolder)

        val fabricSkins = ServerAddonSupport.skinsAddon("java_fabric")!!
        assertEquals("skinrestorer", fabricSkins.projectId)
        assertEquals("Skin Restorer", fabricSkins.displayName)
        assertEquals("/skin set mojang", fabricSkins.command)
        assertEquals("mods", fabricSkins.platform.targetFolder)

        assertNull(ServerAddonSupport.skinsAddon("java_vanilla"))
    }

    @Test
    fun modrinthUrlMatchesAnvilAndParsesPrimaryJar() {
        val transport = FakeTransport(
            mapOf(
                "project/squaremap/version" to """[{"files":[
                    {"filename":"squaremap-readme.txt","url":"https://cdn/readme","primary":true},
                    {"filename":"squaremap-fallback.jar","url":"https://cdn/fallback","primary":false},
                    {"filename":"squaremap-1.0.jar","url":"https://cdn/primary","primary":true,"hashes":{"sha512":"abc"}}
                ]}]""",
            ),
        )
        val resolver = ModrinthAddonResolver(transport)
        val file = resolver.resolveFile("squaremap", "1.20.1", listOf("paper", "spigot", "bukkit"))!!
        assertEquals("squaremap-1.0.jar", file.fileName)
        assertEquals("https://cdn/primary", file.url)
        assertEquals("abc", file.sha512)
        assertEquals(
            "https://api.modrinth.com/v2/project/squaremap/version" +
                "?game_versions=%5B%221.20.1%22%5D&loaders=%5B%22paper%22%2C%22spigot%22%2C%22bukkit%22%5D",
            transport.requested.single(),
        )
    }

    @Test
    fun modrinthParserFallsBackToFirstJarAndRejectsEmpty() {
        val resolver = ModrinthAddonResolver(FakeTransport(emptyMap()))
        assertEquals(
            "fallback.jar",
            resolver.parseFirstVersionFile(
                """[{"files":[{"filename":"fallback.jar","url":"https://cdn/fallback","primary":false}]}]""",
            )?.fileName,
        )
        assertNull(resolver.parseFirstVersionFile("[]"))
        assertNull(resolver.parseFirstVersionFile("""[{"files":[{"filename":"readme.txt","url":"https://cdn/x"}]}]"""))
    }

    @Test
    fun mapResolutionAddsFabricApiOnlyOnFabric() {
        val transport = FakeTransport(
            mapOf(
                "squaremap" to versionBody("squaremap.jar", "https://cdn/squaremap"),
                "fabric-api" to versionBody("fabric-api.jar", "https://cdn/fabric-api"),
            ),
        )
        val resolver = ModrinthAddonResolver(transport)

        val fabric = ServerAddonResolver.mapDownloads("java_fabric", "1.21.1", resolver) as AddonResolution.Resolved
        assertEquals(listOf("squaremap", "fabric-api"), fabric.downloads.map { it.projectId })
        assertTrue(fabric.downloads.all { it.targetFolder == "mods" })

        val paper = ServerAddonResolver.mapDownloads("java_paper", "1.20.1", resolver) as AddonResolution.Resolved
        assertEquals(listOf("squaremap"), paper.downloads.map { it.projectId })
        assertEquals("plugins", paper.downloads.single().targetFolder)

        val unsupported = ServerAddonResolver.mapDownloads("java_vanilla", "1.20.1", resolver)
        assertTrue(unsupported is AddonResolution.Unsupported)
    }

    @Test
    fun managerInstallsSkipsExistingAndRemovesOnDisable() {
        val root = temp.newFolder("server")
        val sha = "a".repeat(128)
        val transport = FakeTransport(
            mapOf(
                "squaremap" to versionBody("squaremap.jar", "https://cdn/squaremap", sha),
                "skinsrestorer" to versionBody("SkinsRestorer.jar", "https://cdn/skins", sha),
            ),
        )
        val resolver = ModrinthAddonResolver(transport)
        val manager = ServerAddonManager(resolver) { url, target ->
            assertTrue(url.startsWith("https://cdn/"))
            target.writeText("jar-bytes")
            true
        }

        // Use a fake checksum that does not match to exercise verification.
        val badHash = manager.applyMap(root, "java_paper", "1.20.1", enabled = true)
        assertFalse(badHash.success)
        assertTrue(badHash.message.contains("checksum"))
        assertFalse(File(root, "plugins/squaremap.jar").exists())

        val goodManager = ServerAddonManager(
            ModrinthAddonResolver(
                FakeTransport(
                    mapOf(
                        "squaremap" to versionBody("squaremap.jar", "https://cdn/squaremap", sha512Of("jar-bytes")),
                        "skinsrestorer" to versionBody("SkinsRestorer.jar", "https://cdn/skins"),
                    ),
                ),
            ),
        ) { _, target -> target.writeText("jar-bytes"); true }

        val installed = goodManager.applyMap(root, "java_paper", "1.20.1", enabled = true)
        assertTrue(installed.message, installed.success)
        assertTrue(File(root, "plugins/squaremap.jar").isFile)

        val second = goodManager.applyMap(root, "java_paper", "1.20.1", enabled = true)
        assertTrue(second.success)
        assertTrue(second.message.contains("already installed"))

        val skins = goodManager.applySkins(root, "java_paper", "1.20.1", enabled = true)
        assertTrue(skins.message, skins.success)
        assertTrue(File(root, "plugins/SkinsRestorer.jar").isFile)
        assertTrue(AddonFileSupport.isSkinsRestorerInstalled(root))

        File(root, "mods").mkdirs()
        File(root, "mods/squaremap-fabric.jar").writeText("x")
        File(root, "mods/other-mod.jar").writeText("keep")

        val mapRemoved = goodManager.applyMap(root, "java_paper", "1.20.1", enabled = false)
        assertTrue(mapRemoved.success)
        assertFalse(File(root, "plugins/squaremap.jar").exists())
        assertFalse(File(root, "mods/squaremap-fabric.jar").exists())
        assertTrue(File(root, "mods/other-mod.jar").isFile)

        val skinsRemoved = goodManager.applySkins(root, "java_paper", "1.20.1", enabled = false)
        assertTrue(skinsRemoved.success)
        assertFalse(File(root, "plugins/SkinsRestorer.jar").exists())
        assertFalse(AddonFileSupport.isSkinsRestorerInstalled(root))
    }

    @Test
    fun downloadFailureDoesNotLeavePartialFile() {
        val root = temp.newFolder("server-fail")
        val manager = ServerAddonManager(
            ModrinthAddonResolver(
                FakeTransport(mapOf("squaremap" to versionBody("squaremap.jar", "https://cdn/squaremap"))),
            ),
        ) { _, target ->
            target.writeText("partial")
            false
        }
        val result = manager.applyMap(root, "java_fabric", "1.20.1", enabled = true)
        assertFalse(result.success)
        assertFalse(File(root, "mods/squaremap.jar").exists())
        assertFalse(File(root, "mods/squaremap.jar.part").exists())
    }

    @Test
    fun mapViewerAddressMatchesAnvilQueryAndRejectsUnspecifiedAddress() {
        assertEquals(
            "http://192.168.1.5:8080?show_sidebar=false&show_link_button=false&show_controls=false",
            MapViewerAddress.build("192.168.1.5", false),
        )
        assertEquals(
            "http://192.168.1.5:8080?show_sidebar=false&show_link_button=false&show_controls=false&show_coordinates=false",
            MapViewerAddress.build("192.168.1.5", true),
        )
        assertNull(MapViewerAddress.build("0.0.0.0", false))
        assertNull(MapViewerAddress.build("", false))
        assertNull(MapViewerAddress.build(null, true))
    }

    @Test
    fun unsupportedSkinsResolvesAsUnsupported() {
        val resolver = ModrinthAddonResolver(FakeTransport(emptyMap()))
        val result = ServerAddonResolver.skinsDownloads("java_vanilla", "1.20.1", resolver)
        assertTrue(result is AddonResolution.Unsupported)
        assertNotNull(ServerAddonSupport.MAP_UNSUPPORTED_MESSAGE)
    }

    @Test
    fun geyserPlatformMappingMatchesSupportedEngines() {
        assertEquals(AddonPlatform.PAPER, ServerAddonSupport.geyserPlatform("java_paper"))
        assertEquals(AddonPlatform.FABRIC, ServerAddonSupport.geyserPlatform("java_fabric"))
        assertNull(ServerAddonSupport.geyserPlatform("java_vanilla"))
        assertNull(ServerAddonSupport.geyserPlatform("bedrock_power_nukkit_x"))
        assertEquals(listOf("spigot"), AddonPlatform.PAPER.geyserLoaders)
        assertEquals(listOf("fabric"), AddonPlatform.FABRIC.geyserLoaders)
    }

    @Test
    fun geyserPaperResolutionUsesSpigotOfficialFloodgateAndOptionalViaVersion() {
        val transport = FakeTransport(
            mapOf(
                "geyser" to versionBody("Geyser-Spigot.jar", "https://cdn/geyser"),
                "viaversion" to versionBody("ViaVersion.jar", "https://cdn/viaversion"),
            ),
        )
        val resolver = ModrinthAddonResolver(transport)
        val result = ServerAddonResolver.geyserDownloads("java_paper", "1.21.1", resolver) as AddonResolution.Resolved
        assertEquals(listOf("geyser", "floodgate", "viaversion"), result.downloads.map { it.projectId })
        assertEquals("Geyser-Spigot.jar", result.downloads[0].fileName)
        assertEquals("floodgate-spigot.jar", result.downloads[1].fileName)
        assertEquals(
            "https://download.geysermc.org/v2/projects/floodgate/versions/latest/builds/latest/downloads/spigot",
            result.downloads[1].url,
        )
        assertNull(result.downloads[1].sha512)
        assertEquals("ViaVersion.jar", result.downloads[2].fileName)
        assertTrue(result.downloads.all { it.targetFolder == "plugins" })
        assertTrue(transport.requested.any { it.contains("project/geyser/version") && it.contains("%22spigot%22") })
        assertTrue(transport.requested.any { it.contains("project/viaversion/version") && it.contains("%22paper%22") })
        assertFalse(transport.requested.any { it.contains("fabric-api") })
    }

    @Test
    fun geyserFabricResolutionFallsBackToUnversionedFloodgateAndAddsFabricApi() {
        val transport = FakeTransport(
            mapOf(
                "geyser" to versionBody("Geyser-Fabric.jar", "https://cdn/geyser"),
                "floodgate/version?game_versions=" to "[]",
                "floodgate/version?loaders=" to versionBody("Floodgate-Fabric.jar", "https://cdn/floodgate"),
                "fabric-api" to versionBody("fabric-api.jar", "https://cdn/fabric-api"),
            ),
        )
        val resolver = ModrinthAddonResolver(transport)
        val result = ServerAddonResolver.geyserDownloads("java_fabric", "1.21.1", resolver) as AddonResolution.Resolved
        assertEquals(listOf("geyser", "floodgate", "fabric-api"), result.downloads.map { it.projectId })
        assertEquals("Geyser-Fabric.jar", result.downloads[0].fileName)
        assertEquals("Floodgate-Fabric.jar", result.downloads[1].fileName)
        assertEquals("fabric-api.jar", result.downloads[2].fileName)
        assertTrue(result.downloads.all { it.targetFolder == "mods" })
        assertTrue(transport.requested.any { it.contains("project/floodgate/version?game_versions=") })
        assertTrue(transport.requested.any { it.contains("project/floodgate/version?loaders=") })
        assertFalse(transport.requested.any { it.contains("viaversion") })
    }

    @Test
    fun geyserUnsupportedVersionReportsSupportedVersionsAndUnsupportedEngineRejected() {
        val transport = FakeTransport(
            mapOf(
                "geyser" to """[{"game_versions":["1.21.4"],"files":[]}]""",
            ),
        )
        val resolver = ModrinthAddonResolver(transport)
        val result = ServerAddonResolver.geyserDownloads("java_paper", "1.20.1", resolver)
        assertTrue(result is AddonResolution.Unsupported)
        assertTrue((result as AddonResolution.Unsupported).message.contains("1.21.4"))

        val vanilla = ServerAddonResolver.geyserDownloads("java_vanilla", "1.20.1", resolver)
        assertEquals(
            ServerAddonSupport.GEYSER_UNSUPPORTED_MESSAGE,
            (vanilla as AddonResolution.Unsupported).message,
        )

        val missingVersion = ServerAddonResolver.geyserDownloads("java_paper", null, resolver)
        assertTrue(missingVersion is AddonResolution.Failed)
    }

    @Test
    fun geyserFloodgateFailureReturnsFailedWithoutPartialDownloadList() {
        val transport = FakeTransport(
            mapOf(
                "geyser" to versionBody("Geyser-Fabric.jar", "https://cdn/geyser"),
                "fabric-api" to versionBody("fabric-api.jar", "https://cdn/fabric-api"),
            ),
        )
        val resolver = ModrinthAddonResolver(transport)
        val result = ServerAddonResolver.geyserDownloads("java_fabric", "1.21.1", resolver)
        assertTrue(result is AddonResolution.Failed)
        assertTrue((result as AddonResolution.Failed).message.contains("Floodgate"))
    }

    @Test
    fun managerInstallsGeyserStackAppliesExistingConfigAndRemovesFamilyJars() {
        val root = temp.newFolder("geyser-server")
        val bytes = "geyser-jar-bytes"
        val sha = sha512Of(bytes)
        val transport = FakeTransport(
            mapOf(
                "geyser" to versionBody("Geyser-Spigot.jar", "https://cdn/geyser", sha),
                "viaversion" to versionBody("ViaVersion.jar", "https://cdn/viaversion", sha),
            ),
        )
        val downloadedUrls = mutableListOf<String>()
        val manager = ServerAddonManager(ModrinthAddonResolver(transport)) { url, target ->
            downloadedUrls += url
            target.writeText(bytes)
            true
        }
        File(root, "plugins/Geyser-Spigot").mkdirs()
        File(root, "plugins/Geyser-Spigot/config.yml").writeText("auth-type: online\nremote:\n  auth-type: keep\n")
        File(root, "server.properties").writeText("online-mode=true\nenforce-secure-profile=true\n")

        val installed = manager.applyGeyser(root, "java_paper", "1.21.1", enabled = true)
        assertTrue(installed.message, installed.success)
        assertTrue(File(root, "plugins/Geyser-Spigot.jar").isFile)
        assertTrue(File(root, "plugins/floodgate-spigot.jar").isFile)
        assertTrue(File(root, "plugins/ViaVersion.jar").isFile)
        assertTrue(AddonFileSupport.isGeyserInstalled(root))
        assertTrue(downloadedUrls.any { it.endsWith("/downloads/spigot") })
        assertEquals(
            "auth-type: floodgate\nremote:\n  auth-type: keep\n",
            File(root, "plugins/Geyser-Spigot/config.yml").readText(),
        )
        assertTrue(File(root, "server.properties").readText().contains("enforce-secure-profile=false"))

        val before = downloadedUrls.size
        val second = manager.applyGeyser(root, "java_paper", "1.21.1", enabled = true)
        assertTrue(second.message, second.success)
        assertTrue(second.message.contains("already installed"))
        assertEquals(before, downloadedUrls.size)

        File(root, "plugins/other-plugin.jar").writeText("keep")
        File(root, "mods").mkdirs()
        File(root, "mods/geyser-fabric.jar").writeText("remove")
        File(root, "mods/floodgate-fabric.jar").writeText("remove")
        File(root, "mods/other-mod.jar").writeText("keep")

        val removed = manager.applyGeyser(root, "java_paper", "1.21.1", enabled = false)
        assertTrue(removed.success)
        assertFalse(File(root, "plugins/Geyser-Spigot.jar").exists())
        assertFalse(File(root, "plugins/floodgate-spigot.jar").exists())
        assertFalse(File(root, "plugins/ViaVersion.jar").exists())
        assertFalse(File(root, "mods/geyser-fabric.jar").exists())
        assertFalse(File(root, "mods/floodgate-fabric.jar").exists())
        assertTrue(File(root, "plugins/other-plugin.jar").isFile)
        assertTrue(File(root, "mods/other-mod.jar").isFile)
        assertFalse(AddonFileSupport.isGeyserInstalled(root))
    }

    @Test
    fun managerRollsBackPartialGeyserInstallWhenFloodgateDownloadFails() {
        val root = temp.newFolder("geyser-partial")
        val transport = FakeTransport(
            mapOf(
                "geyser" to versionBody("Geyser-Spigot.jar", "https://cdn/geyser"),
            ),
        )
        val manager = ServerAddonManager(ModrinthAddonResolver(transport)) { url, target ->
            if (url.endsWith("/downloads/spigot")) {
                false
            } else {
                target.writeText("geyser-bytes")
                true
            }
        }
        val result = manager.applyGeyser(root, "java_paper", "1.21.1", enabled = true)
        assertFalse(result.success)
        assertTrue(result.message.contains("Floodgate"))
        assertTrue(result.message.contains("partial"))
        assertFalse(File(root, "plugins/Geyser-Spigot.jar").exists())
        assertTrue(AddonFileSupport.geyserStackJars(root).isEmpty())
    }

    @Test
    fun managerRejectsGeyserOnUnsupportedEngineAndMissingVersion() {
        val manager = ServerAddonManager(ModrinthAddonResolver(FakeTransport(emptyMap()))) { _, target ->
            target.writeText("x")
            true
        }
        val root = temp.newFolder("geyser-unsupported")
        val unsupported = manager.applyGeyser(root, "java_vanilla", "1.21.1", enabled = true)
        assertFalse(unsupported.success)
        assertEquals(ServerAddonSupport.GEYSER_UNSUPPORTED_MESSAGE, unsupported.message)
        val missingVersion = manager.applyGeyser(root, "java_paper", null, enabled = true)
        assertFalse(missingVersion.success)
        assertTrue(missingVersion.message.contains("version"))
        assertTrue(AddonFileSupport.geyserStackJars(root).isEmpty())
    }

    private fun sha512Of(text: String): String =
        MessageDigest.getInstance("SHA-512").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
