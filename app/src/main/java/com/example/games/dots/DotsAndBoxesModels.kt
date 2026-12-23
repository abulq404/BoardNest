package com.example.games.dots

import com.example.core.engine.GameMove
import com.example.core.engine.GameState
import com.example.core.engine.PlayerSeat
import com.example.core.engine.TurnPhase
import kotlinx.serialization.Serializable

@Serializable
enum class EdgeOrientation {
    HORIZONTAL,
    VERTICAL,
}

@Serializable
data class DotsEdgeMove(
    val orientation: EdgeOrientation,
    val row: Int,
    val col: Int,
) : GameMove

@Serializable
data class DotsHistoryEntry(
    val orientation: EdgeOrientation,
    val row: Int,
    val col: Int,
    val seatIndex: Int,
    val claimedBoxes: List<Int>,
    val previousTurnNumber: Int,
    val previousPhase: TurnPhase,
    val previousLastEdge: DotsEdgeMove?,
    val previousLastBoxes: List<Int>,
)

@Serializable
data class DotsState(
    val size: Int, // number of boxes per side (4, 5, or 6)
    val seats: List<PlayerSeat>,
    val horizontalOwners: List<Int>, // -1 = unclaimed, otherwise seatIndex
    val verticalOwners: List<Int>,   // -1 = unclaimed, otherwise seatIndex
    val boxOwners: List<Int>,        // -1 = unclaimed, otherwise seatIndex
    val scores: List<Int>,
    override val currentSeatIndex: Int,
    override val turnNumber: Int,
    override val phase: TurnPhase,
    val lastEdge: DotsEdgeMove? = null,
    val lastClaimedBoxes: List<Int> = emptyList(),
    val history: List<DotsHistoryEntry> = emptyList(),
    override val turnDeadlineMs: Long = 0L,
    override val timeRemainingSec: Int = 0,
) : GameState {

    fun hIndex(row: Int, col: Int): Int = row * size + col
    fun vIndex(row: Int, col: Int): Int = row * (size + 1) + col
    fun boxIndex(row: Int, col: Int): Int = row * size + col

    fun isEdgeClaimed(orientation: EdgeOrientation, row: Int, col: Int): Boolean = when (orientation) {
        EdgeOrientation.HORIZONTAL -> horizontalOwners[hIndex(row, col)] >= 0
        EdgeOrientation.VERTICAL -> verticalOwners[vIndex(row, col)] >= 0
    }

    fun isEdgeInBounds(orientation: EdgeOrientation, row: Int, col: Int): Boolean = when (orientation) {
        EdgeOrientation.HORIZONTAL -> row in 0..size && col in 0 until size
        EdgeOrientation.VERTICAL -> row in 0 until size && col in 0..size
    }

    fun boxSidesClaimed(boxRow: Int, boxCol: Int): Int {
        var count = 0
        if (horizontalOwners[hIndex(boxRow, boxCol)] >= 0) count++
        if (horizontalOwners[hIndex(boxRow + 1, boxCol)] >= 0) count++
        if (verticalOwners[vIndex(boxRow, boxCol)] >= 0) count++
        if (verticalOwners[vIndex(boxRow, boxCol + 1)] >= 0) count++
        return count
    }

    fun adjacentBoxes(move: DotsEdgeMove): List<Pair<Int, Int>> {
        val boardSize = this.size
        return when (move.orientation) {
            EdgeOrientation.HORIZONTAL -> buildList {
                if (move.row > 0) add(move.row - 1 to move.col)
                if (move.row < boardSize) add(move.row to move.col)
            }
            EdgeOrientation.VERTICAL -> buildList {
                if (move.col > 0) add(move.row to move.col - 1)
                if (move.col < boardSize) add(move.row to move.col)
            }
        }
    }

    fun totalEdges(): Int = 2 * size * (size + 1)

    fun claimedEdgeCount(): Int =
        horizontalOwners.count { it >= 0 } + verticalOwners.count { it >= 0 }

    fun canonicalBoardString(): String = buildString {
        append(size).append('|')
        append(currentSeatIndex).append('|')
        append(turnNumber).append('|')
        append(phase.name).append('|')
        append(horizontalOwners.joinToString(",")).append('|')
        append(verticalOwners.joinToString(",")).append('|')
        append(boxOwners.joinToString(",")).append('|')
        append(scores.joinToString(","))
    }
}
