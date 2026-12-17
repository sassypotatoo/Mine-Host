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
        ).forEach { host ->
            assertTrue("Expected $host to be a trusted publisher host", ReleaseVerifier.isAnyTrustedHost(host))
        }
    }

    @Test
    fun publisherSubdomainsAreTrustedButOnlyBeneathAPublisher() {
        assertTrue(ReleaseVerifier.isAnyTrustedHost("api.papermc.io"))
        assertTrue(ReleaseVerifier.isAnyTrustedHost("cdn.meta.fabricmc.net"))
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
            "localhost",
            "127.0.0.1",
            "",
        ).forEach { host ->
            assertFalse("Expected $host to be untrusted", ReleaseVerifier.isAnyTrustedHost(host))
        }
    }

    @Test
    fun isTrustedHostMatchesExactlyTheGivenDomain() {
        assertTrue(ReleaseVerifier.isTrustedHost("github.com", "github.com"))
        assertTrue(ReleaseVerifier.isTrustedHost("objects.githubusercontent.com", "github.com"))
        assertTrue(ReleaseVerifier.isTrustedHost("github.com.", "github.com"))
        assertFalse(ReleaseVerifier.isTrustedHost("github.com", "papermc.io"))
        assertFalse(ReleaseVerifier.isTrustedHost("notgithub.com", "github.com"))
    }
}