package com.example.ai

import com.example.core.engine.Difficulty
import com.example.games.chess.ChessColor
import com.example.games.chess.ChessEngine
import com.example.games.chess.ChessMove
import com.example.games.chess.ChessPieceType
import com.example.games.chess.ChessRulesHelper
import com.example.games.chess.ChessSquares
import com.example.games.chess.ChessState
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure-Kotlin Chess AI:
 * - EASY: Weak greedy depth-1 with natural occasional blunders.
 * - MEDIUM: Alpha-beta depth 2 with MVV-LVA capture ordering.
 * - HARD: Iterative-deepening alpha-beta depth 3–4 + quiescence search on captures,
 *   bounded strictly <= 700ms.
 */
class ChessAi(
    private val engine: ChessEngine,
    private val rng: Random = Random.Default,
) {
    private var deadlineNs: Long = Long.MAX_VALUE
    private var timeUp: Boolean = false

    fun chooseMove(state: ChessState, seatIndex: Int, difficulty: Difficulty): ChessMove.PieceMove? {
        val color = ChessColor.fromSeat(seatIndex)
        if (state.sideToMove != color) return null
        val moves = ChessRulesHelper.legalMovesForColor(state, color)
        if (moves.isEmpty()) return null
        if (moves.size == 1) return moves.first()

        return when (difficulty) {
            Difficulty.EASY -> chooseEasy(state, color, moves)
            Difficulty.MEDIUM -> {
                deadlineNs = System.nanoTime() + 500_000_000L
                timeUp = false
                searchRoot(state, color, depth = 2, useQuiescence = false) ?: moves.first()
            }
            Difficulty.HARD -> {
                deadlineNs = System.nanoTime() + 660_000_000L // Strictly <= 700ms
                timeUp = false
                var best = moves.first()
                for (depth in 1..4) {
                    val found = searchRoot(state, color, depth = depth, useQuiescence = depth >= 3)
                    if (found != null && !timeUp) {
                        best = found
                    }
                    if (timeUp) break
                }
                best
            }
        }
    }

    private fun chooseEasy(
        state: ChessState,
        color: ChessColor,
        moves: List<ChessMove.PieceMove>,
    ): ChessMove.PieceMove {
        // 25% chance of playing a natural random legal move
        if (rng.nextDouble() < 0.25) return moves[rng.nextInt(moves.size)]
        val maximizing = color == ChessColor.WHITE
        val ordered = orderMoves(state, moves)
        var best = ordered.first()
        var bestScore = if (maximizing) Int.MIN_VALUE else Int.MAX_VALUE
        for (m in ordered) {
            val res = engine.applyMove(state, color.seatIndex, m, null).newState
            val s = evaluate(res) + rng.nextInt(-35, 36)
            if ((maximizing && s > bestScore) || (!maximizing && s < bestScore)) {
                bestScore = s
                best = m
            }
        }
        return best
    }

    private fun searchRoot(
        state: ChessState,
        color: ChessColor,
        depth: Int,
        useQuiescence: Boolean,
    ): ChessMove.PieceMove? {
        val moves = orderMoves(state, ChessRulesHelper.legalMovesForColor(state, color))
        if (moves.isEmpty()) return null
        val maximizing = color == ChessColor.WHITE
        var bestMove: ChessMove.PieceMove? = moves.first()
        var bestScore = if (maximizing) Int.MIN_VALUE + 1 else Int.MAX_VALUE - 1
        var alpha = -INF
        var beta = INF

        for (m in moves) {
            if (System.nanoTime() > deadlineNs) {
                timeUp = true
                break
            }
            val next = engine.applyMove(state, color.seatIndex, m, null).newState
            val score = alphaBeta(next, depth - 1, alpha, beta, !maximizing, useQuiescence)
            if (timeUp) break
            if (maximizing) {
                if (score > bestScore) {
                    bestScore = score
                    bestMove = m
                }
                alpha = max(alpha, score)
            } else {
                if (score < bestScore) {
                    bestScore = score
                    bestMove = m
                }
                beta = min(beta, score)
            }
        }
        return bestMove
    }

    private fun alphaBeta(
        state: ChessState,
        depth: Int,
        alphaInit: Int,
        betaInit: Int,
        maximizing: Boolean,
        useQuiescence: Boolean,
    ): Int {
        if (System.nanoTime() > deadlineNs) {
            timeUp = true
            return evaluate(state)
        }
        if (state.winnerSeatOverride != null) {
            return if (state.winnerSeatOverride == 0) MATE_SCORE + depth else -(MATE_SCORE + depth)
        }
        if (state.isDrawOverride) return 0
        if (depth <= 0) {
            return if (useQuiescence) quiescence(state, alphaInit, betaInit, maximizing, 2) else evaluate(state)
        }

        val moves = orderMoves(state, ChessRulesHelper.legalMovesForColor(state, state.sideToMove))
        if (moves.isEmpty()) {
            return if (state.inCheck) {
                if (maximizing) -(MATE_SCORE + depth) else (MATE_SCORE + depth)
            } else 0
        }

        var alpha = alphaInit
        var beta = betaInit
        if (maximizing) {
            var best = -INF
            for (m in moves) {
                val next = engine.applyMove(state, state.currentSeatIndex, m, null).newState
                val score = alphaBeta(next, depth - 1, alpha, beta, false, useQuiescence)
                best = max(best, score)
                alpha = max(alpha, best)
                if (beta <= alpha || timeUp) break
            }
            return best
        } else {
            var best = INF
            for (m in moves) {
                val next = engine.applyMove(state, state.currentSeatIndex, m, null).newState
                val score = alphaBeta(next, depth - 1, alpha, beta, true, useQuiescence)
                best = min(best, score)
                beta = min(beta, best)
                if (beta <= alpha || timeUp) break
            }
            return best
        }
    }

    private fun quiescence(
        state: ChessState,
        alphaInit: Int,
        betaInit: Int,
        maximizing: Boolean,
        qDepth: Int,
    ): Int {
        val standPat = evaluate(state)
        if (qDepth <= 0 || System.nanoTime() > deadlineNs) return standPat
        var alpha = alphaInit
        var beta = betaInit
        if (maximizing) {
            if (standPat >= beta) return beta
            if (standPat > alpha) alpha = standPat
        } else {
            if (standPat <= alpha) return alpha
            if (standPat < beta) beta = standPat
        }

        val captures = ChessRulesHelper.legalMovesForColor(state, state.sideToMove)
            .filter { state.board[it.to] != null || it.promotion != null }
        val ordered = orderMoves(state, captures)
        for (m in ordered) {
            val next = engine.applyMove(state, state.currentSeatIndex, m, null).newState
            val score = quiescence(next, alpha, beta, !maximizing, qDepth - 1)
            if (maximizing) {
                if (score >= beta) return beta
                if (score > alpha) alpha = score
            } else {
                if (score <= alpha) return alpha
                if (score < beta) beta = score
            }
        }
        return if (maximizing) alpha else beta
    }

    private fun orderMoves(state: ChessState, moves: List<ChessMove.PieceMove>): List<ChessMove.PieceMove> =
        moves.sortedByDescending { m ->
            val victim = state.board[m.to]?.type
            val attacker = state.board[m.from]?.type
            val capScore = if (victim != null && attacker != null) {
                pieceCp(victim) * 10 - pieceCp(attacker)
            } else 0
            val promoScore = if (m.promotion != null) pieceCp(m.promotion) * 8 else 0
            capScore + promoScore
        }

    private fun evaluate(state: ChessState): Int {
        var score = 0
        for (sq in 0 until 64) {
            val p = state.board[sq] ?: continue
            val rank = ChessSquares.rank(sq)
            val file = ChessSquares.file(sq)
            val pstRank = if (p.color == ChessColor.WHITE) rank else 7 - rank
            val base = pieceCp(p.type)
            val pst = pstBonus(p.type, pstRank, file)
            if (p.color == ChessColor.WHITE) score += base + pst else score -= base + pst
        }
        return score
    }

    private fun pieceCp(type: ChessPieceType): Int = when (type) {
        ChessPieceType.PAWN -> 100
        ChessPieceType.KNIGHT -> 320
        ChessPieceType.BISHOP -> 335
        ChessPieceType.ROOK -> 500
        ChessPieceType.QUEEN -> 900
        ChessPieceType.KING -> 0
    }

    private fun pstBonus(type: ChessPieceType, rank: Int, file: Int): Int {
        val centerDist = kotlin.math.abs(3.5 - file) + kotlin.math.abs(3.5 - rank)
        return when (type) {
            ChessPieceType.PAWN -> rank * 8 + if (file in 2..5) 10 else 0
            ChessPieceType.KNIGHT -> (20 - (centerDist * 7).toInt())
            ChessPieceType.BISHOP -> (14 - (centerDist * 4).toInt())
            ChessPieceType.ROOK -> if (rank == 6) 16 else 0
            ChessPieceType.QUEEN -> (10 - (centerDist * 2).toInt())
            ChessPieceType.KING -> if (rank == 0 && (file <= 2 || file >= 6)) 18 else -rank * 6
        }
    }

    companion object {
        private const val INF = 1_000_000
        private const val MATE_SCORE = 900_000
    }
}
