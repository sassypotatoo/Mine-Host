package com.example.ui.screens.profile

import com.example.auth.AuthState

/** A selectable theme in the recovered Anvil theme dialog. */
data class ThemeChoice(
    val id: String,
    val name: String,
    val description: String,
    val emoji: String,
    val swatches: List<Long>,
    val darkMode: Boolean?,
    val available: Boolean,
    val premium: Boolean = false,
)

/** A language row in the recovered Anvil language dialog. */
data class LanguageChoice(
    val id: String,
    val name: String,
    val nativeName: String,
    val flag: String,
)

/** Display identity derived from the real auth state. */
data class ProfileIdentity(
    val title: String,
    val subtitle: String,
    val provider: String,
    val signedIn: Boolean,
)

/**
 * Pure presentation helpers for the recovered profile, login, theme selector and language
 * selector layouts. MineHost has no subscription, account-linking or translated-resource
 * backends, so only options that really work in this build are marked available.
 */
object ProfilePresentation {
    const val WELCOME_TITLE = "Welcome back"
    const val LOGIN_SUBTITLE = "Manage your Minecraft servers."
    const val LOCAL_TIER_BADGE = "LOCAL BUILD"
    const val LANGUAGE_NOTE = "This build includes English resources only."
    const val THEME_UNAVAILABLE_NOTE = "Autumn and premium themes are not available in this local build."
    const val ACCOUNT_STATUS_LABEL = "ACCOUNT STATUS"
    const val LOCAL_BUILD_TITLE = "Local build"
    const val LOCAL_BUILD_DESC = "MineHost runs Minecraft servers directly on this device. Server data and preferences stay local."
    const val SIGN_IN_METHOD_TITLE = "Sign-in method"
    const val BACKUPS_TITLE = "Backups"
    const val LOCAL_BACKUPS_DESC = "Local backups saved on this device"
    const val WEB_DASHBOARD_TITLE = "Web dashboard"
    const val WEB_DASHBOARD_DESC = "Manage your server remotely"
    const val WEB_DASHBOARD_UNAVAILABLE = "The web dashboard isn't available in this build yet."
    const val STORAGE_TITLE = "Storage"
    const val STORAGE_DESC = "See what takes space and clean up"
    const val STORAGE_UNAVAILABLE = "Storage management isn't available in this build yet."
    const val TRUSTED_COMPUTERS_TITLE = "Trusted computers"
    const val TRUSTED_COMPUTERS_DESC = "Computers that open your files without asking"
    const val TRUSTED_COMPUTERS_UNAVAILABLE = "PC transfer isn't available in this build yet."
    const val SEND_FEEDBACK_TITLE = "Send feedback"
    const val SEND_FEEDBACK_DESC = "Ideas, problems, anything"
    const val SEND_FEEDBACK_UNAVAILABLE = "Sending feedback isn't available in this build yet."
    const val DELETE_ACCOUNT = "Delete account"
    const val DELETE_ACCOUNT_UNAVAILABLE = "Account deletion isn't available in this build. Sign out to remove the local session."
    const val LOG_OUT = "Log out"
    const val SIGN_IN = "Sign In"

    fun footerActionLabel(signedIn: Boolean): String = if (signedIn) LOG_OUT else SIGN_IN

    fun deleteAccountVisible(signedIn: Boolean): Boolean = signedIn

    fun trustedComputersSubtitle(configured: Boolean): String =
        if (configured) TRUSTED_COMPUTERS_DESC else TRUSTED_COMPUTERS_UNAVAILABLE

    val themeChoices: List<ThemeChoice> = listOf(
        ThemeChoice(
            id = "light",
            name = "Light",
            description = "Clean white interface",
            emoji = "☀️",
            swatches = listOf(0xFFF4F3EF, 0xFFFFFFFF, 0xFF43CC6D),
            darkMode = false,
            available = true,
        ),
        ThemeChoice(
            id = "dark",
            name = "Dark",
            description = "Easy on the eyes",
            emoji = "🌙",
            swatches = listOf(0xFF141414, 0xFF1C1C1C, 0xFF43CC6D),
            darkMode = true,
            available = true,
        ),
        ThemeChoice(
            id = "autumn",
            name = "Autumn",
            description = "Retro warm, earthy tones",
            emoji = "🍂",
            swatches = listOf(0xFF282828, 0xFFFE8019, 0xFFFABD2F),
            darkMode = null,
            available = false,
        ),
        ThemeChoice(
            id = "dracula",
            name = "Dracula",
            description = "Dark purple & violet tones",
            emoji = "🧛",
            swatches = listOf(0xFFBD93F9, 0xFF50FA7B, 0xFFFF79C6),
            darkMode = null,
            available = false,
            premium = true,
        ),
        ThemeChoice(
            id = "tokyo_night",
            name = "Tokyo Night",
            description = "Deep navy, electric blue",
            emoji = "🌃",
            swatches = listOf(0xFF1A1B26, 0xFF7AA2F7, 0xFFBB9AF7),
            darkMode = null,
            available = false,
            premium = true,
        ),
        ThemeChoice(
            id = "monokai",
            name = "Monokai",
            description = "Warm classic editor look",
            emoji = "🎨",
            swatches = listOf(0xFF272822, 0xFFA6E22E, 0xFFF92672),
            darkMode = null,
            available = false,
            premium = true,
        ),
        ThemeChoice(
            id = "rose_pine",
            name = "Rose Pine",
            description = "Deep plum with rose gold",
            emoji = "🌹",
            swatches = listOf(0xFF191724, 0xFFEB6F92, 0xFFC4A7E7),
            darkMode = null,
            available = false,
            premium = true,
        ),
    )

    val languageChoices: List<LanguageChoice> = listOf(
        LanguageChoice(id = "en", name = "English", nativeName = "English", flag = "🇬🇧"),
    )

    fun selectedTheme(darkMode: Boolean): ThemeChoice =
        themeChoices.first { it.available && it.darkMode == darkMode }

    fun isThemeSelected(choice: ThemeChoice, darkMode: Boolean): Boolean =
        choice.available && choice.darkMode == darkMode

    fun currentThemeName(darkMode: Boolean): String = if (darkMode) "Dark" else "Light"

    fun normalizeLanguage(language: String): String =
        languageChoices.firstOrNull { it.id.equals(language.trim(), ignoreCase = true) || it.name.equals(language.trim(), ignoreCase = true) }?.id ?: "en"

    fun currentLanguageName(language: String): String =
        languageChoices.firstOrNull { it.id == normalizeLanguage(language) }?.name ?: "English"

    fun identity(state: AuthState?): ProfileIdentity = when (state) {
        is AuthState.SignedIn -> {
            val email = state.session.user.email?.takeIf { it.isNotBlank() }
            val name = state.session.user.displayName?.takeIf { it.isNotBlank() }
            ProfileIdentity(
                title = email ?: name ?: "Signed in",
                subtitle = if (email != null && name != null) name else "Google account",
                provider = "Google via Supabase",
                signedIn = true,
            )
        }
        AuthState.SignedOut -> ProfileIdentity(
            title = "Not signed in",
            subtitle = "Local profile on this device",
            provider = "On-device (not signed in)",
            signedIn = false,
        )
        is AuthState.NotConfigured -> ProfileIdentity(
            title = "Not signed in",
            subtitle = "Account sign-in is not configured in this build",
            provider = "Not configured",
            signedIn = false,
        )
        is AuthState.Authorizing -> ProfileIdentity(
            title = "Signing in…",
            subtitle = "Finish Google sign-in in your browser",
            provider = "Google via Supabase",
            signedIn = false,
        )
        is AuthState.Error -> ProfileIdentity(
            title = "Sign-in error",
            subtitle = state.message,
            provider = "Unavailable",
            signedIn = false,
        )
        null -> ProfileIdentity(
            title = "Not signed in",
            subtitle = "Local profile on this device",
            provider = "On-device (not signed in)",
            signedIn = false,
        )
    }

    fun versionLabel(versionName: String, versionCode: Int): String =
        "MineHost v$versionName ($versionCode)"
}
