package com.example.multiplayer.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.example.multiplayer.protocol.MAX_PAYLOAD_BYTES
import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Hardened Same Wi-Fi / Hotspot LAN transport combining:
 * 1) Wildcard TCP ServerSocket (0.0.0.0, reuseAddress=true) with 4-byte length-prefixed frames.
 * 2) Android NSD (_boardnest._tcp.) backed by WifiManager.MulticastLock("boardnest_nsd") & serialized resolves.
 * 3) UDP Local Discovery Beacon (port 47821, every 1.5s) so phones find each other even on hotspots where mDNS drops.
 * 4) Direct IP/Port connect helper for QR codes, deep links, and manual IP entry.
 */
class LocalLanTransport(
    context: Context
) : TransportLayer {

    companion object {
        const val SERVICE_TYPE = "_boardnest._tcp."
        const val FIXED_GAME_PORT = DiscoveryCodec.FIXED_GAME_PORT
        const val UDP_BEACON_PORT = DiscoveryCodec.DEFAULT_UDP_BEACON_PORT
        const val BEACON_INTERVAL_MS = 1_200L

        /**
         * Returns the best local non-loopback IPv4 address (preferring wlan/ap/p2p interfaces).
         */
        fun resolveLocalIpv4Address(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.lowercase()
                    val priority = when {
                        name.startsWith("p2p") -> 0
                        name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") -> 1
                        name.startsWith("eth") -> 2
                        else -> 3
                    }
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            candidates += priority to addr.hostAddress.orEmpty()
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second?.takeIf { JoinLinkParser.isValidIpv4(it) }
            } catch (_: Throwable) {
                null
            }
        }

        private fun resolveBroadcastAddresses(): List<InetAddress> {
            val result = linkedSetOf<InetAddress>()
            runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().forEach { iface ->
                    if (!iface.isUp || iface.isLoopback) return@forEach
                    iface.interfaceAddresses.forEach { ia ->
                        val bcast = ia.broadcast
                        if (bcast is Inet4Address) result += bcast
                    }
                }
            }
            runCatching { result += InetAddress.getByName("255.255.255.255") }
            return result.toList()
        }
    }

    override val transportType: TransportType = TransportType.LOCAL_LAN
    override val isAvailable: Boolean = true

    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resolveMutex = Mutex()
    private var multicastLock: WifiManager.MulticastLock? = null
    private var serverSocket: ServerSocket? = null
    private var hostingPort: Int = 0
    private var hostingIp: String? = null
    private var beaconSendJob: Job? = null
    private var beaconListenJob: Job? = null
    private var beaconListenSocket: DatagramSocket? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var discoveryGameId: String? = null

    private val resolvedEndpoints = ConcurrentHashMap<String, Pair<InetAddress, Int>>()
    private val sockets = ConcurrentHashMap<String, Socket>()
    private val outputs = ConcurrentHashMap<String, DataOutputStream>()

    fun currentHostEndpointInfo(): Pair<String, Int>? {
        val ip = hostingIp ?: resolveLocalIpv4Address() ?: return null
        val port = hostingPort
        return if (port in 1..65535) ip to port else null
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("boardnest_nsd")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    override fun startAdvertising(
        roomId: String,
        roomCode: String,
        hostName: String,
        gameId: String,
        maxPlayers: Int,
        hostAvatarStyle: Int,
        hostColorIndex: Int
    ) {
        stopAdvertising()
        acquireMulticastLock()

        scope.launch {
            try {
                // Bind fixed port 47821 first so IP-only & Secret Code joins need zero port input.
                val server = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress("0.0.0.0", FIXED_GAME_PORT))
                    }
                }.getOrElse {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress("0.0.0.0", 0))
                    }
                }
                serverSocket = server
                hostingPort = server.localPort
                hostingIp = resolveLocalIpv4Address()

                val encodedName = DiscoveryCodec.encodeEndpointName(
                    gameId = gameId,
                    roomCode = roomCode,
                    hostName = hostName
                )

                // 1) Register NSD mDNS service (best effort — UDP beacon backs it up)
                nsdManager?.let { mgr ->
                    runCatching {
                        val info = NsdServiceInfo().apply {
                            serviceName = encodedName
                            serviceType = SERVICE_TYPE
                            setPort(hostingPort)
                        }
                        val listener = object : NsdManager.RegistrationListener {
                            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                                _events.tryEmit(TransportEvent.Notice("Using local Wi-Fi link"))
                            }
                            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
                            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                        }
                        registrationListener = listener
                        mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
                    }
                }

                // 2) Start UDP Local Discovery Beacon every 1.5s
                startUdpBeaconBroadcast(gameId, roomCode, hostingPort, hostName)

                // 3) Accept incoming TCP peers
                while (!server.isClosed && isActive) {
                    val socket = server.accept()
                    val peerId = "lan_${UUID.randomUUID().toString().take(8)}"
                    attachSocket(peerId, "Player", socket)
                }
            } catch (_: Exception) {
                if (serverSocket?.isClosed == false) {
                    _events.tryEmit(
                        TransportEvent.Error(
                            message = "Local Wi-Fi listener stopped.",
                            recoverable = true,
                            action = ErrorAction.OPEN_WIFI_SETTINGS
                        )
                    )
                }
            }
        }
    }

    private fun startUdpBeaconBroadcast(gameId: String, roomCode: String, port: Int, hostName: String) {
        beaconSendJob?.cancel()
        val payload = DiscoveryCodec.encodeUdpBeacon(gameId, roomCode, port, hostName)
        val bytes = payload.toByteArray(Charsets.US_ASCII)
        beaconSendJob = scope.launch {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket().apply { broadcast = true }
                while (isActive && serverSocket?.isClosed == false) {
                    val targets = resolveBroadcastAddresses()
                    for (addr in targets) {
                        runCatching {
                            val packet = DatagramPacket(bytes, bytes.size, addr, UDP_BEACON_PORT)
                            socket.send(packet)
                        }
                    }
                    delay(BEACON_INTERVAL_MS)
                }
            } catch (_: Exception) {
                // Safe teardown
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    override fun stopAdvertising() {
        beaconSendJob?.cancel()
        beaconSendJob = null
        hostingPort = 0
        hostingIp = null
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        if (discoveryListener == null && beaconListenJob == null) {
            releaseMulticastLock()
        }
    }

    override fun startDiscovery(gameId: String) {
        stopDiscovery()
        discoveryGameId = gameId
        acquireMulticastLock()

        // 1) Start UDP beacon listener (works reliably on hotspots & routers that filter mDNS)
        startUdpBeaconListener(gameId)

        // 2) Start NSD mDNS discovery concurrently
        nsdManager?.let { mgr ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onDiscoveryStarted(serviceType: String) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (!serviceInfo.serviceType.contains("_boardnest")) return
                    scope.launch { resolveServiceSerialized(mgr, serviceInfo) }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val room = DiscoveryCodec.decodeEndpointName(
                        endpointId = serviceInfo.serviceName,
                        rawName = serviceInfo.serviceName,
                        transportType = TransportType.LOCAL_LAN
                    ) ?: return
                    resolvedEndpoints.remove(room.endpointId)
                    _events.tryEmit(TransportEvent.RoomLost(room.endpointId))
                }
            }
            discoveryListener = listener
            runCatching {
                mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }
    }

    private fun startUdpBeaconListener(expectedGameId: String) {
        beaconListenJob?.cancel()
        runCatching { beaconListenSocket?.close() }
        beaconListenJob = scope.launch {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(UDP_BEACON_PORT))
                }
                beaconListenSocket = socket
                val buf = ByteArray(512)
                while (isActive && !socket.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val senderIp = packet.address?.hostAddress ?: continue
                    val raw = String(packet.data, 0, packet.length, Charsets.US_ASCII)
                    val decoded = DiscoveryCodec.decodeUdpBeacon(
                        endpointId = "$senderIp:udp",
                        rawPayload = raw,
                        senderIp = senderIp,
                        transportType = TransportType.LOCAL_LAN,
                        expectedGameId = expectedGameId
                    ) ?: continue
                    val port = decoded.hostPort ?: continue
                    val epId = "$senderIp:$port"
                    resolvedEndpoints[epId] = packet.address to port
                    _events.tryEmit(TransportEvent.RoomFound(decoded.copy(endpointId = epId)))
                }
            } catch (_: Exception) {
                // Normal socket close on stopDiscovery
            } finally {
                runCatching { socket?.close() }
                if (beaconListenSocket === socket) beaconListenSocket = null
            }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceSerialized(mgr: NsdManager, info: NsdServiceInfo) {
        resolveMutex.withLock {
            runCatching {
                val resolveListener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val hostAddr: InetAddress = serviceInfo.host ?: return
                        val ip = hostAddr.hostAddress ?: return
                        val port = serviceInfo.port
                        val endpointId = "$ip:$port"
                        val room = DiscoveryCodec.decodeEndpointName(
                            endpointId = endpointId,
                            rawName = serviceInfo.serviceName,
                            transportType = TransportType.LOCAL_LAN,
                            expectedGameId = discoveryGameId
                        ) ?: return
                        resolvedEndpoints[endpointId] = hostAddr to port
                        _events.tryEmit(
                            TransportEvent.RoomFound(
                                room.copy(hostIp = ip, hostPort = port)
                            )
                        )
                    }
                }
                mgr.resolveService(info, resolveListener)
                delay(180L)
            }
        }
    }

    override fun stopDiscovery() {
        discoveryGameId = null
        beaconListenJob?.cancel()
        beaconListenJob = null
        runCatching { beaconListenSocket?.close() }
        beaconListenSocket = null
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        if (serverSocket == null && beaconSendJob == null) {
            releaseMulticastLock()
        }
    }

    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        val directIp = room.hostIp
        val directPort = room.hostPort
        if (directIp != null && directPort != null && directPort in 1..65535) {
            connectDirect(directIp, directPort, room.roomCode, room.gameId, room.hostName)
            return
        }
        val target = resolvedEndpoints[room.endpointId]
        if (target == null) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Room address is no longer available. Scan again.",
                    recoverable = true,
                    action = ErrorAction.RETRY
                )
            )
            return
        }
        scope.launch {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(target.first, target.second), 6_000)
                attachSocket(room.endpointId, room.hostName, socket)
            } catch (_: Exception) {
                _events.tryEmit(
                    TransportEvent.Error(
                        message = "Could not connect to ${room.hostName}. Check that both phones share the same Wi-Fi.",
                        recoverable = true,
                        action = ErrorAction.RETRY
                    )
                )
            }
        }
    }

    fun connectDirect(
        ip: String,
        port: Int,
        roomCode: String,
        gameId: String,
        hostName: String = "Host"
    ) {
        if (!JoinLinkParser.isValidIpv4(ip) || port !in 1..65535) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Enter a valid IPv4 address and port.",
                    recoverable = true,
                    action = ErrorAction.NONE
                )
            )
            return
        }
        val endpointId = "$ip:$port"
        scope.launch {
            try {
                val addr = InetAddress.getByName(ip)
                val socket = Socket()
                socket.connect(InetSocketAddress(addr, port), 6_000)
                resolvedEndpoints[endpointId] = addr to port
                attachSocket(endpointId, hostName, socket)
            } catch (_: Exception) {
                _events.tryEmit(
                    TransportEvent.Error(
                        message = "Could not reach $ip on port $port. Check Wi-Fi or hotspot.",
                        recoverable = true,
                        action = ErrorAction.RETRY
                    )
                )
            }
        }
    }

    private fun attachSocket(peerId: String, peerName: String, socket: Socket) {
        try {
            socket.tcpNoDelay = true
            val output = DataOutputStream(socket.getOutputStream())
            val input = DataInputStream(socket.getInputStream())
            sockets[peerId] = socket
            outputs[peerId] = output
            _events.tryEmit(TransportEvent.PeerConnected(peerId, peerName))
            scope.launch {
                try {
                    while (!socket.isClosed) {
                        val len = input.readInt()
                        if (len <= 0 || len > MAX_PAYLOAD_BYTES) {
                            _events.tryEmit(TransportEvent.Error("Oversized frame dropped"))
                            break
                        }
                        val bytes = ByteArray(len)
                        input.readFully(bytes)
                        _events.tryEmit(TransportEvent.BytesReceived(peerId, bytes))
                    }
                } catch (_: Exception) {
                    // Normal disconnect
                } finally {
                    disconnectPeer(peerId)
                }
            }
        } catch (_: Exception) {
            disconnectPeer(peerId)
        }
    }

    override fun cancelPendingConnection(endpointId: String?) {
        if (endpointId != null) disconnectPeer(endpointId)
    }

    override fun acceptConnection(endpointId: String) = Unit

    override fun rejectConnection(endpointId: String) {
        disconnectPeer(endpointId)
    }

    override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
        if (bytes.size > MAX_PAYLOAD_BYTES) return false
        val out = outputs[endpointId] ?: return false
        scope.launch {
            try {
                synchronized(out) {
                    out.writeInt(bytes.size)
                    out.write(bytes)
                    out.flush()
                }
            } catch (_: Exception) {
                disconnectPeer(endpointId)
            }
        }
        return true
    }

    override fun broadcastBytes(bytes: ByteArray) {
        if (bytes.size > MAX_PAYLOAD_BYTES) return
        outputs.keys.toList().forEach { peerId -> sendBytes(peerId, bytes) }
    }

    override fun disconnectPeer(endpointId: String) {
        val removedSocket = sockets.remove(endpointId)
        outputs.remove(endpointId)
        runCatching { removedSocket?.close() }
        if (removedSocket != null) {
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId, "Disconnected"))
        }
    }

    override fun stopAll() {
        stopAdvertising()
        stopDiscovery()
        sockets.keys.toList().forEach { disconnectPeer(it) }
        resolvedEndpoints.clear()
        releaseMulticastLock()
        scope.cancel()
    }
}
