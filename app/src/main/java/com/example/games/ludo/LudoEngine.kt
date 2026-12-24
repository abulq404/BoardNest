package com.example.games.ludo

import com.example.core.engine.CommitRevealDie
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

class LudoEngine : GameEngine<LudoState, LudoMove> {
    override val gameId: GameId = GameId.LUDO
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
    ): LudoState {
        val activeRaw = seats.filter { it.kind != SeatKind.OFF }
        require(activeRaw.size in minPlayers..maxPlayers) {
            "Ludo requires $minPlayers..$maxPlayers active players, got ${activeRaw.size}"
        }
        val corners = LudoState.cornersForPlayerCount(activeRaw.size)
        val activeSeats = activeRaw.mapIndexed { idx, seat ->
            seat.copy(
                seatIndex = idx,
                colorIndex = LudoState.paletteColorIndexForCorner(corners[idx]),
            )
        }
        val ludoRules = LudoRules.fromFlags(rules.flags)
        return LudoState(
            seats = activeSeats,
            seatCorners = corners,
            tokenProgress = List(activeSeats.size) { List(LudoState.TOKENS_PER_SEAT) { -1 } },
            hasCutBySeat = List(activeSeats.size) { false },
            capturesBySeat = List(activeSeats.size) { 0 },
            rules = ludoRules,
            currentSeatIndex = 0,
            turnNumber = 1,
            phase = TurnPhase.WAITING_FOR_ROLL,
        )
    }

    override fun legalMoves(state: LudoState, seatIndex: Int): List<LudoMove> {
        if (state.phase == TurnPhase.FINISHED) return emptyList()
        if (seatIndex != state.currentSeatIndex) return emptyList()

        return when (state.phase) {
            TurnPhase.WAITING_FOR_ROLL -> listOf(LudoMove.RollDie)
            TurnPhase.WAITING_FOR_MOVE -> {
                val roll = state.currentRoll ?: return emptyList()
                val movable = (0 until LudoState.TOKENS_PER_SEAT).filter { tIdx ->
                    canMoveToken(state, seatIndex, tIdx, roll)
                }.map { LudoMove.MoveToken(it) }
                if (movable.isEmpty()) listOf(LudoMove.SkipTurn) else movable
            }
            else -> emptyList()
        }
    }

    fun canMoveToken(state: LudoState, seatIndex: Int, tokenIndex: Int, roll: Int): Boolean {
        val currentP = state.tokenProgress[seatIndex][tokenIndex]
        if (currentP == LudoState.HOME_PROGRESS) return false

        // Leaving yard
        if (currentP < 0) {
            val canExit = roll == 6 || (state.rules.exitOnOneOrSix && roll == 1)
            if (!canExit) return false
            val targetTrack = state.outerTrackIndex(seatIndex, 0)
            return !isBlockedByOpponent(state, seatIndex, targetTrack)
        }

        val targetP = currentP + roll
        if (targetP > LudoState.HOME_PROGRESS) return false // Exact roll to finish

        // Must cut before entering home lane (if enabled)
        if (targetP > 50 && state.rules.mustCutBeforeHomeLane && !state.hasCutBySeat[seatIndex]) {
            return false
        }

        // Check blockades along every outer-track square strictly after currentP up to min(targetP, 50)
        if (state.rules.blockadeEnabled) {
            val lastOuterStep = minOf(targetP, 50)
            for (step in (currentP + 1)..lastOuterStep) {
                if (step < 0) continue
                val trackIdx = state.outerTrackIndex(seatIndex, step)
                if (isBlockedByOpponent(state, seatIndex, trackIdx)) return false
                if (!state.rules.ownTokensCanPassOwnBlock && isBlockedBySelf(state, seatIndex, trackIdx)) {
                    return false
                }
            }
        }
        return true
    }

    fun isBlockedByOpponent(state: LudoState, movingSeat: Int, trackIndex: Int): Boolean {
        if (!state.rules.blockadeEnabled) return false
        if (trackIndex in LudoState.SAFE_STAR_INDICES) return false
        for (other in state.seats.indices) {
            if (other == movingSeat) continue
            val count = state.tokenProgress[other].count { p ->
                p in 0..50 && state.outerTrackIndex(other, p) == trackIndex
            }
            if (count >= 2) return true
        }
        return false
    }

    private fun isBlockedBySelf(state: LudoState, seat: Int, trackIndex: Int): Boolean {
        if (trackIndex in LudoState.SAFE_STAR_INDICES) return false
        return state.tokenProgress[seat].count { p ->
            p in 0..50 && state.outerTrackIndex(seat, p) == trackIndex
        } >= 2
    }

    fun isBlockadeAt(state: LudoState, seatIndex: Int, trackIndex: Int): Boolean {
        if (!state.rules.blockadeEnabled || trackIndex in LudoState.SAFE_STAR_INDICES) return false
        return state.tokenProgress[seatIndex].count { p ->
            p in 0..50 && state.outerTrackIndex(seatIndex, p) == trackIndex
        } >= 2
    }

    override fun applyMove(
        state: LudoState,
        seatIndex: Int,
        move: LudoMove,
        rng: DiceRoller?,
    ): MoveResult<LudoState> {
        if (state.phase == TurnPhase.FINISHED) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "MATCH_FINISHED")
        }
        if (seatIndex != state.currentSeatIndex) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_YOUR_TURN")
        }

        return when (move) {
            LudoMove.RollDie -> applyRoll(state, seatIndex, rng)
            is LudoMove.MoveToken -> applyTokenMove(state, seatIndex, move.tokenIndex)
            LudoMove.SkipTurn -> applySkip(state, seatIndex)
        }
    }

    private fun applyRoll(
        state: LudoState,
        seatIndex: Int,
        rng: DiceRoller?,
    ): MoveResult<LudoState> {
        if (state.phase != TurnPhase.WAITING_FOR_ROLL) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_ROLL_PHASE")
        }

        val auditDie = CommitRevealDie()
        val rollValue = rng?.rollDie(6) ?: auditDie.rollDie(6)
        require(rollValue in 1..6) { "Die roll must be in 1..6, got $rollValue" }

        val turnSeq = state.turnNumber.toLong()
        val (commitment, reveal) = auditDie.commit(turnSeq, rollValue)
        val verified = CommitRevealDie.verify(commitment, reveal)
        val audit = LudoDiceAudit(turnSeq, commitment.hashHex, rollValue, reveal.nonceHex, verified)

        val newStreak = if (rollValue == 6) state.consecutiveSixes + 1 else 0
        val savedStreakProgress = if (rollValue == 6 && state.consecutiveSixes == 0) {
            state.tokenProgress.map { it.toList() }
        } else {
            state.streakSnapshotProgress
        }
        val savedStreakHasCut = if (rollValue == 6 && state.consecutiveSixes == 0) {
            state.hasCutBySeat.toList()
        } else {
            state.streakSnapshotHasCut
        }

        // Three consecutive sixes void the turn (and optionally revert entire streak).
        if (newStreak >= 3) {
            val revertedProgress = if (state.rules.tripleSixCancelsAllThree && state.streakSnapshotProgress != null) {
                state.streakSnapshotProgress
            } else {
                state.tokenProgress
            }
            val revertedCut = if (state.rules.tripleSixCancelsAllThree && state.streakSnapshotHasCut != null) {
                state.streakSnapshotHasCut
            } else {
                state.hasCutBySeat
            }
            val nextSeat = (seatIndex + 1) % state.seats.size
            val newState = state.copy(
                tokenProgress = revertedProgress,
                hasCutBySeat = revertedCut,
                currentSeatIndex = nextSeat,
                turnNumber = state.turnNumber + 1,
                phase = TurnPhase.WAITING_FOR_ROLL,
                currentRoll = rollValue,
                consecutiveSixes = 0,
                streakSnapshotProgress = null,
                streakSnapshotHasCut = null,
                statusCode = "TRIPLE_SIX",
                diceAudits = state.diceAudits + audit,
                history = state.history + snapshotOf(state),
            )
            return MoveResult(
                newState = newState,
                nextSeatIndex = nextSeat,
                bonusTurn = false,
                events = listOf(MoveEvent("DIE_ROLLED", rollValue, seatIndex), MoveEvent("TRIPLE_SIX", seatIndex = seatIndex)),
                accepted = true,
            )
        }

        val tempState = state.copy(
            currentRoll = rollValue,
            consecutiveSixes = newStreak,
            streakSnapshotProgress = savedStreakProgress,
            streakSnapshotHasCut = savedStreakHasCut,
            phase = TurnPhase.WAITING_FOR_MOVE,
            statusCode = null,
            diceAudits = state.diceAudits + audit,
            history = state.history + snapshotOf(state),
        )
        val hasAnyLegal = (0 until LudoState.TOKENS_PER_SEAT).any { canMoveToken(tempState, seatIndex, it, rollValue) }
        val finalState = if (!hasAnyLegal) {
            tempState.copy(statusCode = "NO_MOVES")
        } else {
            tempState
        }

        return MoveResult(
            newState = finalState,
            nextSeatIndex = seatIndex,
            bonusTurn = false,
            events = listOf(MoveEvent("DIE_ROLLED", rollValue, seatIndex)),
            accepted = true,
        )
    }

    private fun applyTokenMove(
        state: LudoState,
        seatIndex: Int,
        tokenIndex: Int,
    ): MoveResult<LudoState> {
        if (state.phase != TurnPhase.WAITING_FOR_MOVE) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_MOVE_PHASE")
        }
        val roll = state.currentRoll ?: return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NO_ROLL")
        if (tokenIndex !in 0 until LudoState.TOKENS_PER_SEAT) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "INVALID_TOKEN")
        }
        if (!canMoveToken(state, seatIndex, tokenIndex, roll)) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "ILLEGAL_MOVE")
        }

        val progress = state.tokenProgress.map { it.toMutableList() }
        val hasCut = state.hasCutBySeat.toMutableList()
        val captures = state.capturesBySeat.toMutableList()

        val oldP = progress[seatIndex][tokenIndex]
        val newP = if (oldP < 0) 0 else oldP + roll
        progress[seatIndex][tokenIndex] = newP

        var captured = false
        var reachedHome = false
        val events = mutableListOf(MoveEvent("TOKEN_MOVED", newP, seatIndex))

        if (newP == LudoState.HOME_PROGRESS) {
            reachedHome = true
            events.add(MoveEvent("TOKEN_HOME", tokenIndex, seatIndex))
        } else if (newP in 0..50) {
            val destTrack = state.outerTrackIndex(seatIndex, newP)
            if (destTrack !in LudoState.SAFE_STAR_INDICES) {
                for (other in state.seats.indices) {
                    if (other == seatIndex) continue
                    val matchingTokens = progress[other].indices.filter { otherT ->
                        val op = progress[other][otherT]
                        op in 0..50 && state.outerTrackIndex(other, op) == destTrack
                    }
                    // Lone opponent token gets captured (sent back to yard).
                    if (matchingTokens.size == 1) {
                        progress[other][matchingTokens.first()] = -1
                        hasCut[seatIndex] = true
                        captures[seatIndex] = captures[seatIndex] + 1
                        captured = true
                        events.add(MoveEvent("CAPTURE", other, seatIndex))
                    }
                }
            }
        }

        val allHome = progress[seatIndex].all { it == LudoState.HOME_PROGRESS }
        val getsBonusRoll = !allHome && (
            roll == 6 ||
                (captured && state.rules.bonusRollOnCut) ||
                (reachedHome && state.rules.bonusRollOnHome)
            )

        val nextSeat = if (allHome || getsBonusRoll) {
            seatIndex
        } else {
            (seatIndex + 1) % state.seats.size
        }
        val nextPhase = if (allHome) TurnPhase.FINISHED else TurnPhase.WAITING_FOR_ROLL
        val statusCode = when {
            allHome -> "WINNER"
            captured -> "CAPTURED"
            reachedHome -> "HOME"
            else -> null
        }

        val newState = state.copy(
            tokenProgress = progress,
            hasCutBySeat = hasCut,
            capturesBySeat = captures,
            currentSeatIndex = nextSeat,
            turnNumber = state.turnNumber + 1,
            phase = nextPhase,
            currentRoll = if (allHome) roll else null,
            consecutiveSixes = if (roll == 6 && getsBonusRoll) state.consecutiveSixes else 0,
            streakSnapshotProgress = if (roll == 6 && getsBonusRoll) state.streakSnapshotProgress else null,
            streakSnapshotHasCut = if (roll == 6 && getsBonusRoll) state.streakSnapshotHasCut else null,
            lastMovedSeat = seatIndex,
            lastMovedToken = tokenIndex,
            statusCode = statusCode,
            history = state.history + snapshotOf(state),
        )
        if (allHome) {
            events.add(MoveEvent("GAME_OVER", seatIndex = seatIndex))
        }
        return MoveResult(
            newState = newState,
            nextSeatIndex = nextSeat,
            bonusTurn = getsBonusRoll,
            events = events,
            accepted = true,
        )
    }

    private fun applySkip(state: LudoState, seatIndex: Int): MoveResult<LudoState> {
        if (state.phase != TurnPhase.WAITING_FOR_MOVE) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_MOVE_PHASE")
        }
        val roll = state.currentRoll ?: return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NO_ROLL")
        val hasAnyLegal = (0 until LudoState.TOKENS_PER_SEAT).any { canMoveToken(state, seatIndex, it, roll) }
        if (hasAnyLegal) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "HAS_LEGAL_MOVES")
        }
        val nextSeat = (seatIndex + 1) % state.seats.size
        val newState = state.copy(
            currentSeatIndex = nextSeat,
            turnNumber = state.turnNumber + 1,
            phase = TurnPhase.WAITING_FOR_ROLL,
            currentRoll = null,
            consecutiveSixes = 0,
            streakSnapshotProgress = null,
            streakSnapshotHasCut = null,
            statusCode = null,
            history = state.history + snapshotOf(state),
        )
        return MoveResult(newState, nextSeat, bonusTurn = false, events = listOf(MoveEvent("TURN_SKIPPED", seatIndex = seatIndex)))
    }

    override fun isTerminal(state: LudoState): GameOutcome? {
        val winner = state.seats.indices.firstOrNull { seatIdx ->
            state.homeCount(seatIdx) == LudoState.TOKENS_PER_SEAT
        } ?: return null
        return GameOutcome(
            winnerSeats = listOf(winner),
            isDraw = false,
            scores = state.seats.indices.map { state.homeCount(it) },
            reason = "ALL_HOME",
        )
    }

    override fun canUndo(state: LudoState, mode: MatchMode): Boolean =
        mode.supportsUndo && state.history.isNotEmpty()

    override fun undo(state: LudoState): LudoState? {
        val prev = state.history.lastOrNull() ?: return null
        return state.copy(
            tokenProgress = prev.tokenProgress,
            hasCutBySeat = prev.hasCutBySeat,
            capturesBySeat = prev.capturesBySeat,
            currentSeatIndex = prev.currentSeatIndex,
            turnNumber = prev.turnNumber,
            phase = if (prev.phase == TurnPhase.FINISHED) TurnPhase.WAITING_FOR_ROLL else prev.phase,
            currentRoll = prev.currentRoll,
            consecutiveSixes = prev.consecutiveSixes,
            streakSnapshotProgress = prev.streakSnapshotProgress,
            streakSnapshotHasCut = prev.streakSnapshotHasCut,
            lastMovedSeat = prev.lastMovedSeat,
            lastMovedToken = prev.lastMovedToken,
            statusCode = prev.statusCode,
            history = state.history.dropLast(1),
        )
    }

    override fun stateChecksum(state: LudoState): String = sha256Hex(state.canonicalBoardString())

    override fun serialize(state: LudoState): String = json.encodeToString(state)

    override fun deserialize(json: String): LudoState = this.json.decodeFromString(json)

    private fun snapshotOf(state: LudoState): LudoHistorySnapshot = LudoHistorySnapshot(
        tokenProgress = state.tokenProgress.map { it.toList() },
        hasCutBySeat = state.hasCutBySeat.toList(),
        capturesBySeat = state.capturesBySeat.toList(),
        currentSeatIndex = state.currentSeatIndex,
        turnNumber = state.turnNumber,
        phase = state.phase,
        currentRoll = state.currentRoll,
        consecutiveSixes = state.consecutiveSixes,
        streakSnapshotProgress = state.streakSnapshotProgress?.map { it.toList() },
        streakSnapshotHasCut = state.streakSnapshotHasCut?.toList(),
        lastMovedSeat = state.lastMovedSeat,
        lastMovedToken = state.lastMovedToken,
        statusCode = state.statusCode,
    )

    companion object {
        /**
         * Returns the exact ordered sequence of board grid coordinates a token must hop across
         * when advancing from [fromProgress] to [toProgress].
         * - Leaving yard (-1 -> 0): returns a single entry containing the start square.
         * - Moving along track/lane (p -> p + roll): returns strictly `roll` intermediate squares.
         */
        fun buildStepPath(
            corner: Int,
            tokenIndex: Int,
            fromProgress: Int,
            toProgress: Int,
        ): List<GridCoord> {
            if (toProgress <= fromProgress) return emptyList()
            if (fromProgress < 0) {
                return listOf(LudoState.coordinateForProgress(corner, tokenIndex, toProgress))
            }
            val result = ArrayList<GridCoord>(toProgress - fromProgress)
            for (step in (fromProgress + 1)..toProgress) {
                result.add(LudoState.coordinateForProgress(corner, tokenIndex, step))
            }
            return result
        }
    }
}
