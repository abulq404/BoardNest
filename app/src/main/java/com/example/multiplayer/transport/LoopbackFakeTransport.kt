package com.example.multiplayer.transport

import com.example.multiplayer.protocol.MAX_PAYLOAD_BYTES
import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory loopback hub allowing deterministic multi-peer JVM unit tests
 * and debug-only preview lobbies when Play Services / radio hardware is absent.
 */
class LoopbackHub {
    private val nodes = ConcurrentHashMap<String, LoopbackFakeTransport>()
    private val rooms = ConcurrentHashMap<String, DiscoveredRoom>()
    private val connections = ConcurrentHashMap<String, MutableSet<String>>()

    fun register(node: LoopbackFakeTransport) {
        nodes[node.nodeId] = node
        connections.putIfAbsent(node.nodeId, ConcurrentHashMap.newKeySet())
    }

    fun unregister(nodeId: String) {
        stopAdvertising(nodeId)
        val peers = connections.remove(nodeId).orEmpty().toList()
        peers.forEach { peer ->
            connections[peer]?.remove(nodeId)
            nodes[peer]?.emitEvent(TransportEvent.PeerDisconnected(nodeId, "Closed"))
        }
        nodes.remove(nodeId)
    }

    fun advertise(hostId: String, room: DiscoveredRoom) {
        rooms[hostId] = room
        nodes.values.forEach { node ->
            if (node.nodeId != hostId && node.isDiscoveringFor(room.gameId)) {
                node.emitEvent(TransportEvent.RoomFound(room))
            }
        }
    }

    fun stopAdvertising(hostId: String) {
        val removed = rooms.remove(hostId) ?: return
        nodes.values.forEach { node ->
            if (node.nodeId != hostId) {
                node.emitEvent(TransportEvent.RoomLost(removed.endpointId))
            }
        }
    }

    fun currentRoomsFor(gameId: String, excludeNodeId: String): List<DiscoveredRoom> {
        return rooms.values.filter { it.endpointId != excludeNodeId && it.gameId == gameId }
    }

    fun connect(fromId: String, toId: String, displayName: String) {
        val target = nodes[toId]
        if (target == null) {
            nodes[fromId]?.emitEvent(TransportEvent.Error("Room is no longer available"))
            return
        }
        target.emitEvent(TransportEvent.ConnectionRequested(fromId, displayName))
        // Auto-accept on loopback hub after notification for deterministic tests
        accept(toId, fromId, displayName)
    }

    fun accept(accepterId: String, requesterId: String, requesterName: String) {
        val aSet = connections.getOrPut(accepterId) { ConcurrentHashMap.newKeySet() }
        val rSet = connections.getOrPut(requesterId) { ConcurrentHashMap.newKeySet() }
        if (!aSet.add(requesterId)) return
        rSet.add(accepterId)
        val accepterName = nodes[accepterId]?.lastHostName ?: "Host"
        nodes[accepterId]?.emitEvent(TransportEvent.PeerConnected(requesterId, requesterName))
        nodes[requesterId]?.emitEvent(TransportEvent.PeerConnected(accepterId, accepterName))
    }

    fun send(fromId: String, toId: String, bytes: ByteArray): Boolean {
        if (bytes.size > MAX_PAYLOAD_BYTES) return false
        val linked = connections[fromId]?.contains(toId) == true
        if (!linked) return false
        val target = nodes[toId] ?: return false
        target.emitEvent(TransportEvent.BytesReceived(fromId, bytes.copyOf()))
        return true
    }

    fun broadcast(fromId: String, bytes: ByteArray) {
        if (bytes.size > MAX_PAYLOAD_BYTES) return
        val targets = connections[fromId].orEmpty().toList()
        targets.forEach { targetId ->
            nodes[targetId]?.emitEvent(TransportEvent.BytesReceived(fromId, bytes.copyOf()))
        }
    }

    fun disconnect(fromId: String, peerId: String) {
        connections[fromId]?.remove(peerId)
        connections[peerId]?.remove(fromId)
        nodes[peerId]?.emitEvent(TransportEvent.PeerDisconnected(fromId, "Disconnected"))
    }
}

class LoopbackFakeTransport(
    val nodeId: String,
    private val hub: LoopbackHub,
    override val transportType: TransportType = TransportType.LOOPBACK
) : TransportLayer {

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()
    override val isAvailable: Boolean = true

    @Volatile
    private var discoveringGameId: String? = null

    @Volatile
    internal var lastHostName: String = "Host"

    @Volatile
    private var autoAcceptConnections: Boolean = true

    private val connectedPeers = ConcurrentHashMap.newKeySet<String>()

    init {
        hub.register(this)
    }

    fun setAutoAccept(enabled: Boolean) {
        autoAcceptConnections = enabled
    }

    internal fun isDiscoveringFor(gameId: String): Boolean = discoveringGameId == gameId

    internal fun emitEvent(event: TransportEvent) {
        when (event) {
            is TransportEvent.PeerConnected -> connectedPeers.add(event.endpointId)
            is TransportEvent.PeerDisconnected -> connectedPeers.remove(event.endpointId)
            else -> Unit
        }
        _events.tryEmit(event)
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
        lastHostName = hostName
        val room = DiscoveredRoom(
            endpointId = nodeId,
            roomId = roomId,
            roomCode = roomCode,
            hostName = hostName,
            gameId = gameId,
            transportType = transportType,
            currentPlayers = 1,
            maxPlayers = maxPlayers,
            hostAvatarStyle = hostAvatarStyle,
            hostColorIndex = hostColorIndex
        )
        hub.advertise(nodeId, room)
    }

    override fun stopAdvertising() {
        hub.stopAdvertising(nodeId)
    }

    override fun startDiscovery(gameId: String) {
        discoveringGameId = gameId
        hub.currentRoomsFor(gameId, nodeId).forEach { room ->
            _events.tryEmit(TransportEvent.RoomFound(room))
        }
    }

    override fun stopDiscovery() {
        discoveringGameId = null
    }

    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        lastHostName = localDisplayName
        hub.connect(nodeId, room.endpointId, localDisplayName)
    }

    override fun cancelPendingConnection(endpointId: String?) {
        // No-op in loopback
    }

    override fun acceptConnection(endpointId: String) {
        if (autoAcceptConnections) {
            hub.accept(nodeId, endpointId, endpointId)
        }
    }

    override fun rejectConnection(endpointId: String) {
        hub.disconnect(nodeId, endpointId)
    }

    override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
        return hub.send(nodeId, endpointId, bytes)
    }

    override fun broadcastBytes(bytes: ByteArray) {
        hub.broadcast(nodeId, bytes)
    }

    override fun disconnectPeer(endpointId: String) {
        connectedPeers.remove(endpointId)
        hub.disconnect(nodeId, endpointId)
    }

    override fun stopAll() {
        stopAdvertising()
        stopDiscovery()
        connectedPeers.toList().forEach { disconnectPeer(it) }
        hub.unregister(nodeId)
    }
}
