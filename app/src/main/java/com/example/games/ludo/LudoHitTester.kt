package com.example.games.ludo

import kotlin.math.hypot
import kotlin.math.min

/**
 * Shared single-source-of-truth geometry for the 15x15 Ludo board.
 * Used identically by Canvas drawing and touch hit-testing.
 */
data class LudoBoardMetrics(
    val width: Float,
    val height: Float,
    val originX: Float,
    val originY: Float,
    val boardSize: Float,
    val cellSize: Float,
    val rotationStepsCW: Int = 0,
) {
    fun cellCenter(row: Float, col: Float): Pair<Float, Float> {
        val (rr, rc) = LudoState.rotateBoardPointCW(row + 0.5f, col + 0.5f, rotationStepsCW)
        return (originX + rc * cellSize) to (originY + rr * cellSize)
    }

    fun tokenVisualCenter(state: LudoState, seatIndex: Int, tokenIndex: Int): Pair<Float, Float> {
        val corner = state.seatCorners[seatIndex]
        val p = state.tokenProgress[seatIndex][tokenIndex]
        return when {
            p < 0 -> {
                val (r, c) = LudoState.YARD_SLOTS[corner]!![tokenIndex]
                val (rr, rc) = LudoState.rotateBoardPointCW(r + 0.5f, c + 0.5f, rotationStepsCW)
                (originX + rc * cellSize) to (originY + rr * cellSize)
            }
            p == LudoState.HOME_PROGRESS -> {
                val (r, c) = LudoState.HOME_CENTER_SLOTS[corner]!![tokenIndex]
                val (rr, rc) = LudoState.rotateBoardPointCW(r, c, rotationStepsCW)
                (originX + rc * cellSize) to (originY + rr * cellSize)
            }
            else -> {
                val coord = LudoState.coordinateForProgress(corner, tokenIndex, p)
                cellCenter(coord.row.toFloat(), coord.col.toFloat())
            }
        }
    }

    companion object {
        fun fromCanvas(
            width: Float,
            height: Float,
            paddingFraction: Float = 0.02f,
            rotationStepsCW: Int = 0,
        ): LudoBoardMetrics {
            val minSide = min(width, height)
            val pad = minSide * paddingFraction
            val boardSize = (minSide - pad * 2f).coerceAtLeast(15f)
            val cellSize = boardSize / 15f
            return LudoBoardMetrics(
                width = width,
                height = height,
                originX = (width - boardSize) * 0.5f,
                originY = (height - boardSize) * 0.5f,
                boardSize = boardSize,
                cellSize = cellSize,
                rotationStepsCW = rotationStepsCW.mod(4),
            )
        }
    }
}

sealed interface LudoHitResult {
    data class ValidToken(val tokenIndex: Int) : LudoHitResult
    data object BlockedToken : LudoHitResult
    data object None : LudoHitResult
}

/**
 * Strict pure-Kotlin hit-tester for Ludo tokens.
 * Never falls back or redirects a tap from an unmovable/enemy token to another token.
 */
object LudoHitTester {
    fun hitTestToken(
        x: Float,
        y: Float,
        metrics: LudoBoardMetrics,
        state: LudoState,
        seatIndex: Int,
        engine: LudoEngine = LudoEngine(),
    ): LudoHitResult {
        val roll = state.currentRoll ?: return LudoHitResult.None
        if (seatIndex != state.currentSeatIndex) return LudoHitResult.None

        val maxHitRadius = metrics.cellSize * 0.85f
        var bestSeat = -1
        var bestToken = -1
        var bestDist = maxHitRadius

        // Check ALL active players' tokens first (so tapping an enemy token never snaps to ours).
        for (sIdx in state.seats.indices) {
            for (tIdx in 0 until LudoState.TOKENS_PER_SEAT) {
                val (tx, ty) = metrics.tokenVisualCenter(state, sIdx, tIdx)
                val d = hypot(x - tx, y - ty)
                val movablePriorityBias = if (sIdx == seatIndex && engine.canMoveToken(state, seatIndex, tIdx, roll)) {
                    -0.02f * metrics.cellSize // Break exact-stack ties in favor of current player's movable token
                } else {
                    0f
                }
                val score = d + movablePriorityBias
                if (d <= maxHitRadius && score < bestDist) {
                    bestDist = score
                    bestSeat = sIdx
                    bestToken = tIdx
                }
            }
        }

        if (bestSeat < 0) return LudoHitResult.None
        if (bestSeat != seatIndex) return LudoHitResult.BlockedToken
        return if (engine.canMoveToken(state, seatIndex, bestToken, roll)) {
            LudoHitResult.ValidToken(bestToken)
        } else {
            LudoHitResult.BlockedToken
        }
    }
}
