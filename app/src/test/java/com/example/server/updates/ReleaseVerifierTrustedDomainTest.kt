package com.example.server.updates

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The download-host allow-list.
 *
 * These tests pin the boundary in both directions. Adding a domain is a security
 * decision, so the accepted set is asserted explicitly rather than left to whatever
 * the list happens to contain: a new host should have to be added here deliberately.
 *
 * The rejection cases matter as much as the acceptances — a host that merely looks
 * related to a publisher (`raw.githubusercontent.com`, a look-alike apex domain)
 * must never inherit that publisher's trust.
 *
 * Robolectric is required: [ReleaseVerifier] extends Android's `Log` API, which
 * throws "not mocked" under a plain JVM unit test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ReleaseVerifierTrustedDomainTest {

    @Test
    fun firstPartyPublisherHostsAreTrusted() {
        listOf(
            // GitHub release assets and the CDN they are served from.
            "github.com",
            "objects.githubusercontent.com",
            // Engine publishers.
            "ci.opencollab.dev",
            "repo.opencollab.dev",
            "cloudburstmc.org",
            "motci.cn",
            "mot.dev",
            "ci.nukkit-mot.com",
            "nukkit-mot.com",
            "nightly.link",
            "papermc.io",
            // Mojang and Fabric artifact hosts: the bundled Vanilla and Fabric
            // builds are published here and are pinned by SHA-256.
            "piston-data.mojang.com",
            "meta.fabricmc.net",
            // Forge and NeoForge Maven hosts: installer/server artifacts are
            // published here and are pinned by SHA-256.
            "maven.minecraftforge.net",
            "maven.neoforged.net",
        ).forEach { host ->
            assertTrue("Expected $host to be a trusted publisher host", ReleaseVerifier.isAnyTrustedHost(host))
        }
    }

    @Test
    fun publisherSubdomainsAreTrustedButOnlyBeneathAPublisher() {
        assertTrue(ReleaseVerifier.isAnyTrustedHost("api.papermc.io"))
        assertTrue(ReleaseVerifier.isAnyTrustedHost("cdn.meta.fabricmc.net"))
        assertTrue(ReleaseVerifier.isAnyTrustedHost("files.minecraftforge.net"))
        assertTrue(ReleaseVerifier.isAnyTrustedHost("repo.neoforged.net"))
        // A trailing dot is a valid FQDN spelling of the same host.
        assertTrue(ReleaseVerifier.isAnyTrustedHost("github.com."))
        // Suffix matching must be on a label boundary, not inside a name.
        assertFalse(ReleaseVerifier.isAnyTrustedHost("notgithub.com"))
        assertFalse(ReleaseVerifier.isAnyTrustedHost("evilpiston-data.mojang.com"))
    }

    @Test
    fun rawGithubusercontentIsNotTrusted() {
        // raw.githubusercontent.com is GitHub's CDN, but it is not on the
        // allow-list: an index or artifact served from there is refused even
        // though it looks like a GitHub URL.
        assertFalse(ReleaseVerifier.isAnyTrustedHost("raw.githubusercontent.com"))
        assertFalse(ReleaseVerifier.isAnyTrustedHost("anything.raw.githubusercontent.com"))
    }

    @Test
    fun unrelatedHostsAreNotTrusted() {
        listOf(
            "example.com",
            "evil.example.com",
            "mirror.example-evil.dev",
            "mojang.com",
            "fabricmc.net",
            // Forge/NeoForge look-alikes must not inherit trust.
            "evilminecraftforge.net",
            "evilneoforged.net",
            "localhost",
            "127.0.0.1",
            "",
        ).forEach { host ->
            assertFalse("Expected $host to be untrusted", ReleaseVerifier.isAnyTrustedHost(host))
        }
    }

    @Test
    fun isTrustedHostMatchesExactlyTheGivenDomain() {
        // Exact match, and its trailing-dot spelling.
        assertTrue(ReleaseVerifier.isTrustedHost("github.com", "github.com"))
        assertTrue(ReleaseVerifier.isTrustedHost("github.com.", "github.com"))
        // A genuine subdomain of the domain being asked about.
        assertTrue(ReleaseVerifier.isTrustedHost("api.papermc.io", "papermc.io"))
        assertTrue(ReleaseVerifier.isTrustedHost("cdn.meta.fabricmc.net", "meta.fabricmc.net"))
        assertTrue(ReleaseVerifier.isTrustedHost("files.minecraftforge.net", "maven.minecraftforge.net"))
        assertTrue(ReleaseVerifier.isTrustedHost("repo.neoforged.net", "maven.neoforged.net"))
        // Matching is on a label boundary: a host that merely ends with the same
        // letters is not a subdomain and must not inherit the domain's trust.
        assertFalse(ReleaseVerifier.isTrustedHost("notgithub.com", "github.com"))
        assertFalse(ReleaseVerifier.isTrustedHost("evilpiston-data.mojang.com", "piston-data.mojang.com"))
        // objects.githubusercontent.com is its own listed host, not a subdomain of
        // github.com, so asking about github.com must not vouch for it.
        assertFalse(ReleaseVerifier.isTrustedHost("objects.githubusercontent.com", "github.com"))
        // A trusted host asked about a different publisher's domain.
        assertFalse(ReleaseVerifier.isTrustedHost("github.com", "papermc.io"))
    }
}