package com.example.games.tictactoe

import com.example.ai.TicTacToeAi
import com.example.core.engine.Difficulty
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.SeededRngProvider
import com.example.core.engine.TurnPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TicTacToeAiTest {

    private val engine = TicTacToeEngine()
    private val ai = TicTacToeAi(engine)
    private val seats = listOf(
        PlayerSeat(0, "Human", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Computer", SeatKind.COMPUTER, colorIndex = 1),
    )

    private fun playMoves(start: TicTacToeState, cells: List<Int>): TicTacToeState {
        var s = start
        for (c in cells) {
            s = engine.applyMove(s, s.currentSeatIndex, TicTacToeMove.PlaceMark(c)).newState
        }
        return s
    }

    @Test
    fun hardClassicTakesImmediateWin() {
        val state = playMoves(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 4, 2, 8, 3))
        // Seat 1 has O at 4 and 8; cell 0 is taken, test fresh winning threat on row 6-7-8
        val threat = playMoves(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 6, 1, 7, 4))
        // O (seat 1) wins on 8
        val move = ai.chooseMove(threat, 1, Difficulty.HARD)
        assertEquals(TicTacToeMove.PlaceMark(8), move)
    }

    @Test
    fun hardClassicIsUnbeatableAgainstEveryFirstMove() {
        for (opening in 0..8) {
            val afterHuman = engine.applyMove(
                engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L),
                0,
                TicTacToeMove.PlaceMark(opening),
            ).newState
            val response = ai.chooseMove(afterHuman, 1, Difficulty.HARD)
            assertNotNull(response)
            assertTrue(afterHuman.board[response!!.cellIndex] == -1)

            // Verify exhaustive minimax branch: Human plays every legal reply, AI plays Hard
            assertHardNeverLoses(engine.applyMove(afterHuman, 1, response).newState)
        }
    }

    private fun assertHardNeverLoses(state: TicTacToeState) {
        if (state.phase == TurnPhase.FINISHED) {
            assertTrue("Hard Classic AI must never lose to human (seat 0)", state.winnerSeatIndex != 0)
            return
        }
        if (state.currentSeatIndex == 0) {
            val legal = engine.legalMoves(state, 0)
            for (move in legal) {
                assertHardNeverLoses(engine.applyMove(state, 0, move).newState)
            }
        } else {
            val move = ai.chooseMove(state, 1, Difficulty.HARD)!!
            assertHardNeverLoses(engine.applyMove(state, 1, move).newState)
        }
    }

    @Test
    fun mediumBlocksImmediateThreatAndWinsWhenOpen() {
        val blockState = playMoves(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 4, 1))
        val blockMove = ai.chooseMove(blockState, 1, Difficulty.MEDIUM)
        assertEquals(TicTacToeMove.PlaceMark(2), blockMove)

        val winState = playMoves(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 3, 2, 4, 8))
        val winMove = ai.chooseMove(winState, 1, Difficulty.MEDIUM)
        assertEquals(TicTacToeMove.PlaceMark(5), winMove)
    }

    @Test
    fun easyAlwaysReturnsLegalMove() {
        val state = playMoves(engine.initialState(seats, RuleConfig(variantPreset = "CLASSIC"), 0L), listOf(0, 4))
        val move = ai.chooseMove(state, 0, Difficulty.EASY, SeededRngProvider(42L))
        assertNotNull(move)
        assertEquals(-1, state.board[move!!.cellIndex])
    }

    @Test
    fun hardTwistRespectsVanishingMarkAndPicksLegalMove() {
        // X holds 0, 1, 6; O holds 3, 4, 8. Next X move at 2 vanishes 0 so X does NOT win immediately.
        val state = playMoves(engine.initialState(seats, RuleConfig(variantPreset = "TWIST"), 0L), listOf(0, 3, 1, 4, 6, 8))
        val move = ai.chooseMove(state, 0, Difficulty.HARD)
        assertNotNull(move)
        assertEquals(-1, state.board[move!!.cellIndex])
        val next = engine.applyMove(state, 0, move).newState
        assertEquals(-1, next.board[0])
    }
}
