package com.example.ui.screens.profile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FaqLicensesContentTest {

    @Test
    fun faqEntriesAreNonEmptyAndAvoidUnavailableCloudClaims() {
        assertTrue(FaqLicensesContent.faqEntries.size >= 5)
        FaqLicensesContent.faqEntries.forEach { entry ->
            assertTrue(entry.question.isNotBlank())
            assertTrue(entry.answer.isNotBlank())
        }
        val combined = FaqLicensesContent.faqEntries.joinToString(" ") { it.question + " " + it.answer }
        assertTrue(combined.contains("this device"))
        assertFalse(combined.contains("Anvil", ignoreCase = true))
        assertFalse(combined.contains("subscription required", ignoreCase = true))
    }

    @Test
    fun licenseEntriesNameTheirLicense() {
        assertTrue(FaqLicensesContent.licenseEntries.size >= 5)
        FaqLicensesContent.licenseEntries.forEach { entry ->
            assertTrue(entry.name.isNotBlank())
            assertTrue(entry.license.isNotBlank())
        }
        assertTrue(FaqLicensesContent.licenseEntries.any { it.name.contains("Kotlin") })
        assertTrue(FaqLicensesContent.licenseEntries.any { it.name.contains("AndroidX") })
    }
}
