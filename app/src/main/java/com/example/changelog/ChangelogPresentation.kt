package com.example.changelog

import java.util.Locale

data class ChangelogRow(
    val text: String,
    val detail: String?,
)

data class ChangelogSection(
    val tag: ChangelogTag,
    val label: String,
    val rows: List<ChangelogRow>,
)

data class ResolvedChangelog(
    val versionName: String,
    val title: String,
    val sections: List<ChangelogSection>,
)

/** Pure recovered copy/order/localization for sheet_changelog.xml. */
object ChangelogPresentation {
    const val TITLE = "What's new"
    const val GOT_IT = "Got it"
    const val FEEDBACK_LINK = "Got an idea? Send feedback"
    const val VERSION_TAG_FORMAT = "v%1\$s"
    const val TAG_NEW = "New"
    const val TAG_IMPROVED = "Improved"
    const val TAG_FIXED = "Fixed"

    const val PREFS = "changelog_prefs"
    const val LAST_SEEN_KEY = "last_changelog_version_code"

    /** Recovered section order: NEW, IMPROVED, FIXED (enum ordinal order). */
    val tagOrder: List<ChangelogTag> = ChangelogTag.entries

    fun tagLabel(tag: ChangelogTag): String = when (tag) {
        ChangelogTag.NEW -> TAG_NEW
        ChangelogTag.IMPROVED -> TAG_IMPROVED
        ChangelogTag.FIXED -> TAG_FIXED
    }

    fun versionTag(versionName: String): String =
        VERSION_TAG_FORMAT.format(Locale.ROOT, versionName)

    /**
     * Recovered language resolution: legacy locale codes are normalized and Tagalog maps
     * to the Filipino translation key.
     */
    fun resolveLanguage(tag: String?): String? {
        val language = tag
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.substringBefore('-')
            ?.substringBefore('_')
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return when (language) {
            "ji" -> "yi"
            "iw" -> "he"
            "in" -> "id"
            "tl" -> "fil"
            else -> language
        }
    }

    fun translationFor(entry: ChangelogEntry, languageTag: String?): ChangelogTranslation? {
        val language = resolveLanguage(languageTag) ?: return null
        return entry.translations[language]
            ?: if (language == "fil") entry.translations["tl"] else null
    }

    fun resolve(entry: ChangelogEntry, languageTag: String?): ResolvedChangelog {
        val translation = translationFor(entry, languageTag)
        val title = translation?.title?.takeIf { it.isNotBlank() }
            ?: entry.title?.takeIf { it.isNotBlank() }
            ?: TITLE
        val localizedItems = entry.items.mapIndexedNotNull { index, item ->
            val text = translation?.itemTexts?.getOrNull(index)?.takeIf { it.isNotBlank() }
                ?: item.text.takeIf { it.isNotBlank() }
                ?: return@mapIndexedNotNull null
            val detail = translation?.itemDetails?.getOrNull(index)?.takeIf { it.isNotBlank() }
                ?: item.detail?.takeIf { it.isNotBlank() }
            ChangelogItem(text = text, tag = item.tag, detail = detail)
        }
        val sections = tagOrder.mapNotNull { tag ->
            val rows = localizedItems
                .filter { it.tag == tag }
                .map { ChangelogRow(text = it.text, detail = it.detail) }
            if (rows.isEmpty()) null else ChangelogSection(tag, tagLabel(tag), rows)
        }
        return ResolvedChangelog(
            versionName = entry.versionName,
            title = title,
            sections = sections,
        )
    }

    /** Show once after update: only when this version is newer than the last accepted one. */
    fun shouldShow(entry: ChangelogEntry?, lastSeenVersionCode: Int): Boolean =
        entry != null &&
            entry.versionCode > lastSeenVersionCode &&
            entry.items.any { it.text.isNotBlank() }

    fun nextLastSeen(currentLastSeen: Int, entry: ChangelogEntry): Int =
        maxOf(currentLastSeen, entry.versionCode)
}
