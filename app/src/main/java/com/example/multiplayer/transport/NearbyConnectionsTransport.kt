package com.example.multiplayer.transport

import android.content.Context
import com.example.multiplayer.protocol.MAX_PAYLOAD_BYTES
import com.example.multiplayer.protocol.NEARBY_SERVICE_ID
import com.example.multiplayer.protocol.TransportType
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline transport powered by Google Play Services Nearby Connections.
 * Uses P2P_STAR for Same Wi-Fi (2-4 devices) and P2P_POINT_TO_POINT for Bluetooth (2 devices).
 * Enforces the 64 KB BYTES payload limit and stops advertising/discovery when match starts.
 */
class NearbyConnectionsTransport(
    context: Context,
    override val transportType: TransportType
) : TransportLayer {

    private val appContext = context.applicationContext
    private val client by lazy { Nearby.getConnectionsClient(appContext) }

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    override val isAvailable: Boolean
        get() = try {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS
        } catch (_: Throwable) {
            false
        }

    private val strategy: Strategy
        get() = when (transportType) {
            TransportType.BLUETOOTH_P2P -> Strategy.P2P_POINT_TO_POINT
            else -> Strategy.P2P_STAR
        }

    private val discoveredNames = ConcurrentHashMap<String, String>()
    private val connectedPeers = ConcurrentHashMap<String, String>()
    private var discoveryGameId: String? = null
    private var pendingEndpointId: String? = null

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            if (bytes.size > MAX_PAYLOAD_BYTES) {
                _events.tryEmit(TransportEvent.Error("Oversized packet ignored"))
                return
            }
            _events.tryEmit(TransportEvent.BytesReceived(endpointId, bytes))
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            discoveredNames[endpointId] = info.endpointName
            _events.tryEmit(TransportEvent.ConnectionRequested(endpointId, info.endpointName))
            // Auto-accept encrypted offline connection; game-layer HELLO/WELCOME performs room/version gating.
            acceptConnection(endpointId)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (pendingEndpointId == endpointId) pendingEndpointId = null
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    val name = discoveredNames[endpointId] ?: "Player"
                    connectedPeers[endpointId] = name
                    _events.tryEmit(TransportEvent.PeerConnected(endpointId, name))
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    _events.tryEmit(TransportEvent.Error("Connection declined"))
                }
                else -> {
                    _events.tryEmit(TransportEvent.Error("Could not connect to room"))
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedPeers.remove(endpointId)
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId, "Disconnected"))
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val room = TransportLayer.decodeAdvertisedName(
                endpointId = endpointId,
                rawName = info.endpointName,
                transportType = transportType
            ) ?: return
            val filterGame = discoveryGameId
            if (filterGame != null && room.gameId != filterGame) return
            discoveredNames[endpointId] = room.hostName
            _events.tryEmit(TransportEvent.RoomFound(room))
        }

        override fun onEndpointLost(endpointId: String) {
            discoveredNames.remove(endpointId)
            _events.tryEmit(TransportEvent.RoomLost(endpointId))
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
        if (!isAvailable) {
            _events.tryEmit(TransportEvent.Error("Nearby service unavailable", recoverable = false))
            return
        }
        val advertisedName = TransportLayer.encodeAdvertisedName(
            roomCode = roomCode,
            gameId = gameId,
            hostName = hostName,
            maxPlayers = maxPlayers,
            avatarStyle = hostAvatarStyle,
            colorIndex = hostColorIndex
        )
        val options = AdvertisingOptions.Builder()
            .setStrategy(strategy)
            .build()
        client.startAdvertising(
            advertisedName,
            NEARBY_SERVICE_ID,
            connectionLifecycleCallback,
            options
        ).addOnFailureListener {
            _events.tryEmit(TransportEvent.Error("Unable to host nearby room"))
        }
    }

    override fun stopAdvertising() {
        try {
            client.stopAdvertising()
        } catch (_: Throwable) {
            // Safe teardown
        }
    }

    override fun startDiscovery(gameId: String) {
        if (!isAvailable) {
            _events.tryEmit(TransportEvent.Error("Nearby service unavailable", recoverable = false))
            return
        }
        discoveryGameId = gameId
        val options = DiscoveryOptions.Builder()
            .setStrategy(strategy)
            .build()
        client.startDiscovery(
            NEARBY_SERVICE_ID,
            endpointDiscoveryCallback,
            options
        ).addOnFailureListener {
            _events.tryEmit(TransportEvent.Error("Unable to scan for nearby rooms"))
        }
    }

    override fun stopDiscovery() {
        discoveryGameId = null
        try {
            client.stopDiscovery()
        } catch (_: Throwable) {
            // Safe teardown
        }
    }

    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        pendingEndpointId = room.endpointId
        client.requestConnection(
            localDisplayName.take(16).ifBlank { "Player" },
            room.endpointId,
            connectionLifecycleCallback
        ).addOnFailureListener {
            pendingEndpointId = null
            _events.tryEmit(TransportEvent.Error("Could not reach ${room.hostName}"))
        }
    }

    override fun cancelPendingConnection(endpointId: String?) {
        val target = endpointId ?: pendingEndpointId ?: return
        pendingEndpointId = null
        try {
            client.disconnectFromEndpoint(target)
        } catch (_: Throwable) {
            // Safe teardown
        }
    }

    override fun acceptConnection(endpointId: String) {
        client.acceptConnection(endpointId, payloadCallback).addOnFailureListener {
            _events.tryEmit(TransportEvent.Error("Connection handshake failed"))
        }
    }

    override fun rejectConnection(endpointId: String) {
        try {
            client.rejectConnection(endpointId)
        } catch (_: Throwable) {
            // Safe teardown
        }
    }

    override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
        if (bytes.size > MAX_PAYLOAD_BYTES) return false
        return try {
            client.sendPayload(endpointId, Payload.fromBytes(bytes))
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun broadcastBytes(bytes: ByteArray) {
        if (bytes.size > MAX_PAYLOAD_BYTES) return
        val targets = connectedPeers.keys.toList()
        if (targets.isEmpty()) return
        try {
            client.sendPayload(targets, Payload.fromBytes(bytes))
        } catch (_: Throwable) {
            // Individual disconnect handled by lifecycle callbacks
        }
    }

    override fun disconnectPeer(endpointId: String) {
        connectedPeers.remove(endpointId)
        try {
            client.disconnectFromEndpoint(endpointId)
        } catch (_: Throwable) {
            // Safe teardown
        }
    }

    override fun stopAll() {
        discoveryGameId = null
        pendingEndpointId = null
        connectedPeers.clear()
        discoveredNames.clear()
        try {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (_: Throwable) {
            // Safe teardown
        }
    }
}
