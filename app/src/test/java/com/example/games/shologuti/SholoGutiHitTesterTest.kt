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
}
