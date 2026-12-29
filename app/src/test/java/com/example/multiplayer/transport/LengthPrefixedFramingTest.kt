package com.example.multiplayer.transport

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException

class LengthPrefixedFramingTest {

    @Test
    fun roundTripUtf8AndEmojiJson() {
        val message = """{"type":"CHAT","name":"Rafi🎲","text":"Ready — let's play!"}"""
        val out = ByteArrayOutputStream()
        LengthPrefixedFraming.writeFrame(out, message.toByteArray(Charsets.UTF_8))

        val input = ByteArrayInputStream(out.toByteArray())
        val decoded = LengthPrefixedFraming.readFrame(input)
        assertEquals(message, decoded?.toString(Charsets.UTF_8))
        assertNull(LengthPrefixedFraming.readFrame(input))
    }

    @Test
    fun streamingDecoderHandlesOneByteFragments() {
        val payloads = listOf(
            """{"seq":1,"kind":"ROLL_REQ"}""",
            """{"seq":2,"kind":"ROLL_REVEAL","value":6}""",
            """{"seq":3,"kind":"SNAPSHOT","emoji":"♟"}""",
        )
        val combined = ByteArrayOutputStream()
        payloads.forEach { combined.write(LengthPrefixedFraming.encodeUtf8(it)) }
        val stream = combined.toByteArray()

        val decoder = LengthPrefixedFraming.StreamingFrameDecoder()
        val received = mutableListOf<String>()
        for (byte in stream) {
            decoder.feed(byteArrayOf(byte)).forEach { frame ->
                received.add(frame.toString(Charsets.UTF_8))
            }
        }
        assertEquals(payloads, received)
        assertEquals(0, decoder.bufferedBytes())
    }

    @Test
    fun streamingDecoderHandlesConcatenatedFramesInSingleChunk() {
        val first = """{"a":1}"""
        val second = """{"b":2}"""
        val merged = LengthPrefixedFraming.encodeUtf8(first) + LengthPrefixedFraming.encodeUtf8(second)

        val decoder = LengthPrefixedFraming.StreamingFrameDecoder()
        val frames = decoder.feed(merged)
        assertEquals(2, frames.size)
        assertEquals(first, frames[0].toString(Charsets.UTF_8))
        assertEquals(second, frames[1].toString(Charsets.UTF_8))
        assertEquals(0, decoder.bufferedBytes())
    }

    @Test(expected = IllegalArgumentException::class)
    fun encodeRejectsEmptyPayload() {
        LengthPrefixedFraming.encode(ByteArray(0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun encodeRejectsOversizedPayload() {
        LengthPrefixedFraming.encode(ByteArray(LengthPrefixedFraming.MAX_PAYLOAD_BYTES + 1))
    }

    @Test(expected = IOException::class)
    fun readFrameRejectsZeroLengthHeader() {
        val bytes = byteArrayOf(0, 0, 0, 0)
        LengthPrefixedFraming.readFrame(ByteArrayInputStream(bytes))
    }

    @Test(expected = IOException::class)
    fun readFrameRejectsNegativeLengthHeader() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
        LengthPrefixedFraming.readFrame(ByteArrayInputStream(bytes))
    }

    @Test(expected = IOException::class)
    fun readFrameRejectsOversizedLengthHeader() {
        val huge = LengthPrefixedFraming.MAX_PAYLOAD_BYTES + 10
        val bytes = byteArrayOf(
            ((huge ushr 24) and 0xFF).toByte(),
            ((huge ushr 16) and 0xFF).toByte(),
            ((huge ushr 8) and 0xFF).toByte(),
            (huge and 0xFF).toByte(),
        )
        LengthPrefixedFraming.readFrame(ByteArrayInputStream(bytes))
    }

    @Test(expected = EOFException::class)
    fun readFrameThrowsOnTruncatedHeader() {
        LengthPrefixedFraming.readFrame(ByteArrayInputStream(byteArrayOf(0, 0)))
    }

    @Test(expected = EOFException::class)
    fun readFrameThrowsOnTruncatedPayload() {
        val bytes = byteArrayOf(0, 0, 0, 10, 1, 2, 3)
        LengthPrefixedFraming.readFrame(ByteArrayInputStream(bytes))
    }

    @Test
    fun cleanEmptyStreamReturnsNull() {
        assertNull(LengthPrefixedFraming.readFrame(ByteArrayInputStream(ByteArray(0))))
    }

    @Test
    fun encodedHeaderMatchesBigEndianLength() {
        val payload = byteArrayOf(10, 20, 30, 40, 50)
        val encoded = LengthPrefixedFraming.encode(payload)
        assertEquals(payload.size, LengthPrefixedFraming.readBigEndianInt(encoded, 0))
        assertArrayEquals(payload, encoded.copyOfRange(4, encoded.size))
        assertTrue(encoded.size == payload.size + LengthPrefixedFraming.HEADER_BYTES)
    }
}
