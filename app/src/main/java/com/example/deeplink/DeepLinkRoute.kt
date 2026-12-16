package com.example.deeplink

/**
 * Every deep link MineHost can act on.
 *
 * Ported from Anvil MC's `MainActivity` link handler, which routed `/subscribe`, `/promo`,
 * `/referral`, `/manage_subscription`, `/pc_transfer_addons`, `/extend_tunnel` and `/backups`
 * (`v(Uri)` in the smali). Only the routes MineHost can actually honour are listed here: a
 * route with no destination behind it would navigate nowhere, so those Anvil paths deliberately
 * resolve to [Ignored] rather than pretending to work.
 */
sealed interface DeepLinkRoute {

    /** Not a MineHost link, or a link with no destination behind it. Nothing to do. */
    data object Ignored : DeepLinkRoute

    /** `/r/<code>` — a referral link. The code is already validated by [ReferralCode]. */
    data class Referral(val code: String) : DeepLinkRoute

    /** `/r/<code>` where `<code>` fails [ReferralCode]'s format check. */
    data class InvalidReferral(val code: String) : DeepLinkRoute

    /** `/server/<id>` — open a server's overview. */
    data class OpenServer(val serverId: String) : DeepLinkRoute

    /** `/backups/<id>` — open a server's backup manager. */
    data class OpenBackups(val serverId: String) : DeepLinkRoute
}