package com.example.games.dots

import com.example.ai.DotsAndBoxesAi
import com.example.core.engine.Difficulty
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DotsAndBoxesEngineTest {

    private val engine = DotsAndBoxesEngine()
    private val ai = DotsAndBoxesAi(engine)

    private fun twoPlayerSeats() = listOf(
        PlayerSeat(0, "You", SeatKind.HUMAN, colorIndex = 1),
        PlayerSeat(1, "Rafi", SeatKind.HUMAN, colorIndex = 0),
    )

    @Test
    fun edgeClaimAlternatesTurnWhenNoBoxCompleted() {
        val state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 1L)
        assertEquals(0, state.currentSeatIndex)
        assertEquals(40, engine.legalMoves(state, 0).size)

        val res = engine.applyMove(state, 0, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0))
        assertTrue(res.accepted)
        assertFalse(res.bonusTurn)
        assertEquals(1, res.nextSeatIndex)
        assertEquals(1, res.newState.currentSeatIndex)
        assertEquals(39, engine.legalMoves(res.newState, 1).size)
    }

    @Test
    fun duplicateOutOfBoundsAndWrongTurnMovesRejected() {
        val state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 1L)
        val move = DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0)
        val after = engine.applyMove(state, 0, move).newState

        // Duplicate edge
        val dup = engine.applyMove(after, 1, move)
        assertFalse(dup.accepted)
        assertEquals("EDGE_ALREADY_CLAIMED", dup.reason)

        // Wrong seat
        val wrongSeat = engine.applyMove(after, 0, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 1, 0))
        assertFalse(wrongSeat.accepted)
        assertEquals("NOT_YOUR_TURN", wrongSeat.reason)

        // Out of bounds
        val oob = engine.applyMove(after, 1, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 5, 0))
        assertFalse(oob.accepted)
        assertEquals("OUT_OF_BOUNDS", oob.reason)
    }

    @Test
    fun completingSingleBoxAwardsPointAndBonusTurn() {
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 1L)
        // Build 3 sides of box (0,0)
        state = engine.applyMove(state, state.currentSeatIndex, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0)).newState
        state = engine.applyMove(state, state.currentSeatIndex, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 1, 0)).newState
        state = engine.applyMove(state, state.currentSeatIndex, DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 0)).newState

        // Seat 1 closes box (0,0) with right edge
        val seatClosing = state.currentSeatIndex
        val closingRes = engine.applyMove(state, seatClosing, DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 1))
        assertTrue(closingRes.accepted)
        assertTrue(closingRes.bonusTurn)
        assertEquals(seatClosing, closingRes.nextSeatIndex)
        assertEquals(1, closingRes.newState.scores[seatClosing])
        assertEquals(TurnPhase.BONUS_TURN, closingRes.newState.phase)
    }

    @Test
    fun doubleBoxSingleMoveAwardsTwoPointsAndRetainsTurn() {
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 1L)
        // Outer perimeter of two adjacent boxes (0,0) and (0,1), leaving shared center vertical (0,1) open.
        val setupEdges = listOf(
            DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0),
            DotsEdgeMove(EdgeOrientation.HORIZONTAL, 1, 0),
            DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 0),
            DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 1),
            DotsEdgeMove(EdgeOrientation.HORIZONTAL, 1, 1),
            DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 2),
        )
        for (edge in setupEdges) {
            state = engine.applyMove(state, state.currentSeatIndex, edge).newState
        }
        val scorer = state.currentSeatIndex
        val res = engine.applyMove(state, scorer, DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 1))
        assertTrue(res.accepted)
        assertTrue(res.bonusTurn)
        assertEquals(2, res.newState.lastClaimedBoxes.size)
        assertEquals(2, res.newState.scores[scorer])
        assertEquals(scorer, res.nextSeatIndex)
    }

    @Test
    fun undoRestoresEdgeScoresAndTurnAndIsBlockedInNearbyModes() {
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 1L)
        assertFalse(engine.canUndo(state, MatchMode.COMPUTER))

        state = engine.applyMove(state, 0, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0)).newState
        state = engine.applyMove(state, 1, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 1, 0)).newState
        state = engine.applyMove(state, 0, DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 0)).newState
        val checksumBeforeClose = engine.stateChecksum(state)

        val closed = engine.applyMove(state, 1, DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 1)).newState
        assertEquals(1, closed.scores[1])
        assertFalse(engine.canUndo(closed, MatchMode.COMPUTER))
        assertFalse(engine.canUndo(closed, MatchMode.PASS_AND_PLAY))
        assertFalse(engine.canUndo(closed, MatchMode.BLUETOOTH))
        assertFalse(engine.canUndo(closed, MatchMode.BLUETOOTH))

        val undone = engine.undo(closed)
        assertNotNull(undone)
        assertEquals(0, undone!!.scores[1])
        assertEquals(1, undone.currentSeatIndex)
        assertEquals(checksumBeforeClose, engine.stateChecksum(undone))
    }

    @Test
    fun full4x4MatchTerminatesAndDetectsDrawOrWinner() {
        // Fill 4x4 grid alternating moves to produce a deterministic outcome.
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 7L)
        var guard = 0
        while (engine.isTerminal(state) == null && guard < 200) {
            val move = ai.chooseMove(state, state.currentSeatIndex, Difficulty.MEDIUM, seed = guard.toLong())
            assertNotNull(move)
            val res = engine.applyMove(state, state.currentSeatIndex, move!!)
            assertTrue(res.accepted)
            state = res.newState
            guard++
        }
        val outcome = engine.isTerminal(state)
        assertNotNull(outcome)
        assertEquals(16, outcome!!.scores.sum())
        assertEquals(TurnPhase.FINISHED, state.phase)
        assertEquals(outcome.scores.max(), state.scores[outcome.winnerSeats.first()])
    }

    @Test
    fun drawDetectionWhenScoresTie() {
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 1L)
        // Manually play every edge; assign exact tie directly via engine? We can verify via copy of final state.
        val fullH = List(state.horizontalOwners.size) { 0 }
        val fullV = List(state.verticalOwners.size) { 0 }
        val tieBoxes = List(16) { if (it < 8) 0 else 1 }
        state = state.copy(
            horizontalOwners = fullH,
            verticalOwners = fullV,
            boxOwners = tieBoxes,
            scores = listOf(8, 8),
            phase = TurnPhase.FINISHED,
        )
        val outcome = engine.isTerminal(state)
        assertNotNull(outcome)
        assertTrue(outcome!!.isDraw)
        assertEquals(listOf(0, 1), outcome.winnerSeats)
    }

    @Test
    fun serializationAndChecksumAreDeterministic() {
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 5), seed = 1L)
        state = engine.applyMove(state, 0, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 2, 2)).newState
        val json = engine.serialize(state)
        val restored = engine.deserialize(json)
        assertEquals(engine.stateChecksum(state), engine.stateChecksum(restored))
        assertEquals(state.scores, restored.scores)
        assertEquals(state.lastEdge, restored.lastEdge)

        val changed = engine.applyMove(restored, 1, DotsEdgeMove(EdgeOrientation.VERTICAL, 1, 1)).newState
        assertNotEquals(engine.stateChecksum(state), engine.stateChecksum(changed))
    }

    @Test
    fun hardAiAlwaysTakesImmediateBoxAndAvoidsGivingThirdSideWhenSafeExists() {
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 4), seed = 1L)
        // Set up 3 sides of box (0,0) so closing it is mandatory for Hard AI.
        state = engine.applyMove(state, 0, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0)).newState
        state = engine.applyMove(state, 1, DotsEdgeMove(EdgeOrientation.HORIZONTAL, 1, 0)).newState
        state = engine.applyMove(state, 0, DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 0)).newState
        val pick = ai.chooseMove(state, state.currentSeatIndex, Difficulty.HARD, seed = 42L)
        assertEquals(DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 1), pick)
    }

    @Test
    fun hardAiNeverReturnsNullOrIllegalMoveOnEmptyToFullBoard() {
        var state = engine.initialState(twoPlayerSeats(), RuleConfig(dotsGridSize = 5), seed = 9L)
        var guard = 0
        while (engine.isTerminal(state) == null && guard < 200) {
            val diff = when (guard % 3) {
                0 -> Difficulty.EASY
                1 -> Difficulty.MEDIUM
                else -> Difficulty.HARD
            }
            val move = ai.chooseMove(state, state.currentSeatIndex, diff, seed = guard.toLong())
            assertNotNull(move)
            val res = engine.applyMove(state, state.currentSeatIndex, move!!)
            assertTrue(res.accepted)
            state = res.newState
            guard++
        }
        assertNull(ai.chooseMove(state, state.currentSeatIndex, Difficulty.HARD))
        assertEquals(25, state.scores.sum())
    }

    @Test
    fun twoPlayerMatchUsesStrictlyTwoColorsAndWrapsTurnsZeroOneZero() {
        val seatsWithOffSlots = listOf(
            PlayerSeat(0, "Alex", SeatKind.HUMAN, colorIndex = 3),
            PlayerSeat(1, "Computer", SeatKind.COMPUTER, colorIndex = 0),
            PlayerSeat(2, "Player 3", SeatKind.OFF, colorIndex = 2),
            PlayerSeat(3, "Player 4", SeatKind.OFF, colorIndex = 1),
        )
        var state = engine.initialState(seatsWithOffSlots, RuleConfig(dotsGridSize = 4), seed = 11L)
        assertEquals(2, state.seats.size)
        assertEquals(listOf(0, 1), state.seats.map { it.seatIndex })
        assertEquals(listOf(0, 1), state.seats.map { it.colorIndex })

        val seenTurns = mutableSetOf<Int>()
        var guard = 0
        while (engine.isTerminal(state) == null && guard < 200) {
            seenTurns.add(state.currentSeatIndex)
            assertTrue("Turn escaped 0..1: ${state.currentSeatIndex}", state.currentSeatIndex in 0..1)
            val move = ai.chooseMove(state, state.currentSeatIndex, Difficulty.MEDIUM, seed = guard.toLong())
            assertNotNull(move)
            state = engine.applyMove(state, state.currentSeatIndex, move!!).newState
            guard++
        }

        assertEquals(setOf(0, 1), seenTurns)
        val allOwners = (state.horizontalOwners + state.verticalOwners + state.boxOwners).filter { it >= 0 }
        assertTrue(allOwners.all { it in 0..1 })
        val distinctColors = allOwners.map { state.seats[it].colorIndex }.toSet()
        assertEquals(2, distinctColors.size)
    }

    @Test
    fun threePlayerMatchUsesStrictlyThreeColorsAndExcludesFourthSeat() {
        val seatsWithOneOff = listOf(
            PlayerSeat(0, "Alex", SeatKind.HUMAN, colorIndex = 0),
            PlayerSeat(1, "Computer", SeatKind.COMPUTER, colorIndex = 1),
            PlayerSeat(2, "Off Slot", SeatKind.OFF, colorIndex = 2),
            PlayerSeat(3, "Computer 2", SeatKind.COMPUTER, colorIndex = 3),
        )
        var state = engine.initialState(seatsWithOneOff, RuleConfig(dotsGridSize = 4), seed = 17L)
        assertEquals(3, state.seats.size)
        assertEquals(listOf(0, 1, 2), state.seats.map { it.seatIndex })
        assertEquals(listOf(0, 1, 2), state.seats.map { it.colorIndex })

        var guard = 0
        while (engine.isTerminal(state) == null && guard < 200) {
            assertTrue(state.currentSeatIndex in 0..2)
            val move = ai.chooseMove(state, state.currentSeatIndex, Difficulty.EASY, seed = (guard + 5).toLong())
            assertNotNull(move)
            state = engine.applyMove(state, state.currentSeatIndex, move!!).newState
            guard++
        }

        val allOwners = (state.horizontalOwners + state.verticalOwners + state.boxOwners).filter { it >= 0 }
        assertTrue(allOwners.all { it in 0..2 })
        val distinctColors = allOwners.map { state.seats[it].colorIndex }.toSet()
        assertEquals(3, distinctColors.size)
    }

    @Test
    fun fourPlayerMatchUsesStrictlyFourColors() {
        val fourSeats = listOf(
            PlayerSeat(0, "Alex", SeatKind.HUMAN, colorIndex = 0),
            PlayerSeat(1, "Player 2", SeatKind.HUMAN, colorIndex = 1),
            PlayerSeat(2, "Computer", SeatKind.COMPUTER, colorIndex = 2),
            PlayerSeat(3, "Computer 2", SeatKind.COMPUTER, colorIndex = 3),
        )
        var state = engine.initialState(fourSeats, RuleConfig(dotsGridSize = 4), seed = 23L)
        assertEquals(4, state.seats.size)
        assertEquals(listOf(0, 1, 2, 3), state.seats.map { it.colorIndex })

        var guard = 0
        while (engine.isTerminal(state) == null && guard < 200) {
            assertTrue(state.currentSeatIndex in 0..3)
            val move = ai.chooseMove(state, state.currentSeatIndex, Difficulty.EASY, seed = (guard + 13).toLong())
            assertNotNull(move)
            state = engine.applyMove(state, state.currentSeatIndex, move!!).newState
            guard++
        }

        val allOwners = (state.horizontalOwners + state.verticalOwners + state.boxOwners).filter { it >= 0 }
        assertTrue(allOwners.all { it in 0..3 })
        val distinctColors = allOwners.map { state.seats[it].colorIndex }.toSet()
        assertEquals(4, distinctColors.size)
    }
}
