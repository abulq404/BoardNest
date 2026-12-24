package com.example.multiplayer

import com.example.multiplayer.protocol.DiceCommitPayload
import com.example.multiplayer.protocol.FairDiceProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FairDiceCommitRevealTest {

    @Test
    fun validCommitAndRevealPassesVerification() {
        val pending = FairDiceProtocol.createCommit(
            turnSeq = 4,
            rollIndex = 1,
            seatIndex = 0,
            hostRoll = 5,
            hostNonceHex = "0123456789abcdef"
        )
        val commitPayload = DiceCommitPayload(
            turnSeq = pending.turnSeq,
            rollIndex = pending.rollIndex,
            seatIndex = pending.seatIndex,
            commitmentHex = pending.commitmentHex
        )
        val reveal = FairDiceProtocol.buildReveal(pending, clientNonceHex = "fedcba9876543210")

        assertTrue(FairDiceProtocol.verifyReveal(commitPayload, reveal))
        assertTrue(reveal.finalDieValue in 1..6)
        assertEquals(
            FairDiceProtocol.deriveFinalRoll(5, "fedcba9876543210"),
            reveal.finalDieValue
        )
    }

    @Test
    fun tamperedRollOrNonceFailsVerification() {
        val pending = FairDiceProtocol.createCommit(
            turnSeq = 1,
            rollIndex = 1,
            seatIndex = 1,
            hostRoll = 3,
            hostNonceHex = "aaaaaaaaaaaaaaaa"
        )
        val commitPayload = DiceCommitPayload(
            turnSeq = pending.turnSeq,
            rollIndex = pending.rollIndex,
            seatIndex = pending.seatIndex,
            commitmentHex = pending.commitmentHex
        )
        val goodReveal = FairDiceProtocol.buildReveal(pending, clientNonceHex = "bbbbbbbbbbbbbbbb")

        assertFalse(FairDiceProtocol.verifyReveal(commitPayload, goodReveal.copy(hostRoll = 6)))
        assertFalse(FairDiceProtocol.verifyReveal(commitPayload, goodReveal.copy(hostNonceHex = "cccccccccccccccc")))
        assertFalse(FairDiceProtocol.verifyReveal(commitPayload, goodReveal.copy(finalDieValue = (goodReveal.finalDieValue % 6) + 1)))
        assertFalse(FairDiceProtocol.verifyReveal(commitPayload, goodReveal.copy(seatIndex = 0)))
    }
}
