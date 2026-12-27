package com.example.backup

import com.example.R

/** Recovered Anvil backup row labels and artwork mapping (BackupsFragment A1/v). */
object BackupPresentation {
    const val SUBTITLE_SEPARATOR = " · "

    fun triggerLabel(trigger: BackupTrigger?): String = when (trigger) {
        null -> "World only"
        BackupTrigger.MANUAL -> "Manual"
        BackupTrigger.STOP -> "When stopped"
        BackupTrigger.SLEEP -> "When asleep"
        BackupTrigger.SCHEDULE -> "Scheduled"
        BackupTrigger.PRE_RESTORE -> "Before a restore"
    }

    /** Legacy archives without a sidecar show the globe; local snapshots show a floppy; cloud/auto use cloud upload. */
    fun iconRes(trigger: BackupTrigger?): Int = when (trigger) {
        null -> R.drawable.anvil_ic_globe
        BackupTrigger.MANUAL, BackupTrigger.PRE_RESTORE -> R.drawable.anvil_ic_floppy_disk
        BackupTrigger.STOP, BackupTrigger.SLEEP, BackupTrigger.SCHEDULE -> R.drawable.anvil_ic_cloud_upload
    }

    /** Anvil s0: date, trigger label, (mc version when present), formatted size joined by " · ". */
    fun subtitle(dateText: String, trigger: BackupTrigger?, sizeText: String, mcVersion: String? = null): String {
        val parts = buildList {
            if (dateText.isNotBlank()) add(dateText)
            add(triggerLabel(trigger))
            if (!mcVersion.isNullOrBlank()) add(mcVersion)
            add(sizeText)
        }
        return parts.joinToString(SUBTITLE_SEPARATOR)
    }
}
