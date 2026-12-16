package com.example.deeplink

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure routing-table tests — no device, no Robolectric needed. */
class DeepLinkRouterTest {

    private val config = DeepLinkConfig(
        appLinksHost = "minehost.app",
        customScheme = "minehost",
        authHost = "auth.minehost.app",
        authPath = "callback",
    )

    @Test fun httpsReferralLinkRoutesToReferral() {
        assertEquals(
            DeepLinkRoute.Referral("ABCD1234"),
            DeepLinkRouter.routeDeepLink("https", "minehost.app", "/r/ABCD1234", config = config),
        )
    }

    @Test fun customSchemeReferralLinkRoutesToReferral() {
        assertEquals(
            DeepLinkRoute.Referral("WXYZ9"),
            DeepLinkRouter.routeDeepLink("minehost", "minehost.app", "/r/WXYZ9", config = config),
        )
    }

    @Test fun referralCodeFromQueryParamWhenNoPathCode() {
        assertEquals(
            DeepLinkRoute.Referral("QQ99RR"),
            DeepLinkRouter.routeDeepLink("https", "minehost.app", "/r", query = "code=QQ99RR", config = config),
        )
    }

    @Test fun lowercaseCodeIsUppercased() {
        assertEquals(
            DeepLinkRoute.Referral("ABCD"),
            DeepLinkRouter.routeDeepLink("minehost", "", "/r/abcd", config = config),
        )
    }

    @Test fun garbageCodeRoutesToInvalidReferral() {
        // The router normalises the code first, so the invalid branch carries the upper-cased form.
        assertEquals(
            DeepLinkRoute.InvalidReferral("BAD!CODE"),
            DeepLinkRouter.routeDeepLink("https", "minehost.app", "/r/bad!code", config = config),
        )
    }

    @Test fun emptyRIgnored() {
        assertEquals(
            DeepLinkRoute.Ignored,
            DeepLinkRouter.routeDeepLink("https", "minehost.app", "/r", config = config),
        )
    }

    @Test fun serverLinkRoutesToOpenServer() {
        assertEquals(
            DeepLinkRoute.OpenServer("srv_123"),
            DeepLinkRouter.routeDeepLink("minehost", "minehost.app", "/server/srv_123", config = config),
        )
    }

    @Test fun backupsLinkRoutesToOpenBackups() {
        assertEquals(
            DeepLinkRoute.OpenBackups("srv_123"),
            DeepLinkRouter.routeDeepLink("minehost", "minehost.app", "/backups/srv_123", config = config),
        )
    }

    @Test fun unknownPathIsIgnored() {
        assertEquals(
            DeepLinkRoute.Ignored,
            DeepLinkRouter.routeDeepLink("https", "minehost.app", "/subscribe", config = config),
        )
    }

    @Test fun unknownHostIsIgnored() {
        assertEquals(
            DeepLinkRoute.Ignored,
            DeepLinkRouter.routeDeepLink("https", "evil.example", "/r/ABCD1234", config = config),
        )
    }

    @Test fun authCallbackIsIgnoredNotDoubleHandled() {
        assertEquals(
            DeepLinkRoute.Ignored,
            DeepLinkRouter.routeDeepLink("https", "auth.minehost.app", "/callback", config = config),
        )
    }

    @Test fun nullUriIsIgnored() {
        assertEquals(
            DeepLinkRoute.Ignored,
            DeepLinkRouter.routeDeepLink(null, null, null, config = config),
        )
    }
}
