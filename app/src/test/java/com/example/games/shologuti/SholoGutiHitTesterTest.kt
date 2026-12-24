package com.example.games.shologuti

import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SholoGutiHitTesterTest {

    private val engine = SholoGutiEngine()
    private val metrics = SholoBoardMetrics.fromCanvas(width = 720f, height = 1100f)

    private fun seats() = listOf(
        PlayerSeat(0, "Player 1", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Computer", SeatKind.COMPUTER, colorIndex = 1),
    )

    @Test
    fun nodeHitTestMatchesExactVisualCenter() {
        val centerNode = SholoTopology.nodeIdAt(4, 2)!!
        val (nx, ny) = metrics.nodeCenter(centerNode)
        assertEquals(SholoHitResult.Node(centerNode), SholoGutiHitTester.hitTestNode(nx, ny, metrics))
    }

    @Test
    fun tappingOutsideBoardReturnsNone() {
        assertEquals(SholoHitResult.None, SholoGutiHitTester.hitTestNode(5f, 5f, metrics))
    }

    @Test
    fun tappingEnemyOrEmptyBlockedNodeRejectsCleanly() {
        val state = engine.initialState(seats(), RuleConfig(), seed = 1L)
        val enemyNode = SholoTopology.nodeIdAt(2, 2)!!
        assertEquals(
            SholoGutiHitTester.TapAction.Blocked,
            SholoGutiHitTester.resolveTap(enemyNode, null, state, engine),
        )

        // Back row bead (8,0) is blocked by adjacent allies at start -> cannot select.
        val blockedOwn = SholoTopology.nodeIdAt(8, 0)!!
        assertEquals(
            SholoGutiHitTester.TapAction.Blocked,
            SholoGutiHitTester.resolveTap(blockedOwn, null, state, engine),
        )

        // Front row bead (5,2) can step to empty (4,2).
        val movableOwn = SholoTopology.nodeIdAt(5, 2)!!
        val targetEmpty = SholoTopology.nodeIdAt(4, 2)!!
        val select = SholoGutiHitTester.resolveTap(movableOwn, null, state, engine)
        assertEquals(SholoGutiHitTester.TapAction.SelectNode(movableOwn), select)
        val exec = SholoGutiHitTester.resolveTap(targetEmpty, movableOwn, state, engine)
        assertTrue(exec is SholoGutiHitTester.TapAction.ExecuteMove)
        assertEquals(SholoGutiMove.Step(movableOwn, targetEmpty), (exec as SholoGutiHitTester.TapAction.ExecuteMove).move)
    }

    @Test
    fun allNodesStayWithinSafeBoundsAcrossScreenSizes() {
        val sizes = listOf(
            320f to 640f,
            360f to 780f,
            412f to 915f,
            720f to 1280f,
            1080f to 2400f,
            640f to 320f,
            800f to 420f,
            412f to 560f,
        )
        for ((w, h) in sizes) {
            val fit = SholoBoardMetrics.fromCanvas(width = w, height = h)
            assertTrue("boardVisualWidth must fit inside $w x $h", fit.boardVisualWidth <= w + 0.01f)
            assertTrue("boardVisualHeight must fit inside $w x $h", fit.boardVisualHeight <= h + 0.01f)
            assertTrue("hitRadius must not overlap adjacent nodes", fit.hitRadius <= fit.cellStep * 0.46f + 0.001f)

            val tightCard = SholoBoardMetrics.fromCanvas(
                width = fit.boardVisualWidth,
                height = fit.boardVisualHeight,
            )
            for (m in listOf(fit, tightCard)) {
                for (node in SholoTopology.nodes) {
                    val (x, y) = m.nodeCenter(node.id)
                    val margin = m.beadRadius * 1.3f
                    assertTrue("Left clip for node (${node.row},${node.col}) at ${w}x${h}: x=$x, margin=$margin", x - margin >= 0f)
                    assertTrue("Right clip for node (${node.row},${node.col}) at ${w}x${h}: x=$x, margin=$margin, bw=${m.width}", x + margin <= m.width)
                    assertTrue("Top clip for node (${node.row},${node.col}) at ${w}x${h}: y=$y, margin=$margin", y - margin >= 0f)
                    assertTrue("Bottom clip for node (${node.row},${node.col}) at ${w}x${h}: y=$y, margin=$margin, bh=${m.height}", y + margin <= m.height)
                }
            }
        }
    }

    @Test
    fun outerCornerAndEdgeNodesRoundTripHitTesting() {
        val targetCoords = listOf(
            0 to 0,
            0 to 4,
            8 to 0,
            8 to 4,
            2 to 0,
            6 to 4,
        )
        val sizes = listOf(320f to 640f, 360f to 780f, 412f to 915f, 1080f to 2400f, 640f to 320f)
        for ((w, h) in sizes) {
            for (rotate in listOf(false, true)) {
                val m = SholoBoardMetrics.fromCanvas(width = w, height = h, rotate180 = rotate)
                val tight = SholoBoardMetrics.fromCanvas(m.boardVisualWidth, m.boardVisualHeight, rotate180 = rotate)
                for (layout in listOf(m, tight)) {
                    for ((r, c) in targetCoords) {
                        val id = SholoTopology.nodeIdAt(r, c)!!
                        val (nx, ny) = layout.nodeCenter(id)
                        assertEquals(
                            "Expected tap on ($r,$c) center to map back at ${w}x${h} rotate=$rotate",
                            SholoHitResult.Node(id),
                            SholoGutiHitTester.hitTestNode(nx, ny, layout),
                        )
                    }
                }
            }
        }
    }
}
