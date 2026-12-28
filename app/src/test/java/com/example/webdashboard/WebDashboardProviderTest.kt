package com.example.webdashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDashboardProviderTest {

    @Test
    fun unavailableProviderReportsHonestEmptyState() {
        val provider = UnavailableWebDashboardProvider
        assertFalse(provider.isConfigured)
        assertNotNull(provider.unavailableReason)
        val snapshot = provider.snapshot.value
        assertFalse(snapshot.configured)
        assertNull(snapshot.dashboardAddress)
        assertNull(snapshot.dashboardUrl)
        assertFalse(snapshot.signedIn)
        assertNull(snapshot.accountLabel)
        assertNull(snapshot.accountProvider)
        assertEquals(WebDashboardPlanState.NONE, snapshot.plan.state)
        assertEquals(0, snapshot.plan.trialRemainingMinutes)
        assertEquals(provider.unavailableReason, snapshot.unavailableReason)
    }

    @Test
    fun recoveredFeatureOrderAndFreeTagMatchLayout() {
        val features = WebDashboardPresentation.features
        assertEquals(
            listOf(
                WebDashboardFeatureIcon.CONSOLE,
                WebDashboardFeatureIcon.PLAYERS,
                WebDashboardFeatureIcon.STATS,
                WebDashboardFeatureIcon.FILES,
                WebDashboardFeatureIcon.SHARE,
            ),
            features.map { it.icon },
        )
        assertEquals(listOf(false, false, false, true, false), features.map { it.freeTag })
    }

    @Test
    fun trialAndLockedPlanCardsMapHonestly() {
        assertNull(WebDashboardPresentation.planCard(WebDashboardPlanInfo()))
        assertFalse(WebDashboardPresentation.showFreeTag(WebDashboardPlanInfo()))

        val trial = WebDashboardPlanInfo(WebDashboardPlanState.TRIAL, 125)
        val trialCard = WebDashboardPresentation.planCard(trial)
        assertNotNull(trialCard)
        assertEquals("Free trial: 2 hours 5 minutes left", trialCard?.title)
        assertEquals(WebDashboardPresentation.TRIAL_BODY, trialCard?.body)
        assertFalse(trialCard?.locked ?: true)
        assertTrue(trialCard?.showPremiumLink ?: false)
        assertTrue(WebDashboardPresentation.showFreeTag(trial))

        val capped = WebDashboardPlanInfo(WebDashboardPlanState.TRIAL, 500)
        assertEquals("Free trial: 2 hours left", WebDashboardPresentation.planCard(capped)?.title)

        val exhausted = WebDashboardPlanInfo(WebDashboardPlanState.TRIAL, 0)
        assertEquals(WebDashboardPresentation.LOCKED_TITLE, WebDashboardPresentation.planCard(exhausted)?.title)
        assertTrue(WebDashboardPresentation.planCard(exhausted)?.locked ?: false)
        assertTrue(WebDashboardPresentation.showFreeTag(exhausted))

        val locked = WebDashboardPlanInfo(WebDashboardPlanState.LOCKED, 0)
        assertEquals(WebDashboardPresentation.LOCKED_BODY, WebDashboardPresentation.planCard(locked)?.body)
        assertTrue(WebDashboardPresentation.showFreeTag(locked))
    }

    @Test
    fun trialRemainingFormatting() {
        assertEquals("0 minutes", WebDashboardPresentation.formatTrialRemaining(0))
        assertEquals("1 minute", WebDashboardPresentation.formatTrialRemaining(1))
        assertEquals("45 minutes", WebDashboardPresentation.formatTrialRemaining(45))
        assertEquals("1 hour", WebDashboardPresentation.formatTrialRemaining(60))
        assertEquals("1 hour 1 minute", WebDashboardPresentation.formatTrialRemaining(61))
        assertEquals("2 hours", WebDashboardPresentation.formatTrialRemaining(500))
    }

    @Test
    fun signInLabelAndShareCopy() {
        assertEquals(
            "Sign in with Google: player@example.com",
            WebDashboardPresentation.signInLabel("google", "player@example.com"),
        )
        assertEquals(
            "Sign in with your email: player@example.com",
            WebDashboardPresentation.signInLabel("email", "player@example.com"),
        )
        assertEquals(
            "MineHost dashboard: https://example.test/d",
            WebDashboardPresentation.shareText("https://example.test/d"),
        )
    }

    @Test
    fun dashboardLinkRequiresConfiguredSignedInAddressAndUrl() {
        val ready = WebDashboardSnapshot(
            configured = true,
            unavailableReason = null,
            dashboardAddress = "example.minehost.test",
            dashboardUrl = "https://example.test/d",
            signedIn = true,
            accountLabel = "player@example.com",
            accountProvider = "email",
            plan = WebDashboardPlanInfo(),
        )
        assertTrue(WebDashboardPresentation.hasDashboardLink(ready))
        assertFalse(WebDashboardPresentation.hasDashboardLink(ready.copy(configured = false)))
        assertFalse(WebDashboardPresentation.hasDashboardLink(ready.copy(signedIn = false)))
        assertFalse(WebDashboardPresentation.hasDashboardLink(ready.copy(dashboardUrl = null)))
        assertFalse(WebDashboardPresentation.hasDashboardLink(ready.copy(dashboardAddress = " ")))
    }

    @Test
    fun unavailableMessagePrefersSnapshotReason() {
        val snapshot = WebDashboardSnapshot(
            configured = false,
            unavailableReason = "snapshot reason",
            dashboardAddress = null,
            dashboardUrl = null,
            signedIn = false,
            accountLabel = null,
            accountProvider = null,
            plan = WebDashboardPlanInfo(),
        )
        assertEquals(
            "snapshot reason",
            WebDashboardPresentation.unavailableMessage(snapshot, "provider reason"),
        )
        assertEquals(
            "provider reason",
            WebDashboardPresentation.unavailableMessage(snapshot.copy(unavailableReason = null), "provider reason"),
        )
        assertEquals(
            WebDashboardPresentation.UNAVAILABLE_FALLBACK,
            WebDashboardPresentation.unavailableMessage(snapshot.copy(unavailableReason = null), null),
        )
    }
}
