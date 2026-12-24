package com.example.games.shologuti

import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SholoGutiTrailTest {

    private val engine = SholoGutiEngine()
    private val seats = listOf(
        PlayerSeat(0, "Alice", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Bob", SeatKind.COMPUTER, colorIndex = 1),
    )

    private fun emptyBoardState(): SholoGutiState {
        val base = engine.initialState(seats, RuleConfig(), seed = 1L)
        return base.copy(
            board = List(SholoTopology.NODE_COUNT) { -1 },
            capturesBySeat = listOf(0, 0),
            currentSeatIndex = 0,
            turnNumber = 1,
            activeChainNodeId = null,
            lastCaptureTrail = null,
        )
    }

    @Test
    fun singleAndMultiJumpCapturesRecordExactOrderedTrailAndClearOnNextStep() {
        // Find a valid 2-jump chain dynamically from the real Sholo Guti board graph
        var firstJump: SholoJump? = null
        var secondJump: SholoJump? = null
        outer@ for (from in 0 until SholoTopology.NODE_COUNT) {
            for (j1 in SholoTopology.jumpsFrom[from]) {
                for (j2 in SholoTopology.jumpsFrom[j1.to]) {
                    if (j2.over != j1.over && j2.to != from && j2.to != j1.over && j2.over != from) {
                        firstJump = j1
                        secondJump = j2
                        break@outer
                    }
                }
            }
        }
        assertNotNull("Board graph must contain a 2-jump chain", firstJump)
        assertNotNull("Board graph must contain a 2-jump chain", secondJump)
        val j1 = firstJump!!
        val j2 = secondJump!!

        // Place seat 0 jumper at j1.from, two opponent beads at j1.over & j2.over, and one spare opponent bead elsewhere
        val spareOpponentNode = (0 until SholoTopology.NODE_COUNT).first {
            it != j1.from && it != j1.over && it != j1.to && it != j2.over && it != j2.to &&
                SholoTopology.adjacency[it].any { n -> n != j1.from && n != j1.over && n != j1.to && n != j2.over && n != j2.to }
        }
        val spareStepTarget = SholoTopology.adjacency[spareOpponentNode].first {
            it != j1.from && it != j1.over && it != j1.to && it != j2.over && it != j2.to
        }

        val board = MutableList(SholoTopology.NODE_COUNT) { -1 }
        board[j1.from] = 0
        board[j1.over] = 1
        board[j2.over] = 1
        board[spareOpponentNode] = 1
        val startState = emptyBoardState().copy(board = board)

        // First jump
        val res1 = engine.applyMove(startState, 0, SholoGutiMove.Capture(j1.from, j1.over, j1.to))
        assertTrue(res1.accepted)
        val trail1 = res1.newState.lastCaptureTrail
        assertNotNull(trail1)
        assertEquals(j1.from, trail1!!.originNode)
        assertEquals(0, trail1.moverSeatIndex)
        assertEquals(listOf(CaptureSegment(j1.from, j1.over, j1.to)), trail1.segments)

        // Second jump in same chain accumulates ordered segment without reversing or losing origin
        val res2 = engine.applyMove(res1.newState, 0, SholoGutiMove.Capture(j1.to, j2.over, j2.to))
        assertTrue(res2.accepted)
        val trail2 = res2.newState.lastCaptureTrail
        assertNotNull(trail2)
        assertEquals(j1.from, trail2!!.originNode)
        assertEquals(0, trail2.moverSeatIndex)
        assertEquals(
            listOf(
                CaptureSegment(j1.from, j1.over, j1.to),
                CaptureSegment(j1.to, j2.over, j2.to),
            ),
            trail2.segments,
        )

        // Advance turn to opponent if still active chain, then make a non-capture step -> trail clears
        val afterTurn = if (res2.newState.currentSeatIndex == 0) {
            engine.applyMove(res2.newState, 0, SholoGutiMove.EndChain).newState
        } else {
            res2.newState
        }
        assertEquals(1, afterTurn.currentSeatIndex)
        val stepRes = engine.applyMove(afterTurn, 1, SholoGutiMove.Step(spareOpponentNode, spareStepTarget))
        assertTrue("Opponent non-capture step must succeed", stepRes.accepted)
        assertNull("Capture trail must clear on opponent's next non-capture step", stepRes.newState.lastCaptureTrail)
    }
}
