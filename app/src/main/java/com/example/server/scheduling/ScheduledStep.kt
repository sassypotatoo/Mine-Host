package com.example.server.scheduling

/**
 * Direct port of Anvil MC's `LM1/c` — a single step in a scheduled-task chain.
 *
 * Anvil encodes step semantics via an inverted bit-mask on the constructor:
 *   bit 0x2 set → command = null
 *   bit 0x4 set → restart = false (default true when unset)
 *   bit 0x8 set → backup  = false (default true when unset)
 *
 * The three canonical flag values are:
 *   0xc (0x4|0x8) → command step, restart=false, backup=false
 *   0xa (0x2|0x8) → restart=true,  command=null, backup=false
 *   0x6 (0x2|0x4) → backup=true,   command=null, restart=false
 */
data class ScheduledStep(
    val delayMs: Long,
    val command: String? = null,
    val restart: Boolean = false,
    val backup: Boolean = false,
) {
    companion object {
        /** 0xc — a plain console-command step. */
        fun command(delayMs: Long, command: String) =
            ScheduledStep(delayMs = delayMs, command = command)

        /** 0xa — a restart step (no console command). */
        fun restart(delayMs: Long) =
            ScheduledStep(delayMs = delayMs, restart = true)

        /** 0x6 — a backup step (no console command). */
        fun backup(delayMs: Long) =
            ScheduledStep(delayMs = delayMs, backup = true)
    }
}
