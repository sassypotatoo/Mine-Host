package com.example.server.nethernet

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.io.File
import java.util.zip.ZipFile

/**
 * F73 — NetherNet / libdatachannel support (Anvil B-004/B-005, S3/f.n, H/e.N, I1/I, JarServerService.a).
 *
 * MineHost ships Anvil's four arm64 `libdatachannel-java-<iface>.so` variants plus their
 * JNI interface manifests and license. At launch, the Geyser plugin/mod JAR is inspected
 * to find which shipped interface matches the `tel.schich.libdatachannel` classes it
 * bundles, and the matching native library path + Geyser transport system properties are
 * passed to the server JVM.
 */
object NetherNetSupport {
    private const val TAG = "NetherNet"
    private const val LIB_PREFIX = "libdatachannel-java-"
    private const val LIB_SUFFIX = ".so"
    private const val NATIVES_DIR = "natives"
    private const val MANIFEST_ASSET_DIR = "nethernet"

    enum class Transport {
        NETHERNET,
        RAKNET,
    }

    data class Resolution(
        val transport: Transport,
        val compatibleIface: String?,
        val libraryPath: File?,
        val warning: String?,
    )

    fun manifestsFromTexts(texts: List<String>): List<DataChannelManifest> =
        texts.mapNotNull(DataChannelManifestParser::parse)

    fun loadManifests(context: Context): List<DataChannelManifest> {
        return try {
            val names = context.assets.list(MANIFEST_ASSET_DIR)
                .orEmpty()
                .filter { it.endsWith(".manifest") }
                .sorted()
            names.mapNotNull { name ->
                runCatching {
                    context.assets.open("$MANIFEST_ASSET_DIR/$name").bufferedReader().use { reader ->
                        DataChannelManifestParser.parse(reader.readText())
                    }
                }.getOrNull()
            }
        } catch (error: Exception) {
            Log.w(TAG, "Could not read shipped interface manifests: ${error.message}")
            emptyList()
        }
    }

    fun matches(manifest: DataChannelManifest, facts: JarInterfaceFacts): Boolean {
        if (manifest.classes.any { it !in facts.presentClasses }) return false
        if (manifest.natives.isEmpty()) return false

        for (requirement in manifest.methods) {
            val found = if (requirement.className == "*") {
                facts.declaredMethods.values.any { list ->
                    list.any {
                        it.name == requirement.name &&
                            it.descriptor == requirement.descriptor &&
                            it.isStatic == requirement.isStatic
                    }
                }
            } else {
                facts.declaredMethods[requirement.className]?.any {
                    it.name == requirement.name &&
                        it.descriptor == requirement.descriptor &&
                        it.isStatic == requirement.isStatic
                } == true
            }
            if (!found) return false
        }

        for (requirement in manifest.natives) {
            val methods = facts.declaredMethods[requirement.className] ?: return false
            val found = methods.any {
                it.name == requirement.name &&
                    it.descriptor == requirement.descriptor &&
                    it.isNative
            }
            if (!found) return false
        }
        return true
    }

    fun compatibleManifest(
        facts: JarInterfaceFacts,
        manifests: List<DataChannelManifest>,
    ): DataChannelManifest? = manifests.firstOrNull { matches(it, facts) }

    fun nativeLibraryName(iface: String): String = "$LIB_PREFIX$iface$LIB_SUFFIX"

    fun locateNativeLibrary(context: Context, iface: String, abi: String = defaultAbi()): File? {
        val name = nativeLibraryName(iface)
        val info = context.applicationInfo
        val nativeDir = info.nativeLibraryDir
        if (!nativeDir.isNullOrBlank()) {
            val direct = File(nativeDir, name)
            if (direct.isFile && direct.length() > 0L) return direct
        }

        val nativesRoot = File(context.filesDir, NATIVES_DIR)
        val versionDir = File(nativesRoot, BuildConfig.VERSION_CODE.toString())
        val cached = File(versionDir, name)
        if (cached.isFile && cached.length() > 0L) return cached

        runCatching {
            nativesRoot.listFiles()
                ?.filter { it.isDirectory && it != versionDir }
                ?.forEach { it.deleteRecursively() }
        }

        val sources = buildList {
            info.sourceDir?.takeIf { it.isNotBlank() }?.let { add(it) }
            info.splitSourceDirs?.filter { it.isNotBlank() }?.let { addAll(it) }
        }
        val entryName = "lib/$abi/$name"
        for (source in sources) {
            try {
                ZipFile(source).use { zip ->
                    val entry = zip.getEntry(entryName) ?: return@use
                    versionDir.mkdirs()
                    val part = File(versionDir, "$name.part")
                    zip.getInputStream(entry).use { input ->
                        part.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (part.length() > 0L) {
                        if (cached.exists()) cached.delete()
                        if (part.renameTo(cached)) return cached
                    }
                    part.delete()
                }
            } catch (error: Exception) {
                Log.w(TAG, "Could not extract $entryName from $source: ${error.message}")
            }
        }
        return null
    }

    fun resolve(
        context: Context,
        candidateJar: File?,
        manifests: List<DataChannelManifest> = loadManifests(context),
        transportPreference: String? = "auto",
        abi: String = defaultAbi(),
    ): Resolution {
        val preference = transportPreference?.trim()?.lowercase().orEmpty()
        if (preference == "raknet") {
            return Resolution(Transport.RAKNET, null, null, null)
        }
        if (candidateJar == null || !candidateJar.isFile) {
            return Resolution(
                Transport.RAKNET,
                null,
                null,
                "No Geyser/server JAR found to inspect for libdatachannel",
            )
        }
        val facts = try {
            ClassFileInterfaceReader.readJar(candidateJar)
        } catch (error: Exception) {
            return Resolution(
                Transport.RAKNET,
                null,
                null,
                "Could not inspect ${candidateJar.name}: ${error.message}",
            )
        }
        if (facts.declaredMethods.isEmpty()) {
            return Resolution(
                Transport.RAKNET,
                null,
                null,
                "no libdatachannel classes in ${candidateJar.name}",
            )
        }
        val manifest = compatibleManifest(facts, manifests)
        if (manifest == null) {
            return Resolution(
                Transport.RAKNET,
                null,
                null,
                "no shipped libdatachannel fits ${candidateJar.name}",
            )
        }
        val library = locateNativeLibrary(context, manifest.iface, abi)
        if (library == null) {
            return Resolution(
                Transport.RAKNET,
                manifest.iface,
                null,
                "libdatachannel-java-${manifest.iface}.so is missing from the APK",
            )
        }
        return Resolution(Transport.NETHERNET, manifest.iface, library, null)
    }

    /**
     * Anvil `JarServerService.a()`: always passes the libc + native-library path, and
     * enables NetherNet only when a compatible native library is actually available.
     */
    fun buildJvmArguments(
        resolution: Resolution,
        nonePath: String,
        geyserUdpPort: Int = 19132,
        advertiseAddresses: String? = null,
    ): List<String> {
        val arguments = mutableListOf<String>()
        arguments += "-Dlibdatachannel.libc=glibc"
        arguments += "-Dlibdatachannel.native.datachannel-java.path=" +
            (resolution.libraryPath?.absolutePath ?: nonePath)
        if (resolution.transport == Transport.NETHERNET && resolution.libraryPath != null) {
            arguments += "-DgeyserTransport=nethernet"
            arguments += "-DgeyserUdpPort=$geyserUdpPort"
            if (!advertiseAddresses.isNullOrBlank()) {
                arguments += "-DgeyserAdvertiseAddresses=$advertiseAddresses"
            }
        } else {
            arguments += "-DgeyserTransport=raknet"
        }
        return arguments
    }

    fun defaultAbi(): String =
        runCatching { Build.SUPPORTED_ABIS?.firstOrNull() }.getOrNull() ?: "arm64-v8a"
}
