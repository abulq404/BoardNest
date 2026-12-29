package com.example.multiplayer.transport

import android.content.Context
import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Cooperative offline Wi-Fi transport:
 *  1) LocalLanTransport (primary — NSD + UDP beacon 47822 + fixed TCP port 47821)
 *  2) WifiDirectTransport (router-free native WifiP2pManager — zero router/hotspot needed)
 *  3) NearbyConnectionsTransport (optional secondary — errors NEVER block LAN or Wi-Fi Direct)
 */
class CompositeWifiTransport(
    context: Context
) : TransportLayer {

    private val lan = LocalLanTransport(context)
    private val wifiDirect = WifiDirectTransport(context)
    private val nearby = NearbyConnectionsTransport(context, TransportType.WIFI_STAR)

    override val transportType: TransportType = TransportType.WIFI_STAR
    override val isAvailable: Boolean = true

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 256)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val peerOwner = ConcurrentHashMap<String, TransportLayer>()
    private val roomOwner = ConcurrentHashMap<String, TransportLayer>()
    private val discoveredByCode = ConcurrentHashMap<String, DiscoveredRoom>()

    init {
        scope.launch { lan.events.collect { handleChildEvent(lan, it) } }
        scope.launch { wifiDirect.events.collect { handleChildEvent(wifiDirect, it) } }
        scope.launch { nearby.events.collect { handleChildEvent(nearby, it) } }
    }

    private fun handleChildEvent(source: TransportLayer, event: TransportEvent) {
        when (event) {
            is TransportEvent.RoomFound -> {
                val code = event.room.roomCode.uppercase()
                val current = discoveredByCode.values.toList()
                val mergedList = RoomDeduplicator.merge(current, event.room)
                val mergedRoom = mergedList.firstOrNull { it.roomCode.equals(code, ignoreCase = true) } ?: event.room
                discoveredByCode[code] = mergedRoom
                when {
                    source === lan && event.room.hostIp != null -> roomOwner[mergedRoom.endpointId] = lan
                    source === wifiDirect -> roomOwner[mergedRoom.endpointId] = wifiDirect
                    else -> roomOwner.putIfAbsent(mergedRoom.endpointId, source)
                }
                _events.tryEmit(TransportEvent.RoomFound(mergedRoom))
            }
            is TransportEvent.RoomLost -> {
                val code = discoveredByCode.entries.firstOrNull { it.value.endpointId == event.endpointId }?.key
                if (code != null) discoveredByCode.remove(code)
                roomOwner.remove(event.endpointId)
                _events.tryEmit(event)
            }
            is TransportEvent.PeerConnected -> {
                peerOwner[event.endpointId] = source
                _events.tryEmit(event)
            }
            is TransportEvent.PeerDisconnected -> {
                peerOwner.remove(event.endpointId)
                _events.tryEmit(event)
            }
            is TransportEvent.Error -> {
                // Nearby Connections is strictly optional/secondary: never let a Nearby 8029/radio
                // hiccup block users who can join seamlessly via Wi-Fi Direct, Room Code, or QR!
                if (source === nearby) {
                    _events.tryEmit(TransportEvent.Notice("Using direct Wi-Fi discovery"))
                } else {
                    _events.tryEmit(event)
                }
            }
            else -> _events.tryEmit(event)
        }
    }

    fun currentHostEndpointInfo(): Pair<String, Int>? {
        lan.currentHostEndpointInfo()?.let { return it }
        val p2pIp = wifiDirect.currentGroupOwnerIp()
        if (p2pIp != null && JoinLinkParser.isValidIpv4(p2pIp)) {
            return p2pIp to DiscoveryCodec.FIXED_GAME_PORT
        }
        return null
    }

    fun connectDirectLan(
        ip: String,
        port: Int = DiscoveryCodec.FIXED_GAME_PORT,
        roomCode: String,
        gameId: String,
        hostName: String = "Host"
    ) {
        val epId = "$ip:$port"
        roomOwner[epId] = lan
        lan.connectDirect(ip, port, roomCode, gameId, hostName)
    }

    /**
     * Switches discovery explicitly to router-free Wi-Fi Direct when LAN TCP fails
     * (e.g., AP/router client isolation blocks direct IP reachability).
     */
    fun switchToWifiDirectOnly(gameId: String) {
        lan.stopDiscovery()
        nearby.stopDiscovery()
        discoveredByCode.entries.removeIf { it.value.transportType != TransportType.WIFI_STAR }
        if (wifiDirect.isAvailable) {
            wifiDirect.startDiscovery(gameId)
            _events.tryEmit(TransportEvent.Notice("Searching Wi-Fi Direct phones (no router needed)..."))
        } else {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Allow Nearby Devices / Location permission to use Wi-Fi Direct.",
                    recoverable = true,
                    action = ErrorAction.OPEN_APP_SETTINGS
                )
            )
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
        // Primary: LAN TCP (47821) + UDP beacon (47822) + NSD + router-free Wi-Fi Direct group owner
        lan.startAdvertising(roomId, roomCode, hostName, gameId, maxPlayers, hostAvatarStyle, hostColorIndex)
        if (wifiDirect.isAvailable) {
            wifiDirect.startAdvertising(roomId, roomCode, hostName, gameId, maxPlayers, hostAvatarStyle, hostColorIndex)
        }
        // Optional secondary: Nearby Connections (errors silently fall back to direct Wi-Fi)
        if (nearby.isAvailable) {
            nearby.startAdvertising(roomId, roomCode, hostName, gameId, maxPlayers, hostAvatarStyle, hostColorIndex)
        }
    }

    override fun stopAdvertising() {
        lan.stopAdvertising()
        wifiDirect.stopAdvertising()
        nearby.stopAdvertising()
    }

    override fun startDiscovery(gameId: String) {
        discoveredByCode.clear()
        roomOwner.clear()
        lan.startDiscovery(gameId)
        if (wifiDirect.isAvailable) {
            wifiDirect.startDiscovery(gameId)
        }
        if (nearby.isAvailable) {
            nearby.startDiscovery(gameId)
        }
    }

    override fun stopDiscovery() {
        lan.stopDiscovery()
        wifiDirect.stopDiscovery()
        nearby.stopDiscovery()
    }

    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        val owner = when {
            room.hostIp != null && room.hostPort != null -> lan
            room.endpointId.startsWith("p2p:") -> wifiDirect
            else -> roomOwner[room.endpointId] ?: if (room.transportType == TransportType.LOCAL_LAN) lan else nearby
        }
        roomOwner[room.endpointId] = owner
        owner.connectToRoom(room, localDisplayName)
    }

    override fun cancelPendingConnection(endpointId: String?) {
        if (endpointId != null) {
            roomOwner[endpointId]?.cancelPendingConnection(endpointId)
        }
        lan.cancelPendingConnection(endpointId)
        wifiDirect.cancelPendingConnection(endpointId)
        nearby.cancelPendingConnection(endpointId)
    }

    override fun acceptConnection(endpointId: String) {
        (peerOwner[endpointId] ?: nearby).acceptConnection(endpointId)
    }

    override fun rejectConnection(endpointId: String) {
        (peerOwner[endpointId] ?: nearby).rejectConnection(endpointId)
    }

    override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
        val owner = peerOwner[endpointId]
        return if (owner != null) {
            owner.sendBytes(endpointId, bytes)
        } else {
            lan.sendBytes(endpointId, bytes) || wifiDirect.sendBytes(endpointId, bytes) || nearby.sendBytes(endpointId, bytes)
        }
    }

    override fun broadcastBytes(bytes: ByteArray) {
        lan.broadcastBytes(bytes)
        wifiDirect.broadcastBytes(bytes)
        nearby.broadcastBytes(bytes)
    }

    override fun disconnectPeer(endpointId: String) {
        val owner = peerOwner.remove(endpointId)
        if (owner != null) {
            owner.disconnectPeer(endpointId)
        } else {
            lan.disconnectPeer(endpointId)
            wifiDirect.disconnectPeer(endpointId)
            nearby.disconnectPeer(endpointId)
        }
    }

    override fun stopAll() {
        peerOwner.clear()
        roomOwner.clear()
        discoveredByCode.clear()
        lan.stopAll()
        wifiDirect.stopAll()
        nearby.stopAll()
        scope.cancel()
    }
}
