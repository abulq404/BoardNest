package com.example.core.engine

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.random.Random

@Serializable
enum class GameId(val minPlayers: Int, val maxPlayers: Int, val implementedPhase: Int) {
    LUDO(minPlayers = 2, maxPlayers = 4, implementedPhase = 2),
    SHOLO_GUTI(minPlayers = 2, maxPlayers = 2, implementedPhase = 2),
    DOTS_AND_BOXES(minPlayers = 2, maxPlayers = 4, implementedPhase = 1),
    CARROM(minPlayers = 2, maxPlayers = 4, implementedPhase = 4),
    CHESS(minPlayers = 2, maxPlayers = 2, implementedPhase = 4),
    TIC_TAC_TOE(minPlayers = 2, maxPlayers = 2, implementedPhase = 4),
}

@Serializable
enum class MatchMode {
    COMPUTER,
    PASS_AND_PLAY,
    SAME_WIFI,
    BLUETOOTH;

    val isOnlineOrNearby: Boolean
        get() = this == SAME_WIFI || this == BLUETOOTH

    val supportsUndo: Boolean
        get() = this == COMPUTER || this == PASS_AND_PLAY
}

@Serializable
enum class Difficulty {
    EASY,
    MEDIUM,
    HARD,
}

@Serializable
enum class SeatKind {
    HUMAN,
    COMPUTER,
    OFF,
}

@Serializable
enum class TurnPhase {
    WAITING_FOR_ROLL,
    WAITING_FOR_MOVE,
    ANIMATING,
    BONUS_TURN,
    FINISHED,
}

@Serializable
data class PlayerSeat(
    val seatIndex: Int,
    val name: String,
    val kind: SeatKind,
    val colorIndex: Int = seatIndex,
    val isHost: Boolean = seatIndex == 0,
    val isReady: Boolean = true,
)

@Serializable
data class RuleConfig(
    val dotsGridSize: Int = 5, // 4, 5, or 6 boxes per side
    val variantPreset: String = "CLASSIC",
    val timerSeconds: Int = 600,
    val flags: Map<String, Boolean> = emptyMap(),
)

interface GameState {
    val currentSeatIndex: Int
    val turnNumber: Int
    val phase: TurnPhase
    val turnDeadlineMs: Long get() = 0L
    val timeRemainingSec: Int get() = 0
}

interface GameMove

@Serializable
data class GameOutcome(
    val winnerSeats: List<Int>,
    val isDraw: Boolean,
    val scores: List<Int>,
    val reason: String = "COMPLETED",
)

data class MoveEvent(
    val type: String,
    val value: Int = 0,
    val seatIndex: Int = -1,
)

data class MoveResult<S : GameState>(
    val newState: S,
    val nextSeatIndex: Int,
    val bonusTurn: Boolean = false,
    val events: List<MoveEvent> = emptyList(),
    val accepted: Boolean = true,
    val reason: String? = null,
)

interface DiceRoller {
    fun rollDie(sides: Int = 6): Int
}

interface RngProvider {
    fun nextInt(until: Int): Int
    fun nextDouble(): Double
}

class SeededRngProvider(seed: Long) : RngProvider {
    private val random = Random(seed)
    override fun nextInt(until: Int): Int = random.nextInt(until)
    override fun nextDouble(): Double = random.nextDouble()
}

class CommitRevealDie(private val secureRandom: SecureRandom = SecureRandom()) : DiceRoller {
    data class Commitment(val hashHex: String, val turnSeq: Long)
    data class Reveal(val turnSeq: Long, val roll: Int, val nonceHex: String, val clientNonceHex: String)

    override fun rollDie(sides: Int): Int = secureRandom.nextInt(sides) + 1

    fun commit(turnSeq: Long, precomputedRoll: Int = rollDie(6)): Pair<Commitment, Reveal> {
        val nonce = ByteArray(16).also { secureRandom.nextBytes(it) }.toHex()
        val hash = sha256Hex("$precomputedRoll:$nonce")
        return Commitment(hash, turnSeq) to Reveal(turnSeq, precomputedRoll, nonce, "")
    }

    companion object {
        fun verify(commitment: Commitment, reveal: Reveal): Boolean {
            if (commitment.turnSeq != reveal.turnSeq) return false
            if (reveal.roll !in 1..6) return false
            return sha256Hex("${reveal.roll}:${reveal.nonceHex}") == commitment.hashHex
        }

        fun combineWithClientEntropy(hostRoll: Int, clientNonceHex: String): Int {
            if (clientNonceHex.isEmpty()) return hostRoll
            val digest = MessageDigest.getInstance("SHA-256").digest(clientNonceHex.toByteArray(Charsets.UTF_8))
            val mix = (digest[0].toInt() and 0xFF) % 6
            return ((hostRoll - 1 + mix) % 6) + 1
        }
    }
}

interface GameEngine<S : GameState, M : GameMove> {
    val gameId: GameId
    val minPlayers: Int
    val maxPlayers: Int

    fun initialState(seats: List<PlayerSeat>, rules: RuleConfig, seed: Long): S
    fun legalMoves(state: S, seatIndex: Int): List<M>
    fun applyMove(state: S, seatIndex: Int, move: M, rng: DiceRoller? = null): MoveResult<S>
    fun isTerminal(state: S): GameOutcome?
    fun canUndo(state: S, mode: MatchMode): Boolean
    fun undo(state: S): S?
    fun stateChecksum(state: S): String
    fun serialize(state: S): String
    fun deserialize(json: String): S
}

@Serializable
data class GameSnapshot(
    val gameId: GameId,
    val mode: MatchMode,
    val difficulty: Difficulty,
    val seats: List<PlayerSeat>,
    val rules: RuleConfig,
    val serializedState: String,
    val checksum: String,
    val savedAtEpochMs: Long,
    val seq: Long = 0L,
)

fun sha256Hex(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.toHex()
}

private fun ByteArray.toHex(): String {
    val chars = CharArray(size * 2)
    val hex = "0123456789abcdef"
    for (i in indices) {
        val v = this[i].toInt() and 0xFF
        chars[i * 2] = hex[v ushr 4]
        chars[i * 2 + 1] = hex[v and 0x0F]
    }
    return String(chars)
}
