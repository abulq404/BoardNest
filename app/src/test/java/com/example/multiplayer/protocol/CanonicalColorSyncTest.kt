package com.example.multiplayer.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class CanonicalColorSyncTest {

    @Test
    fun visualSlotForSeat_anchorsLocalPlayerAtBottom() {
        assertEquals(0, CanonicalColorSync.visualSlotForSeat(seatIndex = 0, localSeatIndex = 0, totalSeats = 2))
        assertEquals(1, CanonicalColorSync.visualSlotForSeat(seatIndex = 1, localSeatIndex = 0, totalSeats = 2))
        // On guest device (localSeatIndex = 1), guest seat 1 appears at slot 0 (bottom)
        assertEquals(0, CanonicalColorSync.visualSlotForSeat(seatIndex = 1, localSeatIndex = 1, totalSeats = 2))
        assertEquals(1, CanonicalColorSync.visualSlotForSeat(seatIndex = 0, localSeatIndex = 1, totalSeats = 2))
    }

    @Test
    fun swapTwoPlayerColors_swapsColorsOnly() {
        val seats = listOf(
            LobbySeatDto(seatIndex = 0, displayName = "Host", colorIndex = 0, role = SeatRole.HOST, isReady = true),
            LobbySeatDto(seatIndex = 1, displayName = "Guest", colorIndex = 2, role = SeatRole.GUEST, isReady = true),
        )
        val swapped = CanonicalColorSync.swapTwoPlayerColors(seats)
        assertEquals(2, swapped[0].colorIndex)
        assertEquals(0, swapped[1].colorIndex)
        assertEquals("Host", swapped[0].displayName)
        assertEquals("Guest", swapped[1].displayName)
    }

    @Test
    fun buildAssignments_preservesCanonicalColorIds() {
        val seats = listOf(
            LobbySeatDto(seatIndex = 0, displayName = "A", peerId = "p0", colorIndex = 3, role = SeatRole.HOST),
            LobbySeatDto(seatIndex = 1, displayName = "B", peerId = "p1", colorIndex = 1, role = SeatRole.GUEST),
        )
        val assignments = CanonicalColorSync.buildAssignments(seats)
        assertEquals(3, CanonicalColorSync.canonicalColorForSeat(0, assignments))
        assertEquals(1, CanonicalColorSync.canonicalColorForSeat(1, assignments))
    }
}
