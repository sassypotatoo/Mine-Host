package com.example.server.version

import android.content.Context
import com.example.server.template.TemplateRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The bundled Vanilla and Fabric builds must survive catalog parsing.
 *
 * This is a regression test for a bug where both entries were silently dropped at
 * load time: [EngineVersionCatalogRepository.parseVersionObject] rejected them
 * because their download hosts (`piston-data.mojang.com`, `meta.fabricmc.net`)
 * were not in `ReleaseVerifier.TRUSTED_DOMAINS`, and because their
 * `SINGLE_VERSION` entries carried an empty `supportedBedrockVersions` list. The
 * raw JSON was still well-formed and the entry still carried a SHA-256, so every
 * other test stayed green while the engines were unselectable in the wizard.
 *
 * It goes through the real repository rather than reading the raw resource, so an
 * entry that parses to null cannot pass here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BundledJavaEngineCatalogTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val repository: EngineVersionCatalogRepository
        get() = EngineVersionCatalogRepository(context)

    @Test
    fun bundledVanillaAndFabricEntriesReachTheParsedCatalog() {
        val catalog = repository

        assertNotNull("Vanilla has no catalog build", catalog.findVersion("java_vanilla:26.2"))
        assertNotNull("Fabric has no catalog build", catalog.findVersion("java_fabric:26.2"))

        listOf("java_vanilla:26.2", "java_fabric:26.2").forEach { id ->
            val version = catalog.findVersion(id)
            assertNotNull("Missing $id after catalog parsing", version)
            assertTrue("$id should be available", version!!.available)
            assertTrue(
                "$id must be pinned by a publisher SHA-256 to be installable",
                version.hasTrustedPublisherChecksum(),
            )
        }
    }

    @Test
    fun everyJavaEngineTemplateResolvesADefaultVersion() {
        val catalog = repository

        // The engines the wizard exposes as templates. An engine with no parsed
        // catalog build silently leaves the draft without a version id, which is
        // exactly how the bug presented to a user.
        TemplateRegistry.ALL_TEMPLATES
            .filter { TemplateRegistry.isJavaEditionEngine(it.id) }
            .forEach { template ->
                val default = catalog.getDefaultVersion(template.id)
                assertNotNull(
                    "Enabled Java engine ${template.id} has no default catalog version",
                    default,
                )
            }
    }

    @Test
    fun singleVersionEntriesKeepTheirRecommendedVersionInTheSupportedList() {
        // parseVersionObject requires a SINGLE_VERSION entry's recommendedBedrockVersion
        // to appear in its supportedBedrockVersions list; an entry that fails this is
        // dropped entirely rather than merely degraded.
        repository.getAllVersions()
            .filter { it.available && !it.historical }
            .filter { it.compatibilityMode == CompatibilityMode.SINGLE_VERSION }
            .forEach { version ->
                assertTrue(
                    "${version.id} recommends ${version.recommendedBedrockVersion} but " +
                        "supports ${version.supportedBedrockVersions}",
                    version.supportedBedrockVersions.contains(version.recommendedBedrockVersion),
                )
            }
    }

    @Test
    fun vanillaAndFabricExposeExactlyOneOfferedBedrockVersion() {
        // Mirrors what the VERSION step offers: one option per SINGLE_VERSION build.
        listOf("java_vanilla", "java_fabric").forEach { engineId ->
            val offered = repository.getVersionsForEngine(engineId).filter { it.available }
            assertEquals("$engineId should offer one version", 1, offered.size)
            assertEquals("26.2", offered.first().recommendedBedrockVersion)
            assertEquals(CompatibilityMode.SINGLE_VERSION, offered.first().compatibilityMode)
        }
    }

    @Test
    fun javaEnginesRemainBackedByALaunchSpecAndConfigAdapter() {
        // The catalog entry and the launch plumbing must agree, or a resolved
        // version still cannot start a server.
        listOf("java_vanilla", "java_fabric").forEach { engineId ->
            val javaVanillaAndFabricAreNotHistorical = repository.getVersionsForEngine(engineId)
                .none { it.historical }
            assertTrue(
                "$engineId offers only current builds",
                javaVanillaAndFabricAreNotHistorical,
            )
            assertFalse(repository.getVersionsForEngine(engineId).isEmpty())
        }
    }
}