package com.example.ui.screens.profile

import com.example.billing.SubscriptionPlanOffer
import com.example.referral.ReferralCode

/**
 * Pure presentation helpers for the recovered subscription screen. Kept free of Android
 * and Compose types so the plan selection, unavailable price fallback, referral code
 * validation and promo countdown can be covered by plain JVM tests.
 */
object SubscriptionPresentation {

    enum class PlanSelection(val offerId: String) {
        MONTHLY("stripe-monthly"),
        YEARLY("stripe-yearly"),
    }

    val DEFAULT_PLAN: PlanSelection = PlanSelection.YEARLY

    data class Countdown(
        val days: Long,
        val hours: Int,
        val minutes: Int,
        val seconds: Int,
    )

    fun selectionForOfferId(offerId: String?): PlanSelection =
        PlanSelection.values().firstOrNull { it.offerId == offerId } ?: DEFAULT_PLAN

    fun selectedPlanId(selection: PlanSelection): String = selection.offerId

    fun priceLabel(offer: SubscriptionPlanOffer?, unavailableLabel: String): String =
        offer?.priceLabel?.takeIf { it.isNotBlank() } ?: unavailableLabel

    fun subtitle(offer: SubscriptionPlanOffer?): String? =
        offer?.subtitle?.takeIf { it.isNotBlank() }

    fun bandLabel(offer: SubscriptionPlanOffer?): String? =
        offer?.bandLabel?.takeIf { it.isNotBlank() }

    fun trialLabel(offer: SubscriptionPlanOffer?): String? =
        offer?.trialLabel?.takeIf { it.isNotBlank() }

    fun normalizedReferralCode(raw: String): String = ReferralCode.normalize(raw)

    fun isReferralSubmittable(raw: String): Boolean =
        ReferralCode.normalize(raw).isNotEmpty()

    fun isValidReferralCode(raw: String): Boolean = ReferralCode.isValid(raw)

    fun countdown(remainingMillis: Long): Countdown {
        val totalSeconds = remainingMillis.coerceAtLeast(0L) / 1000L
        val days = totalSeconds / 86_400L
        val hours = ((totalSeconds % 86_400L) / 3_600L).toInt()
        val minutes = ((totalSeconds % 3_600L) / 60L).toInt()
        val seconds = (totalSeconds % 60L).toInt()
        return Countdown(days = days, hours = hours, minutes = minutes, seconds = seconds)
    }

    fun twoDigits(value: Long): String = value.coerceAtLeast(0L).toString().padStart(2, '0')

    fun twoDigits(value: Int): String = twoDigits(value.toLong())
}