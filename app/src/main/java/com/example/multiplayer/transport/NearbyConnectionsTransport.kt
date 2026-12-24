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
 * Hardened offline transport powered by Google Play Services Nearby Connections.
 * Uses mutex-serialized lifecycle resets, canonical ASCII "BN|<GAME>|<ROOM>|<NAME>" endpoint names,
 * wrong-game visibility, auto-accept handshake, and full ConnectionsStatusCodes error mapping.
 */
class NearbyConnectionsTransport(
    context: Context,
    override val transportType: TransportType
) : TransportLayer {

    private val appContext = context.applicationContext
    private val client by lazy { Nearby.getConnectionsClient(appContext) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lifecycle = TransportLifecycleCoordinator(clearDelayMs = 200L)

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
            // Auto-accept encrypted offline link; HELLO/WELCOME performs room/version gating.
            acceptConnection(endpointId)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (pendingEndpointId == endpointId) pendingEndpointId = null
            val code = result.status.statusCode
            if (code == ConnectionsStatusCodes.STATUS_OK) {
                val name = discoveredNames[endpointId] ?: "Player"
                connectedPeers[endpointId] = name
                _events.tryEmit(TransportEvent.PeerConnected(endpointId, name))
            } else {
                val guidance = NearbyErrorMapper.map(code, isHosting = false, statusCodeName = ConnectionsStatusCodes.getStatusCodeString(code))
                _events.tryEmit(
                    TransportEvent.Error(
                        message = guidance.message,
                        recoverable = true,
                        action = guidance.suggestedAction
                    )
                )
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedPeers.remove(endpointId)
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId, "Disconnected"))
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val room = DiscoveryCodec.decodeEndpointName(
                endpointId = endpointId,
                rawName = info.endpointName,
                transportType = transportType,
                expectedGameId = discoveryGameId
            ) ?: return
            discoveredNames[endpointId] = room.hostName
            // Emit ALL BoardNest rooms (including wrong-game rooms flagged isWrongGame = true)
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
            val g = NearbyErrorMapper.map(NearbyErrorMapper.STATUS_API_NOT_CONNECTED, isHosting = true)
            _events.tryEmit(TransportEvent.Error(g.message, recoverable = false, action = g.suggestedAction))
            return
        }
        val advertisedName = DiscoveryCodec.encodeEndpointName(
            gameId = gameId,
            roomCode = roomCode,
            hostName = hostName
        )
        val options = AdvertisingOptions.Builder()
            .setStrategy(strategy)
            .build()

        scope.launch {
            lifecycle.restartAdvertising(
                stopAction = {
                    runCatching { client.stopAdvertising() }
                    runCatching { client.stopDiscovery() }
                },
                startAction = {
                    client.startAdvertising(
                        advertisedName,
                        NEARBY_SERVICE_ID,
                        connectionLifecycleCallback,
                        options
                    ).addOnFailureListener { ex ->
                        val code = NearbyErrorMapper.extractStatusCode(ex)
                        val guidance = NearbyErrorMapper.map(code, isHosting = true, statusCodeName = ConnectionsStatusCodes.getStatusCodeString(code))
                        _events.tryEmit(
                            TransportEvent.Error(
                                message = guidance.message,
                                recoverable = true,
                                action = guidance.suggestedAction
                            )
                        )
                    }
                }
            )
        }
    }

    override fun stopAdvertising() {
        scope.launch {
            lifecycle.markAdvertisingStopped()
            runCatching { client.stopAdvertising() }
        }
    }

    override fun startDiscovery(gameId: String) {
        if (!isAvailable) {
            val g = NearbyErrorMapper.map(NearbyErrorMapper.STATUS_API_NOT_CONNECTED, isHosting = false)
            _events.tryEmit(TransportEvent.Error(g.message, recoverable = false, action = g.suggestedAction))
            return
        }
        discoveryGameId = gameId
        val options = DiscoveryOptions.Builder()
            .setStrategy(strategy)
            .build()

        scope.launch {
            lifecycle.restartDiscovery(
                stopAction = {
                    runCatching { client.stopAdvertising() }
                    runCatching { client.stopDiscovery() }
                },
                startAction = {
                    client.startDiscovery(
                        NEARBY_SERVICE_ID,
                        endpointDiscoveryCallback,
                        options
                    ).addOnFailureListener { ex ->
                        val code = NearbyErrorMapper.extractStatusCode(ex)
                        val guidance = NearbyErrorMapper.map(code, isHosting = false, statusCodeName = ConnectionsStatusCodes.getStatusCodeString(code))
                        _events.tryEmit(
                            TransportEvent.Error(
                                message = guidance.message,
                                recoverable = true,
                                action = guidance.suggestedAction
                            )
                        )
                    }
                }
            )
        }
    }

    override fun stopDiscovery() {
        discoveryGameId = null
        scope.launch {
            lifecycle.markDiscoveryStopped()
            runCatching { client.stopDiscovery() }
        }
    }

    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        pendingEndpointId = room.endpointId
        val safeName = DiscoveryCodec.sanitizeAscii(localDisplayName, 16).ifBlank { "Player" }
        client.requestConnection(
            safeName,
            room.endpointId,
            connectionLifecycleCallback
        ).addOnFailureListener { ex ->
            pendingEndpointId = null
            val code = NearbyErrorMapper.extractStatusCode(ex)
            val guidance = NearbyErrorMapper.map(code, isHosting = false, statusCodeName = ConnectionsStatusCodes.getStatusCodeString(code))
            _events.tryEmit(
                TransportEvent.Error(
                    message = guidance.message,
                    recoverable = true,
                    action = guidance.suggestedAction
                )
            )
        }
    }

    override fun cancelPendingConnection(endpointId: String?) {
        val target = endpointId ?: pendingEndpointId ?: return
        pendingEndpointId = null
        runCatching { client.disconnectFromEndpoint(target) }
    }

    override fun acceptConnection(endpointId: String) {
        client.acceptConnection(endpointId, payloadCallback).addOnFailureListener { ex ->
            val code = NearbyErrorMapper.extractStatusCode(ex)
            val guidance = NearbyErrorMapper.map(code, isHosting = false, statusCodeName = ConnectionsStatusCodes.getStatusCodeString(code))
            _events.tryEmit(
                TransportEvent.Error(
                    message = guidance.message,
                    recoverable = true,
                    action = guidance.suggestedAction
                )
            )
        }
    }

    override fun rejectConnection(endpointId: String) {
        runCatching { client.rejectConnection(endpointId) }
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
        runCatching { client.sendPayload(targets, Payload.fromBytes(bytes)) }
    }

    override fun disconnectPeer(endpointId: String) {
        connectedPeers.remove(endpointId)
        runCatching { client.disconnectFromEndpoint(endpointId) }
    }

    override fun stopAll() {
        discoveryGameId = null
        pendingEndpointId = null
        connectedPeers.clear()
        discoveredNames.clear()
        runCatching {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        }
        scope.cancel()
    }
}
