package com.example.games.chess

import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {

    private val engine = ChessEngine()
    private val seats = listOf(
        PlayerSeat(0, "White", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Black", SeatKind.COMPUTER, colorIndex = 1),
    )

    private fun emptyBoard(): MutableList<ChessPiece?> = MutableList(64) { null }

    private fun sq(name: String): Int {
        val file = name[0] - 'a'
        val rank = name[1] - '1'
        return ChessSquares.index(rank, file)
    }

    private fun customState(
        board: List<ChessPiece?>,
        sideToMove: ChessColor = ChessColor.WHITE,
        castling: CastlingRights = CastlingRights(false, false, false, false),
        enPassantSquare: Int? = null,
        halfMoveClock: Int = 0,
    ): ChessState {
        val key = ChessRulesHelper.repetitionKey(board, sideToMove, castling, enPassantSquare)
        return ChessState(
            seats = seats,
            rules = ChessRules(clockSeconds = 600),
            board = board,
            sideToMove = sideToMove,
            castling = castling,
            enPassantSquare = enPassantSquare,
            halfMoveClock = halfMoveClock,
            positionCounts = mapOf(key to 1),
            inCheck = ChessRulesHelper.isInCheck(board, sideToMove),
            currentSeatIndex = sideToMove.seatIndex,
        )
    }

    @Test
    fun castlingLegalityBlockedThroughCheckAndAfterKingMove() {
        val board = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("h1")] = ChessPiece(ChessPieceType.ROOK, ChessColor.WHITE)
            this[sq("e8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
        }
        val canCastle = customState(board, castling = CastlingRights(whiteKingSide = true, whiteQueenSide = false, blackKingSide = false, blackQueenSide = false))
        assertTrue(engine.legalMovesFrom(canCastle, sq("e1")).any { it.to == sq("g1") })

        // Attack f1 with Black rook -> cannot castle through check
        val blockedByAttack = board.toMutableList().apply {
            this[sq("f7")] = ChessPiece(ChessPieceType.ROOK, ChessColor.BLACK)
        }
        val attackedState = customState(blockedByAttack, castling = CastlingRights(whiteKingSide = true, whiteQueenSide = false, blackKingSide = false, blackQueenSide = false))
        assertFalse(engine.legalMovesFrom(attackedState, sq("e1")).any { it.to == sq("g1") })

        // Move King -> loses castling right permanently
        val moved = engine.applyMove(canCastle, 0, ChessMove.PieceMove(sq("e1"), sq("f1")))
        assertFalse(moved.newState.castling.whiteKingSide)
    }

    @Test
    fun enPassantWorksOnlyOnImmediateNextPly() {
        val board = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("e8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
            this[sq("e5")] = ChessPiece(ChessPieceType.PAWN, ChessColor.WHITE)
            this[sq("d7")] = ChessPiece(ChessPieceType.PAWN, ChessColor.BLACK)
        }
        val s0 = customState(board, sideToMove = ChessColor.BLACK)
        val afterD5 = engine.applyMove(s0, 1, ChessMove.PieceMove(sq("d7"), sq("d5"))).newState
        assertEquals(sq("d6"), afterD5.enPassantSquare)
        assertTrue(engine.legalMovesFrom(afterD5, sq("e5")).any { it.to == sq("d6") })

        // White ignores en passant for 1 move -> en passant expires
        val afterQuiet = engine.applyMove(afterD5, 0, ChessMove.PieceMove(sq("e1"), sq("f1"))).newState
        assertNull(afterQuiet.enPassantSquare)
        val afterBlackQuiet = engine.applyMove(afterQuiet, 1, ChessMove.PieceMove(sq("e8"), sq("f8"))).newState
        assertFalse(engine.legalMovesFrom(afterBlackQuiet, sq("e5")).any { it.to == sq("d6") })
    }

    @Test
    fun pawnPromotionSupportsAllFourPieces() {
        val board = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("h8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
            this[sq("a7")] = ChessPiece(ChessPieceType.PAWN, ChessColor.WHITE)
        }
        val state = customState(board)
        val promoMoves = engine.legalMovesFrom(state, sq("a7")).filter { it.to == sq("a8") }
        val promoTypes = promoMoves.mapNotNull { it.promotion }.toSet()
        assertEquals(
            setOf(ChessPieceType.QUEEN, ChessPieceType.ROOK, ChessPieceType.BISHOP, ChessPieceType.KNIGHT),
            promoTypes,
        )
        val applied = engine.applyMove(state, 0, ChessMove.PieceMove(sq("a7"), sq("a8"), ChessPieceType.KNIGHT))
        assertTrue(applied.accepted)
        assertEquals(ChessPieceType.KNIGHT, applied.newState.board[sq("a8")]?.type)
    }

    @Test
    fun pinnedPieceCannotExposeOwnKing() {
        val board = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("e2")] = ChessPiece(ChessPieceType.ROOK, ChessColor.WHITE)
            this[sq("e8")] = ChessPiece(ChessPieceType.ROOK, ChessColor.BLACK)
            this[sq("a8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
        }
        val state = customState(board)
        val rookMoves = engine.legalMovesFrom(state, sq("e2"))
        assertTrue(rookMoves.all { ChessSquares.file(it.to) == ChessSquares.file(sq("e2")) })
        val illegal = engine.applyMove(state, 0, ChessMove.PieceMove(sq("e2"), sq("d2")))
        assertFalse(illegal.accepted)
    }

    @Test
    fun doubleCheckAllowsOnlyKingMoves() {
        val board = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("e5")] = ChessPiece(ChessPieceType.ROOK, ChessColor.BLACK)
            this[sq("f3")] = ChessPiece(ChessPieceType.KNIGHT, ChessColor.BLACK)
            this[sq("a1")] = ChessPiece(ChessPieceType.QUEEN, ChessColor.WHITE)
            this[sq("a8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
        }
        val state = customState(board)
        assertTrue(state.inCheck)
        val allLegal = engine.legalMoves(state, 0).filterIsInstance<ChessMove.PieceMove>()
        assertTrue(allLegal.isNotEmpty())
        assertTrue(allLegal.all { it.from == sq("e1") })
    }

    @Test
    fun checkmateAndStalemateDetectedProperly() {
        // Fool's mate (checkmate)
        val init = engine.initialState(seats, RuleConfig(timerSeconds = 600), seed = 1L)
        val s1 = engine.applyMove(init, 0, ChessMove.PieceMove(sq("f2"), sq("f3"))).newState
        val s2 = engine.applyMove(s1, 1, ChessMove.PieceMove(sq("e7"), sq("e5"))).newState
        val s3 = engine.applyMove(s2, 0, ChessMove.PieceMove(sq("g2"), sq("g4"))).newState
        val s4 = engine.applyMove(s3, 1, ChessMove.PieceMove(sq("d8"), sq("h4"))).newState
        val mate = engine.isTerminal(s4)
        assertNotNull(mate)
        assertEquals(listOf(1), mate!!.winnerSeats)
        assertFalse(mate.isDraw)
        assertEquals("CHECKMATE", mate.reason)

        // Classic stalemate
        val staleBoard = emptyBoard().apply {
            this[sq("h8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
            this[sq("f7")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("g5")] = ChessPiece(ChessPieceType.QUEEN, ChessColor.WHITE)
        }
        val beforeStale = customState(staleBoard)
        val stale = engine.applyMove(beforeStale, 0, ChessMove.PieceMove(sq("g5"), sq("g6"))).newState
        val staleOutcome = engine.isTerminal(stale)
        assertNotNull(staleOutcome)
        assertTrue(staleOutcome!!.isDraw)
        assertEquals("STALEMATE", staleOutcome.reason)
    }

    @Test
    fun threefoldRepetitionAndFiftyMoveRuleDraw() {
        // Threefold repetition via knight shuffle
        var s = engine.initialState(seats, RuleConfig(timerSeconds = 600), seed = 1L)
        repeat(2) {
            s = engine.applyMove(s, 0, ChessMove.PieceMove(sq("g1"), sq("f3"))).newState
            s = engine.applyMove(s, 1, ChessMove.PieceMove(sq("g8"), sq("f6"))).newState
            s = engine.applyMove(s, 0, ChessMove.PieceMove(sq("f3"), sq("g1"))).newState
            s = engine.applyMove(s, 1, ChessMove.PieceMove(sq("f6"), sq("g8"))).newState
        }
        val repOut = engine.isTerminal(s)
        assertNotNull(repOut)
        assertTrue(repOut!!.isDraw)
        assertEquals("THREEFOLD_REPETITION", repOut.reason)

        // 50-move rule at halfMoveClock == 99 -> next quiet move triggers draw
        val quietBoard = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("a1")] = ChessPiece(ChessPieceType.ROOK, ChessColor.WHITE)
            this[sq("e8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
        }
        val near50 = customState(quietBoard, halfMoveClock = 99)
        val after50 = engine.applyMove(near50, 0, ChessMove.PieceMove(sq("a1"), sq("b1"))).newState
        val fiftyOut = engine.isTerminal(after50)
        assertNotNull(fiftyOut)
        assertTrue(fiftyOut!!.isDraw)
        assertEquals("FIFTY_MOVE_RULE", fiftyOut.reason)
    }

    @Test
    fun insufficientMaterialAndTimeoutVsInsufficientMaterialDraw() {
        val kVsK = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("e8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
        }
        assertTrue(ChessRulesHelper.isInsufficientMaterial(kVsK))

        val kVsKN = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("e8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
            this[sq("g8")] = ChessPiece(ChessPieceType.KNIGHT, ChessColor.BLACK)
        }
        assertTrue(ChessRulesHelper.isInsufficientMaterial(kVsKN))

        // White has a pawn (sufficient), Black has only King (insufficient).
        // If White times out, FIDE rule -> DRAW because Black has no mating material!
        val timeoutBoard = emptyBoard().apply {
            this[sq("e1")] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
            this[sq("a2")] = ChessPiece(ChessPieceType.PAWN, ChessColor.WHITE)
            this[sq("e8")] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
        }
        val timeoutState = customState(timeoutBoard, sideToMove = ChessColor.WHITE)
        val timeoutOut = engine.isTerminal(engine.applyMove(timeoutState, 0, ChessMove.Timeout).newState)
        assertNotNull(timeoutOut)
        assertTrue(timeoutOut!!.isDraw)
        assertEquals("TIMEOUT_INSUFFICIENT_MATERIAL", timeoutOut.reason)

        // Serialization round-trip preserves checksum
        val json = engine.serialize(timeoutState)
        val restored = engine.deserialize(json)
        assertEquals(engine.stateChecksum(timeoutState), engine.stateChecksum(restored))
    }
}
