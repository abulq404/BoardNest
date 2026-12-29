package com.example.data

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementEvaluatorTest {

    private fun win(gameId: GameId, mode: MatchMode = MatchMode.COMPUTER, ts: Long = 1L) =
        MatchRecord(
            id = ts,
            gameId = gameId,
            mode = mode,
            wonByHuman = true,
            isDraw = false,
            humanScore = 10,
            topScore = 10,
            turns = 12,
            boardSize = 5,
            finishedAtEpochMs = ts,
        )

    @Test
    fun evaluate_unlocksAllTenBadgesWhenCriteriaMet() {
        val records = listOf(
            win(GameId.LUDO, MatchMode.BLUETOOTH, 1L),
            win(GameId.SHOLO_GUTI, MatchMode.COMPUTER, 2L),
            win(GameId.DOTS_AND_BOXES, MatchMode.COMPUTER, 3L),
            win(GameId.CARROM, MatchMode.COMPUTER, 4L),
            win(GameId.CHESS, MatchMode.COMPUTER, 5L),
            win(GameId.TIC_TAC_TOE, MatchMode.COMPUTER, 6L),
        )
        val eval = AchievementEvaluator.evaluate(records)
        assertEquals(10, AchievementId.entries.size)
        assertEquals(10, eval.unlocked.size)
        assertEquals("6 of 6 games won", eval.allRounderProgressLabel())
        assertTrue(AchievementId.ALL_ROUNDER in eval.unlocked)
        assertTrue(AchievementId.BLUETOOTH_RIVAL in eval.unlocked)
        assertTrue(AchievementId.WIN_STREAK_5 in eval.unlocked)
    }
}
