package com.example.ui.screens.transfer

import com.example.transfer.PhoneTransferReceiveState
import com.example.transfer.PhoneTransferSendState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneTransferPresentationTest {

    @Test
    fun sendStatesMapToRecoveredPhasesAndHonestCopy() {
        val searching = PhoneTransferPresentation.forSend(PhoneTransferSendState.Idle)
        assertEquals(TransferRole.SEND, searching.role)
        assertEquals(TransferPhase.SEARCHING, searching.phase)
        assertEquals("Looking for the other phone", searching.title)
        assertEquals(2, searching.steps.size)
        assertEquals(TransferAction.CANCEL_SEND, searching.secondaryAction)

        val waiting = PhoneTransferPresentation.forSend(
            PhoneTransferSendState.Waiting("Survival", "Pixel", "123456"),
        )
        assertEquals(TransferPhase.PAIRING, waiting.phase)
        assertEquals(TransferAnimMode.PAIRING, waiting.animMode)
        assertEquals("123456", waiting.pairingCode)
        assertEquals("Waiting for the other phone", waiting.title)

        val sending = PhoneTransferPresentation.forSend(
            PhoneTransferSendState.Sending("Survival", 512L, 1024L),
        )
        assertEquals(TransferPhase.MOVING, sending.phase)
        assertTrue(sending.progressActive)
        assertEquals("Sending Survival", sending.title)

        val completedWithPeer = PhoneTransferPresentation.forSend(
            PhoneTransferSendState.Completed("Survival"),
            peerName = "Small Phone",
        )
        assertEquals("Survival is on Small Phone", completedWithPeer.title)
        assertEquals(TransferAction.DONE, completedWithPeer.primaryAction)
        assertEquals(TransferAction.REMOVE_LOCAL, completedWithPeer.dangerAction)
        assertFalse(completedWithPeer.showConfetti)

        val completedWithoutPeer = PhoneTransferPresentation.forSend(
            PhoneTransferSendState.Completed("Survival"),
        )
        assertEquals("Survival was sent", completedWithoutPeer.title)
        assertTrue(completedWithoutPeer.body.contains("other phone"))

        val failed = PhoneTransferPresentation.forSend(
            PhoneTransferSendState.Failed("Connection refused"),
        )
        assertEquals(TransferPhase.FAILED, failed.phase)
        assertEquals("Transfer stopped", failed.title)
        assertEquals("Connection refused", failed.body)
        assertEquals(TransferAction.RETRY_SEND, failed.primaryAction)
        assertEquals(TransferAction.CLOSE, failed.secondaryAction)
    }

    @Test
    fun receiveStatesMapToRealDiscoveryAndNoFabricatedMissingFiles() {
        val empty = PhoneTransferPresentation.forReceive(PhoneTransferReceiveState.Discovering)
        assertEquals("Ready to receive", empty.title)
        assertFalse(empty.showPeers)
        assertEquals(2, empty.steps.size)
        assertFalse(empty.showConfetti)

        val one = PhoneTransferPresentation.forReceive(
            PhoneTransferReceiveState.Discovering,
            listOf("Pixel 8"),
        )
        assertEquals("Found Pixel 8", one.title)
        assertTrue(one.showPeers)
        assertTrue(one.steps.isEmpty())

        val many = PhoneTransferPresentation.forReceive(
            PhoneTransferReceiveState.Discovering,
            listOf("Pixel 8", "Galaxy S24"),
        )
        assertEquals("Choose a phone", many.title)

        val importing = PhoneTransferPresentation.forReceive(
            PhoneTransferReceiveState.Importing("Survival"),
        )
        assertEquals("Setting up Survival", importing.title)
        assertTrue(importing.progressActive)

        val completed = PhoneTransferPresentation.forReceive(
            PhoneTransferReceiveState.Completed("Survival", "profile-1"),
        )
        assertEquals("Survival has arrived", completed.title)
        assertTrue(completed.showConfetti)
        assertEquals(TransferAction.DONE, completed.primaryAction)
        assertNull(completed.dangerAction)
        assertFalse(completed.body.contains("Mods and plugins"))
    }

    @Test
    fun meterMeasuresSpeedAndEtaFromRealSamples() {
        val meter = TransferMeter()
        val first = meter.record(0L, 0L, 10_000L)
        assertNull(first.speedBytesPerSecond)
        assertNull(first.etaSeconds)
        assertEquals(0, first.percent)

        val second = meter.record(1_000L, 1_000L, 10_000L)
        assertEquals(1_000L, second.speedBytesPerSecond)
        assertEquals(9L, second.etaSeconds)
        assertEquals(10, second.percent)

        val third = meter.record(2_000L, 2_000L, 10_000L)
        assertEquals(1_000L, third.speedBytesPerSecond)
        assertEquals(8L, third.etaSeconds)
        assertEquals(20, third.percent)
        assertEquals(0.2f, third.fraction!!, 0.0001f)

        meter.reset()
        assertNull(meter.record(3_000L, 0L, 10_000L).speedBytesPerSecond)
    }

    @Test
    fun meterTruncatesPercentAndAppliesTwoSecondEtaFloor() {
        val meter = TransferMeter()
        meter.record(0L, 0L, 3_000L)
        val snapshot = meter.record(1_000L, 1_000L, 3_000L)
        assertEquals(33, snapshot.percent)
        // 2000 bytes remaining at 1000 B/s = 2s; floor also 2s.
        assertEquals(2L, snapshot.etaSeconds)

        val nearlyDone = meter.record(1_900L, 2_000L, 3_000L)
        assertTrue(nearlyDone.etaSeconds!! >= 1L)
        val oversized = meter.record(9_000L, 4_000L, 3_000L)
        assertEquals(100, oversized.percent)
        assertEquals(1f, oversized.fraction!!, 0.0001f)
    }

    @Test
    fun meterResetsOnByteRegression() {
        val meter = TransferMeter()
        meter.record(0L, 0L, 100L)
        meter.record(1_000L, 50L, 100L)
        val restarted = meter.record(1_100L, 10L, 100L)
        assertNull(restarted.speedBytesPerSecond)
        assertEquals(10, restarted.percent)
    }

    @Test
    fun progressAndStatLabelsUseRecoveredPlaceholders() {
        assertEquals("Getting ready…", PhoneTransferPresentation.progressText(0L, 0L) { "x" })
        val labels = mapOf(1_000_000L to "1.0 MB", 2_500_000L to "2.5 MB")
        assertEquals(
            "1.0 MB of 2.5 MB",
            PhoneTransferPresentation.progressText(1_000_000L, 2_500_000L) { bytes -> labels.getValue(bytes) },
        )
        assertEquals("–", PhoneTransferPresentation.percentText(null))
        assertEquals("42%", PhoneTransferPresentation.percentText(42))
        assertEquals("–", PhoneTransferPresentation.speedText(null) { "1 MB" })
        assertEquals("2.5 MB/s", PhoneTransferPresentation.speedText(2_500_000L) { "2.5 MB" })
        assertEquals("–", PhoneTransferPresentation.etaText(null))
        assertEquals("0:09", PhoneTransferPresentation.etaText(9L))
        assertEquals("1:01", PhoneTransferPresentation.etaText(61L))
        assertEquals("1:00:05", PhoneTransferPresentation.etaText(3_605L))
    }
}
