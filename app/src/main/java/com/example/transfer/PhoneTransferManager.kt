package com.example.transfer

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.example.data.ServerProfile
import com.example.data.ServerProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface PhoneTransferSendState {
    data object Idle : PhoneTransferSendState
    data class Packaging(val serverName: String) : PhoneTransferSendState
    data class Waiting(
        val serverName: String,
        val deviceName: String,
        val code: String,
        val note: String? = null,
    ) : PhoneTransferSendState
    data class Connected(val serverName: String, val deviceName: String) : PhoneTransferSendState
    data class Sending(val serverName: String, val sentBytes: Long, val totalBytes: Long) : PhoneTransferSendState
    data class Completed(val serverName: String) : PhoneTransferSendState
    data class Failed(val message: String) : PhoneTransferSendState
}

sealed interface PhoneTransferReceiveState {
    data object Idle : PhoneTransferReceiveState
    data object Discovering : PhoneTransferReceiveState
    data class Connecting(val serviceName: String) : PhoneTransferReceiveState
    data class Receiving(val serverName: String, val receivedBytes: Long, val totalBytes: Long) : PhoneTransferReceiveState
    data class Importing(val serverName: String) : PhoneTransferReceiveState
    data class Completed(val profileName: String, val profileId: String) : PhoneTransferReceiveState
    data class Failed(val message: String) : PhoneTransferReceiveState
}

data class DiscoveredTransfer(
    val serviceName: String,
    val displayName: String,
    val host: InetAddress,
    val port: Int,
)

/**
 * Real device-to-device server transfer over the local network. The sending phone
 * advertises a temporary TCP endpoint through Android NSD and requires a one-time
 * pairing code before streaming a verified server archive. No cloud service is used.
 */
class PhoneTransferManager(
    context: Context,
    private val profileRepository: ServerProfileRepository,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cacheRoot = File(appContext.cacheDir, "phone_transfer").apply { mkdirs() }
    private val secureRandom = SecureRandom()
    private val resolveMutex = Mutex()

    private val _sendState = kotlinx.coroutines.flow.MutableStateFlow<PhoneTransferSendState>(PhoneTransferSendState.Idle)
    val sendState = _sendState

    private val _receiveState = kotlinx.coroutines.flow.MutableStateFlow<PhoneTransferReceiveState>(PhoneTransferReceiveState.Idle)
    val receiveState = _receiveState

    private val _devices = kotlinx.coroutines.flow.MutableStateFlow<List<DiscoveredTransfer>>(emptyList())
    val devices = _devices

    private var sendJob: Job? = null
    private var receiveJob: Job? = null
    private var serverSocket: ServerSocket? = null
    @Volatile private var activeSendWorkDir: File? = null
    @Volatile private var activeRegistrationListener: NsdManager.RegistrationListener? = null
    @Volatile private var activeDiscoveryListener: NsdManager.DiscoveryListener? = null
    @Volatile private var discoveryToken: Any? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val resolvedServices = ConcurrentHashMap<String, DiscoveredTransfer>()

    fun startSend(profileId: String) {
        stopSend()
        sendJob = scope.launch {
            val profile = profileRepository.getProfile(profileId)
                ?: profileRepository.profiles.value.firstOrNull { it.id == profileId }
            if (profile == null) {
                _sendState.value = PhoneTransferSendState.Failed("Server profile not found")
                return@launch
            }
            val transferId = UUID.randomUUID().toString()
            val workDir = File(cacheRoot, "send-$transferId").apply { mkdirs() }
            activeSendWorkDir = workDir
            try {
                _sendState.value = PhoneTransferSendState.Packaging(profile.name)
                val archiveFile = File(workDir, "server.zip")
                val archiveInfo = try {
                    withContext(Dispatchers.IO) {
                        TransferArchive.buildArchive(File(profile.serverDirectory), archiveFile)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    _sendState.value = PhoneTransferSendState.Failed(
                        error.message ?: "Could not package the server for transfer",
                    )
                    return@launch
                }

                val socket = try {
                    withContext(Dispatchers.IO) {
                        ServerSocket().apply {
                            reuseAddress = true
                            bind(InetSocketAddress(0))
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    _sendState.value = PhoneTransferSendState.Failed(
                        error.message ?: "Could not open a local transfer port",
                    )
                    return@launch
                }
                serverSocket = socket

                val code = (100_000 + secureRandom.nextInt(900_000)).toString()
                val deviceName = localDeviceName()
                val serviceName = buildServiceName(profile.name, transferId)
                val hello = TransferHello(
                    transferId = transferId,
                    deviceName = deviceName,
                    serverName = profile.name,
                    archiveBytes = archiveInfo.archiveBytes,
                    archiveSha256 = archiveInfo.archiveSha256,
                )
                _sendState.value = PhoneTransferSendState.Waiting(profile.name, deviceName, code)
                registerService(serviceName, socket.localPort) { message ->
                    if (_sendState.value !is PhoneTransferSendState.Completed) {
                        _sendState.value = PhoneTransferSendState.Failed(message)
                    }
                    runCatching { socket.close() }
                }

                withContext(Dispatchers.IO) {
                    try {
                        while (isActive) {
                            val client = try {
                                socket.accept()
                            } catch (error: Exception) {
                                break
                            }
                            client.use { connection ->
                                val result = TransferServerSession.serve(
                                    socket = connection,
                                    expectedCode = code,
                                    hello = hello,
                                    archiveFile = archiveFile,
                                    onAuthenticated = { receiverName ->
                                        _sendState.value = PhoneTransferSendState.Connected(profile.name, receiverName)
                                    },
                                    onProgress = { sent, total ->
                                        _sendState.value = PhoneTransferSendState.Sending(profile.name, sent, total)
                                    },
                                )
                                when (result) {
                                    TransferServerResult.Completed -> {
                                        _sendState.value = PhoneTransferSendState.Completed(profile.name)
                                        break
                                    }
                                    is TransferServerResult.Denied -> {
                                        _sendState.value = PhoneTransferSendState.Waiting(
                                            serverName = profile.name,
                                            deviceName = deviceName,
                                            code = code,
                                            note = result.reason,
                                        )
                                    }
                                    is TransferServerResult.Failed -> {
                                        _sendState.value = PhoneTransferSendState.Failed(result.message)
                                        break
                                    }
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        _sendState.value = PhoneTransferSendState.Failed(
                            error.message ?: "Transfer connection failed",
                        )
                    }
                }
            } finally {
                closeSendResources()
            }
        }
    }

    fun stopSend() {
        sendJob?.cancel()
        sendJob = null
        closeSendResources()
        _sendState.value = PhoneTransferSendState.Idle
    }

    fun startDiscovery() {
        if (activeDiscoveryListener != null) {
            if (_receiveState.value is PhoneTransferReceiveState.Idle) {
                _receiveState.value = PhoneTransferReceiveState.Discovering
            }
            return
        }
        val token = Any()
        discoveryToken = token
        resolvedServices.clear()
        _devices.value = emptyList()
        _receiveState.value = PhoneTransferReceiveState.Discovering
        acquireMulticastLock()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val typeMatches = serviceInfo.serviceType?.trimEnd('.') ==
                    TransferProtocol.SERVICE_TYPE.trimEnd('.')
                if (!typeMatches) return
                val serviceName = serviceInfo.serviceName ?: return
                scope.launch {
                    resolveMutex.withLock {
                        if (discoveryToken !== token) return@withLock
                        val resolved = resolveService(serviceInfo) ?: return@withLock
                        if (discoveryToken !== token) return@withLock
                        resolvedServices[serviceName] = resolved
                        publishDevices()
                    }
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                if (discoveryToken !== token) return
                val serviceName = serviceInfo.serviceName ?: return
                resolvedServices.remove(serviceName)
                publishDevices()
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (discoveryToken !== token) return
                cleanupDiscovery(token)
                _devices.value = emptyList()
                _receiveState.value = PhoneTransferReceiveState.Failed(
                    "Local device discovery could not start (error $errorCode)",
                )
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "NSD stop discovery failed: $errorCode")
            }
        }
        activeDiscoveryListener = listener
        try {
            nsd.discoverServices(TransferProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (error: Exception) {
            cleanupDiscovery(token)
            _devices.value = emptyList()
            _receiveState.value = PhoneTransferReceiveState.Failed(
                error.message ?: "Local device discovery could not start",
            )
        }
    }

    fun stopDiscovery() {
        val token = discoveryToken
        if (token != null) cleanupDiscovery(token)
        if (_receiveState.value is PhoneTransferReceiveState.Discovering) {
            _receiveState.value = PhoneTransferReceiveState.Idle
        }
    }

    fun receive(device: DiscoveredTransfer, pairingCode: String) {
        val code = pairingCode.trim()
        if (code.isBlank()) {
            _receiveState.value = PhoneTransferReceiveState.Failed("Enter the pairing code shown on the sending phone")
            return
        }
        receiveJob?.cancel()
        receiveJob = scope.launch {
            val workDir = File(cacheRoot, "recv-${UUID.randomUUID()}").apply { mkdirs() }
            try {
                _receiveState.value = PhoneTransferReceiveState.Connecting(device.displayName)
                var activeHello: TransferHello? = null
                val outcome = withContext(Dispatchers.IO) {
                    try {
                        Socket().use { socket ->
                            socket.connect(InetSocketAddress(device.host, device.port), CONNECT_TIMEOUT_MS)
                            TransferClientSession.receive(
                                socket = socket,
                                pairingCode = code,
                                deviceName = localDeviceName(),
                                destinationArchive = File(workDir, "incoming.zip"),
                                onHello = { hello ->
                                    activeHello = hello
                                    _receiveState.value = PhoneTransferReceiveState.Receiving(
                                        serverName = hello.serverName,
                                        receivedBytes = 0L,
                                        totalBytes = hello.archiveBytes,
                                    )
                                },
                                onProgress = { received, total ->
                                    activeHello?.let { hello ->
                                        _receiveState.value = PhoneTransferReceiveState.Receiving(
                                            serverName = hello.serverName,
                                            receivedBytes = received,
                                            totalBytes = total,
                                        )
                                    }
                                },
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        TransferReceiveResult.Failed(error.message ?: "Could not connect to the sending phone")
                    }
                }
                when (outcome) {
                    is TransferReceiveResult.Denied -> {
                        _receiveState.value = PhoneTransferReceiveState.Failed(outcome.reason)
                    }
                    is TransferReceiveResult.Failed -> {
                        _receiveState.value = PhoneTransferReceiveState.Failed(outcome.message)
                    }
                    is TransferReceiveResult.Success -> {
                        _receiveState.value = PhoneTransferReceiveState.Importing(outcome.hello.serverName)
                        val profile = withContext(Dispatchers.IO) {
                            val extracted = TransferArchive.extractArchive(
                                archiveFile = outcome.archiveFile,
                                destinationDir = File(workDir, "server"),
                            )
                            profileRepository.importTransferredProfile(
                                sourceMetadata = extracted.profileJson,
                                stagedDirectory = File(workDir, "server"),
                            ).getOrThrow()
                        }
                        val imported: ServerProfile = profile
                        _receiveState.value = PhoneTransferReceiveState.Completed(
                            profileName = imported.name,
                            profileId = imported.id,
                        )
                        stopDiscovery()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _receiveState.value = PhoneTransferReceiveState.Failed(
                    error.message ?: "The transfer could not be completed",
                )
            } finally {
                runCatching { workDir.deleteRecursively() }
            }
        }
    }

    fun resetReceive() {
        receiveJob?.cancel()
        receiveJob = null
        _receiveState.value = if (activeDiscoveryListener != null) {
            PhoneTransferReceiveState.Discovering
        } else {
            PhoneTransferReceiveState.Idle
        }
    }

    fun close() {
        stopSend()
        receiveJob?.cancel()
        receiveJob = null
        stopDiscovery()
    }

    private suspend fun resolveService(serviceInfo: NsdServiceInfo): DiscoveredTransfer? {
        return kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            val callback = object : NsdManager.ResolveListener {
                @Suppress("DEPRECATION")
                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    if (!continuation.isActive) return
                    val host = resolved.host
                    val port = resolved.port
                    if (host == null || port <= 0) {
                        continuation.resume(null)
                        return
                    }
                    val name = resolved.serviceName ?: serviceInfo.serviceName ?: "MineHost transfer"
                    continuation.resume(
                        DiscoveredTransfer(
                            serviceName = name,
                            displayName = displayNameFrom(name),
                            host = host,
                            port = port,
                        ),
                    )
                }

                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            }
            try {
                @Suppress("DEPRECATION")
                nsd.resolveService(serviceInfo, callback)
            } catch (error: Exception) {
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }
    }

    private fun publishDevices() {
        if (activeDiscoveryListener == null) return
        _devices.value = resolvedServices.values.sortedBy { it.displayName.lowercase() }
    }

    private fun registerService(
        serviceName: String,
        port: Int,
        onFailure: (String) -> Unit,
    ) {
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName
            serviceType = TransferProtocol.SERVICE_TYPE
            this.port = port
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                if (activeRegistrationListener === this) {
                    onFailure("Could not announce this phone on the local network (error $errorCode)")
                }
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        activeRegistrationListener = listener
        try {
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (error: Exception) {
            activeRegistrationListener = null
            onFailure(error.message ?: "Could not announce this phone on the local network")
        }
    }

    private fun cleanupDiscovery(token: Any) {
        if (discoveryToken !== token) return
        discoveryToken = null
        val listener = activeDiscoveryListener
        activeDiscoveryListener = null
        if (listener != null) {
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
        releaseMulticastLock()
        _devices.value = emptyList()
    }

    private fun closeSendResources() {
        val socket = serverSocket
        serverSocket = null
        runCatching { socket?.close() }
        unregisterService()
        val workDir = activeSendWorkDir
        activeSendWorkDir = null
        if (workDir != null) runCatching { workDir.deleteRecursively() }
    }

    private fun unregisterService() {
        val listener = activeRegistrationListener
        activeRegistrationListener = null
        if (listener != null) {
            mainHandler.post { runCatching { nsd.unregisterService(listener) } }
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lock = wifi?.createMulticastLock("minehost-phone-transfer")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }
    }

    private fun releaseMulticastLock() {
        val lock = multicastLock
        multicastLock = null
        runCatching {
            if (lock?.isHeld == true) lock.release()
        }
    }

    private fun localDeviceName(): String {
        val stored = runCatching {
            Settings.Global.getString(appContext.contentResolver, Settings.Global.DEVICE_NAME)
        }.getOrNull()
        return stored?.takeIf { it.isNotBlank() }
            ?: Build.MODEL?.takeIf { it.isNotBlank() }
            ?: "Android phone"
    }

    private fun buildServiceName(serverName: String, transferId: String): String {
        val safe = serverName.trim()
            .replace(Regex("[^A-Za-z0-9_-]+"), "-")
            .trim('-')
            .take(28)
            .ifBlank { "Server" }
        val suffix = transferId.replace("-", "").take(6)
        return "MineHost-$safe-$suffix"
    }

    private fun displayNameFrom(serviceName: String): String {
        val withoutPrefix = serviceName.removePrefix("MineHost-")
        val lastDash = withoutPrefix.lastIndexOf('-')
        return if (lastDash > 0) withoutPrefix.substring(0, lastDash) else withoutPrefix
    }

    companion object {
        private const val TAG = "PhoneTransfer"
        private const val CONNECT_TIMEOUT_MS = 10_000
    }
}
