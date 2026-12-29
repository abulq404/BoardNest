package com.example.multiplayer.transport

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.NetworkInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import com.example.multiplayer.protocol.MAX_PAYLOAD_BYTES
import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * Router-free native Android Wi-Fi Direct (WifiP2pManager) transport.
 * Zero external libraries, zero router, zero internet, zero hotspot setup.
 *
 * Host: calls createGroup() to become Group Owner automatically; guests connect directly to
 *       groupOwnerAddress on fixed TCP port 47821 (served by LocalLanTransport's ServerSocket).
 * Guest: calls discoverPeers() to spot nearby phones, connects via WifiP2pConfig, then opens
 *        TCP socket to info.groupOwnerAddress.hostAddress:47821.
 */
class WifiDirectTransport(
    context: Context
) : TransportLayer {

    private val appContext = context.applicationContext
    private val manager: WifiP2pManager? =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val channel: WifiP2pManager.Channel? =
        runCatching { manager?.initialize(appContext, Looper.getMainLooper(), null) }.getOrNull()

    override val transportType: TransportType = TransportType.WIFI_STAR
    override val isAvailable: Boolean
        get() = manager != null && channel != null && NearbyPermissionHelper.hasWifiDirectPermissions(appContext)

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var receiver: BroadcastReceiver? = null
    private var isHostMode: Boolean = false
    private var discoveryGameId: String = "LUDO"
    private var pendingPeerAddress: String? = null
    private var groupOwnerIp: String? = null
    private var hasCreatedGroup: Boolean = false

    private val peersByAddr = ConcurrentHashMap<String, WifiP2pDevice>()
    private val sockets = ConcurrentHashMap<String, Socket>()
    private val outgoingChannels = ConcurrentHashMap<String, Channel<ByteArray>>()

    fun currentGroupOwnerIp(): String? = groupOwnerIp

    private fun ensureReceiverRegistered() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> requestPeers()
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        val connected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)?.isConnected == true
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra<NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)?.isConnected == true
                        }
                        if (connected || pendingPeerAddress != null || isHostMode) {
                            requestConnectionInfo()
                        }
                    }
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                        if (state == WifiP2pManager.WIFI_P2P_STATE_DISABLED) {
                            groupOwnerIp = null
                        }
                    }
                }
            }
        }
        receiver = r
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(r, filter)
            }
        }
    }

    private fun unregisterReceiver() {
        val r = receiver ?: return
        receiver = null
        runCatching { appContext.unregisterReceiver(r) }
    }

    @SuppressLint("MissingPermission")
    override fun startAdvertising(
        roomId: String,
        roomCode: String,
        hostName: String,
        gameId: String,
        maxPlayers: Int,
        hostAvatarStyle: Int,
        hostColorIndex: Int
    ) {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!NearbyPermissionHelper.hasWifiDirectPermissions(appContext)) return

        isHostMode = true
        discoveryGameId = gameId
        ensureReceiverRegistered()
        runCatching {
            mgr.createGroup(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    hasCreatedGroup = true
                    requestConnectionInfo()
                    _events.tryEmit(TransportEvent.Notice("Wi-Fi Direct ready (no router needed)"))
                }

                override fun onFailure(reason: Int) {
                    // BUSY (2) commonly means a group already exists — fetch its info cleanly.
                    if (reason == WifiP2pManager.BUSY) {
                        requestConnectionInfo()
                    }
                }
            })
        }
    }

    @SuppressLint("MissingPermission")
    override fun stopAdvertising() {
        isHostMode = false
        groupOwnerIp = null
        val mgr = manager
        val ch = channel
        if (hasCreatedGroup && mgr != null && ch != null) {
            hasCreatedGroup = false
            runCatching { mgr.removeGroup(ch, null) }
        }
    }

    @SuppressLint("MissingPermission")
    override fun startDiscovery(gameId: String) {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!NearbyPermissionHelper.hasWifiDirectPermissions(appContext)) return

        isHostMode = false
        discoveryGameId = gameId
        peersByAddr.clear()
        ensureReceiverRegistered()
        runCatching {
            mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _events.tryEmit(TransportEvent.Notice("Searching Wi-Fi Direct phones..."))
                }

                override fun onFailure(reason: Int) = Unit
            })
        }
    }

    @SuppressLint("MissingPermission")
    override fun stopDiscovery() {
        val mgr = manager ?: return
        val ch = channel ?: return
        runCatching { mgr.stopPeerDiscovery(ch, null) }
    }

    @SuppressLint("MissingPermission")
    private fun requestPeers() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!NearbyPermissionHelper.hasWifiDirectPermissions(appContext)) return
        runCatching {
            mgr.requestPeers(ch) { list: WifiP2pDeviceList? ->
                val devices = list?.deviceList.orEmpty()
                for (dev in devices) {
                    val addr = dev.deviceAddress ?: continue
                    val name = dev.deviceName?.takeIf { it.isNotBlank() } ?: "Nearby phone"
                    peersByAddr[addr] = dev
                    val epId = "p2p:$addr"
                    val shortCode = addr.takeLast(5).replace(":", "").uppercase()
                    _events.tryEmit(
                        TransportEvent.RoomFound(
                            DiscoveredRoom(
                                endpointId = epId,
                                roomId = "p2p_$shortCode",
                                roomCode = shortCode,
                                hostName = name.take(16),
                                gameId = discoveryGameId,
                                transportType = TransportType.WIFI_STAR,
                                currentPlayers = 1,
                                maxPlayers = if (discoveryGameId == "SHOLO_GUTI" || discoveryGameId == "CHESS" || discoveryGameId == "TIC_TAC_TOE") 2 else 4,
                                pairedDeviceAddress = addr
                            )
                        )
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestConnectionInfo() {
        val mgr = manager ?: return
        val ch = channel ?: return
        runCatching {
            mgr.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
                val ownerIp = info?.groupOwnerAddress?.hostAddress
                if (ownerIp != null && JoinLinkParser.isValidIpv4(ownerIp)) {
                    groupOwnerIp = ownerIp
                    if (!isHostMode && info.groupFormed && !info.isGroupOwner) {
                        val targetName = pendingPeerAddress?.let { peersByAddr[it]?.deviceName } ?: "Host"
                        pendingPeerAddress = null
                        connectTcpToGroupOwner(ownerIp, targetName)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        val mgr = manager ?: return
        val ch = channel ?: return
        val addr = room.pairedDeviceAddress ?: room.endpointId.removePrefix("p2p:")
        if (addr.isBlank() || !NearbyPermissionHelper.hasWifiDirectPermissions(appContext)) return

        pendingPeerAddress = addr
        stopDiscovery()
        val config = WifiP2pConfig().apply {
            deviceAddress = addr
        }
        runCatching {
            mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _events.tryEmit(TransportEvent.Notice("Pairing via Wi-Fi Direct..."))
                }

                override fun onFailure(reason: Int) {
                    pendingPeerAddress = null
                    _events.tryEmit(
                        TransportEvent.Error(
                            message = "Could not pair over Wi-Fi Direct. Ask host to keep Create Room open.",
                            recoverable = true,
                            action = ErrorAction.RETRY
                        )
                    )
                }
            })
        }
    }

    private fun connectTcpToGroupOwner(hostIp: String, hostName: String) {
        val endpointId = "$hostIp:${DiscoveryCodec.FIXED_GAME_PORT}"
        if (sockets.containsKey(endpointId)) return
        scope.launch {
            var connected: Socket? = null
            // Give the Group Owner's TCP server up to ~4.5s to come up after P2P link forms.
            for (attempt in 0 until 6) {
                var candidate: Socket? = null
                try {
                    candidate = Socket().apply { tcpNoDelay = true }
                    candidate.connect(InetSocketAddress(hostIp, DiscoveryCodec.FIXED_GAME_PORT), 2_500)
                    connected = candidate
                    break
                } catch (_: Exception) {
                    runCatching { candidate?.close() }
                    delay(750L)
                }
            }
            if (connected != null) {
                attachSocket(endpointId, hostName.take(16).ifBlank { "Host" }, connected)
            } else {
                _events.tryEmit(
                    TransportEvent.Error(
                        message = "Connected to Wi-Fi Direct, waiting for host room on $hostIp. Retry in a moment.",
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
            val out = BufferedOutputStream(socket.outputStream)
            val input = BufferedInputStream(socket.inputStream)
            val outChannel = Channel<ByteArray>(capacity = 64)
            sockets[peerId] = socket
            outgoingChannels[peerId] = outChannel
            _events.tryEmit(TransportEvent.PeerConnected(peerId, peerName))

            scope.launch {
                try {
                    for (frame in outChannel) {
                        LengthPrefixedFraming.writeFrame(out, frame)
                    }
                } catch (_: Exception) {
                    // Handled in finally
                } finally {
                    disconnectPeer(peerId)
                }
            }

            scope.launch {
                try {
                    while (!socket.isClosed) {
                        val payload = LengthPrefixedFraming.readFrame(input) ?: break
                        _events.tryEmit(TransportEvent.BytesReceived(peerId, payload))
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
        pendingPeerAddress = null
        val mgr = manager
        val ch = channel
        if (mgr != null && ch != null) {
            runCatching { mgr.cancelConnect(ch, null) }
        }
        if (endpointId != null) disconnectPeer(endpointId)
    }

    override fun acceptConnection(endpointId: String) = Unit

    override fun rejectConnection(endpointId: String) {
        disconnectPeer(endpointId)
    }

    override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return false
        val ch = outgoingChannels[endpointId] ?: return false
        val result = ch.trySend(bytes)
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
        val sock = sockets.remove(endpointId)
        val ch = outgoingChannels.remove(endpointId)
        ch?.close()
        runCatching { sock?.close() }
        if (sock != null) {
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId, "Disconnected"))
        }
    }

    override fun stopAll() {
        pendingPeerAddress = null
        stopDiscovery()
        stopAdvertising()
        unregisterReceiver()
        sockets.keys.toList().forEach { disconnectPeer(it) }
        peersByAddr.clear()
        scope.cancel()
    }
}
