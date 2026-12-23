package com.example.games.chess

/**
 * Shared board geometry & hit-testing contract for Chess.
 * Used identically by ChessScreen Compose canvas AND ChessHitTesterTest.
 */
data class ChessBoardMetrics(
    val boardLeft: Float,
    val boardTop: Float,
    val boardSize: Float,
    val flipForBlack: Boolean = false,
) {
    val squareSize: Float get() = boardSize / 8f

    /** Maps screen/canvas pixel coordinates to board square index 0..63, or null if off-board. */
    fun pixelToSquare(pxX: Float, pxY: Float): Int? {
        if (boardSize <= 0f) return null
        val relX = pxX - boardLeft
        val relY = pxY - boardTop
        if (relX < 0f || relY < 0f || relX >= boardSize || relY >= boardSize) return null
        val col = (relX / squareSize).toInt().coerceIn(0, 7)
        val rowFromTop = (relY / squareSize).toInt().coerceIn(0, 7)
        val rank = if (flipForBlack) rowFromTop else 7 - rowFromTop
        val file = if (flipForBlack) 7 - col else col
        return ChessSquares.index(rank, file)
    }

    /** Returns top-left pixel coordinates for a board square index 0..63. */
    fun squareTopLeft(square: Int): Pair<Float, Float> {
        val rank = ChessSquares.rank(square)
        val file = ChessSquares.file(square)
        val col = if (flipForBlack) 7 - file else file
        val rowFromTop = if (flipForBlack) rank else 7 - rank
        return Pair(boardLeft + col * squareSize, boardTop + rowFromTop * squareSize)
    }

    /** Returns center pixel coordinates for a board square index 0..63. */
    fun squareCenter(square: Int): Pair<Float, Float> {
        val (left, top) = squareTopLeft(square)
        return Pair(left + squareSize / 2f, top + squareSize / 2f)
    }
}

object ChessHitTester {
    /**
     * Resolves a tap onto squareIndex (or null for off-board).
     * Never silently snaps to an unrelated square or piece.
     */
    sealed class TapAction {
        data class SelectSquare(val square: Int) : TapAction()
        data class ExecuteMove(val move: ChessMove.PieceMove) : TapAction()
        data class RequestPromotion(val from: Int, val to: Int) : TapAction()
        data object ClearSelection : TapAction()
        data object Ignore : TapAction()
    }

    fun resolveTap(
        tappedSquare: Int?,
        selectedSquare: Int?,
        state: ChessState,
        engine: ChessEngine,
    ): TapAction {
        if (tappedSquare == null || tappedSquare !in 0..63) {
            return TapAction.ClearSelection
        }
        val tappedPiece = state.board.getOrNull(tappedSquare)
        if (selectedSquare != null) {
            if (selectedSquare == tappedSquare) return TapAction.ClearSelection
            val moves = engine.legalMovesFrom(state, selectedSquare)
            val matching = moves.filter { it.to == tappedSquare }
            if (matching.isNotEmpty()) {
                return if (matching.any { it.promotion != null }) {
                    TapAction.RequestPromotion(selectedSquare, tappedSquare)
                } else {
                    TapAction.ExecuteMove(matching.first())
                }
            }
        }
        return if (tappedPiece != null && tappedPiece.color == state.sideToMove) {
            TapAction.SelectSquare(tappedSquare)
        } else {
            TapAction.ClearSelection
        }
    }
}
