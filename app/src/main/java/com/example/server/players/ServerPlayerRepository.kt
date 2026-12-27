package com.example.server.players

import com.example.data.ServerEdition
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.GZIPInputStream
import org.json.JSONArray
import org.json.JSONObject

data class PlayerRef(
    val name: String?,
    val uuid: String?,
)

data class SavedPlayerData(
    val position: PlayerPosition?,
    val gameMode: PlayerGameMode?,
)

data class PlayerDirectoryData(
    val whitelist: List<PlayerRef> = emptyList(),
    val ops: List<PlayerRef> = emptyList(),
    val banned: List<PlayerRef> = emptyList(),
    val allEntries: List<PlayerRef> = emptyList(),
    val usercache: Map<String, String> = emptyMap(),
    val nameToUuid: Map<String, String> = emptyMap(),
    val playerData: Map<String, SavedPlayerData> = emptyMap(),
) {
    fun uuidForName(lowercaseName: String): String? = nameToUuid[lowercaseName]
}

data class PlayerWorldStats(
    val playTimeTicks: Long,
    val walkCm: Long,
    val aviateCm: Long,
    val blocksMined: Long,
    val mobKills: Long,
    val deaths: Long,
) {
    val hasAny: Boolean
        get() = playTimeTicks != 0L || walkCm != 0L || aviateCm != 0L ||
            blocksMined != 0L || mobKills != 0L || deaths != 0L
}

data class PlayerManagerState(
    val directory: PlayerDirectoryData = PlayerDirectoryData(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
)

object ServerPlayerRepository {
    fun readDirectory(serverDir: File, edition: ServerEdition): PlayerDirectoryData =
        if (edition == ServerEdition.BEDROCK) readBedrockDirectory(serverDir) else readJavaDirectory(serverDir)

    fun readWorldStats(
        serverDir: File,
        edition: ServerEdition,
        playerName: String,
        uuid: String?,
    ): PlayerWorldStats? {
        if (edition != ServerEdition.JAVA) return null
        val resolvedUuid = uuid?.takeIf { it.isNotBlank() }
            ?: lookupUuidFromUsercache(serverDir, playerName)
            ?: return null
        val levelName = readLevelName(serverDir)
        val statsDir = firstExistingDir(
            serverDir,
            listOf("$levelName/stats", "$levelName/players/stats"),
        ) ?: return null
        val statsFile = File(statsDir, "$resolvedUuid.json")
        if (!statsFile.exists() || !statsFile.isFile) return null
        val root = runCatching { JSONObject(statsFile.readText(StandardCharsets.UTF_8)) }.getOrNull() ?: return null
        val stats = root.optJSONObject("stats") ?: return null
        val custom = stats.optJSONObject("minecraft:custom")
        val rawPlayTime = custom?.optLong("minecraft:play_time", 0L) ?: 0L
        val playTime = if (rawPlayTime > 0L) rawPlayTime else (custom?.optLong("minecraft:play_one_minute", 0L) ?: 0L)
        val walk = custom?.optLong("minecraft:walk_one_cm", 0L) ?: 0L
        val aviate = custom?.optLong("minecraft:aviate_one_cm", 0L) ?: 0L
        val minedObject = stats.optJSONObject("minecraft:mined")
        var mined = 0L
        if (minedObject != null) {
            val keys = minedObject.keys()
            while (keys.hasNext()) {
                mined += minedObject.optLong(keys.next(), 0L)
            }
        }
        val mobKills = custom?.optLong("minecraft:mob_kills", 0L) ?: 0L
        val deaths = custom?.optLong("minecraft:deaths", 0L) ?: 0L
        return PlayerWorldStats(
            playTimeTicks = playTime,
            walkCm = walk,
            aviateCm = aviate,
            blocksMined = mined,
            mobKills = mobKills,
            deaths = deaths,
        )
    }

    private fun readJavaDirectory(serverDir: File): PlayerDirectoryData {
        val usercache = readUsercache(File(serverDir, "usercache.json"))
        val whitelist = parseRefs(File(serverDir, "whitelist.json"))
        val ops = parseRefs(File(serverDir, "ops.json"))
        val banned = parseRefs(File(serverDir, "banned-players.json"))

        val nameToUuid = LinkedHashMap<String, String>()
        for ((uuidLower, name) in usercache) {
            nameToUuid[name.lowercase(Locale.ROOT)] = uuidLower
        }
        for (ref in whitelist + ops + banned) {
            val name = ref.name ?: continue
            val uuid = ref.uuid ?: continue
            val key = name.lowercase(Locale.ROOT)
            if (!nameToUuid.containsKey(key)) nameToUuid[key] = uuid.lowercase(Locale.ROOT)
        }

        // Recovered merge order G0(G0(ops, whitelist), banned) = whitelist + ops + banned, first-wins.
        val mergedAccessNames = HashMap<String, String>()
        for (ref in whitelist + ops + banned) {
            val name = ref.name ?: continue
            val uuidLower = ref.uuid?.lowercase(Locale.ROOT) ?: continue
            if (!mergedAccessNames.containsKey(uuidLower)) mergedAccessNames[uuidLower] = name
        }

        val byUuid = LinkedHashMap<String, PlayerRef>()
        val savedData = LinkedHashMap<String, SavedPlayerData>()
        val playerDataDir = findPlayerDataDir(serverDir)
        if (playerDataDir != null) {
            val files = runCatching { playerDataDir.listFiles() }.getOrNull()
            if (files != null) {
                for (file in files) {
                    val fileName = file.name
                    if (!fileName.endsWith(".dat")) continue
                    val stem = fileName.removeSuffix(".dat")
                    if (stem.length != 36) continue
                    val uuidLower = stem.lowercase(Locale.ROOT)
                    val name = usercache[uuidLower] ?: mergedAccessNames[uuidLower]
                    byUuid[uuidLower] = PlayerRef(name, stem)
                    readNbtPlayerData(file)?.let { savedData[uuidLower] = it }
                }
            }
        }
        for ((uuidLower, name) in usercache) {
            if (!byUuid.containsKey(uuidLower)) {
                byUuid[uuidLower] = PlayerRef(name, uuidLower)
            }
        }
        val allEntries = byUuid.values.sortedWith { a, b ->
            val ka = a.name ?: a.uuid ?: ""
            val kb = b.name ?: b.uuid ?: ""
            String.CASE_INSENSITIVE_ORDER.compare(ka, kb)
        }
        return PlayerDirectoryData(
            whitelist = whitelist,
            ops = ops,
            banned = banned,
            allEntries = allEntries,
            usercache = usercache,
            nameToUuid = nameToUuid,
            playerData = savedData,
        )
    }

    private fun readBedrockDirectory(serverDir: File): PlayerDirectoryData {
        val whitelist = readBedrockNames(File(serverDir, "white-list.txt"), distinct = true)
        val ops = readBedrockNames(File(serverDir, "ops.txt"), distinct = false)
        val banned = parseRefs(File(serverDir, "banned-players.json"))
        return PlayerDirectoryData(
            whitelist = whitelist,
            ops = ops,
            banned = banned,
            allEntries = emptyList(),
            usercache = emptyMap(),
            nameToUuid = emptyMap(),
            playerData = emptyMap(),
        )
    }

    private fun readBedrockNames(file: File, distinct: Boolean): List<PlayerRef> {
        if (!file.exists() || !file.isFile) return emptyList()
        val lines = runCatching { file.readLines(StandardCharsets.UTF_8) }.getOrNull() ?: return emptyList()
        val result = ArrayList<PlayerRef>()
        val seen = HashSet<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            if (distinct && !seen.add(trimmed)) continue
            result.add(PlayerRef(trimmed, null))
        }
        return result
    }

    private fun readUsercache(file: File): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (ref in parseRefs(file)) {
            val name = ref.name ?: continue
            val uuid = ref.uuid ?: continue
            result[uuid.lowercase(Locale.ROOT)] = name
        }
        return result
    }

    /** Recovered F1.S tolerant array parser: root must begin with '[' or '('. */
    private fun parseRefs(file: File): List<PlayerRef> {
        if (!file.exists() || !file.isFile) return emptyList()
        val raw = runCatching { file.readText(StandardCharsets.UTF_8) }.getOrNull() ?: return emptyList()
        val trimmed = raw.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (trimmed.isEmpty()) return emptyList()
        val first = trimmed.first()
        val normalized = when (first) {
            '[' -> trimmed
            '(' -> {
                val end = trimmed.trimEnd()
                if (!end.endsWith(")")) return emptyList()
                "[" + end.substring(1, end.length - 1) + "]"
            }
            else -> return emptyList()
        }
        return runCatching {
            val array = JSONArray(normalized)
            val refs = ArrayList<PlayerRef>()
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val name = (obj.opt("name") as? String)?.takeIf { it.isNotEmpty() }
                val uuid = (obj.opt("uuid") as? String)?.takeIf { it.isNotEmpty() }
                if (name != null || uuid != null) refs.add(PlayerRef(name, uuid))
            }
            refs
        }.getOrDefault(emptyList())
    }

    private fun lookupUuidFromUsercache(serverDir: File, playerName: String): String? {
        val usercache = readUsercache(File(serverDir, "usercache.json"))
        val key = playerName.lowercase(Locale.ROOT)
        for ((uuidLower, name) in usercache) {
            if (name.lowercase(Locale.ROOT) == key) return uuidLower
        }
        return null
    }

    private fun readLevelName(serverDir: File): String {
        val value = readProperty(File(serverDir, "server.properties"), "level-name")
        return value?.trim()?.takeIf { it.isNotEmpty() } ?: "world"
    }

    /** Recovered F1.V: skip trimmed lines starting '#', match "key=", return substring after first '='. */
    private fun readProperty(file: File, key: String): String? {
        if (!file.exists() || !file.isFile) return null
        val lines = runCatching { file.readLines(StandardCharsets.UTF_8) }.getOrNull() ?: return null
        val prefix = key + "="
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("#")) continue
            if (trimmed.startsWith(prefix)) {
                return trimmed.substringAfter("=")
            }
        }
        return null
    }

    private fun findPlayerDataDir(serverDir: File): File? {
        val levelName = readLevelName(serverDir)
        return firstExistingDir(serverDir, listOf("$levelName/playerdata", "$levelName/players/data"))
    }

    private fun firstExistingDir(serverDir: File, relativePaths: List<String>): File? {
        for (relative in relativePaths) {
            val dir = File(serverDir, relative)
            if (dir.exists()) return dir
        }
        return null
    }

    private fun readNbtPlayerData(file: File): SavedPlayerData? = runCatching {
        val raw = file.readBytes()
        val bytes = if (raw.size >= 2 && (raw[0].toInt() and 0xFF) == 0x1F && (raw[1].toInt() and 0xFF) == 0x8B) {
            GZIPInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
        } else {
            raw
        }
        NbtReader(bytes).parseSavedPlayerData()
    }.getOrNull()

    /** Minimal Java Edition NBT reader used for the saved playerdata fallback. */
    private class NbtReader(private val data: ByteArray) {
        private var index = 0

        private fun requireBytes(count: Int) {
            if (count < 0 || index > data.size - count) throw IllegalArgumentException("Truncated NBT")
        }

        private fun readU8(): Int {
            requireBytes(1)
            return data[index++].toInt() and 0xFF
        }

        private fun readU16(): Int {
            requireBytes(2)
            val value = ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)
            index += 2
            return value
        }

        private fun readI32(): Int {
            requireBytes(4)
            val value = ((data[index].toInt() and 0xFF) shl 24) or
                ((data[index + 1].toInt() and 0xFF) shl 16) or
                ((data[index + 2].toInt() and 0xFF) shl 8) or
                (data[index + 3].toInt() and 0xFF)
            index += 4
            return value
        }

        private fun readI64(): Long {
            requireBytes(8)
            var value = 0L
            for (offset in 0 until 8) {
                value = (value shl 8) or (data[index + offset].toLong() and 0xFF)
            }
            index += 8
            return value
        }

        private fun readF64(): Double = Double.fromBits(readI64())

        private fun readString(): String {
            val length = readU16()
            requireBytes(length)
            val text = String(data, index, length, StandardCharsets.UTF_8)
            index += length
            return text
        }

        private fun skipPayload(type: Int, depth: Int = 0) {
            if (depth > 64) throw IllegalArgumentException("NBT nesting too deep")
            when (type) {
                0 -> Unit
                1 -> { requireBytes(1); index += 1 }
                2 -> { requireBytes(2); index += 2 }
                3 -> { requireBytes(4); index += 4 }
                4 -> { requireBytes(8); index += 8 }
                5 -> { requireBytes(4); index += 4 }
                6 -> { requireBytes(8); index += 8 }
                7 -> {
                    val length = readI32()
                    if (length < 0) throw IllegalArgumentException("Negative NBT array length")
                    requireBytes(length)
                    index += length
                }
                8 -> {
                    val length = readU16()
                    requireBytes(length)
                    index += length
                }
                9 -> {
                    val elementType = readU8()
                    val length = readI32()
                    if (length < 0) throw IllegalArgumentException("Negative NBT list length")
                    repeat(length) { skipPayload(elementType, depth + 1) }
                }
                10 -> {
                    while (true) {
                        val childType = readU8()
                        if (childType == 0) break
                        readString()
                        skipPayload(childType, depth + 1)
                    }
                }
                11 -> {
                    val length = readI32()
                    if (length < 0) throw IllegalArgumentException("Negative NBT int array length")
                    val byteCount = length.toLong() * 4L
                    if (byteCount > Int.MAX_VALUE) throw IllegalArgumentException("NBT array too large")
                    requireBytes(byteCount.toInt())
                    index += byteCount.toInt()
                }
                12 -> {
                    val length = readI32()
                    if (length < 0) throw IllegalArgumentException("Negative NBT long array length")
                    val byteCount = length.toLong() * 8L
                    if (byteCount > Int.MAX_VALUE) throw IllegalArgumentException("NBT array too large")
                    requireBytes(byteCount.toInt())
                    index += byteCount.toInt()
                }
                else -> throw IllegalArgumentException("Unknown NBT tag type $type")
            }
        }

        fun parseSavedPlayerData(): SavedPlayerData? {
            val rootType = readU8()
            if (rootType != 10) return null
            readString()
            var position: PlayerPosition? = null
            var gameMode: PlayerGameMode? = null
            while (true) {
                val tagType = readU8()
                if (tagType == 0) break
                val name = readString()
                when {
                    name == "Pos" && tagType == 9 -> {
                        val elementType = readU8()
                        val length = readI32()
                        if (length < 0) throw IllegalArgumentException("Negative NBT list length")
                        if (elementType == 6 && length >= 3) {
                            val x = readF64()
                            val y = readF64()
                            val z = readF64()
                            position = PlayerPosition(x, y, z)
                            repeat(length - 3) { skipPayload(6) }
                        } else {
                            repeat(length) { skipPayload(elementType) }
                        }
                    }
                    name == "playerGameType" && tagType == 3 -> {
                        gameMode = PlayerGameMode.fromSaved(readI32())
                    }
                    else -> skipPayload(tagType)
                }
            }
            return if (position == null && gameMode == null) null else SavedPlayerData(position, gameMode)
        }
    }
}
