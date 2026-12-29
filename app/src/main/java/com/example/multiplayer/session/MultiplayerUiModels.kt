package com.example.multiplayer.session

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.core.engine.SeriesState
import com.example.multiplayer.protocol.LobbyRulesDto
import com.example.multiplayer.protocol.LobbySeatDto
import com.example.multiplayer.protocol.SeatAssignment
import com.example.multiplayer.protocol.TransportType
import com.example.multiplayer.transport.DiscoveredRoom
import com.example.multiplayer.transport.ErrorAction
import com.example.multiplayer.transport.PairedBluetoothDeviceInfo

enum class NearbyPhase {
    IDLE,
    NEEDS_PERMISSION,
    PERMISSION_DENIED_FOREVER,
    RADIO_OFF,
    SCANNING,
    EMPTY_SCAN,
    CONNECTING,
    HOSTING,
    ERROR
}

enum class NearbyTab {
    HOST,
    JOIN
}

data class ActiveReactionBanner(
    val seatIndex: Int,
    val reaction: QuickReaction,
    val shownAtMs: Long
)

data class NearbyUiState(
    val gameId: GameId = GameId.DOTS_AND_BOXES,
    val matchMode: MatchMode = MatchMode.BLUETOOTH,
    val transportType: TransportType = TransportType.BLUETOOTH_P2P,
    val selectedTab: NearbyTab = NearbyTab.JOIN,
    val phase: NearbyPhase = NearbyPhase.IDLE,
    val rooms: List<DiscoveredRoom> = emptyList(),
    val pairedDevices: List<PairedBluetoothDeviceInfo> = emptyList(),
    val connectingRoom: DiscoveredRoom? = null,
    val errorMessage: String? = null,
    val errorAction: ErrorAction = ErrorAction.NONE,
    val noticeMessage: String? = null,
    val scanTimedOut: Boolean = false,
    val isDiscoveringUnpairedBt: Boolean = false
)

data class LobbyUiState(
    val roomId: String = "",
    val roomCode: String = "",
    val gameId: GameId = GameId.DOTS_AND_BOXES,
    val matchMode: MatchMode = MatchMode.BLUETOOTH,
    val transportType: TransportType = TransportType.BLUETOOTH_P2P,
    val isHost: Boolean = false,
    val localPeerId: String = "",
    val localSeatIndex: Int = 0,
    val maxSeats: Int = 2,
    val rules: LobbyRulesDto = LobbyRulesDto(),
    val seats: List<LobbySeatDto> = emptyList(),
    val canStart: Boolean = false,
    val isLocalReady: Boolean = false,
    val statusNotice: String? = null,
    val hostDisconnected: Boolean = false
)

data class AfkPromptState(
    val seatIndex: Int,
    val playerName: String,
    val consecutiveTimeouts: Int
)

enum class RematchStatus {
    NONE,
    REQUESTED_BY_ME,
    REQUESTED_BY_GUEST,
    WAITING_FOR_HOST
}

enum class ConnectionStatus {
    CONNECTED,
    SYNCING,
    DISCONNECTED
}

data class MultiplayerGameOverlayState(
    val isActive: Boolean = false,
    val isHost: Boolean = false,
    val matchId: String = "",
    val roomCode: String = "",
    val localSeatIndex: Int = 0,
    val seats: List<LobbySeatDto> = emptyList(),
    val seatAssignments: List<SeatAssignment> = emptyList(),
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTED,
    val pendingRollAck: Boolean = false,
    val guestWaitingForHost: Boolean = false,
    val hostSyncDelayed: Boolean = false,
    val reconnectingSecondsLeft: Int? = null,
    val hostDisconnected: Boolean = false,
    val afkPrompt: AfkPromptState? = null,
    val verifiedRollsCount: Int = 0,
    val hasIntegrityMismatch: Boolean = false,
    val rematchStatus: RematchStatus = RematchStatus.NONE,
    val rematchRequesterName: String? = null,
    val toastMessage: String? = null,
    val activeReaction: ActiveReactionBanner? = null,
    val seriesState: SeriesState = SeriesState(),
    val winReasonCode: String? = null,
    val lastTurnAlertToken: Long = 0L
)
