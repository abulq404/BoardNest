package com.example.games.tictactoe

/**
 * Single source of truth for Tic-Tac-Toe board geometry and hit testing.
 * Pure JVM — shared identically between rendering, pointerInput, and unit tests.
 */
data class TicTacToeBoardMetrics(
    val boardLeft: Float,
    val boardTop: Float,
    val boardSize: Float,
) {
    val cellSize: Float get() = boardSize / 3f
    val boardRight: Float get() = boardLeft + boardSize
    val boardBottom: Float get() = boardTop + boardSize

    fun cellCenterX(cellIndex: Int): Float {
        val col = cellIndex % 3
        return boardLeft + (col + 0.5f) * cellSize
    }

    fun cellCenterY(cellIndex: Int): Float {
        val row = cellIndex / 3
        return boardTop + (row + 0.5f) * cellSize
    }

    fun cellLeft(cellIndex: Int): Float = boardLeft + (cellIndex % 3) * cellSize
    fun cellTop(cellIndex: Int): Float = boardTop + (cellIndex / 3) * cellSize

    /**
     * Maps a pointer position `(x, y)` inside the board canvas to a cell index (`0..8`),
     * or returns `null` when outside the board bounds, inside the thin line dead-margin,
     * or when the cell is already occupied in [board].
     *
     * Never snaps a tap on an occupied cell to an adjacent empty cell.
     */
    fun hitTestCell(
        x: Float,
        y: Float,
        board: List<Int>,
        requireEmpty: Boolean = true,
        lineMarginFraction: Float = 0.04f,
    ): Int? {
        if (boardSize <= 0f) return null
        if (x < boardLeft || x >= boardRight || y < boardTop || y >= boardBottom) return null

        val localX = (x - boardLeft) / cellSize
        val localY = (y - boardTop) / cellSize
        val col = localX.toInt().coerceIn(0, 2)
        val row = localY.toInt().coerceIn(0, 2)

        val fracX = localX - col
        val fracY = localY - row
        if (fracX < lineMarginFraction || fracX > 1f - lineMarginFraction ||
            fracY < lineMarginFraction || fracY > 1f - lineMarginFraction
        ) {
            return null
        }

        val index = row * 3 + col
        if (requireEmpty && board.getOrNull(index) != -1) {
            return null
        }
        return index
    }

    companion object {
        /** Computes centered square board metrics with safe outer padding. */
        fun fromCanvas(width: Float, height: Float, paddingPx: Float): TicTacToeBoardMetrics {
            val safeSize = (minOf(width, height) - paddingPx * 2f).coerceAtLeast(0f)
            val left = (width - safeSize) / 2f
            val top = (height - safeSize) / 2f
            return TicTacToeBoardMetrics(left, top, safeSize)
        }
    }
}
