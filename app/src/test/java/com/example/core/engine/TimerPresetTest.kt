package com.example.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerPresetTest {

    @Test
    fun noTimer_isHiddenAndDisabledInBluetooth() {
        val btOptions = TurnTimerPreset.availableFor(MatchMode.BLUETOOTH)
        assertFalse(btOptions.contains(TurnTimerPreset.NO_TIMER))
        assertEquals(30, TurnTimerPreset.NO_TIMER.secondsFor(GameId.LUDO, MatchMode.BLUETOOTH))

        val offlineOptions = TurnTimerPreset.availableFor(MatchMode.PASS_AND_PLAY)
        assertTrue(offlineOptions.contains(TurnTimerPreset.NO_TIMER))
        assertEquals(0, TurnTimerPreset.NO_TIMER.secondsFor(GameId.LUDO, MatchMode.PASS_AND_PLAY))
    }

    @Test
    fun presets_mapGameSpecificDurations() {
        assertEquals(15, TurnTimerPreset.NORMAL.secondsFor(GameId.TIC_TAC_TOE, MatchMode.PASS_AND_PLAY))
        assertEquals(20, TurnTimerPreset.NORMAL.secondsFor(GameId.DOTS_AND_BOXES, MatchMode.PASS_AND_PLAY))
        assertEquals(600, TurnTimerPreset.NORMAL.secondsFor(GameId.CHESS, MatchMode.PASS_AND_PLAY))
        assertEquals(300, TurnTimerPreset.BLITZ.secondsFor(GameId.CHESS, MatchMode.PASS_AND_PLAY))
        assertEquals(900, TurnTimerPreset.RELAXED.secondsFor(GameId.CHESS, MatchMode.PASS_AND_PLAY))
    }
}
