package com.example.data

/**
 * Anvil `SetupIconStack` parity: selectable server icon presets rendered deterministically
 * from the profile's `iconStyle` + `iconSeed`, so a preset looks identical on every screen
 * and survives the profile JSON round-trip.
 */
enum class ServerIconGlyph {
    STAR,
    FLASH,
    GLOBE,
    SHIELD,
    FLAME,
    HOME,
    BUILD,
    HEART,
}

data class ServerIconPreset(
    val index: Int,
    val label: String,
    val paletteIndex: Int,
    val glyph: ServerIconGlyph,
)

object ServerIconPresets {
    const val STYLE_INITIALS = "initials"
    const val STYLE_LANDSCAPE = "landscape"
    const val STYLE_YOUR_IMAGE = "your_image"
    const val STYLE_PRESET = "preset"

    val all: List<ServerIconPreset> = listOf(
        ServerIconPreset(0, "Star", 0, ServerIconGlyph.STAR),
        ServerIconPreset(1, "Spark", 2, ServerIconGlyph.FLASH),
        ServerIconPreset(2, "Globe", 4, ServerIconGlyph.GLOBE),
        ServerIconPreset(3, "Shield", 1, ServerIconGlyph.SHIELD),
        ServerIconPreset(4, "Flame", 2, ServerIconGlyph.FLAME),
        ServerIconPreset(5, "Home", 1, ServerIconGlyph.HOME),
        ServerIconPreset(6, "Builder", 3, ServerIconGlyph.BUILD),
        ServerIconPreset(7, "Heart", 3, ServerIconGlyph.HEART),
    )

    /** Resolves [index] (wrapping negatives/large values) to a stable preset. */
    fun forIndex(index: Int?): ServerIconPreset {
        val safe = index ?: 0
        return all[ServerIconSeed.paletteIndex(safe, all.size)]
    }

    /** True when a stored icon style renders a custom uploaded/cropped image. */
    fun isImageStyle(style: String?): Boolean = style == STYLE_YOUR_IMAGE
}
