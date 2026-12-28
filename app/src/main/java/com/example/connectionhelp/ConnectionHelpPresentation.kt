package com.example.connectionhelp

import com.example.server.ServerStatus
import kotlin.math.min

enum class ConnectionHelpClient(val title: String, val summary: String) {
    JAVA("Java Edition", "PC or Mac, with the Launcher"),
    BEDROCK("Bedrock on phone or PC", "Android, iPhone, iPad or Windows"),
    CONSOLE("Console", "Xbox, PlayStation or Switch"),
}

enum class ConnectionHelpLocation(val title: String, val summary: String) {
    THIS_PHONE("On this phone", "Minecraft on the phone running the server"),
    SAME_WIFI("On this Wi-Fi", "Another device on the same network"),
    ELSEWHERE("Somewhere else", "Another home, mobile data or school"),
}

enum class SymptomGroup(val label: String) {
    CONNECT("Can't connect"),
    KICKED("Kicked with a message"),
    PLAYING("While playing"),
}

enum class ConnectionHelpSymptom(val group: SymptomGroup, val title: String, val summary: String?) {
    TIMEOUT(SymptomGroup.CONNECT, "It can't connect", null),
    UNKNOWN_HOST(SymptomGroup.CONNECT, "It can't find the server", null),
    WORLD(SymptomGroup.CONNECT, "Bedrock can't connect", null),
    NOT_LISTED(SymptomGroup.CONNECT, "Not in the list, or keeps loading", "It never shows up, or loads forever"),
    OUTDATED(SymptomGroup.KICKED, "Wrong version", null),
    WHITELIST(SymptomGroup.KICKED, "Not on the whitelist", null),
    BANNED_FULL(SymptomGroup.KICKED, "Banned, or the server is full", null),
    SESSION(SymptomGroup.KICKED, "Their login isn't accepted", null),
    NOT_SIGNED_IN(SymptomGroup.KICKED, "Not signed in to Microsoft", null),
    MODS(SymptomGroup.KICKED, "A mods error", null),
    PACK(SymptomGroup.KICKED, "Kicked over a resource pack", null),
    MULTIPLAYER(SymptomGroup.KICKED, "Multiplayer is off", null),
    LAGGY(SymptomGroup.PLAYING, "It's laggy", "They can join, but it stutters or rubber-bands"),
    DISCONNECTS(SymptomGroup.PLAYING, "They keep getting disconnected", "They join, then drop out again"),
    OTHER(SymptomGroup.PLAYING, "Something else", "Or no message at all"),
}

enum class ConnectionHelpPage {
    CLIENT,
    LOCATION,
    SYMPTOM,
    ADDRESS,
    RESULT,
    STUCK,
}

enum class FindingAction {
    OPEN_SETTINGS,
    OPEN_CONSOLE,
    OPEN_NETWORK_ACCESS,
    OPEN_OVERVIEW,
    START_SERVER,
    WAKE_SERVER,
    COPY_ADDRESS,
}

data class ConnectionHelpFinding(
    val title: String,
    val issue: String,
    val fix: String,
    val action: FindingAction? = null,
    val actionLabel: String? = null,
    val copyText: String? = null,
)

enum class AddressOutcome {
    CORRECT,
    WRONG_PORT,
    LOCALHOST,
    WIFI_ONLY,
    WRONG_LAN,
    TYPO,
    PORT_IN_ADDRESS,
    UNKNOWN,
}

data class ConnectionHelpAddressResult(
    val outcome: AddressOutcome,
    val finding: ConnectionHelpFinding? = null,
    val correctAddress: String? = null,
) {
    val addressOk: Boolean get() = outcome == AddressOutcome.CORRECT
}

data class ConnectionHelpAnswers(
    val client: ConnectionHelpClient? = null,
    val location: ConnectionHelpLocation? = null,
    val symptom: ConnectionHelpSymptom? = null,
    val typedAddress: String = "",
    val typedPort: String = "",
    val addressSkipped: Boolean = false,
)

data class ConnectionHelpFacts(
    val serverName: String = "",
    val isJavaEdition: Boolean = false,
    val serverStatus: ServerStatus = ServerStatus.STOPPED,
    val address: String? = null,
    val port: Int = 19132,
    val currentPlayers: Int? = null,
    val maxPlayers: Int = 20,
    val minecraftVersion: String? = null,
    val whitelistEnabled: Boolean = false,
    val geyserEnabled: Boolean = false,
    val onlineMode: Boolean = true,
)

data class ConnectionHelpResult(
    val title: String,
    val subtitle: String,
    val showAddressOk: Boolean,
    val findings: List<ConnectionHelpFinding>,
    val causeCount: Int,
    val addressFinding: ConnectionHelpFinding? = null,
)

data class ConnectionHelpStepInfo(
    val current: Int,
    val total: Int,
)

object ConnectionHelpPresentation {
    const val ENTRY_LABEL = "Can't join?"
    const val RESULT_TITLE_ONE = "This is probably why"
    const val RESULT_TITLE_TWO = "Probably one of these"
    const val RESULT_TITLE_NONE = "No cause found"
    const val RESULT_SUBTITLE = "Based on your answers."
    const val RESULT_SUBTITLE_ADDRESS_OK = "The address they typed matches this server. Based on your answers."
    const val RESULT_SUBTITLE_NONE = "We couldn't find a likely cause in your answers. Check the server console."
    const val ADDRESS_OK_LABEL = "The address they typed is right"
    const val FIXED_LABEL = "It works now"
    const val NOT_IT_LABEL = "Still not working"
    const val LABEL_ISSUE = "Issue"
    const val LABEL_FIX = "Fix"
    const val CLIENT_TITLE = "Which Minecraft edition?"
    const val CLIENT_SUBTITLE = "Java and Bedrock connect differently."
    const val LOCATION_TITLE = "Where is Minecraft running?"
    const val LOCATION_SUBTITLE = "A few taps narrow it down."
    const val SYMPTOM_TITLE = "What does Minecraft say?"
    const val SYMPTOM_SUBTITLE = "Pick the closest match."
    const val ADDRESS_TITLE = "Which address was entered?"
    const val ADDRESS_SUBTITLE = "Enter it exactly as typed in Minecraft, mistakes included. We compare it with this server."
    const val ADDRESS_HINT = "As typed in Minecraft"
    const val ADDRESS_LABEL = "SERVER ADDRESS"
    const val PORT_LABEL = "PORT"
    const val ADDRESS_CHECK = "Check address"
    const val ADDRESS_SKIP = "Skip"
    const val STUCK_TITLE = "We couldn't find the cause"
    const val STUCK_BODY = "Open the console for errors, or check Network & Friends for router port forwarding or a self-hosted FRP tunnel. You can copy these details to share with someone who can help."
    const val STUCK_CONSOLE_ACTION = "Open console"
    const val STUCK_NETWORK_ACTION = "Open network access"
    const val STUCK_COPY_ACTION = "Copy details"
    const val STUCK_COPY_CONFIRM = "Details copied"
    const val STUCK_CLOSE = "Close"
    const val STUCK_DETAILS_LABEL = "DETAILS FROM THIS SERVER"

    val PROBLEM_STATUSES = setOf(
        ServerStatus.CRASHED,
        ServerStatus.FAILED,
        ServerStatus.WORLD_LOAD_FAILED,
        ServerStatus.PORT_MISMATCH,
        ServerStatus.PROTOCOL_MISMATCH,
    )

    private val ACTIVE_START_STATUSES = setOf(
        ServerStatus.PREPARING,
        ServerStatus.DOWNLOADING,
        ServerStatus.STARTING,
        ServerStatus.PROCESS_STARTED,
        ServerStatus.NETWORK_READY,
        ServerStatus.ENGINE_READY,
        ServerStatus.WORLD_PROVISIONALLY_LOADED,
        ServerStatus.WORLD_VERIFIED,
        ServerStatus.STOPPING,
    )

    fun shouldShowEntry(status: ServerStatus): Boolean =
        status == ServerStatus.ONLINE ||
            status == ServerStatus.SLEEPING ||
            status in PROBLEM_STATUSES

    fun addressStepNeeded(
        client: ConnectionHelpClient?,
        symptom: ConnectionHelpSymptom?,
    ): Boolean = client != ConnectionHelpClient.CONSOLE &&
        symptom != ConnectionHelpSymptom.LAGGY &&
        symptom != ConnectionHelpSymptom.DISCONNECTS

    fun totalQuestions(
        client: ConnectionHelpClient?,
        symptom: ConnectionHelpSymptom?,
    ): Int = if (addressStepNeeded(client, symptom)) 4 else 3

    fun stepInfo(
        page: ConnectionHelpPage,
        answers: ConnectionHelpAnswers,
    ): ConnectionHelpStepInfo {
        val total = totalQuestions(answers.client, answers.symptom)
        val step = when (page) {
            ConnectionHelpPage.CLIENT -> 1
            ConnectionHelpPage.LOCATION -> 2
            ConnectionHelpPage.SYMPTOM -> 3
            ConnectionHelpPage.ADDRESS -> 4
            ConnectionHelpPage.RESULT,
            ConnectionHelpPage.STUCK -> total
        }
        return ConnectionHelpStepInfo(step.coerceIn(1, total), total)
    }

    fun symptomsFor(group: SymptomGroup): List<ConnectionHelpSymptom> =
        ConnectionHelpSymptom.values().filter { it.group == group }

    fun statusLabel(status: ServerStatus): String = when (status) {
        ServerStatus.ONLINE -> "Online"
        ServerStatus.SLEEPING -> "Asleep"
        ServerStatus.STOPPED -> "Offline"
        ServerStatus.CRASHED -> "Crashed"
        ServerStatus.FAILED -> "Failed"
        ServerStatus.WORLD_LOAD_FAILED -> "World failed to load"
        ServerStatus.PORT_MISMATCH -> "Port mismatch"
        ServerStatus.PROTOCOL_MISMATCH -> "Protocol mismatch"
        ServerStatus.STOPPING -> "Stopping"
        ServerStatus.WORLD_VERIFIED -> "World verified"
        else -> status.name.lowercase().replaceFirstChar { it.uppercase() }.replace('_', ' ')
    }

    fun checkAddress(
        facts: ConnectionHelpFacts,
        answers: ConnectionHelpAnswers,
    ): ConnectionHelpAddressResult? {
        val raw = answers.typedAddress.trim()
        if (raw.isEmpty()) return null
        val client = answers.client ?: ConnectionHelpClient.JAVA
        val location = answers.location ?: ConnectionHelpLocation.ELSEWHERE

        if (client == ConnectionHelpClient.BEDROCK && looksLikeHostWithPort(raw)) {
            val hostPart = raw.substringBeforeLast(':').trim()
            val copyText = hostPart.takeIf { it.isNotEmpty() }
            return ConnectionHelpAddressResult(
                outcome = AddressOutcome.PORT_IN_ADDRESS,
                finding = ConnectionHelpFinding(
                    title = "The port goes in its own field",
                    issue = "Bedrock's Server Address field takes the address only.",
                    fix = "Put the address in Server Address and ${facts.port} in the Port field.",
                    action = if (copyText != null) FindingAction.COPY_ADDRESS else null,
                    actionLabel = if (copyText != null) "Copy server address" else null,
                    copyText = copyText,
                ),
            )
        }

        val typedHostRaw: String
        val typedPortRaw: String
        if (client == ConnectionHelpClient.BEDROCK) {
            typedHostRaw = raw
            typedPortRaw = answers.typedPort.trim().ifEmpty { "19132" }
        } else {
            val colon = raw.lastIndexOf(':')
            if (colon > 0 && raw.indexOf(':') == colon && !raw.startsWith("[")) {
                typedHostRaw = raw.substring(0, colon)
                typedPortRaw = raw.substring(colon + 1).trim().ifEmpty { "25565" }
            } else {
                typedHostRaw = raw
                typedPortRaw = "25565"
            }
        }
        val typedHost = normalizeHost(typedHostRaw)
        if (typedHost.isEmpty()) return null
        val typedPort = typedPortRaw.toIntOrNull()
        val actualHost = normalizeHost(facts.address.orEmpty())
        val knownAddress = isKnownAddress(facts.address)

        if (isLocalhost(typedHost)) {
            if (location == ConnectionHelpLocation.THIS_PHONE) {
                if (typedPort == facts.port) {
                    val copyText = if (client == ConnectionHelpClient.BEDROCK) "localhost" else "localhost:${facts.port}"
                    return ConnectionHelpAddressResult(
                        outcome = AddressOutcome.CORRECT,
                        correctAddress = copyText,
                    )
                }
                return wrongPortResult(facts, client, typedHostRaw = "localhost", typedPortRaw, copyHost = "localhost")
            }
            return ConnectionHelpAddressResult(
                outcome = AddressOutcome.LOCALHOST,
                finding = ConnectionHelpFinding(
                    title = "localhost only works on this phone",
                    issue = "\"${typedHostRaw.trim()}\" points to their own device, not to yours.",
                    fix = correctAddressFix(facts, client),
                    action = correctAddressAction(facts, client),
                    actionLabel = correctAddressActionLabel(facts, client),
                    copyText = correctAddressForClient(facts, client),
                ),
            )
        }

        if (!knownAddress) return null

        if (typedHost == actualHost) {
            if (typedPort == facts.port) {
                return ConnectionHelpAddressResult(
                    outcome = AddressOutcome.CORRECT,
                    correctAddress = correctAddressForClient(facts, client),
                )
            }
            return wrongPortResult(facts, client, facts.address.orEmpty(), typedPortRaw, copyHost = facts.address)
        }

        if (isPrivateHost(typedHost)) {
            if (location == ConnectionHelpLocation.ELSEWHERE) {
                return ConnectionHelpAddressResult(
                    outcome = AddressOutcome.WIFI_ONLY,
                    finding = ConnectionHelpFinding(
                        title = "That address only works on your Wi-Fi",
                        issue = "${facts.address?.trim().orEmpty()} is a Wi-Fi address. Nobody outside your Wi-Fi can reach it.",
                        fix = "Port forwarding on your router or a self-hosted FRP tunnel in Network & Friends lets friends outside your Wi-Fi join.",
                        action = FindingAction.OPEN_NETWORK_ACCESS,
                        actionLabel = "Open Network & Friends",
                    ),
                )
            }
            return ConnectionHelpAddressResult(
                outcome = AddressOutcome.WRONG_LAN,
                finding = ConnectionHelpFinding(
                    title = "That isn't this phone's address",
                    issue = "This phone's Wi-Fi address is different now.",
                    fix = "Send them the current one: ${facts.address?.trim().orEmpty()}:${facts.port}",
                    action = correctAddressAction(facts, client),
                    actionLabel = correctAddressActionLabel(facts, client),
                    copyText = correctAddressForClient(facts, client),
                ),
            )
        }

        if (levenshtein(typedHost, actualHost) <= 2) {
            return ConnectionHelpAddressResult(
                outcome = AddressOutcome.TYPO,
                finding = ConnectionHelpFinding(
                    title = "The address has a typo",
                    issue = "It's close to this server's address, but not the same.",
                    fix = correctAddressFix(facts, client),
                    action = correctAddressAction(facts, client),
                    actionLabel = correctAddressActionLabel(facts, client),
                    copyText = correctAddressForClient(facts, client),
                ),
            )
        }

        return ConnectionHelpAddressResult(
            outcome = AddressOutcome.UNKNOWN,
            finding = ConnectionHelpFinding(
                title = "That isn't this server's address",
                issue = "It doesn't match any address of this server.",
                fix = "Send them the address shown on the server card.",
                action = correctAddressAction(facts, client),
                actionLabel = correctAddressActionLabel(facts, client),
                copyText = correctAddressForClient(facts, client),
            ),
        )
    }

    fun buildResult(
        facts: ConnectionHelpFacts,
        answers: ConnectionHelpAnswers,
    ): ConnectionHelpResult {
        val causes = mutableListOf<ConnectionHelpFinding>()
        val client = answers.client
        val location = answers.location
        val symptom = answers.symptom

        when (facts.serverStatus) {
            ServerStatus.SLEEPING -> causes += ConnectionHelpFinding(
                title = "The server is asleep",
                issue = "Nobody was online, so it went to sleep. The first join wakes it, which takes a moment.",
                fix = "Wait until the card says ONLINE, then join again.",
                action = FindingAction.WAKE_SERVER,
                actionLabel = "Wake server",
            )
            ServerStatus.STOPPED -> causes += ConnectionHelpFinding(
                title = "The server is off",
                issue = "The server is not running, so nobody can join it.",
                fix = "Start the server, then try again.",
                action = FindingAction.START_SERVER,
                actionLabel = "Start server",
            )
            in PROBLEM_STATUSES -> causes += ConnectionHelpFinding(
                title = "The server has a problem",
                issue = "The server is marked ${statusLabel(facts.serverStatus)}. It may not have started correctly.",
                fix = "Open the console to see what went wrong, then restart the server.",
                action = FindingAction.OPEN_CONSOLE,
                actionLabel = "Open console",
            )
            in ACTIVE_START_STATUSES -> causes += ConnectionHelpFinding(
                title = "The server is still starting",
                issue = "The server is currently ${statusLabel(facts.serverStatus)}.",
                fix = "Wait until the card shows ONLINE, then try again.",
            )
            else -> Unit
        }

        val addressCheck = if (!answers.addressSkipped && addressStepNeeded(client, symptom)) {
            checkAddress(facts, answers)
        } else {
            null
        }
        addressCheck?.finding?.let { causes += it }

        when (client) {
            ConnectionHelpClient.CONSOLE -> causes += ConnectionHelpFinding(
                title = "Consoles can't type an address",
                issue = "Xbox, PlayStation and Switch only list featured servers.",
                fix = "On a phone on the same Wi-Fi as the console, run a Bedrock relay app such as BedrockTogether. The server then shows up in the console's Friends tab.",
            )
            ConnectionHelpClient.JAVA -> if (!facts.isJavaEdition) {
                causes += ConnectionHelpFinding(
                    title = "Java can't join this server",
                    issue = "This is a Bedrock Edition server, so Java Edition can't connect.",
                    fix = "Join with Bedrock, or create a Java Edition server for Java players.",
                    action = FindingAction.OPEN_SETTINGS,
                    actionLabel = "Open server settings",
                )
            }
            ConnectionHelpClient.BEDROCK -> if (facts.isJavaEdition && !facts.geyserEnabled) {
                causes += ConnectionHelpFinding(
                    title = "Bedrock can't join yet",
                    issue = "This is a Java Edition server. Bedrock players need Geyser to join it.",
                    fix = "Turn on Geyser in the server settings, save, and restart the server.",
                    action = FindingAction.OPEN_SETTINGS,
                    actionLabel = "Open server settings",
                )
            }
            null -> Unit
        }

        when (symptom) {
            ConnectionHelpSymptom.OUTDATED -> {
                val version = facts.minecraftVersion?.trim().orEmpty()
                causes += ConnectionHelpFinding(
                    title = "Their version doesn't match",
                    issue = if (version.isNotEmpty()) {
                        "The server runs Minecraft $version. Players need that same version."
                    } else {
                        "Players need the same Minecraft version as the server."
                    },
                    fix = if (version.isNotEmpty()) {
                        "In Minecraft, install version $version and try again."
                    } else {
                        "Install the same Minecraft version as the server and try again."
                    },
                )
            }
            ConnectionHelpSymptom.WHITELIST -> if (facts.whitelistEnabled) {
                causes += ConnectionHelpFinding(
                    title = "The whitelist is on",
                    issue = "Only players on the whitelist can join. Others see \"You are not white-listed on this server\".",
                    fix = "Add them to the server whitelist, or turn the whitelist off.",
                    action = FindingAction.OPEN_SETTINGS,
                    actionLabel = "Open server settings",
                )
            }
            ConnectionHelpSymptom.BANNED_FULL -> {
                val current = facts.currentPlayers
                val full = current != null && facts.maxPlayers > 0 && current >= facts.maxPlayers
                if (full) {
                    causes += ConnectionHelpFinding(
                        title = "The server is full",
                        issue = "$current of ${facts.maxPlayers} players are online, so nobody else can join.",
                        fix = "Raise Max players in the server settings.",
                        action = FindingAction.OPEN_SETTINGS,
                        actionLabel = "Open server settings",
                    )
                } else {
                    causes += ConnectionHelpFinding(
                        title = "They may be banned",
                        issue = "A banned player sees \"You are banned from this server\".",
                        fix = "Open the server players list and unban them if their name is listed.",
                        action = FindingAction.OPEN_OVERVIEW,
                        actionLabel = "Open server",
                    )
                }
            }
            ConnectionHelpSymptom.SESSION -> if (facts.onlineMode) {
                causes += ConnectionHelpFinding(
                    title = "Their login wasn't accepted",
                    issue = "Online Mode is on, so the server checks every Microsoft account. An expired login or an unofficial launcher fails.",
                    fix = "Ask them to restart Minecraft and the launcher. Players without an official account can only join with Online Mode off in this server's settings.",
                    action = FindingAction.OPEN_SETTINGS,
                    actionLabel = "Open server settings",
                )
            }
            ConnectionHelpSymptom.NOT_SIGNED_IN -> causes += ConnectionHelpFinding(
                title = "They're not signed in to Microsoft",
                issue = if (facts.isJavaEdition && facts.geyserEnabled && client == ConnectionHelpClient.BEDROCK) {
                    "Geyser only lets in Bedrock players signed in to a Microsoft account. Minecraft opened without internet can't prove it either."
                } else {
                    "Minecraft needs a Microsoft sign-in with internet access before it can join servers."
                },
                fix = "Ask them to sign in on Minecraft's start screen with internet on, then restart Minecraft.",
            )
            ConnectionHelpSymptom.MODS -> causes += ConnectionHelpFinding(
                title = "Their mods don't match",
                issue = "The server may run mods that players need too, so a different setup is turned away.",
                fix = "They need the same mod loader, version and mods as the server.",
            )
            ConnectionHelpSymptom.PACK -> causes += ConnectionHelpFinding(
                title = "The resource pack is required",
                issue = "Players who decline the server's resource pack, or can't download it, are kicked.",
                fix = "Ask them to accept it, or make it optional in the server settings.",
                action = FindingAction.OPEN_SETTINGS,
                actionLabel = "Open server settings",
            )
            ConnectionHelpSymptom.MULTIPLAYER -> causes += ConnectionHelpFinding(
                title = "Multiplayer is off on their account",
                issue = "Their Microsoft account doesn't allow online play. This is common on child accounts.",
                fix = "A parent can allow it in the Xbox privacy settings or in Microsoft Family Safety.",
            )
            ConnectionHelpSymptom.LAGGY -> causes += ConnectionHelpFinding(
                title = "The phone may be too busy",
                issue = "A phone running the server can lag when its CPU or memory is under pressure.",
                fix = "Lower the view distance in the server settings, and keep the phone cool and charging.",
                action = FindingAction.OPEN_SETTINGS,
                actionLabel = "Open server settings",
            )
            ConnectionHelpSymptom.DISCONNECTS -> causes += ConnectionHelpFinding(
                title = "The connection keeps dropping",
                issue = "Unstable Wi-Fi, mobile data or a VPN on this phone can break the connection for a moment.",
                fix = "Keep this phone on stable Wi-Fi and turn off VPN or ad-block apps while hosting.",
            )
            ConnectionHelpSymptom.UNKNOWN_HOST -> causes += ConnectionHelpFinding(
                title = "Their network can't find the address",
                issue = "Some networks and ad-block DNS settings block game addresses.",
                fix = "Check the spelling, then try mobile data, or turn off Private DNS and ad-block apps on their side.",
            )
            ConnectionHelpSymptom.NOT_LISTED -> if (location == ConnectionHelpLocation.SAME_WIFI) {
                causes += ConnectionHelpFinding(
                    title = "The Wi-Fi may keep devices apart",
                    issue = "Guest networks and some routers stop devices from seeing each other. On iPhone or iPad, Local Network permission must also be on.",
                    fix = "Use the server address instead, or a Wi-Fi that isn't a guest network. On iOS: Settings, Minecraft, turn on Local Network.",
                )
            }
            ConnectionHelpSymptom.TIMEOUT,
            ConnectionHelpSymptom.WORLD,
            ConnectionHelpSymptom.OTHER,
            null -> Unit
        }

        if (location == ConnectionHelpLocation.ELSEWHERE &&
            client != ConnectionHelpClient.CONSOLE &&
            addressStepNeeded(client, symptom) &&
            (addressCheck == null || addressCheck.outcome == AddressOutcome.CORRECT)
        ) {
            causes += ConnectionHelpFinding(
                title = "Check your router connection",
                issue = "The app can't test your router from here. Friends outside your Wi-Fi need port forwarding on your router, or a self-hosted FRP tunnel.",
                fix = "Forward port ${facts.port} to this phone in your router, or set up a tunnel in Network & Friends.",
                action = FindingAction.OPEN_NETWORK_ACCESS,
                actionLabel = "Open Network & Friends",
            )
        }

        val noCause = causes.isEmpty()
        val shownFindings = if (noCause) {
            listOf(
                ConnectionHelpFinding(
                    title = "Check the server console",
                    issue = "No other cause matched your answers. The console may show why the server rejected the connection.",
                    fix = "Open the server console and look for the latest errors or warnings.",
                    action = FindingAction.OPEN_CONSOLE,
                    actionLabel = "Open console",
                ),
            )
        } else {
            causes.toList()
        }
        val addressOk = addressCheck?.outcome == AddressOutcome.CORRECT
        val title = when {
            noCause -> RESULT_TITLE_NONE
            causes.size == 1 -> RESULT_TITLE_ONE
            else -> RESULT_TITLE_TWO
        }
        val subtitle = when {
            addressOk -> RESULT_SUBTITLE_ADDRESS_OK
            noCause -> RESULT_SUBTITLE_NONE
            else -> RESULT_SUBTITLE
        }
        return ConnectionHelpResult(
            title = title,
            subtitle = subtitle,
            showAddressOk = addressOk,
            findings = shownFindings,
            causeCount = if (noCause) 0 else causes.size,
            addressFinding = addressCheck?.finding,
        )
    }

    fun buildStuckSummary(
        facts: ConnectionHelpFacts,
        answers: ConnectionHelpAnswers,
    ): String {
        val lines = mutableListOf<String>()
        lines += "Server: ${facts.serverName.ifBlank { "(unnamed)" }}"
        lines += "Edition: ${if (facts.isJavaEdition) "Java Edition" else "Bedrock Edition"}"
        lines += "Status: ${statusLabel(facts.serverStatus)}"
        val host = facts.address?.trim()?.takeIf { isKnownAddress(it) }
        lines += if (host != null) "Address: $host:${facts.port}" else "Address: not known"
        val version = facts.minecraftVersion?.trim().orEmpty()
        if (version.isNotEmpty()) lines += "Server version: $version"
        answers.client?.let { lines += "Minecraft: ${it.title}" }
        answers.location?.let { lines += "Location: ${it.title}" }
        answers.symptom?.let { lines += "Symptom: ${it.title}" }
        if (answers.addressSkipped) {
            lines += "Address check: skipped"
        } else if (answers.typedAddress.isNotBlank()) {
            val typed = if (answers.client == ConnectionHelpClient.BEDROCK && answers.typedPort.isNotBlank()) {
                "${answers.typedAddress.trim()}:${answers.typedPort.trim()}"
            } else {
                answers.typedAddress.trim()
            }
            lines += "Typed address: $typed"
        }
        return lines.joinToString("\n")
    }

    private fun wrongPortResult(
        facts: ConnectionHelpFacts,
        client: ConnectionHelpClient,
        typedHostRaw: String,
        typedPortRaw: String,
        copyHost: String?,
    ): ConnectionHelpAddressResult {
        val hostForFix = copyHost?.takeIf { isKnownAddress(it) } ?: typedHostRaw.trim().ifBlank { "the server address" }
        val copyText = if (client == ConnectionHelpClient.BEDROCK) {
            copyHost?.takeIf { isKnownAddress(it) }
        } else {
            copyHost?.takeIf { isKnownAddress(it) }?.let { "$it:${facts.port}" }
        }
        val fix = if (client == ConnectionHelpClient.BEDROCK) {
            "In Add Server, enter Server Address $hostForFix and Port ${facts.port}."
        } else {
            "Use exactly this: $hostForFix:${facts.port}"
        }
        return ConnectionHelpAddressResult(
            outcome = AddressOutcome.WRONG_PORT,
            finding = ConnectionHelpFinding(
                title = "The port is wrong",
                issue = "They used port $typedPortRaw, but this server listens on ${facts.port}.",
                fix = fix,
                action = if (copyText != null) FindingAction.COPY_ADDRESS else null,
                actionLabel = if (copyText != null) correctAddressActionLabel(facts, client) else null,
                copyText = copyText,
            ),
            correctAddress = correctAddressForClient(facts, client),
        )
    }

    private fun correctAddressForClient(
        facts: ConnectionHelpFacts,
        client: ConnectionHelpClient,
    ): String? {
        val host = facts.address?.trim()?.takeIf { isKnownAddress(it) } ?: return null
        return if (client == ConnectionHelpClient.BEDROCK) host else "$host:${facts.port}"
    }

    private fun correctAddressFix(
        facts: ConnectionHelpFacts,
        client: ConnectionHelpClient,
    ): String {
        val host = facts.address?.trim()?.takeIf { isKnownAddress(it) } ?: "the server address"
        return if (client == ConnectionHelpClient.BEDROCK) {
            "In Add Server, enter Server Address $host and Port ${facts.port}."
        } else {
            "Use exactly this: $host:${facts.port}"
        }
    }

    private fun correctAddressAction(facts: ConnectionHelpFacts, client: ConnectionHelpClient): FindingAction? =
        if (correctAddressForClient(facts, client) != null) FindingAction.COPY_ADDRESS else null

    private fun correctAddressActionLabel(
        facts: ConnectionHelpFacts,
        client: ConnectionHelpClient,
    ): String? = if (correctAddressForClient(facts, client) != null) {
        if (client == ConnectionHelpClient.BEDROCK) "Copy server address" else "Copy correct address"
    } else {
        null
    }

    private fun normalizeHost(value: String): String =
        value.trim().trimEnd('.').trim { it == '[' || it == ']' }.lowercase()

    private fun isKnownAddress(value: String?): Boolean {
        val host = value?.trim().orEmpty()
        if (host.isEmpty()) return false
        return !host.equals("Unknown", ignoreCase = true) &&
            !host.equals("Not connected", ignoreCase = true) &&
            !host.equals("Unavailable", ignoreCase = true) &&
            !host.equals("0.0.0.0", ignoreCase = true)
    }

    private fun isLocalhost(host: String): Boolean =
        host == "localhost" || host == "127.0.0.1" || host == "::1"

    private fun looksLikeHostWithPort(raw: String): Boolean {
        val colon = raw.lastIndexOf(':')
        if (colon <= 0 || colon == raw.lastIndex) return false
        if (raw.indexOf(':') != colon) return false
        if (raw.startsWith("[")) return false
        val port = raw.substring(colon + 1).trim()
        return port.isNotEmpty() && port.all { it.isDigit() }
    }

    private fun isPrivateHost(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return false }
        val a = octets[0]
        val b = octets[1]
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val previous = IntArray(b.length + 1) { it }
        val current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = min(
                    min(current[j - 1] + 1, previous[j] + 1),
                    previous[j - 1] + cost,
                )
            }
            for (j in 0..b.length) previous[j] = current[j]
        }
        return previous[b.length]
    }
}