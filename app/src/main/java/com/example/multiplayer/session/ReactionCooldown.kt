package com.example.multiplayer.session

import kotlinx.serialization.Serializable

/**
 * Clean emoji-free quick reaction chips for Bluetooth multiplayer.
 */
@Serializable
enum class QuickReaction(val label: String) {
    NICE("Nice!"),
    OOPS("Oops!"),
    GG("GG"),
    HURRY("Hurry!");

    companion object {
        fun fromCode(code: String?): QuickReaction? =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) }
    }
}

/**
 * Pure-JVM 3-second cooldown gate for outgoing reaction chips.
 */
class ReactionCooldown(
    private val cooldownMs: Long = 3_000L
) {
    private var lastSentAtMs: Long = Long.MIN_VALUE / 2

    fun canSend(nowMs: Long): Boolean = (nowMs - lastSentAtMs) >= cooldownMs

    fun remainingMs(nowMs: Long): Long = (cooldownMs - (nowMs - lastSentAtMs)).coerceAtLeast(0L)

    fun trySend(nowMs: Long): Boolean {
        if (!canSend(nowMs)) return false
        lastSentAtMs = nowMs
        return true
    }

    fun reset() {
        lastSentAtMs = Long.MIN_VALUE / 2
    }
}
