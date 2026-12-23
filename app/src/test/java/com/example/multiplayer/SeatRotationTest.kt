package com.example.multiplayer

import com.example.multiplayer.protocol.SeatRotationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeatRotationTest {

    @Test
    fun localSeatAlwaysMapsToVisualSeatZero() {
        for (seatCount in listOf(2, 3, 4)) {
            for (local in 0 until seatCount) {
                assertEquals(0, SeatRotationHelper.visualSeat(local, local, seatCount))
                val order = SeatRotationHelper.displayOrder(seatCount, local)
                assertEquals(seatCount, order.size)
                assertEquals(local, order.first())
                for (visual in 0 until seatCount) {
                    val raw = SeatRotationHelper.rawSeat(visual, local, seatCount)
                    assertEquals(visual, SeatRotationHelper.visualSeat(raw, local, seatCount))
                }
            }
        }
    }

    @Test
    fun ludoLocalCornerAlwaysRotatesToBottomLeft() {
        for (corner in 0..3) {
            assertEquals(3, SeatRotationHelper.ludoVisualCorner(corner, corner))
        }
    }

    @Test
    fun sholoFlipsOnlyForSeatOne() {
        assertFalse(SeatRotationHelper.sholoShouldFlipForLocalSeat(0))
        assertTrue(SeatRotationHelper.sholoShouldFlipForLocalSeat(1))
    }
}
