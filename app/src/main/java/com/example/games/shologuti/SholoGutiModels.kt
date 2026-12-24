package com.example.games.shologuti

import com.example.core.engine.GameMove
import com.example.core.engine.GameState
import com.example.core.engine.PlayerSeat
import com.example.core.engine.TurnPhase
import kotlinx.serialization.Serializable

@Serializable
data class SholoNode(
    val id: Int,
    val row: Int,
    val col: Int,
)

@Serializable
data class SholoJump(
    val from: Int,
    val over: Int,
    val to: Int,
)

@Serializable
data class SholoGutiRules(
    val forcedCapture: Boolean = false,
    val quickRace8: Boolean = false,
    val drawQuietPlyLimit: Int = 100,
) {
    companion object {
        const val FLAG_FORCED_CAPTURE = "sholo_forced_capture"
        const val FLAG_QUICK_RACE_8 = "sholo_quick_race_8"

        fun fromFlags(flags: Map<String, Boolean>): SholoGutiRules = SholoGutiRules(
            forcedCapture = flags[FLAG_FORCED_CAPTURE] ?: false,
            quickRace8 = flags[FLAG_QUICK_RACE_8] ?: false,
        )
    }
}

@Serializable
sealed interface SholoGutiMove : GameMove {
    @Serializable
    data class Step(val from: Int, val to: Int) : SholoGutiMove

    @Serializable
    data class Capture(val from: Int, val over: Int, val to: Int) : SholoGutiMove

    @Serializable
    data object EndChain : SholoGutiMove
}

@Serializable
data class CaptureSegment(
    val from: Int,
    val captured: Int,
    val to: Int,
)

@Serializable
data class CaptureTrail(
    val originNode: Int,
    val segments: List<CaptureSegment>,
    val moverSeatIndex: Int,
    val timestampMs: Long = 0L,
)

@Serializable
data class SholoHistorySnapshot(
    val board: List<Int>,
    val currentSeatIndex: Int,
    val turnNumber: Int,
    val phase: TurnPhase,
    val capturesBySeat: List<Int>,
    val quietPlies: Int,
    val activeChainNodeId: Int?,
    val lastFrom: Int?,
    val lastTo: Int?,
    val lastCaptureTrail: CaptureTrail? = null,
)

@Serializable
data class SholoGutiState(
    val seats: List<PlayerSeat>,
    /**
     * Length 37: -1 = empty, 0 = Seat 0 (bottom, Gold/Coral), 1 = Seat 1 (top).
     */
    val board: List<Int>,
    val capturesBySeat: List<Int>,
    val rules: SholoGutiRules,
    override val currentSeatIndex: Int,
    override val turnNumber: Int,
    override val phase: TurnPhase,
    val quietPlies: Int = 0,
    /** Non-null while the current player is mid-capture chain and can continue jumping from this node. */
    val activeChainNodeId: Int? = null,
    val lastFrom: Int? = null,
    val lastTo: Int? = null,
    val lastCaptureTrail: CaptureTrail? = null,
    val history: List<SholoHistorySnapshot> = emptyList(),
    override val turnDeadlineMs: Long = 0L,
    override val timeRemainingSec: Int = 0,
) : GameState {

    fun beadsRemaining(seatIndex: Int): Int = board.count { it == seatIndex }

    fun canonicalBoardString(): String = buildString {
        append(currentSeatIndex).append('|')
        append(turnNumber).append('|')
        append(phase.name).append('|')
        append(quietPlies).append('|')
        append(activeChainNodeId ?: -1).append('|')
        append(board.joinToString(",")).append('|')
        append(capturesBySeat.joinToString(","))
    }
}

/**
 * Exact 37-point Sholo Guti (16-bead) board graph.
 *
 * Coordinate grid: row 0..8, col 0..4
 * - Top triangle (6):    (0,0), (0,2), (0,4), (1,1), (1,2), (1,3)
 * - Central 5x5 grid (25): r in 2..6, c in 0..4
 * - Bottom triangle (6): (7,1), (7,2), (7,3), (8,0), (8,2), (8,4)
 */
object SholoTopology {
    const val GRID_ROWS = 9
    const val GRID_COLS = 5
    const val NODE_COUNT = 37
    const val BEADS_PER_PLAYER = 16

    val nodes: List<SholoNode> = buildList {
        var id = 0
        // Top triangle (6)
        val topCoords = listOf(0 to 0, 0 to 2, 0 to 4, 1 to 1, 1 to 2, 1 to 3)
        topCoords.forEach { (r, c) -> add(SholoNode(id++, r, c)) }
        // Central 5x5 grid (25)
        for (r in 2..6) {
            for (c in 0..4) {
                add(SholoNode(id++, r, c))
            }
        }
        // Bottom triangle (6)
        val bottomCoords = listOf(7 to 1, 7 to 2, 7 to 3, 8 to 0, 8 to 2, 8 to 4)
        bottomCoords.forEach { (r, c) -> add(SholoNode(id++, r, c)) }
    }

    private val coordToId: Map<Pair<Int, Int>, Int> =
        nodes.associate { (it.row to it.col) to it.id }

    fun nodeIdAt(row: Int, col: Int): Int? = coordToId[row to col]

    fun node(id: Int): SholoNode = nodes[id]

    val edges: List<Pair<Int, Int>> = buildList {
        val seen = HashSet<Long>()
        fun connect(r1: Int, c1: Int, r2: Int, c2: Int) {
            val a = coordToId[r1 to c1] ?: return
            val b = coordToId[r2 to c2] ?: return
            val lo = minOf(a, b)
            val hi = maxOf(a, b)
            val key = (lo.toLong() shl 16) or hi.toLong()
            if (seen.add(key)) {
                add(lo to hi)
            }
        }

        // Central 5x5 orthogonal + Alquerque diagonals where (r + c) is even
        for (r in 2..6) {
            for (c in 0..4) {
                if (c + 1 <= 4) connect(r, c, r, c + 1)
                if (r + 1 <= 6) connect(r, c, r + 1, c)
                if ((r + c) % 2 == 0) {
                    if (r + 1 <= 6 && c + 1 <= 4) connect(r, c, r + 1, c + 1)
                    if (r + 1 <= 6 && c - 1 >= 0) connect(r, c, r + 1, c - 1)
                }
            }
        }

        // Top triangle
        connect(0, 0, 0, 2)
        connect(0, 2, 0, 4)
        connect(1, 1, 1, 2)
        connect(1, 2, 1, 3)
        connect(0, 0, 1, 1)
        connect(1, 1, 2, 2)
        connect(0, 4, 1, 3)
        connect(1, 3, 2, 2)
        connect(0, 2, 1, 2)
        connect(1, 2, 2, 2)

        // Bottom triangle (mirrored)
        connect(8, 0, 8, 2)
        connect(8, 2, 8, 4)
        connect(7, 1, 7, 2)
        connect(7, 2, 7, 3)
        connect(8, 0, 7, 1)
        connect(7, 1, 6, 2)
        connect(8, 4, 7, 3)
        connect(7, 3, 6, 2)
        connect(8, 2, 7, 2)
        connect(7, 2, 6, 2)
    }

    val adjacency: List<List<Int>> = Array(NODE_COUNT) { mutableListOf<Int>() }.also { adj ->
        edges.forEach { (a, b) ->
            adj[a].add(b)
            adj[b].add(a)
        }
    }.map { it.sorted() }

    /**
     * All valid strictly collinear capture jumps (A -> over B -> landing C)
     * where edges (A, B) and (B, C) exist and share the exact same unit step vector (dR, dC).
     */
    val jumpsFrom: List<List<SholoJump>> = List(NODE_COUNT) { fromId ->
        val a = nodes[fromId]
        val list = mutableListOf<SholoJump>()
        for (overId in adjacency[fromId]) {
            val b = nodes[overId]
            val dr = b.row - a.row
            val dc = b.col - a.col
            for (toId in adjacency[overId]) {
                if (toId == fromId) continue
                val c = nodes[toId]
                val dr2 = c.row - b.row
                val dc2 = c.col - b.col
                if (dr == dr2 && dc == dc2) {
                    list.add(SholoJump(from = fromId, over = overId, to = toId))
                }
            }
        }
        list
    }

    fun initialBoard(): List<Int> {
        val board = MutableList(NODE_COUNT) { -1 }
        nodes.forEach { n ->
            when {
                n.row <= 3 -> board[n.id] = 1 // Top seat (16 beads)
                n.row >= 5 -> board[n.id] = 0 // Bottom seat (16 beads, moves first)
                else -> board[n.id] = -1      // Row 4 empty (5 points)
            }
        }
        return board
    }
}
