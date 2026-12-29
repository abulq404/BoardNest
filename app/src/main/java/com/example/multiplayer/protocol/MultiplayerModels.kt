package com.example.multiplayer.protocol

import com.example.core.engine.SeriesFormat
import com.example.core.engine.TurnTimerPreset
import kotlinx.serialization.Serializable

const val PROTOCOL_VERSION: Int = 2
const val MAX_PAYLOAD_BYTES: Int = 65_536
const val MAX_DISPLAY_NAME_LENGTH: Int = 16
const val MAX_AVATAR_BYTES: Int = 36_864
const val HEARTBEAT_INTERVAL_MS: Long = 3_000L
const val RECONNECT_TIMEOUT_MS: Long = 30_000L
const val AFK_TIMEOUT_THRESHOLD: Int = 3
const val ROOM_SCAN_TIMEOUT_MS: Long = 15_000L
const val NEARBY_SERVICE_ID: String = "com.boardnest.game.v2"

@Serializable
enum class TransportType {
    BLUETOOTH_P2P,
    LOOPBACK
}

@Serializable
enum class MessageType {
    HELLO,
    WELCOME,
    LOBBY_UPDATE,
    START_GAME,
    PLAYER_ACTION,
    DICE_COMMIT,
    DICE_REVEAL,
    STATE_SNAPSHOT,
    ACK,
    REJECT,
    PING,
    PONG,
    RECONNECT_REQ,
    RESUME_MATCH_REQ,
    REACTION,
    AVATAR_REQUEST,
    AVATAR_CHUNK,
    LEAVE,
    HOST_CLOSING,
    REMATCH_REQ,
    REMATCH_ACCEPT,
    AFK_TAKEOVER,
    KICK
}

@Serializable
enum class RejectReason {
    NOT_YOUR_TURN,
    ILLEGAL_MOVE,
    DUPLICATE,
    STALE_SEQ,
    GAME_ENDED,
    ROOM_FULL,
    VERSION_MISMATCH,
    GAME_STARTED,
    INVALID_PAYLOAD
}

@Serializable
enum class SeatRole {
    HOST,
    GUEST,
    COMPUTER,
    OPEN
}

@Serializable
data class MultiplayerEnvelope(
    val version: Int = PROTOCOL_VERSION,
    val roomId: String,
    val seq: Long,
    val senderId: String,
    val actionId: String,
    val timestampMs: Long,
    val type: MessageType,
    val payloadJson: String = "{}"
)

@Serializable
data class PeerProfileDto(
    val peerId: String,
    val displayName: String,
    val avatarStyleIndex: Int = 0,
    val preferredColorIndex: Int = 0,
    val avatarBytesBase64: String? = null,
    val avatarHash: String? = null,
    val frameStyleIndex: Int = 0
)

@Serializable
data class HelloPayload(
    val protocolVersion: Int = PROTOCOL_VERSION,
    val profile: PeerProfileDto,
    val gameId: String,
    val transportType: TransportType,
    val requestedRoomId: String = ""
)

@Serializable
data class WelcomePayload(
    val accepted: Boolean,
    val rejectReason: RejectReason? = null,
    val rejectMessage: String = "",
    val roomId: String,
    val roomCode: String,
    val hostId: String,
    val assignedSeatIndex: Int = -1,
    val maxSeats: Int = 2,
    val gameId: String,
    val rulesJson: String = "{}"
)

@Serializable
data class LobbySeatDto(
    val seatIndex: Int,
    val role: SeatRole,
    val peerId: String? = null,
    val displayName: String = "",
    val colorIndex: Int = 0,
    val avatarStyleIndex: Int = 0,
    val avatarBytesBase64: String? = null,
    val avatarHash: String? = null,
    val frameStyleIndex: Int = 0,
    val isReady: Boolean = false,
    val isConnected: Boolean = true,
    val consecutiveTimeouts: Int = 0
)

@Serializable
data class LobbyUpdatePayload(
    val roomId: String,
    val roomCode: String,
    val gameId: String,
    val transportType: TransportType,
    val maxSeats: Int,
    val rulesJson: String,
    val seats: List<LobbySeatDto>,
    val hostCanStart: Boolean = false
)

@Serializable
data class StartGamePayload(
    val roomId: String,
    val matchId: String = "",
    val gameId: String,
    val rulesJson: String,
    val initialStateJson: String,
    val stateChecksum: String,
    val seats: List<LobbySeatDto>,
    val seatAssignments: List<SeatAssignment> = emptyList(),
    val turnSeq: Int = 0,
    val turnDeadlineMs: Long = 0L,
    val turnDurationSeconds: Int = 30,
    val turnTimerPreset: TurnTimerPreset = TurnTimerPreset.NORMAL,
    val seriesFormat: SeriesFormat = SeriesFormat.SINGLE
)

@Serializable
data class PlayerActionPayload(
    val actionKind: String,
    val seatIndex: Int,
    val turnSeq: Int,
    val actionJson: String = "{}",
    val clientNonceHex: String = ""
)

@Serializable
data class DiceCommitPayload(
    val turnSeq: Int,
    val rollIndex: Int,
    val seatIndex: Int,
    val commitmentHex: String
)

@Serializable
data class DiceRevealPayload(
    val turnSeq: Int,
    val rollIndex: Int,
    val seatIndex: Int,
    val hostRoll: Int,
    val hostNonceHex: String,
    val clientNonceHex: String,
    val finalDieValue: Int,
    val commitmentHex: String
)

@Serializable
data class StateSnapshotPayload(
    val gameId: String,
    val stateJson: String,
    val stateChecksum: String,
    val turnSeq: Int,
    val currentTurnSeat: Int,
    val turnDeadlineMs: Long,
    val turnDurationSeconds: Int,
    val seats: List<LobbySeatDto>,
    val verifiedRollsCount: Int = 0,
    val hasIntegrityMismatch: Boolean = false,
    val lastEventMessage: String? = null,
    val winReasonCode: String? = null
)

@Serializable
data class AckPayload(
    val refActionId: String,
    val seq: Long
)

@Serializable
data class RejectPayload(
    val refActionId: String,
    val reason: RejectReason,
    val message: String = "",
    val latestSeq: Long = 0L
)

@Serializable
data class PingPongPayload(
    val nonce: String,
    val sentAtMs: Long
)

@Serializable
data class ReconnectReqPayload(
    val peerId: String,
    val lastKnownSeq: Long,
    val profile: PeerProfileDto
)

@Serializable
data class ResumeMatchReqPayload(
    val matchId: String,
    val peerId: String,
    val lastKnownSeq: Long,
    val profile: PeerProfileDto
)

@Serializable
data class ReactionPayload(
    val reactionCode: String,
    val senderSeatIndex: Int,
    val sentAtMs: Long = 0L
)

@Serializable
data class AvatarRequestPayload(
    val hash: String
)

@Serializable
data class AvatarChunkPayload(
    val hash: String,
    val index: Int,
    val totalChunks: Int,
    val dataBase64: String
)

@Serializable
data class LeavePayload(
    val peerId: String,
    val reason: String = ""
)

@Serializable
data class RematchPayload(
    val requesterId: String,
    val acceptedByHost: Boolean = false
)

@Serializable
data class AfkTakeoverPayload(
    val seatIndex: Int,
    val playerName: String,
    val consecutiveTimeouts: Int,
    val handedToComputer: Boolean
)

@Serializable
data class LudoMoveActionDto(
    val tokenIndex: Int
)

@Serializable
data class DotsEdgeActionDto(
    val row: Int,
    val col: Int,
    val isHorizontal: Boolean
)

@Serializable
data class SholoMoveActionDto(
    val fromIndex: Int,
    val toIndex: Int,
    val captureIndex: Int? = null
)

@Serializable
data class CarromShootActionDto(
    val baselinePos: Double,
    val dirX: Double,
    val dirY: Double,
    val power: Double
)

@Serializable
data class ChessMoveActionDto(
    val from: Int,
    val to: Int,
    val promotion: String? = null
)

@Serializable
data class TicTacToeMoveActionDto(
    val cellIndex: Int
)

@Serializable
data class LobbyRulesDto(
    val dotsBoardSize: Int = 5,
    val ludoExitOnOneOrSix: Boolean = false,
    val ludoBlockadeEnabled: Boolean = true,
    val ludoMustCutBeforeHome: Boolean = false,
    val ludoCancelTripleSix: Boolean = true,
    val sholoForcedCapture: Boolean = false,
    val sholoQuickRace: Boolean = false,
    val carromPreset: String = "CLASSIC",
    val chessClockSeconds: Int = 600,
    val ticTacToeVariant: String = "CLASSIC",
    val turnTimerPreset: TurnTimerPreset = TurnTimerPreset.NORMAL,
    val seriesFormat: SeriesFormat = SeriesFormat.SINGLE
)
