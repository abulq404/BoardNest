package com.example.games.chess

import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessHitTesterTest {

    private val engine = ChessEngine()
    private val seats = listOf(
        PlayerSeat(0, "White", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Black", SeatKind.COMPUTER, colorIndex = 1),
    )

    @Test
    fun whiteBottomAndBlackBottomFlipCoordinatesAccurately() {
        val whiteMetrics = ChessBoardMetrics(0f, 0f, 800f, flipForBlack = false)
        // Bottom-left is a1 (rank 0, file 0)
        assertEquals(ChessSquares.index(0, 0), whiteMetrics.pixelToSquare(50f, 750f))
        // Top-right is h8 (rank 7, file 7)
        assertEquals(ChessSquares.index(7, 7), whiteMetrics.pixelToSquare(750f, 50f))

        val blackMetrics = ChessBoardMetrics(0f, 0f, 800f, flipForBlack = true)
        // When flipped for Black, bottom-left is h8 (rank 7, file 7) and top-right is a1 (rank 0, file 0)
        assertEquals(ChessSquares.index(7, 7), blackMetrics.pixelToSquare(50f, 750f))
        assertEquals(ChessSquares.index(0, 0), blackMetrics.pixelToSquare(750f, 50f))
    }

    @Test
    fun offBoardCoordinatesReturnNullAndClearSelection() {
        val metrics = ChessBoardMetrics(100f, 100f, 800f, flipForBlack = false)
        assertNull(metrics.pixelToSquare(50f, 500f))
        assertNull(metrics.pixelToSquare(950f, 500f))
        assertNull(metrics.pixelToSquare(500f, 50f))
        assertNull(metrics.pixelToSquare(500f, 950f))

        val state = engine.initialState(seats, RuleConfig(), seed = 1L)
        assertTrue(ChessHitTester.resolveTap(null, ChessSquares.index(1, 4), state, engine) is ChessHitTester.TapAction.ClearSelection)
    }

    @Test
    fun resolveTapSelectsOwnPieceAndExecutesLegalMove() {
        val state = engine.initialState(seats, RuleConfig(), seed = 1L)
        val e2 = ChessSquares.index(1, 4)
        val e4 = ChessSquares.index(3, 4)
        val select = ChessHitTester.resolveTap(e2, null, state, engine)
        assertTrue(select is ChessHitTester.TapAction.SelectSquare)
        assertEquals(e2, (select as ChessHitTester.TapAction.SelectSquare).square)

        val move = ChessHitTester.resolveTap(e4, e2, state, engine)
        assertTrue(move is ChessHitTester.TapAction.ExecuteMove)
        assertEquals(e4, (move as ChessHitTester.TapAction.ExecuteMove).move.to)
    }
}
