package com.example.multiplayer.transport

import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.flow.Flow

enum class TransportRole {
    IDLE,
    HOST,
    GUEST
}

enum class TransportStatus {
    IDLE,
    ADVERTISING,
    DISCOVERING,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class DiscoveredRoom(
    val endpointId: String,
    val roomId: String,
    val roomCode: String,
    val hostName: String,
    val gameId: String,
    val transportType: TransportType,
    val currentPlayers: Int = 1,
    val maxPlayers: Int = 2,
    val hostAvatarStyle: Int = 0,
    val hostColorIndex: Int = 0,
    val isWrongGame: Boolean = false,
    val hostIp: String? = null,
    val hostPort: Int? = null,
    val pairedDeviceAddress: String? = null
)

sealed class TransportEvent {
    data class RoomFound(val room: DiscoveredRoom) : TransportEvent()
    data class RoomLost(val endpointId: String) : TransportEvent()
    data class ConnectionRequested(val endpointId: String, val endpointName: String) : TransportEvent()
    data class PeerConnected(val endpointId: String, val endpointName: String) : TransportEvent()
    data class PeerDisconnected(val endpointId: String, val reason: String = "") : TransportEvent()
    data class BytesReceived(val endpointId: String, val bytes: ByteArray) : TransportEvent() {
        override fun equals(other: Any?): Boolean =
            other is BytesReceived && endpointId == other.endpointId && bytes.contentEquals(other.bytes)
        override fun hashCode(): Int = 31 * endpointId.hashCode() + bytes.contentHashCode()
    }
    data class Error(
        val message: String,
        val recoverable: Boolean = true,
        val action: ErrorAction = ErrorAction.RETRY
    ) : TransportEvent()
    data class Notice(val message: String) : TransportEvent()
}

interface TransportLayer {
    val transportType: TransportType
    val events: Flow<TransportEvent>
    val isAvailable: Boolean

    fun startAdvertising(
        roomId: String,
        roomCode: String,
        hostName: String,
        gameId: String,
        maxPlayers: Int,
        hostAvatarStyle: Int,
        hostColorIndex: Int
    )

    fun stopAdvertising()

    fun startDiscovery(gameId: String)

    fun stopDiscovery()

    fun connectToRoom(room: DiscoveredRoom, localDisplayName: String)

    fun cancelPendingConnection(endpointId: String? = null)

    fun acceptConnection(endpointId: String)

    fun rejectConnection(endpointId: String)

    fun sendBytes(endpointId: String, bytes: ByteArray): Boolean

    fun broadcastBytes(bytes: ByteArray)

    fun disconnectPeer(endpointId: String)

    fun stopAll()

    companion object {
        fun encodeAdvertisedName(
            roomCode: String,
            gameId: String,
            hostName: String,
            maxPlayers: Int,
            avatarStyle: Int,
            colorIndex: Int
        ): String = DiscoveryCodec.encodeEndpointName(
            gameId = gameId,
            roomCode = roomCode,
            hostName = hostName
        )

        fun decodeAdvertisedName(
            endpointId: String,
            rawName: String,
            transportType: TransportType,
            expectedGameId: String? = null
        ): DiscoveredRoom? = DiscoveryCodec.decodeEndpointName(
            endpointId = endpointId,
            rawName = rawName,
            transportType = transportType,
            expectedGameId = expectedGameId
        )
    }
}
