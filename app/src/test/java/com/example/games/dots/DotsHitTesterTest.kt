package com.example.games.dots

import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DotsHitTesterTest {

    private val engine = DotsAndBoxesEngine()

    private fun freshState(gridSize: Int): DotsState = engine.initialState(
        seats = listOf(
            PlayerSeat(0, "You", SeatKind.HUMAN, colorIndex = 1),
            PlayerSeat(1, "Rafi", SeatKind.COMPUTER, colorIndex = 0),
        ),
        rules = RuleConfig(dotsGridSize = gridSize),
        seed = 1L,
    )

    private fun metricsFor(gridSize: Int, canvasSize: Float = 1000f): BoardLayoutMetrics =
        BoardLayoutMetrics.fromCanvas(width = canvasSize, height = canvasSize, gridSize = gridSize)

    @Test
    fun horizontalDragSlightlyTiltedDownwardStrictlyPicksHorizontalEdge() {
        val state = freshState(5)
        val metrics = metricsFor(5)
        val target = DotsEdgeMove(EdgeOrientation.HORIZONTAL, row = 1, col = 2)
        val (a, b) = metrics.edgeEndpoints(target)

        // Start near left half of edge, drag right with a gentle downward tilt (ratio > 1.35).
        val start = BoardPoint(a.x + metrics.cellSpacing * 0.15f, a.y - 4f)
        val current = BoardPoint(b.x - metrics.cellSpacing * 0.15f, a.y + metrics.cellSpacing * 0.18f)

        val result = DotsHitTester.hitTest(start, current, metrics, state)
        assertTrue("Expected ValidEdge but got $result", result is HitTestResult.ValidEdge)
        val picked = (result as HitTestResult.ValidEdge).edge
        assertEquals(EdgeOrientation.HORIZONTAL, picked.orientation)
        assertEquals(target, picked)
    }

    @Test
    fun stronglyDiagonalDragReturnsNullWithoutGuessing() {
        val state = freshState(5)
        val metrics = metricsFor(5)
        val a = metrics.dotPoint(1, 1)

        // Pure 45-degree diagonal drag exceeding lock threshold.
        val start = BoardPoint(a.x + 10f, a.y + 10f)
        val current = BoardPoint(
            x = start.x + metrics.cellSpacing * 0.45f,
            y = start.y + metrics.cellSpacing * 0.45f,
        )

        val result = DotsHitTester.hitTest(start, current, metrics, state)
        assertEquals(HitTestResult.None, result)
        assertNull(DotsHitTester.findValidEdge(start, current, metrics, state))
    }

    @Test
    fun tappingAlreadyClaimedTopEdgeReturnsBlockedAndNeverSnapsToThirdEdge() {
        val claimedTop = DotsEdgeMove(EdgeOrientation.HORIZONTAL, row = 0, col = 0)
        val claimedLeft = DotsEdgeMove(EdgeOrientation.VERTICAL, row = 0, col = 0)
        var state = freshState(4)
        state = engine.applyMove(state, 0, claimedTop).newState
        state = engine.applyMove(state, 1, claimedLeft).newState

        val metrics = metricsFor(4)
        val midTop = metrics.edgeMidpoint(claimedTop)
        // Tap slightly below the already-claimed top edge (closer to top edge than to any unclaimed edge).
        val tapPoint = BoardPoint(midTop.x, midTop.y + metrics.cellSpacing * 0.08f)

        val result = DotsHitTester.hitTest(tapPoint, tapPoint, metrics, state)
        assertTrue("Expected BlockedClaimedEdge but got $result", result is HitTestResult.BlockedClaimedEdge)
        assertEquals(claimedTop, (result as HitTestResult.BlockedClaimedEdge).edge)
        assertNull(DotsHitTester.findValidEdge(tapPoint, tapPoint, metrics, state))
    }

    @Test
    fun tappingInsideDotCornerDeadzoneReturnsNull() {
        val state = freshState(5)
        val metrics = metricsFor(5)
        val dot = metrics.dotPoint(2, 2)

        // Exact dot tap
        assertEquals(HitTestResult.None, DotsHitTester.hitTest(dot, dot, metrics, state))

        // Slightly offset along horizontal edge but still inside t < 0.14 deadzone
        val nearCorner = BoardPoint(dot.x + metrics.cellSpacing * 0.08f, dot.y + 2f)
        assertEquals(HitTestResult.None, DotsHitTester.hitTest(nearCorner, nearCorner, metrics, state))
    }

    @Test
    fun releasingOutsidePreviewEdgeCancelsMove() {
        val state = freshState(5)
        val metrics = metricsFor(5)
        val edge = DotsEdgeMove(EdgeOrientation.HORIZONTAL, row = 2, col = 1)
        val mid = metrics.edgeMidpoint(edge)

        val previewHit = DotsHitTester.findValidEdge(mid, mid, metrics, state)
        assertEquals(edge, previewHit)

        // Slide pointer into center of the box (far from edge corridor) before release.
        val boxCenter = BoardPoint(mid.x, mid.y + metrics.cellSpacing * 0.5f)
        val releaseHit = DotsHitTester.findValidEdge(mid, boxCenter, metrics, state)
        assertNotEquals(previewHit, releaseHit)
        assertNull(releaseHit)
    }

    @Test
    fun validCenteredTapsOnUnclaimedHorizontalAndVerticalEdgesReturnExactEdge() {
        val state = freshState(5)
        val metrics = metricsFor(5)

        val hEdge = DotsEdgeMove(EdgeOrientation.HORIZONTAL, row = 3, col = 2)
        val hMid = metrics.edgeMidpoint(hEdge)
        assertEquals(HitTestResult.ValidEdge(hEdge), DotsHitTester.hitTest(hMid, hMid, metrics, state))

        val vEdge = DotsEdgeMove(EdgeOrientation.VERTICAL, row = 2, col = 4)
        val vMid = metrics.edgeMidpoint(vEdge)
        assertEquals(HitTestResult.ValidEdge(vEdge), DotsHitTester.hitTest(vMid, vMid, metrics, state))
    }

    @Test
    fun coordinateConsistencyAcross4x4_5x5_and_6x6Boards() {
        listOf(4, 5, 6).forEach { gridSize ->
            val state = freshState(gridSize)
            val metrics = metricsFor(gridSize, canvasSize = 960f)

            for (r in 0..gridSize) {
                for (c in 0 until gridSize) {
                    val hEdge = DotsEdgeMove(EdgeOrientation.HORIZONTAL, r, c)
                    val hMid = metrics.edgeMidpoint(hEdge)
                    assertEquals(
                        "Mismatch on ${gridSize}x${gridSize} $hEdge",
                        HitTestResult.ValidEdge(hEdge),
                        DotsHitTester.hitTest(hMid, hMid, metrics, state),
                    )
                }
            }

            for (r in 0 until gridSize) {
                for (c in 0..gridSize) {
                    val vEdge = DotsEdgeMove(EdgeOrientation.VERTICAL, r, c)
                    val vMid = metrics.edgeMidpoint(vEdge)
                    assertEquals(
                        "Mismatch on ${gridSize}x${gridSize} $vEdge",
                        HitTestResult.ValidEdge(vEdge),
                        DotsHitTester.hitTest(vMid, vMid, metrics, state),
                    )
                }
            }
        }
    }
}
