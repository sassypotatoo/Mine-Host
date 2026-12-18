package com.example.server.scheduling

import org.json.JSONArray
import org.json.JSONObject

/**
 * Direct port of Anvil MC's `LM1/d.c` tellraw builder (`smali/M1/d.smali:220-401`).
 *
 * Anvil builds the JSON with the json.org `org.json` library (`d8/c` = JSONObject,
 * `d8/a` = JSONArray; `d8/c.C` is `JSONObject.quote`). MineHost uses Android's
 * `org.json`, which has the same quoting semantics. One documented mechanical
 * difference: json.org's JSONObject iterates a HashMap (hash-ordered keys) while
 * Android's preserves insertion order, so object key order can differ from Anvil's
 * byte output; the JSON content and escaping are equivalent and order-insensitive
 * for Minecraft's tellraw parser.
 *
 * Smali facts preserved here (correcting the recovery doc):
 * - Legacy branch: NO slash post-processing.
 * - Modern branch: the serialized JSON is passed through
 *   `replace("\\/", "/")` (`p7/t.a0` = Kotlin `replace(oldValue, newValue)`,
 *   `M1/d.smali:388-396`). This UNDOES org.json's `</` slash-protection; it does
 *   NOT escape `/` into `\/` as the recovery doc previously stated.
 * - `message` is non-null in Anvil (`Intrinsics.checkNotNullParameter`), and every
 *   call site supplies a non-null value (CLEAR_ITEMS substitutes its default
 *   resource string when `warnMessage` is null).
 *
 * Neither form has a leading slash — the console transport is expected to accept
 * them as-is (Anvil `M1/e.smali:239-292`).
 */
object TellrawBuilder {

    /** Anvil `LM1/d.a` countdown array (`smali/M1/d.smali:11-27`). */
    val COUNTDOWN_SECONDS = intArrayOf(60, 30, 10)

    fun build(serverName: String?, message: String, legacy: Boolean): String {
        // Anvil: name trimmed; blank/null -> "Server" (M1/d.smali:227-255).
        val name = serverName?.trim()?.takeIf { it.isNotEmpty() } ?: "Server"
        return if (legacy) buildRawtext(name, message) else buildModernJson(name, message)
    }

    /** Anvil legacy/rawtext branch (`M1/d.smali:261-307`), no leading slash. */
    private fun buildRawtext(name: String, message: String): String {
        val text = "§7[§a§l$name§r§7] §f$message"
        val obj = JSONObject().put(
            "rawtext",
            JSONArray().put(JSONObject().put("text", text)),
        )
        return "tellraw @a $obj"
    }

    /** Anvil modern JSON branch (`M1/d.smali:309-400`), no leading slash. */
    private fun buildModernJson(name: String, message: String): String {
        val array = JSONArray()
            .put(JSONObject().put("text", "[").put("color", "gray"))
            .put(JSONObject().put("text", name).put("color", "green").put("bold", true))
            .put(JSONObject().put("text", "] ").put("color", "gray"))
            .put(JSONObject().put("text", message).put("color", "white"))
        // Exact smali post-processing: undo org.json's `</` slash protection.
        return "tellraw @a " + array.toString().replace("\\/", "/")
    }
}
