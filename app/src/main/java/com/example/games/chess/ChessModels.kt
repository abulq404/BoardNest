package com.example.games.chess

import com.example.core.engine.GameMove
import com.example.core.engine.GameState
import com.example.core.engine.PlayerSeat
import com.example.core.engine.TurnPhase
import kotlinx.serialization.Serializable

@Serializable
enum class ChessColor(val seatIndex: Int) {
    WHITE(0),
    BLACK(1);

    fun opposite(): ChessColor = if (this == WHITE) BLACK else WHITE

    companion object {
        fun fromSeat(seatIndex: Int): ChessColor = if (seatIndex == 0) WHITE else BLACK
    }
}

@Serializable
enum class ChessPieceType(val materialValue: Int) {
    PAWN(1),
    KNIGHT(3),
    BISHOP(3),
    ROOK(5),
    QUEEN(9),
    KING(0),
}

@Serializable
data class ChessPiece(
    val type: ChessPieceType,
    val color: ChessColor,
)

@Serializable
data class ChessRules(
    val clockSeconds: Int = 600, // 0 = Untimed, 300 = 5:00, 600 = 10:00, 900 = 15:00
) {
    val isTimed: Boolean get() = clockSeconds > 0
}

@Serializable
data class CastlingRights(
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true,
) {
    fun canKingSide(color: ChessColor): Boolean = if (color == ChessColor.WHITE) whiteKingSide else blackKingSide
    fun canQueenSide(color: ChessColor): Boolean = if (color == ChessColor.WHITE) whiteQueenSide else blackQueenSide
}

@Serializable
sealed class ChessMove : GameMove {
    @Serializable
    data class PieceMove(
        val from: Int,
        val to: Int,
        val promotion: ChessPieceType? = null,
    ) : ChessMove()

    @Serializable
    data object Resign : ChessMove()

    @Serializable
    data object OfferDraw : ChessMove()

    @Serializable
    data object AcceptDraw : ChessMove()

    @Serializable
    data object DeclineDraw : ChessMove()

    @Serializable
    data object Timeout : ChessMove()
}

@Serializable
data class ChessState(
    val seats: List<PlayerSeat>,
    val rules: ChessRules,
    val board: List<ChessPiece?>, // 64 squares: idx = rank * 8 + file (rank 0 = '1', rank 7 = '8')
    val sideToMove: ChessColor = ChessColor.WHITE,
    val castling: CastlingRights = CastlingRights(),
    val enPassantSquare: Int? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val positionCounts: Map<String, Int> = emptyMap(),
    val lastFrom: Int? = null,
    val lastTo: Int? = null,
    val capturedByWhite: List<ChessPieceType> = emptyList(),
    val capturedByBlack: List<ChessPieceType> = emptyList(),
    val whiteClockMs: Long = 600_000L,
    val blackClockMs: Long = 600_000L,
    val drawOfferedBySeat: Int? = null,
    val inCheck: Boolean = false,
    val winnerSeatOverride: Int? = null,
    val isDrawOverride: Boolean = false,
    val endReason: String? = null,
    override val currentSeatIndex: Int = 0,
    override val turnNumber: Int = 1,
    override val phase: TurnPhase = TurnPhase.WAITING_FOR_MOVE,
    override val turnDeadlineMs: Long = 0L,
    override val timeRemainingSec: Int = 600,
) : GameState {
    fun pieceAt(rank: Int, file: Int): ChessPiece? {
        if (rank !in 0..7 || file !in 0..7) return null
        return board[rank * 8 + file]
    }

    fun materialBalanceForWhite(): Int {
        var w = 0
        var b = 0
        for (p in board) {
            if (p == null) continue
            if (p.color == ChessColor.WHITE) w += p.type.materialValue else b += p.type.materialValue
        }
        return w - b
    }

    fun clockMsFor(color: ChessColor): Long =
        if (color == ChessColor.WHITE) whiteClockMs else blackClockMs
}

object ChessSquares {
    fun index(rank: Int, file: Int): Int = rank * 8 + file
    fun rank(index: Int): Int = index / 8
    fun file(index: Int): Int = index % 8
    fun isDarkSquare(index: Int): Boolean = (rank(index) + file(index)) % 2 == 0
}
