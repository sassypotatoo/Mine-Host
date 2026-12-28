package com.example.changelog

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogProviderTest {

    private fun sampleEntry() = ChangelogEntry(
        versionCode = 42,
        versionName = "2.4.0",
        title = "Server controls upgraded",
        items = listOf(
            ChangelogItem("Fixed crash on start", ChangelogTag.FIXED, "No longer stops on older phones."),
            ChangelogItem("New backup picker", ChangelogTag.NEW),
            ChangelogItem("Faster console", ChangelogTag.IMPROVED),
            ChangelogItem("Fixed log sharing", ChangelogTag.FIXED),
        ),
        translations = mapOf(
            "fil" to ChangelogTranslation(
                title = "Mga bagong tampok",
                itemTexts = listOf("", "Bagong backup picker", "Mabilis na console", "Naayos ang log sharing"),
                itemDetails = listOf("", null, null, null),
            ),
            "de" to ChangelogTranslation(
                title = " ",
                itemTexts = listOf("Absturz beim Start behoben", "Neue Backup-Auswahl", "Schnellere Konsole", "Log-Freigabe behoben"),
                itemDetails = listOf("Stürzt auf älteren Telefonen nicht mehr ab", null, null, null),
            ),
        ),
    )

    @Test
    fun unavailableProviderReportsHonestFailure() = runBlocking {
        val provider = UnavailableChangelogProvider
        assertFalse(provider.isConfigured)
        assertNotNull(provider.unavailableReason)
        assertTrue(provider.unavailableReason.contains("isn't connected"))
        val result = provider.fetch(42)
        assertTrue(result.isFailure)
        assertEquals(provider.unavailableReason, result.exceptionOrNull()?.message)
    }

    @Test
    fun recoveredCopyAndVersionTagFormatting() {
        assertEquals("What's new", ChangelogPresentation.TITLE)
        assertEquals("Got it", ChangelogPresentation.GOT_IT)
        assertEquals("Got an idea? Send feedback", ChangelogPresentation.FEEDBACK_LINK)
        assertEquals("v2.4.0", ChangelogPresentation.versionTag("2.4.0"))
        assertEquals("New", ChangelogPresentation.tagLabel(ChangelogTag.NEW))
        assertEquals("Improved", ChangelogPresentation.tagLabel(ChangelogTag.IMPROVED))
        assertEquals("Fixed", ChangelogPresentation.tagLabel(ChangelogTag.FIXED))
    }

    @Test
    fun sectionsUseRecoveredTagOrderAndKeepItemOrderWithinTag() {
        val resolved = ChangelogPresentation.resolve(sampleEntry(), "en-US")
        assertEquals("Server controls upgraded", resolved.title)
        assertEquals(
            listOf(ChangelogTag.NEW, ChangelogTag.IMPROVED, ChangelogTag.FIXED),
            resolved.sections.map { it.tag },
        )
        assertEquals(listOf("New", "Improved", "Fixed"), resolved.sections.map { it.label })
        val fixed = resolved.sections.first { it.tag == ChangelogTag.FIXED }
        assertEquals(
            listOf("Fixed crash on start", "Fixed log sharing"),
            fixed.rows.map { it.text },
        )
        assertEquals("No longer stops on older phones.", fixed.rows[0].detail)
        assertNull(fixed.rows[1].detail)
        assertEquals(1, resolved.sections.first { it.tag == ChangelogTag.NEW }.rows.size)
    }

    @Test
    fun blankItemsAreSkippedAndEmptyTagsOmitted() {
        val entry = ChangelogEntry(
            versionCode = 3,
            versionName = "1.0",
            items = listOf(
                ChangelogItem("   ", ChangelogTag.NEW),
                ChangelogItem("Real note", ChangelogTag.FIXED, " "),
            ),
        )
        val resolved = ChangelogPresentation.resolve(entry, "en")
        assertEquals(listOf("Fixed"), resolved.sections.map { it.label })
        assertEquals(listOf("Real note"), resolved.sections.single().rows.map { it.text })
        assertNull(resolved.sections.single().rows.single().detail)
        assertEquals("What's new", resolved.title)
    }

    @Test
    fun localeResolutionHandlesLegacyCodesAndTagalog() {
        assertEquals("fil", ChangelogPresentation.resolveLanguage("tl-PH"))
        assertEquals("fil", ChangelogPresentation.resolveLanguage("fil"))
        assertEquals("he", ChangelogPresentation.resolveLanguage("iw_IL"))
        assertEquals("yi", ChangelogPresentation.resolveLanguage("ji"))
        assertEquals("id", ChangelogPresentation.resolveLanguage("in-ID"))
        assertEquals("en", ChangelogPresentation.resolveLanguage("en-US"))
        assertNull(ChangelogPresentation.resolveLanguage(null))
        assertNull(ChangelogPresentation.resolveLanguage("  "))
    }

    @Test
    fun translationsOverrideOnlyNonBlankTitleItemsAndDetails() {
        val fil = ChangelogPresentation.resolve(sampleEntry(), "tl-PH")
        assertEquals("Mga bagong tampok", fil.title)
        val fixedFil = fil.sections.first { it.tag == ChangelogTag.FIXED }
        assertEquals("Naayos ang log sharing", fixedFil.rows[1].text)
        // Blank translated first text falls back to base, and missing translated detail falls back.
        assertEquals("Fixed crash on start", fixedFil.rows[0].text)
        assertEquals("No longer stops on older phones.", fixedFil.rows[0].detail)

        val de = ChangelogPresentation.resolve(sampleEntry(), "de-DE")
        assertEquals("Server controls upgraded", de.title)
        val fixedDe = de.sections.first { it.tag == ChangelogTag.FIXED }
        assertEquals("Absturz beim Start behoben", fixedDe.rows[0].text)
        assertEquals("Stürzt auf älteren Telefonen nicht mehr ab", fixedDe.rows[0].detail)

        val unknown = ChangelogPresentation.resolve(sampleEntry(), "fr-FR")
        assertEquals("Server controls upgraded", unknown.title)
        assertEquals("Fixed crash on start", unknown.sections.first { it.tag == ChangelogTag.FIXED }.rows[0].text)
    }

    @Test
    fun showOnceOnlyForNewerVersionWithItems() {
        val entry = sampleEntry()
        assertTrue(ChangelogPresentation.shouldShow(entry, 0))
        assertTrue(ChangelogPresentation.shouldShow(entry, 41))
        assertFalse(ChangelogPresentation.shouldShow(entry, 42))
        assertFalse(ChangelogPresentation.shouldShow(entry, 43))
        assertFalse(ChangelogPresentation.shouldShow(null, 0))
        assertFalse(ChangelogPresentation.shouldShow(entry.copy(items = emptyList()), 0))
        assertEquals(42, ChangelogPresentation.nextLastSeen(40, entry))
        assertEquals(50, ChangelogPresentation.nextLastSeen(50, entry))
    }
}
