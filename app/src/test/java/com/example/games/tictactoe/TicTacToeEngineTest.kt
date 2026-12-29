package com.example.games.tictactoe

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

class TicTacToeEngineTest {

    private val engine = TicTacToeEngine()
    private val seats = listOf(
        PlayerSeat(0, "Alice", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Bob", SeatKind.HUMAN, colorIndex = 1),
    )

    private fun playSequence(start: TicTacToeState, moves: List<Int>): TicTacToeState {
        var state = start
        for (cell in moves) {
            val res = engine.applyMove(state, state.currentSeatIndex, TicTacToeMove.PlaceMark(cell))
            assertTrue("Move $cell should be accepted", res.accepted)
            state = res.newState
        }
        return state
    }

    @Test
    fun classicRowColumnAndDiagonalWinsDetected() {
        // Row win: X -> 0,1,2
        val rowWin = playSequence(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 3, 1, 4, 2))
        assertEquals(TurnPhase.FINISHED, rowWin.phase)
        assertEquals(0, rowWin.winnerSeatIndex)
        assertEquals(listOf(0, 1, 2), rowWin.winningLine)
        assertEquals(listOf(1, 0), rowWin.scores)

        // Column win: O -> 1,4,7
        val colWin = playSequence(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 1, 2, 4, 3, 7))
        assertEquals(1, colWin.winnerSeatIndex)
        assertEquals(listOf(1, 4, 7), colWin.winningLine)
        assertEquals(listOf(0, 1), colWin.scores)

        // Diagonal win: X -> 0,4,8
        val diagWin = playSequence(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 1, 4, 2, 8))
        assertEquals(0, diagWin.winnerSeatIndex)
        assertEquals(listOf(0, 4, 8), diagWin.winningLine)
    }

    @Test
    fun classicFullBoardEndsInDraw() {
        // X:0,2,3,5,7  O:1,4,6,8 -> draw
        val drawState = playSequence(
            engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L),
            listOf(0, 1, 2, 4, 3, 6, 5, 8, 7),
        )
        assertEquals(TurnPhase.FINISHED, drawState.phase)
        assertTrue(drawState.isDraw)
        assertNull(drawState.winnerSeatIndex)
        val outcome = engine.isTerminal(drawState)
        assertNotNull(outcome)
        assertTrue(outcome!!.isDraw)
    }

    @Test
    fun rejectsOccupiedCellAndWrongTurn() {
        val initial = engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L)
        val first = engine.applyMove(initial, 0, TicTacToeMove.PlaceMark(4))
        assertTrue(first.accepted)

        val occupied = engine.applyMove(first.newState, 1, TicTacToeMove.PlaceMark(4))
        assertFalse(occupied.accepted)

        val wrongTurn = engine.applyMove(first.newState, 0, TicTacToeMove.PlaceMark(0))
        assertFalse(wrongTurn.accepted)
    }

    @Test
    fun twistVanishesOldestMarkBeforeCheckingWin() {
        // X places 0, 1, 6 (3 marks). O places 3, 4, 8 (3 marks).
        // Next turn X places 2: oldest mark 0 MUST vanish BEFORE win check, so row (0,1,2) is NOT a win!
        val start = engine.initialState(seats, RuleConfig(variantPreset = "TWIST"), 0L)
        val beforeFourth = playSequence(start, listOf(0, 3, 1, 4, 6, 8))

        // Oldest mark indicator should highlight cell 0 for X and cell 3 for O.
        assertEquals(0, beforeFourth.oldestMarkWillVanish(0))
        assertEquals(3, beforeFourth.oldestMarkWillVanish(1))

        val afterFourth = engine.applyMove(beforeFourth, 0, TicTacToeMove.PlaceMark(2)).newState
        assertEquals(-1, afterFourth.board[0])
        assertEquals(0, afterFourth.board[2])
        assertEquals(0, afterFourth.lastVanishedCell)
        assertEquals(TurnPhase.WAITING_FOR_MOVE, afterFourth.phase)
        assertNull(afterFourth.winnerSeatIndex)
        assertEquals(3, afterFourth.board.count { it == 0 })
    }

    @Test
    fun deterministicTimeoutAutoMovePicksEmptyCellAndAdvances() {
        val initial = engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L)
        assertEquals(15, TicTacToeEngine.TURN_DURATION_SECONDS)
        val autoFirst = TicTacToeEngine.deterministicAutoMove(initial)
        assertEquals(TicTacToeMove.PlaceMark(4), autoFirst)

        val afterCenter = engine.applyMove(initial, 0, autoFirst!!).newState
        val autoSecond = TicTacToeEngine.deterministicAutoMove(afterCenter)
        assertEquals(TicTacToeMove.PlaceMark(0), autoSecond)
    }

    @Test
    fun rematchAlternatesFirstMoverAndPreservesScores() {
        val rematch = engine.initialStateWithFirstSeat(
            seats = seats,
            variant = TicTacToeVariant.TWIST,
            firstSeatIndex = 1,
            scores = listOf(2, 1),
        )
        assertEquals(1, rematch.firstSeatIndex)
        assertEquals(1, rematch.currentSeatIndex)
        assertEquals(listOf(2, 1), rematch.scores)
        assertEquals(TicTacToeVariant.TWIST, rematch.variant)
    }

    @Test
    fun serializeDeserializeAndChecksumRoundTrip() {
        val state = playSequence(
            engine.initialState(seats, RuleConfig(variantPreset = "TWIST"), 0L),
            listOf(0, 4, 2, 8, 6),
        )
        val json = engine.serialize(state)
        val restored = engine.deserialize(json)
        assertEquals(state, restored)
        assertEquals(engine.stateChecksum(state), engine.stateChecksum(restored))
    }
}
