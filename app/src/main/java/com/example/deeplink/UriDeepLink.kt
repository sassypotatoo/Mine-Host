package com.example.deeplink

import android.net.Uri

/**
 * Parses an [android.net.Uri] into a route. `null` input yields [DeepLinkRoute.Ignored], so a
 * launch without a link never disturbs navigation.
 */
fun Uri?.toDeepLinkRoute(config: DeepLinkConfig): DeepLinkRoute =
    if (this == null) {
        DeepLinkRoute.Ignored
    } else {
        DeepLinkRouter.routeDeepLink(
            scheme = scheme,
            authority = authority,
            path = path,
            query = query,
            config = config,
        )
    }

/** Builds the shareable referral link for [code]: `https://<host>/r/<code>`. */
fun referralLink(appLinksHost: String, code: String): String =
    "https://${appLinksHost.trim().trimEnd('/')}/r/${code.trim()}"