package com.example.games.carrom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarromHitTesterTest {

    @Test
    fun baselineClampingKeepsStrikerInsideEndpoints() {
        assertEquals(0.0, CarromHitTester.clampBaselinePos(side = 0, boardX = -0.5, boardY = 0.8), 1e-6)
        assertEquals(1.0, CarromHitTester.clampBaselinePos(side = 0, boardX = 1.5, boardY = 0.8), 1e-6)
        val mid = CarromHitTester.clampBaselinePos(side = 0, boardX = 0.5, boardY = 0.8)
        assertEquals(0.5, mid, 1e-6)

        // Top baseline (side 2) mirrors left-to-right for the opposite player
        assertEquals(0.0, CarromHitTester.clampBaselinePos(side = 2, boardX = 1.2, boardY = 0.2), 1e-6)
        assertEquals(1.0, CarromHitTester.clampBaselinePos(side = 2, boardX = -0.2, boardY = 0.2), 1e-6)
    }

    @Test
    fun overlapDetectionFlagsCoinBlockingBaseline() {
        val (sx, sy) = CarromGeometry.baselinePoint(0, 0.5)
        val blocking = listOf(
            CarromPiece(1, CarromCoinType.WHITE, sx + 0.01, sy),
            CarromPiece(CarromGeometry.STRIKER_ID, CarromCoinType.STRIKER, sx, sy),
        )
        assertTrue(CarromHitTester.isPlacementOverlapping(blocking, side = 0, baselinePos = 0.5))

        val clear = listOf(
            CarromPiece(1, CarromCoinType.WHITE, 0.5, 0.5),
            CarromPiece(CarromGeometry.STRIKER_ID, CarromCoinType.STRIKER, sx, sy),
        )
        assertFalse(CarromHitTester.isPlacementOverlapping(clear, side = 0, baselinePos = 0.5))
    }

    @Test
    fun pullBackInsideCancelRingCancelsWithoutFiring() {
        val aim = CarromHitTester.resolvePullBackAim(
            strikerX = 0.5,
            strikerY = 0.8,
            fingerX = 0.52,
            fingerY = 0.82,
        )
        assertTrue(aim.isCancelled)
        assertEquals(0.0, aim.power, 1e-6)
    }

    @Test
    fun pullBackAimDirectionIsOppositeDragVector() {
        val aim = CarromHitTester.resolvePullBackAim(
            strikerX = 0.5,
            strikerY = 0.8,
            fingerX = 0.5,
            fingerY = 0.98,
        )
        assertFalse(aim.isCancelled)
        assertEquals(0.0, aim.dirX, 1e-6)
        assertEquals(-1.0, aim.dirY, 1e-6)
        assertTrue(aim.power > 0.5 && aim.power <= 1.0)
    }

    @Test
    fun visualCanonicalRotationRoundTripsAcrossAllFourTurns() {
        val metrics = CarromBoardMetrics(boardLeft = 0f, boardTop = 0f, boardSize = 1000f)
        val cx = 0.27
        val cy = 0.73
        for (q in 0..3) {
            val (vx, vy) = metrics.canonicalToVisual(cx, cy, q)
            val (rx, ry) = metrics.visualToCanonical(vx, vy, q)
            assertEquals("q=$q x", cx, rx, 1e-6)
            assertEquals("q=$q y", cy, ry, 1e-6)
        }
    }
}
