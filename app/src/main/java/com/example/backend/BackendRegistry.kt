package com.example.backend

import com.example.auth.EmailAccountProvider
import com.example.auth.UnavailableEmailAccountProvider
import com.example.billing.SubscriptionBillingProvider
import com.example.billing.UnavailableSubscriptionBillingProvider
import com.example.changelog.ChangelogProvider
import com.example.changelog.UnavailableChangelogProvider
import com.example.domain.DomainProvider
import com.example.domain.UnavailableDomainProvider
import com.example.feedback.FeedbackProvider
import com.example.feedback.UnavailableFeedbackProvider
import com.example.referral.ReferralRewardProvider
import com.example.referral.UnavailableReferralRewardProvider
import com.example.updates.AppUpdateProvider
import com.example.updates.UnavailableAppUpdateProvider

/**
 * Registry of backend contracts used by the recovered Anvil screens.
 *
 * Every entry defaults to an honest unavailable implementation. The UI for these
 * features is compiled into the app so it is ready before launch, but nothing here
 * pretends to work: every pending action returns an explanatory failure. When the
 * production backends are provisioned, bind real implementations once during app
 * startup without touching the screens.
 */
object BackendRegistry {
    @Volatile
    var emailAccounts: EmailAccountProvider = UnavailableEmailAccountProvider

    @Volatile
    var domains: DomainProvider = UnavailableDomainProvider

    @Volatile
    var appUpdates: AppUpdateProvider = UnavailableAppUpdateProvider

    @Volatile
    var referralRewards: ReferralRewardProvider = UnavailableReferralRewardProvider

    @Volatile
    var subscriptionBilling: SubscriptionBillingProvider = UnavailableSubscriptionBillingProvider

    @Volatile
    var pcTransfer: com.example.transfer.PcTransferProvider = com.example.transfer.UnavailablePcTransferProvider

    @Volatile
    var webDashboard: com.example.webdashboard.WebDashboardProvider =
        com.example.webdashboard.UnavailableWebDashboardProvider

    @Volatile
    var feedback: FeedbackProvider = UnavailableFeedbackProvider

    @Volatile
    var changelog: ChangelogProvider = UnavailableChangelogProvider
}
