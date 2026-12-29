package com.example.games.ludo

import com.example.ai.LudoAi
import com.example.core.engine.CommitRevealDie
import com.example.core.engine.DiceRoller
import com.example.core.engine.Difficulty
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FixedDie(private vararg val rolls: Int) : DiceRoller {
    private var idx = 0
    override fun rollDie(sides: Int): Int {
        val value = rolls[idx.coerceAtMost(rolls.lastIndex)]
        idx++
        return value
    }
}

class LudoEngineTest {

    private val engine = LudoEngine()

    private fun twoPlayerSeats() = listOf(
        PlayerSeat(0, "Player 1", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Computer", SeatKind.COMPUTER, colorIndex = 1),
    )

    private fun fourPlayerSeats() = listOf(
        PlayerSeat(0, "P1", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "P2", SeatKind.HUMAN, colorIndex = 1),
        PlayerSeat(2, "P3", SeatKind.HUMAN, colorIndex = 2),
        PlayerSeat(3, "P4", SeatKind.HUMAN, colorIndex = 3),
    )

    @Test
    fun twoPlayerUsesOppositeDiagonalCornersAndDistinctColors() {
        val s = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        assertEquals(listOf(3, 1), s.seatCorners)
        assertEquals(2, s.seats.map { it.colorIndex }.toSet().size)
        assertEquals(1, s.seats[0].colorIndex) // Sky (Bottom-Left)
        assertEquals(2, s.seats[1].colorIndex) // Emerald (Top-Right)
    }

    @Test
    fun threeAndFourPlayerHaveDistinctColorsAndContiguousSeats() {
        val three = listOf(
            PlayerSeat(0, "A", SeatKind.HUMAN, 0),
            PlayerSeat(1, "B", SeatKind.HUMAN, 1),
            PlayerSeat(2, "Off", SeatKind.OFF, 2),
            PlayerSeat(3, "C", SeatKind.HUMAN, 3),
        )
        val s3 = engine.initialState(three, RuleConfig(), seed = 1L)
        assertEquals(3, s3.seats.size)
        assertEquals(listOf(0, 1, 2), s3.seats.map { it.seatIndex })
        assertEquals(3, s3.seats.map { it.colorIndex }.toSet().size)

        val s4 = engine.initialState(fourPlayerSeats(), RuleConfig(), seed = 1L)
        assertEquals(4, s4.seats.size)
        assertEquals(4, s4.seats.map { it.colorIndex }.toSet().size)
    }

    @Test
    fun exitYardRequiresSixByDefaultAndAllowsOneWhenEnabled() {
        val classic = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        val rolled1 = engine.applyMove(classic, 0, LudoMove.RollDie, FixedDie(1)).newState
        assertEquals("NO_MOVES", rolled1.statusCode)
        assertEquals(listOf(LudoMove.SkipTurn), engine.legalMoves(rolled1, 0))

        val rolled6 = engine.applyMove(classic, 0, LudoMove.RollDie, FixedDie(6)).newState
        assertTrue(engine.canMoveToken(rolled6, 0, 0, 6))
        val moved = engine.applyMove(rolled6, 0, LudoMove.MoveToken(0))
        assertTrue(moved.accepted)
        assertEquals(0, moved.newState.tokenProgress[0][0])
        assertTrue(moved.bonusTurn)
        assertEquals(0, moved.nextSeatIndex)

        val quick = engine.initialState(twoPlayerSeats(), RuleConfig(flags = mapOf(LudoRules.FLAG_EXIT_ONE_OR_SIX to true)), seed = 1L)
        val quickRoll1 = engine.applyMove(quick, 0, LudoMove.RollDie, FixedDie(1)).newState
        assertTrue(engine.canMoveToken(quickRoll1, 0, 0, 1))
    }

    @Test
    fun tripleSixVoidsTurnAndOptionallyCancelsEntireStreak() {
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        val r1 = engine.applyMove(base, 0, LudoMove.RollDie, FixedDie(6)).newState
        val m1 = engine.applyMove(r1, 0, LudoMove.MoveToken(0)).newState
        val r2 = engine.applyMove(m1, 0, LudoMove.RollDie, FixedDie(6)).newState
        val m2 = engine.applyMove(r2, 0, LudoMove.MoveToken(0)).newState
        assertEquals(6, m2.tokenProgress[0][0])
        assertEquals(2, m2.consecutiveSixes)
        val r3 = engine.applyMove(m2, 0, LudoMove.RollDie, FixedDie(6)).newState
        assertEquals("TRIPLE_SIX", r3.statusCode)
        assertEquals(1, r3.currentSeatIndex)
        assertEquals(6, r3.tokenProgress[0][0]) // Default cancels 3rd six only

        val cancelAll = engine.initialState(twoPlayerSeats(), RuleConfig(flags = mapOf(LudoRules.FLAG_CANCEL_STREAK to true)), seed = 1L)
        val c1 = engine.applyMove(cancelAll, 0, LudoMove.RollDie, FixedDie(6)).newState
        val cm1 = engine.applyMove(c1, 0, LudoMove.MoveToken(0)).newState
        val c2 = engine.applyMove(cm1, 0, LudoMove.RollDie, FixedDie(6)).newState
        val cm2 = engine.applyMove(c2, 0, LudoMove.MoveToken(0)).newState
        val c3 = engine.applyMove(cm2, 0, LudoMove.RollDie, FixedDie(6)).newState
        assertEquals("TRIPLE_SIX", c3.statusCode)
        assertEquals(1, c3.currentSeatIndex)
        assertEquals(-1, c3.tokenProgress[0][0]) // Entire streak reverted!
    }

    @Test
    fun safeStarSquarePreventsCapture() {
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        // Seat 0 corner 3 start = 39; safe star at outer track 47 => seat 0 progress 8.
        // Seat 1 corner 1 start = 13; outer track 47 => (47 - 13 + 52) % 52 = 34.
        val setup = base.copy(
            tokenProgress = listOf(listOf(4, -1, -1, -1), listOf(34, -1, -1, -1)),
            currentRoll = 4,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        val res = engine.applyMove(setup, 0, LudoMove.MoveToken(0))
        assertTrue(res.accepted)
        assertEquals(8, res.newState.tokenProgress[0][0])
        assertEquals(34, res.newState.tokenProgress[1][0]) // NOT captured!
        assertEquals(0, res.newState.capturesBySeat[0])
    }

    @Test
    fun captureSendsLoneOpponentToYardAndAwardsBonusRoll() {
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        // Outer track 44 ((39 + 5) % 52) is NOT safe. Seat 0 progress 5; Seat 1 progress (44 - 13 + 52) % 52 = 31.
        val setup = base.copy(
            tokenProgress = listOf(listOf(2, -1, -1, -1), listOf(31, -1, -1, -1)),
            currentRoll = 3,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        val res = engine.applyMove(setup, 0, LudoMove.MoveToken(0))
        assertTrue(res.accepted)
        assertEquals(5, res.newState.tokenProgress[0][0])
        assertEquals(-1, res.newState.tokenProgress[1][0]) // Captured back to yard!
        assertEquals(1, res.newState.capturesBySeat[0])
        assertTrue(res.newState.hasCutBySeat[0])
        assertTrue(res.bonusTurn)
        assertEquals(0, res.nextSeatIndex)
    }

    @Test
    fun blockadeBlocksOpponentButOwnerCanSplit() {
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(flags = mapOf(LudoRules.FLAG_BLOCKADE to true)), seed = 1L)
        // Seat 1 puts 2 tokens on outer track 44 (relative 31 for corner 1).
        val setup = base.copy(
            tokenProgress = listOf(listOf(2, -1, -1, -1), listOf(31, 31, -1, -1)),
            currentRoll = 4,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        // Seat 0 cannot land on or jump past track 5.
        assertFalse(engine.canMoveToken(setup, 0, 0, 3))
        assertFalse(engine.canMoveToken(setup, 0, 0, 4))
        // Seat 1 CAN split their own blockade.
        assertTrue(engine.canMoveToken(setup, 1, 0, 2))
    }

    @Test
    fun mustCutBeforeHomeLaneBlocksEntryUntilCapture() {
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(flags = mapOf(LudoRules.FLAG_MUST_CUT to true)), seed = 1L)
        val blocked = base.copy(
            tokenProgress = listOf(listOf(49, -1, -1, -1), listOf(-1, -1, -1, -1)),
            hasCutBySeat = listOf(false, false),
            currentRoll = 3,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        assertFalse(engine.canMoveToken(blocked, 0, 0, 3))
        assertTrue(engine.canMoveToken(blocked, 0, 0, 1)) // Progress 50 is still outer track

        val allowed = blocked.copy(hasCutBySeat = listOf(true, false))
        assertTrue(engine.canMoveToken(allowed, 0, 0, 3))
    }

    @Test
    fun exactFinishAt56AndWinDetection() {
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        val nearWin = base.copy(
            tokenProgress = listOf(listOf(54, 56, 56, 56), listOf(-1, -1, -1, -1)),
            currentRoll = 3,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        assertFalse(engine.canMoveToken(nearWin, 0, 0, 3)) // Overshoots 56!
        assertTrue(engine.canMoveToken(nearWin, 0, 0, 2))

        val exactWin = nearWin.copy(currentRoll = 2)
        val res = engine.applyMove(exactWin, 0, LudoMove.MoveToken(0))
        assertTrue(res.accepted)
        assertEquals(TurnPhase.FINISHED, res.newState.phase)
        val outcome = engine.isTerminal(res.newState)
        assertNotNull(outcome)
        assertEquals(listOf(0), outcome?.winnerSeats)
    }

    @Test
    fun commitRevealDieVerificationAnd6000RollDistribution() {
        val die = CommitRevealDie()
        val counts = IntArray(7)
        repeat(6000) { i ->
            val v = die.rollDie(6)
            assertTrue(v in 1..6)
            counts[v]++
            if (i < 50) {
                val (c, r) = die.commit(i.toLong(), v)
                assertTrue(CommitRevealDie.verify(c, r))
            }
        }
        // Loose chi-square sanity bounds around expected 1000 per face
        for (face in 1..6) {
            assertTrue("Face $face count ${counts[face]} out of bounds", counts[face] in 820..1180)
        }
    }

    @Test
    fun serializeDeserializeAndUndoRoundTrip() {
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        val rolled = engine.applyMove(base, 0, LudoMove.RollDie, FixedDie(6)).newState
        val moved = engine.applyMove(rolled, 0, LudoMove.MoveToken(0)).newState
        val restored = engine.deserialize(engine.serialize(moved))
        assertEquals(engine.stateChecksum(moved), engine.stateChecksum(restored))
        assertFalse(engine.canUndo(restored, MatchMode.COMPUTER))
        val undone = engine.undo(restored)
        assertNotNull(undone)
        assertEquals(-1, undone!!.tokenProgress[0][0])
        assertNull(engine.isTerminal(undone))
    }

    @Test
    fun hardAiAlwaysReturnsLegalMove() {
        val ai = LudoAi(engine)
        val base = engine.initialState(twoPlayerSeats(), RuleConfig(), seed = 1L)
        val rolled = engine.applyMove(base, 0, LudoMove.RollDie, FixedDie(6)).newState
        val move = ai.chooseMove(rolled, 0, Difficulty.HARD, seed = 42L)
        assertNotNull(move)
        assertTrue(move in engine.legalMoves(rolled, 0))
    }
}
