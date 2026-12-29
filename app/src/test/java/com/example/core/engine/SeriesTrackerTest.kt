package com.example.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesTrackerTest {

    @Test
    fun bestOfThree_advancesOnlyOnWinsAndIgnoresDraws() {
        var s = SeriesTracker.start(SeriesFormat.BEST_OF_3)
        s = SeriesTracker.recordOutcome(s, winnerSeat = null, isDraw = true)
        assertEquals(0, s.winsSeat0)
        assertEquals(0, s.winsSeat1)
        assertEquals(1, s.draws)
        assertFalse(s.isSeriesComplete)
        assertNull(s.championSeat)

        s = SeriesTracker.recordOutcome(s, winnerSeat = 0, isDraw = false)
        assertEquals(1, s.winsSeat0)
        assertEquals("Series: You 1 – 0 Rafi", s.scoreLine("You", "Rafi"))
        assertFalse(s.isSeriesComplete)

        s = SeriesTracker.recordOutcome(s, winnerSeat = 0, isDraw = false)
        assertTrue(s.isSeriesComplete)
        assertEquals(0, s.championSeat)
    }

    @Test
    fun bestOfFive_requiresThreeWins() {
        var s = SeriesTracker.start(SeriesFormat.BEST_OF_5)
        s = SeriesTracker.recordOutcome(s, 1, false)
        s = SeriesTracker.recordOutcome(s, 1, false)
        assertFalse(s.isSeriesComplete)
        s = SeriesTracker.recordOutcome(s, 1, false)
        assertTrue(s.isSeriesComplete)
        assertEquals(1, s.championSeat)
    }
}
