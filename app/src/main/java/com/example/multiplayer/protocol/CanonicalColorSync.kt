package com.example.multiplayer.protocol

import kotlinx.serialization.Serializable

/**
 * Authoritative seat-to-color mapping broadcast inside START_GAME.
 * Separates visual screen position (local player is always anchored at bottom upright)
 * from canonical piece color (colors never flip across paired phones).
 */
@Serializable
data class SeatAssignment(
    val seatIndex: Int,
    val playerId: String,
    val canonicalColorId: Int,
    val role: SeatRole
)

object CanonicalColorSync {
    /**
     * Maps a canonical seatIndex into a local screen slot (0 = bottom upright, 1..n-1 clockwise)
     * while preserving each seat's canonical colorIndex untouched.
     */
    fun visualSlotForSeat(seatIndex: Int, localSeatIndex: Int, totalSeats: Int): Int {
        if (totalSeats <= 0) return 0
        val safeLocal = localSeatIndex.coerceIn(0, totalSeats - 1)
        return (seatIndex - safeLocal + totalSeats) % totalSeats
    }

    fun canonicalColorForSeat(
        seatIndex: Int,
        assignments: List<SeatAssignment>,
        fallbackColorIndex: Int = seatIndex
    ): Int {
        return assignments.firstOrNull { it.seatIndex == seatIndex }?.canonicalColorId
            ?: fallbackColorIndex
    }

    /**
     * Swaps the canonical colorIds of seat 0 and seat 1 (used by Swap Colors & Rematch).
     */
    fun swapTwoPlayerColors(seats: List<LobbySeatDto>): List<LobbySeatDto> {
        if (seats.size < 2) return seats
        val c0 = seats[0].colorIndex
        val c1 = seats[1].colorIndex
        return seats.mapIndexed { idx, seat ->
            when (idx) {
                0 -> seat.copy(colorIndex = c1)
                1 -> seat.copy(colorIndex = c0)
                else -> seat
            }
        }
    }

    fun buildAssignments(seats: List<LobbySeatDto>): List<SeatAssignment> {
        return seats.map { seat ->
            SeatAssignment(
                seatIndex = seat.seatIndex,
                playerId = seat.peerId ?: "seat_${seat.seatIndex}",
                canonicalColorId = seat.colorIndex,
                role = seat.role
            )
        }
    }
}
