package com.example.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WinReasonTest {

    @Test
    fun allTwentyOneReasons_haveNonEmptySingleLineLabels() {
        assertEquals(21, WinReason.entries.size)
        WinReason.entries.forEach { reason ->
            assertTrue(reason.label.isNotBlank())
            assertTrue(!reason.label.contains("\n"))
        }
    }

    @Test
    fun resolve_mapsRawEngineReasonsAccurately() {
        assertEquals(WinReason.LUDO_HOME, WinReason.resolve(GameId.LUDO, false, "COMPLETED"))
        assertEquals(WinReason.LUDO_TIME_OUT, WinReason.resolve(GameId.LUDO, false, "TIMEOUT"))
        assertEquals(WinReason.CHESS_CHECKMATE, WinReason.resolve(GameId.CHESS, false, "CHECKMATE"))
        assertEquals(WinReason.CHESS_STALEMATE, WinReason.resolve(GameId.CHESS, true, "STALEMATE"))
        assertEquals(WinReason.TTT_DRAW, WinReason.resolve(GameId.TIC_TAC_TOE, true, "DRAW"))
        assertEquals(WinReason.DOTS_MOST_BOXES, WinReason.resolve(GameId.DOTS_AND_BOXES, false, "SCORE"))
        assertEquals(WinReason.CARROM_BOARD_CLEARED, WinReason.resolve(GameId.CARROM, false, "CLEARED"))
    }
}
