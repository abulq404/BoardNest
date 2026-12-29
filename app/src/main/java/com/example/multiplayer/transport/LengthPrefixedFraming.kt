package com.example.multiplayer.transport

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Shared pure-JVM 4-byte big-endian length-prefixed UTF-8 framing codec.
 *
 * Used across Classic Bluetooth RFCOMM, Local LAN TCP, and Wi-Fi Direct TCP so
 * partial reads, concatenated packets, and multi-byte UTF-8 payloads are always
 * decoded cleanly without risking out-of-memory allocations on corrupted streams.
 */
object LengthPrefixedFraming {

    /** Strict upper bound on a single JSON frame payload (256 KiB). */
    const val MAX_PAYLOAD_BYTES: Int = 256 * 1024

    /** Number of header bytes carrying the big-endian payload length. */
    const val HEADER_BYTES: Int = 4

    /**
     * Encodes [payload] as a single byte array: `[len:4-byte BE][payload bytes]`.
     * Rejects empty payloads or payloads exceeding [MAX_PAYLOAD_BYTES].
     */
    fun encode(payload: ByteArray): ByteArray {
        require(payload.size in 1..MAX_PAYLOAD_BYTES) {
            "Frame payload length ${payload.size} out of bounds (1..$MAX_PAYLOAD_BYTES)"
        }
        val frame = ByteArray(HEADER_BYTES + payload.size)
        val len = payload.size
        frame[0] = ((len ushr 24) and 0xFF).toByte()
        frame[1] = ((len ushr 16) and 0xFF).toByte()
        frame[2] = ((len ushr 8) and 0xFF).toByte()
        frame[3] = (len and 0xFF).toByte()
        System.arraycopy(payload, 0, frame, HEADER_BYTES, len)
        return frame
    }

    /** Encodes a UTF-8 string into a framed byte array. */
    fun encodeUtf8(text: String): ByteArray = encode(text.toByteArray(Charsets.UTF_8))

    /**
     * Writes a length-prefixed frame to [outputStream] and flushes immediately.
     * Callers must serialize writes through a single dedicated IO writer coroutine.
     */
    @Throws(IOException::class)
    fun writeFrame(outputStream: OutputStream, payload: ByteArray) {
        val frame = encode(payload)
        outputStream.write(frame)
        outputStream.flush()
    }

    /**
     * Reads exactly one length-prefixed frame from [inputStream].
     *
     * @return the decoded payload bytes, or `null` if EOF occurred cleanly at a frame boundary.
     * @throws IOException if the stream ends mid-frame or reports an invalid length header.
     */
    @Throws(IOException::class)
    fun readFrame(inputStream: InputStream): ByteArray? {
        val header = ByteArray(HEADER_BYTES)
        val first = readHeaderOrEof(inputStream, header)
        if (!first) return null

        val length = readBigEndianInt(header, 0)
        if (length !in 1..MAX_PAYLOAD_BYTES) {
            throw IOException("Invalid frame length: $length (expected 1..$MAX_PAYLOAD_BYTES)")
        }

        val payload = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = inputStream.read(payload, offset, length - offset)
            if (read == -1) {
                throw EOFException("Unexpected EOF while reading frame payload ($offset/$length bytes)")
            }
            offset += read
        }
        return payload
    }

    /** Reads a big-endian 32-bit signed integer from [bytes] starting at [offset]. */
    fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ByteBuffer.wrap(bytes, offset, HEADER_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .int
    }

    private fun readHeaderOrEof(inputStream: InputStream, header: ByteArray): Boolean {
        val firstByte = inputStream.read()
        if (firstByte == -1) return false
        header[0] = firstByte.toByte()
        var offset = 1
        while (offset < HEADER_BYTES) {
            val read = inputStream.read(header, offset, HEADER_BYTES - offset)
            if (read == -1) {
                throw EOFException("Unexpected EOF while reading frame header ($offset/$HEADER_BYTES bytes)")
            }
            offset += read
        }
        return true
    }

    /**
     * Stateful chunk decoder useful for tests and non-blocking byte feeds.
     * Accepts arbitrarily fragmented or concatenated chunks and emits complete payloads.
     */
    class StreamingFrameDecoder(
        private val maxPayloadBytes: Int = MAX_PAYLOAD_BYTES,
    ) {
        private val buffer = ByteArrayOutputStream()

        fun feed(chunk: ByteArray, offset: Int = 0, length: Int = chunk.size): List<ByteArray> {
            if (length <= 0) return emptyList()
            buffer.write(chunk, offset, length)
            val all = buffer.toByteArray()
            val frames = mutableListOf<ByteArray>()
            var cursor = 0

            while (all.size - cursor >= HEADER_BYTES) {
                val payloadLen = readBigEndianInt(all, cursor)
                if (payloadLen !in 1..maxPayloadBytes) {
                    buffer.reset()
                    throw IOException("Invalid frame length: $payloadLen (expected 1..$maxPayloadBytes)")
                }
                val totalFrameLen = HEADER_BYTES + payloadLen
                if (all.size - cursor < totalFrameLen) break
                val payload = all.copyOfRange(cursor + HEADER_BYTES, cursor + totalFrameLen)
                frames.add(payload)
                cursor += totalFrameLen
            }

            buffer.reset()
            if (cursor < all.size) {
                buffer.write(all, cursor, all.size - cursor)
            }
            return frames
        }

        fun reset() {
            buffer.reset()
        }

        fun bufferedBytes(): Int = buffer.size()
    }
}
