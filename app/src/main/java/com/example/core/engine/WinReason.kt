package com.example.core.engine

import kotlinx.serialization.Serializable

/**
 * Concise 1-line win/draw reason codes shared across gameplay win reveal,
 * Result screen, and shareable match cards.
 */
@Serializable
enum class WinReason(val label: String) {
    // Ludo
    LUDO_HOME("All 4 tokens home"),
    LUDO_TIME_OUT("Opponent ran out of time"),

    // Sholo Guti
    SHOLO_ALL_CAPTURED("All opponent beads captured"),
    SHOLO_NO_MOVES("Opponent has no legal moves"),
    SHOLO_COUNT_AHEAD("More beads captured"),
    SHOLO_DRAW("Draw — equal beads remaining"),

    // Dots & Boxes
    DOTS_MOST_BOXES("Most boxes completed"),
    DOTS_DRAW("Draw — equal boxes completed"),

    // Carrom
    CARROM_BOARD_CLEARED("All coins pocketed"),
    CARROM_HIGHEST_SCORE("Highest score after final coin"),
    CARROM_DRAW("Draw — equal score"),

    // Chess
    CHESS_CHECKMATE("Checkmate"),
    CHESS_STALEMATE("Draw by stalemate"),
    CHESS_TIME_OUT("Won on time"),
    CHESS_RESIGNATION("Opponent resigned"),
    CHESS_THREEFOLD("Draw by repetition"),
    CHESS_INSUFFICIENT("Draw — insufficient material"),
    CHESS_DRAW_AGREED("Draw by agreement"),

    // Tic-Tac-Toe
    TTT_THREE_IN_ROW("Three in a row"),
    TTT_TWIST_OUTLAST("Last move wins"),
    TTT_DRAW("Draw — board full");

    companion object {
        fun fromCode(code: String?): WinReason? {
            if (code.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(code, ignoreCase = true) }
        }

        fun resolve(
            gameId: GameId,
            isDraw: Boolean,
            rawReason: String?
        ): WinReason {
            fromCode(rawReason)?.let { return it }
            val r = rawReason.orEmpty().uppercase()
            return when (gameId) {
                GameId.LUDO -> when {
                    r.contains("TIME") || r.contains("TIMEOUT") -> LUDO_TIME_OUT
                    else -> LUDO_HOME
                }
                GameId.SHOLO_GUTI -> when {
                    isDraw || r.contains("DRAW") -> SHOLO_DRAW
                    r.contains("NO_MOVE") || r.contains("STALE") || r.contains("BLOCK") -> SHOLO_NO_MOVES
                    r.contains("COUNT") || r.contains("RACE") || r.contains("TIME") -> SHOLO_COUNT_AHEAD
                    else -> SHOLO_ALL_CAPTURED
                }
                GameId.DOTS_AND_BOXES -> if (isDraw) DOTS_DRAW else DOTS_MOST_BOXES
                GameId.CARROM -> when {
                    isDraw -> CARROM_DRAW
                    r.contains("CLEAR") || r.contains("ALL") -> CARROM_BOARD_CLEARED
                    else -> CARROM_HIGHEST_SCORE
                }
                GameId.CHESS -> when {
                    r.contains("STALE") -> CHESS_STALEMATE
                    r.contains("CHECKMATE") || r.contains("MATE") -> CHESS_CHECKMATE
                    r.contains("TIME") || r.contains("FLAG") -> CHESS_TIME_OUT
                    r.contains("RESIGN") -> CHESS_RESIGNATION
                    r.contains("REPETITION") || r.contains("THREEFOLD") -> CHESS_THREEFOLD
                    r.contains("INSUFFICIENT") -> CHESS_INSUFFICIENT
                    r.contains("AGREE") || isDraw -> CHESS_DRAW_AGREED
                    else -> CHESS_CHECKMATE
                }
                GameId.TIC_TAC_TOE -> when {
                    isDraw -> TTT_DRAW
                    r.contains("TWIST") || r.contains("OUTLAST") -> TTT_TWIST_OUTLAST
                    else -> TTT_THREE_IN_ROW
                }
            }
        }
    }
}
