package com.example.multiplayer.transport

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pure-Kotlin mutex coordinator that serializes start/stop/restart operations
 * on wireless transports so overlapping calls never trigger ALREADY_ADVERTISING
 * or ALREADY_DISCOVERING collisions.
 */
class TransportLifecycleCoordinator(
    private val clearDelayMs: Long = 200L
) {
    private val mutex = Mutex()
    var isAdvertising: Boolean = false
        private set
    var isDiscovering: Boolean = false
        private set

    suspend fun restartAdvertising(
        stopAction: suspend () -> Unit,
        startAction: suspend () -> Unit
    ) {
        mutex.withLock {
            if (isAdvertising || isDiscovering) {
                runCatching { stopAction() }
                isAdvertising = false
                isDiscovering = false
                if (clearDelayMs > 0L) delay(clearDelayMs)
            }
            startAction()
            isAdvertising = true
        }
    }

    suspend fun restartDiscovery(
        stopAction: suspend () -> Unit,
        startAction: suspend () -> Unit
    ) {
        mutex.withLock {
            if (isAdvertising || isDiscovering) {
                runCatching { stopAction() }
                isAdvertising = false
                isDiscovering = false
                if (clearDelayMs > 0L) delay(clearDelayMs)
            }
            startAction()
            isDiscovering = true
        }
    }

    suspend fun stopAll(stopAction: suspend () -> Unit) {
        mutex.withLock {
            runCatching { stopAction() }
            isAdvertising = false
            isDiscovering = false
        }
    }

    suspend fun markAdvertisingStopped() {
        mutex.withLock {
            isAdvertising = false
        }
    }

    suspend fun markDiscoveryStopped() {
        mutex.withLock {
            isDiscovering = false
        }
    }
}

/**
 * Deduplicates discovered rooms arriving concurrently from Nearby Connections,
 * NSD mDNS, and UDP Local Discovery Beacons by canonical roomCode.
 * Prefers direct LAN IP endpoint info when available so QR/IP join is instant.
 */
object RoomDeduplicator {
    fun merge(existing: List<DiscoveredRoom>, incoming: DiscoveredRoom): List<DiscoveredRoom> {
        val codeKey = incoming.roomCode.uppercase()
        val match = existing.firstOrNull { it.roomCode.equals(codeKey, ignoreCase = true) }
        val mergedRoom = if (match == null) {
            incoming
        } else {
            val preferredIp = incoming.hostIp ?: match.hostIp
            val preferredPort = incoming.hostPort ?: match.hostPort
            val preferIncoming = when {
                incoming.endpointId == match.endpointId -> true
                incoming.hostIp != null && match.hostIp == null -> true
                else -> false
            }
            val base = if (preferIncoming) incoming else match
            base.copy(
                hostIp = preferredIp,
                hostPort = preferredPort,
                isWrongGame = incoming.isWrongGame && match.isWrongGame,
                hostName = if (base.hostName == "Host" && incoming.hostName != "Host") incoming.hostName else base.hostName
            )
        }
        val filtered = existing.filterNot { it.roomCode.equals(codeKey, ignoreCase = true) }
        return (filtered + mergedRoom).sortedWith(compareBy<DiscoveredRoom> { it.isWrongGame }.thenBy { it.roomCode })
    }
}
