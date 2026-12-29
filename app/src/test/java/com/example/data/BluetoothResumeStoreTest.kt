package com.example.data

import com.example.core.engine.GameId
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothResumeStoreTest {

    @Test
    fun policy_savesOnlyUnexpectedDisconnectsAfterFirstMove() {
        assertFalse(BluetoothResumePolicy.shouldSaveOnDisconnect(turnNumber = 0, isMatchFinished = false, wasIntentionalLeave = false))
        assertFalse(BluetoothResumePolicy.shouldSaveOnDisconnect(turnNumber = 5, isMatchFinished = true, wasIntentionalLeave = false))
        assertFalse(BluetoothResumePolicy.shouldSaveOnDisconnect(turnNumber = 5, isMatchFinished = false, wasIntentionalLeave = true))
        assertTrue(BluetoothResumePolicy.shouldSaveOnDisconnect(turnNumber = 5, isMatchFinished = false, wasIntentionalLeave = false))
    }

    @Test
    fun homeCardTitle_includesOpponentName() {
        val rec = BluetoothResumeRecord(
            matchId = "m1",
            roomId = "r1",
            gameId = GameId.LUDO,
            opponentPeerId = "peer1",
            opponentName = "Rafi",
            localSeatIndex = 0,
            lastSeq = 12L,
            turnNumber = 4,
            seats = listOf(PlayerSeat(0, "You", SeatKind.HUMAN)),
            rules = RuleConfig(),
            serializedState = "{}",
            checksum = "abc",
            savedAtEpochMs = 1L,
        )
        assertEquals("Paused with Rafi", BluetoothResumePolicy.homeCardTitle(rec))
    }
}
