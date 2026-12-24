package com.example.games.carrom

import com.example.core.engine.GameMove
import com.example.core.engine.GameState
import com.example.core.engine.PlayerSeat
import com.example.core.engine.TurnPhase
import kotlinx.serialization.Serializable

@Serializable
enum class CarromPreset(val id: String) {
    CLASSIC("CLASSIC"),
    OFFICIAL_ICF("OFFICIAL_ICF"),
    FREESTYLE("FREESTYLE"),
    DISC_POOL("DISC_POOL");

    companion object {
        fun fromId(id: String): CarromPreset = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

@Serializable
enum class CarromCoinType {
    WHITE,
    BLACK,
    QUEEN,
    STRIKER,
}

@Serializable
data class CarromPiece(
    val id: Int,
    val type: CarromCoinType,
    val x: Double,
    val y: Double,
    val vx: Double = 0.0,
    val vy: Double = 0.0,
    val pocketed: Boolean = false,
) {
    val radius: Double
        get() = if (type == CarromCoinType.STRIKER) CarromGeometry.STRIKER_RADIUS else CarromGeometry.COIN_RADIUS
}

@Serializable
data class CarromPocketEvent(
    val pieceId: Int,
    val type: CarromCoinType,
    val pocketIndex: Int,
)

@Serializable
data class CarromShotFrame(
    val pieces: List<CarromPieceSnapshot>,
    val timeSec: Double = 0.0,
)

@Serializable
data class CarromPieceSnapshot(
    val id: Int,
    val x: Double,
    val y: Double,
    val pocketed: Boolean,
    val scale: Double = 1.0,
    val alpha: Double = 1.0,
)

@Serializable
enum class CarromPlaybackEventType {
    COIN_HIT,
    STRIKER_HIT,
    WALL_HIT,
    POCKET_COIN,
    POCKET_QUEEN,
    POCKET_FOUL,
}

@Serializable
data class CarromPlaybackEvent(
    val frameIndex: Int,
    val type: CarromPlaybackEventType,
    val intensity: Double = 0.7,
)

data class CarromShotPlayback(
    val frames: List<CarromShotFrame>,
    val finalState: CarromState,
    val events: List<CarromPlaybackEvent>,
    val shooterSeatIndex: Int,
    val durationSec: Double,
)

@Serializable
data class CarromShotSummary(
    val shooterSeat: Int,
    val baselinePos: Double,
    val dirX: Double,
    val dirY: Double,
    val power: Double,
    val pocketed: List<CarromPocketEvent>,
    val touchedAnyCoin: Boolean,
    val frames: List<CarromShotFrame> = emptyList(),
    val playbackEvents: List<CarromPlaybackEvent> = emptyList(),
    val durationSec: Double = 0.0,
)

@Serializable
data class CarromRules(
    val preset: CarromPreset = CarromPreset.CLASSIC,
    val targetPointsIcf: Int = 25,
    val maxBoardsIcf: Int = 8,
    val targetPointsFreestyle: Int = 120,
    val turnSeconds: Int = 30,
)

@Serializable
sealed class CarromMove : GameMove {
    @Serializable
    data class Shoot(
        val baselinePos: Double, // normalized 0.0..1.0 along current seat's baseline segment
        val dirX: Double,
        val dirY: Double,
        val power: Double,       // 0.05..1.0
    ) : CarromMove()

    @Serializable
    data object TimeoutPass : CarromMove()
}

@Serializable
data class CarromState(
    val seats: List<PlayerSeat>,
    val rules: CarromRules,
    val pieces: List<CarromPiece>,
    override val currentSeatIndex: Int = 0,
    override val turnNumber: Int = 1,
    override val phase: TurnPhase = TurnPhase.WAITING_FOR_MOVE,
    val boardNumber: Int = 1,
    val scores: List<Int> = emptyList(),            // Points (ICF/Freestyle) or pocketed own count (Classic/DiscPool)
    val pocketedCountBySeat: List<Int> = emptyList(),
    val dueCoinsBySide: List<Int> = listOf(0, 0),   // Penalty coins owed by side 0 (White) / side 1 (Black)
    val queenOwnerSide: Int? = null,                // null = unpocketed/on board; 0/1 = pending cover or covered by side
    val queenCovered: Boolean = false,
    val queenPendingSeat: Int? = null,              // Seat that just pocketed Queen and must cover on next shot
    val icfBreakAttemptsLeft: Int = 3,
    val icfBreakComplete: Boolean = false,
    val lastShot: CarromShotSummary? = null,
    val statusCode: String? = null,                 // "QUEEN_PENDING", "QUEEN_COVERED", "QUEEN_RETURNED", "FOUL", "TURN_TIMEOUT", "BOARD_WON", "LAST_COIN_BEFORE_QUEEN", "EXTRA_TURN", "INVALID_PLACEMENT"
    val winnerSeatsOverride: List<Int>? = null,
    val endReason: String? = null,
    val lastShotSeq: Int = 0,
    override val turnDeadlineMs: Long = 0L,
    override val timeRemainingSec: Int = 30,
) : GameState {
    /**
     * In Classic / ICF / Disc Pool:
     * - 2 players: seat 0 = White (0), seat 1 = Black (1)
     * - 4 players: seats 0 & 2 = White (0), seats 1 & 3 = Black (1)
     * In Freestyle: no ownership (-1).
     */
    fun sideForSeat(seatIndex: Int): Int = when (rules.preset) {
        CarromPreset.FREESTYLE -> -1
        else -> seatIndex % 2
    }

    fun ownCoinTypeForSeat(seatIndex: Int): CarromCoinType? = when (rules.preset) {
        CarromPreset.FREESTYLE -> null
        else -> if (seatIndex % 2 == 0) CarromCoinType.WHITE else CarromCoinType.BLACK
    }

    fun remainingCount(type: CarromCoinType): Int =
        pieces.count { it.type == type && !it.pocketed }

    fun strikerPiece(): CarromPiece? =
        pieces.firstOrNull { it.type == CarromCoinType.STRIKER }

    /**
     * Baseline side edge for a seat index given total seats.
     * Returns 0=Bottom, 1=Left, 2=Top, 3=Right (clockwise around board).
     * In 2-player: seat 0=Bottom (0), seat 1=Top (2).
     * In 4-player: seat 0=Bottom (0), seat 1=Left (1), seat 2=Top (2), seat 3=Right (3).
     */
    fun baselineSideForSeat(seatIndex: Int): Int {
        return if (seats.size <= 2) {
            if (seatIndex == 0) 0 else 2
        } else {
            seatIndex.mod(4)
        }
    }
}

object CarromGeometry {
    const val BOARD_MIN = 0.06
    const val BOARD_MAX = 0.94
    const val BOARD_SPAN = BOARD_MAX - BOARD_MIN

    const val COIN_RADIUS = 0.023
    const val STRIKER_RADIUS = 0.030
    const val POCKET_RADIUS = 0.045
    const val POCKET_CAPTURE_DIST = 0.041

    const val BASELINE_OFFSET = 0.195
    const val BASELINE_MIN = 0.225
    const val BASELINE_MAX = 0.775

    const val CENTER = 0.5
    const val QUEEN_ID = 0
    const val STRIKER_ID = 100

    val POCKETS: List<Pair<Double, Double>> = listOf(
        Pair(BOARD_MIN + 0.035, BOARD_MIN + 0.035), // Top-Left
        Pair(BOARD_MAX - 0.035, BOARD_MIN + 0.035), // Top-Right
        Pair(BOARD_MAX - 0.035, BOARD_MAX - 0.035), // Bottom-Right
        Pair(BOARD_MIN + 0.035, BOARD_MAX - 0.035), // Bottom-Left
    )

    /**
     * Computes world (x, y) coordinates on the seat's baseline given normalized t in [0..1].
     * side: 0=Bottom, 1=Left, 2=Top, 3=Right.
     */
    fun baselinePoint(side: Int, t: Double): Pair<Double, Double> {
        val clamped = t.coerceIn(0.0, 1.0)
        val coord = BASELINE_MIN + clamped * (BASELINE_MAX - BASELINE_MIN)
        return when (side.mod(4)) {
            0 -> Pair(coord, 1.0 - BASELINE_OFFSET)          // Bottom
            1 -> Pair(BASELINE_OFFSET, coord)                // Left
            2 -> Pair(1.0 - coord, BASELINE_OFFSET)          // Top (mirrored so t=0..1 is shooter's L->R)
            else -> Pair(1.0 - BASELINE_OFFSET, 1.0 - coord) // Right
        }
    }

    /**
     * Inverse mapping: projects a board point (x, y) onto a baseline side's normalized t in [0..1].
     */
    fun projectOntoBaseline(side: Int, x: Double, y: Double): Double {
        val span = BASELINE_MAX - BASELINE_MIN
        val raw = when (side.mod(4)) {
            0 -> (x - BASELINE_MIN) / span
            1 -> (y - BASELINE_MIN) / span
            2 -> ((1.0 - x) - BASELINE_MIN) / span
            else -> ((1.0 - y) - BASELINE_MIN) / span
        }
        return raw.coerceIn(0.0, 1.0)
    }

    /**
     * Default inward shooting normal direction for a baseline side.
     */
    fun inwardNormal(side: Int): Pair<Double, Double> = when (side.mod(4)) {
        0 -> Pair(0.0, -1.0)
        1 -> Pair(1.0, 0.0)
        2 -> Pair(0.0, 1.0)
        else -> Pair(-1.0, 0.0)
    }
}
