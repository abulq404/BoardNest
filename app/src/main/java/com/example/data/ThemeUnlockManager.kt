package com.example.data

import com.example.core.engine.GameId
import kotlinx.serialization.Serializable

@Serializable
enum class BoardThemeId(val displayName: String, val requiredTotalWins: Int) {
    CLASSIC_WOOD("Classic Wood", 0),
    ROYAL_NAVY("Royal Navy", 3),
    OBSIDIAN_MARBLE("Obsidian Marble", 8);

    fun isUnlocked(totalWins: Int): Boolean = totalWins >= requiredTotalWins

    fun lockLabel(): String = "Win $requiredTotalWins matches to unlock"
}

@Serializable
enum class DiceStyleId(val displayName: String, val requiredLudoWins: Int) {
    CLASSIC_IVORY("Classic Ivory", 0),
    MIDNIGHT_GOLD("Midnight Gold", 2);

    fun isUnlocked(ludoWins: Int): Boolean = ludoWins >= requiredLudoWins

    fun lockLabel(): String = "Win $requiredLudoWins Ludo matches to unlock"
}

@Serializable
enum class ChessPieceSetId(val displayName: String, val requiredChessWins: Int) {
    STAUNTON("Staunton", 0),
    MINIMAL("Minimal", 2);

    fun isUnlocked(chessWins: Int): Boolean = chessWins >= requiredChessWins

    fun lockLabel(): String = "Win $requiredChessWins Chess matches to unlock"
}

@Serializable
enum class AvatarFrameStyle(val displayName: String) {
    CLASSIC_GOLD("Classic Gold"),
    SLATE_SILVER("Slate Silver"),
    SEAT_COLOR("Seat Color");
}

object ThemeUnlockManager {
    fun totalWins(records: List<MatchRecord>): Int =
        records.count { it.turns > 0 && !it.isDraw && it.wonByHuman }

    fun winsForGame(records: List<MatchRecord>, gameId: GameId): Int =
        records.count { it.turns > 0 && !it.isDraw && it.wonByHuman && it.gameId == gameId }

    fun unlockedBoardThemes(records: List<MatchRecord>): Set<BoardThemeId> {
        val wins = totalWins(records)
        return BoardThemeId.entries.filter { it.isUnlocked(wins) }.toSet()
    }

    fun unlockedDiceStyles(records: List<MatchRecord>): Set<DiceStyleId> {
        val ludoWins = winsForGame(records, GameId.LUDO)
        return DiceStyleId.entries.filter { it.isUnlocked(ludoWins) }.toSet()
    }

    fun unlockedChessSets(records: List<MatchRecord>): Set<ChessPieceSetId> {
        val chessWins = winsForGame(records, GameId.CHESS)
        return ChessPieceSetId.entries.filter { it.isUnlocked(chessWins) }.toSet()
    }

    fun resolveBoardTheme(preferred: BoardThemeId, records: List<MatchRecord>): BoardThemeId =
        if (preferred.isUnlocked(totalWins(records))) preferred else BoardThemeId.CLASSIC_WOOD

    fun resolveDiceStyle(preferred: DiceStyleId, records: List<MatchRecord>): DiceStyleId =
        if (preferred.isUnlocked(winsForGame(records, GameId.LUDO))) preferred else DiceStyleId.CLASSIC_IVORY

    fun resolveChessSet(preferred: ChessPieceSetId, records: List<MatchRecord>): ChessPieceSetId =
        if (preferred.isUnlocked(winsForGame(records, GameId.CHESS))) preferred else ChessPieceSetId.STAUNTON
}
