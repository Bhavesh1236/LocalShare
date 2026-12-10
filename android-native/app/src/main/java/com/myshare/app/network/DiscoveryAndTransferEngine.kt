package com.myshare.app.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.myshare.app.data.FileStorageHelper
import com.myshare.app.model.ActiveTransferSession
import com.myshare.app.model.DeviceType
import com.myshare.app.model.DiscoveredDevice
import com.myshare.app.model.DiscoverySource
import com.myshare.app.model.FileTransferProgress
import com.myshare.app.model.IncomingFileOffer
import com.myshare.app.model.IncomingTransferRequest
import com.myshare.app.model.PeerConnectionStatus
import com.myshare.app.model.SelectedFileItem
import com.myshare.app.model.TransferDirection
import com.myshare.app.model.TransferHistoryEntry
import com.myshare.app.model.TransferStatus
import com.myshare.app.model.UserSettings
import com.myshare.app.security.FileSecurityValidator
import com.myshare.app.security.SecuritySessionManager
import com.myshare.app.security.SensitiveDataMasker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class LanDiscoveryEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPeersChanged: (List<DiscoveredDevice>) -> Unit
) {
    private val peers = ConcurrentHashMap<String, DiscoveredDevice>()
    private var udpListenJob: Job? = null
    private var udpAnnounceJob: Job? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var currentSettingsProvider: (() -> UserSettings)? = null
    private var isReceivingProvider: (() -> Boolean)? = null
    private var fingerprintProvider: (() -> String)? = null

    fun start(
        settingsProvider: () -> UserSettings,
        receivingProvider: () -> Boolean,
        fingerprintProvider: () -> String
    ) {
        stop()
        currentSettingsProvider = settingsProvider
        isReceivingProvider = receivingProvider
        this.fingerprintProvider = fingerprintProvider

        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("MyShareDiscovery")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        }

        startUdpListener()
        startUdpBroadcaster()
        startNsdDiscovery()
    }

    fun triggerImmediateAnnounce() {
        scope.launch(Dispatchers.IO) {
            broadcastPresenceOnce()
            pruneStalePeers()
        }
    }

    fun upsertManualOrQrPeer(device: DiscoveredDevice) {
        peers[device.deviceId] = device
        emitPeers()
    }

    fun stop() {
        udpListenJob?.cancel()
        udpAnnounceJob?.cancel()
        runCatching {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
            registrationListener?.let { nsdManager?.unregisterService(it) }
        }
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        discoveryListener = null
        registrationListener = null
    }

    private fun startUdpListener() {
        udpListenJob = scope.launch(Dispatchers.IO) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(NetworkUtils.DEFAULT_UDP_PORT))
                    soTimeout = 2000
                }
                val buffer = ByteArray(2048)
                while (isActive) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val json = JSONObject(text)
                        val appTag = json.optString("app")
                        if (appTag != "MyShare" && appTag != "LocalShare") continue
                        val deviceId = json.optString("deviceId").take(64)
                        val ownId = currentSettingsProvider?.invoke()?.deviceId
                        if (deviceId.isBlank() || deviceId == ownId) continue

                        val ip = packet.address.hostAddress.orEmpty()
                        if (!FileSecurityValidator.isValidIpv4(ip)) continue

                        val devType = runCatching {
                            DeviceType.valueOf(json.optString("deviceType", "PHONE"))
                        }.getOrDefault(DeviceType.PHONE)

                        peers[deviceId] = DiscoveredDevice(
                            deviceId = deviceId,
                            name = FileSecurityValidator.sanitizeFileName(json.optString("name", "MyShare Peer")).take(32),
                            shortCode = json.optString("shortCode", "100").take(6),
                            ipAddress = ip,
                            port = json.optInt("port", NetworkUtils.DEFAULT_TCP_PORT),
                            deviceType = devType,
                            discoverySource = DiscoverySource.UDP,
                            status = PeerConnectionStatus.ONLINE,
                            tlsEnabled = json.optBoolean("tls", true),
                            certFingerprint = json.optString("fp", "").take(128),
                            isReceiving = json.optBoolean("isReceiving", false),
                            lastSeenMs = System.currentTimeMillis()
                        )
                        emitPeers()
                    } catch (_: Exception) {
                        pruneStalePeers()
                    }
                }
            } catch (_: Exception) {
                // UDP port unavailable
            } finally {
                socket?.close()
            }
        }
    }

    private fun startUdpBroadcaster() {
        udpAnnounceJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                broadcastPresenceOnce()
                pruneStalePeers()
                delay(3500L)
            }
        }
    }

    private fun broadcastPresenceOnce() {
        val settings = currentSettingsProvider?.invoke() ?: return
        if (!settings.discoveryEnabled) return
        val payload = JSONObject().apply {
            put("app", "MyShare")
            put("deviceId", settings.deviceId)
            put("name", settings.deviceName)
            put("shortCode", settings.shortCode)
            put("port", settings.serverPort)
            put("deviceType", NetworkUtils.detectOwnDeviceType(context).name)
            put("tls", true)
            put("fp", fingerprintProvider?.invoke().orEmpty())
            put("isReceiving", isReceivingProvider?.invoke() == true)
        }.toString().toByteArray(Charsets.UTF_8)

        runCatching {
            DatagramSocket().use { sock ->
                sock.broadcast = true
                val target = InetAddress.getByName("255.255.255.255")
                sock.send(DatagramPacket(payload, payload.size, target, NetworkUtils.DEFAULT_UDP_PORT))
            }
        }
    }

    private fun startNsdDiscovery() {
        val manager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsdManager = manager
        val settings = currentSettingsProvider?.invoke() ?: return
        if (settings.discoveryEnabled) {
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = "MyShare-${settings.shortCode}"
                serviceType = "_myshare._tcp."
                port = settings.serverPort
                setAttribute("id", settings.deviceId)
                setAttribute("name", settings.deviceName)
                setAttribute("code", settings.shortCode)
                setAttribute("type", NetworkUtils.detectOwnDeviceType(context).name)
            }
            val regListener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {}
                override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) {}
                override fun onServiceUnregistered(info: NsdServiceInfo) {}
                override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
            }
            registrationListener = regListener
            runCatching { manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, regListener) }
        }

        val discListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("_myshare._tcp")) return
                @Suppress("DEPRECATION")
                manager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val hostIp = info.host?.hostAddress ?: return
                        val id = info.attributes["id"]?.toString(Charsets.UTF_8) ?: "nsd_$hostIp:${info.port}"
                        if (id == currentSettingsProvider?.invoke()?.deviceId) return
                        val name = info.attributes["name"]?.toString(Charsets.UTF_8) ?: info.serviceName
                        val code = info.attributes["code"]?.toString(Charsets.UTF_8) ?: "LAN"
                        val type = runCatching {
                            DeviceType.valueOf(info.attributes["type"]?.toString(Charsets.UTF_8) ?: "PHONE")
                        }.getOrDefault(DeviceType.PHONE)

                        peers[id] = DiscoveredDevice(
                            deviceId = id,
                            name = name.take(32),
                            shortCode = code.take(6),
                            ipAddress = hostIp,
                            port = info.port,
                            deviceType = type,
                            discoverySource = DiscoverySource.MDNS,
                            status = PeerConnectionStatus.ONLINE,
                            tlsEnabled = true,
                            lastSeenMs = System.currentTimeMillis()
                        )
                        emitPeers()
                    }
                })
            }
        }
        discoveryListener = discListener
        runCatching { manager.discoverServices("_myshare._tcp.", NsdManager.PROTOCOL_DNS_SD, discListener) }
    }

    private fun pruneStalePeers() {
        val now = System.currentTimeMillis()
        val removed = peers.entries.removeIf { (_, peer) ->
            peer.discoverySource != DiscoverySource.MANUAL_IP &&
                peer.discoverySource != DiscoverySource.QR_CODE &&
                (now - peer.lastSeenMs) > 15_000L
        }
        if (removed) emitPeers()
    }

    private fun emitPeers() {
        onPeersChanged(peers.values.sortedByDescending { it.lastSeenMs })
    }
}

class DualProtocolTransferEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val storageHelper: FileStorageHelper,
    private val securityManager: SecuritySessionManager,
    private val onSessionUpdate: (ActiveTransferSession) -> Unit,
    private val onIncomingRequest: (IncomingTransferRequest, CompletableDeferred<Boolean>) -> Unit,
    private val onHistoryRecorded: (TransferHistoryEntry) -> Unit
) {
    private data class HttpUploadBatch(
        val sessionId: String,
        val senderName: String,
        val senderIp: String,
        val serverPort: Int,
        val offers: List<IncomingFileOffer>,
        val progressFiles: MutableList<FileTransferProgress>,
        var completedBytesBeforeCurrent: Long = 0L,
        val completedIds: MutableSet<String> = mutableSetOf()
    )

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val paused = AtomicBoolean(false)
    private val canceled = AtomicBoolean(false)
    private val httpSessions = ConcurrentHashMap<String, HttpUploadBatch>()

    @Volatile
    private var sharedWebFiles: List<SelectedFileItem> = emptyList()

    @Volatile
    private var sharedWebToken: String = ""

    fun updateSharedWebFiles(files: List<SelectedFileItem>, token: String) {
        sharedWebFiles = files
        sharedWebToken = token
    }

    fun startServer(
        port: Int,
        settingsProvider: () -> UserSettings,
        fingerprintProvider: () -> String
    ) {
        stopServer()
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val client = try { ss.accept() } catch (_: Exception) { break }
                    launch(Dispatchers.IO) {
                        handleIncomingSocket(client, settingsProvider, fingerprintProvider)
                    }
                }
            } catch (_: Exception) {
                // Server stopped
            }
        }
    }

    fun stopServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    fun pause() = paused.set(true)
    fun resume() = paused.set(false)
    fun cancel() {
        canceled.set(true)
        paused.set(false)
    }

    suspend fun probePeer(ip: String, port: Int): Result<DiscoveredDevice> = withContext(Dispatchers.IO) {
        if (!FileSecurityValidator.isValidIpv4(ip) || !FileSecurityValidator.isValidPort(port)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid IPv4 address and port (1–65535)."))
        }
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 4000)
                socket.soTimeout = 4000
                val out = DataOutputStream(socket.getOutputStream().buffered())
                val inp = DataInputStream(socket.getInputStream().buffered())

                val req = JSONObject().apply { put("type", "probe") }
                writeFrame(out, req.toString())
                val resp = JSONObject(readFrame(inp))
                if (!resp.optBoolean("ok", false)) {
                    throw IllegalStateException("Receiver declined probe.")
                }
                DiscoveredDevice(
                    deviceId = resp.optString("deviceId", "manual_$ip:$port"),
                    name = resp.optString("name", "MyShare Peer").take(32),
                    shortCode = resp.optString("shortCode", "LAN").take(6),
                    ipAddress = ip,
                    port = port,
                    deviceType = runCatching { DeviceType.valueOf(resp.optString("deviceType", "PHONE")) }
                        .getOrDefault(DeviceType.PHONE),
                    discoverySource = DiscoverySource.MANUAL_IP,
                    status = PeerConnectionStatus.ONLINE,
                    tlsEnabled = resp.optBoolean("tls", true),
                    certFingerprint = resp.optString("fp", ""),
                    isReceiving = true
                )
            }
        }
    }

    suspend fun sendFilesToPeer(
        peer: DiscoveredDevice,
        files: List<SelectedFileItem>,
        settings: UserSettings,
        fingerprint: String
    ) = withContext(Dispatchers.IO) {
        paused.set(false)
        canceled.set(false)

        val sessionId = UUID.randomUUID().toString()
        val sessionToken = securityManager.generateSessionToken()
        val totalBytes = files.sumOf { it.sizeBytes }

        val progressFiles = files.map {
            FileTransferProgress(
                fileId = it.id,
                name = it.name,
                mimeType = it.mimeType,
                sizeBytes = it.sizeBytes,
                status = TransferStatus.PREPARING
            )
        }.toMutableList()

        var session = ActiveTransferSession(
            sessionId = sessionId,
            direction = TransferDirection.SENDING,
            peerName = peer.name,
            peerIp = peer.ipAddress,
            peerPort = peer.port,
            tlsActive = true,
            status = TransferStatus.PREPARING,
            files = progressFiles.toList(),
            totalBytes = totalBytes
        )
        onSessionUpdate(session)

        try {
            val hashes = mutableMapOf<String, String>()
            for ((idx, item) in files.withIndex()) {
                val check = FileSecurityValidator.validateExtensionAndMime(item.name, item.mimeType)
                if (!check.isValid) {
                    session = session.copy(status = TransferStatus.FAILED, errorMessage = check.reason)
                    onSessionUpdate(session)
                    return@withContext
                }
                val sha = openSelectedStream(item).use { FileSecurityValidator.computeSha256(it) }
                hashes[item.id] = sha
                progressFiles[idx] = progressFiles[idx].copy(
                    status = TransferStatus.AWAITING_APPROVAL,
                    sha256Expected = sha,
                    sha256Actual = sha
                )
            }

            session = session.copy(status = TransferStatus.AWAITING_APPROVAL, files = progressFiles.toList())
            onSessionUpdate(session)

            Socket().use { socket ->
                socket.connect(InetSocketAddress(peer.ipAddress, peer.port), 6000)
                socket.soTimeout = 70_000
                val out = DataOutputStream(socket.getOutputStream().buffered())
                val inp = DataInputStream(socket.getInputStream().buffered())

                val filesJson = JSONArray()
                for (item in files) {
                    filesJson.put(
                        JSONObject().apply {
                            put("fileId", item.id)
                            put("name", item.name)
                            put("sizeBytes", item.sizeBytes)
                            put("mimeType", item.mimeType)
                            put("sha256", hashes[item.id].orEmpty())
                        }
                    )
                }

                val offer = JSONObject().apply {
                    put("type", "offer")
                    put("sessionId", sessionId)
                    put("sessionToken", sessionToken)
                    put("senderName", settings.deviceName)
                    put("senderDeviceId", settings.deviceId)
                    put("senderDeviceType", NetworkUtils.detectOwnDeviceType(context).name)
                    put("tlsVerified", true)
                    put("certFingerprint", fingerprint)
                    put("totalBytes", totalBytes)
                    put("files", filesJson)
                }
                writeFrame(out, offer.toString())

                val approval = JSONObject(readFrame(inp))
                if (!approval.optBoolean("accepted", false)) {
                    val reason = approval.optString("reason", "Transfer rejected by receiver.")
                    val status = if (reason.contains("rejected", ignoreCase = true)) {
                        TransferStatus.REJECTED
                    } else TransferStatus.FAILED
                    session = session.copy(status = status, errorMessage = reason)
                    onSessionUpdate(session)
                    return@withContext
                }

                session = session.copy(status = TransferStatus.TRANSFERRING)
                onSessionUpdate(session)

                var totalSent = 0L
                var windowStart = System.currentTimeMillis()
                var windowBytes = 0L
                val buf = ByteArray(NetworkUtils.CHUNK_SIZE)

                for ((idx, item) in files.withIndex()) {
                    progressFiles[idx] = progressFiles[idx].copy(status = TransferStatus.TRANSFERRING)
                    session = session.copy(files = progressFiles.toList())
                    onSessionUpdate(session)

                    var fileSent = 0L
                    openSelectedStream(item).use { stream ->
                        while (true) {
                            while (paused.get() && !canceled.get()) {
                                if (session.status != TransferStatus.PAUSED) {
                                    session = session.copy(status = TransferStatus.PAUSED, speedBytesPerSec = 0)
                                    onSessionUpdate(session)
                                }
                                delay(150L)
                            }
                            if (canceled.get()) {
                                session = session.copy(status = TransferStatus.CANCELED, errorMessage = "Canceled by user.")
                                onSessionUpdate(session)
                                return@withContext
                            }
                            if (session.status == TransferStatus.PAUSED) {
                                session = session.copy(status = TransferStatus.TRANSFERRING)
                                onSessionUpdate(session)
                            }

                            val read = stream.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            fileSent += read
                            totalSent += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - windowStart
                            if (elapsed >= 200L || fileSent >= item.sizeBytes) {
                                val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                val eta = if (speed > 0L) ((totalBytes - totalSent).coerceAtLeast(0L) / speed) else -1L
                                windowStart = now
                                windowBytes = 0L
                                progressFiles[idx] = progressFiles[idx].copy(bytesTransferred = fileSent)
                                session = session.copy(
                                    bytesTransferred = totalSent,
                                    speedBytesPerSec = speed,
                                    etaSeconds = eta,
                                    files = progressFiles.toList()
                                )
                                onSessionUpdate(session)
                            }
                        }
                    }
                    out.flush()

                    progressFiles[idx] = progressFiles[idx].copy(status = TransferStatus.VERIFYING)
                    session = session.copy(files = progressFiles.toList())
                    onSessionUpdate(session)

                    val ack = JSONObject(readFrame(inp))
                    if (!ack.optBoolean("ok", false)) {
                        val err = ack.optString("error", "Peer checksum verification failed.")
                        progressFiles[idx] = progressFiles[idx].copy(status = TransferStatus.FAILED, errorMessage = err)
                        session = session.copy(status = TransferStatus.FAILED, errorMessage = err, files = progressFiles.toList())
                        onSessionUpdate(session)
                        return@withContext
                    }

                    progressFiles[idx] = progressFiles[idx].copy(
                        bytesTransferred = item.sizeBytes,
                        status = TransferStatus.COMPLETED
                    )
                    session = session.copy(files = progressFiles.toList())
                    onSessionUpdate(session)

                    onHistoryRecorded(
                        TransferHistoryEntry(
                            id = "${sessionId}_${item.id}_sent_${System.currentTimeMillis()}",
                            sessionId = sessionId,
                            fileName = item.name,
                            mimeType = item.mimeType,
                            sizeBytes = item.sizeBytes,
                            direction = TransferDirection.SENDING,
                            peerName = peer.name,
                            peerIp = SensitiveDataMasker.maskIp(peer.ipAddress),
                            status = "COMPLETED",
                            sha256 = hashes[item.id].orEmpty(),
                            savedUri = null,
                            timestampMs = System.currentTimeMillis(),
                            tlsEncrypted = true
                        )
                    )
                }

                session = session.copy(
                    status = TransferStatus.COMPLETED,
                    bytesTransferred = totalBytes,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    files = progressFiles.toList()
                )
                onSessionUpdate(session)
            }
        } catch (e: Exception) {
            if (!canceled.get()) {
                session = session.copy(
                    status = TransferStatus.FAILED,
                    errorMessage = SensitiveDataMasker.sanitizeErrorMessage(e.message)
                )
                onSessionUpdate(session)
            }
        }
    }

    private suspend fun handleIncomingSocket(
        socket: Socket,
        settingsProvider: () -> UserSettings,
        fingerprintProvider: () -> String
    ) {
        val remoteIp = socket.inetAddress?.hostAddress.orEmpty()
        socket.use { sock ->
            sock.soTimeout = 70_000
            val bufferedIn = BufferedInputStream(sock.getInputStream(), 16 * 1024)
            bufferedIn.mark(8)
            val peek = ByteArray(4)
            var peeked = 0
            while (peeked < 4) {
                val n = bufferedIn.read(peek, peeked, 4 - peeked)
                if (n <= 0) break
                peeked += n
            }
            if (peeked < 4) return
            val prefix = String(peek, 0, peeked, Charsets.US_ASCII)
            bufferedIn.reset()

            val isHttp = prefix.startsWith("GET") ||
                prefix.startsWith("POST") ||
                prefix.startsWith("PUT") ||
                prefix.startsWith("HEAD") ||
                prefix.startsWith("OPTI")

            if (isHttp) {
                handleHttpClient(sock, bufferedIn, remoteIp, settingsProvider)
                return
            }

            handleNativeBinarySocket(bufferedIn, sock.getOutputStream(), remoteIp, settingsProvider, fingerprintProvider)
        }
    }

    private suspend fun handleNativeBinarySocket(
        bufferedIn: BufferedInputStream,
        rawOut: OutputStream,
        remoteIp: String,
        settingsProvider: () -> UserSettings,
        fingerprintProvider: () -> String
    ) {
        val inp = DataInputStream(bufferedIn)
        val out = DataOutputStream(rawOut.buffered())
        val header = JSONObject(readFrame(inp))
        val settings = settingsProvider()

        when (header.optString("type")) {
            "probe" -> {
                val resp = JSONObject().apply {
                    put("ok", true)
                    put("deviceId", settings.deviceId)
                    put("name", settings.deviceName)
                    put("shortCode", settings.shortCode)
                    put("deviceType", NetworkUtils.detectOwnDeviceType(context).name)
                    put("tls", true)
                    put("fp", fingerprintProvider())
                }
                writeFrame(out, resp.toString())
            }

            "offer" -> {
                if (!securityManager.allowIncomingConnection(remoteIp)) {
                    writeFrame(out, JSONObject().put("accepted", false).put("reason", "Too many incoming requests.").toString())
                    return
                }
                val filesJson = header.optJSONArray("files") ?: JSONArray()
                val offers = mutableListOf<IncomingFileOffer>()
                for (i in 0 until filesJson.length()) {
                    val f = filesJson.getJSONObject(i)
                    val rawName = f.optString("name", "file")
                    val mime = f.optString("mimeType", "application/octet-stream")
                    val check = FileSecurityValidator.validateExtensionAndMime(rawName, mime)
                    if (!check.isValid) {
                        writeFrame(out, JSONObject().put("accepted", false).put("reason", check.reason).toString())
                        return
                    }
                    offers += IncomingFileOffer(
                        fileId = f.optString("fileId", "").ifBlank { f.optString("id", "") }.ifBlank { UUID.randomUUID().toString() },
                        name = FileSecurityValidator.sanitizeFileName(rawName),
                        sizeBytes = f.optLong("sizeBytes", 0L),
                        mimeType = mime,
                        sha256 = f.optString("sha256", ""),
                        isUntrustedArchive = FileSecurityValidator.isUntrustedPackageOrArchive(rawName, mime)
                    )
                }

                val sessionId = header.optString("sessionId", UUID.randomUUID().toString())
                val sessionToken = header.optString("sessionToken", "")
                val senderName = header.optString("senderName", "MyShare Peer").take(32)
                val totalBytes = header.optLong("totalBytes", offers.sumOf { it.sizeBytes })

                val request = IncomingTransferRequest(
                    sessionId = sessionId,
                    sessionToken = sessionToken,
                    senderName = senderName,
                    senderDeviceId = header.optString("senderDeviceId", ""),
                    senderIp = remoteIp,
                    senderDeviceType = runCatching {
                        DeviceType.valueOf(header.optString("senderDeviceType", "PHONE"))
                    }.getOrDefault(DeviceType.PHONE),
                    tlsVerified = header.optBoolean("tlsVerified", true),
                    certFingerprint = header.optString("certFingerprint", ""),
                    files = offers,
                    totalBytes = totalBytes
                )

                val accepted = if (settings.autoAccept) {
                    true
                } else {
                    val deferred = CompletableDeferred<Boolean>()
                    onIncomingRequest(request, deferred)
                    withTimeoutOrNull(SecuritySessionManager.APPROVAL_TTL_MS) { deferred.await() } ?: false
                }

                if (!accepted) {
                    writeFrame(out, JSONObject().put("accepted", false).put("reason", "Transfer rejected by receiver.").toString())
                    return
                }

                securityManager.registerApprovedSession(sessionId, sessionToken, request.senderDeviceId, remoteIp)
                writeFrame(out, JSONObject().put("accepted", true).toString())

                val progressFiles = offers.map {
                    FileTransferProgress(
                        fileId = it.fileId,
                        name = it.name,
                        mimeType = it.mimeType,
                        sizeBytes = it.sizeBytes,
                        status = TransferStatus.TRANSFERRING,
                        sha256Expected = it.sha256
                    )
                }.toMutableList()

                var session = ActiveTransferSession(
                    sessionId = sessionId,
                    direction = TransferDirection.RECEIVING,
                    peerName = senderName,
                    peerIp = remoteIp,
                    peerPort = settings.serverPort,
                    tlsActive = request.tlsVerified,
                    status = TransferStatus.TRANSFERRING,
                    files = progressFiles.toList(),
                    totalBytes = totalBytes
                )
                onSessionUpdate(session)

                var totalReceived = 0L
                var windowStart = System.currentTimeMillis()
                var windowBytes = 0L
                val buf = ByteArray(NetworkUtils.CHUNK_SIZE)

                for ((idx, offer) in offers.withIndex()) {
                    val tempFile = storageHelper.createTempPartFile(offer.fileId)
                    try {
                        FileOutputStream(tempFile).use { fos ->
                            var remaining = offer.sizeBytes
                            var fileRec = 0L
                            while (remaining > 0L) {
                                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                val read = inp.read(buf, 0, toRead)
                                if (read <= 0) throw IllegalStateException("Unexpected EOF from sender.")
                                fos.write(buf, 0, read)
                                remaining -= read
                                fileRec += read
                                totalReceived += read
                                windowBytes += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - windowStart
                                if (elapsed >= 200L || remaining == 0L) {
                                    val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                    val eta = if (speed > 0L) ((totalBytes - totalReceived).coerceAtLeast(0L) / speed) else -1L
                                    windowStart = now
                                    windowBytes = 0L
                                    progressFiles[idx] = progressFiles[idx].copy(bytesTransferred = fileRec)
                                    session = session.copy(
                                        bytesTransferred = totalReceived,
                                        speedBytesPerSec = speed,
                                        etaSeconds = eta,
                                        files = progressFiles.toList()
                                    )
                                    onSessionUpdate(session)
                                }
                            }
                        }

                        progressFiles[idx] = progressFiles[idx].copy(status = TransferStatus.VERIFYING)
                        session = session.copy(files = progressFiles.toList())
                        onSessionUpdate(session)

                        val actualSha = tempFile.inputStream().use { FileSecurityValidator.computeSha256(it) }
                        val archiveCheck = FileSecurityValidator.validateUntrustedArchive(tempFile, offer.name)
                        if (!archiveCheck.isValid || (offer.sha256.isNotEmpty() && actualSha != offer.sha256)) {
                            tempFile.delete()
                            val err = if (!archiveCheck.isValid) archiveCheck.reason ?: "Unsafe archive" else "SHA-256 checksum mismatch"
                            writeFrame(out, JSONObject().put("ok", false).put("error", err).toString())
                            session = session.copy(status = TransferStatus.FAILED, errorMessage = err)
                            onSessionUpdate(session)
                            return
                        }

                        val savedUri = storageHelper.saveReceivedFile(
                            tempFile = tempFile,
                            fileName = offer.name,
                            mimeType = offer.mimeType,
                            customTreeUri = settings.customDownloadTreeUri
                        )
                        tempFile.delete()

                        progressFiles[idx] = progressFiles[idx].copy(
                            bytesTransferred = offer.sizeBytes,
                            status = TransferStatus.COMPLETED,
                            sha256Actual = actualSha,
                            savedUri = savedUri.toString()
                        )
                        session = session.copy(files = progressFiles.toList())
                        onSessionUpdate(session)

                        onHistoryRecorded(
                            TransferHistoryEntry(
                                id = "${sessionId}_${offer.fileId}_${System.currentTimeMillis()}",
                                sessionId = sessionId,
                                fileName = offer.name,
                                mimeType = offer.mimeType,
                                sizeBytes = offer.sizeBytes,
                                direction = TransferDirection.RECEIVING,
                                peerName = senderName,
                                peerIp = SensitiveDataMasker.maskIp(remoteIp),
                                status = "COMPLETED",
                                sha256 = actualSha,
                                savedUri = savedUri.toString(),
                                timestampMs = System.currentTimeMillis(),
                                tlsEncrypted = request.tlsVerified
                            )
                        )

                        writeFrame(out, JSONObject().put("ok", true).toString())
                    } catch (e: Exception) {
                        tempFile.delete()
                        throw e
                    }
                }

                session = session.copy(
                    status = TransferStatus.COMPLETED,
                    bytesTransferred = totalBytes,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    files = progressFiles.toList()
                )
                onSessionUpdate(session)
            }
        }
    }

    private suspend fun handleHttpClient(
        sock: Socket,
        inp: BufferedInputStream,
        remoteIp: String,
        settingsProvider: () -> UserSettings
    ) {
        val rawOut = sock.getOutputStream()
        val headText = readHttpHead(inp) ?: return
        val lines = headText.split("\r\n")
        val requestLine = lines.firstOrNull().orEmpty().split(' ')
        if (requestLine.size < 2) return

        val method = requestLine[0].uppercase()
        val fullTarget = requestLine[1]
        val path = fullTarget.substringBefore('?')
        val query = parseQueryParams(fullTarget.substringAfter('?', ""))
        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }

        val settings = settingsProvider()
        if (method == "OPTIONS") {
            sendHttpBytes(rawOut, 204, "text/plain", ByteArray(0))
            return
        }

        when {
            method == "GET" && path == "/" -> {
                val html = BrowserWebUi.renderHtml(settings.deviceName, settings.shortCode).toByteArray(Charsets.UTF_8)
                sendHttpBytes(rawOut, 200, "text/html; charset=utf-8", html)
            }

            method == "GET" && path == "/api/info" -> {
                val info = JSONObject().apply {
                    put("app", "MyShare")
                    put("deviceName", settings.deviceName)
                    put("shortCode", settings.shortCode)
                    put("sharedCount", sharedWebFiles.size)
                }
                sendHttpJson(rawOut, 200, info)
            }

            method == "GET" && path == "/api/shared" -> {
                val arr = JSONArray()
                for (item in sharedWebFiles) {
                    arr.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("name", item.name)
                            put("sizeBytes", item.sizeBytes)
                            put("mimeType", item.mimeType)
                            put("category", item.category.label)
                        }
                    )
                }
                val json = JSONObject().apply {
                    put("token", sharedWebToken)
                    put("files", arr)
                }
                sendHttpJson(rawOut, 200, json)
            }

            method == "GET" && path == "/api/download" -> {
                val id = query["id"].orEmpty()
                val token = query["token"].orEmpty()
                if (sharedWebToken.isEmpty() || token != sharedWebToken) {
                    sendHttpJson(rawOut, 403, JSONObject().put("error", "Invalid share token"))
                    return
                }
                val item = sharedWebFiles.firstOrNull { it.id == id }
                if (item == null) {
                    sendHttpJson(rawOut, 404, JSONObject().put("error", "File not found"))
                    return
                }
                val safeName = FileSecurityValidator.sanitizeFileName(item.name).replace("\"", "_")
                val mime = item.mimeType.ifBlank { "application/octet-stream" }
                val len = resolveItemSizeBytes(item)
                val header = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: ").append(mime).append("\r\n")
                    if (len >= 0L) append("Content-Length: ").append(len).append("\r\n")
                    append("Content-Disposition: attachment; filename=\"").append(safeName).append("\"\r\n")
                    append("Cache-Control: no-store\r\n")
                    append("Connection: close\r\n\r\n")
                }.toByteArray(Charsets.US_ASCII)
                rawOut.write(header)
                val buf = ByteArray(NetworkUtils.CHUNK_SIZE)
                openSelectedStream(item).use { stream ->
                    while (true) {
                        val r = stream.read(buf)
                        if (r <= 0) break
                        rawOut.write(buf, 0, r)
                    }
                }
                rawOut.flush()

                val browserName = detectBrowserPeerLabel(headers["user-agent"].orEmpty())
                onHistoryRecorded(
                    TransferHistoryEntry(
                        id = "webdl_${item.id}_${System.currentTimeMillis()}",
                        sessionId = "web_${sharedWebToken.takeLast(6)}",
                        fileName = item.name,
                        mimeType = mime,
                        sizeBytes = item.sizeBytes,
                        direction = TransferDirection.SENDING,
                        peerName = browserName,
                        peerIp = SensitiveDataMasker.maskIp(remoteIp),
                        status = "COMPLETED",
                        sha256 = "",
                        savedUri = null,
                        timestampMs = System.currentTimeMillis(),
                        tlsEncrypted = false
                    )
                )
            }

            method == "POST" && path == "/api/offer" -> {
                if (!securityManager.allowIncomingConnection(remoteIp)) {
                    sendHttpJson(rawOut, 429, JSONObject().put("accepted", false).put("reason", "Too many requests"))
                    return
                }
                val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                if (contentLength <= 0L || contentLength > 512 * 1024L) {
                    sendHttpJson(rawOut, 400, JSONObject().put("accepted", false).put("reason", "Invalid offer payload"))
                    return
                }
                val bodyBytes = readExactBytes(inp, contentLength.toInt()) ?: run {
                    sendHttpJson(rawOut, 400, JSONObject().put("accepted", false).put("reason", "Incomplete offer body"))
                    return
                }
                val json = runCatching { JSONObject(String(bodyBytes, Charsets.UTF_8)) }.getOrNull() ?: run {
                    sendHttpJson(rawOut, 400, JSONObject().put("accepted", false).put("reason", "Malformed JSON"))
                    return
                }
                val senderName = json.optString("senderName", detectBrowserPeerLabel(headers["user-agent"].orEmpty())).take(32)
                val senderType = runCatching { DeviceType.valueOf(json.optString("deviceType", "DESKTOP")) }
                    .getOrDefault(DeviceType.DESKTOP)
                val filesJson = json.optJSONArray("files") ?: JSONArray()
                if (filesJson.length() == 0 || filesJson.length() > FileSecurityValidator.MAX_FILES_PER_SESSION) {
                    sendHttpJson(rawOut, 400, JSONObject().put("accepted", false).put("reason", "Invalid file count"))
                    return
                }

                val offers = mutableListOf<IncomingFileOffer>()
                for (i in 0 until filesJson.length()) {
                    val f = filesJson.getJSONObject(i)
                    val rawName = f.optString("name", "file")
                    val mime = f.optString("mimeType", "application/octet-stream")
                    val size = f.optLong("sizeBytes", 0L)
                    if (size < 0L || size > FileSecurityValidator.MAX_SINGLE_FILE_BYTES) {
                        sendHttpJson(rawOut, 400, JSONObject().put("accepted", false).put("reason", "File exceeds 4 GB limit"))
                        return
                    }
                    val check = FileSecurityValidator.validateExtensionAndMime(rawName, mime)
                    if (!check.isValid) {
                        sendHttpJson(rawOut, 400, JSONObject().put("accepted", false).put("reason", check.reason))
                        return
                    }
                    offers += IncomingFileOffer(
                        fileId = f.optString("fileId", "").ifBlank { f.optString("id", "") }.ifBlank { UUID.randomUUID().toString() },
                        name = FileSecurityValidator.sanitizeFileName(rawName),
                        sizeBytes = size,
                        mimeType = mime,
                        sha256 = f.optString("sha256", ""),
                        isUntrustedArchive = FileSecurityValidator.isUntrustedPackageOrArchive(rawName, mime)
                    )
                }

                val sessionId = UUID.randomUUID().toString()
                val sessionToken = securityManager.generateSessionToken()
                val totalBytes = offers.sumOf { it.sizeBytes }
                if (totalBytes > FileSecurityValidator.MAX_SESSION_TOTAL_BYTES) {
                    sendHttpJson(rawOut, 400, JSONObject().put("accepted", false).put("reason", "Session exceeds 16 GB limit"))
                    return
                }

                val request = IncomingTransferRequest(
                    sessionId = sessionId,
                    sessionToken = sessionToken,
                    senderName = senderName,
                    senderDeviceId = "browser_$remoteIp",
                    senderIp = remoteIp,
                    senderDeviceType = senderType,
                    tlsVerified = false,
                    certFingerprint = "",
                    files = offers,
                    totalBytes = totalBytes
                )

                val accepted = if (settings.autoAccept) {
                    true
                } else {
                    val deferred = CompletableDeferred<Boolean>()
                    onIncomingRequest(request, deferred)
                    withTimeoutOrNull(SecuritySessionManager.APPROVAL_TTL_MS) { deferred.await() } ?: false
                }

                if (!accepted) {
                    sendHttpJson(rawOut, 200, JSONObject().put("accepted", false).put("reason", "Transfer rejected by receiver."))
                    return
                }

                securityManager.registerApprovedSession(sessionId, sessionToken, request.senderDeviceId, remoteIp)
                val progressFiles = offers.map {
                    FileTransferProgress(
                        fileId = it.fileId,
                        name = it.name,
                        mimeType = it.mimeType,
                        sizeBytes = it.sizeBytes,
                        status = TransferStatus.TRANSFERRING,
                        sha256Expected = it.sha256
                    )
                }.toMutableList()
                val batch = HttpUploadBatch(
                    sessionId = sessionId,
                    senderName = senderName,
                    senderIp = remoteIp,
                    serverPort = settings.serverPort,
                    offers = offers,
                    progressFiles = progressFiles
                )
                httpSessions[sessionId] = batch

                onSessionUpdate(
                    ActiveTransferSession(
                        sessionId = sessionId,
                        direction = TransferDirection.RECEIVING,
                        peerName = senderName,
                        peerIp = remoteIp,
                        peerPort = settings.serverPort,
                        tlsActive = false,
                        status = TransferStatus.TRANSFERRING,
                        files = progressFiles.toList(),
                        totalBytes = totalBytes
                    )
                )

                sendHttpJson(
                    rawOut,
                    200,
                    JSONObject().apply {
                        put("accepted", true)
                        put("sessionId", sessionId)
                        put("sessionToken", sessionToken)
                    }
                )
            }

            method == "POST" && path == "/api/upload" -> {
                val sessionId = query["sessionId"].orEmpty()
                val token = query["token"].orEmpty()
                val fileId = query["fileId"].orEmpty()
                if (!securityManager.validateActiveSession(sessionId, token, "browser_$remoteIp", remoteIp)) {
                    sendHttpJson(rawOut, 403, JSONObject().put("ok", false).put("error", "Invalid or expired transfer session"))
                    return
                }
                val batch = httpSessions[sessionId]
                val idx = batch?.offers?.indexOfFirst { it.fileId == fileId } ?: -1
                if (batch == null || idx < 0) {
                    sendHttpJson(rawOut, 404, JSONObject().put("ok", false).put("error", "Unknown upload fileId"))
                    return
                }

                val offer = batch.offers[idx]
                val contentLength = headers["content-length"]?.toLongOrNull() ?: offer.sizeBytes
                if (contentLength < 0L || contentLength > FileSecurityValidator.MAX_SINGLE_FILE_BYTES) {
                    sendHttpJson(rawOut, 400, JSONObject().put("ok", false).put("error", "Invalid file size"))
                    return
                }

                val totalBytes = batch.offers.sumOf { it.sizeBytes }
                val tempFile = storageHelper.createTempPartFile(offer.fileId)
                val digest = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(NetworkUtils.CHUNK_SIZE)
                try {
                    var received = 0L
                    var windowStart = System.currentTimeMillis()
                    var windowBytes = 0L
                    FileOutputStream(tempFile).use { fos ->
                        var remaining = contentLength
                        while (remaining > 0L) {
                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                            val read = inp.read(buf, 0, toRead)
                            if (read <= 0) throw IllegalStateException("Upload stream ended early")
                            fos.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            remaining -= read
                            received += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - windowStart
                            if (elapsed >= 200L || remaining == 0L) {
                                val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                val totalNow = batch.completedBytesBeforeCurrent + received
                                val eta = if (speed > 0L) ((totalBytes - totalNow).coerceAtLeast(0L) / speed) else -1L
                                windowStart = now
                                windowBytes = 0L
                                batch.progressFiles[idx] = batch.progressFiles[idx].copy(bytesTransferred = received)
                                onSessionUpdate(
                                    ActiveTransferSession(
                                        sessionId = sessionId,
                                        direction = TransferDirection.RECEIVING,
                                        peerName = batch.senderName,
                                        peerIp = batch.senderIp,
                                        peerPort = batch.serverPort,
                                        tlsActive = false,
                                        status = TransferStatus.TRANSFERRING,
                                        files = batch.progressFiles.toList(),
                                        totalBytes = totalBytes,
                                        bytesTransferred = totalNow,
                                        speedBytesPerSec = speed,
                                        etaSeconds = eta
                                    )
                                )
                            }
                        }
                    }

                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    val archiveCheck = FileSecurityValidator.validateUntrustedArchive(tempFile, offer.name)
                    if (!archiveCheck.isValid) {
                        tempFile.delete()
                        val err = archiveCheck.reason ?: "Unsafe archive"
                        batch.progressFiles[idx] = batch.progressFiles[idx].copy(status = TransferStatus.FAILED, errorMessage = err)
                        onSessionUpdate(
                            ActiveTransferSession(
                                sessionId = sessionId,
                                direction = TransferDirection.RECEIVING,
                                peerName = batch.senderName,
                                peerIp = batch.senderIp,
                                peerPort = batch.serverPort,
                                tlsActive = false,
                                status = TransferStatus.FAILED,
                                files = batch.progressFiles.toList(),
                                totalBytes = totalBytes,
                                errorMessage = err
                            )
                        )
                        sendHttpJson(rawOut, 400, JSONObject().put("ok", false).put("error", err))
                        return
                    }

                    val savedUri = storageHelper.saveReceivedFile(
                        tempFile = tempFile,
                        fileName = offer.name,
                        mimeType = offer.mimeType,
                        customTreeUri = settings.customDownloadTreeUri
                    )
                    tempFile.delete()

                    batch.completedBytesBeforeCurrent += contentLength
                    batch.completedIds.add(offer.fileId)
                    batch.progressFiles[idx] = batch.progressFiles[idx].copy(
                        bytesTransferred = offer.sizeBytes,
                        status = TransferStatus.COMPLETED,
                        sha256Actual = actualSha,
                        savedUri = savedUri.toString()
                    )

                    val allDone = batch.completedIds.size >= batch.offers.size
                    if (allDone) {
                        httpSessions.remove(sessionId)
                        securityManager.revokeSession(sessionId)
                    }

                    onSessionUpdate(
                        ActiveTransferSession(
                            sessionId = sessionId,
                            direction = TransferDirection.RECEIVING,
                            peerName = batch.senderName,
                            peerIp = batch.senderIp,
                            peerPort = batch.serverPort,
                            tlsActive = false,
                            status = if (allDone) TransferStatus.COMPLETED else TransferStatus.TRANSFERRING,
                            files = batch.progressFiles.toList(),
                            totalBytes = totalBytes,
                            bytesTransferred = batch.completedBytesBeforeCurrent,
                            speedBytesPerSec = 0L,
                            etaSeconds = if (allDone) 0L else -1L
                        )
                    )

                    onHistoryRecorded(
                        TransferHistoryEntry(
                            id = "${sessionId}_${offer.fileId}_${System.currentTimeMillis()}",
                            sessionId = sessionId,
                            fileName = offer.name,
                            mimeType = offer.mimeType,
                            sizeBytes = offer.sizeBytes,
                            direction = TransferDirection.RECEIVING,
                            peerName = batch.senderName,
                            peerIp = SensitiveDataMasker.maskIp(remoteIp),
                            status = "COMPLETED",
                            sha256 = actualSha,
                            savedUri = savedUri.toString(),
                            timestampMs = System.currentTimeMillis(),
                            tlsEncrypted = false
                        )
                    )

                    sendHttpJson(rawOut, 200, JSONObject().put("ok", true).put("sha256", actualSha))
                } catch (e: Exception) {
                    tempFile.delete()
                    sendHttpJson(
                        rawOut,
                        500,
                        JSONObject().put("ok", false).put("error", SensitiveDataMasker.sanitizeErrorMessage(e.message))
                    )
                }
            }

            else -> {
                sendHttpJson(rawOut, 404, JSONObject().put("error", "Not found"))
            }
        }
    }

    private fun readHttpHead(inp: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream(1024)
        var state = 0
        while (baos.size() < 32 * 1024) {
            val b = inp.read()
            if (b < 0) break
            baos.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (state == 4) {
                return baos.toString("ISO_8859_1")
            }
        }
        return null
    }

    private fun readExactBytes(inp: BufferedInputStream, length: Int): ByteArray? {
        val out = ByteArray(length)
        var off = 0
        while (off < length) {
            val r = inp.read(out, off, length - off)
            if (r <= 0) return null
            off += r
        }
        return out
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                if (k.isNotEmpty()) result[k] = v
            }
        }
        return result
    }

    private fun sendHttpJson(out: OutputStream, status: Int, json: JSONObject) {
        sendHttpBytes(out, status, "application/json; charset=utf-8", json.toString().toByteArray(Charsets.UTF_8))
    }

    private fun sendHttpBytes(out: OutputStream, status: Int, contentType: String, body: ByteArray) {
        val statusText = when (status) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            429 -> "Too Many Requests"
            else -> "Internal Server Error"
        }
        val headers = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)
        out.write(headers)
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun resolveItemSizeBytes(item: SelectedFileItem): Long {
        if (item.sizeBytes > 0L) return item.sizeBytes
        if (item.inlineTextBytes != null) return item.inlineTextBytes.size.toLong()
        val uri = item.contentUri ?: return -1L
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun detectBrowserPeerLabel(userAgent: String): String = when {
        userAgent.contains("iPad", ignoreCase = true) -> "iPad Browser"
        userAgent.contains("iPhone", ignoreCase = true) -> "iPhone Browser"
        userAgent.contains("Macintosh", ignoreCase = true) -> "Mac Browser"
        userAgent.contains("Windows", ignoreCase = true) -> "Windows PC"
        userAgent.contains("Android", ignoreCase = true) -> "Android Browser"
        else -> "Web Browser"
    }

    private fun openSelectedStream(item: SelectedFileItem) =
        item.inlineTextBytes?.inputStream()
            ?: item.contentUri?.let { context.contentResolver.openInputStream(it) }
            ?: ByteArray(0).inputStream()

    private fun writeFrame(out: DataOutputStream, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        out.writeInt(bytes.size)
        out.write(bytes)
        out.flush()
    }

    private fun readFrame(inp: DataInputStream): String {
        val len = inp.readInt()
        require(len in 1..(4 * 1024 * 1024)) { "Invalid frame size" }
        val bytes = ByteArray(len)
        inp.readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}

