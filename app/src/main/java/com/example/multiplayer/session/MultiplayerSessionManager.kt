package com.example.multiplayer.session

import com.example.core.engine.DiceRoller
import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import com.example.games.carrom.CarromEngine
import com.example.games.carrom.CarromMove
import com.example.games.carrom.CarromState
import com.example.games.chess.ChessColor
import com.example.games.chess.ChessEngine
import com.example.games.chess.ChessMove
import com.example.games.chess.ChessPieceType
import com.example.games.chess.ChessState
import com.example.games.dots.DotsAndBoxesEngine
import com.example.games.dots.DotsEdgeMove
import com.example.games.dots.DotsState
import com.example.games.dots.EdgeOrientation
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoMove
import com.example.games.ludo.LudoRules
import com.example.games.ludo.LudoState
import com.example.games.shologuti.SholoGutiEngine
import com.example.games.shologuti.SholoGutiMove
import com.example.games.shologuti.SholoGutiState
import com.example.games.tictactoe.TicTacToeEngine
import com.example.games.tictactoe.TicTacToeMove
import com.example.games.tictactoe.TicTacToeState
import com.example.multiplayer.protocol.AFK_TIMEOUT_THRESHOLD
import com.example.multiplayer.protocol.AckPayload
import com.example.multiplayer.protocol.AfkTakeoverPayload
import com.example.multiplayer.protocol.CarromShootActionDto
import com.example.multiplayer.protocol.ChessMoveActionDto
import com.example.multiplayer.protocol.TicTacToeMoveActionDto
import com.example.multiplayer.protocol.DiceCommitPayload
import com.example.multiplayer.protocol.DiceRevealPayload
import com.example.multiplayer.protocol.DotsEdgeActionDto
import com.example.multiplayer.protocol.FairDiceProtocol
import com.example.multiplayer.protocol.HEARTBEAT_INTERVAL_MS
import com.example.multiplayer.protocol.HelloPayload
import com.example.multiplayer.protocol.IdempotencyCache
import com.example.multiplayer.protocol.LeavePayload
import com.example.multiplayer.protocol.LobbyRulesDto
import com.example.multiplayer.protocol.LobbySeatDto
import com.example.multiplayer.protocol.LobbyUpdatePayload
import com.example.multiplayer.protocol.LudoMoveActionDto
import com.example.multiplayer.protocol.MessageType
import com.example.multiplayer.protocol.MultiplayerEnvelope
import com.example.multiplayer.protocol.PROTOCOL_VERSION
import com.example.multiplayer.protocol.PeerProfileDto
import com.example.multiplayer.protocol.PingPongPayload
import com.example.multiplayer.protocol.PlayerActionPayload
import com.example.multiplayer.protocol.ProfileValidator
import com.example.multiplayer.protocol.ProtocolCodec
import com.example.multiplayer.protocol.RECONNECT_TIMEOUT_MS
import com.example.multiplayer.protocol.ROOM_SCAN_TIMEOUT_MS
import com.example.multiplayer.protocol.ReconnectReqPayload
import com.example.multiplayer.protocol.RejectPayload
import com.example.multiplayer.protocol.RejectReason
import com.example.multiplayer.protocol.RematchPayload
import com.example.multiplayer.protocol.SeatRole
import com.example.multiplayer.protocol.SholoMoveActionDto
import com.example.multiplayer.protocol.StartGamePayload
import com.example.multiplayer.protocol.StateSnapshotPayload
import com.example.multiplayer.protocol.TransportType
import com.example.multiplayer.protocol.WelcomePayload
import com.example.core.engine.SeriesFormat
import com.example.core.engine.SeriesTracker
import com.example.core.engine.TurnTimerPreset
import com.example.multiplayer.protocol.AvatarChunkPayload
import com.example.multiplayer.protocol.AvatarChunker
import com.example.multiplayer.protocol.AvatarRequestPayload
import com.example.multiplayer.protocol.CanonicalColorSync
import com.example.multiplayer.protocol.ReactionPayload
import com.example.multiplayer.protocol.ResumeMatchReqPayload
import com.example.multiplayer.transport.BluetoothRfcommTransport
import com.example.multiplayer.transport.DiscoveredRoom
import com.example.multiplayer.transport.ErrorAction
import com.example.multiplayer.transport.PairedBluetoothDeviceInfo
import com.example.multiplayer.transport.RoomDeduplicator
import com.example.multiplayer.transport.TransportEvent
import com.example.multiplayer.transport.TransportLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Host-authoritative offline multiplayer session coordinator.
 * Works identically over NearbyConnectionsTransport, LocalLanTransport, and LoopbackFakeTransport.
 */
class MultiplayerSessionManager(
    private val scope: CoroutineScope,
    private val localPeerId: String = "peer_${UUID.randomUUID().toString().take(8)}",
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val enableBackgroundTimers: Boolean = true
) {
    sealed class SessionEvent {
        data object OpenLobby : SessionEvent()
        data class MatchStarted(val gameId: GameId) : SessionEvent()
        data object HostClosedRoom : SessionEvent()
        data object ReturnToNearby : SessionEvent()
        data class Kicked(val reason: String) : SessionEvent()
    }

    private val _nearbyState = MutableStateFlow(NearbyUiState())
    val nearbyState: StateFlow<NearbyUiState> = _nearbyState.asStateFlow()

    private val _lobbyState = MutableStateFlow(LobbyUiState())
    val lobbyState: StateFlow<LobbyUiState> = _lobbyState.asStateFlow()

    private val _overlayState = MutableStateFlow(MultiplayerGameOverlayState())
    val overlayState: StateFlow<MultiplayerGameOverlayState> = _overlayState.asStateFlow()

    private val _dotsState = MutableStateFlow<DotsState?>(null)
    val dotsState: StateFlow<DotsState?> = _dotsState.asStateFlow()

    private val _ludoState = MutableStateFlow<LudoState?>(null)
    val ludoState: StateFlow<LudoState?> = _ludoState.asStateFlow()

    private val _sholoState = MutableStateFlow<SholoGutiState?>(null)
    val sholoState: StateFlow<SholoGutiState?> = _sholoState.asStateFlow()

    private val _carromState = MutableStateFlow<CarromState?>(null)
    val carromState: StateFlow<CarromState?> = _carromState.asStateFlow()

    private val _chessState = MutableStateFlow<ChessState?>(null)
    val chessState: StateFlow<ChessState?> = _chessState.asStateFlow()

    private val _ticTacToeState = MutableStateFlow<TicTacToeState?>(null)
    val ticTacToeState: StateFlow<TicTacToeState?> = _ticTacToeState.asStateFlow()

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    private val dotsEngine = DotsAndBoxesEngine()
    private val ludoEngine = LudoEngine()
    private val sholoEngine = SholoGutiEngine()
    private val carromEngine = CarromEngine()
    private val chessEngine = ChessEngine()
    private val ticTacToeEngine = TicTacToeEngine()

    private val idempotency = IdempotencyCache(512)
    private val peerIdToEndpoint = ConcurrentHashMap<String, String>()
    private val endpointToPeerId = ConcurrentHashMap<String, String>()
    private val lastPongMsByPeer = ConcurrentHashMap<String, Long>()

    private var transport: TransportLayer? = null
    private var transportJob: Job? = null
    private var scanTimeoutJob: Job? = null
    private var connectTimeoutJob: Job? = null
    private var pendingRollAckJob: Job? = null
    private var ludoNoMovesSkipJob: Job? = null
    private var heartbeatJob: Job? = null
    private var turnTimerJob: Job? = null
    private var aiTurnJob: Job? = null
    private var reconnectCountdownJob: Job? = null

    private var localProfile: PeerProfileDto = PeerProfileDto(localPeerId, "Player 1")
    private var isHost: Boolean = false
    private var hostEndpointId: String? = null
    private var roomId: String = ""
    private var roomCode: String = ""
    private var currentGameId: GameId = GameId.DOTS_AND_BOXES
    private var currentMode: MatchMode = MatchMode.BLUETOOTH
    private var matchActive: Boolean = false
    private var currentMatchId: String = ""
    private var seqCounter: Long = 0L
    private var lastAppliedHostSeq: Long = 0L
    private var rollIndexCounter: Int = 0
    private var pendingHostDiceCommit: FairDiceProtocol.PendingCommit? = null
    private var lastReceivedDiceCommit: DiceCommitPayload? = null
    private var lastVerifiedRolls: Int = 0
    private var integrityMismatch: Boolean = false
    private var lastKnownTurnSeq: Int = 0
    private var turnDeadlineEpochMs: Long = 0L
    private var lastPongFromHostMs: Long = 0L
    private var guestZeroSinceMs: Long = 0L
    private var guestZeroResyncSent: Boolean = false
    private var ticTacToeNextFirstSeat: Int = 0
    private var ticTacToeCumulativeScores: List<Int> = listOf(0, 0)
    private var isRematchSwapPending: Boolean = false
    private var activeReactionJob: Job? = null
    private val reactionCooldown = ReactionCooldown(cooldownMs = 3_000L)
    private var localAvatarBytesProvider: () -> ByteArray? = { null }
    private var onPeerAvatarReceived: (hash: String, bytes: ByteArray) -> Unit = { _, _ -> }
    private var hasPeerAvatarCached: (hash: String) -> Boolean = { false }
    private val avatarReassemblers = ConcurrentHashMap<String, AvatarChunker.Reassembler>()

    fun configureAvatarCallbacks(
        localBytesProvider: () -> ByteArray?,
        hasCached: (String) -> Boolean,
        onReceived: (String, ByteArray) -> Unit
    ) {
        localAvatarBytesProvider = localBytesProvider
        hasPeerAvatarCached = hasCached
        onPeerAvatarReceived = onReceived
    }

    fun maxSeatsFor(gameId: GameId, mode: MatchMode): Int = when {
        mode == MatchMode.BLUETOOTH -> 2
        gameId == GameId.SHOLO_GUTI || gameId == GameId.CHESS || gameId == GameId.TIC_TAC_TOE -> 2
        else -> 4
    }

    fun turnDurationFor(gameId: GameId): Int {
        val preset = _lobbyState.value.rules.turnTimerPreset
        return if (gameId == GameId.CHESS) {
            preset.secondsFor(GameId.CHESS, currentMode).takeIf { it > 0 } ?: _lobbyState.value.rules.chessClockSeconds
        } else {
            preset.secondsFor(gameId, currentMode).coerceAtLeast(10)
        }
    }

    fun attachTransport(
        newTransport: TransportLayer,
        gameId: GameId,
        mode: MatchMode,
        profile: PeerProfileDto,
        usingLocalWifiFallback: Boolean = false,
        usingClassicBluetoothFallback: Boolean = false,
        initialTab: NearbyTab = NearbyTab.JOIN
    ) {
        detachTransport()
        transport = newTransport
        currentGameId = gameId
        currentMode = mode
        localProfile = ProfileValidator.sanitizeProfile(profile.copy(peerId = localPeerId))
        isHost = false
        matchActive = false
        _nearbyState.value = NearbyUiState(
            gameId = gameId,
            matchMode = mode,
            transportType = newTransport.transportType,
            selectedTab = initialTab,
            phase = NearbyPhase.IDLE
        )
        transportJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            newTransport.events.collect { event ->
                handleTransportEvent(event)
            }
        }
    }

    fun setNearbyTab(tab: NearbyTab) {
        _nearbyState.update { it.copy(selectedTab = tab, errorMessage = null, errorAction = ErrorAction.NONE) }
        if (tab == NearbyTab.HOST) {
            stopScanning()
        }
    }

    fun updatePairedDevices(devices: List<PairedBluetoothDeviceInfo>) {
        _nearbyState.update { it.copy(pairedDevices = devices) }
    }

    fun setDiscoveringUnpairedBt(discovering: Boolean) {
        _nearbyState.update { it.copy(isDiscoveringUnpairedBt = discovering) }
    }

    fun updateLocalProfile(profile: PeerProfileDto) {
        val sanitized = ProfileValidator.sanitizeProfile(profile.copy(peerId = localPeerId))
        localProfile = sanitized
        val lobby = _lobbyState.value
        if (lobby.roomId.isBlank()) return
        if (isHost) {
            val updated = lobby.seats.map { seat ->
                if (seat.seatIndex == 0) {
                    seat.copy(
                        displayName = sanitized.displayName,
                        avatarStyleIndex = sanitized.avatarStyleIndex,
                        avatarBytesBase64 = sanitized.avatarBytesBase64
                    )
                } else seat
            }
            updateLobbySeatsAsHost(updated)
        } else {
            val payload = PlayerActionPayload(
                actionKind = "PROFILE_UPDATE",
                seatIndex = lobby.localSeatIndex,
                turnSeq = lastKnownTurnSeq,
                actionJson = ProtocolCodec.encodePayload(sanitized)
            )
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
        }
    }

    fun startScanning() {
        val t = transport ?: return
        stopScanTimeout()
        _nearbyState.update {
            it.copy(
                selectedTab = NearbyTab.JOIN,
                phase = NearbyPhase.SCANNING,
                rooms = emptyList(),
                errorMessage = null,
                errorAction = ErrorAction.NONE,
                scanTimedOut = false
            )
        }
        t.startDiscovery(currentGameId.name)
        if (enableBackgroundTimers) {
            scanTimeoutJob = scope.launch {
                delay(ROOM_SCAN_TIMEOUT_MS.coerceAtLeast(1_000L))
                val current = _nearbyState.value
                if (current.phase == NearbyPhase.SCANNING && current.rooms.isEmpty()) {
                    _nearbyState.update { it.copy(phase = NearbyPhase.EMPTY_SCAN, scanTimedOut = true) }
                }
            }
        }
    }

    fun stopScanning() {
        stopScanTimeout()
        transport?.stopDiscovery()
    }

    fun hostRoom(rules: LobbyRulesDto = LobbyRulesDto()) {
        val t = transport ?: return
        stopScanning()
        isHost = true
        matchActive = false
        seqCounter = 0L
        lastAppliedHostSeq = 0L
        lastVerifiedRolls = 0
        integrityMismatch = false
        idempotency.clear()
        peerIdToEndpoint.clear()
        endpointToPeerId.clear()

        roomCode = "%04d".format(Random.nextInt(1000, 10_000))
        roomId = "room_$roomCode"
        val maxSeats = maxSeatsFor(currentGameId, currentMode)

        val seats = List(maxSeats) { idx ->
            if (idx == 0) {
                LobbySeatDto(
                    seatIndex = 0,
                    role = SeatRole.HOST,
                    peerId = localPeerId,
                    displayName = localProfile.displayName,
                    colorIndex = defaultColorForSeat(currentGameId, maxSeats, 0),
                    avatarStyleIndex = localProfile.avatarStyleIndex,
                    avatarBytesBase64 = localProfile.avatarBytesBase64,
                    isReady = true,
                    isConnected = true
                )
            } else {
                LobbySeatDto(
                    seatIndex = idx,
                    role = SeatRole.OPEN,
                    colorIndex = defaultColorForSeat(currentGameId, maxSeats, idx),
                    isReady = false,
                    isConnected = false
                )
            }
        }

        _lobbyState.value = LobbyUiState(
            roomId = roomId,
            roomCode = roomCode,
            gameId = currentGameId,
            matchMode = currentMode,
            transportType = t.transportType,
            isHost = true,
            localPeerId = localPeerId,
            localSeatIndex = 0,
            maxSeats = maxSeats,
            rules = rules,
            seats = seats,
            canStart = computeCanStart(seats),
            isLocalReady = true
        )
        _nearbyState.update { it.copy(phase = NearbyPhase.HOSTING, errorMessage = null) }

        t.startAdvertising(
            roomId = roomId,
            roomCode = roomCode,
            hostName = localProfile.displayName,
            gameId = currentGameId.name,
            maxPlayers = maxSeats,
            hostAvatarStyle = localProfile.avatarStyleIndex,
            hostColorIndex = localProfile.preferredColorIndex
        )
        startHeartbeatLoop()
        _events.tryEmit(SessionEvent.OpenLobby)
    }

    fun swapLobbyColorsAsHost() {
        if (!isHost) return
        val lobby = _lobbyState.value
        if (lobby.seats.size < 2) return
        val swapped = CanonicalColorSync.swapTwoPlayerColors(lobby.seats)
        updateLobbySeatsAsHost(swapped)
    }

    fun sendReaction(reaction: QuickReaction): Boolean {
        val now = clockMs()
        if (!reactionCooldown.trySend(now)) return false
        val localSeat = _overlayState.value.localSeatIndex
        val payload = ReactionPayload(
            reactionCode = reaction.name,
            senderSeatIndex = localSeat,
            sentAtMs = now
        )
        showReactionBanner(localSeat, reaction, now)
        if (isHost) {
            broadcast(MessageType.REACTION, ProtocolCodec.encodePayload(payload))
        } else {
            sendToHost(MessageType.REACTION, ProtocolCodec.encodePayload(payload))
        }
        return true
    }

    private fun showReactionBanner(seatIndex: Int, reaction: QuickReaction, nowMs: Long) {
        activeReactionJob?.cancel()
        _overlayState.update {
            it.copy(activeReaction = ActiveReactionBanner(seatIndex, reaction, nowMs))
        }
        if (enableBackgroundTimers) {
            activeReactionJob = scope.launch {
                delay(2_200L)
                _overlayState.update { current ->
                    if (current.activeReaction?.shownAtMs == nowMs) current.copy(activeReaction = null)
                    else current
                }
            }
        }
    }

    fun joinRoom(room: DiscoveredRoom) {
        if (room.isWrongGame) return
        val t = transport ?: return
        stopScanning()
        isHost = false
        matchActive = false
        roomId = room.roomId
        roomCode = room.roomCode
        hostEndpointId = room.endpointId
        _nearbyState.update {
            it.copy(
                phase = NearbyPhase.CONNECTING,
                connectingRoom = room,
                errorMessage = null,
                errorAction = ErrorAction.NONE
            )
        }
        t.connectToRoom(room, localProfile.displayName)
        startConnectTimeout("Could not connect to ${room.hostName}. Check that Create Room is open.", ErrorAction.RETRY)
    }

    fun connectPairedBluetoothDevice(device: PairedBluetoothDeviceInfo) {
        val room = DiscoveredRoom(
            endpointId = "bt:${device.address}",
            roomId = "bt_${device.address.takeLast(5).replace(":", "")}",
            roomCode = device.address.takeLast(5).replace(":", "").uppercase(),
            hostName = device.name.take(16),
            gameId = currentGameId.name,
            transportType = TransportType.BLUETOOTH_P2P,
            pairedDeviceAddress = device.address
        )
        val t = transport
        if (t is BluetoothRfcommTransport) {
            stopScanning()
            isHost = false
            matchActive = false
            roomId = room.roomId
            roomCode = room.roomCode
            hostEndpointId = room.endpointId
            _nearbyState.update {
                it.copy(
                    phase = NearbyPhase.CONNECTING,
                    connectingRoom = room,
                    errorMessage = null,
                    errorAction = ErrorAction.NONE
                )
            }
            t.connectToPairedDevice(device.address, device.name)
            startConnectTimeout("Could not connect to ${device.name}. Ask them to tap Create Room first.", ErrorAction.RETRY)
        } else {
            joinRoom(room)
        }
    }

    private fun startConnectTimeout(message: String, action: ErrorAction) {
        connectTimeoutJob?.cancel()
        if (!enableBackgroundTimers) return
        connectTimeoutJob = scope.launch {
            delay(6_000L)
            if (_nearbyState.value.phase == NearbyPhase.CONNECTING) {
                val target = _nearbyState.value.connectingRoom?.endpointId ?: hostEndpointId
                transport?.cancelPendingConnection(target)
                hostEndpointId = null
                _nearbyState.update {
                    it.copy(
                        phase = NearbyPhase.ERROR,
                        errorMessage = message,
                        errorAction = action,
                        connectingRoom = null
                    )
                }
            }
        }
    }

    private fun cancelConnectTimeout() {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
    }

    fun cancelConnecting() {
        cancelConnectTimeout()
        val target = _nearbyState.value.connectingRoom?.endpointId ?: hostEndpointId
        transport?.cancelPendingConnection(target)
        hostEndpointId = null
        _nearbyState.update {
            it.copy(
                phase = if (it.rooms.isEmpty()) NearbyPhase.EMPTY_SCAN else NearbyPhase.SCANNING,
                connectingRoom = null
            )
        }
    }

    fun toggleLocalReady() {
        val lobby = _lobbyState.value
        if (isHost) return
        val nextReady = !lobby.isLocalReady
        _lobbyState.update { it.copy(isLocalReady = nextReady) }
        val payload = PlayerActionPayload(
            actionKind = "READY_TOGGLE",
            seatIndex = lobby.localSeatIndex,
            turnSeq = lastKnownTurnSeq,
            actionJson = if (nextReady) "true" else "false"
        )
        sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
    }

    fun addComputerSeat() {
        if (!isHost) return
        val seats = _lobbyState.value.seats.toMutableList()
        val openIdx = seats.indexOfFirst { it.role == SeatRole.OPEN }
        if (openIdx == -1) return
        seats[openIdx] = seats[openIdx].copy(
            role = SeatRole.COMPUTER,
            peerId = "ai_$openIdx",
            displayName = "Computer ${openIdx}",
            isReady = true,
            isConnected = true
        )
        updateLobbySeatsAsHost(seats)
    }

    fun removeSeatMember(seatIndex: Int) {
        if (!isHost || seatIndex == 0) return
        val seats = _lobbyState.value.seats.toMutableList()
        val target = seats.getOrNull(seatIndex) ?: return
        if (target.role == SeatRole.GUEST && target.peerId != null) {
            val endpoint = peerIdToEndpoint.remove(target.peerId)
            if (endpoint != null) {
                endpointToPeerId.remove(endpoint)
                sendToEndpoint(
                    endpoint,
                    MessageType.KICK,
                    ProtocolCodec.encodePayload(LeavePayload(target.peerId, "Removed by host"))
                )
                transport?.disconnectPeer(endpoint)
            }
        }
        seats[seatIndex] = LobbySeatDto(
            seatIndex = seatIndex,
            role = SeatRole.OPEN,
            colorIndex = target.colorIndex,
            isReady = false,
            isConnected = false
        )
        updateLobbySeatsAsHost(seats)
    }

    fun updateRulesAsHost(rules: LobbyRulesDto) {
        if (!isHost) return
        val lobby = _lobbyState.value
        val anyGuestReady = lobby.seats.any { it.role == SeatRole.GUEST && it.isReady }
        if (anyGuestReady) return
        _lobbyState.update { it.copy(rules = rules) }
        broadcastLobbyUpdate()
    }

    fun startMatchAsHost() {
        if (!isHost) return
        val lobby = _lobbyState.value
        val activeSeats = lobby.seats.filter { it.role != SeatRole.OPEN }
        if (!computeCanStart(lobby.seats)) return

        // Stop advertising and discovery immediately upon match start
        transport?.stopAdvertising()
        transport?.stopDiscovery()

        val workingSeats = if (isRematchSwapPending && activeSeats.size == 2) {
            CanonicalColorSync.swapTwoPlayerColors(activeSeats)
        } else {
            activeSeats
        }
        val swappedToast = if (isRematchSwapPending && activeSeats.size == 2) "Colors swapped" else null
        isRematchSwapPending = false

        val normalizedSeats = workingSeats.mapIndexed { idx, s ->
            s.copy(seatIndex = idx, consecutiveTimeouts = 0)
        }
        val seatAssignments = CanonicalColorSync.buildAssignments(normalizedSeats)
        val playerSeats = normalizedSeats.mapIndexed { idx, s ->
            PlayerSeat(
                seatIndex = idx,
                name = s.displayName.ifBlank { "Player ${idx + 1}" },
                kind = if (s.role == SeatRole.COMPUTER) SeatKind.COMPUTER else SeatKind.HUMAN,
                colorIndex = s.colorIndex,
                isHost = s.role == SeatRole.HOST,
                isReady = true
            )
        }

        val ruleConfig = buildRuleConfig(currentGameId, lobby.rules)
        val durationSec = turnDurationFor(currentGameId)
        val deadline = clockMs() + durationSec * 1000L
        turnDeadlineEpochMs = deadline
        lastKnownTurnSeq = 0
        lastVerifiedRolls = 0
        integrityMismatch = false
        rollIndexCounter = 0
        matchActive = true
        currentMatchId = UUID.randomUUID().toString().take(12)

        val (initialJson, checksum) = when (currentGameId) {
            GameId.DOTS_AND_BOXES -> {
                val st = dotsEngine.initialState(playerSeats, ruleConfig, clockMs())
                    .copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
                _dotsState.value = st
                dotsEngine.serialize(st) to dotsEngine.stateChecksum(st)
            }
            GameId.LUDO -> {
                val st = ludoEngine.initialState(playerSeats, ruleConfig, clockMs())
                    .copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
                _ludoState.value = st
                ludoEngine.serialize(st) to ludoEngine.stateChecksum(st)
            }
            GameId.SHOLO_GUTI -> {
                val st = sholoEngine.initialState(playerSeats, ruleConfig, clockMs())
                    .copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
                _sholoState.value = st
                sholoEngine.serialize(st) to sholoEngine.stateChecksum(st)
            }
            GameId.CARROM -> {
                val st = carromEngine.initialState(playerSeats, ruleConfig, clockMs())
                    .copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
                _carromState.value = st
                carromEngine.serialize(st) to carromEngine.stateChecksum(st)
            }
            GameId.CHESS -> {
                val st = chessEngine.initialState(playerSeats, ruleConfig, clockMs())
                _chessState.value = st
                chessEngine.serialize(st) to chessEngine.stateChecksum(st)
            }
            GameId.TIC_TAC_TOE -> {
                val variant = TicTacToeEngine.parseVariant(ruleConfig.variantPreset)
                val first = ticTacToeNextFirstSeat
                val st = ticTacToeEngine.initialStateWithFirstSeat(
                    seats = playerSeats,
                    variant = variant,
                    firstSeatIndex = first,
                    scores = ticTacToeCumulativeScores
                ).copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
                ticTacToeNextFirstSeat = 1 - first
                _ticTacToeState.value = st
                ticTacToeEngine.serialize(st) to ticTacToeEngine.stateChecksum(st)
            }
        }

        val activeSeries = if (_overlayState.value.seriesState.format == lobby.rules.seriesFormat &&
            !_overlayState.value.seriesState.isSeriesComplete &&
            _overlayState.value.matchId.isNotBlank()
        ) {
            _overlayState.value.seriesState
        } else {
            SeriesTracker.start(lobby.rules.seriesFormat)
        }

        _lobbyState.update { it.copy(seats = normalizedSeats) }
        _overlayState.value = MultiplayerGameOverlayState(
            isActive = true,
            isHost = true,
            matchId = currentMatchId,
            roomCode = roomCode,
            localSeatIndex = 0,
            seats = normalizedSeats,
            seatAssignments = seatAssignments,
            connectionStatus = ConnectionStatus.CONNECTED,
            verifiedRollsCount = 0,
            hasIntegrityMismatch = false,
            seriesState = activeSeries,
            toastMessage = swappedToast
        )

        val startPayload = StartGamePayload(
            roomId = roomId,
            matchId = currentMatchId,
            gameId = currentGameId.name,
            rulesJson = ProtocolCodec.encodePayload(lobby.rules),
            initialStateJson = initialJson,
            stateChecksum = checksum,
            seats = normalizedSeats,
            seatAssignments = seatAssignments,
            turnSeq = 0,
            turnDeadlineMs = deadline,
            turnDurationSeconds = durationSec,
            turnTimerPreset = lobby.rules.turnTimerPreset,
            seriesFormat = lobby.rules.seriesFormat
        )
        broadcast(MessageType.START_GAME, ProtocolCodec.encodePayload(startPayload))

        if (currentGameId == GameId.LUDO) {
            prepareAndSendDiceCommit(turnSeq = 0, seatIndex = 0)
        }
        startTurnTimerLoop()
        maybeTriggerHostAiTurn()
        _events.tryEmit(SessionEvent.MatchStarted(currentGameId))
    }

    // =========================================================================
    // In-Game Actions (called by UI on both Host and Guest)
    // =========================================================================

    fun submitDotsEdge(move: DotsEdgeMove) {
        val st = _dotsState.value ?: return
        val localSeat = _overlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat || st.phase == TurnPhase.FINISHED) return
        val dto = DotsEdgeActionDto(move.row, move.col, move.orientation == EdgeOrientation.HORIZONTAL)
        val payload = PlayerActionPayload(
            actionKind = "DOTS_EDGE",
            seatIndex = localSeat,
            turnSeq = lastKnownTurnSeq,
            actionJson = ProtocolCodec.encodePayload(dto)
        )
        if (isHost) {
            handleHostPlayerAction(localPeerId, UUID.randomUUID().toString(), payload, isLocal = true)
        } else {
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
        }
    }

    fun submitLudoRollRequest() {
        val st = _ludoState.value ?: return
        val localSeat = _overlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat || st.phase != TurnPhase.WAITING_FOR_ROLL) return
        if (!isHost && _overlayState.value.pendingRollAck) return
        val clientNonce = FairDiceProtocol.generateNonceHex(16)
        val payload = PlayerActionPayload(
            actionKind = "ROLL_REQUEST",
            seatIndex = localSeat,
            turnSeq = lastKnownTurnSeq,
            clientNonceHex = clientNonce
        )
        if (isHost) {
            handleHostPlayerAction(localPeerId, UUID.randomUUID().toString(), payload, isLocal = true)
        } else {
            _overlayState.update {
                it.copy(pendingRollAck = true, connectionStatus = ConnectionStatus.SYNCING)
            }
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
            pendingRollAckJob?.cancel()
            if (enableBackgroundTimers) {
                pendingRollAckJob = scope.launch {
                    delay(3_000L)
                    if (_overlayState.value.pendingRollAck) {
                        _overlayState.update {
                            it.copy(
                                pendingRollAck = false,
                                connectionStatus = ConnectionStatus.SYNCING,
                                toastMessage = "Retrying sync..."
                            )
                        }
                        retrySyncNow()
                    }
                }
            }
        }
    }

    fun submitTicTacToeMove(cellIndex: Int) {
        val st = _ticTacToeState.value ?: return
        val localSeat = _overlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat || st.phase == TurnPhase.FINISHED) return
        val payload = PlayerActionPayload(
            actionKind = "TTT_PLACE",
            seatIndex = localSeat,
            turnSeq = lastKnownTurnSeq,
            actionJson = ProtocolCodec.encodePayload(TicTacToeMoveActionDto(cellIndex))
        )
        if (isHost) {
            handleHostPlayerAction(localPeerId, UUID.randomUUID().toString(), payload, isLocal = true)
        } else {
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
        }
    }

    /** Manually triggers an immediate resync request to the Host (safe to call from Retry button). */
    fun retrySyncNow() {
        if (isHost || hostEndpointId == null) return
        _overlayState.update { it.copy(connectionStatus = ConnectionStatus.SYNCING) }
        sendToHost(
            MessageType.RECONNECT_REQ,
            ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
        )
    }

    fun submitLudoTokenMove(tokenIndex: Int) {
        val st = _ludoState.value ?: return
        val localSeat = _overlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat || st.phase != TurnPhase.WAITING_FOR_MOVE) return
        val payload = PlayerActionPayload(
            actionKind = "LUDO_MOVE",
            seatIndex = localSeat,
            turnSeq = lastKnownTurnSeq,
            actionJson = ProtocolCodec.encodePayload(LudoMoveActionDto(tokenIndex))
        )
        if (isHost) {
            handleHostPlayerAction(localPeerId, UUID.randomUUID().toString(), payload, isLocal = true)
        } else {
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
        }
    }

    fun submitSholoMove(move: SholoGutiMove) {
        val st = _sholoState.value ?: return
        val localSeat = _overlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat || st.phase == TurnPhase.FINISHED) return
        val payload = when (move) {
            is SholoGutiMove.Step -> PlayerActionPayload(
                actionKind = "SHOLO_MOVE",
                seatIndex = localSeat,
                turnSeq = lastKnownTurnSeq,
                actionJson = ProtocolCodec.encodePayload(SholoMoveActionDto(move.from, move.to, null))
            )
            is SholoGutiMove.Capture -> PlayerActionPayload(
                actionKind = "SHOLO_MOVE",
                seatIndex = localSeat,
                turnSeq = lastKnownTurnSeq,
                actionJson = ProtocolCodec.encodePayload(SholoMoveActionDto(move.from, move.to, move.over))
            )
            SholoGutiMove.EndChain -> PlayerActionPayload(
                actionKind = "SHOLO_END_CHAIN",
                seatIndex = localSeat,
                turnSeq = lastKnownTurnSeq
            )
        }
        if (isHost) {
            handleHostPlayerAction(localPeerId, UUID.randomUUID().toString(), payload, isLocal = true)
        } else {
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
        }
    }

    fun submitCarromShoot(baselinePos: Double, dirX: Double, dirY: Double, power: Double) {
        val st = _carromState.value ?: return
        val localSeat = _overlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat || st.phase == TurnPhase.FINISHED) return
        val dto = CarromShootActionDto(baselinePos, dirX, dirY, power)
        val payload = PlayerActionPayload(
            actionKind = "CARROM_SHOOT",
            seatIndex = localSeat,
            turnSeq = lastKnownTurnSeq,
            actionJson = ProtocolCodec.encodePayload(dto)
        )
        if (isHost) {
            handleHostPlayerAction(localPeerId, UUID.randomUUID().toString(), payload, isLocal = true)
        } else {
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
        }
    }

    fun submitChessMove(move: ChessMove) {
        val st = _chessState.value ?: return
        val localSeat = _overlayState.value.localSeatIndex
        if (st.phase == TurnPhase.FINISHED) return
        val payload = when (move) {
            is ChessMove.PieceMove -> {
                if (st.currentSeatIndex != localSeat) return
                PlayerActionPayload(
                    actionKind = "CHESS_MOVE",
                    seatIndex = localSeat,
                    turnSeq = lastKnownTurnSeq,
                    actionJson = ProtocolCodec.encodePayload(ChessMoveActionDto(move.from, move.to, move.promotion?.name))
                )
            }
            ChessMove.Resign -> PlayerActionPayload("CHESS_RESIGN", localSeat, lastKnownTurnSeq)
            ChessMove.OfferDraw -> PlayerActionPayload("CHESS_DRAW_OFFER", localSeat, lastKnownTurnSeq)
            ChessMove.AcceptDraw -> PlayerActionPayload("CHESS_DRAW_ACCEPT", localSeat, lastKnownTurnSeq)
            ChessMove.DeclineDraw -> PlayerActionPayload("CHESS_DRAW_DECLINE", localSeat, lastKnownTurnSeq)
            ChessMove.Timeout -> return
        }
        if (isHost) {
            handleHostPlayerAction(localPeerId, UUID.randomUUID().toString(), payload, isLocal = true)
        } else {
            sendToHost(MessageType.PLAYER_ACTION, ProtocolCodec.encodePayload(payload))
        }
    }

    fun handoverAfkSeatToComputer(seatIndex: Int) {
        if (!isHost) return
        val currentSeats = _overlayState.value.seats.toMutableList()
        val target = currentSeats.getOrNull(seatIndex) ?: return
        if (target.role != SeatRole.GUEST) return
        val updated = target.copy(
            role = SeatRole.COMPUTER,
            displayName = "Computer",
            isReady = true,
            isConnected = true,
            consecutiveTimeouts = 0
        )
        currentSeats[seatIndex] = updated
        // Update engine seat kind cleanly
        updateActiveEngineSeatKind(seatIndex, SeatKind.COMPUTER, "Computer")
        _overlayState.update { it.copy(seats = currentSeats, afkPrompt = null) }
        broadcast(
            MessageType.AFK_TAKEOVER,
            ProtocolCodec.encodePayload(
                AfkTakeoverPayload(seatIndex, target.displayName, target.consecutiveTimeouts, handedToComputer = true)
            )
        )
        broadcastCurrentSnapshot(eventMessage = "${target.displayName} handed to Computer")
        maybeTriggerHostAiTurn()
    }

    fun dismissAfkPrompt() {
        val prompt = _overlayState.value.afkPrompt ?: return
        if (isHost) {
            val updated = _overlayState.value.seats.map { seat ->
                if (seat.seatIndex == prompt.seatIndex) seat.copy(consecutiveTimeouts = 0) else seat
            }
            _overlayState.update { it.copy(seats = updated, afkPrompt = null) }
        } else {
            _overlayState.update { it.copy(afkPrompt = null) }
        }
    }

    fun requestRematch() {
        if (isHost) {
            isRematchSwapPending = true
            startMatchAsHost()
        } else {
            _overlayState.update { it.copy(rematchStatus = RematchStatus.WAITING_FOR_HOST) }
            sendToHost(
                MessageType.REMATCH_REQ,
                ProtocolCodec.encodePayload(RematchPayload(requesterId = localPeerId))
            )
        }
    }

    fun acceptGuestRematch() {
        if (!isHost) return
        broadcast(
            MessageType.REMATCH_ACCEPT,
            ProtocolCodec.encodePayload(RematchPayload(requesterId = localPeerId, acceptedByHost = true))
        )
        isRematchSwapPending = true
        startMatchAsHost()
    }

    fun onAppResumed() {
        if (!matchActive && _lobbyState.value.roomId.isBlank()) return
        if (!isHost && hostEndpointId != null) {
            sendToHost(
                MessageType.PING,
                ProtocolCodec.encodePayload(PingPongPayload(UUID.randomUUID().toString().take(6), clockMs()))
            )
            sendToHost(
                MessageType.RECONNECT_REQ,
                ProtocolCodec.encodePayload(
                    ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile)
                )
            )
        }
    }

    fun leaveSession() {
        if (isHost) {
            broadcast(
                MessageType.HOST_CLOSING,
                ProtocolCodec.encodePayload(LeavePayload(localPeerId, "Host left"))
            )
        } else if (hostEndpointId != null) {
            sendToHost(
                MessageType.LEAVE,
                ProtocolCodec.encodePayload(LeavePayload(localPeerId, "Guest left"))
            )
        }
        detachTransport()
    }

    fun clearToast() {
        _overlayState.update { it.copy(toastMessage = null) }
    }

    fun detachTransport() {
        stopScanTimeout()
        cancelConnectTimeout()
        pendingRollAckJob?.cancel()
        pendingRollAckJob = null
        ludoNoMovesSkipJob?.cancel()
        ludoNoMovesSkipJob = null
        heartbeatJob?.cancel()
        turnTimerJob?.cancel()
        aiTurnJob?.cancel()
        reconnectCountdownJob?.cancel()
        transportJob?.cancel()
        transportJob = null
        transport?.stopAll()
        transport = null
        matchActive = false
        isHost = false
        hostEndpointId = null
        pendingHostDiceCommit = null
        lastReceivedDiceCommit = null
        guestZeroSinceMs = 0L
        guestZeroResyncSent = false
        ticTacToeNextFirstSeat = 0
        ticTacToeCumulativeScores = listOf(0, 0)
        peerIdToEndpoint.clear()
        endpointToPeerId.clear()
        lastPongMsByPeer.clear()
        _lobbyState.value = LobbyUiState()
        _overlayState.value = MultiplayerGameOverlayState()
        _dotsState.value = null
        _ludoState.value = null
        _sholoState.value = null
        _carromState.value = null
        _chessState.value = null
        _ticTacToeState.value = null
    }

    // =========================================================================
    // Transport Event Handling
    // =========================================================================

    private fun handleTransportEvent(event: TransportEvent) {
        when (event) {
            is TransportEvent.RoomFound -> {
                stopScanTimeout()
                _nearbyState.update { state ->
                    val merged = RoomDeduplicator.merge(state.rooms, event.room)
                    state.copy(
                        phase = if (state.phase == NearbyPhase.EMPTY_SCAN) NearbyPhase.SCANNING else state.phase,
                        rooms = merged,
                        scanTimedOut = false
                    )
                }
            }
            is TransportEvent.RoomLost -> {
                _nearbyState.update { state ->
                    state.copy(rooms = state.rooms.filterNot { it.endpointId == event.endpointId })
                }
            }
            is TransportEvent.ConnectionRequested -> Unit
            is TransportEvent.PeerConnected -> {
                if (!isHost) {
                    cancelConnectTimeout()
                    hostEndpointId = event.endpointId
                    lastPongFromHostMs = clockMs()
                    val hello = HelloPayload(
                        protocolVersion = PROTOCOL_VERSION,
                        profile = localProfile,
                        gameId = currentGameId.name,
                        transportType = transport?.transportType ?: TransportType.BLUETOOTH_P2P,
                        requestedRoomId = roomId
                    )
                    sendToEndpoint(event.endpointId, MessageType.HELLO, ProtocolCodec.encodePayload(hello))
                }
            }
            is TransportEvent.PeerDisconnected -> {
                if (isHost) {
                    handlePeerDisconnectedAsHost(event.endpointId)
                } else if (event.endpointId == hostEndpointId || endpointToPeerId[event.endpointId] == hostEndpointId) {
                    if (matchActive) {
                        _overlayState.update { it.copy(connectionStatus = ConnectionStatus.DISCONNECTED) }
                        startReconnectCountdown()
                    } else {
                        cancelConnectTimeout()
                        _lobbyState.update { it.copy(hostDisconnected = true) }
                        _events.tryEmit(SessionEvent.HostClosedRoom)
                    }
                }
            }
            is TransportEvent.BytesReceived -> handleIncomingBytes(event.endpointId, event.bytes)
            is TransportEvent.Error -> {
                cancelConnectTimeout()
                _nearbyState.update {
                    it.copy(
                        phase = if (it.phase == NearbyPhase.CONNECTING || it.phase == NearbyPhase.SCANNING || it.phase == NearbyPhase.HOSTING) {
                            NearbyPhase.ERROR
                        } else it.phase,
                        errorMessage = event.message,
                        errorAction = event.action,
                        connectingRoom = null
                    )
                }
                _overlayState.update { it.copy(toastMessage = event.message) }
            }
            is TransportEvent.Notice -> {
                _nearbyState.update { it.copy(noticeMessage = event.message) }
            }
        }
    }

    private fun handleIncomingBytes(endpointId: String, bytes: ByteArray) {
        when (val result = ProtocolCodec.decode(bytes)) {
            is ProtocolCodec.DecodeResult.Oversized -> {
                _overlayState.update { it.copy(toastMessage = "Packet ignored") }
                return
            }
            is ProtocolCodec.DecodeResult.Malformed -> return
            is ProtocolCodec.DecodeResult.UnknownType -> return
            is ProtocolCodec.DecodeResult.VersionMismatch -> {
                val msg = "Update required to join"
                if (isHost) {
                    val reject = WelcomePayload(
                        accepted = false,
                        rejectReason = RejectReason.VERSION_MISMATCH,
                        rejectMessage = msg,
                        roomId = roomId,
                        roomCode = roomCode,
                        hostId = localPeerId,
                        gameId = currentGameId.name
                    )
                    sendToEndpoint(endpointId, MessageType.WELCOME, ProtocolCodec.encodePayload(reject))
                } else {
                    _nearbyState.update { it.copy(phase = NearbyPhase.ERROR, errorMessage = msg, connectingRoom = null) }
                }
                return
            }
            is ProtocolCodec.DecodeResult.Ok -> routeEnvelope(endpointId, result.envelope)
        }
    }

    private fun routeEnvelope(endpointId: String, env: MultiplayerEnvelope) {
        when (env.type) {
            MessageType.HELLO -> if (isHost) handleHello(endpointId, env)
            MessageType.WELCOME -> if (!isHost) handleWelcome(endpointId, env)
            MessageType.LOBBY_UPDATE -> if (!isHost) handleLobbyUpdate(env)
            MessageType.START_GAME -> if (!isHost) handleStartGame(env)
            MessageType.PLAYER_ACTION -> if (isHost) {
                val payload = ProtocolCodec.decodePayload<PlayerActionPayload>(env.payloadJson) ?: return
                handleHostPlayerAction(env.senderId, env.actionId, payload, isLocal = false)
            }
            MessageType.DICE_COMMIT -> if (!isHost) {
                val commit = ProtocolCodec.decodePayload<DiceCommitPayload>(env.payloadJson) ?: return
                lastReceivedDiceCommit = commit
            }
            MessageType.DICE_REVEAL -> if (!isHost) {
                pendingRollAckJob?.cancel()
                val reveal = ProtocolCodec.decodePayload<DiceRevealPayload>(env.payloadJson) ?: return
                _overlayState.update { it.copy(pendingRollAck = false, connectionStatus = ConnectionStatus.CONNECTED) }
                verifyIncomingDiceReveal(reveal)
            }
            MessageType.STATE_SNAPSHOT -> if (!isHost) handleStateSnapshot(env)
            MessageType.ACK -> if (!isHost) {
                pendingRollAckJob?.cancel()
                _overlayState.update { it.copy(pendingRollAck = false, connectionStatus = ConnectionStatus.CONNECTED) }
            }
            MessageType.REJECT -> if (!isHost) handleReject(env)
            MessageType.PING -> handlePing(endpointId, env)
            MessageType.PONG -> handlePong(env.senderId)
            MessageType.RECONNECT_REQ -> if (isHost) handleReconnectReq(endpointId, env)
            MessageType.RESUME_MATCH_REQ -> if (isHost) handleResumeMatchReq(endpointId, env)
            MessageType.REACTION -> {
                val r = ProtocolCodec.decodePayload<ReactionPayload>(env.payloadJson) ?: return
                val parsed = QuickReaction.fromCode(r.reactionCode) ?: return
                showReactionBanner(r.senderSeatIndex, parsed, clockMs())
                if (isHost) {
                    broadcast(MessageType.REACTION, ProtocolCodec.encodePayload(r))
                }
            }
            MessageType.AVATAR_REQUEST -> {
                val req = ProtocolCodec.decodePayload<AvatarRequestPayload>(env.payloadJson) ?: return
                val bytes = localAvatarBytesProvider() ?: return
                if (AvatarChunker.shortSha256(bytes).equals(req.hash, ignoreCase = true)) {
                    sendAvatarChunksToEndpoint(endpointId, bytes)
                }
            }
            MessageType.AVATAR_CHUNK -> {
                val chunk = ProtocolCodec.decodePayload<AvatarChunkPayload>(env.payloadJson) ?: return
                val reassembler = avatarReassemblers.getOrPut(chunk.hash) {
                    AvatarChunker.Reassembler(chunk.hash, chunk.totalChunks)
                }
                if (reassembler.addChunk(chunk.index, chunk.dataBase64)) {
                    val verified = reassembler.buildVerifiedOrNull()
                    avatarReassemblers.remove(chunk.hash)
                    if (verified != null) {
                        onPeerAvatarReceived(chunk.hash, verified)
                    }
                }
            }
            MessageType.LEAVE -> if (isHost) handleLeave(endpointId, env)
            MessageType.HOST_CLOSING -> if (!isHost) {
                _lobbyState.update { it.copy(hostDisconnected = true) }
                _overlayState.update { it.copy(hostDisconnected = true, reconnectingSecondsLeft = null) }
                _events.tryEmit(SessionEvent.HostClosedRoom)
            }
            MessageType.REMATCH_REQ -> if (isHost) {
                val name = _overlayState.value.seats.firstOrNull { it.peerId == env.senderId }?.displayName ?: "Player"
                _overlayState.update {
                    it.copy(rematchStatus = RematchStatus.REQUESTED_BY_GUEST, rematchRequesterName = name)
                }
            }
            MessageType.REMATCH_ACCEPT -> if (!isHost) {
                _overlayState.update { it.copy(rematchStatus = RematchStatus.NONE) }
            }
            MessageType.AFK_TAKEOVER -> if (!isHost) {
                val afk = ProtocolCodec.decodePayload<AfkTakeoverPayload>(env.payloadJson) ?: return
                if (!afk.handedToComputer) {
                    _overlayState.update {
                        it.copy(afkPrompt = AfkPromptState(afk.seatIndex, afk.playerName, afk.consecutiveTimeouts))
                    }
                } else {
                    _overlayState.update { it.copy(afkPrompt = null) }
                }
            }
            MessageType.KICK -> if (!isHost) {
                detachTransport()
                _events.tryEmit(SessionEvent.Kicked("Removed from room"))
            }
        }
    }

    private fun handleResumeMatchReq(endpointId: String, env: MultiplayerEnvelope) {
        val req = ProtocolCodec.decodePayload<ResumeMatchReqPayload>(env.payloadJson) ?: return
        peerIdToEndpoint[req.peerId] = endpointId
        endpointToPeerId[endpointId] = req.peerId
        lastPongMsByPeer[req.peerId] = clockMs()
        if (matchActive) {
            sendSnapshotToEndpoint(endpointId)
        }
    }

    private fun requestMissingPeerAvatars(seats: List<LobbySeatDto>) {
        val targetEndpoint = hostEndpointId
        for (seat in seats) {
            if (seat.peerId == localPeerId) continue
            val hash = seat.avatarHash?.takeIf { it.isNotBlank() } ?: continue
            if (!hasPeerAvatarCached(hash)) {
                val ep = if (isHost) peerIdToEndpoint[seat.peerId] else targetEndpoint
                if (ep != null) {
                    sendToEndpoint(ep, MessageType.AVATAR_REQUEST, ProtocolCodec.encodePayload(AvatarRequestPayload(hash)))
                }
            }
        }
    }

    private fun sendAvatarChunksToEndpoint(endpointId: String, bytes: ByteArray) {
        val chunks = AvatarChunker.split(bytes)
        for (chunk in chunks) {
            val payload = AvatarChunkPayload(
                hash = chunk.hash,
                index = chunk.index,
                totalChunks = chunk.totalChunks,
                dataBase64 = chunk.dataBase64
            )
            val envBytes = ProtocolCodec.encode(nextEnvelope(MessageType.AVATAR_CHUNK, ProtocolCodec.encodePayload(payload))) ?: continue
            transport?.sendLowPriorityBytes(endpointId, envBytes)
        }
    }

    // =========================================================================
    // Handshake & Lobby Protocol
    // =========================================================================

    private fun handleHello(endpointId: String, env: MultiplayerEnvelope) {
        val hello = ProtocolCodec.decodePayload<HelloPayload>(env.payloadJson) ?: return
        if (hello.protocolVersion != PROTOCOL_VERSION) {
            val reject = WelcomePayload(
                accepted = false,
                rejectReason = RejectReason.VERSION_MISMATCH,
                rejectMessage = "Update required to join",
                roomId = roomId,
                roomCode = roomCode,
                hostId = localPeerId,
                gameId = currentGameId.name
            )
            sendToEndpoint(endpointId, MessageType.WELCOME, ProtocolCodec.encodePayload(reject))
            return
        }
        if (matchActive) {
            val reject = WelcomePayload(
                accepted = false,
                rejectReason = RejectReason.GAME_STARTED,
                rejectMessage = "Match already started",
                roomId = roomId,
                roomCode = roomCode,
                hostId = localPeerId,
                gameId = currentGameId.name
            )
            sendToEndpoint(endpointId, MessageType.WELCOME, ProtocolCodec.encodePayload(reject))
            return
        }

        val seats = _lobbyState.value.seats.toMutableList()
        val existingIdx = seats.indexOfFirst { it.peerId == hello.profile.peerId }
        val targetIdx = if (existingIdx >= 0) existingIdx else seats.indexOfFirst { it.role == SeatRole.OPEN }
        if (targetIdx == -1) {
            val reject = WelcomePayload(
                accepted = false,
                rejectReason = RejectReason.ROOM_FULL,
                rejectMessage = "Room is full",
                roomId = roomId,
                roomCode = roomCode,
                hostId = localPeerId,
                gameId = currentGameId.name
            )
            sendToEndpoint(endpointId, MessageType.WELCOME, ProtocolCodec.encodePayload(reject))
            return
        }

        val cleanProfile = ProfileValidator.sanitizeProfile(hello.profile)
        peerIdToEndpoint[cleanProfile.peerId] = endpointId
        endpointToPeerId[endpointId] = cleanProfile.peerId
        lastPongMsByPeer[cleanProfile.peerId] = clockMs()

        seats[targetIdx] = seats[targetIdx].copy(
            role = SeatRole.GUEST,
            peerId = cleanProfile.peerId,
            displayName = cleanProfile.displayName,
            avatarStyleIndex = cleanProfile.avatarStyleIndex,
            avatarBytesBase64 = cleanProfile.avatarBytesBase64,
            isReady = false,
            isConnected = true
        )

        val welcome = WelcomePayload(
            accepted = true,
            roomId = roomId,
            roomCode = roomCode,
            hostId = localPeerId,
            assignedSeatIndex = targetIdx,
            maxSeats = _lobbyState.value.maxSeats,
            gameId = currentGameId.name,
            rulesJson = ProtocolCodec.encodePayload(_lobbyState.value.rules)
        )
        sendToEndpoint(endpointId, MessageType.WELCOME, ProtocolCodec.encodePayload(welcome))
        updateLobbySeatsAsHost(seats)
    }

    private fun handleWelcome(endpointId: String, env: MultiplayerEnvelope) {
        val welcome = ProtocolCodec.decodePayload<WelcomePayload>(env.payloadJson) ?: return
        if (!welcome.accepted) {
            val message = welcome.rejectMessage.ifBlank {
                when (welcome.rejectReason) {
                    RejectReason.ROOM_FULL -> "Room is full"
                    RejectReason.VERSION_MISMATCH -> "Update required to join"
                    RejectReason.GAME_STARTED -> "Match already started"
                    else -> "Could not join room"
                }
            }
            _nearbyState.update {
                it.copy(phase = NearbyPhase.ERROR, errorMessage = message, connectingRoom = null)
            }
            transport?.disconnectPeer(endpointId)
            return
        }
        cancelConnectTimeout()
        hostEndpointId = endpointId
        roomId = welcome.roomId
        roomCode = welcome.roomCode
        val rules = ProtocolCodec.decodePayload<LobbyRulesDto>(welcome.rulesJson) ?: LobbyRulesDto()
        _nearbyState.update { it.copy(phase = NearbyPhase.IDLE, connectingRoom = null, errorMessage = null) }
        _lobbyState.value = LobbyUiState(
            roomId = welcome.roomId,
            roomCode = welcome.roomCode,
            gameId = runCatching { GameId.valueOf(welcome.gameId) }.getOrDefault(currentGameId),
            matchMode = currentMode,
            transportType = transport?.transportType ?: TransportType.BLUETOOTH_P2P,
            isHost = false,
            localPeerId = localPeerId,
            localSeatIndex = welcome.assignedSeatIndex.coerceAtLeast(0),
            maxSeats = welcome.maxSeats,
            rules = rules,
            isLocalReady = false
        )
        startHeartbeatLoop()
        _events.tryEmit(SessionEvent.OpenLobby)
    }

    private fun handleLobbyUpdate(env: MultiplayerEnvelope) {
        val update = ProtocolCodec.decodePayload<LobbyUpdatePayload>(env.payloadJson) ?: return
        if (env.seq <= lastAppliedHostSeq) return
        lastAppliedHostSeq = env.seq
        val mySeat = update.seats.firstOrNull { it.peerId == localPeerId }
        val rules = ProtocolCodec.decodePayload<LobbyRulesDto>(update.rulesJson) ?: _lobbyState.value.rules
        _lobbyState.update {
            it.copy(
                roomId = update.roomId,
                roomCode = update.roomCode,
                maxSeats = update.maxSeats,
                rules = rules,
                seats = update.seats,
                localSeatIndex = mySeat?.seatIndex ?: it.localSeatIndex,
                isLocalReady = mySeat?.isReady ?: it.isLocalReady,
                canStart = update.hostCanStart
            )
        }
    }

    private fun handleStartGame(env: MultiplayerEnvelope) {
        val start = ProtocolCodec.decodePayload<StartGamePayload>(env.payloadJson) ?: return
        lastAppliedHostSeq = env.seq
        matchActive = true
        lastKnownTurnSeq = start.turnSeq
        turnDeadlineEpochMs = start.turnDeadlineMs
        lastVerifiedRolls = 0
        integrityMismatch = false
        val gameId = runCatching { GameId.valueOf(start.gameId) }.getOrDefault(currentGameId)
        currentGameId = gameId
        val mySeatIndex = start.seats.firstOrNull { it.peerId == localPeerId }?.seatIndex
            ?: _lobbyState.value.localSeatIndex

        when (gameId) {
            GameId.DOTS_AND_BOXES -> {
                val st = runCatching { dotsEngine.deserialize(start.initialStateJson) }.getOrNull() ?: return
                _dotsState.value = st.copy(turnDeadlineMs = start.turnDeadlineMs, timeRemainingSec = start.turnDurationSeconds)
            }
            GameId.LUDO -> {
                val st = runCatching { ludoEngine.deserialize(start.initialStateJson) }.getOrNull() ?: return
                _ludoState.value = st.copy(turnDeadlineMs = start.turnDeadlineMs, timeRemainingSec = start.turnDurationSeconds)
            }
            GameId.SHOLO_GUTI -> {
                val st = runCatching { sholoEngine.deserialize(start.initialStateJson) }.getOrNull() ?: return
                _sholoState.value = st.copy(turnDeadlineMs = start.turnDeadlineMs, timeRemainingSec = start.turnDurationSeconds)
            }
            GameId.CARROM -> {
                val st = runCatching { carromEngine.deserialize(start.initialStateJson) }.getOrNull() ?: return
                _carromState.value = st.copy(turnDeadlineMs = start.turnDeadlineMs, timeRemainingSec = start.turnDurationSeconds)
            }
            GameId.CHESS -> {
                val st = runCatching { chessEngine.deserialize(start.initialStateJson) }.getOrNull() ?: return
                _chessState.value = st
            }
            GameId.TIC_TAC_TOE -> {
                val st = runCatching { ticTacToeEngine.deserialize(start.initialStateJson) }.getOrNull() ?: return
                _ticTacToeState.value = st.copy(turnDeadlineMs = start.turnDeadlineMs, timeRemainingSec = start.turnDurationSeconds)
            }
        }

        guestZeroSinceMs = 0L
        guestZeroResyncSent = false
        pendingRollAckJob?.cancel()
        _lobbyState.update { it.copy(seats = start.seats, localSeatIndex = mySeatIndex) }
        _overlayState.value = MultiplayerGameOverlayState(
            isActive = true,
            isHost = false,
            matchId = start.matchId,
            roomCode = roomCode,
            localSeatIndex = mySeatIndex,
            seats = start.seats,
            seatAssignments = start.seatAssignments.ifEmpty { CanonicalColorSync.buildAssignments(start.seats) },
            connectionStatus = ConnectionStatus.CONNECTED,
            verifiedRollsCount = 0,
            hasIntegrityMismatch = false,
            seriesState = SeriesTracker.start(start.seriesFormat)
        )
        requestMissingPeerAvatars(start.seats)
        startTurnTimerLoop()
        _events.tryEmit(SessionEvent.MatchStarted(gameId))
    }

    // =========================================================================
    // Host-Authoritative Move Validation & Fair Dice
    // =========================================================================

    private fun handleHostPlayerAction(
        senderId: String,
        actionId: String,
        payload: PlayerActionPayload,
        isLocal: Boolean
    ) {
        if (!isLocal && !idempotency.recordIfNew(senderId, actionId)) {
            sendRejectToPeer(senderId, actionId, RejectReason.DUPLICATE, "Duplicate action")
            return
        }

        when (payload.actionKind) {
            "READY_TOGGLE" -> {
                val ready = payload.actionJson == "true"
                val seats = _lobbyState.value.seats.map { seat ->
                    if (seat.peerId == senderId) seat.copy(isReady = ready) else seat
                }
                updateLobbySeatsAsHost(seats)
                return
            }
            "PROFILE_UPDATE" -> {
                val dto = ProtocolCodec.decodePayload<PeerProfileDto>(payload.actionJson) ?: return
                val clean = ProfileValidator.sanitizeProfile(dto.copy(peerId = senderId))
                val seats = _lobbyState.value.seats.map { seat ->
                    if (seat.peerId == senderId) {
                        seat.copy(
                            displayName = clean.displayName,
                            avatarStyleIndex = clean.avatarStyleIndex,
                            avatarBytesBase64 = clean.avatarBytesBase64
                        )
                    } else seat
                }
                updateLobbySeatsAsHost(seats)
                return
            }
        }

        if (!matchActive) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.GAME_ENDED, "Match is not active")
            return
        }

        val senderSeat = _overlayState.value.seats.firstOrNull {
            if (isLocal) it.seatIndex == 0 else it.peerId == senderId
        }?.seatIndex ?: run {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.NOT_YOUR_TURN, "Unknown seat")
            return
        }

        if (payload.turnSeq < lastKnownTurnSeq) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.STALE_SEQ, "Stale turn")
            return
        }

        // Reset consecutive timeouts on any valid player attempt
        clearConsecutiveTimeouts(senderSeat)

        when (currentGameId) {
            GameId.DOTS_AND_BOXES -> applyHostDotsAction(senderId, senderSeat, actionId, payload, isLocal)
            GameId.LUDO -> applyHostLudoAction(senderId, senderSeat, actionId, payload, isLocal)
            GameId.SHOLO_GUTI -> applyHostSholoAction(senderId, senderSeat, actionId, payload, isLocal)
            GameId.CARROM -> applyHostCarromAction(senderId, senderSeat, actionId, payload, isLocal)
            GameId.CHESS -> applyHostChessAction(senderId, senderSeat, actionId, payload, isLocal)
            GameId.TIC_TAC_TOE -> applyHostTicTacToeAction(senderId, senderSeat, actionId, payload, isLocal)
        }
    }

    private fun applyHostDotsAction(
        senderId: String,
        senderSeat: Int,
        actionId: String,
        payload: PlayerActionPayload,
        isLocal: Boolean
    ) {
        val st = _dotsState.value ?: return
        if (st.phase == TurnPhase.FINISHED) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.GAME_ENDED, "Game ended")
            return
        }
        if (st.currentSeatIndex != senderSeat) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.NOT_YOUR_TURN, "Not your turn")
            return
        }
        val dto = ProtocolCodec.decodePayload<DotsEdgeActionDto>(payload.actionJson) ?: run {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.INVALID_PAYLOAD, "Invalid move")
            return
        }
        val move = DotsEdgeMove(
            orientation = if (dto.isHorizontal) EdgeOrientation.HORIZONTAL else EdgeOrientation.VERTICAL,
            row = dto.row,
            col = dto.col
        )
        val result = dotsEngine.applyMove(st, senderSeat, move, null)
        if (!result.accepted) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Illegal move")
            return
        }
        lastKnownTurnSeq++
        val durationSec = turnDurationFor(GameId.DOTS_AND_BOXES)
        val deadline = if (result.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + durationSec * 1000L
        turnDeadlineEpochMs = deadline
        _dotsState.value = result.newState.copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
        if (!isLocal) sendAck(senderId, actionId)
        broadcastCurrentSnapshot()
        maybeTriggerHostAiTurn()
    }

    private fun applyHostLudoAction(
        senderId: String,
        senderSeat: Int,
        actionId: String,
        payload: PlayerActionPayload,
        isLocal: Boolean
    ) {
        val st = _ludoState.value ?: return
        if (st.phase == TurnPhase.FINISHED) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.GAME_ENDED, "Game ended")
            return
        }
        if (st.currentSeatIndex != senderSeat) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.NOT_YOUR_TURN, "Not your turn")
            return
        }
        when (payload.actionKind) {
            "ROLL_REQUEST" -> {
                if (st.phase != TurnPhase.WAITING_FOR_ROLL) {
                    if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Already rolled")
                    return
                }
                val commit = pendingHostDiceCommit
                    ?.takeIf { it.seatIndex == senderSeat }
                    ?: FairDiceProtocol.createCommit(lastKnownTurnSeq, ++rollIndexCounter, senderSeat)
                val reveal = FairDiceProtocol.buildReveal(commit, payload.clientNonceHex)
                val expectedCommitDto = DiceCommitPayload(
                    turnSeq = commit.turnSeq,
                    rollIndex = commit.rollIndex,
                    seatIndex = commit.seatIndex,
                    commitmentHex = commit.commitmentHex
                )
                if (FairDiceProtocol.verifyReveal(expectedCommitDto, reveal)) {
                    lastVerifiedRolls++
                } else {
                    integrityMismatch = true
                }
                pendingHostDiceCommit = null
                broadcast(MessageType.DICE_REVEAL, ProtocolCodec.encodePayload(reveal))

                val fixedRoller = object : DiceRoller {
                    override fun rollDie(sides: Int): Int = reveal.finalDieValue
                }
                val result = ludoEngine.applyMove(st, senderSeat, LudoMove.RollDie, fixedRoller)
                if (!result.accepted) {
                    if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Cannot roll")
                    return
                }
                lastKnownTurnSeq++
                val durationSec = turnDurationFor(GameId.LUDO)
                val deadline = if (result.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + durationSec * 1000L
                turnDeadlineEpochMs = deadline
                _ludoState.value = result.newState.copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
                _overlayState.update {
                    it.copy(verifiedRollsCount = lastVerifiedRolls, hasIntegrityMismatch = integrityMismatch)
                }
                if (!isLocal) sendAck(senderId, actionId)
                broadcastCurrentSnapshot()
                if (result.newState.phase == TurnPhase.WAITING_FOR_ROLL) {
                    prepareAndSendDiceCommit(lastKnownTurnSeq, result.newState.currentSeatIndex)
                } else if (result.newState.statusCode == "NO_MOVES") {
                    scheduleHostLudoNoMovesSkip(lastKnownTurnSeq)
                }
                maybeTriggerHostAiTurn()
            }
            "LUDO_MOVE" -> {
                if (st.phase != TurnPhase.WAITING_FOR_MOVE) {
                    if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Roll first")
                    return
                }
                val dto = ProtocolCodec.decodePayload<LudoMoveActionDto>(payload.actionJson) ?: return
                val result = ludoEngine.applyMove(st, senderSeat, LudoMove.MoveToken(dto.tokenIndex), null)
                if (!result.accepted) {
                    if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Illegal token move")
                    return
                }
                lastKnownTurnSeq++
                val durationSec = turnDurationFor(GameId.LUDO)
                val deadline = if (result.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + durationSec * 1000L
                turnDeadlineEpochMs = deadline
                _ludoState.value = result.newState.copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
                if (!isLocal) sendAck(senderId, actionId)
                broadcastCurrentSnapshot()
                if (result.newState.phase == TurnPhase.WAITING_FOR_ROLL) {
                    prepareAndSendDiceCommit(lastKnownTurnSeq, result.newState.currentSeatIndex)
                }
                maybeTriggerHostAiTurn()
            }
        }
    }

    private fun applyHostSholoAction(
        senderId: String,
        senderSeat: Int,
        actionId: String,
        payload: PlayerActionPayload,
        isLocal: Boolean
    ) {
        val st = _sholoState.value ?: return
        if (st.phase == TurnPhase.FINISHED) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.GAME_ENDED, "Game ended")
            return
        }
        if (st.currentSeatIndex != senderSeat) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.NOT_YOUR_TURN, "Not your turn")
            return
        }
        val move: SholoGutiMove = if (payload.actionKind == "SHOLO_END_CHAIN") {
            SholoGutiMove.EndChain
        } else {
            val dto = ProtocolCodec.decodePayload<SholoMoveActionDto>(payload.actionJson) ?: return
            if (dto.captureIndex != null) {
                SholoGutiMove.Capture(dto.fromIndex, dto.captureIndex, dto.toIndex)
            } else {
                SholoGutiMove.Step(dto.fromIndex, dto.toIndex)
            }
        }
        val result = sholoEngine.applyMove(st, senderSeat, move, null)
        if (!result.accepted) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Illegal move")
            return
        }
        lastKnownTurnSeq++
        val durationSec = turnDurationFor(GameId.SHOLO_GUTI)
        val deadline = if (result.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + durationSec * 1000L
        turnDeadlineEpochMs = deadline
        _sholoState.value = result.newState.copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
        if (!isLocal) sendAck(senderId, actionId)
        broadcastCurrentSnapshot()
        maybeTriggerHostAiTurn()
    }

    private fun applyHostCarromAction(
        senderId: String,
        senderSeat: Int,
        actionId: String,
        payload: PlayerActionPayload,
        isLocal: Boolean
    ) {
        val st = _carromState.value ?: return
        if (st.phase == TurnPhase.FINISHED) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.GAME_ENDED, "Game ended")
            return
        }
        if (st.currentSeatIndex != senderSeat) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.NOT_YOUR_TURN, "Not your turn")
            return
        }
        val dto = ProtocolCodec.decodePayload<CarromShootActionDto>(payload.actionJson) ?: run {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.INVALID_PAYLOAD, "Invalid shot")
            return
        }
        // Host-authoritative physics simulation prevents client desync / drift
        val result = carromEngine.applyMove(
            st,
            senderSeat,
            CarromMove.Shoot(dto.baselinePos, dto.dirX, dto.dirY, dto.power),
            null
        )
        if (!result.accepted) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Illegal shot placement")
            return
        }
        lastKnownTurnSeq++
        val durationSec = turnDurationFor(GameId.CARROM)
        val deadline = if (result.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + durationSec * 1000L
        turnDeadlineEpochMs = deadline
        _carromState.value = result.newState.copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
        if (!isLocal) sendAck(senderId, actionId)
        broadcastCurrentSnapshot()
        maybeTriggerHostAiTurn()
    }

    private fun applyHostChessAction(
        senderId: String,
        senderSeat: Int,
        actionId: String,
        payload: PlayerActionPayload,
        isLocal: Boolean
    ) {
        val st = _chessState.value ?: return
        if (st.phase == TurnPhase.FINISHED) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.GAME_ENDED, "Game ended")
            return
        }
        val move: ChessMove = when (payload.actionKind) {
            "CHESS_RESIGN" -> ChessMove.Resign
            "CHESS_DRAW_OFFER" -> ChessMove.OfferDraw
            "CHESS_DRAW_ACCEPT" -> ChessMove.AcceptDraw
            "CHESS_DRAW_DECLINE" -> ChessMove.DeclineDraw
            else -> {
                if (st.currentSeatIndex != senderSeat) {
                    if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.NOT_YOUR_TURN, "Not your turn")
                    return
                }
                val dto = ProtocolCodec.decodePayload<ChessMoveActionDto>(payload.actionJson) ?: run {
                    if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.INVALID_PAYLOAD, "Invalid move")
                    return
                }
                val promo = dto.promotion?.let { name -> runCatching { ChessPieceType.valueOf(name) }.getOrNull() }
                ChessMove.PieceMove(dto.from, dto.to, promo)
            }
        }
        val result = chessEngine.applyMove(st, senderSeat, move, null)
        if (!result.accepted) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Illegal move")
            return
        }
        lastKnownTurnSeq++
        _chessState.value = result.newState
        if (!isLocal) sendAck(senderId, actionId)
        broadcastCurrentSnapshot()
        maybeTriggerHostAiTurn()
    }

    private fun scheduleHostLudoNoMovesSkip(expectedTurnSeq: Int) {
        ludoNoMovesSkipJob?.cancel()
        ludoNoMovesSkipJob = scope.launch {
            if (enableBackgroundTimers) delay(700L)
            if (!isHost || !matchActive || currentGameId != GameId.LUDO) return@launch
            if (lastKnownTurnSeq != expectedTurnSeq) return@launch
            val st = _ludoState.value ?: return@launch
            if (st.phase == TurnPhase.WAITING_FOR_MOVE && st.statusCode == "NO_MOVES") {
                performHostLudoSkipTurn(st)
            }
        }
    }

    private fun performHostLudoSkipTurn(st: LudoState) {
        val skipRes = ludoEngine.applyMove(st, st.currentSeatIndex, LudoMove.SkipTurn, null)
        if (!skipRes.accepted) return
        lastKnownTurnSeq++
        val durationSec = turnDurationFor(GameId.LUDO)
        val deadline = if (skipRes.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + durationSec * 1000L
        turnDeadlineEpochMs = deadline
        _ludoState.value = skipRes.newState.copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
        broadcastCurrentSnapshot()
        if (skipRes.newState.phase == TurnPhase.WAITING_FOR_ROLL) {
            prepareAndSendDiceCommit(lastKnownTurnSeq, skipRes.newState.currentSeatIndex)
        }
        maybeTriggerHostAiTurn()
    }

    private fun applyHostTicTacToeAction(
        senderId: String,
        senderSeat: Int,
        actionId: String,
        payload: PlayerActionPayload,
        isLocal: Boolean
    ) {
        val st = _ticTacToeState.value ?: return
        if (st.phase == TurnPhase.FINISHED) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.GAME_ENDED, "Game ended")
            return
        }
        if (st.currentSeatIndex != senderSeat) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.NOT_YOUR_TURN, "Not your turn")
            return
        }
        val dto = ProtocolCodec.decodePayload<TicTacToeMoveActionDto>(payload.actionJson) ?: run {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.INVALID_PAYLOAD, "Invalid move")
            return
        }
        val result = ticTacToeEngine.applyMove(st, senderSeat, TicTacToeMove.PlaceMark(dto.cellIndex), null)
        if (!result.accepted) {
            if (!isLocal) sendRejectToPeer(senderId, actionId, RejectReason.ILLEGAL_MOVE, "Illegal move")
            return
        }
        if (result.newState.phase == TurnPhase.FINISHED) {
            ticTacToeCumulativeScores = result.newState.scores
        }
        lastKnownTurnSeq++
        val durationSec = turnDurationFor(GameId.TIC_TAC_TOE)
        val deadline = if (result.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + durationSec * 1000L
        turnDeadlineEpochMs = deadline
        _ticTacToeState.value = result.newState.copy(turnDeadlineMs = deadline, timeRemainingSec = durationSec)
        if (!isLocal) sendAck(senderId, actionId)
        broadcastCurrentSnapshot()
        maybeTriggerHostAiTurn()
    }

    private fun prepareAndSendDiceCommit(turnSeq: Int, seatIndex: Int) {
        val pending = FairDiceProtocol.createCommit(
            turnSeq = turnSeq,
            rollIndex = ++rollIndexCounter,
            seatIndex = seatIndex
        )
        pendingHostDiceCommit = pending
        broadcast(
            MessageType.DICE_COMMIT,
            ProtocolCodec.encodePayload(
                DiceCommitPayload(
                    turnSeq = pending.turnSeq,
                    rollIndex = pending.rollIndex,
                    seatIndex = pending.seatIndex,
                    commitmentHex = pending.commitmentHex
                )
            )
        )
    }

    private fun verifyIncomingDiceReveal(reveal: DiceRevealPayload) {
        val expected = lastReceivedDiceCommit
        if (expected == null || !FairDiceProtocol.verifyReveal(expected, reveal)) {
            integrityMismatch = true
            _overlayState.update { it.copy(hasIntegrityMismatch = true) }
        } else {
            lastVerifiedRolls++
            _overlayState.update {
                it.copy(verifiedRollsCount = lastVerifiedRolls, hasIntegrityMismatch = integrityMismatch)
            }
        }
        lastReceivedDiceCommit = null
    }

    private fun handleStateSnapshot(env: MultiplayerEnvelope) {
        val snap = ProtocolCodec.decodePayload<StateSnapshotPayload>(env.payloadJson) ?: return
        if (env.seq < lastAppliedHostSeq) return
        lastAppliedHostSeq = env.seq
        lastKnownTurnSeq = snap.turnSeq
        turnDeadlineEpochMs = snap.turnDeadlineMs

        // Clear any reconnect pill on successful snapshot delivery
        reconnectCountdownJob?.cancel()
        val mySeatIndex = snap.seats.firstOrNull { it.peerId == localPeerId }?.seatIndex
            ?: _overlayState.value.localSeatIndex

        when (runCatching { GameId.valueOf(snap.gameId) }.getOrDefault(currentGameId)) {
            GameId.DOTS_AND_BOXES -> {
                val st = runCatching { dotsEngine.deserialize(snap.stateJson) }.getOrNull() ?: return
                if (snap.stateChecksum.isNotEmpty() && dotsEngine.stateChecksum(st) != snap.stateChecksum) {
                    sendToHost(
                        MessageType.RECONNECT_REQ,
                        ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
                    )
                    return
                }
                _dotsState.value = st.copy(turnDeadlineMs = snap.turnDeadlineMs, timeRemainingSec = snap.turnDurationSeconds)
            }
            GameId.LUDO -> {
                val st = runCatching { ludoEngine.deserialize(snap.stateJson) }.getOrNull() ?: return
                if (snap.stateChecksum.isNotEmpty() && ludoEngine.stateChecksum(st) != snap.stateChecksum) {
                    sendToHost(
                        MessageType.RECONNECT_REQ,
                        ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
                    )
                    return
                }
                _ludoState.value = st.copy(turnDeadlineMs = snap.turnDeadlineMs, timeRemainingSec = snap.turnDurationSeconds)
            }
            GameId.SHOLO_GUTI -> {
                val st = runCatching { sholoEngine.deserialize(snap.stateJson) }.getOrNull() ?: return
                if (snap.stateChecksum.isNotEmpty() && sholoEngine.stateChecksum(st) != snap.stateChecksum) {
                    sendToHost(
                        MessageType.RECONNECT_REQ,
                        ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
                    )
                    return
                }
                _sholoState.value = st.copy(turnDeadlineMs = snap.turnDeadlineMs, timeRemainingSec = snap.turnDurationSeconds)
            }
            GameId.CARROM -> {
                val st = runCatching { carromEngine.deserialize(snap.stateJson) }.getOrNull() ?: return
                if (snap.stateChecksum.isNotEmpty() && carromEngine.stateChecksum(st) != snap.stateChecksum) {
                    sendToHost(
                        MessageType.RECONNECT_REQ,
                        ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
                    )
                    return
                }
                _carromState.value = st.copy(turnDeadlineMs = snap.turnDeadlineMs, timeRemainingSec = snap.turnDurationSeconds)
            }
            GameId.CHESS -> {
                val st = runCatching { chessEngine.deserialize(snap.stateJson) }.getOrNull() ?: return
                if (snap.stateChecksum.isNotEmpty() && chessEngine.stateChecksum(st) != snap.stateChecksum) {
                    sendToHost(
                        MessageType.RECONNECT_REQ,
                        ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
                    )
                    return
                }
                _chessState.value = st
            }
            GameId.TIC_TAC_TOE -> {
                val st = runCatching { ticTacToeEngine.deserialize(snap.stateJson) }.getOrNull() ?: return
                if (snap.stateChecksum.isNotEmpty() && ticTacToeEngine.stateChecksum(st) != snap.stateChecksum) {
                    sendToHost(
                        MessageType.RECONNECT_REQ,
                        ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
                    )
                    return
                }
                _ticTacToeState.value = st.copy(turnDeadlineMs = snap.turnDeadlineMs, timeRemainingSec = snap.turnDurationSeconds)
            }
        }

        guestZeroSinceMs = 0L
        guestZeroResyncSent = false
        pendingRollAckJob?.cancel()
        _overlayState.update {
            it.copy(
                localSeatIndex = mySeatIndex,
                seats = snap.seats,
                connectionStatus = ConnectionStatus.CONNECTED,
                pendingRollAck = false,
                guestWaitingForHost = false,
                hostSyncDelayed = false,
                reconnectingSecondsLeft = null,
                verifiedRollsCount = maxOf(it.verifiedRollsCount, snap.verifiedRollsCount),
                hasIntegrityMismatch = it.hasIntegrityMismatch || snap.hasIntegrityMismatch,
                toastMessage = snap.lastEventMessage ?: it.toastMessage
            )
        }
    }

    private fun handleReject(env: MultiplayerEnvelope) {
        val reject = ProtocolCodec.decodePayload<RejectPayload>(env.payloadJson) ?: return
        pendingRollAckJob?.cancel()
        _overlayState.update {
            it.copy(
                pendingRollAck = false,
                connectionStatus = ConnectionStatus.CONNECTED,
                toastMessage = if (reject.reason != RejectReason.DUPLICATE) {
                    reject.message.ifBlank { "Move not accepted" }
                } else it.toastMessage
            )
        }
        if (reject.reason == RejectReason.STALE_SEQ || reject.reason == RejectReason.ILLEGAL_MOVE) {
            sendToHost(
                MessageType.RECONNECT_REQ,
                ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
            )
        }
    }

    // =========================================================================
    // Heartbeats, Reconnect, Leave & Timers
    // =========================================================================

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        if (!enableBackgroundTimers) return
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                val now = clockMs()
                val ping = ProtocolCodec.encodePayload(PingPongPayload(UUID.randomUUID().toString().take(6), now))
                if (isHost) {
                    broadcast(MessageType.PING, ping)
                } else if (hostEndpointId != null) {
                    sendToHost(MessageType.PING, ping)
                    if (matchActive && now - lastPongFromHostMs > HEARTBEAT_INTERVAL_MS * 3 && reconnectCountdownJob?.isActive != true) {
                        startReconnectCountdown()
                    }
                }
            }
        }
    }

    private fun handlePing(endpointId: String, env: MultiplayerEnvelope) {
        val ping = ProtocolCodec.decodePayload<PingPongPayload>(env.payloadJson) ?: return
        lastPongMsByPeer[env.senderId] = clockMs()
        if (!isHost) lastPongFromHostMs = clockMs()
        sendToEndpoint(
            endpointId,
            MessageType.PONG,
            ProtocolCodec.encodePayload(PingPongPayload(ping.nonce, clockMs()))
        )
    }

    private fun handlePong(senderId: String) {
        lastPongMsByPeer[senderId] = clockMs()
        if (!isHost) {
            lastPongFromHostMs = clockMs()
            if (_overlayState.value.reconnectingSecondsLeft != null || _overlayState.value.connectionStatus != ConnectionStatus.CONNECTED) {
                reconnectCountdownJob?.cancel()
                _overlayState.update {
                    it.copy(
                        reconnectingSecondsLeft = null,
                        connectionStatus = ConnectionStatus.CONNECTED
                    )
                }
            }
        }
    }

    private fun handleReconnectReq(endpointId: String, env: MultiplayerEnvelope) {
        val req = ProtocolCodec.decodePayload<ReconnectReqPayload>(env.payloadJson) ?: return
        peerIdToEndpoint[req.peerId] = endpointId
        endpointToPeerId[endpointId] = req.peerId
        lastPongMsByPeer[req.peerId] = clockMs()
        if (matchActive) {
            val updated = _overlayState.value.seats.map { seat ->
                if (seat.peerId == req.peerId) seat.copy(isConnected = true) else seat
            }
            _overlayState.update { it.copy(seats = updated) }
            sendSnapshotToEndpoint(endpointId)
        } else {
            broadcastLobbyUpdate()
        }
    }

    private fun handleLeave(endpointId: String, env: MultiplayerEnvelope) {
        val peerId = env.senderId
        endpointToPeerId.remove(endpointId)
        peerIdToEndpoint.remove(peerId)
        if (!matchActive) {
            val seats = _lobbyState.value.seats.map { seat ->
                if (seat.peerId == peerId) {
                    LobbySeatDto(
                        seatIndex = seat.seatIndex,
                        role = SeatRole.OPEN,
                        colorIndex = seat.colorIndex,
                        isReady = false,
                        isConnected = false
                    )
                } else seat
            }
            updateLobbySeatsAsHost(seats)
        } else {
            val leaving = _overlayState.value.seats.firstOrNull { it.peerId == peerId } ?: return
            handoverAfkSeatToComputer(leaving.seatIndex)
        }
    }

    private fun handlePeerDisconnectedAsHost(endpointId: String) {
        val peerId = endpointToPeerId.remove(endpointId) ?: return
        peerIdToEndpoint.remove(peerId)
        if (!matchActive) {
            val seats = _lobbyState.value.seats.map { seat ->
                if (seat.peerId == peerId) {
                    LobbySeatDto(
                        seatIndex = seat.seatIndex,
                        role = SeatRole.OPEN,
                        colorIndex = seat.colorIndex,
                        isReady = false,
                        isConnected = false
                    )
                } else seat
            }
            updateLobbySeatsAsHost(seats)
        } else {
            val seats = _overlayState.value.seats.map { seat ->
                if (seat.peerId == peerId) seat.copy(isConnected = false) else seat
            }
            _overlayState.update { it.copy(seats = seats) }
            broadcastCurrentSnapshot()
        }
    }

    private fun startReconnectCountdown() {
        reconnectCountdownJob?.cancel()
        reconnectCountdownJob = scope.launch {
            var remaining = (RECONNECT_TIMEOUT_MS / 1000L).toInt()
            var nextRetryInSec = 1
            var retryCooldown = 0
            while (remaining > 0 && isActive) {
                _overlayState.update { it.copy(reconnectingSecondsLeft = remaining) }
                if (hostEndpointId != null && retryCooldown <= 0) {
                    sendToHost(
                        MessageType.RECONNECT_REQ,
                        ProtocolCodec.encodePayload(ReconnectReqPayload(localPeerId, lastAppliedHostSeq, localProfile))
                    )
                    retryCooldown = nextRetryInSec
                    nextRetryInSec = (nextRetryInSec * 2).coerceAtMost(4)
                }
                delay(1_000L)
                remaining--
                retryCooldown--
            }
            if (isActive && _overlayState.value.reconnectingSecondsLeft != null) {
                _overlayState.update { it.copy(reconnectingSecondsLeft = null, hostDisconnected = true) }
                _events.tryEmit(SessionEvent.HostClosedRoom)
            }
        }
    }

    private fun startTurnTimerLoop() {
        turnTimerJob?.cancel()
        if (!enableBackgroundTimers) return
        turnTimerJob = scope.launch {
            while (isActive && matchActive) {
                try {
                    val now = clockMs()
                    val leftSec = if (turnDeadlineEpochMs > 0L) {
                        ((turnDeadlineEpochMs - now + 999L) / 1000L).toInt().coerceAtLeast(0)
                    } else 0

                    when (currentGameId) {
                        GameId.DOTS_AND_BOXES -> _dotsState.update { it?.copy(timeRemainingSec = leftSec) }
                        GameId.LUDO -> _ludoState.update { it?.copy(timeRemainingSec = leftSec) }
                        GameId.SHOLO_GUTI -> _sholoState.update { it?.copy(timeRemainingSec = leftSec) }
                        GameId.CARROM -> _carromState.update { it?.copy(timeRemainingSec = leftSec) }
                        GameId.TIC_TAC_TOE -> _ticTacToeState.update { it?.copy(timeRemainingSec = leftSec) }
                        GameId.CHESS -> {
                            val st = _chessState.value
                            if (st != null && st.rules.isTimed && st.phase != TurnPhase.FINISHED) {
                                val active = st.sideToMove
                                val newW = if (active == ChessColor.WHITE) (st.whiteClockMs - 500L).coerceAtLeast(0L) else st.whiteClockMs
                                val newB = if (active == ChessColor.BLACK) (st.blackClockMs - 500L).coerceAtLeast(0L) else st.blackClockMs
                                val updated = st.copy(whiteClockMs = newW, blackClockMs = newB)
                                _chessState.value = updated
                                if (isHost && ((active == ChessColor.WHITE && newW <= 0L) || (active == ChessColor.BLACK && newB <= 0L))) {
                                    val res = chessEngine.applyMove(updated, active.seatIndex, ChessMove.Timeout, null)
                                    _chessState.value = res.newState
                                    broadcastCurrentSnapshot()
                                }
                            }
                        }
                    }

                    if (currentGameId != GameId.CHESS && turnDeadlineEpochMs > 0L && now >= turnDeadlineEpochMs) {
                        if (isHost) {
                            handleHostTurnTimeout()
                        } else {
                            // Guest watchdog: never freeze silently at 0s!
                            if (guestZeroSinceMs == 0L) {
                                guestZeroSinceMs = now
                                guestZeroResyncSent = false
                                _overlayState.update { it.copy(guestWaitingForHost = true) }
                            } else if (!guestZeroResyncSent && now - guestZeroSinceMs >= 2_500L) {
                                guestZeroResyncSent = true
                                _overlayState.update {
                                    it.copy(
                                        hostSyncDelayed = true,
                                        connectionStatus = ConnectionStatus.SYNCING
                                    )
                                }
                                retrySyncNow()
                            }
                        }
                    } else if (!isHost && guestZeroSinceMs != 0L) {
                        guestZeroSinceMs = 0L
                        guestZeroResyncSent = false
                        _overlayState.update { it.copy(guestWaitingForHost = false, hostSyncDelayed = false) }
                    }
                } catch (_: Exception) {
                    // Never allow a transient tick failure to kill the turn timer loop permanently.
                }
                delay(500L)
            }
        }
    }

    private fun handleHostTurnTimeout() {
        val currentSeat = activeSeatIndex() ?: return
        val seatDto = _overlayState.value.seats.getOrNull(currentSeat)
        val newTimeouts = (seatDto?.consecutiveTimeouts ?: 0) + 1
        val updatedSeats = _overlayState.value.seats.map {
            if (it.seatIndex == currentSeat) it.copy(consecutiveTimeouts = newTimeouts) else it
        }
        _overlayState.update { it.copy(seats = updatedSeats) }

        performDeterministicAutoMove(currentSeat)

        if (seatDto?.role == SeatRole.GUEST && newTimeouts >= AFK_TIMEOUT_THRESHOLD) {
            _overlayState.update {
                it.copy(
                    afkPrompt = AfkPromptState(
                        seatIndex = currentSeat,
                        playerName = seatDto.displayName.ifBlank { "Player" },
                        consecutiveTimeouts = newTimeouts
                    )
                )
            }
            broadcast(
                MessageType.AFK_TAKEOVER,
                ProtocolCodec.encodePayload(
                    AfkTakeoverPayload(currentSeat, seatDto.displayName, newTimeouts, handedToComputer = false)
                )
            )
        }
    }

    private fun maybeTriggerHostAiTurn() {
        if (!isHost || !matchActive) return
        val currentSeat = activeSeatIndex() ?: return
        val seatDto = _overlayState.value.seats.getOrNull(currentSeat) ?: return
        if (seatDto.role != SeatRole.COMPUTER) return
        aiTurnJob?.cancel()
        aiTurnJob = scope.launch {
            delay(500L)
            if (isActive && matchActive && activeSeatIndex() == currentSeat) {
                performDeterministicAutoMove(currentSeat)
            }
        }
    }

    private fun performDeterministicAutoMove(seatIndex: Int) {
        when (currentGameId) {
            GameId.DOTS_AND_BOXES -> {
                val st = _dotsState.value ?: return
                if (st.phase == TurnPhase.FINISHED) return
                val move = dotsEngine.legalMoves(st, seatIndex).firstOrNull() ?: return
                val res = dotsEngine.applyMove(st, seatIndex, move, null)
                if (res.accepted) {
                    lastKnownTurnSeq++
                    val dur = turnDurationFor(GameId.DOTS_AND_BOXES)
                    turnDeadlineEpochMs = if (res.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + dur * 1000L
                    _dotsState.value = res.newState.copy(turnDeadlineMs = turnDeadlineEpochMs, timeRemainingSec = dur)
                    broadcastCurrentSnapshot()
                    maybeTriggerHostAiTurn()
                }
            }
            GameId.LUDO -> {
                val st = _ludoState.value ?: return
                if (st.phase == TurnPhase.FINISHED) return
                if (st.phase == TurnPhase.WAITING_FOR_ROLL) {
                    val payload = PlayerActionPayload("ROLL_REQUEST", seatIndex, lastKnownTurnSeq, clientNonceHex = FairDiceProtocol.generateNonceHex(8))
                    applyHostLudoAction(localPeerId, seatIndex, UUID.randomUUID().toString(), payload, isLocal = true)
                } else if (st.phase == TurnPhase.WAITING_FOR_MOVE) {
                    val legal = ludoEngine.legalMoves(st, seatIndex)
                    val moveToken = legal.filterIsInstance<LudoMove.MoveToken>().firstOrNull()
                    if (moveToken != null) {
                        val payload = PlayerActionPayload("LUDO_MOVE", seatIndex, lastKnownTurnSeq, ProtocolCodec.encodePayload(LudoMoveActionDto(moveToken.tokenIndex)))
                        applyHostLudoAction(localPeerId, seatIndex, UUID.randomUUID().toString(), payload, isLocal = true)
                    } else if (st.statusCode == "NO_MOVES" || legal.any { it is LudoMove.SkipTurn }) {
                        // Critical fix: never stall forever on NO_MOVES at 0s!
                        performHostLudoSkipTurn(st)
                    }
                }
            }
            GameId.SHOLO_GUTI -> {
                val st = _sholoState.value ?: return
                if (st.phase == TurnPhase.FINISHED) return
                val move = sholoEngine.legalMoves(st, seatIndex).firstOrNull() ?: return
                val res = sholoEngine.applyMove(st, seatIndex, move, null)
                if (res.accepted) {
                    lastKnownTurnSeq++
                    val dur = turnDurationFor(GameId.SHOLO_GUTI)
                    turnDeadlineEpochMs = if (res.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + dur * 1000L
                    _sholoState.value = res.newState.copy(turnDeadlineMs = turnDeadlineEpochMs, timeRemainingSec = dur)
                    broadcastCurrentSnapshot()
                    maybeTriggerHostAiTurn()
                }
            }
            GameId.CARROM -> {
                val st = _carromState.value ?: return
                if (st.phase == TurnPhase.FINISHED) return
                val res = carromEngine.applyMove(st, seatIndex, CarromMove.TimeoutPass, null)
                if (res.accepted) {
                    lastKnownTurnSeq++
                    val dur = turnDurationFor(GameId.CARROM)
                    turnDeadlineEpochMs = if (res.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + dur * 1000L
                    _carromState.value = res.newState.copy(turnDeadlineMs = turnDeadlineEpochMs, timeRemainingSec = dur)
                    broadcastCurrentSnapshot()
                    maybeTriggerHostAiTurn()
                }
            }
            GameId.CHESS -> {
                val st = _chessState.value ?: return
                if (st.phase == TurnPhase.FINISHED) return
                val move = chessEngine.legalMoves(st, seatIndex).firstOrNull() ?: return
                val res = chessEngine.applyMove(st, seatIndex, move, null)
                if (res.accepted) {
                    lastKnownTurnSeq++
                    _chessState.value = res.newState
                    broadcastCurrentSnapshot()
                    maybeTriggerHostAiTurn()
                }
            }
            GameId.TIC_TAC_TOE -> {
                val st = _ticTacToeState.value ?: return
                if (st.phase == TurnPhase.FINISHED) return
                val move = TicTacToeEngine.deterministicAutoMove(st) ?: return
                val res = ticTacToeEngine.applyMove(st, seatIndex, move, null)
                if (res.accepted) {
                    if (res.newState.phase == TurnPhase.FINISHED) {
                        ticTacToeCumulativeScores = res.newState.scores
                    }
                    lastKnownTurnSeq++
                    val dur = turnDurationFor(GameId.TIC_TAC_TOE)
                    turnDeadlineEpochMs = if (res.newState.phase == TurnPhase.FINISHED) 0L else clockMs() + dur * 1000L
                    _ticTacToeState.value = res.newState.copy(turnDeadlineMs = turnDeadlineEpochMs, timeRemainingSec = dur)
                    broadcastCurrentSnapshot()
                    maybeTriggerHostAiTurn()
                }
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private fun updateLobbySeatsAsHost(seats: List<LobbySeatDto>) {
        _lobbyState.update { it.copy(seats = seats, canStart = computeCanStart(seats)) }
        broadcastLobbyUpdate()
    }

    private fun broadcastLobbyUpdate() {
        val lobby = _lobbyState.value
        val payload = LobbyUpdatePayload(
            roomId = lobby.roomId,
            roomCode = lobby.roomCode,
            gameId = lobby.gameId.name,
            transportType = lobby.transportType,
            maxSeats = lobby.maxSeats,
            rulesJson = ProtocolCodec.encodePayload(lobby.rules),
            seats = lobby.seats,
            hostCanStart = computeCanStart(lobby.seats)
        )
        broadcast(MessageType.LOBBY_UPDATE, ProtocolCodec.encodePayload(payload))
    }

    private fun broadcastCurrentSnapshot(eventMessage: String? = null) {
        val snap = buildSnapshotPayload(eventMessage) ?: return
        broadcast(MessageType.STATE_SNAPSHOT, ProtocolCodec.encodePayload(snap))
    }

    private fun sendSnapshotToEndpoint(endpointId: String) {
        val snap = buildSnapshotPayload(null) ?: return
        sendToEndpoint(endpointId, MessageType.STATE_SNAPSHOT, ProtocolCodec.encodePayload(snap))
    }

    private fun buildSnapshotPayload(eventMessage: String?): StateSnapshotPayload? {
        val duration = turnDurationFor(currentGameId)
        val (json, checksum, currentSeat) = when (currentGameId) {
            GameId.DOTS_AND_BOXES -> {
                val st = _dotsState.value ?: return null
                Triple(dotsEngine.serialize(st), dotsEngine.stateChecksum(st), st.currentSeatIndex)
            }
            GameId.LUDO -> {
                val st = _ludoState.value ?: return null
                Triple(ludoEngine.serialize(st), ludoEngine.stateChecksum(st), st.currentSeatIndex)
            }
            GameId.SHOLO_GUTI -> {
                val st = _sholoState.value ?: return null
                Triple(sholoEngine.serialize(st), sholoEngine.stateChecksum(st), st.currentSeatIndex)
            }
            GameId.CARROM -> {
                val st = _carromState.value ?: return null
                Triple(carromEngine.serialize(st), carromEngine.stateChecksum(st), st.currentSeatIndex)
            }
            GameId.CHESS -> {
                val st = _chessState.value ?: return null
                Triple(chessEngine.serialize(st), chessEngine.stateChecksum(st), st.currentSeatIndex)
            }
            GameId.TIC_TAC_TOE -> {
                val st = _ticTacToeState.value ?: return null
                Triple(ticTacToeEngine.serialize(st), ticTacToeEngine.stateChecksum(st), st.currentSeatIndex)
            }
        }
        return StateSnapshotPayload(
            gameId = currentGameId.name,
            stateJson = json,
            stateChecksum = checksum,
            turnSeq = lastKnownTurnSeq,
            currentTurnSeat = currentSeat,
            turnDeadlineMs = turnDeadlineEpochMs,
            turnDurationSeconds = duration,
            seats = _overlayState.value.seats,
            verifiedRollsCount = lastVerifiedRolls,
            hasIntegrityMismatch = integrityMismatch,
            lastEventMessage = eventMessage
        )
    }

    private fun clearConsecutiveTimeouts(seatIndex: Int) {
        val seats = _overlayState.value.seats
        val current = seats.getOrNull(seatIndex) ?: return
        if (current.consecutiveTimeouts == 0) return
        val updated = seats.map { if (it.seatIndex == seatIndex) it.copy(consecutiveTimeouts = 0) else it }
        _overlayState.update { it.copy(seats = updated) }
    }

    private fun updateActiveEngineSeatKind(seatIndex: Int, kind: SeatKind, name: String) {
        when (currentGameId) {
            GameId.DOTS_AND_BOXES -> _dotsState.update { st ->
                st?.copy(seats = st.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = kind, name = name) else it })
            }
            GameId.LUDO -> _ludoState.update { st ->
                st?.copy(seats = st.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = kind, name = name) else it })
            }
            GameId.SHOLO_GUTI -> _sholoState.update { st ->
                st?.copy(seats = st.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = kind, name = name) else it })
            }
            GameId.CARROM -> _carromState.update { st ->
                st?.copy(seats = st.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = kind, name = name) else it })
            }
            GameId.CHESS -> _chessState.update { st ->
                st?.copy(seats = st.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = kind, name = name) else it })
            }
            GameId.TIC_TAC_TOE -> _ticTacToeState.update { st ->
                st?.copy(seats = st.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = kind, name = name) else it })
            }
        }
    }

    private fun activeSeatIndex(): Int? = when (currentGameId) {
        GameId.DOTS_AND_BOXES -> _dotsState.value?.currentSeatIndex
        GameId.LUDO -> _ludoState.value?.currentSeatIndex
        GameId.SHOLO_GUTI -> _sholoState.value?.currentSeatIndex
        GameId.CARROM -> _carromState.value?.currentSeatIndex
        GameId.CHESS -> _chessState.value?.currentSeatIndex
        GameId.TIC_TAC_TOE -> _ticTacToeState.value?.currentSeatIndex
    }

    private fun computeCanStart(seats: List<LobbySeatDto>): Boolean {
        val filled = seats.filter { it.role != SeatRole.OPEN }
        if (filled.size < 2) return false
        return filled.all { it.role == SeatRole.HOST || it.role == SeatRole.COMPUTER || it.isReady }
    }

    private fun defaultColorForSeat(gameId: GameId, maxSeats: Int, seatIndex: Int): Int {
        return when (gameId) {
            GameId.LUDO -> {
                val corners = LudoState.cornersForPlayerCount(maxSeats)
                val corner = corners.getOrElse(seatIndex) { seatIndex % 4 }
                LudoState.paletteColorIndexForCorner(corner)
            }
            else -> seatIndex % 4
        }
    }

    private fun buildRuleConfig(gameId: GameId, rules: LobbyRulesDto): RuleConfig {
        val flags = when (gameId) {
            GameId.LUDO -> mapOf(
                LudoRules.FLAG_EXIT_ONE_OR_SIX to rules.ludoExitOnOneOrSix,
                LudoRules.FLAG_BLOCKADE to rules.ludoBlockadeEnabled,
                LudoRules.FLAG_MUST_CUT to rules.ludoMustCutBeforeHome,
                LudoRules.FLAG_CANCEL_STREAK to rules.ludoCancelTripleSix
            )
            GameId.SHOLO_GUTI -> mapOf(
                "sholo_forced_capture" to rules.sholoForcedCapture,
                "sholo_quick_race_8" to rules.sholoQuickRace
            )
            else -> emptyMap()
        }
        return RuleConfig(
            dotsGridSize = rules.dotsBoardSize.coerceIn(4, 6),
            variantPreset = when (gameId) {
                GameId.CARROM -> rules.carromPreset
                GameId.TIC_TAC_TOE -> rules.ticTacToeVariant
                else -> "CLASSIC"
            },
            timerSeconds = if (gameId == GameId.CHESS) rules.chessClockSeconds else 600,
            flags = flags
        )
    }

    private fun nextEnvelope(type: MessageType, payloadJson: String, actionId: String = UUID.randomUUID().toString()): MultiplayerEnvelope {
        val seq = ++seqCounter
        return MultiplayerEnvelope(
            version = PROTOCOL_VERSION,
            roomId = roomId,
            seq = seq,
            senderId = localPeerId,
            actionId = actionId,
            timestampMs = clockMs(),
            type = type,
            payloadJson = payloadJson
        )
    }

    private fun sendToEndpoint(endpointId: String, type: MessageType, payloadJson: String) {
        val bytes = ProtocolCodec.encode(nextEnvelope(type, payloadJson)) ?: return
        transport?.sendBytes(endpointId, bytes)
    }

    private fun sendToHost(type: MessageType, payloadJson: String) {
        val target = hostEndpointId ?: return
        sendToEndpoint(target, type, payloadJson)
    }

    private fun broadcast(type: MessageType, payloadJson: String) {
        val bytes = ProtocolCodec.encode(nextEnvelope(type, payloadJson)) ?: return
        transport?.broadcastBytes(bytes)
    }

    private fun sendAck(peerId: String, refActionId: String) {
        val endpoint = peerIdToEndpoint[peerId] ?: return
        sendToEndpoint(endpoint, MessageType.ACK, ProtocolCodec.encodePayload(AckPayload(refActionId, seqCounter)))
    }

    private fun sendRejectToPeer(peerId: String, refActionId: String, reason: RejectReason, message: String) {
        val endpoint = peerIdToEndpoint[peerId] ?: return
        sendToEndpoint(
            endpoint,
            MessageType.REJECT,
            ProtocolCodec.encodePayload(RejectPayload(refActionId, reason, message, lastKnownTurnSeq.toLong()))
        )
    }

    private fun stopScanTimeout() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
    }
}
