package com.example.referral

/**
 * Validation and normalisation for referral codes.
 *
 * Anvil MC's `ReferralManager` (`K1/q`) accepted `^[A-Z0-9]{4,12}$` — 4 to 12 upper-case
 * alphanumerics, never a lower-case or mixed-case code. The same rule is used here so a code
 * shared from any client is accepted everywhere; the normaliser upper-cases and trims so a
 * hand-typed or link-mangled code still resolves.
 */
object ReferralCode {

    const val MIN_LENGTH: Int = 4
    const val MAX_LENGTH: Int = 12

    /** Display width used by the UI for the code entry and the share sheet. */
    val PATTERN: Regex = Regex("^[A-Z0-9]{4,12}$")

    /**
     * Upper-cases and strips surrounding whitespace. Codes are compared and stored in this form,
     * so `" ab12 "` and `"AB12"` are the same code.
     */
    fun normalize(raw: String?): String = raw?.trim()?.uppercase().orEmpty()

    /** True when [raw] normalises to a code of the accepted shape. */
    fun isValid(raw: String?): Boolean = PATTERN.matches(normalize(raw))
}