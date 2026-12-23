package com.example.multiplayer

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.games.dots.DotsEdgeMove
import com.example.games.dots.EdgeOrientation
import com.example.multiplayer.protocol.PeerProfileDto
import com.example.multiplayer.session.MultiplayerSessionManager
import com.example.multiplayer.transport.LoopbackFakeTransport
import com.example.multiplayer.transport.LoopbackHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MultiplayerSessionTest {

    @Test
    fun hostAndGuestConnectReadyStartAndPlayDotsAndBoxes() = runTest {
        val hub = LoopbackHub()
        val hostTransport = LoopbackFakeTransport("host_ep", hub)
        val guestTransport = LoopbackFakeTransport("guest_ep", hub)

        val hostSession = MultiplayerSessionManager(
            scope = this,
            localPeerId = "host_id",
            enableBackgroundTimers = false
        )
        val guestSession = MultiplayerSessionManager(
            scope = this,
            localPeerId = "guest_id",
            enableBackgroundTimers = false
        )

        hostSession.attachTransport(
            hostTransport,
            GameId.DOTS_AND_BOXES,
            MatchMode.SAME_WIFI,
            PeerProfileDto("host_id", "Rafi")
        )
        guestSession.attachTransport(
            guestTransport,
            GameId.DOTS_AND_BOXES,
            MatchMode.SAME_WIFI,
            PeerProfileDto("guest_id", "Nila")
        )

        guestSession.startScanning()
        hostSession.hostRoom()
        advanceUntilIdle()

        val foundRooms = guestSession.nearbyState.value.rooms
        assertEquals(1, foundRooms.size)

        guestSession.joinRoom(foundRooms.first())
        advanceUntilIdle()

        assertEquals(1, guestSession.lobbyState.value.localSeatIndex)
        assertFalse(hostSession.lobbyState.value.canStart)

        guestSession.toggleLocalReady()
        advanceUntilIdle()
        assertTrue(hostSession.lobbyState.value.canStart)

        hostSession.startMatchAsHost()
        advanceUntilIdle()

        assertNotNull(hostSession.dotsState.value)
        assertNotNull(guestSession.dotsState.value)
        assertEquals(0, hostSession.overlayState.value.localSeatIndex)
        assertEquals(1, guestSession.overlayState.value.localSeatIndex)

        // Out-of-turn guest move must be ignored cleanly
        guestSession.submitDotsEdge(DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0))
        advanceUntilIdle()
        assertEquals(0, hostSession.dotsState.value!!.claimedEdgeCount())

        // Host makes legal move -> guest receives snapshot and turn switches to seat 1
        hostSession.submitDotsEdge(DotsEdgeMove(EdgeOrientation.HORIZONTAL, 0, 0))
        advanceUntilIdle()
        assertEquals(1, hostSession.dotsState.value!!.claimedEdgeCount())
        assertEquals(1, guestSession.dotsState.value!!.claimedEdgeCount())
        assertEquals(1, guestSession.dotsState.value!!.currentSeatIndex)

        // Guest makes legal move -> host accepts and updates both
        guestSession.submitDotsEdge(DotsEdgeMove(EdgeOrientation.VERTICAL, 0, 0))
        advanceUntilIdle()
        assertEquals(2, hostSession.dotsState.value!!.claimedEdgeCount())
        assertEquals(2, guestSession.dotsState.value!!.claimedEdgeCount())
        assertEquals(0, hostSession.dotsState.value!!.currentSeatIndex)

        hostSession.detachTransport()
        guestSession.detachTransport()
    }

    @Test
    fun ludoFairDiceRollVerifiesOnBothHostAndGuest() = runTest {
        val hub = LoopbackHub()
        val hostTransport = LoopbackFakeTransport("host_ludo", hub)
        val guestTransport = LoopbackFakeTransport("guest_ludo", hub)

        val hostSession = MultiplayerSessionManager(this, localPeerId = "h", enableBackgroundTimers = false)
        val guestSession = MultiplayerSessionManager(this, localPeerId = "g", enableBackgroundTimers = false)

        hostSession.attachTransport(hostTransport, GameId.LUDO, MatchMode.BLUETOOTH, PeerProfileDto("h", "Host"))
        guestSession.attachTransport(guestTransport, GameId.LUDO, MatchMode.BLUETOOTH, PeerProfileDto("g", "Guest"))

        assertEquals(2, hostSession.maxSeatsFor(GameId.LUDO, MatchMode.BLUETOOTH))

        guestSession.startScanning()
        hostSession.hostRoom()
        advanceUntilIdle()

        guestSession.joinRoom(guestSession.nearbyState.value.rooms.first())
        advanceUntilIdle()
        guestSession.toggleLocalReady()
        advanceUntilIdle()
        hostSession.startMatchAsHost()
        advanceUntilIdle()

        hostSession.submitLudoRollRequest()
        advanceUntilIdle()

        assertTrue(hostSession.overlayState.value.verifiedRollsCount >= 1)
        assertTrue(guestSession.overlayState.value.verifiedRollsCount >= 1)
        assertFalse(hostSession.overlayState.value.hasIntegrityMismatch)
        assertFalse(guestSession.overlayState.value.hasIntegrityMismatch)

        hostSession.detachTransport()
        guestSession.detachTransport()
    }

    @Test
    fun hostLeaveNotifiesGuest() = runTest {
        val hub = LoopbackHub()
        val hostTransport = LoopbackFakeTransport("h1", hub)
        val guestTransport = LoopbackFakeTransport("g1", hub)

        val hostSession = MultiplayerSessionManager(this, localPeerId = "h1", enableBackgroundTimers = false)
        val guestSession = MultiplayerSessionManager(this, localPeerId = "g1", enableBackgroundTimers = false)

        hostSession.attachTransport(hostTransport, GameId.SHOLO_GUTI, MatchMode.SAME_WIFI, PeerProfileDto("h1", "Host"))
        guestSession.attachTransport(guestTransport, GameId.SHOLO_GUTI, MatchMode.SAME_WIFI, PeerProfileDto("g1", "Guest"))

        assertEquals(2, hostSession.maxSeatsFor(GameId.SHOLO_GUTI, MatchMode.SAME_WIFI))

        guestSession.startScanning()
        hostSession.hostRoom()
        advanceUntilIdle()
        guestSession.joinRoom(guestSession.nearbyState.value.rooms.first())
        advanceUntilIdle()

        hostSession.leaveSession()
        advanceUntilIdle()
        assertTrue(guestSession.lobbyState.value.hostDisconnected)

        guestSession.detachTransport()
    }
}
