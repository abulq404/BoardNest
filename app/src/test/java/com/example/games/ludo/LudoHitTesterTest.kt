package com.example.games.ludo

import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LudoHitTesterTest {

    private val engine = LudoEngine()
    private val metrics = LudoBoardMetrics.fromCanvas(width = 900f, height = 900f)

    private fun twoSeats() = listOf(
        PlayerSeat(0, "P1", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "P2", SeatKind.COMPUTER, colorIndex = 1),
    )

    @Test
    fun tappingMovableTokenReturnsValidToken() {
        val state = engine.initialState(twoSeats(), RuleConfig(), seed = 1L).copy(
            tokenProgress = listOf(listOf(4, -1, -1, -1), listOf(-1, -1, -1, -1)),
            currentRoll = 3,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        val (tx, ty) = metrics.tokenVisualCenter(state, 0, 0)
        val hit = LudoHitTester.hitTestToken(tx, ty, metrics, state, 0, engine)
        assertEquals(LudoHitResult.ValidToken(0), hit)
    }

    @Test
    fun tappingUnmovableYardTokenRejectsWithoutFallbackToMovableToken() {
        val state = engine.initialState(twoSeats(), RuleConfig(), seed = 1L).copy(
            tokenProgress = listOf(listOf(4, -1, -1, -1), listOf(-1, -1, -1, -1)),
            currentRoll = 3, // Can move token 0, CANNOT move yard token 1
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        val (yx, yy) = metrics.tokenVisualCenter(state, 0, 1)
        val hit = LudoHitTester.hitTestToken(yx, yy, metrics, state, 0, engine)
        assertEquals(LudoHitResult.BlockedToken, hit)
    }

    @Test
    fun tappingEnemyTokenRejectsCleanly() {
        val state = engine.initialState(twoSeats(), RuleConfig(), seed = 1L).copy(
            tokenProgress = listOf(listOf(4, -1, -1, -1), listOf(10, -1, -1, -1)),
            currentRoll = 2,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        val (ex, ey) = metrics.tokenVisualCenter(state, 1, 0)
        val hit = LudoHitTester.hitTestToken(ex, ey, metrics, state, 0, engine)
        assertEquals(LudoHitResult.BlockedToken, hit)
    }

    @Test
    fun tappingEmptyAreaOutsideBoardReturnsNone() {
        val state = engine.initialState(twoSeats(), RuleConfig(), seed = 1L).copy(
            currentRoll = 6,
            phase = TurnPhase.WAITING_FOR_MOVE,
        )
        val hit = LudoHitTester.hitTestToken(450f, 450f, metrics, state, 0, engine)
        assertTrue(hit is LudoHitResult.None)
    }
}
