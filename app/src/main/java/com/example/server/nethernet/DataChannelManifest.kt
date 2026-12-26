package com.example.server.nethernet

data class DataChannelMethodRequirement(
    val className: String,
    val name: String,
    val descriptor: String,
    val isStatic: Boolean,
)

data class DataChannelNativeRequirement(
    val className: String,
    val name: String,
    val descriptor: String,
)

/**
 * Parsed form of Anvil's generated `assets/nethernet/<iface>.manifest` files.
 *
 * The manifests are the authoritative JNI interface of each shipped
 * `libdatachannel-java-<iface>.so` build: the server/plugin JAR is inspected to find
 * which shipped native library matches the `tel.schich.libdatachannel` classes it
 * bundles.
 */
data class DataChannelManifest(
    val iface: String,
    val built: String?,
    val sourceRevision: String?,
    val classes: Set<String>,
    val methods: List<DataChannelMethodRequirement>,
    val natives: List<DataChannelNativeRequirement>,
    val exports: List<String>,
)

object DataChannelManifestParser {
    fun parse(text: String): DataChannelManifest? {
        var iface: String? = null
        var built: String? = null
        var revision: String? = null
        val classes = linkedSetOf<String>()
        val methods = mutableListOf<DataChannelMethodRequirement>()
        val natives = mutableListOf<DataChannelNativeRequirement>()
        val exports = mutableListOf<String>()

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "iface" -> {
                    if (parts.size != 2) return null
                    iface = parts[1]
                }
                "built" -> {
                    if (parts.size != 2) return null
                    built = parts[1]
                }
                "source-revision" -> {
                    if (parts.size != 2) return null
                    revision = parts[1]
                }
                "class" -> {
                    if (parts.size != 2) return null
                    classes += parts[1]
                }
                "method" -> {
                    if (parts.size != 5) return null
                    val isStatic = when (parts[4]) {
                        "static" -> true
                        "instance" -> false
                        else -> return null
                    }
                    methods += DataChannelMethodRequirement(
                        className = parts[1],
                        name = parts[2],
                        descriptor = parts[3],
                        isStatic = isStatic,
                    )
                }
                "native" -> {
                    if (parts.size != 4) return null
                    natives += DataChannelNativeRequirement(
                        className = parts[1],
                        name = parts[2],
                        descriptor = parts[3],
                    )
                }
                "export" -> {
                    if (parts.size != 2) return null
                    exports += parts[1]
                }
                else -> return null
            }
        }
        val parsedIface = iface?.takeIf { it.isNotBlank() } ?: return null
        if (classes.isEmpty()) return null
        return DataChannelManifest(
            iface = parsedIface,
            built = built,
            sourceRevision = revision,
            classes = classes,
            methods = methods,
            natives = natives,
            exports = exports,
        )
    }
}
