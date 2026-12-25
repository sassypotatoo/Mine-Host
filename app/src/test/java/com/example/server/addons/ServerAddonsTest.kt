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

    private fun sha512Of(text: String): String =
        MessageDigest.getInstance("SHA-512").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
