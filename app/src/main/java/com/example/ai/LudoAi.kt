package com.example.ai

import com.example.core.engine.Difficulty
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoMove
import com.example.games.ludo.LudoState
import kotlin.random.Random

class LudoAi(
    private val engine: LudoEngine = LudoEngine(),
) : GameAi<LudoState, LudoMove> {

    override fun chooseMove(
        state: LudoState,
        seatIndex: Int,
        difficulty: Difficulty,
        seed: Long,
    ): LudoMove? {
        val legal = engine.legalMoves(state, seatIndex)
        if (legal.isEmpty()) return null
        if (legal.size == 1) return legal.first()
        val tokenMoves = legal.filterIsInstance<LudoMove.MoveToken>()
        if (tokenMoves.isEmpty()) return legal.first()

        val rng = Random(seed)
        return when (difficulty) {
            Difficulty.EASY -> tokenMoves[rng.nextInt(tokenMoves.size)]
            Difficulty.MEDIUM -> tokenMoves.maxByOrNull { scoreMedium(state, seatIndex, it.tokenIndex) }
            Difficulty.HARD -> tokenMoves.maxByOrNull { scoreHard(state, seatIndex, it.tokenIndex) }
        }
    }

    private fun scoreMedium(state: LudoState, seatIndex: Int, tokenIdx: Int): Double {
        val roll = state.currentRoll ?: return 0.0
        val oldP = state.tokenProgress[seatIndex][tokenIdx]
        val newP = if (oldP < 0) 0 else oldP + roll
        var score = newP * 0.6

        if (oldP < 0) score += 35.0
        if (newP == LudoState.HOME_PROGRESS) score += 100.0
        if (newP in 51..55) score += 45.0
        if (newP in 0..50) {
            val dest = state.outerTrackIndex(seatIndex, newP)
            if (dest in LudoState.SAFE_STAR_INDICES) score += 28.0
            if (capturesLoneEnemy(state, seatIndex, dest)) score += 90.0
        }
        return score
    }

    private fun scoreHard(state: LudoState, seatIndex: Int, tokenIdx: Int): Double {
        val roll = state.currentRoll ?: return 0.0
        val oldP = state.tokenProgress[seatIndex][tokenIdx]
        val newP = if (oldP < 0) 0 else oldP + roll
        var score = scoreMedium(state, seatIndex, tokenIdx)

        // Evaluate 1-to-6 capture threat probability from behind before and after moving.
        if (oldP in 0..50) {
            val oldThreat = captureThreatCount(state, seatIndex, state.outerTrackIndex(seatIndex, oldP))
            score += oldThreat * 16.0 // Strong bonus for escaping danger!
        }
        if (newP in 0..50) {
            val dest = state.outerTrackIndex(seatIndex, newP)
            val newThreat = captureThreatCount(state, seatIndex, dest)
            score -= newThreat * 18.0

            // Reward building a safe pair blockade if enabled.
            if (state.rules.blockadeEnabled && dest !in LudoState.SAFE_STAR_INDICES) {
                val alliesHere = state.tokenProgress[seatIndex].count { p ->
                    p in 0..50 && state.outerTrackIndex(seatIndex, p) == dest
                }
                if (alliesHere == 1) score += 26.0
            }
        }
        // Slight penalty for splitting a safe blockade unless capturing or finishing.
        if (oldP in 0..50 && state.rules.blockadeEnabled) {
            val oldTrack = state.outerTrackIndex(seatIndex, oldP)
            if (oldTrack !in LudoState.SAFE_STAR_INDICES &&
                state.tokenProgress[seatIndex].count { it in 0..50 && state.outerTrackIndex(seatIndex, it) == oldTrack } >= 2
            ) {
                score -= 10.0
            }
        }
        return score
    }

    private fun capturesLoneEnemy(state: LudoState, seatIndex: Int, trackIdx: Int): Boolean {
        if (trackIdx in LudoState.SAFE_STAR_INDICES) return false
        for (other in state.seats.indices) {
            if (other == seatIndex) continue
            val count = state.tokenProgress[other].count { p ->
                p in 0..50 && state.outerTrackIndex(other, p) == trackIdx
            }
            if (count == 1) return true
        }
        return false
    }

    private fun captureThreatCount(state: LudoState, seatIndex: Int, trackIdx: Int): Int {
        if (trackIdx in LudoState.SAFE_STAR_INDICES) return 0
        var threats = 0
        for (other in state.seats.indices) {
            if (other == seatIndex) continue
            for (p in state.tokenProgress[other]) {
                if (p !in 0..50) continue
                val otherTrack = state.outerTrackIndex(other, p)
                val distBehind = (trackIdx - otherTrack + LudoState.TRACK_LENGTH) % LudoState.TRACK_LENGTH
                if (distBehind in 1..6) threats++
            }
        }
        return threats
    }
}
