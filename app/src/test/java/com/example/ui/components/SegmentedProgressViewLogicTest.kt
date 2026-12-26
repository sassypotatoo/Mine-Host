package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentedProgressViewLogicTest {

    private fun band(state: SegmentBandState, label: String = "item") = SegmentBand(label, state)

    @Test
    fun currentStepPrefersActiveSegment() {
        val bands = listOf(
            band(SegmentBandState.COMPLETE),
            band(SegmentBandState.ACTIVE),
            band(SegmentBandState.FAILED),
        )
        assertEquals(1, SegmentedProgressLogic.currentStep(bands))
        assertTrue(SegmentedProgressLogic.isStalled(bands))
    }

    @Test
    fun currentStepReportsFailedStepWhenNoActiveSegment() {
        val bands = listOf(
            band(SegmentBandState.COMPLETE),
            band(SegmentBandState.FAILED),
            band(SegmentBandState.PENDING),
        )
        assertEquals(1, SegmentedProgressLogic.currentStep(bands))
    }

    @Test
    fun currentStepFallsBackToLastCompleteOrZero() {
        val empty = emptyList<SegmentBand>()
        assertEquals(0, SegmentedProgressLogic.currentStep(empty))
        assertFalse(SegmentedProgressLogic.isStalled(empty))
        assertEquals(0f, SegmentedProgressLogic.completedFraction(empty), 0.0001f)

        val bands = listOf(
            band(SegmentBandState.COMPLETE),
            band(SegmentBandState.COMPLETE),
            band(SegmentBandState.PENDING),
        )
        assertEquals(1, SegmentedProgressLogic.currentStep(bands))
        assertFalse(SegmentedProgressLogic.isStalled(bands))
        assertEquals(2f / 3f, SegmentedProgressLogic.completedFraction(bands), 0.0001f)
    }
}
