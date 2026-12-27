package com.example.ui.screens.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FaqLicensesPresentationTest {

    @Test
    fun blankSearchReturnsEverything() {
        assertEquals(FaqLicensesContent.faqEntries, FaqLicensesContent.matchingFaq(""))
        assertEquals(FaqLicensesContent.faqEntries, FaqLicensesContent.matchingFaq("   "))
        assertEquals(FaqLicensesContent.licenseEntries, FaqLicensesContent.matchingLicenses(""))
    }

    @Test
    fun faqSearchMatchesQuestionAndAnswerCaseInsensitively() {
        val backups = FaqLicensesContent.matchingFaq("BACKUP")
        assertTrue(backups.isNotEmpty())
        assertTrue(backups.all {
            it.question.contains("backup", ignoreCase = true) || it.answer.contains("backup", ignoreCase = true)
        })
        assertTrue(backups.any { it.question == "How do backups work?" })
        assertTrue(FaqLicensesContent.matchingFaq("zzzz-no-match").isEmpty())
    }

    @Test
    fun licenceSearchMatchesNameAndType() {
        val kotlin = FaqLicensesContent.matchingLicenses("kotlin")
        assertTrue(kotlin.any { it.name.contains("Kotlin") })
        val ofl = FaqLicensesContent.matchingLicenses("Open Font License")
        assertTrue(ofl.any { it.name.contains("Noto Sans") })
        assertTrue(ofl.any { it.name.contains("Space Grotesk") })
        assertTrue(FaqLicensesContent.matchingLicenses("zzzz-no-match").isEmpty())
    }

    @Test
    fun bundledLicenseAssetsAreDeclaredAndTextDescriptionsAreHonest() {
        val withAssets = FaqLicensesContent.licenseEntries.filter { it.assetPath != null }
        assertTrue(withAssets.size >= 4)
        withAssets.forEach { entry ->
            assertTrue(entry.assetPath!!.startsWith("licenses/"))
            assertTrue(entry.assetPath!!.endsWith(".txt"))
        }
        val faqText = FaqLicensesContent.faqEntries.joinToString(" ") { it.question + " " + it.answer }
        assertFalse(faqText.contains("Anvil", ignoreCase = true))
    }
}
