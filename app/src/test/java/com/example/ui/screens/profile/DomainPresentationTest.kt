package com.example.ui.screens.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainPresentationTest {

    @Test
    fun validationFollowsRecoveredOrderAndMessages() {
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.REQUIRED),
            DomainPresentation.validate("   "),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.TOO_SHORT),
            DomainPresentation.validate("ab"),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.TOO_LONG),
            DomainPresentation.validate("a".repeat(21)),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.CHARACTERS),
            DomainPresentation.validate("bad_name"),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.HYPHEN_EDGE),
            DomainPresentation.validate("-abc"),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.HYPHEN_EDGE),
            DomainPresentation.validate("abc-"),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.HYPHEN_TWICE),
            DomainPresentation.validate("ab--c"),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.RESERVED),
            DomainPresentation.validate("www"),
        )
        assertEquals(
            DomainPresentation.SubdomainValidation.Invalid(DomainPresentation.SubdomainError.INAPPROPRIATE),
            DomainPresentation.validate("fuckyou"),
        )
        assertEquals(DomainPresentation.SubdomainValidation.Valid, DomainPresentation.validate("steve"))
        assertEquals(DomainPresentation.SubdomainValidation.Valid, DomainPresentation.validate(" My-Server-1 "))
        assertTrue(DomainPresentation.isValid("abc"))
        assertFalse(DomainPresentation.isValid("ab"))
    }

    @Test
    fun inputNormalizationLowercasesTrimsAndCapsLength() {
        assertEquals("myserver", DomainPresentation.normalizeInput("  MyServer  "))
        assertEquals(20, DomainPresentation.normalizeInput("a".repeat(30)).length)
    }

    @Test
    fun fullAddressUsesRecoveredSuffix() {
        assertEquals("steve.anvil-mc.app", DomainPresentation.fullAddress("steve"))
        assertEquals("steve.anvil-mc.app", DomainPresentation.fullAddress(" Steve "))
        assertEquals("", DomainPresentation.fullAddress(" "))
        assertEquals("steve.custom.dev", DomainPresentation.fullAddress("steve", "custom.dev"))
        assertEquals(".anvil-mc.app", DomainPresentation.ADDRESS_SUFFIX)
    }

    @Test
    fun regionTableMatchesRecoveredOrderIdsAndHosts() {
        assertEquals(
            listOf("us-central", "eu-central", "sg-central", "br-central"),
            DomainPresentation.RegionOption.ordered.map { it.id },
        )
        assertEquals("us.anvil-mc.com", DomainPresentation.RegionOption.US.host)
        assertEquals("eu.anvil-mc.com", DomainPresentation.RegionOption.EU.host)
        assertEquals("sg.anvil-mc.com", DomainPresentation.RegionOption.SG.host)
        assertEquals("br.anvil-mc.com", DomainPresentation.RegionOption.BR.host)
        assertEquals(DomainPresentation.RegionOption.EU, DomainPresentation.RegionOption.fromId("eu-central"))
        assertEquals(DomainPresentation.RegionOption.BR, DomainPresentation.RegionOption.fromId("br"))
        assertEquals(null, DomainPresentation.RegionOption.fromId("unknown"))
        assertEquals("🇺🇸 US", DomainPresentation.confirmRegionText(DomainPresentation.RegionOption.US))
        assertTrue(DomainPresentation.pickerLabel("sg-central") != DomainPresentation.pickerLabel("eu-central"))
        assertEquals(DomainPresentation.RegionOption.US.pickerLabelRes, DomainPresentation.pickerLabel(null))
    }

    @Test
    fun cooldownAndDnsConstantsFollowRecoveredCopy() {
        assertEquals(30, DomainPresentation.CHANGE_COOLDOWN_DAYS)
        assertEquals(24, DomainPresentation.DNS_PROPAGATION_MAX_HOURS)
    }
}
