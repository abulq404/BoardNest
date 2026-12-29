package com.example.games.tictactoe

import com.example.core.engine.GameMove
import com.example.core.engine.GameState
import com.example.core.engine.PlayerSeat
import com.example.core.engine.TurnPhase
import kotlinx.serialization.Serializable

/** Supported Tic-Tac-Toe variants. */
@Serializable
enum class TicTacToeVariant {
    /** Standard 3x3 — draws are possible when all 9 cells fill without 3 in a row. */
    CLASSIC,

    /**
     * Twist (infinite 3-mark) mode — each player holds at most 3 marks on the board.
     * Placing a 4th mark vanishes that player's oldest mark BEFORE checking for a win.
     */
    TWIST,
}

@Serializable
sealed class TicTacToeMove : GameMove {
    @Serializable
    data class PlaceMark(val cellIndex: Int) : TicTacToeMove()
}

@Serializable
data class TicTacToeState(
    val variant: TicTacToeVariant = TicTacToeVariant.CLASSIC,
    /** 9 cells in row-major order (0..8). `-1` = empty, `0` = X (seat 0), `1` = O (seat 1). */
    val board: List<Int> = List(9) { -1 },
    /** Chronological list of occupied cell indices per seat (used in TWIST to fade/remove oldest mark). */
    val moveOrderBySeat: List<List<Int>> = listOf(emptyList(), emptyList()),
    val seats: List<PlayerSeat> = emptyList(),
    override val currentSeatIndex: Int = 0,
    val firstSeatIndex: Int = 0,
    override val turnNumber: Int = 1,
    override val phase: TurnPhase = TurnPhase.WAITING_FOR_MOVE,
    override val turnDeadlineMs: Long = 0L,
    override val timeRemainingSec: Int = TicTacToeEngine.TURN_DURATION_SECONDS,
    /** Indices of the 3 winning cells in row-major order, or empty if no winner yet. */
    val winningLine: List<Int> = emptyList(),
    val winnerSeatIndex: Int? = null,
    val isDraw: Boolean = false,
    /** Cumulative match wins across rematches indexed by seat (0, 1). */
    val scores: List<Int> = listOf(0, 0),
    /** Most recently placed cell index (drives draw-on animation). */
    val lastPlacedCell: Int? = null,
    /** Cell index that just vanished on the last TWIST placement. */
    val lastVanishedCell: Int? = null,
) : GameState {

    /**
     * In [TicTacToeVariant.TWIST], returns the oldest mark belonging to [seatIndex]
     * when that player already has 3 marks on the board (so it will vanish next turn).
     */
    fun oldestMarkWillVanish(seatIndex: Int): Int? {
        if (variant != TicTacToeVariant.TWIST) return null
        val order = moveOrderBySeat.getOrNull(seatIndex) ?: return null
        return if (order.size >= 3) order.firstOrNull() else null
    }
}
