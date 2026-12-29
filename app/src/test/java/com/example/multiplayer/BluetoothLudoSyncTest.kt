package com.example.multiplayer

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.core.engine.TurnPhase
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoMove
import com.example.multiplayer.protocol.PeerProfileDto
import com.example.multiplayer.session.ConnectionStatus
import com.example.multiplayer.session.MultiplayerSessionManager
import com.example.multiplayer.transport.LoopbackFakeTransport
import com.example.multiplayer.transport.LoopbackHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BluetoothLudoSyncTest {

    @Test
    fun ludoSeatMappingRollAckAndNoMovesAutoSkipNeverFreeze() = runTest {
        val hub = LoopbackHub()
        val hostTransport = LoopbackFakeTransport("bt_host", hub)
        val guestTransport = LoopbackFakeTransport("bt_guest", hub)

        val hostSession = MultiplayerSessionManager(
            scope = this,
            localPeerId = "host_id",
            enableBackgroundTimers = true,
            clockMs = { testScheduler.currentTime },
        )
        val guestSession = MultiplayerSessionManager(
            scope = this,
            localPeerId = "guest_id",
            enableBackgroundTimers = true,
            clockMs = { testScheduler.currentTime },
        )

        hostSession.attachTransport(hostTransport, GameId.LUDO, MatchMode.BLUETOOTH, PeerProfileDto("host_id", "Host"))
        guestSession.attachTransport(guestTransport, GameId.LUDO, MatchMode.BLUETOOTH, PeerProfileDto("guest_id", "Guest"))

        guestSession.startScanning()
        hostSession.hostRoom()
        advanceTimeBy(100)

        guestSession.joinRoom(guestSession.nearbyState.value.rooms.first())
        advanceTimeBy(100)

        guestSession.toggleLocalReady()
        advanceTimeBy(100)

        hostSession.startMatchAsHost()
        advanceTimeBy(150)

        // Explicit seat mapping must match on both devices.
        assertEquals(0, hostSession.overlayState.value.localSeatIndex)
        assertEquals(1, guestSession.overlayState.value.localSeatIndex)
        assertEquals(ConnectionStatus.CONNECTED, hostSession.overlayState.value.connectionStatus)
        assertEquals(ConnectionStatus.CONNECTED, guestSession.overlayState.value.connectionStatus)
        assertNotNull(hostSession.ludoState.value)
        assertNotNull(guestSession.ludoState.value)

        // Host rolls; drive several turns forward (including NO_MOVES auto-skips & timeouts)
        // and verify game NEVER freezes at 0s and advances turns cleanly.
        val engine = LudoEngine()
        var steps = 0
        while (steps < 6 && hostSession.ludoState.value?.phase != TurnPhase.FINISHED) {
            val hState = hostSession.ludoState.value!!
            val activeSeat = hState.currentSeatIndex
            val activeMgr = if (activeSeat == 0) hostSession else guestSession

            when (hState.phase) {
                TurnPhase.WAITING_FOR_ROLL -> {
                    activeMgr.submitLudoRollRequest()
                    advanceTimeBy(200)
                    // After reveal/snapshot, Guest pendingRollAck MUST be cleared.
                    assertFalse("Guest pendingRollAck must clear after reveal/snapshot", guestSession.overlayState.value.pendingRollAck)
                    assertNotNull(hostSession.ludoState.value!!.currentRoll)
                }
                TurnPhase.WAITING_FOR_MOVE -> {
                    if (hState.statusCode == "NO_MOVES") {
                        // Auto-skip should advance turn automatically (~700ms) without stalling.
                        val prevTurn = hState.turnNumber
                        advanceTimeBy(1000)
                        assertTrue(
                            "Host NO_MOVES auto-skip must advance turn",
                            hostSession.ludoState.value!!.turnNumber > prevTurn ||
                                hostSession.ludoState.value!!.currentSeatIndex != activeSeat,
                        )
                    } else {
                        val moveToken = engine.legalMoves(hState, activeSeat).filterIsInstance<LudoMove.MoveToken>().firstOrNull()
                        if (moveToken != null) {
                            activeMgr.submitLudoTokenMove(moveToken.tokenIndex)
                            advanceTimeBy(200)
                        } else {
                            advanceTimeBy(1000)
                        }
                    }
                }
                else -> advanceTimeBy(200)
            }
            steps++
        }

        // Verify timeout auto-action never stalls at 0s (advance past 30s turn clock + buffer).
        val beforeTimeout = hostSession.ludoState.value!!
        val beforeSeq = beforeTimeout.turnNumber
        val beforeSeat = beforeTimeout.currentSeatIndex
        val beforePhase = beforeTimeout.phase
        advanceTimeBy(32_500)
        val afterTimeout = hostSession.ludoState.value!!
        assertTrue(
            "Turn must advance or change phase after timeout (never freeze at 0s)",
            afterTimeout.turnNumber > beforeSeq ||
                afterTimeout.currentSeatIndex != beforeSeat ||
                afterTimeout.phase != beforePhase ||
                afterTimeout.phase == TurnPhase.FINISHED,
        )
        assertTrue(
            "Guest must stay synced with Host turnNumber",
            guestSession.ludoState.value!!.turnNumber == afterTimeout.turnNumber,
        )

        hostSession.detachTransport()
        guestSession.detachTransport()
    }

    @Test
    fun ticTacToeMultiplayerSyncsMovesAndAlternatesFirstMoverOnRematch() = runTest {
        val hub = LoopbackHub()
        val hostTransport = LoopbackFakeTransport("ttt_host", hub)
        val guestTransport = LoopbackFakeTransport("ttt_guest", hub)

        val hostSession = MultiplayerSessionManager(this, localPeerId = "h", enableBackgroundTimers = false)
        val guestSession = MultiplayerSessionManager(this, localPeerId = "g", enableBackgroundTimers = false)

        hostSession.attachTransport(hostTransport, GameId.TIC_TAC_TOE, MatchMode.SAME_WIFI, PeerProfileDto("h", "Host"))
        guestSession.attachTransport(guestTransport, GameId.TIC_TAC_TOE, MatchMode.SAME_WIFI, PeerProfileDto("g", "Guest"))

        guestSession.startScanning()
        hostSession.hostRoom()
        advanceUntilIdle()
        guestSession.joinRoom(guestSession.nearbyState.value.rooms.first())
        advanceUntilIdle()
        guestSession.toggleLocalReady()
        advanceUntilIdle()

        hostSession.startMatchAsHost()
        advanceUntilIdle()

        assertEquals(0, hostSession.ticTacToeState.value!!.firstSeatIndex)
        assertEquals(0, guestSession.ticTacToeState.value!!.firstSeatIndex)

        // Out-of-turn guest tap ignored
        guestSession.submitTicTacToeMove(4)
        advanceUntilIdle()
        assertEquals(-1, hostSession.ticTacToeState.value!!.board[4])

        // Play quick Classic win for Host: X(0,1,2) vs O(3,4)
        hostSession.submitTicTacToeMove(0); advanceUntilIdle()
        guestSession.submitTicTacToeMove(3); advanceUntilIdle()
        hostSession.submitTicTacToeMove(1); advanceUntilIdle()
        guestSession.submitTicTacToeMove(4); advanceUntilIdle()
        hostSession.submitTicTacToeMove(2); advanceUntilIdle()

        assertEquals(TurnPhase.FINISHED, hostSession.ticTacToeState.value!!.phase)
        assertEquals(0, hostSession.ticTacToeState.value!!.winnerSeatIndex)
        assertEquals(0, guestSession.ticTacToeState.value!!.winnerSeatIndex)
        assertEquals(listOf(1, 0), hostSession.ticTacToeState.value!!.scores)

        // Rematch alternates first mover to seat 1 and preserves cumulative score
        hostSession.requestRematch()
        advanceUntilIdle()
        assertEquals(1, hostSession.ticTacToeState.value!!.firstSeatIndex)
        assertEquals(1, hostSession.ticTacToeState.value!!.currentSeatIndex)
        assertEquals(1, guestSession.ticTacToeState.value!!.currentSeatIndex)
        assertEquals(listOf(1, 0), hostSession.ticTacToeState.value!!.scores)

        hostSession.detachTransport()
        guestSession.detachTransport()
    }
}
