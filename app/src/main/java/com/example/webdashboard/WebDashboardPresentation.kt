package com.example.webdashboard

enum class WebDashboardFeatureIcon { CONSOLE, PLAYERS, STATS, FILES, SHARE }

data class WebDashboardFeature(
    val icon: WebDashboardFeatureIcon,
    val title: String,
    val detail: String,
    val freeTag: Boolean = false,
)

data class WebDashboardPlanCard(
    val title: String,
    val body: String,
    val showPremiumLink: Boolean,
    val locked: Boolean,
)

/** Pure recovered copy/formatting for sheet_web_dashboard and item_web_dashboard_feature. */
object WebDashboardPresentation {
    const val TITLE = "Web dashboard"
    const val SUBTITLE = "Manage your server from any browser, on your computer or another phone."
    const val GUEST_TITLE = "Link your account first"
    const val GUEST_BODY = "Guest accounts can't sign in on the web. Link Google or an email, your servers stay as they are."
    const val LINK_ACCOUNT = "Link account"
    const val OPEN_DASHBOARD = "Open dashboard"
    const val SEND_LINK = "Send link to my computer"
    const val COPY_ADDRESS = "Copy address"
    const val ADDRESS_COPIED = "Address copied"
    const val FREE_TAG = "Free"
    const val SEE_PREMIUM = "See Premium"
    const val TRIAL_BODY = "After that, console, stats and players need Premium."
    const val LOCKED_TITLE = "Free trial used"
    const val LOCKED_BODY = "Console, stats and players need Premium."
    const val UNAVAILABLE_FALLBACK = "The web dashboard isn't available in this build yet."
    const val SHARE_TEXT_PREFIX = "MineHost dashboard: "
    const val OPEN_FAILED = "Couldn't open the dashboard link."
    const val SHARE_FAILED = "Couldn't share the dashboard link."
    private const val MAX_TRIAL_MINUTES = 120

    /** Recovered item order: console, players, stats, files, shared access. */
    val features: List<WebDashboardFeature> = listOf(
        WebDashboardFeature(
            icon = WebDashboardFeatureIcon.CONSOLE,
            title = "Live console",
            detail = "Read the log and send commands while it runs.",
        ),
        WebDashboardFeature(
            icon = WebDashboardFeatureIcon.PLAYERS,
            title = "Players",
            detail = "Kick, ban, whitelist, teleport or change game mode.",
        ),
        WebDashboardFeature(
            icon = WebDashboardFeatureIcon.STATS,
            title = "Live stats",
            detail = "CPU, memory and who is online.",
        ),
        WebDashboardFeature(
            icon = WebDashboardFeatureIcon.FILES,
            title = "Files from your PC",
            detail = "Worlds, mods and configs over Wi-Fi.",
            freeTag = true,
        ),
        WebDashboardFeature(
            icon = WebDashboardFeatureIcon.SHARE,
            title = "Shared access",
            detail = "Invite a friend by email to help you run the server.",
        ),
    )

    fun formatTrialRemaining(minutes: Int): String {
        val capped = minutes.coerceIn(0, MAX_TRIAL_MINUTES)
        val hours = capped / 60
        val remainder = capped % 60
        val parts = ArrayList<String>(2)
        if (hours > 0) {
            parts += if (hours == 1) "1 hour" else "$hours hours"
        }
        if (remainder > 0 || hours == 0) {
            parts += if (remainder == 1) "1 minute" else "$remainder minutes"
        }
        return parts.joinToString(" ")
    }

    fun planCard(plan: WebDashboardPlanInfo): WebDashboardPlanCard? = when {
        plan.state == WebDashboardPlanState.TRIAL && plan.trialRemainingMinutes > 0 -> WebDashboardPlanCard(
            title = "Free trial: ${formatTrialRemaining(plan.trialRemainingMinutes)} left",
            body = TRIAL_BODY,
            showPremiumLink = true,
            locked = false,
        )
        plan.state == WebDashboardPlanState.LOCKED ||
            (plan.state == WebDashboardPlanState.TRIAL && plan.trialRemainingMinutes <= 0) -> WebDashboardPlanCard(
            title = LOCKED_TITLE,
            body = LOCKED_BODY,
            showPremiumLink = true,
            locked = true,
        )
        else -> null
    }

    fun showFreeTag(plan: WebDashboardPlanInfo): Boolean = planCard(plan) != null

    fun signInLabel(accountProvider: String?, accountLabel: String): String =
        if (accountProvider.equals("google", ignoreCase = true)) {
            "Sign in with Google: $accountLabel"
        } else {
            "Sign in with your email: $accountLabel"
        }

    fun hasDashboardLink(snapshot: WebDashboardSnapshot): Boolean =
        snapshot.configured &&
            snapshot.signedIn &&
            !snapshot.dashboardAddress.isNullOrBlank() &&
            !snapshot.dashboardUrl.isNullOrBlank()

    fun unavailableMessage(
        snapshot: WebDashboardSnapshot,
        providerReason: String?,
    ): String = snapshot.unavailableReason?.takeIf { it.isNotBlank() }
        ?: providerReason?.takeIf { it.isNotBlank() }
        ?: UNAVAILABLE_FALLBACK

    fun shareText(url: String): String = SHARE_TEXT_PREFIX + url
}
