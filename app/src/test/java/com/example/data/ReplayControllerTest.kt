package com.example.data

import com.example.core.engine.GameId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayControllerTest {

    private fun sampleRecord(id: Long, frameCount: Int = 5) = MatchReplayRecord(
        replayId = id,
        gameId = GameId.CHESS,
        player0Name = "You",
        player1Name = "Rafi",
        outcomeSummary = "You won",
        winReasonLabel = "Checkmate",
        finishedAtEpochMs = id,
        frames = List(frameCount) { i ->
            ReplayFrame(moveNumber = i, label = "Move $i", stateJson = "{}")
        },
    )

    @Test
    fun controller_stepsBoundsAndFormatsMoveLabelWithoutSlashes() {
        val ctrl = ReplayController(sampleRecord(1L, frameCount = 4))
        assertEquals("Move 0 of 3", ctrl.moveLabel())
        assertFalse(ctrl.stepBackward())
        assertTrue(ctrl.stepForward())
        assertEquals("Move 1 of 3", ctrl.moveLabel())
        ctrl.jumpToEnd()
        assertEquals("Move 3 of 3", ctrl.moveLabel())
        assertFalse(ctrl.stepForward())
        ctrl.jumpToStart()
        assertEquals("Move 0 of 3", ctrl.moveLabel())
    }

    @Test
    fun policy_capsHistoryAtTenFifoRecords() {
        var list = emptyList<MatchReplayRecord>()
        for (i in 1L..14L) {
            list = ReplayStorePolicy.append(list, sampleRecord(i))
        }
        assertEquals(10, list.size)
        assertEquals(14L, list.first().replayId)
        assertEquals(5L, list.last().replayId)
    }
}
