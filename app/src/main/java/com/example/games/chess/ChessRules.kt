package com.example.games.chess

import kotlin.math.abs

/**
 * Pure-Kotlin FIDE rules utilities:
 * - Attack detection, check & double-check detection
 * - Legal move generation including castling, en passant, and pawn promotion
 * - Insufficient material check
 * - Repetition key encoding
 */
object ChessRulesHelper {

    fun initialBoard(): List<ChessPiece?> {
        val board = MutableList<ChessPiece?>(64) { null }
        val backRank = listOf(
            ChessPieceType.ROOK,
            ChessPieceType.KNIGHT,
            ChessPieceType.BISHOP,
            ChessPieceType.QUEEN,
            ChessPieceType.KING,
            ChessPieceType.BISHOP,
            ChessPieceType.KNIGHT,
            ChessPieceType.ROOK,
        )
        for (f in 0..7) {
            board[ChessSquares.index(0, f)] = ChessPiece(backRank[f], ChessColor.WHITE)
            board[ChessSquares.index(1, f)] = ChessPiece(ChessPieceType.PAWN, ChessColor.WHITE)
            board[ChessSquares.index(6, f)] = ChessPiece(ChessPieceType.PAWN, ChessColor.BLACK)
            board[ChessSquares.index(7, f)] = ChessPiece(backRank[f], ChessColor.BLACK)
        }
        return board
    }

    fun findKing(board: List<ChessPiece?>, color: ChessColor): Int {
        for (i in 0 until 64) {
            val p = board[i]
            if (p != null && p.type == ChessPieceType.KING && p.color == color) return i
        }
        return -1
    }

    fun isSquareAttackedBy(board: List<ChessPiece?>, target: Int, attacker: ChessColor): Boolean {
        val tr = ChessSquares.rank(target)
        val tf = ChessSquares.file(target)

        // Pawn attacks
        val pawnRank = if (attacker == ChessColor.WHITE) tr - 1 else tr + 1
        if (pawnRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val pf = tf + df
                if (pf in 0..7) {
                    val p = board[ChessSquares.index(pawnRank, pf)]
                    if (p != null && p.color == attacker && p.type == ChessPieceType.PAWN) return true
                }
            }
        }

        // Knight attacks
        for (d in KNIGHT_OFFSETS) {
            val nr = tr + d[0]
            val nf = tf + d[1]
            if (nr in 0..7 && nf in 0..7) {
                val p = board[ChessSquares.index(nr, nf)]
                if (p != null && p.color == attacker && p.type == ChessPieceType.KNIGHT) return true
            }
        }

        // King attacks
        for (dr in -1..1) {
            for (df in -1..1) {
                if (dr == 0 && df == 0) continue
                val nr = tr + dr
                val nf = tf + df
                if (nr in 0..7 && nf in 0..7) {
                    val p = board[ChessSquares.index(nr, nf)]
                    if (p != null && p.color == attacker && p.type == ChessPieceType.KING) return true
                }
            }
        }

        // Diagonal rays (Bishop / Queen)
        for (d in BISHOP_DIRS) {
            var nr = tr + d[0]
            var nf = tf + d[1]
            while (nr in 0..7 && nf in 0..7) {
                val p = board[ChessSquares.index(nr, nf)]
                if (p != null) {
                    if (p.color == attacker && (p.type == ChessPieceType.BISHOP || p.type == ChessPieceType.QUEEN)) return true
                    break
                }
                nr += d[0]
                nf += d[1]
            }
        }

        // Orthogonal rays (Rook / Queen)
        for (d in ROOK_DIRS) {
            var nr = tr + d[0]
            var nf = tf + d[1]
            while (nr in 0..7 && nf in 0..7) {
                val p = board[ChessSquares.index(nr, nf)]
                if (p != null) {
                    if (p.color == attacker && (p.type == ChessPieceType.ROOK || p.type == ChessPieceType.QUEEN)) return true
                    break
                }
                nr += d[0]
                nf += d[1]
            }
        }
        return false
    }

    fun isInCheck(board: List<ChessPiece?>, color: ChessColor): Boolean {
        val kingSq = findKing(board, color)
        if (kingSq == -1) return false
        return isSquareAttackedBy(board, kingSq, color.opposite())
    }

    fun legalMovesForColor(state: ChessState, color: ChessColor): List<ChessMove.PieceMove> {
        val out = mutableListOf<ChessMove.PieceMove>()
        val board = state.board
        for (sq in 0 until 64) {
            val piece = board[sq] ?: continue
            if (piece.color != color) continue
            generatePieceMoves(board, state.castling, state.enPassantSquare, sq, piece, out)
        }
        return out
    }

    fun legalMovesFromSquare(state: ChessState, from: Int): List<ChessMove.PieceMove> {
        val piece = state.board.getOrNull(from) ?: return emptyList()
        if (piece.color != state.sideToMove) return emptyList()
        val out = mutableListOf<ChessMove.PieceMove>()
        generatePieceMoves(state.board, state.castling, state.enPassantSquare, from, piece, out)
        return out
    }

    private fun generatePieceMoves(
        board: List<ChessPiece?>,
        castling: CastlingRights,
        enPassantSquare: Int?,
        from: Int,
        piece: ChessPiece,
        out: MutableList<ChessMove.PieceMove>,
    ) {
        val r = ChessSquares.rank(from)
        val f = ChessSquares.file(from)
        val color = piece.color
        val opp = color.opposite()

        fun tryAdd(to: Int, promo: ChessPieceType? = null) {
            val next = applyPieceMoveToBoard(board, from, to, promo, enPassantSquare)
            if (!isInCheck(next, color)) {
                out.add(ChessMove.PieceMove(from, to, promo))
            }
        }

        when (piece.type) {
            ChessPieceType.PAWN -> {
                val dir = if (color == ChessColor.WHITE) 1 else -1
                val startRank = if (color == ChessColor.WHITE) 1 else 6
                val promoRank = if (color == ChessColor.WHITE) 7 else 0

                val nr = r + dir
                if (nr in 0..7) {
                    val fwd = ChessSquares.index(nr, f)
                    if (board[fwd] == null) {
                        if (nr == promoRank) {
                            PROMOTION_TYPES.forEach { tryAdd(fwd, it) }
                        } else {
                            tryAdd(fwd)
                            if (r == startRank) {
                                val fwd2 = ChessSquares.index(r + dir * 2, f)
                                if (board[fwd2] == null) tryAdd(fwd2)
                            }
                        }
                    }

                    // Captures & en passant
                    for (df in intArrayOf(-1, 1)) {
                        val nf = f + df
                        if (nf !in 0..7) continue
                        val diag = ChessSquares.index(nr, nf)
                        val target = board[diag]
                        if (target != null && target.color == opp) {
                            if (nr == promoRank) {
                                PROMOTION_TYPES.forEach { tryAdd(diag, it) }
                            } else {
                                tryAdd(diag)
                            }
                        } else if (enPassantSquare != null && diag == enPassantSquare) {
                            tryAdd(diag)
                        }
                    }
                }
            }

            ChessPieceType.KNIGHT -> {
                for (d in KNIGHT_OFFSETS) {
                    val nr = r + d[0]
                    val nf = f + d[1]
                    if (nr !in 0..7 || nf !in 0..7) continue
                    val to = ChessSquares.index(nr, nf)
                    val target = board[to]
                    if (target == null || target.color == opp) tryAdd(to)
                }
            }

            ChessPieceType.BISHOP -> addSlidingMoves(board, r, f, opp, BISHOP_DIRS, ::tryAdd)
            ChessPieceType.ROOK -> addSlidingMoves(board, r, f, opp, ROOK_DIRS, ::tryAdd)
            ChessPieceType.QUEEN -> {
                addSlidingMoves(board, r, f, opp, BISHOP_DIRS, ::tryAdd)
                addSlidingMoves(board, r, f, opp, ROOK_DIRS, ::tryAdd)
            }

            ChessPieceType.KING -> {
                for (dr in -1..1) {
                    for (df in -1..1) {
                        if (dr == 0 && df == 0) continue
                        val nr = r + dr
                        val nf = f + df
                        if (nr !in 0..7 || nf !in 0..7) continue
                        val to = ChessSquares.index(nr, nf)
                        val target = board[to]
                        if (target == null || target.color == opp) tryAdd(to)
                    }
                }

                // Castling (must not be in check, pass through check, or land in check)
                val homeRank = if (color == ChessColor.WHITE) 0 else 7
                if (r == homeRank && f == 4 && !isSquareAttackedBy(board, from, opp)) {
                    // Kingside
                    if (castling.canKingSide(color)) {
                        val f1 = ChessSquares.index(homeRank, 5)
                        val g1 = ChessSquares.index(homeRank, 6)
                        val h1 = ChessSquares.index(homeRank, 7)
                        val rook = board[h1]
                        if (rook?.type == ChessPieceType.ROOK && rook.color == color &&
                            board[f1] == null && board[g1] == null &&
                            !isSquareAttackedBy(board, f1, opp) &&
                            !isSquareAttackedBy(board, g1, opp)
                        ) {
                            out.add(ChessMove.PieceMove(from, g1))
                        }
                    }
                    // Queenside
                    if (castling.canQueenSide(color)) {
                        val d1 = ChessSquares.index(homeRank, 3)
                        val c1 = ChessSquares.index(homeRank, 2)
                        val b1 = ChessSquares.index(homeRank, 1)
                        val a1 = ChessSquares.index(homeRank, 0)
                        val rook = board[a1]
                        if (rook?.type == ChessPieceType.ROOK && rook.color == color &&
                            board[d1] == null && board[c1] == null && board[b1] == null &&
                            !isSquareAttackedBy(board, d1, opp) &&
                            !isSquareAttackedBy(board, c1, opp)
                        ) {
                            out.add(ChessMove.PieceMove(from, c1))
                        }
                    }
                }
            }
        }
    }

    private fun addSlidingMoves(
        board: List<ChessPiece?>,
        r: Int,
        f: Int,
        opp: ChessColor,
        dirs: Array<IntArray>,
        tryAdd: (Int, ChessPieceType?) -> Unit,
    ) {
        for (d in dirs) {
            var nr = r + d[0]
            var nf = f + d[1]
            while (nr in 0..7 && nf in 0..7) {
                val to = ChessSquares.index(nr, nf)
                val target = board[to]
                if (target == null) {
                    tryAdd(to, null)
                } else {
                    if (target.color == opp) tryAdd(to, null)
                    break
                }
                nr += d[0]
                nf += d[1]
            }
        }
    }

    fun applyPieceMoveToBoard(
        board: List<ChessPiece?>,
        from: Int,
        to: Int,
        promotion: ChessPieceType?,
        enPassantSquare: Int?,
    ): List<ChessPiece?> {
        val next = board.toMutableList()
        val piece = next[from] ?: return next
        next[from] = null

        // En passant capture removal
        if (piece.type == ChessPieceType.PAWN && enPassantSquare != null && to == enPassantSquare && next[to] == null) {
            val capturedSq = ChessSquares.index(ChessSquares.rank(from), ChessSquares.file(to))
            next[capturedSq] = null
        }

        // Castling rook relocation
        if (piece.type == ChessPieceType.KING && abs(ChessSquares.file(to) - ChessSquares.file(from)) == 2) {
            val rank = ChessSquares.rank(from)
            if (ChessSquares.file(to) == 6) {
                val rookFrom = ChessSquares.index(rank, 7)
                val rookTo = ChessSquares.index(rank, 5)
                next[rookTo] = next[rookFrom]
                next[rookFrom] = null
            } else if (ChessSquares.file(to) == 2) {
                val rookFrom = ChessSquares.index(rank, 0)
                val rookTo = ChessSquares.index(rank, 3)
                next[rookTo] = next[rookFrom]
                next[rookFrom] = null
            }
        }

        next[to] = if (promotion != null && piece.type == ChessPieceType.PAWN) {
            ChessPiece(promotion, piece.color)
        } else {
            piece
        }
        return next
    }

    /**
     * Checks FIDE insufficient mating material draws:
     * K vs K, K+B vs K, K+N vs K, K+B vs K+B (same-colored squares).
     */
    fun isInsufficientMaterial(board: List<ChessPiece?>): Boolean {
        val whites = mutableListOf<Pair<Int, ChessPieceType>>()
        val blacks = mutableListOf<Pair<Int, ChessPieceType>>()
        for (sq in 0 until 64) {
            val p = board[sq] ?: continue
            if (p.type == ChessPieceType.KING) continue
            if (p.type == ChessPieceType.PAWN || p.type == ChessPieceType.ROOK || p.type == ChessPieceType.QUEEN) {
                return false
            }
            if (p.color == ChessColor.WHITE) whites.add(Pair(sq, p.type)) else blacks.add(Pair(sq, p.type))
        }
        if (whites.isEmpty() && blacks.isEmpty()) return true
        if (whites.size == 1 && blacks.isEmpty()) return true
        if (blacks.size == 1 && whites.isEmpty()) return true
        if (whites.size == 1 && blacks.size == 1 &&
            whites[0].second == ChessPieceType.BISHOP && blacks[0].second == ChessPieceType.BISHOP
        ) {
            return ChessSquares.isDarkSquare(whites[0].first) == ChessSquares.isDarkSquare(blacks[0].first)
        }
        return false
    }

    /**
     * Checks whether a given single color has sufficient material to ever deliver checkmate
     * (used for timeout vs insufficient material draw rule).
     */
    fun hasMatingMaterial(board: List<ChessPiece?>, color: ChessColor): Boolean {
        val own = mutableListOf<Pair<Int, ChessPieceType>>()
        for (sq in 0 until 64) {
            val p = board[sq] ?: continue
            if (p.color != color || p.type == ChessPieceType.KING) continue
            if (p.type == ChessPieceType.PAWN || p.type == ChessPieceType.ROOK || p.type == ChessPieceType.QUEEN) {
                return true
            }
            own.add(Pair(sq, p.type))
        }
        // Single minor piece alone cannot force mate against lone king
        return own.size >= 2
    }

    fun repetitionKey(
        board: List<ChessPiece?>,
        sideToMove: ChessColor,
        castling: CastlingRights,
        enPassantSquare: Int?,
    ): String {
        val sb = StringBuilder(76)
        for (sq in 0 until 64) {
            val p = board[sq]
            if (p == null) {
                sb.append('.')
            } else {
                val c = when (p.type) {
                    ChessPieceType.PAWN -> 'p'
                    ChessPieceType.KNIGHT -> 'n'
                    ChessPieceType.BISHOP -> 'b'
                    ChessPieceType.ROOK -> 'r'
                    ChessPieceType.QUEEN -> 'q'
                    ChessPieceType.KING -> 'k'
                }
                sb.append(if (p.color == ChessColor.WHITE) c.uppercaseChar() else c)
            }
        }
        sb.append(if (sideToMove == ChessColor.WHITE) 'w' else 'b')
        if (castling.whiteKingSide) sb.append('K')
        if (castling.whiteQueenSide) sb.append('Q')
        if (castling.blackKingSide) sb.append('k')
        if (castling.blackQueenSide) sb.append('q')
        if (enPassantSquare != null) sb.append(':').append(enPassantSquare)
        return sb.toString()
    }

    val PROMOTION_TYPES = listOf(
        ChessPieceType.QUEEN,
        ChessPieceType.ROOK,
        ChessPieceType.BISHOP,
        ChessPieceType.KNIGHT,
    )

    private val KNIGHT_OFFSETS = arrayOf(
        intArrayOf(-2, -1), intArrayOf(-2, 1),
        intArrayOf(-1, -2), intArrayOf(-1, 2),
        intArrayOf(1, -2), intArrayOf(1, 2),
        intArrayOf(2, -1), intArrayOf(2, 1),
    )

    private val BISHOP_DIRS = arrayOf(
        intArrayOf(-1, -1), intArrayOf(-1, 1),
        intArrayOf(1, -1), intArrayOf(1, 1),
    )

    private val ROOK_DIRS = arrayOf(
        intArrayOf(-1, 0), intArrayOf(1, 0),
        intArrayOf(0, -1), intArrayOf(0, 1),
    )
}
