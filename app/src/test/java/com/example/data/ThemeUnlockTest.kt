package com.example.data

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeUnlockTest {

    private fun win(id: Long, gameId: GameId) = MatchRecord(
        id = id,
        gameId = gameId,
        mode = MatchMode.COMPUTER,
        wonByHuman = true,
        isDraw = false,
        humanScore = 10,
        topScore = 10,
        turns = 10,
        boardSize = 5,
        finishedAtEpochMs = id,
    )

    @Test
    fun boardThemes_unlockAtThreeAndEightWins() {
        assertTrue(BoardThemeId.CLASSIC_WOOD.isUnlocked(0))
        assertFalse(BoardThemeId.ROYAL_NAVY.isUnlocked(2))
        assertTrue(BoardThemeId.ROYAL_NAVY.isUnlocked(3))
        assertFalse(BoardThemeId.OBSIDIAN_MARBLE.isUnlocked(7))
        assertTrue(BoardThemeId.OBSIDIAN_MARBLE.isUnlocked(8))
    }

    @Test
    fun diceAndChessSets_unlockAtTwoGameWins() {
        val oneLudo = listOf(win(1L, GameId.LUDO))
        assertEquals(DiceStyleId.CLASSIC_IVORY, ThemeUnlockManager.resolveDiceStyle(DiceStyleId.MIDNIGHT_GOLD, oneLudo))

        val twoLudo = listOf(win(1L, GameId.LUDO), win(2L, GameId.LUDO))
        assertEquals(DiceStyleId.MIDNIGHT_GOLD, ThemeUnlockManager.resolveDiceStyle(DiceStyleId.MIDNIGHT_GOLD, twoLudo))

        val twoChess = listOf(win(3L, GameId.CHESS), win(4L, GameId.CHESS))
        assertEquals(ChessPieceSetId.MINIMAL, ThemeUnlockManager.resolveChessSet(ChessPieceSetId.MINIMAL, twoChess))
    }
}
