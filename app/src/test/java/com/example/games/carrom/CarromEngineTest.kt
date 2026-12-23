package com.example.games.carrom

import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CarromEngineTest {

    private val engine = CarromEngine()
    private val seats2 = listOf(
        PlayerSeat(0, "Alice", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Bob", SeatKind.COMPUTER, colorIndex = 1),
    )

    private fun newState(preset: String = CarromEngine.PRESET_CLASSIC): CarromState =
        engine.initialState(seats2, RuleConfig(variantPreset = preset), seed = 1L)

    @Test
    fun initialPackHasCorrectCountsForClassicAndDiscPool() {
        val classic = newState(CarromEngine.PRESET_CLASSIC)
        assertEquals(9, classic.pieces.count { it.type == CarromCoinType.WHITE })
        assertEquals(9, classic.pieces.count { it.type == CarromCoinType.BLACK })
        assertEquals(1, classic.pieces.count { it.type == CarromCoinType.QUEEN })
        assertEquals(1, classic.pieces.count { it.type == CarromCoinType.STRIKER })

        val discPool = newState(CarromEngine.PRESET_DISC_POOL)
        assertEquals(9, discPool.pieces.count { it.type == CarromCoinType.WHITE })
        assertEquals(9, discPool.pieces.count { it.type == CarromCoinType.BLACK })
        assertEquals(0, discPool.pieces.count { it.type == CarromCoinType.QUEEN })
    }

    @Test
    fun maxPowerShotPreventsTunnelingAndStaysInsideBounds() {
        // Place striker facing a single white coin directly ahead with max velocity.
        val pieces = listOf(
            CarromPiece(1, CarromCoinType.WHITE, 0.5, 0.5),
            CarromPiece(CarromGeometry.STRIKER_ID, CarromCoinType.STRIKER, 0.5, 0.8),
        )
        val sim = CarromPhysics.simulateWithSpeed(
            initialPieces = pieces,
            strikerX = 0.5,
            strikerY = 0.8,
            vx0 = 0.0,
            vy0 = -CarromPhysics.MAX_SHOT_SPEED,
            recordFrames = true,
        )
        assertTrue("Striker must collide with coin rather than tunnel through it", sim.touchedAnyCoin)
        assertTrue("Simulation must finish within 8s cap", sim.elapsedSeconds <= CarromPhysics.MAX_SIM_SECONDS + 0.05)
        for (p in sim.finalPieces) {
            if (!p.pocketed) {
                assertTrue("x out of bounds: ${p.x}", p.x >= CarromGeometry.BOARD_MIN && p.x <= CarromGeometry.BOARD_MAX)
                assertTrue("y out of bounds: ${p.y}", p.y >= CarromGeometry.BOARD_MIN && p.y <= CarromGeometry.BOARD_MAX)
            }
        }
        assertTrue("Frames should be recorded for 60 FPS replay", sim.frames.size >= 2)
    }

    @Test
    fun wallBounceKeepsCoinInBoundsAndDissipatesEnergy() {
        val pieces = listOf(
            CarromPiece(CarromGeometry.STRIKER_ID, CarromCoinType.STRIKER, 0.5, 0.5),
        )
        val sim = CarromPhysics.simulateWithSpeed(
            initialPieces = pieces,
            strikerX = 0.5,
            strikerY = 0.5,
            vx0 = 1.2,
            vy0 = 0.0,
            recordFrames = false,
        )
        val striker = sim.finalPieces.first { it.type == CarromCoinType.STRIKER }
        assertFalse(striker.pocketed)
        assertTrue(striker.x >= CarromGeometry.BOARD_MIN + striker.radius - 0.001)
        assertTrue(striker.x <= CarromGeometry.BOARD_MAX - striker.radius + 0.001)
        assertEquals(0.0, striker.vx, 1e-6)
        assertEquals(0.0, striker.vy, 1e-6)
    }

    @Test
    fun queenCoverSuccessAndReturnOnFailure() {
        val state = newState(CarromEngine.PRESET_CLASSIC)
        val queenId = state.pieces.first { it.type == CarromCoinType.QUEEN }.id
        val whiteId = state.pieces.first { it.type == CarromCoinType.WHITE }.id

        // Step 1: Pocket Queen alone -> queenPendingSeat = 0, keep turn
        val afterQueenOnly = engine.resolveShotOutcome(
            state = state,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.6,
            finalPieces = state.pieces.map { if (it.id == queenId) it.copy(pocketed = true) else it },
            pocketed = listOf(CarromPocketEvent(queenId, CarromCoinType.QUEEN, 0)),
            touchedAnyCoin = true,
        )
        assertTrue(afterQueenOnly.bonusTurn)
        assertEquals(0, afterQueenOnly.newState.queenPendingSeat)
        assertFalse(afterQueenOnly.newState.queenCovered)
        assertEquals("QUEEN_PENDING", afterQueenOnly.newState.statusCode)

        // Branch A: Fail to cover on next shot -> Queen returns to center & turn passes
        val afterFail = engine.resolveShotOutcome(
            state = afterQueenOnly.newState,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.5,
            finalPieces = afterQueenOnly.newState.pieces,
            pocketed = emptyList(),
            touchedAnyCoin = true,
        )
        assertFalse(afterFail.bonusTurn)
        assertEquals(1, afterFail.nextSeatIndex)
        assertNull(afterFail.newState.queenPendingSeat)
        assertFalse(afterFail.newState.queenCovered)
        assertEquals("QUEEN_RETURNED", afterFail.newState.statusCode)
        assertFalse(afterFail.newState.pieces.first { it.type == CarromCoinType.QUEEN }.pocketed)

        // Branch B: Cover with own white coin -> Queen covered & keep turn
        val afterCover = engine.resolveShotOutcome(
            state = afterQueenOnly.newState,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.6,
            finalPieces = afterQueenOnly.newState.pieces.map { if (it.id == whiteId) it.copy(pocketed = true) else it },
            pocketed = listOf(CarromPocketEvent(whiteId, CarromCoinType.WHITE, 1)),
            touchedAnyCoin = true,
        )
        assertTrue(afterCover.bonusTurn)
        assertTrue(afterCover.newState.queenCovered)
        assertNull(afterCover.newState.queenPendingSeat)
        assertEquals("QUEEN_COVERED", afterCover.newState.statusCode)
    }

    @Test
    fun pocketingLastCoinBeforeQueenLosesBoard() {
        val state = newState(CarromEngine.PRESET_CLASSIC)
        val whiteIds = state.pieces.filter { it.type == CarromCoinType.WHITE }.map { it.id }
        val lastWhiteId = whiteIds.last()
        val piecesAllWhitesPocketed = state.pieces.map {
            if (it.id in whiteIds) it.copy(pocketed = true) else it
        }
        val res = engine.resolveShotOutcome(
            state = state,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.6,
            finalPieces = piecesAllWhitesPocketed,
            pocketed = listOf(CarromPocketEvent(lastWhiteId, CarromCoinType.WHITE, 0)),
            touchedAnyCoin = true,
        )
        val outcome = engine.isTerminal(res.newState)
        assertNotNull(outcome)
        assertEquals(listOf(1), outcome!!.winnerSeats)
        assertEquals("LAST_COIN_BEFORE_QUEEN", outcome.reason)
    }

    @Test
    fun strikerFoulReturnsOwnCoinOrRecordsDueDebt() {
        val state = newState(CarromEngine.PRESET_CLASSIC)
        val strikerId = CarromGeometry.STRIKER_ID

        // Foul with 0 coins pocketed -> due coin owed by side 0
        val dueRes = engine.resolveShotOutcome(
            state = state,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.6,
            finalPieces = state.pieces,
            pocketed = listOf(CarromPocketEvent(strikerId, CarromCoinType.STRIKER, 0)),
            touchedAnyCoin = false,
        )
        assertEquals("FOUL", dueRes.newState.statusCode)
        assertEquals(1, dueRes.newState.dueCoinsBySide[0])

        // Foul when 1 white coin already pocketed -> coin is returned to board
        val whiteId = state.pieces.first { it.type == CarromCoinType.WHITE }.id
        val stateWithOnePocketed = state.copy(
            pieces = state.pieces.map { if (it.id == whiteId) it.copy(pocketed = true) else it },
            pocketedCountBySeat = listOf(1, 0),
        )
        val returnRes = engine.resolveShotOutcome(
            state = stateWithOnePocketed,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.6,
            finalPieces = stateWithOnePocketed.pieces,
            pocketed = listOf(CarromPocketEvent(strikerId, CarromCoinType.STRIKER, 0)),
            touchedAnyCoin = false,
        )
        assertEquals("FOUL", returnRes.newState.statusCode)
        assertFalse("Pocketed white coin should respawn on board", returnRes.newState.pieces.first { it.id == whiteId }.pocketed)
    }

    @Test
    fun icfExcludesQueenBonusAtTwentyTwoOrMorePoints() {
        val base = newState(CarromEngine.PRESET_ICF)
        val whiteIds = base.pieces.filter { it.type == CarromCoinType.WHITE }.map { it.id }
        val queenId = base.pieces.first { it.type == CarromCoinType.QUEEN }.id
        val blackIds = base.pieces.filter { it.type == CarromCoinType.BLACK }.map { it.id }
        // Clear all whites, Queen covered by white (side 0), leave 2 blacks, score already 22
        val boardCleared = base.pieces.map { p ->
            when {
                p.id in whiteIds -> p.copy(pocketed = true)
                p.id == queenId -> p.copy(pocketed = true)
                p.id in blackIds.drop(2) -> p.copy(pocketed = true)
                else -> p
            }
        }
        val stateAt22 = base.copy(
            pieces = boardCleared,
            scores = listOf(22, 10),
            queenCovered = true,
            queenOwnerSide = 0,
        )
        val res = engine.resolveShotOutcome(
            state = stateAt22,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.5,
            finalPieces = boardCleared,
            pocketed = listOf(CarromPocketEvent(whiteIds.last(), CarromCoinType.WHITE, 0)),
            touchedAnyCoin = true,
        )
        // Only 2 remaining opponent coins counted (Queen bonus excluded at 22+)
        assertEquals(24, res.newState.scores[0])
        assertTrue(res.newState.boardNumber == 2 || engine.isTerminal(res.newState) != null)
    }

    @Test
    fun freestyleScoresBlackWhiteAndQueenCorrectly() {
        val state = newState(CarromEngine.PRESET_FREESTYLE)
        val blackId = state.pieces.first { it.type == CarromCoinType.BLACK }.id
        val whiteId = state.pieces.first { it.type == CarromCoinType.WHITE }.id
        val queenId = state.pieces.first { it.type == CarromCoinType.QUEEN }.id
        val updatedPieces = state.pieces.map {
            if (it.id == blackId || it.id == whiteId || it.id == queenId) it.copy(pocketed = true) else it
        }
        val res = engine.resolveShotOutcome(
            state = state,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.7,
            finalPieces = updatedPieces,
            pocketed = listOf(
                CarromPocketEvent(blackId, CarromCoinType.BLACK, 0),
                CarromPocketEvent(whiteId, CarromCoinType.WHITE, 1),
                CarromPocketEvent(queenId, CarromCoinType.QUEEN, 2),
            ),
            touchedAnyCoin = true,
        )
        // 10 (black) + 20 (white) + 50 (covered queen) = 80
        assertEquals(80, res.newState.scores[0])
        assertTrue(res.newState.queenCovered)
        assertTrue(res.bonusTurn)
    }

    @Test
    fun discPoolWinsImmediatelyWhenOwnCoinsCleared() {
        val state = newState(CarromEngine.PRESET_DISC_POOL)
        val whiteIds = state.pieces.filter { it.type == CarromCoinType.WHITE }.map { it.id }
        val cleared = state.pieces.map { if (it.id in whiteIds) it.copy(pocketed = true) else it }
        val res = engine.resolveShotOutcome(
            state = state,
            seatIndex = 0,
            baselinePos = 0.5,
            dirX = 0.0,
            dirY = -1.0,
            power = 0.6,
            finalPieces = cleared,
            pocketed = listOf(CarromPocketEvent(whiteIds.last(), CarromCoinType.WHITE, 0)),
            touchedAnyCoin = true,
        )
        val outcome = engine.isTerminal(res.newState)
        assertNotNull(outcome)
        assertEquals(listOf(0), outcome!!.winnerSeats)
        assertEquals("BOARD_CLEARED", outcome.reason)
    }

    @Test
    fun timeoutPassSwitchesTurnWithoutFoulAndRoundTripsJson() {
        val state = newState(CarromEngine.PRESET_CLASSIC)
        val res = engine.applyMove(state, 0, CarromMove.TimeoutPass)
        assertTrue(res.accepted)
        assertEquals(1, res.nextSeatIndex)
        assertEquals(0, res.newState.dueCoinsBySide[0])
        assertEquals("TURN_TIMEOUT", res.newState.statusCode)

        val serialized = engine.serialize(res.newState)
        val restored = engine.deserialize(serialized)
        assertEquals(engine.stateChecksum(res.newState), engine.stateChecksum(restored))
        assertTrue(abs(restored.pieces.first().x - res.newState.pieces.first().x) < 1e-6)
    }
}
