package com.example.ui.screens.profile

import com.example.auth.AuthState
import com.example.auth.SupabaseSession
import com.example.auth.SupabaseUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePresentationTest {

    @Test
    fun onlyLightAndDarkThemesAreAvailable() {
        val available = ProfilePresentation.themeChoices.filter { it.available }
        assertEquals(listOf("light", "dark"), available.map { it.id })
        assertEquals(false, available.first { it.id == "light" }.darkMode)
        assertEquals(true, available.first { it.id == "dark" }.darkMode)
        val unavailable = ProfilePresentation.themeChoices.filterNot { it.available }
        assertTrue(unavailable.any { it.id == "autumn" && !it.premium })
        assertTrue(unavailable.filter { it.id != "autumn" }.all { it.premium })
    }

    @Test
    fun selectedThemeFollowsDarkModePreference() {
        assertEquals("light", ProfilePresentation.selectedTheme(false).id)
        assertEquals("dark", ProfilePresentation.selectedTheme(true).id)
        assertTrue(ProfilePresentation.isThemeSelected(ProfilePresentation.selectedTheme(true), true))
        assertFalse(ProfilePresentation.isThemeSelected(ProfilePresentation.selectedTheme(true), false))
        assertEquals("Light", ProfilePresentation.currentThemeName(false))
        assertEquals("Dark", ProfilePresentation.currentThemeName(true))
        val locked = ProfilePresentation.themeChoices.first { it.premium }
        assertFalse(ProfilePresentation.isThemeSelected(locked, true))
        assertFalse(ProfilePresentation.isThemeSelected(locked, false))
    }

    @Test
    fun languageSelectorOffersOnlyShippedEnglish() {
        assertEquals(listOf("en"), ProfilePresentation.languageChoices.map { it.id })
        assertEquals("en", ProfilePresentation.normalizeLanguage(""))
        assertEquals("en", ProfilePresentation.normalizeLanguage("English"))
        assertEquals("en", ProfilePresentation.normalizeLanguage("fr"))
        assertEquals("English", ProfilePresentation.currentLanguageName("en"))
        assertEquals("English", ProfilePresentation.currentLanguageName("de"))
    }

    @Test
    fun identityReflectsRealAuthStates() {
        val signedOut = ProfilePresentation.identity(AuthState.SignedOut)
        assertFalse(signedOut.signedIn)
        assertFalse(ProfilePresentation.identity(null).signedIn)

        val notConfigured = ProfilePresentation.identity(AuthState.NotConfigured(listOf("url", "key")))
        assertFalse(notConfigured.signedIn)
        assertTrue(notConfigured.subtitle.contains("not configured"))

        val error = ProfilePresentation.identity(AuthState.Error("network down"))
        assertEquals("Sign-in error", error.title)
        assertEquals("network down", error.subtitle)

        val authorizing = ProfilePresentation.identity(AuthState.Authorizing())
        assertFalse(authorizing.signedIn)
        assertEquals("Signing in…", authorizing.title)

        val session = SupabaseSession(
            accessToken = "token",
            refreshToken = "refresh",
            expiresAtEpochSeconds = 1234L,
            tokenType = "bearer",
            user = SupabaseUser(
                id = "u1",
                email = "player@example.com",
                displayName = "Player",
                avatarUrl = null,
                createdAt = null,
            ),
        )
        val signedIn = ProfilePresentation.identity(AuthState.SignedIn(session))
        assertTrue(signedIn.signedIn)
        assertEquals("player@example.com", signedIn.title)
        assertEquals("Player", signedIn.subtitle)
        assertTrue(signedIn.provider.contains("Google via Supabase"))
    }

    @Test
    fun versionLabelUsesBuildConfigValues() {
        assertEquals("MineHost v1.0 (4)", ProfilePresentation.versionLabel("1.0", 4))
        assertTrue(ProfilePresentation.WELCOME_TITLE.isNotBlank())
        assertTrue(ProfilePresentation.THEME_UNAVAILABLE_NOTE.isNotBlank())
    }

    @Test
    fun footerAndDeleteAccountFollowRecoveredAuthStates() {
        assertEquals(ProfilePresentation.LOG_OUT, ProfilePresentation.footerActionLabel(true))
        assertEquals(ProfilePresentation.SIGN_IN, ProfilePresentation.footerActionLabel(false))
        assertEquals("Log out", ProfilePresentation.footerActionLabel(true))
        assertEquals("Sign In", ProfilePresentation.footerActionLabel(false))
        assertTrue(ProfilePresentation.deleteAccountVisible(true))
        assertFalse(ProfilePresentation.deleteAccountVisible(false))
    }

    @Test
    fun trustedComputersSubtitleStaysHonestWhenProviderUnavailable() {
        assertEquals(
            ProfilePresentation.TRUSTED_COMPUTERS_DESC,
            ProfilePresentation.trustedComputersSubtitle(true),
        )
        assertEquals(
            ProfilePresentation.TRUSTED_COMPUTERS_UNAVAILABLE,
            ProfilePresentation.trustedComputersSubtitle(false),
        )
        assertTrue(ProfilePresentation.WEB_DASHBOARD_UNAVAILABLE.contains("isn't available"))
        assertTrue(ProfilePresentation.STORAGE_UNAVAILABLE.contains("isn't available"))
        assertTrue(ProfilePresentation.SEND_FEEDBACK_UNAVAILABLE.contains("isn't available"))
        assertTrue(ProfilePresentation.DELETE_ACCOUNT_UNAVAILABLE.contains("isn't available"))
        assertEquals("Backups", ProfilePresentation.BACKUPS_TITLE)
        assertTrue(ProfilePresentation.LOCAL_BACKUPS_DESC.contains("device"))
        assertEquals("Manage your server remotely", ProfilePresentation.WEB_DASHBOARD_DESC)
        assertEquals("See what takes space and clean up", ProfilePresentation.STORAGE_DESC)
        assertEquals("Ideas, problems, anything", ProfilePresentation.SEND_FEEDBACK_DESC)
    }
}
