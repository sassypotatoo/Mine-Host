package com.example.ui.screens.transfer

import com.example.transfer.PhoneTransferReceiveState
import com.example.transfer.PhoneTransferSendState
import kotlin.math.ceil
import kotlin.math.max

/**
 * Pure presentation mapping for the recovered Anvil MC phone-transfer screen
 * (`fragment_phone_transfer.xml` / `PhoneTransferFragment.smali`).
 *
 * Every value here is derived from real [PhoneTransferManager] states. MineHost uses an
 * NSD sender-advertises / receiver-discovers protocol with a pairing code, whereas the
 * recovered flow has the sending phone discover a receiver. The screen keeps the recovered
 * visual structure but never invents peer names, phases, file counts, or missing files.
 */
enum class TransferRole { SEND, RECEIVE }

enum class TransferPhase { SEARCHING, PAIRING, MOVING, DONE, FAILED }

enum class TransferAnimMode { SEARCHING, PAIRING, MOVING, DONE, FAILED }

enum class TransferAction {
    START_SEND,
    CANCEL_SEND,
    RETRY_SEND,
    DONE,
    REMOVE_LOCAL,
    CANCEL_RECEIVE,
    RETRY_RECEIVE,
    CLOSE,
}

data class TransferStep(
    val title: String,
    val detail: String? = null,
)

data class TransferPresentation(
    val role: TransferRole,
    val phase: TransferPhase,
    val animMode: TransferAnimMode,
    val title: String,
    val body: String,
    val steps: List<TransferStep> = emptyList(),
    val showPeers: Boolean = false,
    val pairingCode: String? = null,
    val progressActive: Boolean = false,
    val filesText: String? = null,
    val primaryLabel: String? = null,
    val primaryAction: TransferAction? = null,
    val dangerLabel: String? = null,
    val dangerAction: TransferAction? = null,
    val secondaryLabel: String? = null,
    val secondaryAction: TransferAction? = null,
    val showConfetti: Boolean = false,
)

data class TransferProgressSnapshot(
    val percent: Int?,
    val speedBytesPerSecond: Long?,
    val etaSeconds: Long?,
    val fraction: Float?,
    val doneBytes: Long,
    val totalBytes: Long,
)

/**
 * Lifted from `PhoneTransferFragment.g0()`: speed is measured from byte samples at least
 * 500ms apart within a rolling 10s window; ETA is `max(remaining / speed, 2s floor)`,
 * rounded up. The UI only feeds real byte counts from PhoneTransferManager.
 */
class TransferMeter(
    private val windowMs: Long = 10_000L,
    private val minSpanMs: Long = 500L,
    private val etaFloorMs: Long = 2_000L,
) {
    private data class Sample(val timeMs: Long, val bytes: Long)

    private val samples = ArrayDeque<Sample>()

    fun reset() {
        samples.clear()
    }

    fun record(
        nowMs: Long,
        doneBytes: Long,
        totalBytes: Long,
    ): TransferProgressSnapshot {
        val last = samples.lastOrNull()
        if (last == null || doneBytes < last.bytes) {
            samples.clear()
        }
        if (samples.isEmpty() || doneBytes > samples.last().bytes) {
            samples.addLast(Sample(nowMs, doneBytes))
        }
        while (samples.size > 2 && nowMs - samples.first().timeMs > windowMs) {
            samples.removeFirst()
        }

        var speed: Long? = null
        if (samples.size >= 2) {
            val first = samples.first()
            val latest = samples.last()
            val elapsed = latest.timeMs - first.timeMs
            val deltaBytes = latest.bytes - first.bytes
            if (elapsed >= minSpanMs && deltaBytes > 0L) {
                speed = deltaBytes * 1000L / elapsed
            }
        }

        val latestSample = samples.lastOrNull()
        val sinceLastMs = if (latestSample != null) {
            (nowMs - latestSample.timeMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val etaSeconds = if (speed != null && speed > 0L && totalBytes > doneBytes) {
            val remainingSeconds = (totalBytes - doneBytes).toDouble() / speed.toDouble()
            val floorSeconds = (etaFloorMs - sinceLastMs).coerceAtLeast(0L) / 1000.0
            max(1L, ceil(max(remainingSeconds, floorSeconds)).toLong())
        } else {
            null
        }
        val fraction = if (totalBytes > 0L) {
            (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        val percent = if (totalBytes > 0L) {
            ((doneBytes * 100L) / totalBytes).coerceIn(0L, 100L).toInt()
        } else {
            null
        }
        return TransferProgressSnapshot(
            percent = percent,
            speedBytesPerSecond = speed,
            etaSeconds = etaSeconds,
            fraction = fraction,
            doneBytes = doneBytes,
            totalBytes = totalBytes,
        )
    }
}

object PhoneTransferPresentation {
    fun forSend(state: PhoneTransferSendState, peerName: String? = null): TransferPresentation {
        return when (state) {
            is PhoneTransferSendState.Idle -> TransferPresentation(
                role = TransferRole.SEND,
                phase = TransferPhase.SEARCHING,
                animMode = TransferAnimMode.SEARCHING,
                title = "Looking for the other phone",
                body = "On the other phone, in Anvil-MC:",
                steps = sendSteps(),
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_SEND,
            )

            is PhoneTransferSendState.Packaging -> TransferPresentation(
                role = TransferRole.SEND,
                phase = TransferPhase.MOVING,
                animMode = TransferAnimMode.MOVING,
                title = "Sending ${state.serverName}",
                body = "Keep both phones close and the app open until it's done.",
                progressActive = true,
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_SEND,
            )

            is PhoneTransferSendState.Waiting -> TransferPresentation(
                role = TransferRole.SEND,
                phase = TransferPhase.PAIRING,
                animMode = TransferAnimMode.PAIRING,
                title = "Waiting for the other phone",
                body = "Enter this pairing code on the phone that is receiving ${state.serverName}.",
                pairingCode = state.code,
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_SEND,
            )

            is PhoneTransferSendState.Connected -> TransferPresentation(
                role = TransferRole.SEND,
                phase = TransferPhase.MOVING,
                animMode = TransferAnimMode.MOVING,
                title = "Sending ${state.serverName}",
                body = "Keep both phones close and the app open until it's done.",
                progressActive = false,
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_SEND,
            )

            is PhoneTransferSendState.Sending -> TransferPresentation(
                role = TransferRole.SEND,
                phase = TransferPhase.MOVING,
                animMode = TransferAnimMode.MOVING,
                title = "Sending ${state.serverName}",
                body = "Keep both phones close and the app open until it's done.",
                progressActive = true,
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_SEND,
            )

            is PhoneTransferSendState.Completed -> {
                val destination = peerName?.takeIf { it.isNotBlank() }
                TransferPresentation(
                    role = TransferRole.SEND,
                    phase = TransferPhase.DONE,
                    animMode = TransferAnimMode.DONE,
                    title = if (destination != null) {
                        "${state.serverName} is on $destination"
                    } else {
                        "${state.serverName} was sent"
                    },
                    body = if (destination != null) {
                        "The server is now on both phones. Start it once on $destination before you remove it here."
                    } else {
                        "The server is now on both phones. Start it once on the other phone before you remove it here."
                    },
                    primaryLabel = "Done",
                    primaryAction = TransferAction.DONE,
                    dangerLabel = "Remove from this phone",
                    dangerAction = TransferAction.REMOVE_LOCAL,
                )
            }

            is PhoneTransferSendState.Failed -> TransferPresentation(
                role = TransferRole.SEND,
                phase = TransferPhase.FAILED,
                animMode = TransferAnimMode.FAILED,
                title = "Transfer stopped",
                body = state.message.ifBlank { "The server couldn't be sent. Please try again." },
                primaryLabel = "Try again",
                primaryAction = TransferAction.RETRY_SEND,
                secondaryLabel = "Close",
                secondaryAction = TransferAction.CLOSE,
            )
        }
    }

    fun forReceive(
        state: PhoneTransferReceiveState,
        deviceNames: List<String> = emptyList(),
    ): TransferPresentation {
        return when (state) {
            is PhoneTransferReceiveState.Idle,
            is PhoneTransferReceiveState.Discovering -> {
                val hasDevices = deviceNames.isNotEmpty()
                val title = when {
                    deviceNames.size == 1 -> "Found ${deviceNames.first()}"
                    hasDevices -> "Choose a phone"
                    else -> "Ready to receive"
                }
                val body = if (hasDevices) {
                    "Tap the sending phone, then enter the pairing code shown on it."
                } else {
                    "On your old phone, in Anvil-MC:"
                }
                TransferPresentation(
                    role = TransferRole.RECEIVE,
                    phase = TransferPhase.SEARCHING,
                    animMode = TransferAnimMode.SEARCHING,
                    title = title,
                    body = body,
                    steps = if (hasDevices) emptyList() else receiveSteps(),
                    showPeers = hasDevices,
                    secondaryLabel = "Cancel",
                    secondaryAction = TransferAction.CANCEL_RECEIVE,
                )
            }

            is PhoneTransferReceiveState.Connecting -> TransferPresentation(
                role = TransferRole.RECEIVE,
                phase = TransferPhase.PAIRING,
                animMode = TransferAnimMode.PAIRING,
                title = "Connecting to ${state.serviceName}",
                body = "Keep both phones close and the app open until it's done.",
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_RECEIVE,
            )

            is PhoneTransferReceiveState.Receiving -> TransferPresentation(
                role = TransferRole.RECEIVE,
                phase = TransferPhase.MOVING,
                animMode = TransferAnimMode.MOVING,
                title = "Receiving ${state.serverName}",
                body = "Keep both phones close and the app open until it's done.",
                progressActive = true,
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_RECEIVE,
            )

            is PhoneTransferReceiveState.Importing -> TransferPresentation(
                role = TransferRole.RECEIVE,
                phase = TransferPhase.MOVING,
                animMode = TransferAnimMode.MOVING,
                title = "Setting up ${state.serverName}",
                body = "Keep both phones close and the app open until it's done.",
                progressActive = true,
                secondaryLabel = "Cancel",
                secondaryAction = TransferAction.CANCEL_RECEIVE,
            )

            is PhoneTransferReceiveState.Completed -> TransferPresentation(
                role = TransferRole.RECEIVE,
                phase = TransferPhase.DONE,
                animMode = TransferAnimMode.DONE,
                title = "${state.profileName} has arrived",
                // MineHost transfers the complete server archive, including mods/plugins,
                // so the recovered "download again on first start" copy would be false here.
                body = "The server was added to your server list. Start it from its server page.",
                primaryLabel = "Done",
                primaryAction = TransferAction.DONE,
                showConfetti = true,
            )

            is PhoneTransferReceiveState.Failed -> TransferPresentation(
                role = TransferRole.RECEIVE,
                phase = TransferPhase.FAILED,
                animMode = TransferAnimMode.FAILED,
                title = "Transfer stopped",
                body = state.message.ifBlank { "The transfer couldn't be completed. Please try again." },
                primaryLabel = "Try again",
                primaryAction = TransferAction.RETRY_RECEIVE,
                secondaryLabel = "Close",
                secondaryAction = TransferAction.CLOSE,
            )
        }
    }

    private fun sendSteps(): List<TransferStep> = listOf(
        TransferStep("Tap the + button"),
        TransferStep("Then choose", "From another phone"),
    )

    private fun receiveSteps(): List<TransferStep> = listOf(
        TransferStep("Open the server's menu"),
        TransferStep("Then choose", "Transfer to another phone"),
    )

    /** Recovered progress text states: files phase count, preparing, or formatted bytes. */
    fun progressText(
        doneBytes: Long,
        totalBytes: Long,
        formatBytes: (Long) -> String,
    ): String {
        if (totalBytes <= 0L) return "Getting ready…"
        return "${formatBytes(doneBytes)} of ${formatBytes(totalBytes)}"
    }

    fun percentText(percent: Int?): String = percent?.let { "$it%" } ?: "–"

    fun speedText(speedBytesPerSecond: Long?, formatBytes: (Long) -> String): String =
        speedBytesPerSecond?.takeIf { it > 0L }?.let { "${formatBytes(it)}/s" } ?: "–"

    fun etaText(etaSeconds: Long?): String {
        val seconds = etaSeconds?.takeIf { it > 0L } ?: return "–"
        val hours = seconds / 3600L
        val minutes = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return if (hours > 0L) {
            String.format("%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format("%d:%02d", minutes, secs)
        }
    }
}
