package com.example.games.dots

import com.example.core.engine.DiceRoller
import com.example.core.engine.GameEngine
import com.example.core.engine.GameId
import com.example.core.engine.GameOutcome
import com.example.core.engine.MatchMode
import com.example.core.engine.MoveEvent
import com.example.core.engine.MoveResult
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import com.example.core.engine.sha256Hex
import kotlinx.serialization.json.Json

class DotsAndBoxesEngine : GameEngine<DotsState, DotsEdgeMove> {
    override val gameId: GameId = GameId.DOTS_AND_BOXES
    override val minPlayers: Int = 2
    override val maxPlayers: Int = 4

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun initialState(
        seats: List<PlayerSeat>,
        rules: RuleConfig,
        seed: Long,
    ): DotsState {
        val activeSeats = seats.filter { it.kind != SeatKind.OFF }
            .mapIndexed { idx, seat -> seat.copy(seatIndex = idx, colorIndex = idx) }
        require(activeSeats.size in minPlayers..maxPlayers) {
            "Dots & Boxes requires $minPlayers..$maxPlayers active players, got ${activeSeats.size}"
        }
        val size = rules.dotsGridSize.coerceIn(4, 6)
        val hCount = (size + 1) * size
        val vCount = size * (size + 1)
        val bCount = size * size
        return DotsState(
            size = size,
            seats = activeSeats,
            horizontalOwners = List(hCount) { -1 },
            verticalOwners = List(vCount) { -1 },
            boxOwners = List(bCount) { -1 },
            scores = List(activeSeats.size) { 0 },
            currentSeatIndex = 0,
            turnNumber = 1,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
    }

    override fun legalMoves(state: DotsState, seatIndex: Int): List<DotsEdgeMove> {
        if (state.phase == TurnPhase.FINISHED) return emptyList()
        if (seatIndex != state.currentSeatIndex) return emptyList()
        val moves = ArrayList<DotsEdgeMove>(state.totalEdges() - state.claimedEdgeCount())
        for (r in 0..state.size) {
            for (c in 0 until state.size) {
                if (state.horizontalOwners[state.hIndex(r, c)] < 0) {
                    moves.add(DotsEdgeMove(EdgeOrientation.HORIZONTAL, r, c))
                }
            }
        }
        for (r in 0 until state.size) {
            for (c in 0..state.size) {
                if (state.verticalOwners[state.vIndex(r, c)] < 0) {
                    moves.add(DotsEdgeMove(EdgeOrientation.VERTICAL, r, c))
                }
            }
        }
        return moves
    }

    override fun applyMove(
        state: DotsState,
        seatIndex: Int,
        move: DotsEdgeMove,
        rng: DiceRoller?,
    ): MoveResult<DotsState> {
        if (state.phase == TurnPhase.FINISHED) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "MATCH_FINISHED")
        }
        if (seatIndex != state.currentSeatIndex) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_YOUR_TURN")
        }
        if (!state.isEdgeInBounds(move.orientation, move.row, move.col)) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "OUT_OF_BOUNDS")
        }
        if (state.isEdgeClaimed(move.orientation, move.row, move.col)) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "EDGE_ALREADY_CLAIMED")
        }

        val hOwners = state.horizontalOwners.toMutableList()
        val vOwners = state.verticalOwners.toMutableList()
        when (move.orientation) {
            EdgeOrientation.HORIZONTAL -> hOwners[state.hIndex(move.row, move.col)] = seatIndex
            EdgeOrientation.VERTICAL -> vOwners[state.vIndex(move.row, move.col)] = seatIndex
        }

        val boxes = state.boxOwners.toMutableList()
        val scores = state.scores.toMutableList()
        val claimedIndices = mutableListOf<Int>()

        for ((br, bc) in state.adjacentBoxes(move)) {
            val bIdx = state.boxIndex(br, bc)
            if (boxes[bIdx] < 0) {
                val top = hOwners[state.hIndex(br, bc)] >= 0
                val bottom = hOwners[state.hIndex(br + 1, bc)] >= 0
                val left = vOwners[state.vIndex(br, bc)] >= 0
                val right = vOwners[state.vIndex(br, bc + 1)] >= 0
                if (top && bottom && left && right) {
                    boxes[bIdx] = seatIndex
                    scores[seatIndex] = scores[seatIndex] + 1
                    claimedIndices.add(bIdx)
                }
            }
        }

        val bonusTurn = claimedIndices.isNotEmpty()
        val allClaimed = boxes.all { it >= 0 }
        val nextSeat = if (bonusTurn || allClaimed) {
            seatIndex
        } else {
            (seatIndex + 1) % state.seats.size
        }
        val nextPhase = when {
            allClaimed -> TurnPhase.FINISHED
            bonusTurn -> TurnPhase.BONUS_TURN
            else -> TurnPhase.WAITING_FOR_MOVE
        }

        val historyEntry = DotsHistoryEntry(
            orientation = move.orientation,
            row = move.row,
            col = move.col,
            seatIndex = seatIndex,
            claimedBoxes = claimedIndices,
            previousTurnNumber = state.turnNumber,
            previousPhase = state.phase,
            previousLastEdge = state.lastEdge,
            previousLastBoxes = state.lastClaimedBoxes,
        )

        val newState = state.copy(
            horizontalOwners = hOwners,
            verticalOwners = vOwners,
            boxOwners = boxes,
            scores = scores,
            currentSeatIndex = nextSeat,
            turnNumber = state.turnNumber + 1,
            phase = nextPhase,
            lastEdge = move,
            lastClaimedBoxes = claimedIndices,
            history = state.history + historyEntry,
        )

        val events = buildList {
            add(MoveEvent(type = "EDGE_CLAIMED", seatIndex = seatIndex))
            if (claimedIndices.isNotEmpty()) {
                add(MoveEvent(type = "BOX_CLAIMED", value = claimedIndices.size, seatIndex = seatIndex))
            }
            if (allClaimed) {
                add(MoveEvent(type = "GAME_OVER", seatIndex = seatIndex))
            }
        }

        return MoveResult(
            newState = newState,
            nextSeatIndex = nextSeat,
            bonusTurn = bonusTurn && !allClaimed,
            events = events,
            accepted = true,
        )
    }

    override fun isTerminal(state: DotsState): GameOutcome? {
        if (state.boxOwners.any { it < 0 }) return null
        val maxScore = state.scores.maxOrNull() ?: 0
        val winners = state.scores.mapIndexedNotNull { idx, score ->
            if (score == maxScore) idx else null
        }
        return GameOutcome(
            winnerSeats = winners,
            isDraw = winners.size > 1,
            scores = state.scores,
            reason = if (winners.size > 1) "TIE" else "COMPLETED",
        )
    }

    override fun canUndo(state: DotsState, mode: MatchMode): Boolean {
        if (!mode.supportsUndo) return false
        return state.history.isNotEmpty()
    }

    override fun undo(state: DotsState): DotsState? {
        val last = state.history.lastOrNull() ?: return null
        val hOwners = state.horizontalOwners.toMutableList()
        val vOwners = state.verticalOwners.toMutableList()
        when (last.orientation) {
            EdgeOrientation.HORIZONTAL -> hOwners[state.hIndex(last.row, last.col)] = -1
            EdgeOrientation.VERTICAL -> vOwners[state.vIndex(last.row, last.col)] = -1
        }
        val boxes = state.boxOwners.toMutableList()
        val scores = state.scores.toMutableList()
        for (bIdx in last.claimedBoxes) {
            boxes[bIdx] = -1
        }
        if (last.claimedBoxes.isNotEmpty()) {
            scores[last.seatIndex] = (scores[last.seatIndex] - last.claimedBoxes.size).coerceAtLeast(0)
        }
        return state.copy(
            horizontalOwners = hOwners,
            verticalOwners = vOwners,
            boxOwners = boxes,
            scores = scores,
            currentSeatIndex = last.seatIndex,
            turnNumber = last.previousTurnNumber,
            phase = if (last.previousPhase == TurnPhase.FINISHED) TurnPhase.WAITING_FOR_MOVE else last.previousPhase,
            lastEdge = last.previousLastEdge,
            lastClaimedBoxes = last.previousLastBoxes,
            history = state.history.dropLast(1),
        )
    }

    override fun stateChecksum(state: DotsState): String = sha256Hex(state.canonicalBoardString())

    override fun serialize(state: DotsState): String = json.encodeToString(state)

    override fun deserialize(json: String): DotsState = this.json.decodeFromString(json)
}
