package com.example.ai

import com.example.core.engine.Difficulty
import com.example.core.engine.RngProvider
import com.example.core.engine.SeededRngProvider
import com.example.core.engine.TurnPhase
import com.example.games.tictactoe.TicTacToeEngine
import com.example.games.tictactoe.TicTacToeMove
import com.example.games.tictactoe.TicTacToeState
import com.example.games.tictactoe.TicTacToeVariant

/**
 * Pure-JVM Tic-Tac-Toe AI supporting Classic and Twist variants:
 * - Easy: random legal move with occasional immediate block (35%).
 * - Medium: wins immediately if available, blocks 1-move threats, prefers center/corners.
 * - Hard: exact unbeatable Minimax with depth-penalized fast win in Classic;
 *   bounded depth-6 Alpha-Beta search in Twist.
 */
class TicTacToeAi(
    private val engine: TicTacToeEngine = TicTacToeEngine(),
) {

    companion object {
        private const val WIN_SCORE = 100
        private const val TWIST_MAX_DEPTH = 6
    }

    fun chooseMove(
        state: TicTacToeState,
        seatIndex: Int,
        difficulty: Difficulty,
        rng: RngProvider = SeededRngProvider(state.turnNumber * 997L + seatIndex * 31L),
    ): TicTacToeMove.PlaceMark? {
        val legal = engine.legalMoves(state, seatIndex).filterIsInstance<TicTacToeMove.PlaceMark>()
        if (legal.isEmpty()) return null
        if (legal.size == 1) return legal.first()

        return when (difficulty) {
            Difficulty.EASY -> chooseEasy(state, seatIndex, legal, rng)
            Difficulty.MEDIUM -> chooseMedium(state, seatIndex, legal, rng)
            Difficulty.HARD -> chooseHard(state, seatIndex, legal)
        }
    }

    private fun chooseEasy(
        state: TicTacToeState,
        seatIndex: Int,
        legal: List<TicTacToeMove.PlaceMark>,
        rng: RngProvider,
    ): TicTacToeMove.PlaceMark {
        // Occasionally spot a block so Easy still feels natural, not broken.
        if (rng.nextDouble() < 0.35) {
            findImmediateWinningMove(state, 1 - seatIndex, legal)?.let { return it }
        }
        return legal[rng.nextInt(legal.size)]
    }

    private fun chooseMedium(
        state: TicTacToeState,
        seatIndex: Int,
        legal: List<TicTacToeMove.PlaceMark>,
        rng: RngProvider,
    ): TicTacToeMove.PlaceMark {
        findImmediateWinningMove(state, seatIndex, legal)?.let { return it }
        findImmediateWinningMove(state, 1 - seatIndex, legal)?.let { return it }
        val center = legal.firstOrNull { it.cellIndex == 4 }
        if (center != null) return center
        val corners = legal.filter { it.cellIndex in intArrayOf(0, 2, 6, 8) }
        if (corners.isNotEmpty()) return corners[rng.nextInt(corners.size)]
        return legal[rng.nextInt(legal.size)]
    }

    private fun chooseHard(
        state: TicTacToeState,
        seatIndex: Int,
        legal: List<TicTacToeMove.PlaceMark>,
    ): TicTacToeMove.PlaceMark {
        // Instant tactical win check avoids unnecessary tree exploration.
        findImmediateWinningMove(state, seatIndex, legal)?.let { return it }

        val maxDepth = if (state.variant == TicTacToeVariant.CLASSIC) 10 else TWIST_MAX_DEPTH
        var bestMove = legal.first()
        var bestScore = Int.MIN_VALUE
        var alpha = Int.MIN_VALUE / 2
        val beta = Int.MAX_VALUE / 2

        // Prefer center -> corners -> edges ordering for better pruning & natural play.
        val ordered = legal.sortedBy { cellOrderPriority(it.cellIndex) }
        for (move in ordered) {
            val result = engine.applyMove(state, seatIndex, move)
            val score = alphaBeta(
                state = result.newState,
                maximizingSeat = seatIndex,
                depth = 1,
                maxDepth = maxDepth,
                alphaInit = alpha,
                betaInit = beta,
            )
            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            if (score > alpha) alpha = score
        }
        return bestMove
    }

    private fun alphaBeta(
        state: TicTacToeState,
        maximizingSeat: Int,
        depth: Int,
        maxDepth: Int,
        alphaInit: Int,
        betaInit: Int,
    ): Int {
        if (state.phase == TurnPhase.FINISHED) {
            val winner = state.winnerSeatIndex
            return when {
                winner == maximizingSeat -> WIN_SCORE - depth
                winner != null -> -(WIN_SCORE - depth)
                else -> 0
            }
        }
        if (depth >= maxDepth) {
            return evaluateTwistHeuristic(state, maximizingSeat)
        }

        val currentSeat = state.currentSeatIndex
        val legal = engine.legalMoves(state, currentSeat).filterIsInstance<TicTacToeMove.PlaceMark>()
        if (legal.isEmpty()) return 0

        var alpha = alphaInit
        var beta = betaInit
        if (currentSeat == maximizingSeat) {
            var value = Int.MIN_VALUE / 2
            for (move in legal) {
                val next = engine.applyMove(state, currentSeat, move).newState
                val score = alphaBeta(next, maximizingSeat, depth + 1, maxDepth, alpha, beta)
                if (score > value) value = score
                if (value > alpha) alpha = value
                if (alpha >= beta) break
            }
            return value
        } else {
            var value = Int.MAX_VALUE / 2
            for (move in legal) {
                val next = engine.applyMove(state, currentSeat, move).newState
                val score = alphaBeta(next, maximizingSeat, depth + 1, maxDepth, alpha, beta)
                if (score < value) value = score
                if (value < beta) beta = value
                if (alpha >= beta) break
            }
            return value
        }
    }

    /** Evaluates non-terminal TWIST positions by counting live 2-in-a-row threats excluding expiring marks. */
    private fun evaluateTwistHeuristic(state: TicTacToeState, seatIndex: Int): Int {
        val opp = 1 - seatIndex
        val myExpiring = state.oldestMarkWillVanish(seatIndex)
        val oppExpiring = state.oldestMarkWillVanish(opp)
        var score = 0
        for (line in TicTacToeEngine.WIN_LINES) {
            var myCount = 0
            var oppCount = 0
            for (cell in line) {
                when (state.board[cell]) {
                    seatIndex -> if (cell != myExpiring) myCount++
                    opp -> if (cell != oppExpiring) oppCount++
                }
            }
            if (myCount == 2 && oppCount == 0) score += 12
            else if (myCount == 1 && oppCount == 0) score += 2
            if (oppCount == 2 && myCount == 0) score -= 12
            else if (oppCount == 1 && myCount == 0) score -= 2
        }
        if (state.board[4] == seatIndex) score += 3
        else if (state.board[4] == opp) score -= 3
        return score
    }

    private fun findImmediateWinningMove(
        state: TicTacToeState,
        seatIndex: Int,
        legal: List<TicTacToeMove.PlaceMark>,
    ): TicTacToeMove.PlaceMark? {
        val simulated = if (state.currentSeatIndex == seatIndex) state else state.copy(currentSeatIndex = seatIndex)
        for (move in legal) {
            val res = engine.applyMove(simulated, seatIndex, move)
            if (res.accepted && res.newState.winnerSeatIndex == seatIndex) {
                return move
            }
        }
        return null
    }

    private fun cellOrderPriority(cellIndex: Int): Int = when (cellIndex) {
        4 -> 0
        0, 2, 6, 8 -> 1
        else -> 2
    }
}
