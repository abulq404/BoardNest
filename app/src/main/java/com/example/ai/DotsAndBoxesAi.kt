package com.example.ai

import com.example.core.engine.Difficulty
import com.example.games.dots.DotsAndBoxesEngine
import com.example.games.dots.DotsEdgeMove
import com.example.games.dots.DotsState
import kotlin.random.Random

class DotsAndBoxesAi(
    private val engine: DotsAndBoxesEngine = DotsAndBoxesEngine(),
) : GameAi<DotsState, DotsEdgeMove> {

    override fun chooseMove(
        state: DotsState,
        seatIndex: Int,
        difficulty: Difficulty,
        seed: Long,
    ): DotsEdgeMove? {
        val legal = engine.legalMoves(state, seatIndex)
        if (legal.isEmpty()) return null
        val rng = Random(seed)

        return when (difficulty) {
            Difficulty.EASY -> chooseEasy(state, legal, rng)
            Difficulty.MEDIUM -> chooseMedium(state, legal, rng)
            Difficulty.HARD -> chooseHard(state, legal, rng)
        }
    }

    private fun chooseEasy(
        state: DotsState,
        legal: List<DotsEdgeMove>,
        rng: Random,
    ): DotsEdgeMove {
        val capturing = legal.filter { boxesCompletedBy(state, it) > 0 }
        if (capturing.isNotEmpty() && rng.nextFloat() < 0.5f) {
            return capturing[rng.nextInt(capturing.size)]
        }
        return legal[rng.nextInt(legal.size)]
    }

    private fun chooseMedium(
        state: DotsState,
        legal: List<DotsEdgeMove>,
        rng: Random,
    ): DotsEdgeMove {
        val capturing = legal.filter { boxesCompletedBy(state, it) > 0 }
        if (capturing.isNotEmpty()) {
            return capturing.maxByOrNull { boxesCompletedBy(state, it) }!!
        }
        val safe = legal.filter { createsThirdSideCount(state, it) == 0 }
        if (safe.isNotEmpty()) {
            return safe[rng.nextInt(safe.size)]
        }
        return legal.minByOrNull { immediateChainConceded(state, it) } ?: legal.first()
    }

    private fun chooseHard(
        state: DotsState,
        legal: List<DotsEdgeMove>,
        rng: Random,
    ): DotsEdgeMove {
        val capturing = legal.filter { boxesCompletedBy(state, it) > 0 }
        val safe = legal.filter { boxesCompletedBy(state, it) == 0 && createsThirdSideCount(state, it) == 0 }

        if (capturing.isNotEmpty()) {
            // Double-cross sacrifice logic (best in 2-player endgames when no safe moves remain).
            if (state.seats.size == 2 && safe.isEmpty()) {
                val bestCap = capturing.maxByOrNull { boxesCompletedBy(state, it) }!!
                val remainingCapturable = countImmediateCapturableChain(state, bestCap)
                if (remainingCapturable == 2) {
                    val doubleCross = findDoubleCrossSacrifice(state, capturing)
                    if (doubleCross != null) {
                        val afterCap = engine.applyMove(state, state.currentSeatIndex, bestCap).newState
                        val nextChains = measureRemainingSafeAndChains(afterCap)
                        val longestOtherChain = nextChains.maxOrNull() ?: 0
                        if (longestOtherChain >= 4) {
                            return doubleCross
                        }
                    }
                }
            }
            return capturing.maxByOrNull { boxesCompletedBy(state, it) }!!
        }

        if (safe.isNotEmpty()) {
            // Prefer safe moves that keep opponent options tight (avoid creating 2-sided hubs unnecessarily).
            return safe.shuffled(rng).minByOrNull { move ->
                state.adjacentBoxes(move).sumOf { (br, bc) ->
                    if (state.boxSidesClaimed(br, bc) == 1) 1 else 0
                }
            } ?: safe.first()
        }

        // No safe moves and no captures: concede the shortest chain!
        return legal.shuffled(rng).minByOrNull { immediateChainConceded(state, it) } ?: legal.first()
    }

    private fun boxesCompletedBy(state: DotsState, move: DotsEdgeMove): Int =
        state.adjacentBoxes(move).count { (br, bc) ->
            state.boxOwners[state.boxIndex(br, bc)] < 0 && state.boxSidesClaimed(br, bc) == 3
        }

    private fun createsThirdSideCount(state: DotsState, move: DotsEdgeMove): Int =
        state.adjacentBoxes(move).count { (br, bc) ->
            state.boxOwners[state.boxIndex(br, bc)] < 0 && state.boxSidesClaimed(br, bc) == 2
        }

    private fun immediateChainConceded(state: DotsState, move: DotsEdgeMove): Int {
        val after = engine.applyMove(state, state.currentSeatIndex, move).newState
        val opponent = after.currentSeatIndex
        val sim = simulateGreedyCapture(after, opponent)
        return sim.second
    }

    private fun countImmediateCapturableChain(state: DotsState, firstCapture: DotsEdgeMove): Int {
        var cur = engine.applyMove(state, state.currentSeatIndex, firstCapture).newState
        var total = cur.lastClaimedBoxes.size
        while (cur.currentSeatIndex == state.currentSeatIndex) {
            val nextCap = engine.legalMoves(cur, cur.currentSeatIndex)
                .firstOrNull { boxesCompletedBy(cur, it) > 0 } ?: break
            cur = engine.applyMove(cur, cur.currentSeatIndex, nextCap).newState
            total += cur.lastClaimedBoxes.size
        }
        return total
    }

    private fun findDoubleCrossSacrifice(
        state: DotsState,
        capturing: List<DotsEdgeMove>,
    ): DotsEdgeMove? {
        // When a 2-box chain has 2 capturable ends, look for a non-capturing edge inside the same pair
        // that leaves both boxes open for the opponent to take while giving us the turn back.
        val targetBoxPairs = capturing.flatMap { state.adjacentBoxes(it) }
            .filter { (br, bc) -> state.boxSidesClaimed(br, bc) == 3 }
            .toSet()
        return engine.legalMoves(state, state.currentSeatIndex).firstOrNull { move ->
            boxesCompletedBy(state, move) == 0 &&
                state.adjacentBoxes(move).count { it in targetBoxPairs } == 1 &&
                state.adjacentBoxes(move).count { (br, bc) -> state.boxSidesClaimed(br, bc) == 2 } == 1
        }
    }

    private fun measureRemainingSafeAndChains(state: DotsState): List<Int> {
        val remaining = engine.legalMoves(state, state.currentSeatIndex)
        val nonCap = remaining.filter { boxesCompletedBy(state, it) == 0 }
        return nonCap.map { move -> immediateChainConceded(state, move) }
    }

    private fun simulateGreedyCapture(state: DotsState, seat: Int): Pair<DotsState, Int> {
        var cur = state
        var gained = 0
        var guard = 0
        while (cur.currentSeatIndex == seat && guard < 100) {
            guard++
            val cap = engine.legalMoves(cur, seat)
                .maxByOrNull { boxesCompletedBy(cur, it) }
                ?.takeIf { boxesCompletedBy(cur, it) > 0 } ?: break
            cur = engine.applyMove(cur, seat, cap).newState
            gained += cur.lastClaimedBoxes.size
        }
        return cur to gained
    }
}
