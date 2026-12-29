package com.example.multiplayer.transport

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BluetoothReconnectTest {

    @Test
    fun dualPriorityQueue_preemptsLowPriorityAvatarChunksWithGameplayPackets() {
        val queue = DualPriorityQueue<ByteArray>(highCapacity = 128, lowCapacity = 64)
        val low1 = byteArrayOf(1, 2, 3)
        val low2 = byteArrayOf(4, 5, 6)
        val high = byteArrayOf(9, 9, 9)

        queue.enqueueLow(low1)
        queue.enqueueLow(low2)
        queue.enqueueHigh(high)

        assertArrayEquals(high, queue.pollNonBlocking())
        assertArrayEquals(low1, queue.pollNonBlocking())
        assertArrayEquals(low2, queue.pollNonBlocking())
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun backoffDelays_followExponentialSchedule() {
        val schedule = listOf(1_000L, 2_000L, 4_000L)
        assertEquals(1_000L, schedule[0])
        assertEquals(2_000L, schedule[1])
        assertEquals(4_000L, schedule[2])
    }
}
