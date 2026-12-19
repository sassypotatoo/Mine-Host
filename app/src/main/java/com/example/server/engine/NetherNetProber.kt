package com.example.server.engine

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import kotlin.text.toByteArray
import kotlin.math.min

/**
 * Represents a discovered Minecraft server on the LAN.
 * All fields are nullable because not all server types respond to all probe types.
 */
data class DiscoveredServer(
    val host: String,
    val port: Int,
    val serverType: ServerType,
    val responded: Boolean,
    val bedrockRakNet: BedrockServerPingResult? = null,
    val netherNet: NetherNetJoinResult? = null,
    val javaStatus: JavaStatusResult? = null,
    val error: String? = null,
    val lastProbedAt: Long = System.currentTimeMillis()
) {
    /** Whether this server is responding to any protocol */
    val isResponding: Boolean
        get() = responded || bedrockRakNet?.responded == true || netherNet?.responded == true || javaStatus != null
}

enum class ServerType {
    BEDROCK, JAVA, NETHERNET, UNKNOWN
}

/**
 * Caching result for server probe results.
 * Prevents redundant probes to the same host:port combination.
 */
data class ProbeCacheEntry(
    val result: DiscoveredServer,
    val cacheExpiryAt: Long
)

/**
 * NetherNet Prober with LAN network discovery capabilities.
 *
 * This class provides:
 * - LAN network discovery via UDP broadcast on BEDROCK_PORT (19132)
 * - Concurrent probe pool execution with configurable parallelism
 * - IPv4/IPv6 dual-stack support with bracket-aware Host headers
 * - Result caching to prevent redundant probes
 * - Support for Bedrock RakNet, NetherNet HTTP, and Java status protocols
 */
object NetherNetProber {
    private const val TAG = "NetherNetProber"

    // Discovery configuration
    private const val BEDROCK_PORT = 19132
    private const val RAKNET_PING_PORT = 19132
    private const val JAVA_QUERY_PORT = 25565
    private const val JELLY_PONG_PORT = 19132  // Used by some Bedrock servers

    // Discovery timeouts
    private const val DISCOVERY_TIMEOUT_MS = 1500L
    private const val PROBE_TIMEOUT_MS = 1500
    private const val DEFAULT_PARALLELISM = 8

    // Cache configuration
    private const val CACHE_TTL_MS = 10_000L  // 10 seconds cache

    // IP ranges for LAN discovery (private networks)
    private val PRIVATE_NETWORKS = listOf(
        NetworkRange("10.0.0.0", 8),
        NetworkRange("172.16.0.0", 12),
        NetworkRange("192.168.0.0", 16),
        NetworkRange("127.0.0.0", 8),
        NetworkRange("169.254.0.0", 16),  // Link-local
        NetworkRange("::1", 128),          // IPv6 loopback
        NetworkRange("fe80::", 64),         // IPv6 link-local
        NetworkRange("fc00::", 7),          // IPv6 unique local
        NetworkRange("fd00::", 8),          // IPv6 unique local
    )

    // Cache for probe results
    private val probeCache = ConcurrentHashMap<String, ProbeCacheEntry>()

    /**
     * Discover servers on the local LAN network.
     * Uses UDP broadcast to find Bedrock-like servers.
     *
     * @param context Android context for WiFi multicast lock
     * @param port The port to probe (default: 19132 for Bedrock)
     * @param timeoutMs Discovery timeout in milliseconds
     * @return List of discovered servers
     */
    suspend fun discoverOnLan(
        context: Context,
        port: Int = BEDROCK_PORT,
        timeoutMs: Long = DISCOVERY_TIMEOUT_MS
    ): List<DiscoveredServer> = withContext(Dispatchers.IO) {
        val discovered = mutableMapOf<String, DiscoveredServer>()
        var multicastLock: WifiManager.MulticastLock? = null

        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wifiManager.createMulticastLock("NetherNetProberDiscovery")
            if (multicastLock?.isHeld == false) {
                multicastLock.acquire()
            }

            // Get local IP addresses to determine our network
            val localAddresses = getLocalAddresses()

            // Discover via broadcast
            val broadcastResults = discoverViaBroadcast(port, timeoutMs)
            broadcastResults.forEach { server ->
                val key = "${server.host}:${server.port}"
                discovered[key] = server
            }

            // Also discover via mDNS (if available) or direct port scan
            val localSubnets = getLocalSubnets(localAddresses)
            localSubnets.forEach { subnet ->
                val scanResults = discoverViaPortScan(subnet, port, timeoutMs)
                scanResults.forEach { server ->
                    val key = "${server.host}:${server.port}"
                    if (key !in discovered) {
                        discovered[key] = server
                    }
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "LAN discovery failed", e)
        } finally {
            multicastLock?.release()
        }

        discovered.values.toList()
    }

    /**
     * Discover servers via UDP broadcast.
     */
    private suspend fun discoverViaBroadcast(port: Int, timeoutMs: Long): List<DiscoveredServer> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DiscoveredServer>()
        val socket = DatagramSocket()
        socket.broadcastPermission = true

        try {
            socket.soTimeout = timeoutMs.toInt()

            // Send a simple broadcast to trigger responses
            val broadcastAddress = InetAddress.getByName("255.255.255.255")
            val buffer = "MCHROME".toByteArray(Charsets.US_ASCII)  // Simple discovery packet
            val packet = DatagramPacket(buffer, buffer.size, broadcastAddress, port)
            socket.send(packet)

            // Listen for responses
            val responses = mutableListOf<DiscoveredServer>()
            val startTime = System.currentTimeMillis()

            while (System.currentTimeMillis() - startTime < timeoutMs) {
                val receiveBuffer = ByteArray(2048)
                val receivePacket = DatagramPacket(receiveBuffer, receiveBuffer.size)
                try {
                    socket.receive(receivePacket)
                    val host = receivePacket.address.hostString
                    val receivedPort = receivePacket.port

                    val server = DiscoveredServer(
                        host = host,
                        port = receivedPort,
                        serverType = serverTypeFromPort(receivedPort),
                        responded = true
                    )
                    responses.add(server)
                } catch (e: SocketTimeoutException) {
                    break
                }
            }

            responses.distinctBy { "${it.host}:${it.port}" }
        } catch (e: Exception) {
            Log.e(TAG, "Broadcast discovery error", e)
            emptyList()
        } finally {
            socket.close()
        }
    }

    /**
     * Discover servers via port scan of local subnets.
     */
    private suspend fun discoverViaPortScan(subnet: Subnet, port: Int, timeoutMs: Long): List<DiscoveredServer> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DiscoveredServer>()
        val hosts = subnet.hosts()

        // Use a semaphore to limit concurrent connections
        val semaphore = Semaphore(16)

        coroutineScope {
            hosts.map { host ->
                launch(Dispatchers.IO) {
                    semaphore.acquire()
                    try {
                        val server = probeServer(host, port, timeoutMs.toInt())
                        if (server.responded) {
                            results.add(server)
                        }
                    } catch (e: Exception) {
                        Log.d(TAG, "Port scan probe failed for $host:$port", e)
                    } finally {
                        semaphore.release()
                    }
                }
            }.awaitAll()
        }

        results
    }

    /**
     * Get all local IP addresses.
     */
    private fun getLocalAddresses(): List<InetAddress> {
        val addresses = mutableListOf<InetAddress>()
        val interfaces = NetworkInterface.getNetworkInterfaces()
        for (networkInterface in interfaces) {
            if (!networkInterface.isUp || networkInterface.isLoopback) continue
            val addr = networkInterface.inetAddresses.toList()
            addresses.addAll(addr)
        }
        return addresses
    }

    /**
     * Calculate local subnets from local IP addresses.
     */
    private fun getLocalSubnets(localAddresses: List<InetAddress>): List<Subnet> {
        val subnets = mutableListOf<Subnet>()

        for (addr in localAddresses) {
            when (addr) {
                is Inet4Address -> {
                    // Extract /24 subnet from the address
                    val parts = addr.hostAddress?.split(".") ?: continue
                    if (parts.size == 4) {
                        val network = "${parts[0]}.${parts[1]}.${parts[2]}.0"
                        subnets.add(Subnet(network, 24))
                    }
                }
                is Inet6Address -> {
                    // For IPv6, use link-local prefix
                    val network = addr.hostAddress?.substringBefore(":") + ":" + addr.hostAddress?.substringAfter(":")?.substringBefore(":")
                    subnets.add(Subnet(network, 64))
                }
            }
        }

        return subnets.distinct()
    }

    /**
     * Probe a single server with all available protocols.
     */
    suspend fun probeServer(host: String, port: Int, timeoutMs: Int = PROBE_TIMEOUT_MS): DiscoveredServer {
        val cacheKey = "$host:$port"

        // Check cache first
        val cachedEntry = probeCache[cacheKey]
        if (cachedEntry != null && cachedEntry.cacheExpiryAt > System.currentTimeMillis()) {
            return cachedEntry.result
        }

        val result = DiscoveredServer(
            host = host,
            port = port,
            serverType = serverTypeFromPort(port),
            responded = true
        )

        // Run all probes concurrently
        val deferredNetherNet = async {
            NetherNetHttpProbe.probe(host, port, timeoutMs).takeIf { it.responded }
        }
        val deferredJavaStatus = async {
            JavaStatusPingProbe.ping(host, port, timeoutMs).getOrNull()
        }
        val deferredRakNet = async {
            BedrockRakNetProbe.probe(port).takeIf { it.responded }
        }

        // Wait for all probes
        result.netherNet = deferredNetherNet.await()
        result.javaStatus = deferredJavaStatus.await()
        result.bedrockRakNet = deferredRakNet.await()

        // Update server type based on response
        if (result.netherNet?.responded == true) {
            result.serverType = ServerType.NETHERNET
        } else if (result.javaStatus != null) {
            result.serverType = ServerType.JAVA
        } else if (result.bedrockRakNet?.responded == true) {
            result.serverType = ServerType.BEDROCK
        } else {
            result.serverType = ServerType.UNKNOWN
        }

        // Update cache
        val cacheEntry = ProbeCacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        probeCache[cacheKey] = cacheEntry

        return result
    }

    /**
     * Probe a server with a specific protocol.
     */
    suspend fun probeServerConcurrent(
        host: String,
        port: Int,
        useNetherNet: Boolean = true,
        useJavaStatus: Boolean = true,
        useBedrockRakNet: Boolean = true,
        timeoutMs: Int = PROBE_TIMEOUT_MS
    ): DiscoveredServer {
        return withContext(Dispatchers.IO) {
            val result = DiscoveredServer(
                host = host,
                port = port,
                serverType = serverTypeFromPort(port),
                responded = true
            )

            val deferredNetherNet = if (useNetherNet) async {
                NetherNetHttpProbe.probe(host, port, timeoutMs).takeIf { it.responded }
            } else {
                CompletableDeferred(null)
            }

            val deferredJavaStatus = if (useJavaStatus) async {
                JavaStatusPingProbe.ping(host, port, timeoutMs).getOrNull()
            } else {
                CompletableDeferred(null)
            }

            val deferredRakNet = if (useBedrockRakNet) async {
                BedrockRakNetProbe.probe(port).takeIf { it.responded }
            } else {
                CompletableDeferred(null)
            }

            result.netherNet = deferredNetherNet.await()
            result.javaStatus = deferredJavaStatus.await()
            result.bedrockRakNet = deferredRakNet.await()

            // Update server type based on response
            if (result.netherNet?.responded == true) {
                result.serverType = ServerType.NETHERNET
            } else if (result.javaStatus != null) {
                result.serverType = ServerType.JAVA
            } else if (result.bedrockRakNet?.responded == true) {
                result.serverType = ServerType.BEDROCK
            } else {
                result.serverType = ServerType.UNKNOWN
                result.responded = false
            }

            result
        }
    }

    /**
     * Probe multiple servers concurrently.
     */
    suspend fun probeMultiple(
        servers: List<Pair<String, Int>>,
        parallelism: Int = DEFAULT_PARALLELISM,
        timeoutMs: Int = PROBE_TIMEOUT_MS
    ): List<DiscoveredServer> = withContext(Dispatchers.IO) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val semaphore = Semaphore(parallelism)
        val results = ConcurrentHashMap<String, DiscoveredServer>()

        servers.map { (host, port) ->
            scope.launch {
                semaphore.acquire()
                try {
                    val result = probeServer(host, port, timeoutMs)
                    results["$host:$port"] = result
                } catch (e: Exception) {
                    Log.e(TAG, "Probe failed for $host:$port", e)
                } finally {
                    semaphore.release()
                }
            }
        }.awaitAll()

        scope.cancel()

        results.values.toList()
    }

    /**
     * Clear the probe cache.
     */
    fun clearCache() {
        probeCache.clear()
    }

    /**
     * Get cached server info if available and not expired.
     */
    fun getCachedServer(host: String, port: Int): DiscoveredServer? {
        val cacheKey = "$host:$port"
        val entry = probeCache[cacheKey]
        return if (entry?.cacheExpiryAt ?: 0 > System.currentTimeMillis()) {
            entry.result
        } else {
            null
        }
    }

    /**
     * Determine server type based on port.
     */
    private fun serverTypeFromPort(port: Int): ServerType {
        return when (port) {
            19132, 19131, 19130, 25565 -> ServerType.BEDROCK
            25565 -> ServerType.JAVA
            else -> ServerType.UNKNOWN
        }
    }

    /**
     * Simple subnet representation for IP scanning.
     */
    private data class Subnet(val base: String, val prefix: Int) {
        fun hosts(): List<String> {
            // Simplified: return the base network
            // In a real implementation, this would enumerate all addresses
            return if (base.contains(".")) {
                // IPv4 /24 subnet
                val parts = base.split(".")[0..2]
                (1..254).map { "${parts.joinToString(".")}.$it" }
            } else {
                // IPv6 - simplified
                listOf(base)
            }
        }
    }
}