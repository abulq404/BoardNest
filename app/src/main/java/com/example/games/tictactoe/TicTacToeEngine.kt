package com.example.games.tictactoe

import com.example.core.engine.DiceRoller
import com.example.core.engine.GameEngine
import com.example.core.engine.GameId
import com.example.core.engine.GameOutcome
import com.example.core.engine.MatchMode
import com.example.core.engine.MoveEvent
import com.example.core.engine.MoveResult
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.TurnPhase
import com.example.core.engine.sha256Hex
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Pure-JVM deterministic Tic-Tac-Toe engine supporting Classic and Twist variants.
 * Zero Android or Compose dependencies.
 */
class TicTacToeEngine : GameEngine<TicTacToeState, TicTacToeMove> {

    companion object {
        const val BOARD_SIZE = 3
        const val CELL_COUNT = 9
        const val TURN_DURATION_SECONDS = 15
        const val MAX_TWIST_MARKS_PER_PLAYER = 3

        val WIN_LINES: List<List<Int>> = listOf(
            // Rows
            listOf(0, 1, 2),
            listOf(3, 4, 5),
            listOf(6, 7, 8),
            // Columns
            listOf(0, 3, 6),
            listOf(1, 4, 7),
            listOf(2, 5, 8),
            // Diagonals
            listOf(0, 4, 8),
            listOf(2, 4, 6),
        )

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun parseVariant(raw: String?): TicTacToeVariant {
            return if (raw.equals("TWIST", ignoreCase = true)) {
                TicTacToeVariant.TWIST
            } else {
                TicTacToeVariant.CLASSIC
            }
        }

        /** Returns the winning line indices and winner seat, or null if no win exists. */
        fun findWinner(board: List<Int>): Pair<Int, List<Int>>? {
            for (line in WIN_LINES) {
                val a = board[line[0]]
                if (a != -1 && a == board[line[1]] && a == board[line[2]]) {
                    return a to line
                }
            }
            return null
        }

        /** Deterministic fallback move (center -> corners -> edges) used on turn timeout. */
        fun deterministicAutoMove(state: TicTacToeState): TicTacToeMove.PlaceMark? {
            val priority = intArrayOf(4, 0, 2, 6, 8, 1, 3, 5, 7)
            val chosen = priority.firstOrNull { state.board.getOrNull(it) == -1 } ?: return null
            return TicTacToeMove.PlaceMark(chosen)
        }
    }

    override val gameId: GameId = GameId.TIC_TAC_TOE
    override val minPlayers: Int = 2
    override val maxPlayers: Int = 2

    override fun initialState(seats: List<PlayerSeat>, rules: RuleConfig, seed: Long): TicTacToeState {
        return initialStateWithFirstSeat(
            seats = seats.take(2),
            variant = parseVariant(rules.variantPreset),
            firstSeatIndex = 0,
            scores = listOf(0, 0),
        )
    }

    /** Creates a fresh match or rematch while optionally alternating first mover and preserving scores. */
    fun initialStateWithFirstSeat(
        seats: List<PlayerSeat>,
        variant: TicTacToeVariant,
        firstSeatIndex: Int,
        scores: List<Int>,
    ): TicTacToeState {
        val safeFirst = if (firstSeatIndex == 1) 1 else 0
        val safeScores = listOf(scores.getOrElse(0) { 0 }, scores.getOrElse(1) { 0 })
        return TicTacToeState(
            variant = variant,
            board = List(CELL_COUNT) { -1 },
            moveOrderBySeat = listOf(emptyList(), emptyList()),
            seats = seats.take(2),
            currentSeatIndex = safeFirst,
            firstSeatIndex = safeFirst,
            turnNumber = 1,
            phase = TurnPhase.WAITING_FOR_MOVE,
            turnDeadlineMs = 0L,
            timeRemainingSec = TURN_DURATION_SECONDS,
            winningLine = emptyList(),
            winnerSeatIndex = null,
            isDraw = false,
            scores = safeScores,
            lastPlacedCell = null,
            lastVanishedCell = null,
        )
    }

    override fun legalMoves(state: TicTacToeState, seatIndex: Int): List<TicTacToeMove> {
        if (state.phase == TurnPhase.FINISHED) return emptyList()
        if (state.currentSeatIndex != seatIndex) return emptyList()
        return buildList {
            for (i in 0 until CELL_COUNT) {
                if (state.board[i] == -1) add(TicTacToeMove.PlaceMark(i))
            }
        }
    }

    override fun applyMove(
        state: TicTacToeState,
        seatIndex: Int,
        move: TicTacToeMove,
        rng: DiceRoller?,
    ): MoveResult<TicTacToeState> {
        if (state.phase == TurnPhase.FINISHED) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "GAME_ENDED")
        }
        if (state.currentSeatIndex != seatIndex) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_YOUR_TURN")
        }
        val place = move as? TicTacToeMove.PlaceMark
            ?: return MoveResult(state, seatIndex, accepted = false, reason = "INVALID_MOVE")

        val idx = place.cellIndex
        if (idx !in 0 until CELL_COUNT) {
            return MoveResult(state, seatIndex, accepted = false, reason = "OUT_OF_BOUNDS")
        }
        if (state.board[idx] != -1) {
            return MoveResult(state, seatIndex, accepted = false, reason = "CELL_OCCUPIED")
        }

        val nextBoard = state.board.toMutableList()
        val nextOrders = state.moveOrderBySeat.map { it.toMutableList() }.toMutableList()
        while (nextOrders.size < 2) nextOrders.add(mutableListOf())
        val seatOrder = nextOrders[seatIndex]
        val events = mutableListOf<MoveEvent>()
        var vanishedCell: Int? = null

        // In TWIST mode, remove the player's oldest mark BEFORE placing the 4th and BEFORE win check.
        if (state.variant == TicTacToeVariant.TWIST && seatOrder.size >= MAX_TWIST_MARKS_PER_PLAYER) {
            vanishedCell = seatOrder.removeAt(0)
            nextBoard[vanishedCell] = -1
            events += MoveEvent("VANISH", value = vanishedCell, seatIndex = seatIndex)
        }

        nextBoard[idx] = seatIndex
        seatOrder.add(idx)
        events += MoveEvent("PLACE", value = idx, seatIndex = seatIndex)

        val win = findWinner(nextBoard)
        if (win != null) {
            val (winnerSeat, winLine) = win
            val updatedScores = state.scores.toMutableList().apply {
                while (size < 2) add(0)
                this[winnerSeat] = this[winnerSeat] + 1
            }
            events += MoveEvent("WIN", value = winnerSeat, seatIndex = winnerSeat)
            val finalState = state.copy(
                board = nextBoard,
                moveOrderBySeat = nextOrders.map { it.toList() },
                phase = TurnPhase.FINISHED,
                winningLine = winLine,
                winnerSeatIndex = winnerSeat,
                isDraw = false,
                scores = updatedScores,
                lastPlacedCell = idx,
                lastVanishedCell = vanishedCell,
                timeRemainingSec = 0,
            )
            return MoveResult(finalState, winnerSeat, events = events)
        }

        val isDraw = state.variant == TicTacToeVariant.CLASSIC && nextBoard.none { it == -1 }
        if (isDraw) {
            events += MoveEvent("DRAW", seatIndex = -1)
            val finalState = state.copy(
                board = nextBoard,
                moveOrderBySeat = nextOrders.map { it.toList() },
                phase = TurnPhase.FINISHED,
                winningLine = emptyList(),
                winnerSeatIndex = null,
                isDraw = true,
                lastPlacedCell = idx,
                lastVanishedCell = vanishedCell,
                timeRemainingSec = 0,
            )
            return MoveResult(finalState, seatIndex, events = events)
        }

        val nextSeat = 1 - seatIndex
        val nextState = state.copy(
            board = nextBoard,
            moveOrderBySeat = nextOrders.map { it.toList() },
            currentSeatIndex = nextSeat,
            turnNumber = state.turnNumber + 1,
            phase = TurnPhase.WAITING_FOR_MOVE,
            timeRemainingSec = TURN_DURATION_SECONDS,
            lastPlacedCell = idx,
            lastVanishedCell = vanishedCell,
        )
        return MoveResult(nextState, nextSeat, events = events)
    }

    override fun isTerminal(state: TicTacToeState): GameOutcome? {
        if (state.phase != TurnPhase.FINISHED) return null
        val winner = state.winnerSeatIndex
        return if (winner != null) {
            GameOutcome(
                winnerSeats = listOf(winner),
                isDraw = false,
                scores = state.scores,
                reason = "THREE_IN_A_ROW",
            )
        } else {
            GameOutcome(
                winnerSeats = emptyList(),
                isDraw = true,
                scores = state.scores,
                reason = "DRAW",
            )
        }
    }

    override fun canUndo(state: TicTacToeState, mode: MatchMode): Boolean = false

    override fun undo(state: TicTacToeState): TicTacToeState? = null

    override fun stateChecksum(state: TicTacToeState): String {
        val raw = "${state.variant}|${state.board.joinToString(",")}|" +
            "${state.moveOrderBySeat.joinToString(";") { it.joinToString(",") }}|" +
            "${state.currentSeatIndex}|${state.turnNumber}|${state.phase}|" +
            "${state.winnerSeatIndex}|${state.isDraw}"
        return sha256Hex(raw).take(16)
    }

    override fun serialize(state: TicTacToeState): String = json.encodeToString(state)

    override fun deserialize(json: String): TicTacToeState = TicTacToeEngine.json.decodeFromString(json)
}
