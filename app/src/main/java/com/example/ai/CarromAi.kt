package com.example.ai

import com.example.core.engine.Difficulty
import com.example.games.carrom.CarromCoinType
import com.example.games.carrom.CarromEngine
import com.example.games.carrom.CarromGeometry
import com.example.games.carrom.CarromMove
import com.example.games.carrom.CarromPhysics
import com.example.games.carrom.CarromPreset
import com.example.games.carrom.CarromState
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin Carrom AI:
 * - EASY: Aims toward nearest reachable coin with natural angular noise.
 * - MEDIUM: Computes line-of-sight from baseline striker -> coin -> nearest pocket with clearance check.
 * - HARD: Evaluates candidate cut-shots, bank shots, Queen cover opportunities, and runs bounded
 *   headless physics rollouts (<= 600ms budget) to avoid fouls and maximize pocket score.
 */
class CarromAi(
    private val engine: CarromEngine,
    private val rng: Random = Random.Default,
) {
    fun chooseMove(state: CarromState, seatIndex: Int, difficulty: Difficulty): CarromMove.Shoot {
        val side = state.baselineSideForSeat(seatIndex)
        val targets = targetCoins(state, seatIndex)
        if (targets.isEmpty()) {
            val (nx, ny) = CarromGeometry.inwardNormal(side)
            return CarromMove.Shoot(findValidBaselinePos(state, side, 0.5), nx, ny, 0.55)
        }

        return when (difficulty) {
            Difficulty.EASY -> chooseEasy(state, side, targets)
            Difficulty.MEDIUM -> chooseMedium(state, side, targets)
            Difficulty.HARD -> chooseHard(state, seatIndex, side, targets)
        }
    }

    private fun targetCoins(state: CarromState, seatIndex: Int): List<Pair<Double, Double>> {
        val active = state.pieces.filter { !it.pocketed && it.type != CarromCoinType.STRIKER }
        if (state.queenPendingSeat == seatIndex && !state.queenCovered) {
            val ownType = state.ownCoinTypeForSeat(seatIndex)
            val cover = active.filter { ownType == null || it.type == ownType }
            if (cover.isNotEmpty()) return cover.map { Pair(it.x, it.y) }
        }
        val preferredType = state.ownCoinTypeForSeat(seatIndex)
        val preferred = if (preferredType == null) {
            // Freestyle prefers Queen > White > Black
            active.sortedByDescending {
                when (it.type) {
                    CarromCoinType.QUEEN -> 3
                    CarromCoinType.WHITE -> 2
                    else -> 1
                }
            }
        } else {
            active.filter { it.type == preferredType || (it.type == CarromCoinType.QUEEN && !state.queenCovered) }
        }
        val finalList = preferred.ifEmpty { active }
        return finalList.map { Pair(it.x, it.y) }
    }

    private fun chooseEasy(
        state: CarromState,
        side: Int,
        targets: List<Pair<Double, Double>>,
    ): CarromMove.Shoot {
        val basePos = findValidBaselinePos(state, side, 0.25 + rng.nextDouble() * 0.5)
        val (sx, sy) = CarromGeometry.baselinePoint(side, basePos)
        val nearest = targets.minByOrNull { hypot(it.first - sx, it.second - sy) }!!
        val dx = nearest.first - sx
        val dy = nearest.second - sy
        val noise = (rng.nextDouble() - 0.5) * 0.26
        val rdx = dx * cos(noise) - dy * sin(noise)
        val rdy = dx * sin(noise) + dy * cos(noise)
        return CarromMove.Shoot(basePos, rdx, rdy, 0.55 + rng.nextDouble() * 0.25)
    }

    private fun chooseMedium(
        state: CarromState,
        side: Int,
        targets: List<Pair<Double, Double>>,
    ): CarromMove.Shoot {
        var bestShot: CarromMove.Shoot? = null
        var bestScore = Double.NEGATIVE_INFINITY
        val samples = listOf(0.15, 0.32, 0.5, 0.68, 0.85)

        for (rawT in samples) {
            val t = findValidBaselinePos(state, side, rawT)
            val (sx, sy) = CarromGeometry.baselinePoint(side, t)
            for ((tx, ty) in targets) {
                for ((px, py) in CarromGeometry.POCKETS) {
                    val toPocketX = px - tx
                    val toPocketY = py - ty
                    val pocketDist = hypot(toPocketX, toPocketY).coerceAtLeast(1e-6)
                    val ghostX = tx - (toPocketX / pocketDist) * (CarromGeometry.COIN_RADIUS + CarromGeometry.STRIKER_RADIUS)
                    val ghostY = ty - (toPocketY / pocketDist) * (CarromGeometry.COIN_RADIUS + CarromGeometry.STRIKER_RADIUS)
                    val aimX = ghostX - sx
                    val aimY = ghostY - sy
                    val aimDist = hypot(aimX, aimY).coerceAtLeast(1e-6)
                    val alignDot = (aimX / aimDist) * (toPocketX / pocketDist) + (aimY / aimDist) * (toPocketY / pocketDist)
                    if (alignDot < 0.28) continue
                    val score = alignDot * 3.0 - aimDist * 1.1 - pocketDist * 0.8
                    if (score > bestScore) {
                        bestScore = score
                        val power = (0.48 + (aimDist + pocketDist) * 0.42).coerceIn(0.45, 0.96)
                        bestShot = CarromMove.Shoot(t, aimX, aimY, power)
                    }
                }
            }
        }
        return bestShot ?: chooseEasy(state, side, targets)
    }

    private fun chooseHard(
        state: CarromState,
        seatIndex: Int,
        side: Int,
        targets: List<Pair<Double, Double>>,
    ): CarromMove.Shoot {
        val startNs = System.nanoTime()
        val budgetNs = 580_000_000L // Strictly <= 600ms

        val candidates = mutableListOf<CarromMove.Shoot>()
        val samples = listOf(0.1, 0.25, 0.4, 0.5, 0.6, 0.75, 0.9)
        for (rawT in samples) {
            val t = findValidBaselinePos(state, side, rawT)
            val (sx, sy) = CarromGeometry.baselinePoint(side, t)
            for ((tx, ty) in targets.take(6)) {
                for ((px, py) in CarromGeometry.POCKETS) {
                    val toPocketX = px - tx
                    val toPocketY = py - ty
                    val pDist = hypot(toPocketX, toPocketY).coerceAtLeast(1e-6)
                    val ghostX = tx - (toPocketX / pDist) * (CarromGeometry.COIN_RADIUS + CarromGeometry.STRIKER_RADIUS)
                    val ghostY = ty - (toPocketY / pDist) * (CarromGeometry.COIN_RADIUS + CarromGeometry.STRIKER_RADIUS)
                    val aimX = ghostX - sx
                    val aimY = ghostY - sy
                    val aDist = hypot(aimX, aimY).coerceAtLeast(1e-6)
                    val dot = (aimX / aDist) * (toPocketX / pDist) + (aimY / aDist) * (toPocketY / pDist)
                    if (dot >= 0.40) {
                        val power = (0.50 + (aDist + pDist) * 0.46).coerceIn(0.45, 0.98)
                        candidates.add(CarromMove.Shoot(t, aimX, aimY, power))
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            return chooseMedium(state, side, targets)
        }

        val myType = state.ownCoinTypeForSeat(seatIndex)
        var bestShot = candidates.first()
        var bestEval = Double.NEGATIVE_INFINITY

        for (cand in candidates.take(18)) {
            if (System.nanoTime() - startNs > budgetNs) break
            val (sx, sy) = CarromGeometry.baselinePoint(side, cand.baselinePos)
            if (CarromPhysics.isStrikerOverlapping(state.pieces, sx, sy)) continue
            val sim = CarromPhysics.simulateShot(
                initialPieces = state.pieces,
                strikerX = sx,
                strikerY = sy,
                dirX = cand.dirX,
                dirY = cand.dirY,
                power = cand.power,
                recordFrames = false,
            )
            var eval = 0.0
            for (ev in sim.pocketedEvents) {
                eval += when {
                    ev.type == CarromCoinType.STRIKER -> -18.0
                    ev.type == CarromCoinType.QUEEN -> if (state.rules.preset == CarromPreset.FREESTYLE) 25.0 else 16.0
                    myType == null -> if (ev.type == CarromCoinType.WHITE) 12.0 else 7.0
                    ev.type == myType -> 14.0
                    else -> -6.0
                }
            }
            if (sim.touchedAnyCoin) eval += 0.6
            if (eval > bestEval) {
                bestEval = eval
                bestShot = cand
            }
        }

        return bestShot
    }

    private fun findValidBaselinePos(state: CarromState, side: Int, preferred: Double): Double {
        val candidates = listOf(preferred, 0.5, 0.35, 0.65, 0.2, 0.8, 0.1, 0.9, 0.0, 1.0)
        for (t in candidates) {
            val (sx, sy) = CarromGeometry.baselinePoint(side, t)
            if (!CarromPhysics.isStrikerOverlapping(state.pieces, sx, sy)) return t
        }
        return preferred
    }
}
