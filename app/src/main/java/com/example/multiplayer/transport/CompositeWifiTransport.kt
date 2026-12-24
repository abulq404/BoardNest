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
 * Cooperative dual Wi-Fi transport running NearbyConnections (P2P_STAR)
 * AND LocalLan (NSD + UDP beacon + TCP) simultaneously.
 * Deduplicates rooms by roomCode and routes peer traffic to whichever link succeeded.
 */
class CompositeWifiTransport(
    context: Context
) : TransportLayer {

    private val nearby = NearbyConnectionsTransport(context, TransportType.WIFI_STAR)
    private val lan = LocalLanTransport(context)

    override val transportType: TransportType = TransportType.WIFI_STAR
    override val isAvailable: Boolean = true

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 256)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val peerOwner = ConcurrentHashMap<String, TransportLayer>()
    private val roomOwner = ConcurrentHashMap<String, TransportLayer>()
    private val discoveredByCode = ConcurrentHashMap<String, DiscoveredRoom>()

    init {
        scope.launch {
            nearby.events.collect { handleChildEvent(nearby, it) }
        }
        scope.launch {
            lan.events.collect { handleChildEvent(lan, it) }
        }
    }

    private fun handleChildEvent(source: TransportLayer, event: TransportEvent) {
        when (event) {
            is TransportEvent.RoomFound -> {
                val code = event.room.roomCode.uppercase()
                val current = discoveredByCode.values.toList()
                val mergedList = RoomDeduplicator.merge(current, event.room)
                val mergedRoom = mergedList.firstOrNull { it.roomCode.equals(code, ignoreCase = true) } ?: event.room
                discoveredByCode[code] = mergedRoom
                // If incoming room brings direct LAN IP info, prefer LAN transport for instant reliable TCP connect
                if (source === lan && event.room.hostIp != null) {
                    roomOwner[mergedRoom.endpointId] = lan
                } else {
                    roomOwner.putIfAbsent(mergedRoom.endpointId, source)
                }
                _events.tryEmit(TransportEvent.RoomFound(mergedRoom))
            }
            is TransportEvent.RoomLost -> {
                val code = discoveredByCode.entries.firstOrNull { it.value.endpointId == event.endpointId }?.key
                if (code != null) {
                    discoveredByCode.remove(code)
                }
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
                // Only surface Nearby failures when LAN isn't also running, or surface actionable errors
                if (source === lan || !nearby.isAvailable || event.action != ErrorAction.TRY_LOCAL_WIFI) {
                    _events.tryEmit(event)
                }
            }
            else -> _events.tryEmit(event)
        }
    }

    fun currentHostEndpointInfo(): Pair<String, Int>? = lan.currentHostEndpointInfo()

    fun connectDirectLan(
        ip: String,
        port: Int,
        roomCode: String,
        gameId: String,
        hostName: String = "Host"
    ) {
        val epId = "$ip:$port"
        roomOwner[epId] = lan
        lan.connectDirect(ip, port, roomCode, gameId, hostName)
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
        // Run both LAN TCP + UDP beacon AND Nearby Connections concurrently
        lan.startAdvertising(roomId, roomCode, hostName, gameId, maxPlayers, hostAvatarStyle, hostColorIndex)
        if (nearby.isAvailable) {
            nearby.startAdvertising(roomId, roomCode, hostName, gameId, maxPlayers, hostAvatarStyle, hostColorIndex)
        }
    }

    override fun stopAdvertising() {
        lan.stopAdvertising()
        nearby.stopAdvertising()
    }

    override fun startDiscovery(gameId: String) {
        discoveredByCode.clear()
        roomOwner.clear()
        lan.startDiscovery(gameId)
        if (nearby.isAvailable) {
            nearby.startDiscovery(gameId)
        }
    }

    override fun stopDiscovery() {
        lan.stopDiscovery()
        nearby.stopDiscovery()
    }

    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        val owner = when {
            room.hostIp != null && room.hostPort != null -> lan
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
            lan.sendBytes(endpointId, bytes) || nearby.sendBytes(endpointId, bytes)
        }
    }

    override fun broadcastBytes(bytes: ByteArray) {
        lan.broadcastBytes(bytes)
        nearby.broadcastBytes(bytes)
    }

    override fun disconnectPeer(endpointId: String) {
        val owner = peerOwner.remove(endpointId)
        if (owner != null) {
            owner.disconnectPeer(endpointId)
        } else {
            lan.disconnectPeer(endpointId)
            nearby.disconnectPeer(endpointId)
        }
    }

    override fun stopAll() {
        peerOwner.clear()
        roomOwner.clear()
        discoveredByCode.clear()
        lan.stopAll()
        nearby.stopAll()
        scope.cancel()
    }
}
