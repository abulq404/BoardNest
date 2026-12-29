package com.example.multiplayer.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionCooldownTest {

    @Test
    fun trySend_enforcesThreeSecondCooldown() {
        val cooldown = ReactionCooldown(cooldownMs = 3_000L)
        assertTrue(cooldown.trySend(1_000L))
        assertFalse(cooldown.trySend(2_500L))
        assertEquals(1_500L, cooldown.remainingMs(2_500L))
        assertTrue(cooldown.trySend(4_000L))
    }

    @Test
    fun reactions_areEmojiFreeAndClean() {
        assertEquals(4, QuickReaction.entries.size)
        assertEquals(QuickReaction.NICE, QuickReaction.fromCode("nice"))
        assertEquals("GG", QuickReaction.GG.label)
    }
}
