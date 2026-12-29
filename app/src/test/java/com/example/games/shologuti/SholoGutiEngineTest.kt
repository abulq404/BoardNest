package com.example.games.shologuti

import com.example.ai.SholoGutiAi
import com.example.core.engine.Difficulty
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SholoGutiEngineTest {

    private val engine = SholoGutiEngine()

    private fun seats() = listOf(
        PlayerSeat(0, "Player 1", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Computer", SeatKind.COMPUTER, colorIndex = 1),
    )

    @Test
    fun topologyHasExact37NodesAndExactDegrees() {
        assertEquals(37, SholoTopology.nodes.size)
        assertEquals(37, SholoTopology.adjacency.size)

        // Center (4,2) has 8 neighbours
        val center = SholoTopology.nodeIdAt(4, 2)!!
        assertEquals(8, SholoTopology.adjacency[center].size)

        // Outer triangle corners have exactly 2 neighbours each
        listOf(0 to 0, 0 to 4, 8 to 0, 8 to 4).forEach { (r, c) ->
            val id = SholoTopology.nodeIdAt(r, c)!!
            assertEquals("Corner ($r,$c) degree", 2, SholoTopology.adjacency[id].size)
        }

        // Exactly 7 nodes have 8 neighbours: (2,2), (3,1), (3,3), (4,2), (5,1), (5,3), (6,2)
        val eightDegreeNodes = SholoTopology.nodes.filter { SholoTopology.adjacency[it.id].size == 8 }
        assertEquals(7, eightDegreeNodes.size)

        // Initial board has 16 beads each + 5 empty middle points
        val init = SholoTopology.initialBoard()
        assertEquals(16, init.count { it == 0 })
        assertEquals(16, init.count { it == 1 })
        assertEquals(5, init.count { it == -1 })
    }

    @Test
    fun triangleCornerCaptureIsCollinearAndRejectsBentJumps() {
        // (0,0) -> over (0,2) -> land (0,4) must be valid
        val a = SholoTopology.nodeIdAt(0, 0)!!
        val over = SholoTopology.nodeIdAt(0, 2)!!
        val land = SholoTopology.nodeIdAt(0, 4)!!
        assertTrue(SholoTopology.jumpsFrom[a].any { it.over == over && it.to == land })

        // (0,0) -> over (1,1) -> land (2,2) must be valid
        val b = SholoTopology.nodeIdAt(1, 1)!!
        val c = SholoTopology.nodeIdAt(2, 2)!!
        assertTrue(SholoTopology.jumpsFrom[a].any { it.over == b && it.to == c })

        // Bent jump (0,0) -> (1,1) -> (1,2) must NOT exist
        val bent = SholoTopology.nodeIdAt(1, 2)!!
        assertTrue(SholoTopology.jumpsFrom[a].none { it.over == b && it.to == bent })
    }

    @Test
    fun multiJumpChainAllowsChangingDirectionAndOptionalEndChain() {
        val board = MutableList(SholoTopology.NODE_COUNT) { -1 }
        val start = SholoTopology.nodeIdAt(4, 2)!!
        val enemy1 = SholoTopology.nodeIdAt(3, 2)!!
        val mid = SholoTopology.nodeIdAt(2, 2)!!
        val enemy2 = SholoTopology.nodeIdAt(2, 3)!!
        val end = SholoTopology.nodeIdAt(2, 4)!!
        val extraEnemy = SholoTopology.nodeIdAt(6, 4)!!

        board[start] = 0
        board[enemy1] = 1
        board[enemy2] = 1
        board[extraEnemy] = 1

        val state = engine.initialState(seats(), RuleConfig(flags = mapOf(SholoGutiRules.FLAG_FORCED_CAPTURE to false)), seed = 1L).copy(
            board = board,
        )
        val res1 = engine.applyMove(state, 0, SholoGutiMove.Capture(start, enemy1, mid))
        assertTrue(res1.accepted)
        assertTrue(res1.bonusTurn)
        assertEquals(mid, res1.newState.activeChainNodeId)
        assertEquals(0, res1.newState.currentSeatIndex)

        // Optional mode allows either continuing jump (different direction!) OR EndChain
        val legalChain = engine.legalMoves(res1.newState, 0)
        assertTrue(SholoGutiMove.Capture(mid, enemy2, end) in legalChain)
        assertTrue(SholoGutiMove.EndChain in legalChain)

        // Complete the second jump changing direction from UP to RIGHT
        val res2 = engine.applyMove(res1.newState, 0, SholoGutiMove.Capture(mid, enemy2, end))
        assertTrue(res2.accepted)
        assertEquals(2, res2.newState.capturesBySeat[0])
        assertNull(res2.newState.activeChainNodeId)
        assertEquals(1, res2.newState.currentSeatIndex)
    }

    @Test
    fun forcedCaptureDisallowsStepsAndEndChainMidSequence() {
        val board = MutableList(SholoTopology.NODE_COUNT) { -1 }
        val start = SholoTopology.nodeIdAt(4, 2)!!
        val enemy1 = SholoTopology.nodeIdAt(3, 2)!!
        val mid = SholoTopology.nodeIdAt(2, 2)!!
        val enemy2 = SholoTopology.nodeIdAt(2, 3)!!
        val extra = SholoTopology.nodeIdAt(6, 4)!!
        board[start] = 0
        board[enemy1] = 1
        board[enemy2] = 1
        board[extra] = 1

        val state = engine.initialState(seats(), RuleConfig(flags = mapOf(SholoGutiRules.FLAG_FORCED_CAPTURE to true)), seed = 1L).copy(
            board = board,
        )
        val legal = engine.legalMoves(state, 0)
        assertTrue(legal.all { it is SholoGutiMove.Capture })

        val afterFirst = engine.applyMove(state, 0, SholoGutiMove.Capture(start, enemy1, mid)).newState
        val chainLegal = engine.legalMoves(afterFirst, 0)
        assertTrue(chainLegal.none { it is SholoGutiMove.EndChain })
    }

    @Test
    fun blockadeWinAndQuickRace8And100PlyDraw() {
        // 100 quiet plies => draw
        val base = engine.initialState(seats(), RuleConfig(), seed = 1L)
        val drawState = base.copy(quietPlies = 100)
        val drawOutcome = engine.isTerminal(drawState)
        assertNotNull(drawOutcome)
        assertTrue(drawOutcome!!.isDraw)

        // Quick race 8 captures => instant win
        val quickBase = engine.initialState(seats(), RuleConfig(flags = mapOf(SholoGutiRules.FLAG_QUICK_RACE_8 to true)), seed = 1L)
        val wonQuick = quickBase.copy(capturesBySeat = listOf(8, 2))
        assertEquals(listOf(0), engine.isTerminal(wonQuick)?.winnerSeats)

        // Blockade win: seat 1 trapped completely
        val trapped = MutableList(SholoTopology.NODE_COUNT) { -1 }
        val corner = SholoTopology.nodeIdAt(0, 0)!!
        val n1 = SholoTopology.nodeIdAt(0, 2)!!
        val n2 = SholoTopology.nodeIdAt(1, 1)!!
        val b1 = SholoTopology.nodeIdAt(0, 4)!!
        val b2 = SholoTopology.nodeIdAt(2, 2)!!
        trapped[corner] = 1
        trapped[n1] = 0
        trapped[n2] = 0
        trapped[b1] = 0
        trapped[b2] = 0
        val blockadeState = base.copy(board = trapped, currentSeatIndex = 1)
        val blockOutcome = engine.isTerminal(blockadeState)
        assertNotNull(blockOutcome)
        assertEquals(listOf(0), blockOutcome?.winnerSeats)
        assertEquals("BLOCKADE", blockOutcome?.reason)
    }

    @Test
    fun serializeUndoAndHardAiWithinBudget() {
        val ai = SholoGutiAi(engine)
        val base = engine.initialState(seats(), RuleConfig(), seed = 1L)
        val startMs = System.currentTimeMillis()
        val chosen = ai.chooseMove(base, 0, Difficulty.HARD, seed = 7L)
        val elapsedMs = System.currentTimeMillis() - startMs
        assertNotNull(chosen)
        assertTrue("Hard AI took ${elapsedMs}ms (> 1500ms ceiling)", elapsedMs < 1500L)
        assertTrue(chosen!! in engine.legalMoves(base, 0))

        val moved = engine.applyMove(base, 0, chosen).newState
        val restored = engine.deserialize(engine.serialize(moved))
        assertEquals(engine.stateChecksum(moved), engine.stateChecksum(restored))
        assertFalse(engine.canUndo(restored, MatchMode.COMPUTER))
        val undone = engine.undo(restored)
        assertNotNull(undone)
        assertEquals(TurnPhase.WAITING_FOR_MOVE, undone!!.phase)
        assertEquals(16, undone.beadsRemaining(0))
    }
}
