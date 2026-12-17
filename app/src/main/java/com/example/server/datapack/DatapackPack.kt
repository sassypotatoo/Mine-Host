package com.example.server.datapack

import org.json.JSONObject

/**
 * The `pack.mcmeta` payload of a Minecraft datapack.
 *
 * Minecraft reads a single [packFormat] on older releases, and the inclusive
 * [minFormat]/[maxFormat] window on 1.20.5+ (pack format 41 and newer). Emitting
 * all three keeps one archive valid across both schemes instead of silently
 * failing as "incompatible" on a newer client.
 */
data class DatapackPackMeta(
    val packFormat: Int,
    val minFormat: Int,
    val maxFormat: Int,
    val description: String,
) {
    init {
        require(packFormat in 1..MAX_SUPPORTED_FORMAT) {
            "Datapack pack_format $packFormat is outside the supported 1..$MAX_SUPPORTED_FORMAT range"
        }
        require(minFormat in 1..MAX_SUPPORTED_FORMAT) {
            "Datapack min_format $minFormat is outside the supported range"
        }
        require(maxFormat in 1..MAX_SUPPORTED_FORMAT) {
            "Datapack max_format $maxFormat is outside the supported range"
        }
        require(minFormat <= packFormat && packFormat <= maxFormat) {
            "Datapack min_format/pack_format/max_format must be ordered: $minFormat <= $packFormat <= $maxFormat"
        }
    }

    /** Serialises exactly the object shape the vanilla datapack loader expects. */
    fun toJson(): String {
        val pack = JSONObject().apply {
            put("pack_format", packFormat)
            put("min_format", minFormat)
            put("max_format", maxFormat)
            put("description", description)
        }
        return JSONObject().apply { put("pack", pack) }.toString(2)
    }

    companion object {
        /**
         * Upper bound accepted by the newest release MineHost knows about. Kept as a hard
         * ceiling so a malformed or future version string cannot produce an unusable pack.
         */
        const val MAX_SUPPORTED_FORMAT = 9999

        /**
         * pack format for Minecraft 1.20.5+ / 1.21 era worlds, matching Anvil MC's own
         * AnvilWelcome pack so a vanilla client on a current release accepts it.
         */
        const val FORMAT_1_20_5 = 80
    }
}

/**
 * One installed datapack archive, as presented by the browse/install UI.
 * [fileName] is the on-disk zip name inside the world's `datapacks` folder.
 */
data class DatapackEntry(
    val fileName: String,
    val sizeBytes: Long,
    val enabled: Boolean,
    val lastModified: Long,
) {
    /** User-facing name without the extension, the disabled suffix, and the MineHost brand prefix. */
    val displayName: String
        get() {
            var base = fileName
            if (base.endsWith(Datapacks.DISABLED_SUFFIX, ignoreCase = true)) {
                base = base.removeSuffix(Datapacks.DISABLED_SUFFIX, ignoreCase = true)
            }
            if (base.endsWith(Datapacks.ZIP_SUFFIX, ignoreCase = true)) {
                base = base.removeSuffix(Datapacks.ZIP_SUFFIX, ignoreCase = true)
            }
            base = base.removeSuffix(".")
            return base.removePrefix("MineHost")
        }
}

/** Naming and defaults shared by the installer, the wizard and the tests. */
object Datapacks {
    /** Folder relative to the world directory that Minecraft loads datapacks from. */
    const val DIRECTORY_NAME = "datapacks"

    const val ZIP_SUFFIX = ".zip"
    const val DISABLED_SUFFIX = ".disabled"

    /**
     * Name of the welcome pack MineHost writes on create, mirroring Anvil MC's
     * `AnvilWelcome.zip`. Same content contract in the gap matrix: a `pack.mcmeta`
     * with pack_format 80/min80/max9999 plus a first-join dialog function.
     */
    const val WELCOME_PACK_FILE_NAME = "MineHostWelcome.zip"

    const val WELCOME_PACK_DESCRIPTION = "MineHost First-Join Dialog"

    /** The metadata written into [WELCOME_PACK_FILE_NAME]. */
    fun welcomePackMeta(packFormat: Int = DatapackPackMeta.FORMAT_1_20_5): DatapackPackMeta =
        DatapackPackMeta(
            packFormat = packFormat,
            minFormat = packFormat,
            maxFormat = DatapackPackMeta.MAX_SUPPORTED_FORMAT,
            description = WELCOME_PACK_DESCRIPTION,
        )

    /** True when [fileName] looks like a datapack archive this app can manage. */
    fun isManagedFileName(fileName: String): Boolean =
        fileName.endsWith(ZIP_SUFFIX, ignoreCase = true) ||
            fileName.endsWith(DISABLED_SUFFIX, ignoreCase = true)
}