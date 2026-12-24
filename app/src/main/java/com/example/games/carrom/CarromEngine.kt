package com.example.games.carrom

import com.example.core.engine.DiceRoller
import com.example.core.engine.GameEngine
import com.example.core.engine.GameId
import com.example.core.engine.GameOutcome
import com.example.core.engine.MatchMode
import com.example.core.engine.MoveEvent
import com.example.core.engine.MoveResult
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.TurnPhase
import com.example.core.engine.sha256Hex
import kotlinx.serialization.json.Json

class CarromEngine : GameEngine<CarromState, CarromMove> {
    override val gameId: GameId = GameId.CARROM
    override val minPlayers: Int = 2
    override val maxPlayers: Int = 4

    companion object {
        const val PRESET_CLASSIC = "CLASSIC"
        const val PRESET_ICF = "OFFICIAL_ICF"
        const val PRESET_FREESTYLE = "FREESTYLE"
        const val PRESET_DISC_POOL = "DISC_POOL"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    override fun initialState(seats: List<PlayerSeat>, rules: RuleConfig, seed: Long): CarromState {
        val preset = CarromPreset.fromId(rules.variantPreset)
        val carromRules = CarromRules(preset = preset)
        val includeQueen = preset != CarromPreset.DISC_POOL
        val pieces = CarromPhysics.createInitialPieces(includeQueen)
        val seatCount = seats.size.coerceIn(2, 4)
        return CarromState(
            seats = seats.take(seatCount),
            rules = carromRules,
            pieces = pieces,
            currentSeatIndex = 0,
            turnNumber = 1,
            phase = TurnPhase.WAITING_FOR_MOVE,
            boardNumber = 1,
            scores = List(seatCount) { 0 },
            pocketedCountBySeat = List(seatCount) { 0 },
            dueCoinsBySide = listOf(0, 0),
            queenOwnerSide = null,
            queenCovered = false,
            queenPendingSeat = null,
            icfBreakAttemptsLeft = 3,
            icfBreakComplete = preset != CarromPreset.OFFICIAL_ICF,
            timeRemainingSec = carromRules.turnSeconds,
        )
    }

    override fun legalMoves(state: CarromState, seatIndex: Int): List<CarromMove> {
        if (state.phase == TurnPhase.FINISHED || state.currentSeatIndex != seatIndex) return emptyList()
        // Continuous action space: return timeout pass + sample straight shots for engine contract
        val side = state.baselineSideForSeat(seatIndex)
        val (nx, ny) = CarromGeometry.inwardNormal(side)
        return listOf(
            CarromMove.Shoot(0.5, nx, ny, 0.7),
            CarromMove.TimeoutPass,
        )
    }

    override fun applyMove(
        state: CarromState,
        seatIndex: Int,
        move: CarromMove,
        rng: DiceRoller?,
    ): MoveResult<CarromState> {
        if (state.phase == TurnPhase.FINISHED) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "GAME_ENDED")
        }
        if (seatIndex != state.currentSeatIndex) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_YOUR_TURN")
        }

        return when (move) {
            is CarromMove.TimeoutPass -> {
                // Timeout cleanly forfeits shot without foul and passes turn
                val nextSeat = (seatIndex + 1) % state.seats.size
                val returnedPieces = state.pieces.toMutableList()
                var queenOwner = state.queenOwnerSide
                var queenPending = state.queenPendingSeat
                var status = "TURN_TIMEOUT"
                // If Queen was pending cover by this seat, timeout fails cover -> return Queen
                if (state.queenPendingSeat == seatIndex && !state.queenCovered) {
                    respawnCoin(returnedPieces, CarromCoinType.QUEEN, state.baselineSideForSeat(nextSeat))
                    queenOwner = null
                    queenPending = null
                    status = "QUEEN_RETURNED"
                }
                val parked = parkStrikerAtBaseline(returnedPieces, state.baselineSideForSeat(nextSeat))
                val updated = state.copy(
                    pieces = parked,
                    currentSeatIndex = nextSeat,
                    turnNumber = state.turnNumber + 1,
                    queenOwnerSide = queenOwner,
                    queenPendingSeat = queenPending,
                    statusCode = status,
                    timeRemainingSec = state.rules.turnSeconds,
                )
                MoveResult(
                    newState = updated,
                    nextSeatIndex = nextSeat,
                    events = listOf(MoveEvent("TIMEOUT_PASS", seatIndex = seatIndex)),
                )
            }
            is CarromMove.Shoot -> applyShot(state, seatIndex, move)
        }
    }

    private fun applyShot(state: CarromState, seatIndex: Int, shot: CarromMove.Shoot): MoveResult<CarromState> {
        val side = state.baselineSideForSeat(seatIndex)
        val (sx, sy) = CarromGeometry.baselinePoint(side, shot.baselinePos)
        if (CarromPhysics.isStrikerOverlapping(state.pieces, sx, sy)) {
            return MoveResult(
                state.copy(statusCode = "INVALID_PLACEMENT"),
                state.currentSeatIndex,
                accepted = false,
                reason = "INVALID_PLACEMENT",
            )
        }

        val sim = CarromPhysics.simulateShot(
            initialPieces = state.pieces,
            strikerX = sx,
            strikerY = sy,
            dirX = shot.dirX,
            dirY = shot.dirY,
            power = shot.power,
            recordFrames = true,
        )

        return resolveShotOutcome(
            state = state,
            seatIndex = seatIndex,
            baselinePos = shot.baselinePos,
            dirX = shot.dirX,
            dirY = shot.dirY,
            power = shot.power,
            finalPieces = sim.finalPieces,
            pocketed = sim.pocketedEvents,
            touchedAnyCoin = sim.touchedAnyCoin,
            frames = sim.frames,
            playbackEvents = sim.playbackEvents,
            durationSec = sim.elapsedSeconds,
        )
    }

    /**
     * Simulates a legal shot and returns full 60 Hz playback data with an immutable
     * [CarromShotPlayback.shooterSeatIndex] locked to the shooter for the entire replay.
     * Returns null if placement overlaps or shot is illegal.
     */
    fun simulateShot(state: CarromState, seatIndex: Int, shot: CarromMove.Shoot): CarromShotPlayback? {
        if (state.phase == TurnPhase.FINISHED || seatIndex != state.currentSeatIndex) return null
        val side = state.baselineSideForSeat(seatIndex)
        val (sx, sy) = CarromGeometry.baselinePoint(side, shot.baselinePos)
        if (CarromPhysics.isStrikerOverlapping(state.pieces, sx, sy)) return null

        val sim = CarromPhysics.simulateShot(
            initialPieces = state.pieces,
            strikerX = sx,
            strikerY = sy,
            dirX = shot.dirX,
            dirY = shot.dirY,
            power = shot.power,
            recordFrames = true,
        )
        val result = resolveShotOutcome(
            state = state,
            seatIndex = seatIndex,
            baselinePos = shot.baselinePos,
            dirX = shot.dirX,
            dirY = shot.dirY,
            power = shot.power,
            finalPieces = sim.finalPieces,
            pocketed = sim.pocketedEvents,
            touchedAnyCoin = sim.touchedAnyCoin,
            frames = sim.frames,
            playbackEvents = sim.playbackEvents,
            durationSec = sim.elapsedSeconds,
        )
        return CarromShotPlayback(
            frames = sim.frames,
            finalState = result.newState,
            events = sim.playbackEvents,
            shooterSeatIndex = seatIndex,
            durationSec = sim.elapsedSeconds,
        )
    }

    /**
     * Resolves rule effects for a completed simulation. Exposed internally/publicly
     * for deterministic rule unit tests (Queen cover, fouls, ICF 22+ cap, Disc Pool, Freestyle).
     */
    fun resolveShotOutcome(
        state: CarromState,
        seatIndex: Int,
        baselinePos: Double,
        dirX: Double,
        dirY: Double,
        power: Double,
        finalPieces: List<CarromPiece>,
        pocketed: List<CarromPocketEvent>,
        touchedAnyCoin: Boolean,
        frames: List<CarromShotFrame> = emptyList(),
        playbackEvents: List<CarromPlaybackEvent> = emptyList(),
        durationSec: Double = 0.0,
    ): MoveResult<CarromState> {
        val pieces = finalPieces.toMutableList()
        val preset = state.rules.preset
        val seatCount = state.seats.size
        val nextSeatDefault = (seatIndex + 1) % seatCount
        val shooterSide = state.sideForSeat(seatIndex)

        val strikerFoul = pocketed.any { it.type == CarromCoinType.STRIKER }
        val queenPocketedNow = pocketed.any { it.type == CarromCoinType.QUEEN }
        val whitePocketedNow = pocketed.count { it.type == CarromCoinType.WHITE }
        val blackPocketedNow = pocketed.count { it.type == CarromCoinType.BLACK }

        val scores = state.scores.toMutableList()
        val pocketCounts = state.pocketedCountBySeat.toMutableList()
        val due = state.dueCoinsBySide.toMutableList()

        var queenOwnerSide = state.queenOwnerSide
        var queenCovered = state.queenCovered
        var queenPendingSeat = state.queenPendingSeat
        var icfBreakAttemptsLeft = state.icfBreakAttemptsLeft
        var icfBreakComplete = state.icfBreakComplete
        var statusCode: String? = null
        var winnerSeatsOverride: List<Int>? = null
        var endReason: String? = null
        var keepTurn = false
        val events = mutableListOf<MoveEvent>()

        val shotSummary = CarromShotSummary(
            shooterSeat = seatIndex,
            baselinePos = baselinePos,
            dirX = dirX,
            dirY = dirY,
            power = power,
            pocketed = pocketed,
            touchedAnyCoin = touchedAnyCoin,
            frames = frames,
            playbackEvents = playbackEvents,
            durationSec = durationSec,
        )

        if (preset == CarromPreset.FREESTYLE) {
            val nonQueenPocketed = whitePocketedNow + blackPocketedNow
            var gained = blackPocketedNow * 10 + whitePocketedNow * 20
            if (nonQueenPocketed > 0) pocketCounts[seatIndex] = pocketCounts[seatIndex] + nonQueenPocketed

            if (strikerFoul) {
                scores[seatIndex] = (scores[seatIndex] - 10).coerceAtLeast(0)
                statusCode = "FOUL"
                events.add(MoveEvent("FOUL", seatIndex = seatIndex))
            }

            if (queenPocketedNow) {
                if (nonQueenPocketed > 0 && !strikerFoul) {
                    // Covered immediately on same shot
                    scores[seatIndex] = scores[seatIndex] + 50
                    queenOwnerSide = seatIndex
                    queenCovered = true
                    queenPendingSeat = null
                    statusCode = "QUEEN_COVERED"
                    keepTurn = true
                } else {
                    queenOwnerSide = seatIndex
                    queenPendingSeat = seatIndex
                    queenCovered = false
                    statusCode = if (strikerFoul) "FOUL" else "QUEEN_PENDING"
                    keepTurn = !strikerFoul
                }
            } else if (queenPendingSeat == seatIndex && !queenCovered) {
                if (nonQueenPocketed > 0 && !strikerFoul) {
                    scores[seatIndex] = scores[seatIndex] + 50
                    queenCovered = true
                    queenPendingSeat = null
                    statusCode = "QUEEN_COVERED"
                    keepTurn = true
                } else {
                    respawnCoin(pieces, CarromCoinType.QUEEN, state.baselineSideForSeat(nextSeatDefault))
                    queenOwnerSide = null
                    queenPendingSeat = null
                    statusCode = "QUEEN_RETURNED"
                }
            } else if (nonQueenPocketed > 0 && !strikerFoul) {
                keepTurn = true
            }

            scores[seatIndex] = scores[seatIndex] + gained

            if (scores[seatIndex] >= state.rules.targetPointsFreestyle ||
                pieces.none { !it.pocketed && it.type != CarromCoinType.STRIKER }
            ) {
                val maxScore = scores.maxOrNull() ?: 0
                winnerSeatsOverride = scores.indices.filter { scores[it] == maxScore }
                endReason = "TARGET_SCORE"
            }
        } else {
            // Classic / Official ICF / Disc Pool
            val ownType = if (shooterSide == 0) CarromCoinType.WHITE else CarromCoinType.BLACK
            val ownPocketed = if (shooterSide == 0) whitePocketedNow else blackPocketedNow
            val oppPocketed = if (shooterSide == 0) blackPocketedNow else whitePocketedNow

            if (ownPocketed > 0) pocketCounts[seatIndex] = pocketCounts[seatIndex] + ownPocketed
            if (oppPocketed > 0) {
                val oppSeat = (0 until seatCount).firstOrNull { state.sideForSeat(it) != shooterSide } ?: nextSeatDefault
                pocketCounts[oppSeat] = pocketCounts[oppSeat] + oppPocketed
            }

            // ICF break check (up to 3 attempts to touch any coin on first board break)
            if (preset == CarromPreset.OFFICIAL_ICF && !icfBreakComplete) {
                if (touchedAnyCoin || pocketed.isNotEmpty()) {
                    icfBreakComplete = true
                } else {
                    icfBreakAttemptsLeft = (icfBreakAttemptsLeft - 1).coerceAtLeast(0)
                    if (icfBreakAttemptsLeft > 0) {
                        keepTurn = true
                        statusCode = "BREAK_RETRY"
                    } else {
                        icfBreakComplete = true
                    }
                }
            }

            // Handle striker foul penalty
            if (strikerFoul) {
                val penaltyCount = if (preset == CarromPreset.OFFICIAL_ICF && ownPocketed > 0) 2 else 1
                var returned = 0
                repeat(penaltyCount) {
                    if (respawnCoin(pieces, ownType, state.baselineSideForSeat(seatIndex))) {
                        returned++
                    } else {
                        due[shooterSide] = due[shooterSide] + 1
                    }
                }
                if (returned > 0) {
                    pocketCounts[seatIndex] = (pocketCounts[seatIndex] - returned).coerceAtLeast(0)
                }
                statusCode = "FOUL"
                events.add(MoveEvent("FOUL", seatIndex = seatIndex))
            }

            // Repay due coins if player pocketed own coin cleanly
            if (!strikerFoul && ownPocketed > 0 && due[shooterSide] > 0) {
                val repay = minOf(due[shooterSide], ownPocketed)
                repeat(repay) {
                    if (respawnCoin(pieces, ownType, state.baselineSideForSeat(seatIndex))) {
                        due[shooterSide] = due[shooterSide] - 1
                        pocketCounts[seatIndex] = (pocketCounts[seatIndex] - 1).coerceAtLeast(0)
                    }
                }
            }

            // Queen handling (absent in Disc Pool)
            if (preset != CarromPreset.DISC_POOL) {
                if (queenPocketedNow) {
                    if (ownPocketed > 0 && !strikerFoul) {
                        queenOwnerSide = shooterSide
                        queenCovered = true
                        queenPendingSeat = null
                        statusCode = "QUEEN_COVERED"
                        events.add(MoveEvent("QUEEN_COVERED", seatIndex = seatIndex))
                    } else {
                        queenOwnerSide = shooterSide
                        queenPendingSeat = seatIndex
                        queenCovered = false
                        if (!strikerFoul) statusCode = "QUEEN_PENDING"
                    }
                } else if (queenPendingSeat == seatIndex && !queenCovered) {
                    if (ownPocketed > 0 && !strikerFoul) {
                        queenCovered = true
                        queenPendingSeat = null
                        statusCode = "QUEEN_COVERED"
                        events.add(MoveEvent("QUEEN_COVERED", seatIndex = seatIndex))
                    } else {
                        respawnCoin(pieces, CarromCoinType.QUEEN, state.baselineSideForSeat(nextSeatDefault))
                        queenOwnerSide = null
                        queenPendingSeat = null
                        statusCode = "QUEEN_RETURNED"
                        events.add(MoveEvent("QUEEN_RETURNED", seatIndex = seatIndex))
                    }
                }
            }

            // Determine extra turn
            if (ownPocketed > 0 && (!strikerFoul || (preset == CarromPreset.OFFICIAL_ICF && ownPocketed > 0))) {
                keepTurn = true
                if (statusCode == null) statusCode = "EXTRA_TURN"
            } else if (queenPocketedNow && !strikerFoul) {
                keepTurn = true
            }

            // Sync scores for Classic & Disc Pool as own pocketed count
            if (preset == CarromPreset.CLASSIC || preset == CarromPreset.DISC_POOL) {
                for (i in 0 until seatCount) {
                    val sSide = state.sideForSeat(i)
                    val sType = if (sSide == 0) CarromCoinType.WHITE else CarromCoinType.BLACK
                    scores[i] = 9 - pieces.count { it.type == sType && !it.pocketed }
                }
            }

            // Check board / match end conditions
            val whiteLeft = pieces.count { it.type == CarromCoinType.WHITE && !it.pocketed }
            val blackLeft = pieces.count { it.type == CarromCoinType.BLACK && !it.pocketed }
            val queenOnBoard = pieces.any { it.type == CarromCoinType.QUEEN && !it.pocketed }

            if (whiteLeft == 0 || blackLeft == 0) {
                val clearingSide = if (whiteLeft == 0) 0 else 1
                val otherSide = 1 - clearingSide
                if (preset == CarromPreset.DISC_POOL) {
                    winnerSeatsOverride = (0 until seatCount).filter { state.sideForSeat(it) == clearingSide }
                    endReason = "BOARD_CLEARED"
                    statusCode = "BOARD_WON"
                } else {
                    // Queen must be covered before last own coin is pocketed
                    val queenClearedProperly = queenCovered || (!queenOnBoard && queenPendingSeat != null && state.sideForSeat(queenPendingSeat) == clearingSide)
                    if (!queenClearedProperly && queenOnBoard) {
                        // Last own coin pocketed while Queen still on board -> loses the board!
                        winnerSeatsOverride = (0 until seatCount).filter { state.sideForSeat(it) == otherSide }
                        endReason = "LAST_COIN_BEFORE_QUEEN"
                        statusCode = "LAST_COIN_BEFORE_QUEEN"
                    } else if (preset == CarromPreset.OFFICIAL_ICF) {
                        val remainingOpp = if (clearingSide == 0) blackLeft else whiteLeft
                        val queenBonus = if (queenCovered && queenOwnerSide == clearingSide && scores.filterIndexed { i, _ -> state.sideForSeat(i) == clearingSide }.maxOrNull()!! < 22) 3 else 0
                        val boardPts = (remainingOpp + queenBonus).coerceAtMost(12)
                        for (i in 0 until seatCount) {
                            if (state.sideForSeat(i) == clearingSide) scores[i] = scores[i] + boardPts
                        }
                        val sideScore = scores.filterIndexed { i, _ -> state.sideForSeat(i) == clearingSide }.maxOrNull() ?: 0
                        if (sideScore >= state.rules.targetPointsIcf || state.boardNumber >= state.rules.maxBoardsIcf) {
                            val maxPts = scores.maxOrNull() ?: 0
                            winnerSeatsOverride = scores.indices.filter { scores[it] == maxPts }
                            endReason = if (sideScore >= state.rules.targetPointsIcf) "TARGET_SCORE" else "MAX_BOARDS"
                            statusCode = "BOARD_WON"
                        } else {
                            // Advance straight to next ICF board
                            val nextPieces = CarromPhysics.createInitialPieces(includeQueen = true)
                            val nextSeat = (0 until seatCount).firstOrNull { state.sideForSeat(it) == otherSide } ?: nextSeatDefault
                            val parked = parkStrikerAtBaseline(nextPieces, state.baselineSideForSeat(nextSeat))
                            val nextState = state.copy(
                                pieces = parked,
                                currentSeatIndex = nextSeat,
                                turnNumber = state.turnNumber + 1,
                                boardNumber = state.boardNumber + 1,
                                scores = scores,
                                pocketedCountBySeat = pocketCounts,
                                dueCoinsBySide = listOf(0, 0),
                                queenOwnerSide = null,
                                queenCovered = false,
                                queenPendingSeat = null,
                                icfBreakAttemptsLeft = 3,
                                icfBreakComplete = false,
                                lastShot = shotSummary,
                                statusCode = "NEXT_BOARD",
                                lastShotSeq = state.lastShotSeq + 1,
                                timeRemainingSec = state.rules.turnSeconds,
                            )
                            return MoveResult(nextState, nextSeat, events = listOf(MoveEvent("NEXT_BOARD", boardPts, seatIndex)))
                        }
                    } else {
                        winnerSeatsOverride = (0 until seatCount).filter { state.sideForSeat(it) == clearingSide }
                        endReason = "BOARD_CLEARED"
                        statusCode = "BOARD_WON"
                    }
                }
            }
        }

        val finished = winnerSeatsOverride != null
        val nextSeat = if (finished) seatIndex else if (keepTurn) seatIndex else nextSeatDefault
        val parked = parkStrikerAtBaseline(pieces, state.baselineSideForSeat(nextSeat))
        val updated = state.copy(
            pieces = parked,
            currentSeatIndex = nextSeat,
            turnNumber = state.turnNumber + 1,
            phase = if (finished) TurnPhase.FINISHED else TurnPhase.WAITING_FOR_MOVE,
            scores = scores,
            pocketedCountBySeat = pocketCounts,
            dueCoinsBySide = due,
            queenOwnerSide = queenOwnerSide,
            queenCovered = queenCovered,
            queenPendingSeat = queenPendingSeat,
            icfBreakAttemptsLeft = icfBreakAttemptsLeft,
            icfBreakComplete = icfBreakComplete,
            lastShot = shotSummary,
            statusCode = statusCode,
            winnerSeatsOverride = winnerSeatsOverride,
            endReason = endReason,
            lastShotSeq = state.lastShotSeq + 1,
            timeRemainingSec = state.rules.turnSeconds,
        )

        return MoveResult(
            newState = updated,
            nextSeatIndex = nextSeat,
            bonusTurn = keepTurn && !finished,
            events = events,
        )
    }

    private fun respawnCoin(
        pieces: MutableList<CarromPiece>,
        type: CarromCoinType,
        towardsBaselineSide: Int,
    ): Boolean {
        val idx = pieces.indexOfFirst { it.type == type && it.pocketed }
        if (idx == -1) return false
        val (rx, ry) = CarromPhysics.findRespawnPosition(pieces, towardsBaselineSide, CarromGeometry.COIN_RADIUS)
        pieces[idx] = pieces[idx].copy(x = rx, y = ry, vx = 0.0, vy = 0.0, pocketed = false)
        return true
    }

    private fun parkStrikerAtBaseline(pieces: List<CarromPiece>, baselineSide: Int): List<CarromPiece> {
        val (sx, sy) = CarromGeometry.baselinePoint(baselineSide, 0.5)
        return pieces.map { p ->
            if (p.type == CarromCoinType.STRIKER) {
                p.copy(x = sx, y = sy, vx = 0.0, vy = 0.0, pocketed = false)
            } else p
        }
    }

    override fun isTerminal(state: CarromState): GameOutcome? {
        val winners = state.winnerSeatsOverride ?: return null
        val isDraw = winners.size > 1 && state.seats.size == 2 && state.rules.preset != CarromPreset.CLASSIC
        return GameOutcome(
            winnerSeats = winners,
            isDraw = isDraw,
            scores = state.scores,
            reason = state.endReason ?: "COMPLETED",
        )
    }

    override fun canUndo(state: CarromState, mode: MatchMode): Boolean = false
    override fun undo(state: CarromState): CarromState? = null

    override fun stateChecksum(state: CarromState): String {
        val sb = StringBuilder()
        sb.append(state.boardNumber).append('|')
        sb.append(state.currentSeatIndex).append('|')
        sb.append(state.scores.joinToString(",")).append('|')
        sb.append(state.queenOwnerSide).append(':').append(state.queenCovered).append('|')
        state.pieces.sortedBy { it.id }.forEach {
            sb.append(it.id).append(':')
                .append(if (it.pocketed) "P" else "${"%.3f".format(it.x)},${"%.3f".format(it.y)}")
                .append(';')
        }
        return sha256Hex(sb.toString()).take(16)
    }

    override fun serialize(state: CarromState): String {
        // Strip transient animation frames before persistence/snapshot to keep payload small
        val compact = state.copy(lastShot = state.lastShot?.copy(frames = emptyList()))
        return json.encodeToString(CarromState.serializer(), compact)
    }

    override fun deserialize(jsonStr: String): CarromState =
        json.decodeFromString(CarromState.serializer(), jsonStr)
}
