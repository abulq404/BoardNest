package com.example.multiplayer.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.example.multiplayer.protocol.MAX_PAYLOAD_BYTES
import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Fallback local Wi-Fi transport using Android NSD (_boardnest._tcp.) and
 * 4-byte length-prefixed UTF-8 JSON TCP sockets (<= 64 KB per frame).
 */
class LocalLanTransport(
    context: Context
) : TransportLayer {

    companion object {
        const val SERVICE_TYPE = "_boardnest._tcp."
    }

    override val transportType: TransportType = TransportType.LOCAL_LAN
    override val isAvailable: Boolean = true

    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var discoveryGameId: String? = null

    private val resolvedEndpoints = ConcurrentHashMap<String, Pair<InetAddress, Int>>()
    private val sockets = ConcurrentHashMap<String, Socket>()
    private val outputs = ConcurrentHashMap<String, DataOutputStream>()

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
        val mgr = nsdManager ?: run {
            _events.tryEmit(TransportEvent.Error("Local Wi-Fi discovery unavailable"))
            return
        }
        scope.launch {
            try {
                val server = ServerSocket(0)
                serverSocket = server
                val port = server.localPort
                val encodedName = TransportLayer.encodeAdvertisedName(
                    roomCode = roomCode,
                    gameId = gameId,
                    hostName = hostName,
                    maxPlayers = maxPlayers,
                    avatarStyle = hostAvatarStyle,
                    colorIndex = hostColorIndex
                )
                val info = NsdServiceInfo().apply {
                    serviceName = encodedName
                    serviceType = SERVICE_TYPE
                    setPort(port)
                }
                val listener = object : NsdManager.RegistrationListener {
                    override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                        _events.tryEmit(TransportEvent.Notice("Using local Wi-Fi link"))
                    }
                    override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        _events.tryEmit(TransportEvent.Error("Local Wi-Fi hosting failed"))
                    }
                    override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
                    override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                }
                registrationListener = listener
                mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)

                while (!server.isClosed) {
                    val socket = server.accept()
                    val peerId = "lan_${UUID.randomUUID().toString().take(8)}"
                    attachSocket(peerId, "Player", socket)
                }
            } catch (_: Exception) {
                if (serverSocket?.isClosed == false) {
                    _events.tryEmit(TransportEvent.Error("Local Wi-Fi socket stopped"))
                }
            }
        }
    }

    override fun stopAdvertising() {
        registrationListener?.let { listener ->
            try {
                nsdManager?.unregisterService(listener)
            } catch (_: Throwable) {
                // Safe teardown
            }
        }
        registrationListener = null
        try {
            serverSocket?.close()
        } catch (_: Throwable) {
            // Safe teardown
        }
        serverSocket = null
    }

    override fun startDiscovery(gameId: String) {
        stopDiscovery()
        discoveryGameId = gameId
        val mgr = nsdManager ?: run {
            _events.tryEmit(TransportEvent.Error("Local Wi-Fi discovery unavailable"))
            return
        }
        _events.tryEmit(TransportEvent.Notice("Using local Wi-Fi link"))
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _events.tryEmit(TransportEvent.Error("Local Wi-Fi scan failed"))
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_boardnest")) return
                resolveService(mgr, serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val room = TransportLayer.decodeAdvertisedName(
                    endpointId = serviceInfo.serviceName,
                    rawName = serviceInfo.serviceName,
                    transportType = TransportType.LOCAL_LAN
                ) ?: return
                resolvedEndpoints.remove(room.endpointId)
                _events.tryEmit(TransportEvent.RoomLost(room.endpointId))
            }
        }
        discoveryListener = listener
        try {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Throwable) {
            _events.tryEmit(TransportEvent.Error("Unable to start local Wi-Fi scan"))
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveService(mgr: NsdManager, info: NsdServiceInfo) {
        val resolveListener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                val hostAddr: InetAddress = serviceInfo.host ?: return
                val endpointId = "${hostAddr.hostAddress}:${serviceInfo.port}"
                val room = TransportLayer.decodeAdvertisedName(
                    endpointId = endpointId,
                    rawName = serviceInfo.serviceName,
                    transportType = TransportType.LOCAL_LAN
                ) ?: return
                val filterGame = discoveryGameId
                if (filterGame != null && room.gameId != filterGame) return
                resolvedEndpoints[endpointId] = hostAddr to serviceInfo.port
                _events.tryEmit(TransportEvent.RoomFound(room))
            }
        }
        try {
            mgr.resolveService(info, resolveListener)
        } catch (_: Throwable) {
            // Safe ignore on concurrent resolve
        }
    }

    override fun stopDiscovery() {
        discoveryGameId = null
        discoveryListener?.let { listener ->
            try {
                nsdManager?.stopServiceDiscovery(listener)
            } catch (_: Throwable) {
                // Safe teardown
            }
        }
        discoveryListener = null
    }

    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        val target = resolvedEndpoints[room.endpointId]
        if (target == null) {
            _events.tryEmit(TransportEvent.Error("Room address no longer available"))
            return
        }
        scope.launch {
            try {
                val socket = Socket(target.first, target.second)
                attachSocket(room.endpointId, room.hostName, socket)
            } catch (_: Exception) {
                _events.tryEmit(TransportEvent.Error("Could not connect to ${room.hostName}"))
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
        try {
            removedSocket?.close()
        } catch (_: Throwable) {
            // Safe teardown
        }
        if (removedSocket != null) {
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId, "Disconnected"))
        }
    }

    override fun stopAll() {
        stopAdvertising()
        stopDiscovery()
        sockets.keys.toList().forEach { disconnectPeer(it) }
        resolvedEndpoints.clear()
        scope.cancel()
    }
}
