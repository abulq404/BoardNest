package com.example.multiplayer.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarChunkerTest {

    @Test
    fun splitAndReassemble_roundTripsBytesWithVerifiedHash() {
        val original = ByteArray(10_500) { i -> (i * 31 % 256).toByte() }
        val hash = AvatarChunker.shortSha256(original)
        assertEquals(12, hash.length)

        val chunks = AvatarChunker.split(original)
        assertTrue(chunks.size >= 6)
        assertTrue(chunks.all { it.hash == hash })

        val reassembler = AvatarChunker.Reassembler(hash, chunks.size)
        for (c in chunks.reversed()) {
            reassembler.addChunk(c.index, c.dataBase64)
        }
        assertTrue(reassembler.isComplete())
        val merged = reassembler.buildVerifiedOrNull()
        assertNotNull(merged)
        assertArrayEquals(original, merged)
    }

    @Test
    fun split_rejectsOversizedPayload() {
        val tooBig = ByteArray(AvatarChunker.MAX_AVATAR_TRANSFER_BYTES + 1)
        assertTrue(AvatarChunker.split(tooBig).isEmpty())
    }

    @Test
    fun reassembler_rejectsHashMismatch() {
        val data = ByteArray(512) { 7 }
        val chunks = AvatarChunker.split(data)
        val reassembler = AvatarChunker.Reassembler("000000000000", chunks.size)
        chunks.forEach { reassembler.addChunk(it.index, it.dataBase64) }
        assertNull(reassembler.buildVerifiedOrNull())
    }
}
