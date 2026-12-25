package com.example.backup

import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * F48 / Anvil A-004 backup display metadata.
 *
 * Anvil stores archive files with an internal machine name and keeps the
 * user-facing display name in a `<archive>.meta.json` sidecar. The sidecar
 * fields and name shaping match Anvil `A1/v.d`, `A1/v.h`, and `A1/v.b`.
 */
object BackupMetadataSupport {
    const val SIDECAR_SUFFIX = ".meta.json"

    private val invalidServerName = Regex("[^\\p{L}\\p{N}_\\- ]")
    private val invalidCustomName = Regex("[\\\\/:*?\"<>|]")

    data class Sidecar(
        val serverId: String,
        val uid: String,
        val trigger: BackupTrigger,
        val driveName: String,
    )

    /** Anvil trims custom names and treats blank values as no custom name. */
    fun manifestCustomName(customName: String?): String? =
        customName?.trim()?.takeIf { it.isNotEmpty() }

    /** Anvil `A1/v.d`: `[^\\p{L}\\p{N}_\\- ]` removed, trimmed, fallback `server`. */
    fun sanitizeServerName(serverName: String): String =
        serverName.replace(invalidServerName, "").trim().ifEmpty { "server" }

    /** Anvil `A1/v.d`: forbidden path characters removed and trimmed. */
    fun sanitizeCustomName(customName: String?): String? =
        manifestCustomName(customName)
            ?.replace(invalidCustomName, "")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    /** Anvil `A1/v.d`: `<Server>_<yyyy-MM-dd_HH-mm> (<Custom>).zip`. */
    fun displayName(serverName: String, customName: String?, timestamp: Long): String {
        val server = sanitizeServerName(serverName)
        val time = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(timestamp))
        val custom = sanitizeCustomName(customName)
        return if (custom != null) {
            "${server}_${time} (${custom}).zip"
        } else {
            "${server}_${time}.zip"
        }
    }

    fun sidecarFile(archive: File): File =
        File(archive.parentFile, archive.name + SIDECAR_SUFFIX)

    fun sidecarJson(
        serverId: String,
        uid: String,
        trigger: BackupTrigger,
        driveName: String,
    ): String = JSONObject()
        .put("serverId", serverId)
        .put("uid", uid)
        .put("trigger", trigger.name)
        .put("driveName", driveName)
        .toString(2)

    /** Anvil `A1/v.h`: malformed or missing sidecar metadata is ignored. */
    fun readSidecar(archive: File): Sidecar? = runCatching {
        val file = sidecarFile(archive)
        if (!file.isFile) return@runCatching null
        val json = JSONObject(file.readText())
        val serverId = json.optString("serverId").trim()
        val uid = json.optString("uid").trim()
        val driveName = json.optString("driveName").trim()
        if (serverId.isEmpty() || uid.isEmpty() || driveName.isEmpty()) return@runCatching null
        val triggerName = json.optString("trigger").trim()
        val trigger = BackupTrigger.values().firstOrNull { it.name == triggerName } ?: BackupTrigger.MANUAL
        Sidecar(serverId, uid, trigger, driveName)
    }.getOrNull()
}
