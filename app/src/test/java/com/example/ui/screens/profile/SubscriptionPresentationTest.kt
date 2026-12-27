package com.example.ui.screens.profile

import com.example.billing.SubscriptionPlanOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionPresentationTest {

    @Test
    fun defaultPlanIsYearlyAndResolvesOfferIds() {
        assertEquals(SubscriptionPresentation.PlanSelection.YEARLY, SubscriptionPresentation.DEFAULT_PLAN)
        assertEquals(SubscriptionPresentation.PlanSelection.YEARLY, SubscriptionPresentation.selectionForOfferId(null))
        assertEquals(SubscriptionPresentation.PlanSelection.YEARLY, SubscriptionPresentation.selectionForOfferId("stripe-yearly"))
        assertEquals(SubscriptionPresentation.PlanSelection.MONTHLY, SubscriptionPresentation.selectionForOfferId("stripe-monthly"))
        assertEquals(SubscriptionPresentation.PlanSelection.YEARLY, SubscriptionPresentation.selectionForOfferId("unknown"))
        assertEquals("stripe-monthly", SubscriptionPresentation.selectedPlanId(SubscriptionPresentation.PlanSelection.MONTHLY))
        assertEquals("stripe-yearly", SubscriptionPresentation.selectedPlanId(SubscriptionPresentation.PlanSelection.YEARLY))
    }

    @Test
    fun priceFallsBackToUnavailableWithoutOfferOrLabel() {
        assertEquals("Unavailable", SubscriptionPresentation.priceLabel(null, "Unavailable"))
        val blank = SubscriptionPlanOffer(id = "stripe-yearly", priceLabel = "   ")
        assertEquals("Unavailable", SubscriptionPresentation.priceLabel(blank, "Unavailable"))
        val offer = SubscriptionPlanOffer(id = "stripe-yearly", priceLabel = "$9.99", subtitle = "Billed yearly")
        assertEquals("$9.99", SubscriptionPresentation.priceLabel(offer, "Unavailable"))
        assertEquals("Billed yearly", SubscriptionPresentation.subtitle(offer))
        assertNull(SubscriptionPresentation.bandLabel(offer))
        assertNull(SubscriptionPresentation.trialLabel(offer))
    }

    @Test
    fun optionalOfferLabelsHideWhenBlank() {
        val offer = SubscriptionPlanOffer(
            id = "stripe-monthly",
            priceLabel = "$1.99",
            subtitle = " ",
            bandLabel = "Most flexible",
            trialLabel = "",
        )
        assertNull(SubscriptionPresentation.subtitle(offer))
        assertEquals("Most flexible", SubscriptionPresentation.bandLabel(offer))
        assertNull(SubscriptionPresentation.trialLabel(offer))
    }

    @Test
    fun referralCodeMustBeFourToTwelveUpperAlphanumerics() {
        assertFalse(SubscriptionPresentation.isReferralSubmittable("   "))
        assertTrue(SubscriptionPresentation.isReferralSubmittable(" ab12 "))
        assertEquals("AB12", SubscriptionPresentation.normalizedReferralCode(" ab12 "))
        assertTrue(SubscriptionPresentation.isValidReferralCode("AB12"))
        assertTrue(SubscriptionPresentation.isValidReferralCode(" abcd1234 "))
        assertFalse(SubscriptionPresentation.isValidReferralCode("ABC"))
        assertFalse(SubscriptionPresentation.isValidReferralCode("ABCDEFGHIJKLM"))
        assertFalse(SubscriptionPresentation.isValidReferralCode("AB-12"))
    }

    @Test
    fun countdownSplitsRemainingTimeAndClampsNegative() {
        val remaining = ((2L * 86_400L) + (3L * 3_600L) + (4L * 60L) + 5L) * 1000L
        val parts = SubscriptionPresentation.countdown(remaining)
        assertEquals(2L, parts.days)
        assertEquals(3, parts.hours)
        assertEquals(4, parts.minutes)
        assertEquals(5, parts.seconds)

        val past = SubscriptionPresentation.countdown(-5_000L)
        assertEquals(SubscriptionPresentation.Countdown(0L, 0, 0, 0), past)
        assertEquals("00", SubscriptionPresentation.twoDigits(0))
        assertEquals("09", SubscriptionPresentation.twoDigits(9))
        assertEquals("59", SubscriptionPresentation.twoDigits(59))
    }
}