package com.example.multiplayer.protocol

/**
 * Pure-Kotlin local seat-offset rotation helpers.
 *
 * Canonical rule:
 *   visualSeat = (rawSeatIndex - localSeatIndex + seatCount) % seatCount
 *
 * Guarantees that EVERY phone sees its own seat anchored at the bottom
 * (or Bottom-Left corner for Ludo), upright at 0 degrees, while retaining
 * canonical host-assigned colors across all devices.
 */
object SeatRotationHelper {
    fun visualSeat(rawSeatIndex: Int, localSeatIndex: Int, seatCount: Int): Int {
        if (seatCount <= 0) return 0
        val normalizedRaw = ((rawSeatIndex % seatCount) + seatCount) % seatCount
        val normalizedLocal = ((localSeatIndex % seatCount) + seatCount) % seatCount
        return (normalizedRaw - normalizedLocal + seatCount) % seatCount
    }

    fun rawSeat(visualSeatIndex: Int, localSeatIndex: Int, seatCount: Int): Int {
        if (seatCount <= 0) return 0
        val normalizedVisual = ((visualSeatIndex % seatCount) + seatCount) % seatCount
        val normalizedLocal = ((localSeatIndex % seatCount) + seatCount) % seatCount
        return (normalizedVisual + normalizedLocal) % seatCount
    }

    /**
     * Ordered list of raw seat indices for UI display, starting with localSeatIndex at index 0.
     */
    fun displayOrder(seatCount: Int, localSeatIndex: Int): List<Int> {
        if (seatCount <= 0) return emptyList()
        return List(seatCount) { visual -> rawSeat(visual, localSeatIndex, seatCount) }
    }

    /**
     * For Ludo, returns the number of clockwise quarter-turns needed to rotate the
     * board so that localSeatIndex's home corner sits at Bottom-Left (corner index 3).
     * Corners: 0=Top-Left, 1=Top-Right, 2=Bottom-Right, 3=Bottom-Left.
     */
    fun ludoQuarterTurnsToBottomLeft(localCorner: Int): Int {
        val norm = ((localCorner % 4) + 4) % 4
        return (3 - norm + 4) % 4
    }

    /**
     * Maps a raw Ludo corner (0=TL,1=TR,2=BR,3=BL) to its visual corner after rotating
     * so that localCorner lands at Bottom-Left (3).
     */
    fun ludoVisualCorner(rawCorner: Int, localCorner: Int): Int {
        val steps = ludoQuarterTurnsToBottomLeft(localCorner)
        return (((rawCorner % 4) + 4) % 4 + steps) % 4
    }

    /**
     * For Sholo Guti (2-player), returns true if the board should be visually flipped 180
     * so localSeatIndex occupies the bottom half (rows 5..8).
     */
    fun sholoShouldFlipForLocalSeat(localSeatIndex: Int): Boolean = localSeatIndex == 1
}
