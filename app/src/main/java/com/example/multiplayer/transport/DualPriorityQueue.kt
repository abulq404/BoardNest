package com.example.multiplayer.transport

import java.util.ArrayDeque

/**
 * Pure-JVM thread-safe dual-priority outgoing packet queue.
 * High-priority items (moves, dice, timer, lobby, ping, reactions, reconnect)
 * ALWAYS dequeue strictly before low-priority items (AVATAR_CHUNK).
 */
class DualPriorityQueue<T>(
    private val highCapacity: Int = 128,
    private val lowCapacity: Int = 64
) {
    private val lock = Object()
    private val highQueue = ArrayDeque<T>()
    private val lowQueue = ArrayDeque<T>()
    private var closed = false

    fun enqueueHigh(item: T): Boolean {
        synchronized(lock) {
            if (closed || highQueue.size >= highCapacity) return false
            highQueue.addLast(item)
            lock.notifyAll()
            return true
        }
    }

    fun enqueueLow(item: T): Boolean {
        synchronized(lock) {
            if (closed || lowQueue.size >= lowCapacity) return false
            lowQueue.addLast(item)
            lock.notifyAll()
            return true
        }
    }

    fun pollNonBlocking(): T? {
        synchronized(lock) {
            if (highQueue.isNotEmpty()) return highQueue.removeFirst()
            if (lowQueue.isNotEmpty()) return lowQueue.removeFirst()
            return null
        }
    }

    fun takeBlocking(): T? {
        synchronized(lock) {
            while (!closed && highQueue.isEmpty() && lowQueue.isEmpty()) {
                try {
                    lock.wait()
                } catch (_: InterruptedException) {
                    return null
                }
            }
            if (highQueue.isNotEmpty()) return highQueue.removeFirst()
            if (lowQueue.isNotEmpty()) return lowQueue.removeFirst()
            return null
        }
    }

    fun close() {
        synchronized(lock) {
            closed = true
            highQueue.clear()
            lowQueue.clear()
            lock.notifyAll()
        }
    }

    fun pendingCount(): Int = synchronized(lock) { highQueue.size + lowQueue.size }
}
