package com.example.ui.screens.profile

import androidx.annotation.StringRes
import com.example.R
import java.util.Locale

/**
 * Pure presentation logic recovered from Anvil's domain/claim flow:
 * - subdomain validation from `g2.p` (`b(Ljava/lang/String;)Lg2/o;`) and the
 *   ChangeSubdomain/ClaimAddress text watchers (`U1.q1`),
 * - region metadata from `X1.p` (US/EU/SG/BR with their `*-central` ids and hostnames),
 * - address formatting using the recovered `.anvil-mc.app` suffix.
 */
object DomainPresentation {

    const val ADDRESS_SUFFIX = ".anvil-mc.app"
    const val MIN_SUBDOMAIN_LENGTH = 3
    const val MAX_SUBDOMAIN_LENGTH = 20

    /** Recovered region table (order matches `X1.p`: US, EU, SG, BR). */
    enum class RegionOption(
        val id: String,
        val code: String,
        val flag: String,
        @StringRes val nameRes: Int,
        @StringRes val locationRes: Int,
        @StringRes val pickerLabelRes: Int,
        val host: String,
    ) {
        US(
            id = "us-central",
            code = "US",
            flag = "\uD83C\uDDFA\uD83C\uDDF8",
            nameRes = R.string.claim_address_region_us,
            locationRes = R.string.claim_address_region_us_loc,
            pickerLabelRes = R.string.claim_subdomain_region_label_us,
            host = "us.anvil-mc.com",
        ),
        EU(
            id = "eu-central",
            code = "EU",
            flag = "\uD83C\uDDEA\uD83C\uDDFA",
            nameRes = R.string.claim_address_region_eu,
            locationRes = R.string.claim_address_region_eu_loc,
            pickerLabelRes = R.string.claim_subdomain_region_label_eu,
            host = "eu.anvil-mc.com",
        ),
        SG(
            id = "sg-central",
            code = "SG",
            flag = "\uD83C\uDDF8\uD83C\uDDEC",
            nameRes = R.string.claim_address_region_sg,
            locationRes = R.string.claim_address_region_sg_loc,
            pickerLabelRes = R.string.claim_subdomain_region_label_sg,
            host = "sg.anvil-mc.com",
        ),
        BR(
            id = "br-central",
            code = "BR",
            flag = "\uD83C\uDDE7\uD83C\uDDF7",
            nameRes = R.string.claim_address_region_br,
            locationRes = R.string.claim_address_region_br_loc,
            pickerLabelRes = R.string.claim_subdomain_region_label_br,
            host = "br.anvil-mc.com",
        );

        companion object {
            val ordered: List<RegionOption> = listOf(US, EU, SG, BR)

            fun fromId(id: String?): RegionOption? =
                ordered.firstOrNull { it.id == id || it.code.equals(id, ignoreCase = true) }
        }
    }

    /** Recovered validation failure reasons (strings recovered from `g2.p.b`). */
    enum class SubdomainError(@StringRes val messageRes: Int) {
        REQUIRED(R.string.subdomain_error_required),
        TOO_SHORT(R.string.subdomain_error_too_short),
        TOO_LONG(R.string.subdomain_error_too_long),
        CHARACTERS(R.string.subdomain_error_characters),
        HYPHEN_EDGE(R.string.subdomain_error_hyphen_edge),
        HYPHEN_TWICE(R.string.subdomain_error_hyphen_twice),
        RESERVED(R.string.subdomain_error_reserved),
        INAPPROPRIATE(R.string.subdomain_error_inappropriate),
    }

    /** Result of local subdomain validation before any network check. */
    sealed interface SubdomainValidation {
        data object Valid : SubdomainValidation
        data class Invalid(val error: SubdomainError) : SubdomainValidation
    }

    /** Recovered profanity/hostile substring blocklist from `g2.p.<clinit>`. */
    private val blockedSubstrings: List<String> = listOf(
        "fuck", "shit", "ass", "bitch", "damn", "cunt", "dick", "cock", "pussy",
        "bastard", "whore", "slut", "fag", "faggot", "nigger", "nigga", "retard",
        "porn", "xxx", "sex", "sexy", "nude", "naked", "penis", "vagina", "anus",
        "dildo", "cum", "jizz", "wank", "masturbat", "orgasm", "erotic", "hentai",
        "f4ck", "sh1t", "b1tch", "d1ck", "c0ck", "p0rn", "s3x", "a55", "azz",
        "fuk", "fuq", "phuck", "phuk", "fck", "sht", "btch", "dck", "pnis",
        "nazi", "hitler", "holocaust", "kkk", "rape", "pedo", "pedophile",
        "molest", "terrorist", "jihad", "kill", "murder", "suicide", "bomb",
        "hacker", "cheater", "exploit", "crack", "warez", "pirat",
    )

    /** Recovered reserved subdomain set from `g2.p.<clinit>`. */
    private val reservedSubdomains: Set<String> = setOf(
        "www", "api", "app", "admin", "dashboard", "mail", "email", "ftp", "ssh",
        "vpn", "vps", "server", "host", "dns", "ns1", "ns2", "test", "dev",
        "staging", "prod", "production", "beta", "alpha", "arm", "armmc",
        "arm-mc", "anvil-mc", "anvilmc", "minecraft", "mc", "play", "game",
        "support", "help", "billing", "account", "login", "signup", "tunnel",
        "tunnels", "proxy", "frp", "frps", "frpc", "official", "mojang",
        "microsoft", "notch", "jeb",
    )

    /** Recovered input transform: trimmed + lowercase, capped to the 20-char length filter. */
    fun normalizeInput(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).take(MAX_SUBDOMAIN_LENGTH)

    /** Recovered validation from `g2.p.b`: returns the exact error or Valid. */
    fun validate(raw: String): SubdomainValidation {
        val value = raw.trim().lowercase(Locale.ROOT)
        if (value.isEmpty()) {
            return SubdomainValidation.Invalid(SubdomainError.REQUIRED)
        }
        if (value.length < MIN_SUBDOMAIN_LENGTH) {
            return SubdomainValidation.Invalid(SubdomainError.TOO_SHORT)
        }
        if (value.length > MAX_SUBDOMAIN_LENGTH) {
            return SubdomainValidation.Invalid(SubdomainError.TOO_LONG)
        }
        if (!value.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }) {
            return SubdomainValidation.Invalid(SubdomainError.CHARACTERS)
        }
        if (value.startsWith('-') || value.endsWith('-')) {
            return SubdomainValidation.Invalid(SubdomainError.HYPHEN_EDGE)
        }
        if (value.contains("--")) {
            return SubdomainValidation.Invalid(SubdomainError.HYPHEN_TWICE)
        }
        if (value in reservedSubdomains) {
            return SubdomainValidation.Invalid(SubdomainError.RESERVED)
        }
        if (containsBlockedContent(value)) {
            return SubdomainValidation.Invalid(SubdomainError.INAPPROPRIATE)
        }
        return SubdomainValidation.Valid
    }

    /**
     * Recovered `g2.p.a`: checks raw input and the digits/hyphens-stripped variant
     * for blocked substrings.
     */
    private fun containsBlockedContent(value: String): Boolean {
        val stripped = value.replace("-", "").replace(Regex("[0-9]"), "")
        return blockedSubstrings.any { it in value || it in stripped }
    }

    fun isValid(raw: String): Boolean = validate(raw) == SubdomainValidation.Valid

    /** Full address for a subdomain using the recovered `.anvil-mc.app` suffix. */
    fun fullAddress(subdomain: String, suffix: String? = ADDRESS_SUFFIX): String {
        val clean = subdomain.trim().lowercase(Locale.ROOT).removeSuffix(".")
        val base = (suffix?.takeIf { it.isNotBlank() } ?: ADDRESS_SUFFIX).let {
            if (it.startsWith(".")) it else ".$it"
        }
        return if (clean.isEmpty()) "" else "$clean$base"
    }

    /** Recovered cooldown duration enforced by the recovered ChangeSubdomain prompt. */
    const val CHANGE_COOLDOWN_DAYS: Int = 30
    const val DNS_PROPAGATION_MAX_HOURS: Int = 24

    /** `claim_subdomain_region_label_*` selection for the change subdomain radio group. */
    fun pickerLabel(regionId: String?): Int =
        (RegionOption.fromId(regionId) ?: RegionOption.US).pickerLabelRes

    /** `claim_address_confirm_region_no_ping` input formatting. */
    fun confirmRegionText(region: RegionOption): String = "${region.flag} ${region.code}"
}
