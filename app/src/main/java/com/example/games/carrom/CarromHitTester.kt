package com.example.games.carrom

import kotlin.math.hypot

/**
 * Shared board geometry & hit-testing contract for Carrom.
 * Used identically by CarromScreen Compose canvas AND CarromHitTesterTest.
 */
data class CarromBoardMetrics(
    val boardLeft: Float,
    val boardTop: Float,
    val boardSize: Float,
) {
    fun toPxX(normX: Double): Float = boardLeft + (normX * boardSize).toFloat()
    fun toPxY(normY: Double): Float = boardTop + (normY * boardSize).toFloat()
    fun toNormX(pxX: Float): Double = ((pxX - boardLeft) / boardSize).toDouble()
    fun toNormY(pxY: Float): Double = ((pxY - boardTop) / boardSize).toDouble()

    /** Transforms visual (rotated) normalized coordinates back into canonical board coordinates. */
    fun visualToCanonical(normX: Double, normY: Double, rotationQuarterTurns: Int): Pair<Double, Double> {
        return when (rotationQuarterTurns.mod(4)) {
            0 -> Pair(normX, normY)
            1 -> Pair(normY, 1.0 - normX) // visual was rotated +90 deg CW
            2 -> Pair(1.0 - normX, 1.0 - normY)
            else -> Pair(1.0 - normY, normX)
        }
    }

    /** Transforms canonical board coordinates into visual (rotated) normalized coordinates. */
    fun canonicalToVisual(normX: Double, normY: Double, rotationQuarterTurns: Int): Pair<Double, Double> {
        return when (rotationQuarterTurns.mod(4)) {
            0 -> Pair(normX, normY)
            1 -> Pair(1.0 - normY, normX)
            2 -> Pair(1.0 - normX, 1.0 - normY)
            else -> Pair(normY, 1.0 - normX)
        }
    }
}

data class CarromAimResult(
    val dirX: Double,
    val dirY: Double,
    val power: Double,
    val isCancelled: Boolean,
)

object CarromHitTester {
    /** Normalized cancel ring radius around the striker center. */
    const val CANCEL_RING_NORM = 0.055

    /** Maximum pull-back distance corresponding to power = 1.0. */
    const val MAX_PULL_NORM = 0.24

    /**
     * Clamps a baseline pointer position into valid normalized [0.0..1.0] along the shooter's baseline.
     */
    fun clampBaselinePos(side: Int, boardX: Double, boardY: Double): Double =
        CarromGeometry.projectOntoBaseline(side, boardX, boardY)

    /**
     * Checks whether the striker overlaps any active coin at the given normalized baseline position.
     */
    fun isPlacementOverlapping(pieces: List<CarromPiece>, side: Int, baselinePos: Double): Boolean {
        val (sx, sy) = CarromGeometry.baselinePoint(side, baselinePos)
        return CarromPhysics.isStrikerOverlapping(pieces, sx, sy)
    }

    /**
     * Resolves a pull-back drag from the striker center (sx, sy) to the finger position (fx, fy).
     * Aim direction is strictly OPPOSITE the pull-back vector (slingshot feel).
     * Releasing inside CANCEL_RING_NORM cancels cleanly without firing.
     */
    fun resolvePullBackAim(
        strikerX: Double,
        strikerY: Double,
        fingerX: Double,
        fingerY: Double,
    ): CarromAimResult {
        val pullX = fingerX - strikerX
        val pullY = fingerY - strikerY
        val dist = hypot(pullX, pullY)
        if (dist <= CANCEL_RING_NORM) {
            return CarromAimResult(0.0, 0.0, 0.0, isCancelled = true)
        }
        val power = ((dist - CANCEL_RING_NORM) / (MAX_PULL_NORM - CANCEL_RING_NORM)).coerceIn(0.05, 1.0)
        // Shoot opposite the pull vector
        return CarromAimResult(
            dirX = -pullX / dist,
            dirY = -pullY / dist,
            power = power,
            isCancelled = false,
        )
    }

    /**
     * Checks whether a pointer tap hits near the striker disk on the shooter's baseline.
     */
    fun isTouchingStriker(
        touchNormX: Double,
        touchNormY: Double,
        strikerX: Double,
        strikerY: Double,
        hitRadiusNorm: Double = 0.075,
    ): Boolean = hypot(touchNormX - strikerX, touchNormY - strikerY) <= hitRadiusNorm
}
