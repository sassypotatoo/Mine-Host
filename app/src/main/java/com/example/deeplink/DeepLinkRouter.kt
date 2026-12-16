package com.example.deeplink

import com.example.referral.ReferralCode

/**
 * Where MineHost's deep links come from.
 *
 * [appLinksHost] is the verified `https` host (Anvil used `anvil-mc.com`); [customScheme] is a
 * private scheme that needs no domain verification and therefore always resolves — it keeps
 * links working before the owner publishes `/.well-known/assetlinks.json`. [authHost] and
 * [authPath] describe the OAuth callback, which is owned by the auth manager: a link that
 * matches it is [DeepLinkRoute.Ignored] here so it is never handled twice.
 */
data class DeepLinkConfig(
    val appLinksHost: String,
    val customScheme: String,
    val authHost: String,
    val authPath: String,
)

/**
 * Turns a link into a [DeepLinkRoute]. Pure, so the whole routing table is unit-testable without
 * a device or Robolectric; [routeDeepLink] takes the parts of a [android.net.Uri] that matter.
 */
object DeepLinkRouter {

    /**
     * @param path leading-slash path of the link, e.g. `/r/ABC9`.
     * @param query the raw query string, e.g. `code=ABC9`; used as a fallback for `/r` with no
     *   path code, because a link embedded in a web page often carries it as a query parameter.
     */
    fun routeDeepLink(
        scheme: String?,
        authority: String?,
        path: String?,
        query: String? = null,
        config: DeepLinkConfig,
    ): DeepLinkRoute {
        // Only links aimed at this app's own hosts are candidates.
        val knownHost = when {
            scheme.equals("https", ignoreCase = true) && authority.equals(config.appLinksHost, ignoreCase = true) -> true
            scheme.equals(config.customScheme, ignoreCase = true) && (authority.isNullOrBlank() || authority.equals(config.appLinksHost, ignoreCase = true)) -> true
            else -> false
        }
        if (!knownHost) return DeepLinkRoute.Ignored

        // The OAuth callback belongs to the auth manager. Handing it on here would consume it
        // before SupabaseAuthManager ever sees it.
        val authCallback = scheme.equals("https", ignoreCase = true) &&
            authority.equals(config.authHost, ignoreCase = true) &&
            path.equals("/${config.authPath.trimStart('/')}", ignoreCase = true)
        if (authCallback) return DeepLinkRoute.Ignored

        val segments = path.orEmpty().split('/').filter { it.isNotBlank() }
        return when (segments.firstOrNull()?.lowercase()) {
            "r" -> referralRoute(segments.getOrNull(1) ?: queryCode(query))
            "server" -> segments.getOrNull(1)?.takeIf(String::isNotBlank)?.let(DeepLinkRoute::OpenServer)
            "backups" -> segments.getOrNull(1)?.takeIf(String::isNotBlank)?.let(DeepLinkRoute::OpenBackups)
            else -> null
        } ?: DeepLinkRoute.Ignored
    }

    private fun referralRoute(rawCode: String?): DeepLinkRoute {
        val code = ReferralCode.normalize(rawCode)
        if (code.isEmpty()) return DeepLinkRoute.Ignored
        return if (ReferralCode.isValid(code)) {
            DeepLinkRoute.Referral(code)
        } else {
            DeepLinkRoute.InvalidReferral(code)
        }
    }

    /** `code=` (or `ref=`) out of a raw query string; null when absent. */
    private fun queryCode(query: String?): String? {
        if (query.isNullOrBlank()) return null
        for (pair in query.split('&')) {
            val name = pair.substringBefore('=', "").trim().lowercase()
            if (name == "code" || name == "ref") {
                return pair.substringAfter('=', "").takeIf { it.isNotBlank() }
            }
        }
        return null
    }
}