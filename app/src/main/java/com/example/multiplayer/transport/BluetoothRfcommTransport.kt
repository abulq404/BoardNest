package com.example.multiplayer.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.example.multiplayer.protocol.MAX_PAYLOAD_BYTES
import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Primary rock-solid Classic Bluetooth RFCOMM 2-player transport.
 * Zero Google Play Services Nearby dependency — no code 8029, no GPS needed on Android 12+.
 *
 * Host: listens via secure RFCOMM with automatic insecure RFCOMM fallback for OEM phones.
 * Guest: lists paired phones (filtered strictly to PHONE/COMPUTER) + supports live discovery
 *        of unpaired phones via ACTION_FOUND (cancelling discovery right before connect).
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

    private val _discoveredDevices = MutableStateFlow<List<PairedBluetoothDeviceInfo>>(emptyList())
    val discoveredDevices: StateFlow<List<PairedBluetoothDeviceInfo>> = _discoveredDevices.asStateFlow()

    private val _isDiscoveringUnpaired = MutableStateFlow(false)
    val isDiscoveringUnpaired: StateFlow<Boolean> = _isDiscoveringUnpaired.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: BluetoothServerSocket? = null
    private var insecureServerSocket: BluetoothServerSocket? = null
    private var discoveryReceiver: BroadcastReceiver? = null
    private val sockets = ConcurrentHashMap<String, BluetoothSocket>()
    private val outgoingQueues = ConcurrentHashMap<String, DualPriorityQueue<ByteArray>>()
    private val seenAddresses = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var connectingInProgress = false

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
        stopDiscovery()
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
                    message = "Allow Bluetooth permission to host.",
                    recoverable = true,
                    action = ErrorAction.OPEN_APP_SETTINGS
                )
            )
            return
        }
        scope.launch {
            runCatching { adapter.cancelDiscovery() }
            try {
                // Start secure listener; fall back cleanly to insecure if OEM rejects or prompts stall
                val secureServer = runCatching {
                    adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                }.getOrNull()
                val insecureServer = runCatching {
                    adapter.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                }.getOrNull()

                if (secureServer == null && insecureServer == null) {
                    _events.tryEmit(
                        TransportEvent.Error(
                            message = "Could not open Bluetooth listener. Check Bluetooth and retry.",
                            recoverable = true,
                            action = ErrorAction.OPEN_BLUETOOTH_SETTINGS
                        )
                    )
                    return@launch
                }
                serverSocket = secureServer
                insecureServerSocket = insecureServer
                _events.tryEmit(TransportEvent.Notice("Bluetooth direct link ready"))

                if (secureServer != null) {
                    scope.launch { acceptLoop(secureServer) }
                }
                if (insecureServer != null) {
                    scope.launch { acceptLoop(insecureServer) }
                }
            } catch (_: Exception) {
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

    @SuppressLint("MissingPermission")
    private fun acceptLoop(server: BluetoothServerSocket) {
        try {
            val clientSocket = server.accept()
            // Once a guest connects for a 2-player BT match, close listeners cleanly.
            val remoteAddr = runCatching { clientSocket.remoteDevice?.address }.getOrNull() ?: "bt_peer"
            val remoteName = runCatching { clientSocket.remoteDevice?.name }.getOrNull() ?: "Player"
            stopAdvertising()
            attachSocket("bt:$remoteAddr", remoteName, clientSocket)
        } catch (_: Exception) {
            // Expected when listener closes normally
        }
    }

    override fun stopAdvertising() {
        val srv1 = serverSocket
        val srv2 = insecureServerSocket
        serverSocket = null
        insecureServerSocket = null
        runCatching { srv1?.close() }
        runCatching { srv2?.close() }
    }

    @SuppressLint("MissingPermission")
    override fun startDiscovery(gameId: String) {
        val bonded = NearbyPermissionHelper.getBondedBluetoothDevices(appContext)
        seenAddresses.clear()
        bonded.forEach { seenAddresses.add(it.address) }
        _discoveredDevices.value = bonded
        _events.tryEmit(TransportEvent.Notice("Direct Bluetooth ready — pick a phone"))
    }

    /**
     * Triggers standard Android Classic Bluetooth inquiry scan to spot nearby UNPAIRED phones.
     * Cancels automatically before socket.connect().
     */
    @SuppressLint("MissingPermission")
    fun startUnpairedPhoneDiscovery() {
        val adapter = btAdapter
        if (adapter == null || !adapter.isEnabled) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Turn on Bluetooth to find unpaired phones.",
                    recoverable = true,
                    action = ErrorAction.OPEN_BLUETOOTH_SETTINGS
                )
            )
            return
        }
        if (!NearbyPermissionHelper.hasBluetoothScanPermission(appContext)) {
            _events.tryEmit(
                TransportEvent.Error(
                    message = "Allow Bluetooth scan permission to find unpaired phones.",
                    recoverable = true,
                    action = ErrorAction.OPEN_APP_SETTINGS
                )
            )
            return
        }

        unregisterDiscoveryReceiver()
        runCatching { if (adapter.isDiscovering) adapter.cancelDiscovery() }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        if (device == null) return
                        val addr = runCatching { device.address }.getOrNull() ?: return
                        if (!seenAddresses.add(addr)) return
                        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
                        val major = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
                        val info = PairedBluetoothDeviceInfo(
                            name = name,
                            address = addr,
                            majorDeviceClass = major,
                            isDiscoveredUnpaired = true
                        )
                        _discoveredDevices.value = (_discoveredDevices.value + info).sortedWith(
                            compareByDescending<PairedBluetoothDeviceInfo> {
                                BluetoothDeviceFilter.isPhoneCandidate(it.majorDeviceClass)
                            }.thenBy { it.name.lowercase() }
                        )
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isDiscoveringUnpaired.value = false
                    }
                }
            }
        }
        discoveryReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, filter)
            }
        }
        val started = runCatching { adapter.startDiscovery() }.getOrDefault(false)
        _isDiscoveringUnpaired.value = started
        if (started) {
            _events.tryEmit(TransportEvent.Notice("Scanning for nearby phones..."))
        } else {
            unregisterDiscoveryReceiver()
        }
    }

    @SuppressLint("MissingPermission")
    override fun stopDiscovery() {
        _isDiscoveringUnpaired.value = false
        unregisterDiscoveryReceiver()
        runCatching {
            if (NearbyPermissionHelper.hasBluetoothScanPermission(appContext)) {
                btAdapter?.cancelDiscovery()
            }
        }
    }

    private fun unregisterDiscoveryReceiver() {
        val r = discoveryReceiver ?: return
        discoveryReceiver = null
        runCatching { appContext.unregisterReceiver(r) }
    }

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
                    message = "Allow Bluetooth permission to connect.",
                    recoverable = true,
                    action = ErrorAction.OPEN_APP_SETTINGS
                )
            )
            return
        }
        if (connectingInProgress) return
        connectingInProgress = true

        // Critical for reliable RFCOMM connect: stop discovery immediately before connecting!
        stopDiscovery()

        scope.launch {
            try {
                val device: BluetoothDevice = adapter.getRemoteDevice(address)
                var connectedSocket: BluetoothSocket? = null

                // Attempt secure RFCOMM first, then insecure RFCOMM fallback for OEM compatibility
                val attempts = listOf<() -> BluetoothSocket>(
                    { device.createRfcommSocketToServiceRecord(SERVICE_UUID) },
                    { device.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID) }
                )
                for (factory in attempts) {
                    var candidate: BluetoothSocket? = null
                    try {
                        candidate = factory()
                        candidate.connect()
                        connectedSocket = candidate
                        break
                    } catch (_: Exception) {
                        runCatching { candidate?.close() }
                    }
                }

                if (connectedSocket != null) {
                    attachSocket(
                        peerId = "bt:$address",
                        peerName = displayName.take(16).ifBlank { "Host" },
                        socket = connectedSocket
                    )
                } else {
                    _events.tryEmit(
                        TransportEvent.Error(
                            message = "Ask them to tap Create Room on their phone first.",
                            recoverable = true,
                            action = ErrorAction.RETRY
                        )
                    )
                }
            } catch (_: Exception) {
                _events.tryEmit(
                    TransportEvent.Error(
                        message = "Ask them to tap Create Room on their phone first.",
                        recoverable = true,
                        action = ErrorAction.RETRY
                    )
                )
            } finally {
                connectingInProgress = false
            }
        }
    }

    private fun attachSocket(peerId: String, peerName: String, socket: BluetoothSocket) {
        try {
            val out = BufferedOutputStream(socket.outputStream)
            val input = BufferedInputStream(socket.inputStream)
            val outQueue = DualPriorityQueue<ByteArray>(highCapacity = 128, lowCapacity = 64)
            sockets[peerId] = socket
            outgoingQueues[peerId] = outQueue
            _events.tryEmit(TransportEvent.PeerConnected(peerId, peerName))

            // Dedicated IO writer coroutine strictly drains gameplay traffic before avatar chunks.
            scope.launch {
                try {
                    while (true) {
                        val frame = outQueue.takeBlocking() ?: break
                        LengthPrefixedFraming.writeFrame(out, frame)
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
                    while (socket.isConnected) {
                        val payload = LengthPrefixedFraming.readFrame(input) ?: break
                        _events.tryEmit(TransportEvent.BytesReceived(peerId, payload))
                    }
                } catch (_: Exception) {
                    // Normal disconnect or malformed frame
                } finally {
                    disconnectPeer(peerId)
                }
            }
        } catch (_: Exception) {
            disconnectPeer(peerId)
        }
    }

    override fun cancelPendingConnection(endpointId: String?) {
        connectingInProgress = false
        if (endpointId != null) disconnectPeer(endpointId)
    }

    override fun acceptConnection(endpointId: String) = Unit

    override fun rejectConnection(endpointId: String) {
        disconnectPeer(endpointId)
    }

    override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return false
        val queue = outgoingQueues[endpointId] ?: return false
        return queue.enqueueHigh(bytes)
    }

    override fun sendLowPriorityBytes(endpointId: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return false
        val queue = outgoingQueues[endpointId] ?: return false
        return queue.enqueueLow(bytes)
    }

    override fun broadcastBytes(bytes: ByteArray) {
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return
        outgoingQueues.keys.toList().forEach { peerId -> sendBytes(peerId, bytes) }
    }

    override fun disconnectPeer(endpointId: String) {
        val sock = sockets.remove(endpointId)
        val queue = outgoingQueues.remove(endpointId)
        queue?.close()
        runCatching { sock?.close() }
        if (sock != null) {
            _events.tryEmit(TransportEvent.PeerDisconnected(endpointId, "Disconnected"))
        }
    }

    override fun stopAll() {
        stopAdvertising()
        stopDiscovery()
        sockets.keys.toList().forEach { disconnectPeer(it) }
        scope.cancel()
    }
}
