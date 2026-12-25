package com.example.server.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerPerformanceModeTest {

    @Test
    fun disabledModeReturnsUserFlagsUnchanged() {
        assertEquals(
            "-XX:+UseZGC",
            ServerPerformanceMode.effectiveJavaStartFlags(
                userFlags = "-XX:+UseZGC",
                memoryMb = 1024,
                performanceMode = false,
            ),
        )
        assertNull(
            ServerPerformanceMode.effectiveJavaStartFlags(
                userFlags = null,
                memoryMb = 1024,
                performanceMode = false,
            ),
        )
    }

    @Test
    fun enabledModePortsAnvilHeapAndG1Flags() {
        val flags = ServerPerformanceMode.effectiveJavaStartFlags(
            userFlags = null,
            memoryMb = 1024,
            performanceMode = true,
            thpSupported = false,
        )
        assertEquals(
            listOf(
                "-Xms512m",
                "-XX:MaxHeapFreeRatio=45",
                "-XX:MinHeapFreeRatio=30",
                "-XX:+UnlockExperimentalVMOptions",
                "-XX:+UseG1GC",
                "-XX:MaxGCPauseMillis=200",
                "-XX:G1NewSizePercent=30",
                "-XX:G1MaxNewSizePercent=40",
                "-XX:G1ReservePercent=10",
            ).joinToString(" "),
            flags,
        )
        assertFalse(flags!!.contains("UseTransparentHugePages"))
    }

    @Test
    fun xmsIsCappedAt512AndLowHeapDropsG1Preset() {
        val low = ServerPerformanceMode.effectiveJavaStartFlags(
            userFlags = null,
            memoryMb = 384,
            performanceMode = true,
            thpSupported = true,
        )!!
        assertTrue(low.startsWith("-Xms384m "))
        assertFalse(low.contains("-XX:+UseG1GC"))
        assertTrue(low.contains("-XX:+UseTransparentHugePages"))
    }

    @Test
    fun heapSizeThresholdsSelectReservePercentAndRegionSize() {
        val medium = ServerPerformanceMode.buildFlags(2048, false)
        assertTrue(medium.contains("-XX:G1ReservePercent=15"))
        assertTrue(medium.contains("-XX:G1HeapRegionSize=8M"))

        val large = ServerPerformanceMode.buildFlags(6144, false)
        assertTrue(large.contains("-XX:G1ReservePercent=20"))
        assertTrue(large.contains("-XX:G1HeapRegionSize=8M"))
        assertTrue(large.first() == "-Xms512m")

        val capped = ServerPerformanceMode.effectiveJavaStartFlags(
            userFlags = null,
            memoryMb = 8192,
            performanceMode = true,
            thpSupported = false,
        )!!
        assertTrue(capped.contains("-XX:G1ReservePercent=15"))
        assertTrue(capped.startsWith("-Xms512m "))
    }

    @Test
    fun transparentHugePagesFlagAddedOnlyWhenSupported() {
        val supported = ServerPerformanceMode.effectiveJavaStartFlags(
            userFlags = null,
            memoryMb = 1024,
            performanceMode = true,
            thpSupported = true,
        )!!
        assertTrue(supported.contains("-XX:+UseTransparentHugePages"))
    }

    @Test
    fun thpParserMatchesAnvilIndicator() {
        assertTrue(ServerPerformanceMode.thpSupported("always [always] within_shm"))
        assertTrue(ServerPerformanceMode.thpSupported("always [madvise] never"))
        assertFalse(ServerPerformanceMode.thpSupported("always [never] madvise"))
        assertFalse(ServerPerformanceMode.thpSupported(""))
    }

    @Test
    fun userOtherGcFlagSuppressesG1PresetButKeepsUserFlagsLast() {
        val flags = ServerPerformanceMode.effectiveJavaStartFlags(
            userFlags = "-XX:+UseZGC  -Xmx2G",
            memoryMb = 2048,
            performanceMode = true,
            thpSupported = true,
        )!!
        assertTrue(flags.startsWith("-Xms512m -XX:MaxHeapFreeRatio=45 -XX:MinHeapFreeRatio=30 -XX:+UnlockExperimentalVMOptions "))
        assertFalse(flags.contains("-XX:+UseG1GC"))
        assertFalse(flags.contains("G1NewSizePercent"))
        assertTrue(flags.contains("-XX:+UseTransparentHugePages"))
        assertTrue(flags.endsWith("-XX:+UseZGC -Xmx2G"))
    }

    @Test
    fun userG1FlagDoesNotSuppressG1Preset() {
        val flags = ServerPerformanceMode.effectiveJavaStartFlags(
            userFlags = "-XX:+UseG1GC",
            memoryMb = 1024,
            performanceMode = true,
            thpSupported = false,
        )!!
        assertEquals(2, Regex("-XX:\\+UseG1GC").findAll(flags).count())
    }
}
