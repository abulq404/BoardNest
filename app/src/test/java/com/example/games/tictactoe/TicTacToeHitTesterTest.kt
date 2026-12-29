package com.example.games.tictactoe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TicTacToeHitTesterTest {

    private val metrics = TicTacToeBoardMetrics.fromCanvas(width = 600f, height = 600f, paddingPx = 30f)
    private val emptyBoard = List(9) { -1 }

    @Test
    fun centerAndCornerHitsResolveExactCells() {
        for (cell in 0..8) {
            val hit = metrics.hitTestCell(
                x = metrics.cellCenterX(cell),
                y = metrics.cellCenterY(cell),
                board = emptyBoard,
            )
            assertEquals(cell, hit)
        }
    }

    @Test
    fun outsideBoardBoundsReturnsNull() {
        assertNull(metrics.hitTestCell(x = 5f, y = 300f, board = emptyBoard))
        assertNull(metrics.hitTestCell(x = 595f, y = 300f, board = emptyBoard))
        assertNull(metrics.hitTestCell(x = 300f, y = 5f, board = emptyBoard))
        assertNull(metrics.hitTestCell(x = 300f, y = 595f, board = emptyBoard))
    }

    @Test
    fun tappingGridLineDeadMarginReturnsNull() {
        val dividerX = metrics.boardLeft + metrics.cellSize
        val centerY = metrics.cellCenterY(0)
        assertNull(metrics.hitTestCell(x = dividerX, y = centerY, board = emptyBoard))
        assertNull(metrics.hitTestCell(x = dividerX - 1f, y = centerY, board = emptyBoard))
        assertNull(metrics.hitTestCell(x = dividerX + 1f, y = centerY, board = emptyBoard))
    }

    @Test
    fun occupiedCellReturnsNullAndNeverSnapsToNeighbor() {
        val board = listOf(0, -1, -1, -1, 1, -1, -1, -1, -1)
        assertNull(metrics.hitTestCell(metrics.cellCenterX(0), metrics.cellCenterY(0), board))
        assertNull(metrics.hitTestCell(metrics.cellCenterX(4), metrics.cellCenterY(4), board))
        // Right next to edge inside occupied cell 4 still returns null rather than snapping to cell 5
        assertNull(
            metrics.hitTestCell(
                x = metrics.cellLeft(4) + metrics.cellSize * 0.90f,
                y = metrics.cellCenterY(4),
                board = board,
            ),
        )
        // Nearby empty cell 5 still hits normally
        assertEquals(5, metrics.hitTestCell(metrics.cellCenterX(5), metrics.cellCenterY(5), board))
    }

    @Test
    fun zeroSizedCanvasReturnsNull() {
        val degenerate = TicTacToeBoardMetrics.fromCanvas(width = 0f, height = 0f, paddingPx = 10f)
        assertNull(degenerate.hitTestCell(0f, 0f, emptyBoard))
    }
}
