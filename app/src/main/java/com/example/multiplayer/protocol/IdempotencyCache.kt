package com.example.multiplayer.protocol

/**
 * Bounded insertion-order cache to deduplicate retried actions by (senderId, actionId).
 */
class IdempotencyCache(private val maxEntries: Int = 512) {
    private val seen = LinkedHashMap<String, Boolean>(maxEntries, 0.75f, false)

    @Synchronized
    fun recordIfNew(senderId: String, actionId: String): Boolean {
        if (senderId.isBlank() || actionId.isBlank()) return false
        val key = "$senderId|$actionId"
        if (seen.containsKey(key)) return false
        if (seen.size >= maxEntries) {
            val firstKey = seen.keys.firstOrNull()
            if (firstKey != null) seen.remove(firstKey)
        }
        seen[key] = true
        return true
    }

    @Synchronized
    fun contains(senderId: String, actionId: String): Boolean = seen.containsKey("$senderId|$actionId")

    @Synchronized
    fun clear() {
        seen.clear()
    }
}
