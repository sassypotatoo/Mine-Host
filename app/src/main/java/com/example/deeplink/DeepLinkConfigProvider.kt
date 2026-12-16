package com.example.deeplink

import com.example.BuildConfig

/**
 * The app's deep-link contract, assembled once from the generated build config so the parser and
 * the manifest agree on the same host, scheme and callback path.
 */
val deepLinkConfig: DeepLinkConfig = DeepLinkConfig(
    appLinksHost = BuildConfig.MINEHOST_APP_LINKS_HOST,
    // Mirrors `manifestPlaceholders["referralScheme"]` in app/build.gradle.kts.
    customScheme = "minehost",
    authHost = BuildConfig.MINEHOST_AUTH_HOST,
    authPath = BuildConfig.MINEHOST_AUTH_PATH,
)