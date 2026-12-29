package com.example.multiplayer.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.NoRouteToHostException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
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

        const val CONNECT_TIMEOUT_MS = 5_000
        const val SELF_PROBE_TIMEOUT_MS = 300

        /**
         * Returns the best active `TRANSPORT_WIFI` [Network] handle if available.
         * Ensures Android 10–16 without internet routes private LAN TCP over Wi-Fi instead of cellular.
         */
        @Suppress("DEPRECATION")
        fun findActiveWifiNetwork(context: Context): Network? {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
            return runCatching {
                cm.allNetworks.firstOrNull { net ->
                    val caps = cm.getNetworkCapabilities(net)
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                }
            }.getOrNull()
        }

        /**
         * Returns the best local non-cellular, non-VPN, non-loopback private IPv4 address.
         * Checks `ConnectivityManager.getLinkProperties(wifiNetwork)?.linkAddresses` FIRST,
         * then falls back to `NetworkInterface` enumeration ranked by `LanAddressResolver`.
         */
        fun resolveLocalIpv4Address(context: Context? = null): String? {
            return try {
                val candidates = mutableListOf<LanAddressResolver.InterfaceCandidate>()
                if (context != null) {
                    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    val wifiNet = findActiveWifiNetwork(context)
                    if (cm != null && wifiNet != null) {
                        val linkProps = runCatching { cm.getLinkProperties(wifiNet) }.getOrNull()
                        val ifaceName = linkProps?.interfaceName ?: "wlan0"
                        linkProps?.linkAddresses.orEmpty().forEach { la ->
                            val addr = la.address
                            if (addr is Inet4Address) {
                                candidates += LanAddressResolver.InterfaceCandidate(
                                    interfaceName = ifaceName,
                                    ipAddress = addr.hostAddress.orEmpty(),
                                    fromActiveWifiLink = true,
                                    isLoopback = addr.isLoopbackAddress,
                                    isUp = true
                                )
                            }
                        }
                    }
                }
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                for (iface in interfaces) {
                    val isUp = runCatching { iface.isUp }.getOrDefault(false)
                    val isLoopback = runCatching { iface.isLoopback }.getOrDefault(true)
                    if (!isUp || isLoopback) continue
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            candidates += LanAddressResolver.InterfaceCandidate(
                                interfaceName = iface.name.orEmpty(),
                                ipAddress = addr.hostAddress.orEmpty(),
                                fromActiveWifiLink = false,
                                isLoopback = false,
                                isUp = true
                            )
                        }
                    }
                }
                LanAddressResolver.pickBestHostIpv4(candidates)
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
    private val outgoingChannels = ConcurrentHashMap<String, Channel<ByteArray>>()

    fun currentHostEndpointInfo(): Pair<String, Int>? {
        val ip = hostingIp ?: resolveLocalIpv4Address(appContext) ?: return null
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
                hostingPort = LanAddressResolver.resolveAdvertisedPort(server.localPort, FIXED_GAME_PORT)
                hostingIp = resolveLocalIpv4Address(appContext)

                // Accept loop starts immediately so the 300ms loopback self-probe passes cleanly.
                val acceptJob = scope.launch {
                    while (!server.isClosed && isActive) {
                        val socket = runCatching { server.accept() }.getOrNull() ?: break
                        // Ignore loopback self-probe sockets cleanly without registering as a player peer.
                        if (socket.inetAddress?.isLoopbackAddress == true) {
                            runCatching { socket.close() }
                            continue
                        }
                        val peerId = "lan_${UUID.randomUUID().toString().take(8)}"
                        attachSocket(peerId, "Player", socket)
                    }
                }

                // 300ms TCP loopback self-probe confirms listener is reachable before advertising.
                val selfProbeOk = runCatching {
                    Socket().use { probe ->
                        probe.tcpNoDelay = true
                        probe.connect(InetSocketAddress("127.0.0.1", hostingPort), SELF_PROBE_TIMEOUT_MS)
                    }
                    true
                }.getOrDefault(false)
                if (!selfProbeOk) {
                    _events.tryEmit(TransportEvent.Notice("Wi-Fi listener starting..."))
                }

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

                // 2) Start UDP Local Discovery Beacon with the ACTUAL bound port
                startUdpBeaconBroadcast(gameId, roomCode, hostingPort, hostName)

                acceptJob.join()
            } catch (_: Exception) {
                if (serverSocket?.isClosed == false) {
                    _events.tryEmit(
                        TransportEvent.Error(
                            message = "Local Wi-Fi listener stopped.",
                            recoverable = true,
                            action = ErrorAction.TRY_WIFI_DIRECT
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

    private fun createClientSocket(targetIp: String): Socket {
        if (LanAddressResolver.isPrivateLanIpv4(targetIp)) {
            val wifiNet = findActiveWifiNetwork(appContext)
            if (wifiNet != null) {
                val boundSocket = runCatching { wifiNet.socketFactory.createSocket() }.getOrNull()
                if (boundSocket != null) return boundSocket.apply { tcpNoDelay = true }
            }
        }
        return Socket().apply { tcpNoDelay = true }
    }

    private fun mapConnectError(e: Exception, ip: String, port: Int): String {
        return when (e) {
            is ConnectException ->
                "Host room is closed on $ip:$port. Ask them to open Create Room, or try Wi-Fi Direct."
            is SocketTimeoutException, is NoRouteToHostException ->
                "Cannot reach $ip on this Wi-Fi. Router isolation may be active — try Wi-Fi Direct."
            else ->
                "Could not reach $ip on port $port. Retry or use Wi-Fi Direct."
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
                    message = "Room address is no longer available. Scan again or use Wi-Fi Direct.",
                    recoverable = true,
                    action = ErrorAction.TRY_WIFI_DIRECT
                )
            )
            return
        }
        val targetIp = target.first.hostAddress.orEmpty()
        scope.launch {
            var socket: Socket? = null
            try {
                socket = createClientSocket(targetIp)
                socket.connect(InetSocketAddress(target.first, target.second), CONNECT_TIMEOUT_MS)
                attachSocket(room.endpointId, room.hostName, socket)
            } catch (e: Exception) {
                runCatching { socket?.close() }
                _events.tryEmit(
                    TransportEvent.Error(
                        message = mapConnectError(e, targetIp.ifBlank { room.hostName }, target.second),
                        recoverable = true,
                        action = ErrorAction.TRY_WIFI_DIRECT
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
            var socket: Socket? = null
            try {
                val addr = InetAddress.getByName(ip)
                socket = createClientSocket(ip)
                socket.connect(InetSocketAddress(addr, port), CONNECT_TIMEOUT_MS)
                resolvedEndpoints[endpointId] = addr to port
                attachSocket(endpointId, hostName, socket)
            } catch (e: Exception) {
                runCatching { socket?.close() }
                _events.tryEmit(
                    TransportEvent.Error(
                        message = mapConnectError(e, ip, port),
                        recoverable = true,
                        action = ErrorAction.TRY_WIFI_DIRECT
                    )
                )
            }
        }
    }

    private fun attachSocket(peerId: String, peerName: String, socket: Socket) {
        try {
            socket.tcpNoDelay = true
            val output = BufferedOutputStream(socket.getOutputStream())
            val input = BufferedInputStream(socket.getInputStream())
            val outChannel = Channel<ByteArray>(capacity = 64)
            sockets[peerId] = socket
            outgoingChannels[peerId] = outChannel
            _events.tryEmit(TransportEvent.PeerConnected(peerId, peerName))

            // Dedicated IO writer coroutine guarantees strict frame ordering without blocking callers.
            scope.launch {
                try {
                    for (frame in outChannel) {
                        LengthPrefixedFraming.writeFrame(output, frame)
                    }
                } catch (_: Exception) {
                    // Disconnect handled in finally
                } finally {
                    disconnectPeer(peerId)
                }
            }

            // Dedicated IO reader coroutine decodes 4-byte big-endian length-prefixed UTF-8 frames.
            scope.launch {
                try {
                    while (!socket.isClosed) {
                        val payload = LengthPrefixedFraming.readFrame(input) ?: break
                        _events.tryEmit(TransportEvent.BytesReceived(peerId, payload))
                    }
                } catch (_: Exception) {
                    // Normal disconnect or invalid frame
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
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return false
        val channel = outgoingChannels[endpointId] ?: return false
        val result = channel.trySend(bytes)
        if (result.isFailure) {
            if (result.isClosed) disconnectPeer(endpointId)
            return false
        }
        return true
    }

    override fun broadcastBytes(bytes: ByteArray) {
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return
        outgoingChannels.keys.toList().forEach { peerId -> sendBytes(peerId, bytes) }
    }

    override fun disconnectPeer(endpointId: String) {
        val removedSocket = sockets.remove(endpointId)
        val ch = outgoingChannels.remove(endpointId)
        ch?.close()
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
