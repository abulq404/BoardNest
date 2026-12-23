package com.example.ai

import com.example.core.engine.Difficulty
import com.example.games.shologuti.SholoGutiEngine
import com.example.games.shologuti.SholoGutiMove
import com.example.games.shologuti.SholoGutiState
import com.example.games.shologuti.SholoTopology
import kotlin.random.Random

class SholoGutiAi(
    private val engine: SholoGutiEngine = SholoGutiEngine(),
) : GameAi<SholoGutiState, SholoGutiMove> {

    private val centerBonus: IntArray = IntArray(SholoTopology.NODE_COUNT) { id ->
        val n = SholoTopology.node(id)
        val dist = kotlin.math.abs(n.row - 4) + kotlin.math.abs(n.col - 2)
        val deg = SholoTopology.adjacency[id].size
        (12 - dist * 2) + deg
    }

    override fun chooseMove(
        state: SholoGutiState,
        seatIndex: Int,
        difficulty: Difficulty,
        seed: Long,
    ): SholoGutiMove? {
        val legal = engine.legalMoves(state, seatIndex)
        if (legal.isEmpty()) return null
        if (legal.size == 1) return legal.first()

        val rng = Random(seed)
        return when (difficulty) {
            Difficulty.EASY -> legal[rng.nextInt(legal.size)]
            Difficulty.MEDIUM -> chooseMedium(state, seatIndex, legal, rng)
            Difficulty.HARD -> chooseHard(state, seatIndex, legal)
        }
    }

    private fun chooseMedium(
        state: SholoGutiState,
        seatIndex: Int,
        legal: List<SholoGutiMove>,
        rng: Random,
    ): SholoGutiMove {
        var bestScore = Int.MIN_VALUE
        val bestMoves = mutableListOf<SholoGutiMove>()
        for (move in legal) {
            val result = engine.applyMove(state, seatIndex, move)
            if (!result.accepted) continue
            val s = evaluateBoard(result.newState, seatIndex) +
                when (move) {
                    is SholoGutiMove.Capture -> 85
                    is SholoGutiMove.Step -> 0
                    SholoGutiMove.EndChain -> -40
                }
            if (s > bestScore) {
                bestScore = s
                bestMoves.clear()
                bestMoves.add(move)
            } else if (s == bestScore) {
                bestMoves.add(move)
            }
        }
        return if (bestMoves.isEmpty()) legal.first() else bestMoves[rng.nextInt(bestMoves.size)]
    }

    private fun chooseHard(
        state: SholoGutiState,
        seatIndex: Int,
        legal: List<SholoGutiMove>,
    ): SholoGutiMove {
        val deadlineNs = System.nanoTime() + 550_000_000L // Strict <= 600ms budget
        val ordered = orderMoves(legal)
        var bestMove = ordered.first()

        for (depth in 2..3) {
            var iterBestMove = bestMove
            var iterBestScore = Int.MIN_VALUE
            var alpha = Int.MIN_VALUE / 2
            val beta = Int.MAX_VALUE / 2
            var aborted = false

            for (move in ordered) {
                if (System.nanoTime() >= deadlineNs) {
                    aborted = true
                    break
                }
                val next = engine.applyMove(state, seatIndex, move).newState
                val score = alphaBeta(
                    state = next,
                    depth = depth - 1,
                    alphaInit = alpha,
                    betaInit = beta,
                    maximizingSeat = seatIndex,
                    deadlineNs = deadlineNs,
                )
                if (score > iterBestScore) {
                    iterBestScore = score
                    iterBestMove = move
                }
                if (score > alpha) alpha = score
            }
            if (!aborted) {
                bestMove = iterBestMove
            } else {
                break
            }
        }
        return bestMove
    }

    private fun alphaBeta(
        state: SholoGutiState,
        depth: Int,
        alphaInit: Int,
        betaInit: Int,
        maximizingSeat: Int,
        deadlineNs: Long,
    ): Int {
        val outcome = engine.isTerminal(state)
        if (outcome != null) {
            return when {
                outcome.isDraw -> 0
                maximizingSeat in outcome.winnerSeats -> 10_000 + depth * 50
                else -> -10_000 - depth * 50
            }
        }
        if (depth <= 0 || System.nanoTime() >= deadlineNs) {
            return evaluateBoard(state, maximizingSeat)
        }

        val current = state.currentSeatIndex
        val moves = orderMoves(engine.legalMoves(state, current))
        if (moves.isEmpty()) return evaluateBoard(state, maximizingSeat)

        // Limit branching factor slightly when many quiet steps exist so depth 3 completes reliably under 600ms.
        val capped = if (moves.size > 16) moves.take(16) else moves
        var alpha = alphaInit
        var beta = betaInit

        if (current == maximizingSeat) {
            var best = Int.MIN_VALUE / 2
            for (m in capped) {
                val res = engine.applyMove(state, current, m)
                val nextDepth = if (res.bonusTurn && depth == 1) 1 else depth - 1 // Capture-chain quiescence
                val score = alphaBeta(res.newState, nextDepth, alpha, beta, maximizingSeat, deadlineNs)
                if (score > best) best = score
                if (best > alpha) alpha = best
                if (beta <= alpha) break
            }
            return best
        } else {
            var best = Int.MAX_VALUE / 2
            for (m in capped) {
                val res = engine.applyMove(state, current, m)
                val nextDepth = if (res.bonusTurn && depth == 1) 1 else depth - 1
                val score = alphaBeta(res.newState, nextDepth, alpha, beta, maximizingSeat, deadlineNs)
                if (score < best) best = score
                if (best < beta) beta = best
                if (beta <= alpha) break
            }
            return best
        }
    }

    private fun orderMoves(moves: List<SholoGutiMove>): List<SholoGutiMove> =
        moves.sortedByDescending { move ->
            when (move) {
                is SholoGutiMove.Capture -> 100 + centerBonus[move.to]
                is SholoGutiMove.Step -> centerBonus[move.to]
                SholoGutiMove.EndChain -> -50
            }
        }

    private fun evaluateBoard(state: SholoGutiState, seatIndex: Int): Int {
        val opp = 1 - seatIndex
        var score = 0
        for (id in 0 until SholoTopology.NODE_COUNT) {
            val occ = state.board[id]
            if (occ == seatIndex) {
                score += 100 + centerBonus[id]
            } else if (occ == opp) {
                score -= 100 + centerBonus[id]
            }
        }
        // Penalize leaving beads immediately capturable by the opponent
        if (state.activeChainNodeId == null) {
            var oppThreats = 0
            var myThreats = 0
            for (id in 0 until SholoTopology.NODE_COUNT) {
                val occ = state.board[id]
                if (occ == opp) {
                    for (j in SholoTopology.jumpsFrom[id]) {
                        if (state.board[j.over] == seatIndex && state.board[j.to] == -1) {
                            oppThreats++
                        }
                    }
                } else if (occ == seatIndex) {
                    for (j in SholoTopology.jumpsFrom[id]) {
                        if (state.board[j.over] == opp && state.board[j.to] == -1) {
                            myThreats++
                        }
                    }
                }
            }
            score += myThreats * 22
            score -= oppThreats * 30
        }
        return score
    }
}
