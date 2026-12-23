package com.example.games.chess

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
import kotlin.math.abs

class ChessEngine : GameEngine<ChessState, ChessMove> {
    override val gameId: GameId = GameId.CHESS
    override val minPlayers: Int = 2
    override val maxPlayers: Int = 2

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    override fun initialState(seats: List<PlayerSeat>, rules: RuleConfig, seed: Long): ChessState {
        val board = ChessRulesHelper.initialBoard()
        val chessRules = ChessRules(clockSeconds = rules.timerSeconds.coerceAtLeast(0))
        val clockMs = chessRules.clockSeconds * 1000L
        val key = ChessRulesHelper.repetitionKey(board, ChessColor.WHITE, CastlingRights(), null)
        return ChessState(
            seats = seats.take(2),
            rules = chessRules,
            board = board,
            sideToMove = ChessColor.WHITE,
            castling = CastlingRights(),
            enPassantSquare = null,
            halfMoveClock = 0,
            fullMoveNumber = 1,
            positionCounts = mapOf(key to 1),
            whiteClockMs = clockMs,
            blackClockMs = clockMs,
            currentSeatIndex = 0,
            turnNumber = 1,
            phase = TurnPhase.WAITING_FOR_MOVE,
            timeRemainingSec = chessRules.clockSeconds,
        )
    }

    override fun legalMoves(state: ChessState, seatIndex: Int): List<ChessMove> {
        if (state.phase == TurnPhase.FINISHED || seatIndex != state.currentSeatIndex) return emptyList()
        return ChessRulesHelper.legalMovesForColor(state, state.sideToMove)
    }

    fun legalMovesFrom(state: ChessState, fromSquare: Int): List<ChessMove.PieceMove> {
        if (state.phase == TurnPhase.FINISHED) return emptyList()
        return ChessRulesHelper.legalMovesFromSquare(state, fromSquare)
    }

    override fun applyMove(
        state: ChessState,
        seatIndex: Int,
        move: ChessMove,
        rng: DiceRoller?,
    ): MoveResult<ChessState> {
        if (state.phase == TurnPhase.FINISHED) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "GAME_ENDED")
        }

        return when (move) {
            is ChessMove.Resign -> {
                val winner = 1 - seatIndex.coerceIn(0, 1)
                val updated = state.copy(
                    phase = TurnPhase.FINISHED,
                    winnerSeatOverride = winner,
                    isDrawOverride = false,
                    endReason = "RESIGNATION",
                    drawOfferedBySeat = null,
                )
                MoveResult(updated, winner, events = listOf(MoveEvent("RESIGN", seatIndex = seatIndex)))
            }
            is ChessMove.OfferDraw -> {
                val updated = state.copy(drawOfferedBySeat = seatIndex)
                MoveResult(updated, state.currentSeatIndex, events = listOf(MoveEvent("DRAW_OFFER", seatIndex = seatIndex)))
            }
            is ChessMove.AcceptDraw -> {
                if (state.drawOfferedBySeat == null || state.drawOfferedBySeat == seatIndex) {
                    return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NO_DRAW_OFFER")
                }
                val updated = state.copy(
                    phase = TurnPhase.FINISHED,
                    isDrawOverride = true,
                    winnerSeatOverride = null,
                    endReason = "AGREED_DRAW",
                    drawOfferedBySeat = null,
                )
                MoveResult(updated, state.currentSeatIndex, events = listOf(MoveEvent("DRAW_ACCEPTED", seatIndex = seatIndex)))
            }
            is ChessMove.DeclineDraw -> {
                val updated = state.copy(drawOfferedBySeat = null)
                MoveResult(updated, state.currentSeatIndex, events = listOf(MoveEvent("DRAW_DECLINED", seatIndex = seatIndex)))
            }
            is ChessMove.Timeout -> {
                val oppColor = ChessColor.fromSeat(seatIndex).opposite()
                val oppHasMaterial = ChessRulesHelper.hasMatingMaterial(state.board, oppColor)
                val updated = if (oppHasMaterial) {
                    state.copy(
                        phase = TurnPhase.FINISHED,
                        winnerSeatOverride = oppColor.seatIndex,
                        isDrawOverride = false,
                        endReason = "TIMEOUT",
                        whiteClockMs = if (seatIndex == 0) 0L else state.whiteClockMs,
                        blackClockMs = if (seatIndex == 1) 0L else state.blackClockMs,
                        timeRemainingSec = 0,
                    )
                } else {
                    state.copy(
                        phase = TurnPhase.FINISHED,
                        winnerSeatOverride = null,
                        isDrawOverride = true,
                        endReason = "TIMEOUT_INSUFFICIENT_MATERIAL",
                        whiteClockMs = if (seatIndex == 0) 0L else state.whiteClockMs,
                        blackClockMs = if (seatIndex == 1) 0L else state.blackClockMs,
                        timeRemainingSec = 0,
                    )
                }
                MoveResult(updated, oppColor.seatIndex, events = listOf(MoveEvent("TIMEOUT", seatIndex = seatIndex)))
            }
            is ChessMove.PieceMove -> applyPieceMove(state, seatIndex, move)
        }
    }

    private fun applyPieceMove(
        state: ChessState,
        seatIndex: Int,
        move: ChessMove.PieceMove,
    ): MoveResult<ChessState> {
        if (seatIndex != state.currentSeatIndex) {
            return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "NOT_YOUR_TURN")
        }
        val color = state.sideToMove
        val legal = ChessRulesHelper.legalMovesFromSquare(state, move.from)
        val matched = legal.firstOrNull {
            it.from == move.from && it.to == move.to && it.promotion == move.promotion
        } ?: return MoveResult(state, state.currentSeatIndex, accepted = false, reason = "ILLEGAL_MOVE")

        val movingPiece = state.board[matched.from]!!
        val targetPiece = state.board[matched.to]
        val isEnPassantCapture = movingPiece.type == ChessPieceType.PAWN &&
            state.enPassantSquare != null &&
            matched.to == state.enPassantSquare &&
            targetPiece == null
        val capturedType: ChessPieceType? = when {
            targetPiece != null -> targetPiece.type
            isEnPassantCapture -> ChessPieceType.PAWN
            else -> null
        }

        val nextBoard = ChessRulesHelper.applyPieceMoveToBoard(
            state.board,
            matched.from,
            matched.to,
            matched.promotion,
            state.enPassantSquare,
        )

        // Update castling rights whenever King or Rook moves or is captured on home square
        var nextCastling = state.castling
        if (movingPiece.type == ChessPieceType.KING) {
            nextCastling = if (color == ChessColor.WHITE) {
                nextCastling.copy(whiteKingSide = false, whiteQueenSide = false)
            } else {
                nextCastling.copy(blackKingSide = false, blackQueenSide = false)
            }
        }
        nextCastling = stripRookCastlingForSquare(nextCastling, matched.from)
        nextCastling = stripRookCastlingForSquare(nextCastling, matched.to)

        // Update en passant square (strictly lasts 1 ply!)
        val nextEnPassant: Int? = if (movingPiece.type == ChessPieceType.PAWN &&
            abs(ChessSquares.rank(matched.to) - ChessSquares.rank(matched.from)) == 2
        ) {
            val midRank = (ChessSquares.rank(matched.from) + ChessSquares.rank(matched.to)) / 2
            ChessSquares.index(midRank, ChessSquares.file(matched.from))
        } else {
            null
        }

        val nextHalfMove = if (movingPiece.type == ChessPieceType.PAWN || capturedType != null) 0 else state.halfMoveClock + 1
        val nextSide = color.opposite()
        val nextFullMove = if (color == ChessColor.BLACK) state.fullMoveNumber + 1 else state.fullMoveNumber
        val nextWhiteCaps = if (capturedType != null && color == ChessColor.WHITE) state.capturedByWhite + capturedType else state.capturedByWhite
        val nextBlackCaps = if (capturedType != null && color == ChessColor.BLACK) state.capturedByBlack + capturedType else state.capturedByBlack

        val repKey = ChessRulesHelper.repetitionKey(nextBoard, nextSide, nextCastling, nextEnPassant)
        val nextRepCounts = state.positionCounts.toMutableMap().also {
            it[repKey] = (it[repKey] ?: 0) + 1
        }
        val nextInCheck = ChessRulesHelper.isInCheck(nextBoard, nextSide)

        val interim = state.copy(
            board = nextBoard,
            sideToMove = nextSide,
            castling = nextCastling,
            enPassantSquare = nextEnPassant,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            positionCounts = nextRepCounts,
            lastFrom = matched.from,
            lastTo = matched.to,
            capturedByWhite = nextWhiteCaps,
            capturedByBlack = nextBlackCaps,
            drawOfferedBySeat = null, // Any move clears pending draw offer
            inCheck = nextInCheck,
            currentSeatIndex = nextSide.seatIndex,
            turnNumber = state.turnNumber + 1,
            timeRemainingSec = (state.clockMsFor(nextSide) / 1000L).toInt(),
        )

        val nextLegal = ChessRulesHelper.legalMovesForColor(interim, nextSide)
        var phase = TurnPhase.WAITING_FOR_MOVE
        var winner: Int? = null
        var isDraw = false
        var endReason: String? = null

        when {
            nextLegal.isEmpty() && nextInCheck -> {
                phase = TurnPhase.FINISHED
                winner = color.seatIndex
                endReason = "CHECKMATE"
            }
            nextLegal.isEmpty() && !nextInCheck -> {
                phase = TurnPhase.FINISHED
                isDraw = true
                endReason = "STALEMATE"
            }
            ChessRulesHelper.isInsufficientMaterial(nextBoard) -> {
                phase = TurnPhase.FINISHED
                isDraw = true
                endReason = "INSUFFICIENT_MATERIAL"
            }
            (nextRepCounts[repKey] ?: 0) >= 3 -> {
                phase = TurnPhase.FINISHED
                isDraw = true
                endReason = "THREEFOLD_REPETITION"
            }
            nextHalfMove >= 100 -> {
                phase = TurnPhase.FINISHED
                isDraw = true
                endReason = "FIFTY_MOVE_RULE"
            }
        }

        val finalState = interim.copy(
            phase = phase,
            winnerSeatOverride = winner,
            isDrawOverride = isDraw,
            endReason = endReason,
        )

        val evs = mutableListOf<MoveEvent>()
        if (capturedType != null) evs.add(MoveEvent("CAPTURE", capturedType.materialValue, seatIndex))
        if (nextInCheck) evs.add(MoveEvent("CHECK", seatIndex = seatIndex))
        if (matched.promotion != null) evs.add(MoveEvent("PROMOTION", matched.promotion.materialValue, seatIndex))
        if (phase == TurnPhase.FINISHED) evs.add(MoveEvent(endReason ?: "ENDED", seatIndex = winner ?: -1))

        return MoveResult(finalState, finalState.currentSeatIndex, events = evs)
    }

    private fun stripRookCastlingForSquare(castling: CastlingRights, sq: Int): CastlingRights = when (sq) {
        0 -> castling.copy(whiteQueenSide = false)
        7 -> castling.copy(whiteKingSide = false)
        56 -> castling.copy(blackQueenSide = false)
        63 -> castling.copy(blackKingSide = false)
        else -> castling
    }

    override fun isTerminal(state: ChessState): GameOutcome? {
        if (state.phase != TurnPhase.FINISHED) return null
        val winners = if (state.winnerSeatOverride != null) listOf(state.winnerSeatOverride) else emptyList()
        val whiteMat = state.capturedByWhite.sumOf { it.materialValue }
        val blackMat = state.capturedByBlack.sumOf { it.materialValue }
        return GameOutcome(
            winnerSeats = winners,
            isDraw = state.isDrawOverride,
            scores = listOf(whiteMat, blackMat),
            reason = state.endReason ?: "COMPLETED",
        )
    }

    override fun canUndo(state: ChessState, mode: MatchMode): Boolean = false
    override fun undo(state: ChessState): ChessState? = null

    override fun stateChecksum(state: ChessState): String {
        val key = ChessRulesHelper.repetitionKey(state.board, state.sideToMove, state.castling, state.enPassantSquare)
        return sha256Hex("$key|${state.halfMoveClock}|${state.phase}|${state.endReason}").take(16)
    }

    override fun serialize(state: ChessState): String =
        json.encodeToString(ChessState.serializer(), state)

    override fun deserialize(jsonStr: String): ChessState =
        json.decodeFromString(ChessState.serializer(), jsonStr)
}
