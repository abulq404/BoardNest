package com.example.data

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsAndRivalryTest {

    private fun rec(
        id: Long,
        gameId: GameId,
        won: Boolean,
        draw: Boolean,
        turns: Int,
        ts: Long,
    ) = MatchRecord(
        id = id,
        gameId = gameId,
        mode = MatchMode.COMPUTER,
        wonByHuman = won,
        isDraw = draw,
        humanScore = if (won) 10 else 5,
        topScore = 10,
        turns = turns,
        boardSize = 5,
        finishedAtEpochMs = ts,
    )

    @Test
    fun computeAggregate_ignoresZeroMoveExitsAndTracksStreaks() {
        val records = listOf(
            rec(1L, GameId.LUDO, won = true, draw = false, turns = 20, ts = 1L),
            rec(2L, GameId.LUDO, won = false, draw = false, turns = 0, ts = 2L), // ignored
            rec(3L, GameId.CHESS, won = true, draw = false, turns = 34, ts = 3L),
            rec(4L, GameId.CARROM, won = false, draw = false, turns = 12, ts = 4L),
            rec(5L, GameId.TIC_TAC_TOE, won = true, draw = false, turns = 5, ts = 5L),
            rec(6L, GameId.DOTS_AND_BOXES, won = false, draw = true, turns = 24, ts = 6L),
        )
        val agg = StatsAndRivalry.computeAggregate(records)
        assertEquals(5, agg.played)
        assertEquals(3, agg.won)
        assertEquals(1, agg.lost)
        assertEquals(1, agg.draw)
        assertEquals(2, agg.bestStreak)
        assertEquals(0, agg.currentStreak)
    }

    @Test
    fun rivalryRecord_formatsScoreWithoutSlashFractions() {
        val r = RivalryRecord(opponentKey = "name:rafi", opponentName = "Rafi", wins = 3, losses = 2, draws = 1)
        assertEquals("You 3 – 2 Rafi", r.formatScore())
    }
}
