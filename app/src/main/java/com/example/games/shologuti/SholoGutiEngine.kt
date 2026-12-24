package com.example.games.shologuti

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

class SholoGutiEngine : GameEngine<SholoGutiState, SholoGutiMove> {
    override val gameId: GameId = GameId.SHOLO_GUTI
    override val minPlayers: Int = 2
    override val maxPlayers: Int = 2

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun initialState(
        seats: List<PlayerSeat>,
        rules: RuleConfig,
        seed: Long,
    ): SholoGutiState {
        val activeRaw = seats.filter { it.kind != SeatKind.OFF }
        require(activeRaw.size == 2) {
            "Sholo Guti requires exactly 2 active players, got ${activeRaw.size}"
        }
        // Seat 0 = bottom (Gold #E2BE78 matches mockup), Seat 1 = top (Coral #D96B59 matches mockup).
        val activeSeats = activeRaw.mapIndexed { idx, seat ->
            seat.copy(
                seatIndex = idx,
                colorIndex = idx,
            )
        }
        val sholoRules = SholoGutiRules.fromFlags(rules.flags)
        return SholoGutiState(
            seats = activeSeats,
            board = SholoTopology.initialBoard(),
            capturesBySeat = listOf(0, 0),
            rules = sholoRules,
            currentSeatIndex = 0,
            turnNumber = 1,
            phase = TurnPhase.WAITING_FOR_MOVE,
            quietPlies = 0,
            activeChainNodeId = null,
        )
    }

    override fun legalMoves(state: SholoGutiState, seatIndex: Int): List<SholoGutiMove> {
        if (state.phase == TurnPhase.FINISHED) return emptyList()
        if (seatIndex != state.currentSeatIndex) return emptyList()

        val opponent = 1 - seatIndex

        // Mid-chain capture continuation
        val chainNode = state.activeChainNodeId
        if (chainNode != null) {
            val followUps = capturesFromNode(state.board, chainNode, seatIndex, opponent)
            if (followUps.isEmpty()) return listOf(SholoGutiMove.EndChain)
            return if (state.rules.forcedCapture) {
                followUps
            } else {
                followUps + SholoGutiMove.EndChain
            }
        }

        val captures = allCapturesForSeat(state.board, seatIndex)
        if (state.rules.forcedCapture && captures.isNotEmpty()) {
            return captures
        }

        val steps = allStepsForSeat(state.board, seatIndex)
        return captures + steps
    }

    fun legalMovesFromNode(state: SholoGutiState, nodeId: Int): List<SholoGutiMove> {
        if (state.phase == TurnPhase.FINISHED) return emptyList()
        val seat = state.currentSeatIndex
        if (state.board.getOrNull(nodeId) != seat) return emptyList()
        return legalMoves(state, seat).filter { move ->
            when (move) {
                is SholoGutiMove.Step -> move.from == nodeId
                is SholoGutiMove.Capture -> move.from == nodeId
                SholoGutiMove.EndChain -> false
            }
        }
    }

    fun hasAnyLegalMove(board: List<Int>, seatIndex: Int, forcedCapture: Boolean): Boolean {
        if (allCapturesForSeat(board, seatIndex).isNotEmpty()) return true
        return !forcedCapture && allStepsForSeat(board, seatIndex).isNotEmpty()
    }

    private fun capturesFromNode(
        board: List<Int>,
        nodeId: Int,
        seatIndex: Int,
        opponent: Int,
    ): List<SholoGutiMove.Capture> {
        if (board[nodeId] != seatIndex) return emptyList()
        return SholoTopology.jumpsFrom[nodeId].mapNotNull { jump ->
            if (board[jump.over] == opponent && board[jump.to] == -1) {
                SholoGutiMove.Capture(jump.from, jump.over, jump.to)
            } else {
                null
            }
        }
    }

    private fun allCapturesForSeat(board: List<Int>, seatIndex: Int): List<SholoGutiMove.Capture> {
        val opponent = 1 - seatIndex
        val result = mutableListOf<SholoGutiMove.Capture>()
        for (id in 0 until SholoTopology.NODE_COUNT) {
            if (board[id] == seatIndex) {
                result.addAll(capturesFromNode(board, id, seatIndex, opponent))
            }
        }
        return result
    }

    private fun allStepsForSeat(board: List<Int>, seatIndex: Int): List<SholoGutiMove.Step> {
        val result = mutableListOf<SholoGutiMove.Step>()
        for (id in 0 until SholoTopology.NODE_COUNT) {
            if (board[id] == seatIndex) {
                for (nb in SholoTopology.adjacency[id]) {
                    if (board[nb] == -1) {
                        result.add(SholoGutiMove.Step(id, nb))
                    }
                }
            }
        }
        return result
    }

    override fun applyMove(
        state: SholoGutiState,
        seatIndex: Int,
        move: SholoGutiMove,
        rng: DiceRoller?,
    ): MoveResult<SholoGutiState> {
        if (state.phase == TurnPhase.FINISHED) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "MATCH_FINISHED")
        }
        if (seatIndex != state.currentSeatIndex) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_YOUR_TURN")
        }
        val legal = legalMoves(state, seatIndex)
        if (move !in legal) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "ILLEGAL_MOVE")
        }

        val snap = snapshotOf(state)
        return when (move) {
            is SholoGutiMove.Step -> applyStep(state, seatIndex, move, snap)
            is SholoGutiMove.Capture -> applyCapture(state, seatIndex, move, snap)
            SholoGutiMove.EndChain -> applyEndChain(state, seatIndex, snap)
        }
    }

    private fun applyStep(
        state: SholoGutiState,
        seatIndex: Int,
        move: SholoGutiMove.Step,
        snap: SholoHistorySnapshot,
    ): MoveResult<SholoGutiState> {
        val nextBoard = state.board.toMutableList()
        nextBoard[move.from] = -1
        nextBoard[move.to] = seatIndex

        val nextSeat = 1 - seatIndex
        val nextQuiet = state.quietPlies + 1
        val intermediate = state.copy(
            board = nextBoard,
            currentSeatIndex = nextSeat,
            turnNumber = state.turnNumber + 1,
            quietPlies = nextQuiet,
            activeChainNodeId = null,
            lastFrom = move.from,
            lastTo = move.to,
            lastCaptureTrail = null,
            history = state.history + snap,
        )
        val outcome = isTerminal(intermediate)
        val finalState = if (outcome != null) {
            intermediate.copy(phase = TurnPhase.FINISHED)
        } else {
            intermediate
        }
        val events = mutableListOf(MoveEvent("STEP", move.to, seatIndex))
        if (outcome != null) events.add(MoveEvent("GAME_OVER", seatIndex = seatIndex))
        return MoveResult(finalState, nextSeat, bonusTurn = false, events = events, accepted = true)
    }

    private fun applyCapture(
        state: SholoGutiState,
        seatIndex: Int,
        move: SholoGutiMove.Capture,
        snap: SholoHistorySnapshot,
    ): MoveResult<SholoGutiState> {
        val opponent = 1 - seatIndex
        val nextBoard = state.board.toMutableList()
        nextBoard[move.from] = -1
        nextBoard[move.over] = -1
        nextBoard[move.to] = seatIndex

        val nextCaptures = state.capturesBySeat.toMutableList()
        nextCaptures[seatIndex] = nextCaptures[seatIndex] + 1

        val nextSegment = CaptureSegment(from = move.from, captured = move.over, to = move.to)
        val updatedTrail = if (state.activeChainNodeId != null &&
            state.lastCaptureTrail != null &&
            state.lastCaptureTrail.moverSeatIndex == seatIndex
        ) {
            state.lastCaptureTrail.copy(
                segments = state.lastCaptureTrail.segments + nextSegment,
                timestampMs = System.currentTimeMillis(),
            )
        } else {
            CaptureTrail(
                originNode = move.from,
                segments = listOf(nextSegment),
                moverSeatIndex = seatIndex,
                timestampMs = System.currentTimeMillis(),
            )
        }

        // Check immediate win (opponent eliminated or quick-race 8 reached)
        val opponentBeads = nextBoard.count { it == opponent }
        val reachedQuickRace = state.rules.quickRace8 && nextCaptures[seatIndex] >= 8
        if (opponentBeads == 0 || reachedQuickRace) {
            val wonState = state.copy(
                board = nextBoard,
                capturesBySeat = nextCaptures,
                phase = TurnPhase.FINISHED,
                quietPlies = 0,
                activeChainNodeId = null,
                lastFrom = move.from,
                lastTo = move.to,
                lastCaptureTrail = updatedTrail,
                history = state.history + snap,
            )
            return MoveResult(
                newState = wonState,
                nextSeatIndex = seatIndex,
                bonusTurn = false,
                events = listOf(MoveEvent("CAPTURE", move.over, seatIndex), MoveEvent("GAME_OVER", seatIndex = seatIndex)),
                accepted = true,
            )
        }

        // Can this same bead continue capturing?
        val followUps = capturesFromNode(nextBoard, move.to, seatIndex, opponent)
        if (followUps.isNotEmpty()) {
            val chainState = state.copy(
                board = nextBoard,
                capturesBySeat = nextCaptures,
                currentSeatIndex = seatIndex,
                quietPlies = 0,
                activeChainNodeId = move.to,
                lastFrom = move.from,
                lastTo = move.to,
                lastCaptureTrail = updatedTrail,
                history = state.history + snap,
            )
            return MoveResult(
                newState = chainState,
                nextSeatIndex = seatIndex,
                bonusTurn = true,
                events = listOf(MoveEvent("CAPTURE", move.over, seatIndex), MoveEvent("CHAIN_AVAILABLE", move.to, seatIndex)),
                accepted = true,
            )
        }

        // Turn finishes normally
        val intermediate = state.copy(
            board = nextBoard,
            capturesBySeat = nextCaptures,
            currentSeatIndex = opponent,
            turnNumber = state.turnNumber + 1,
            quietPlies = 0,
            activeChainNodeId = null,
            lastFrom = move.from,
            lastTo = move.to,
            lastCaptureTrail = updatedTrail,
            history = state.history + snap,
        )
        val outcome = isTerminal(intermediate)
        val finalState = if (outcome != null) intermediate.copy(phase = TurnPhase.FINISHED) else intermediate
        val events = mutableListOf(MoveEvent("CAPTURE", move.over, seatIndex))
        if (outcome != null) events.add(MoveEvent("GAME_OVER", seatIndex = seatIndex))
        return MoveResult(finalState, opponent, bonusTurn = false, events = events, accepted = true)
    }

    private fun applyEndChain(
        state: SholoGutiState,
        seatIndex: Int,
        snap: SholoHistorySnapshot,
    ): MoveResult<SholoGutiState> {
        val nextSeat = 1 - seatIndex
        val intermediate = state.copy(
            currentSeatIndex = nextSeat,
            turnNumber = state.turnNumber + 1,
            activeChainNodeId = null,
            history = state.history + snap,
        )
        val outcome = isTerminal(intermediate)
        val finalState = if (outcome != null) intermediate.copy(phase = TurnPhase.FINISHED) else intermediate
        return MoveResult(
            newState = finalState,
            nextSeatIndex = nextSeat,
            bonusTurn = false,
            events = listOf(MoveEvent("END_CHAIN", seatIndex = seatIndex)),
            accepted = true,
        )
    }

    override fun isTerminal(state: SholoGutiState): GameOutcome? {
        val c0 = state.capturesBySeat[0]
        val c1 = state.capturesBySeat[1]
        val b0 = state.beadsRemaining(0)
        val b1 = state.beadsRemaining(1)

        if (b1 == 0 || (state.rules.quickRace8 && c0 >= 8)) {
            return GameOutcome(listOf(0), isDraw = false, scores = listOf(c0, c1), reason = if (b1 == 0) "ELIMINATION" else "QUICK_RACE")
        }
        if (b0 == 0 || (state.rules.quickRace8 && c1 >= 8)) {
            return GameOutcome(listOf(1), isDraw = false, scores = listOf(c0, c1), reason = if (b0 == 0) "ELIMINATION" else "QUICK_RACE")
        }
        if (state.quietPlies >= state.rules.drawQuietPlyLimit) {
            return GameOutcome(emptyList(), isDraw = true, scores = listOf(c0, c1), reason = "QUIET_PLY_DRAW")
        }

        // Blockade win: current seat has no legal moves at all
        if (state.activeChainNodeId == null && !hasAnyLegalMove(state.board, state.currentSeatIndex, state.rules.forcedCapture)) {
            val winner = 1 - state.currentSeatIndex
            return GameOutcome(listOf(winner), isDraw = false, scores = listOf(c0, c1), reason = "BLOCKADE")
        }
        return null
    }

    override fun canUndo(state: SholoGutiState, mode: MatchMode): Boolean =
        mode.supportsUndo && state.history.isNotEmpty()

    override fun undo(state: SholoGutiState): SholoGutiState? {
        val prev = state.history.lastOrNull() ?: return null
        return state.copy(
            board = prev.board,
            currentSeatIndex = prev.currentSeatIndex,
            turnNumber = prev.turnNumber,
            phase = if (prev.phase == TurnPhase.FINISHED) TurnPhase.WAITING_FOR_MOVE else prev.phase,
            capturesBySeat = prev.capturesBySeat,
            quietPlies = prev.quietPlies,
            activeChainNodeId = prev.activeChainNodeId,
            lastFrom = prev.lastFrom,
            lastTo = prev.lastTo,
            lastCaptureTrail = prev.lastCaptureTrail,
            history = state.history.dropLast(1),
        )
    }

    override fun stateChecksum(state: SholoGutiState): String = sha256Hex(state.canonicalBoardString())

    override fun serialize(state: SholoGutiState): String = json.encodeToString(state)

    override fun deserialize(json: String): SholoGutiState = this.json.decodeFromString(json)

    private fun snapshotOf(state: SholoGutiState): SholoHistorySnapshot = SholoHistorySnapshot(
        board = state.board.toList(),
        currentSeatIndex = state.currentSeatIndex,
        turnNumber = state.turnNumber,
        phase = state.phase,
        capturesBySeat = state.capturesBySeat.toList(),
        quietPlies = state.quietPlies,
        activeChainNodeId = state.activeChainNodeId,
        lastFrom = state.lastFrom,
        lastTo = state.lastTo,
        lastCaptureTrail = state.lastCaptureTrail,
    )
}
