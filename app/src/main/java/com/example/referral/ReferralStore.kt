package com.example.referral

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What a captured referral link recorded, and when. */
data class ReferralAttribution(
    val code: String? = null,
    val capturedAtMillis: Long? = null,
) {
    val hasAttribution: Boolean get() = !code.isNullOrBlank()
}

/**
 * Remembers which referral code led to this install.
 *
 * Scope kept deliberately narrow and honest: MineHost has no referral backend, so this records
 * the code that arrived in a link and when it arrived — attribution only. It does not grant an
 * entitlement, credit or subscription; nothing in the app claims it does.
 */
class ReferralStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _attribution = MutableStateFlow(read())
    val attribution: StateFlow<ReferralAttribution> = _attribution.asStateFlow()

    /** The captured code, or null when no referral link has been opened. */
    val code: String? get() = _attribution.value.code

    /**
     * Records [rawCode] if it is a valid code and nothing has been captured yet. First write
     * wins, so re-opening a link later cannot quietly reassign attribution.
     *
     * @return true when this call stored a new code, false when one was already stored or
     *   [rawCode] is not a valid code.
     */
    fun capture(rawCode: String?): Boolean {
        val code = ReferralCode.normalize(rawCode)
        if (!ReferralCode.isValid(code)) return false
        if (_attribution.value.hasAttribution) return false
        val recorded = ReferralAttribution(code = code, capturedAtMillis = System.currentTimeMillis())
        prefs.edit()
            .putString(KEY_CODE, recorded.code)
            .putLong(KEY_CAPTURED_AT, recorded.capturedAtMillis ?: 0L)
            .apply()
        _attribution.value = recorded
        return true
    }

    /** Forgets the stored attribution. */
    fun clear() {
        prefs.edit().remove(KEY_CODE).remove(KEY_CAPTURED_AT).apply()
        _attribution.value = ReferralAttribution()
    }

    private fun read(): ReferralAttribution {
        val code = prefs.getString(KEY_CODE, null)?.takeIf { it.isNotBlank() }
        val capturedAt = prefs.getLong(KEY_CAPTURED_AT, 0L).takeIf { it > 0L }
        return ReferralAttribution(code = code, capturedAtMillis = capturedAt)
    }

    private companion object {
        const val PREFS_NAME = "minehost_referral_prefs"
        const val KEY_CODE = "referral_code"
        const val KEY_CAPTURED_AT = "referral_captured_at"
    }
}