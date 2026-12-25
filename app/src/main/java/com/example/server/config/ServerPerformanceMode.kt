package com.example.server.config

import java.io.File

/**
 * Faithful port of Anvil's `performanceMode` launch behavior (F30, `Y1/i`, `JarServerService`,
 * `G1/c.a`).
 *
 * Anvil applies the performance preset only when the profile's `performanceMode` flag is true,
 * on Java (`JarServerService`) servers. Compared with the normal preset, it changes:
 *  - initial heap to `-Xms(min(memoryMb, 512))m`
 *  - `-XX:MaxHeapFreeRatio=45` / `-XX:MinHeapFreeRatio=30`
 *  - G1 sizing `-XX:G1NewSizePercent=30`, `-XX:G1MaxNewSizePercent=40`, `-XX:G1ReservePercent`
 *    (10/15/20 for <2048/>=2048/>=6144 MB) and `-XX:G1HeapRegionSize=8M` at >=2048 MB
 *  - `-XX:+UseTransparentHugePages` when the device reports THP support, independent of G1 suppression
 *  - big-core CPU affinity through the native launcher
 *
 * Honest deviations:
 *  - MineHost's native JVM launcher exposes no CPU-affinity API, so the big-core affinity step
 *    is not applied.
 *  - MineHost's base launch picks SerialGC below 512 MB; to avoid conflicting duplicate GC
 *    selections the G1 preset is only appended where MineHost already selected G1 (>=512 MB),
 *    or when the user did not select another collector. The heap/ratio/THP part still applies.
 *  - The preset is passed through the existing supported `javaStartFlags` launch-override path
 *    (`EngineServerConfig`), leaving the protected engine launch code untouched.
 */
object ServerPerformanceMode {

    internal const val THP_ENABLED_PATH = "/sys/kernel/mm/transparent_hugepage/enabled"

    /** Anvil `G1/c.<clinit>`: GC flags whose user selection suppresses the G1 preset. */
    private val GC_FLAGS = listOf(
        "UseG1GC",
        "UseZGC",
        "UseShenandoahGC",
        "UseSerialGC",
        "UseParallelGC",
        "UseEpsilonGC",
    )

    /** MineHost base launch selects G1 at this heap size; below it, SerialGC is used. */
    internal const val BASE_G1_MIN_HEAP_MB = 512

    internal fun buildFlags(
        memoryMb: Int,
        thpSupported: Boolean,
        includeG1: Boolean = true,
    ): List<String> {
        val heapMb = memoryMb.coerceAtLeast(0)
        val flags = mutableListOf<String>()
        flags += "-Xms${minOf(heapMb, 512)}m"
        flags += "-XX:MaxHeapFreeRatio=45"
        flags += "-XX:MinHeapFreeRatio=30"
        flags += "-XX:+UnlockExperimentalVMOptions"
        if (includeG1) {
            flags += "-XX:+UseG1GC"
            flags += "-XX:MaxGCPauseMillis=200"
            flags += "-XX:G1NewSizePercent=30"
            flags += "-XX:G1MaxNewSizePercent=40"
            val reserve = when {
                heapMb >= 6144 -> 20
                heapMb >= 2048 -> 15
                else -> 10
            }
            flags += "-XX:G1ReservePercent=$reserve"
            if (heapMb >= 2048) flags += "-XX:G1HeapRegionSize=8M"
        }
        // Anvil adds THP for performance mode regardless of GC suppression (G1/c.a).
        if (thpSupported) flags += "-XX:+UseTransparentHugePages"
        return flags
    }

    internal fun thpSupported(content: String): Boolean =
        content.contains("[always]") || content.contains("[madvise]")

    /** Reads the kernel THP indicator; unreadable on most Android devices -> false. */
    fun thpSupported(): Boolean = thpSupportedOrNull() ?: false

    internal fun thpSupportedOrNull(): Boolean? = runCatching {
        thpSupported(File(THP_ENABLED_PATH).readText())
    }.getOrNull()

    internal fun userSelectedOtherGc(userTokens: List<String>): Boolean =
        userTokens.any { token ->
            token.startsWith("-XX:+") &&
                token.removePrefix("-XX:+") in GC_FLAGS &&
                token != "-XX:+UseG1GC"
        }

    internal fun tokenize(flags: String?): List<String> =
        flags?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty()

    /**
     * Builds effective `javaStartFlags` for launch.
     *
     * Preset flags come first and the profile's user flags last, matching Anvil's ordering
     * (`G1/c.a` appends extra/user flags after its preset). Returns [userFlags] unchanged when
     * [performanceMode] is false.
     */
    fun effectiveJavaStartFlags(
        userFlags: String?,
        memoryMb: Int,
        performanceMode: Boolean,
        thpSupported: Boolean = thpSupported(),
    ): String? {
        if (!performanceMode) return userFlags
        val userTokens = tokenize(userFlags)
        val clampedMemoryMb = memoryMb.coerceIn(384, 4096)
        val includeG1 = !userSelectedOtherGc(userTokens) && clampedMemoryMb >= BASE_G1_MIN_HEAP_MB
        val preset = buildFlags(clampedMemoryMb, thpSupported, includeG1)
        return (preset + userTokens).joinToString(" ")
    }
}
