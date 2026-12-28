package com.example.changelog

import com.example.auth.BackendFeatureUnavailableException

/**
 * Changelog contract recovered from sheet_changelog.xml, item_changelog_*.xml,
 * X1/N.smali, X1/i.smali, X1/h.smali, X1/f.smali and X1/g.smali.
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC loads a per-version changelog document from a remote Firestore
 * `changelogs` collection and shows it once after an update. MineHost has no
 * changelog backend yet, so [UnavailableChangelogProvider] fails honestly and no
 * sheet is auto-shown. A future real provider can be bound through BackendRegistry
 * without changing the recreated sheet.
 */
enum class ChangelogTag(val key: String) {
    NEW("new"),
    IMPROVED("improved"),
    FIXED("fixed"),
}

data class ChangelogItem(
    val text: String,
    val tag: ChangelogTag,
    val detail: String? = null,
)

data class ChangelogTranslation(
    val title: String? = null,
    val itemTexts: List<String?> = emptyList(),
    val itemDetails: List<String?> = emptyList(),
)

data class ChangelogEntry(
    val versionCode: Int,
    val versionName: String,
    val title: String? = null,
    val items: List<ChangelogItem> = emptyList(),
    val translations: Map<String, ChangelogTranslation> = emptyMap(),
)

interface ChangelogProvider {
    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why changelogs are unavailable, or null when configured. */
    val unavailableReason: String?

    /**
     * Fetches the changelog for [versionCode]. A successful null means the backend has no
     * changelog for this version; failure means the backend could not be reached.
     */
    suspend fun fetch(versionCode: Int): Result<ChangelogEntry?>
}

object UnavailableChangelogProvider : ChangelogProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Changelog feed isn't connected in this build yet. It needs a MineHost changelog backend."

    override suspend fun fetch(versionCode: Int): Result<ChangelogEntry?> =
        Result.failure(BackendFeatureUnavailableException(unavailableReason))
}
