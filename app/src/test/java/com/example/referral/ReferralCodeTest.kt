package com.example.referral

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferralCodeTest {

    @Test fun validCodesAreAccepted() {
        assertTrue(ReferralCode.isValid("ABCD1234"))
        assertTrue(ReferralCode.isValid("A1B2"))
        assertTrue(ReferralCode.isValid("ZZZZZZZZZZZZ")) // 12 chars
    }

    @Test fun tooShortOrTooLongIsRejected() {
        assertFalse(ReferralCode.isValid("ABC"))   // 3 chars
        assertFalse(ReferralCode.isValid("ABCDEFGHIJKLM")) // 13 chars
    }

    @Test fun lowerCaseAndMixedCaseAreRejected() {
        assertFalse(ReferralCode.isValid("abcd"))
        assertFalse(ReferralCode.isValid("Abcd1234"))
        assertFalse(ReferralCode.isValid("ABCD-12"))
    }

    @Test fun normaliseUppercasesAndTrims() {
        assertEquals("ABCD1234", ReferralCode.normalize(" abcd1234 "))
        assertEquals("ABCD", ReferralCode.normalize("AbCd"))
    }

    @Test fun normaliseNullIsEmpty() {
        assertEquals("", ReferralCode.normalize(null))
        assertFalse(ReferralCode.isValid(null))
    }
}
