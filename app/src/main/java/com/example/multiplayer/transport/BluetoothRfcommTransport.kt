package com.example.multiplayer.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Classic Bluetooth RFCOMM 2-player fallback transport.
 * Works even when Play Services Nearby stalls or Wi-Fi Direct is unavailable on OEM devices.
 * Uses 4-byte length-prefixed UTF-8 JSON framing (<= 64 KB).
 */
class BluetoothRfcommTransport(
    context: Context
) : TransportLayer {

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("8f3a9d20-5b41-4e7a-9c12-6b2d4e8f1a01")
        const val SERVICE_NAME = "BoardNestBT"
    }

    private val appContext = context.applicationContext
    private val btAdapter: BluetoothAdapter?
        get() = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    override val transportType: TransportType = TransportType.BLUETOOTH_P2P
    override val isAvailable: Boolean
        get() = btAdapter != null && NearbyPermissionHelper.hasBluetoothConnectPermission(appContext)

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: Flow<TransportEvent> = _events.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: BluetoothServerSocket? = null
    private val sockets = ConcurrentHashMap<String, BluetoothSocket>()
    private val outputs = ConcurrentHashMap<String, DataOutputStream>()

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
        stopAdvertising()
        val adapter = btAdapter
        if (adapter == null || !adapter.isEnabled) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Turn on Bluetooth to host a direct link.",
                    recoverable = true,
                    action = ErrorAction.OPEN_BLUETOOTH_SETTINGS
                )
            )
            return
        }
        if (!NearbyPermissionHelper.hasBluetoothConnectPermission(appContext)) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Bluetooth permission is required to host.",
                    recoverable = true,
                    action = ErrorAction.OPEN_APP_SETTINGS
                )
            )
            return
        }
        scope.launch {
            try {
                val server = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                serverSocket = server
                _events.tryEmit(TransportEvent.Notice("Bluetooth direct link ready"))
                val clientSocket = server.accept()
                val remoteAddr = runCatching { clientSocket.remoteDevice?.address }.getOrNull() ?: "bt_peer"
                val remoteName = runCatching { clientSocket.remoteDevice?.name }.getOrNull() ?: "Player"
                runCatching { server.close() }
                serverSocket = null
                attachSocket(remoteAddr, remoteName, clientSocket)
            } catch (_: Exception) {
                if (serverSocket != null) {
                    _events.tryEmit(
                        TransportEvent.Error(
                            message = "Bluetooth direct listener stopped.",
                            recoverable = true,
                            action = ErrorAction.OPEN_BLUETOOTH_SETTINGS
                        )
                    )
                }
            }
        }
    }

    override fun stopAdvertising() {
        val srv = serverSocket
        serverSocket = null
        runCatching { srv?.close() }
    }

    @SuppressLint("MissingPermission")
    override fun startDiscovery(gameId: String) {
        val devices = NearbyPermissionHelper.getBondedBluetoothDevices(appContext)
        _events.tryEmit(TransportEvent.Notice("Showing paired Bluetooth devices"))
        devices.forEach { dev ->
            _events.tryEmit(
                TransportEvent.RoomFound(
                    DiscoveredRoom(
                        endpointId = "bt:${dev.address}",
                        roomId = "bt_${dev.address.takeLast(5).replace(":", "")}",
                        roomCode = dev.address.takeLast(5).replace(":", "").uppercase(),
                        hostName = dev.name.take(16),
                        gameId = gameId,
                        transportType = TransportType.BLUETOOTH_P2P,
                        currentPlayers = 1,
                        maxPlayers = 2,
                        pairedDeviceAddress = dev.address
                    )
                )
            )
        }
    }

    override fun stopDiscovery() = Unit

    @SuppressLint("MissingPermission")
    override fun connectToRoom(room: DiscoveredRoom, localDisplayName: String) {
        val addr = room.pairedDeviceAddress ?: room.endpointId.removePrefix("bt:")
        connectToPairedDevice(addr, room.hostName)
    }

    @SuppressLint("MissingPermission")
    fun connectToPairedDevice(address: String, displayName: String) {
        val adapter = btAdapter
        if (adapter == null || !adapter.isEnabled) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Turn on Bluetooth before connecting.",
                    recoverable = true,
                    action = ErrorAction.OPEN_BLUETOOTH_SETTINGS
                )
            )
            return
        }
        if (!NearbyPermissionHelper.hasBluetoothConnectPermission(appContext)) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Bluetooth permission is required to connect.",
                    recoverable = true,
                    action = ErrorAction.OPEN_APP_SETTINGS
                )
            )
            return
        }
        scope.launch {
            try {
                runCatching { adapter.cancelDiscovery() }
                val device: BluetoothDevice = adapter.getRemoteDevice(address)
                val socket = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                socket.connect()
                attachSocket("bt:$address", displayName.take(16).ifBlank { "Host" }, socket)
            } catch (_: Exception) {
                _events.tryEmit(
                    TransportEvent.Error(
                        message = "Could not connect to $displayName. Ensure the host created a room first.",
                        recoverable = true,
                        action = ErrorAction.RETRY
                    )
                )
            }
        }
    }

    private fun attachSocket(peerId: String, peerName: String, socket: BluetoothSocket) {
        try {
            val out = DataOutputStream(socket.outputStream)
            val input = DataInputStream(socket.inputStream)
            sockets[peerId] = socket
            outputs[peerId] = out
            _events.tryEmit(TransportEvent.PeerConnected(peerId, peerName))
            scope.launch {
                try {
                    while (socket.isConnected) {
                        val len = input.readInt()
                        if (len <= 0 || len > MAX_PAYLOAD_BYTES) {
                            _events.tryEmit(TransportEvent.Error("Oversized packet ignored"))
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
        val sock = sockets.remove(endpointId)
        outputs.remove(endpointId)
        runCatching { sock?.close() }
        if (sock != null) {
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId, "Disconnected"))
        }
    }

    override fun stopAll() {
        stopAdvertising()
        sockets.keys.toList().forEach { disconnectPeer(it) }
        scope.cancel()
    }
}
