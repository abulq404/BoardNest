package com.example.multiplayer.transport

import com.example.multiplayer.protocol.TransportType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TransportMutexTest {

    @Test
    fun lifecycleCoordinator_serializesConcurrentRestartsWithoutOverlap() = runBlocking {
        val coordinator = TransportLifecycleCoordinator(clearDelayMs = 5L)
        val activeCalls = AtomicInteger(0)
        val maxOverlap = AtomicInteger(0)
        val stopCount = AtomicInteger(0)

        val jobs = (1..6).map { idx ->
            async {
                if (idx % 2 == 0) {
                    coordinator.restartAdvertising(
                        stopAction = {
                            stopCount.incrementAndGet()
                            delay(5L)
                        },
                        startAction = {
                            val now = activeCalls.incrementAndGet()
                            maxOverlap.updateAndGet { prev -> maxOf(prev, now) }
                            delay(10L)
                            activeCalls.decrementAndGet()
                        },
                    )
                } else {
                    coordinator.restartDiscovery(
                        stopAction = {
                            stopCount.incrementAndGet()
                            delay(5L)
                        },
                        startAction = {
                            val now = activeCalls.incrementAndGet()
                            maxOverlap.updateAndGet { prev -> maxOf(prev, now) }
                            delay(10L)
                            activeCalls.decrementAndGet()
                        },
                    )
                }
            }
        }
        jobs.awaitAll()

        assertEquals("Expected zero overlapping radio starts", 1, maxOverlap.get())
        assertTrue("Expected prior state stopped before restarts", stopCount.get() >= 5)

        coordinator.stopAll { stopCount.incrementAndGet() }
        assertFalse(coordinator.isAdvertising)
        assertFalse(coordinator.isDiscovering)
    }

    @Test
    fun roomDeduplicator_mergesNearbyAndLanBeaconAndPrefersDirectIp() {
        val nearby = DiscoveredRoom(
            endpointId = "nearby_abc",
            roomId = "room_4829",
            roomCode = "4829",
            hostName = "Host",
            gameId = "LUDO",
            transportType = TransportType.BLUETOOTH_P2P,
            currentPlayers = 1,
            maxPlayers = 4,
            isWrongGame = false,
            hostIp = null,
            hostPort = null,
        )
        val lanBeacon = DiscoveredRoom(
            endpointId = "bt_192.168.1.5_49500",
            roomId = "room_4829",
            roomCode = "4829",
            hostName = "Nasim",
            gameId = "LUDO",
            transportType = TransportType.BLUETOOTH_P2P,
            currentPlayers = 1,
            maxPlayers = 4,
            isWrongGame = false,
            hostIp = "192.168.1.5",
            hostPort = 49500,
        )
        val wrongGame = DiscoveredRoom(
            endpointId = "bt_xyz",
            roomId = "room_1100",
            roomCode = "1100",
            hostName = "Karim",
            gameId = "CHESS",
            transportType = TransportType.BLUETOOTH_P2P,
            currentPlayers = 1,
            maxPlayers = 2,
            isWrongGame = true,
        )

        var list = RoomDeduplicator.merge(emptyList(), wrongGame)
        list = RoomDeduplicator.merge(list, nearby)
        list = RoomDeduplicator.merge(list, lanBeacon)

        assertEquals(2, list.size)
        // Matching game sorts before wrong-game rooms
        assertEquals("4829", list[0].roomCode)
        assertEquals("192.168.1.5", list[0].hostIp)
        assertEquals(49500, list[0].hostPort)
        assertEquals("Nasim", list[0].hostName)
        assertFalse(list[0].isWrongGame)
        assertEquals("1100", list[1].roomCode)
        assertTrue(list[1].isWrongGame)
    }
}
