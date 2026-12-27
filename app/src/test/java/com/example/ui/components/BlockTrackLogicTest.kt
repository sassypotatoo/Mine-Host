package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockTrackLogicTest {

    @Test
    fun densitySizesMatchRecoveredMinimums() {
        assertEquals(3, BlockTrackLogic.cellPx(0.5f))
        assertEquals(5, BlockTrackLogic.cellPx(1f))
        assertEquals(2, BlockTrackLogic.gapPx(0.5f))
        assertEquals(3, BlockTrackLogic.gapPx(1f))
        assertEquals(16, BlockTrackLogic.iconPx(1f))
        assertEquals(32, BlockTrackLogic.iconPx(2f))
    }

    @Test
    fun geometryCentersCellsBetweenInsetIcons() {
        // density 1: inset 8, icon 16 -> available 300-48=252; cell 5, gap 3 -> (252+3)/8=31
        val geometry = BlockTrackLogic.geometry(300, 1f)
        assertEquals(31, geometry.cellCount)
        assertEquals(252, geometry.trackWidth)
        // used = 31*5 + 30*3 = 245; extra = (252-245)/2 = 3; startX = 8+16+3 = 27
        assertEquals(27, geometry.startX)
        assertEquals(0, BlockTrackLogic.geometry(48, 1f).cellCount)
        assertEquals(0, BlockTrackLogic.geometry(20, 1f).cellCount)
    }

    @Test
    fun pulseIsZeroOutsideWindowAndPeaksAtPhase() {
        assertEquals(0f, BlockTrackLogic.pulse(0f, 1f), 0.0001f)
        assertEquals(1f, BlockTrackLogic.pulse(3f, 3f), 0.0001f)
        assertEquals(0f, BlockTrackLogic.pulse(8f, 3f), 0.0001f)
        val mid = BlockTrackLogic.pulse(5.5f, 3f)
        assertTrue(mid > 0f && mid < 1f)
        assertEquals(
            BlockTrackLogic.pulse(2f, 2f),
            BlockTrackLogic.pulse(12f, 12f),
            0.0001f,
        )
    }

    @Test
    fun animationTimingUsesRecoveredSpeedAndStaticPhase() {
        assertEquals(24f, BlockTrackLogic.staticPhase(40), 0.0001f)
        assertEquals(1500L, BlockTrackLogic.cycleDurationMs(22))
        assertEquals(0f, BlockTrackLogic.phaseAt(0L, 22), 0.0001f)
        // 22 cells/sec after 500ms is 11 cells on a 33-cell cycle.
        assertEquals(11f, BlockTrackLogic.phaseAt(500L, 22), 0.0001f)
        // g(): (22+5)/22 s = 1227ms with a measured width, 1700ms otherwise.
        assertEquals(1227L, BlockTrackLogic.remainingMs(0L, 22, hasWidth = true))
        assertEquals(1700L, BlockTrackLogic.remainingMs(0L, 22, hasWidth = false))
        assertEquals(0L, BlockTrackLogic.remainingMs(2000L, 22, hasWidth = false))
    }

    @Test
    fun alphaAndArgbBlendMatchRecoveredHelpers() {
        assertEquals(0x2822CC6D, BlockTrackLogic.withAlpha(0xFF22CC6D.toInt(), 40))
        assertEquals(0xFF22CC6D.toInt(), BlockTrackLogic.withAlpha(0x0022CC6D, 255))

        // Truncating channel lerp, matching J/a.b float-to-int conversion.
        assertEquals(0xFF22CC6D.toInt(), BlockTrackLogic.blendArgb(0f, 0xFF22CC6D.toInt(), 0xFFFFFFFF.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), BlockTrackLogic.blendArgb(1f, 0xFF22CC6D.toInt(), 0xFFFFFFFF.toInt()))
        assertEquals(
            BlockTrackLogic.blendArgb(0.45f, 0xFF22CC6D.toInt(), 0xFFFFFFFF.toInt()),
            BlockTrackLogic.accentWhite(0xFF22CC6D.toInt()),
        )
    }

    @Test
    fun cellTargetAndBarColorsFollowRecoveredThresholds() {
        val accent = 0xFF22CC6D.toInt()
        val secondary = 0xFF5C5B57.toInt()
        val accentWhite = BlockTrackLogic.accentWhite(accent)
        val base = BlockTrackLogic.baseCellColor(accent)
        assertEquals(BlockTrackLogic.withAlpha(accent, 40), base)
        assertEquals(base, BlockTrackLogic.cellColor(0f, base, accent, accentWhite))
        assertEquals(base, BlockTrackLogic.cellColor(-0.2f, base, accent, accentWhite))
        assertEquals(accent, BlockTrackLogic.cellColor(0.75f, base, accent, accentWhite))
        assertEquals(
            BlockTrackLogic.blendArgb(0.6f, accent, accentWhite),
            BlockTrackLogic.cellColor(1f, base, accent, accentWhite),
        )
        assertEquals(secondary, BlockTrackLogic.targetTint(0f, secondary, accent))
        assertEquals(accent, BlockTrackLogic.targetTint(1f, secondary, accent))

        assertNull(BlockTrackLogic.barColor(0.35f, accentWhite))
        assertEquals(
            BlockTrackLogic.withAlpha(accentWhite, 127),
            BlockTrackLogic.barColor(0.5f, accentWhite),
        )
        assertEquals(150, BlockTrackLogic.targetGlowAlpha(1f))
        assertEquals(90, BlockTrackLogic.cellGlowAlpha(1f))
    }
}
