package com.example.multiplayer.protocol

import java.security.MessageDigest
import java.util.Base64

/**
 * Pure-JVM hash-based avatar chunking codec for Classic Bluetooth RFCOMM.
 * Splits avatars into <= 2 KB raw chunks so large images never block gameplay packets.
 */
object AvatarChunker {
    const val MAX_RAW_CHUNK_BYTES = 2048
    const val MAX_AVATAR_TRANSFER_BYTES = 36_864 // 36 KB ceiling

    data class Chunk(
        val hash: String,
        val index: Int,
        val totalChunks: Int,
        val dataBase64: String
    )

    fun shortSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = "0123456789abcdef"
        val chars = CharArray(12)
        for (i in 0 until 6) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    fun split(bytes: ByteArray, chunkSize: Int = MAX_RAW_CHUNK_BYTES): List<Chunk> {
        require(chunkSize in 64..MAX_RAW_CHUNK_BYTES) { "Chunk size must be 64..$MAX_RAW_CHUNK_BYTES" }
        if (bytes.isEmpty() || bytes.size > MAX_AVATAR_TRANSFER_BYTES) return emptyList()
        val hash = shortSha256(bytes)
        val total = (bytes.size + chunkSize - 1) / chunkSize
        val encoder = Base64.getEncoder()
        return List(total) { idx ->
            val start = idx * chunkSize
            val end = minOf(bytes.size, start + chunkSize)
            val slice = bytes.copyOfRange(start, end)
            Chunk(
                hash = hash,
                index = idx,
                totalChunks = total,
                dataBase64 = encoder.encodeToString(slice)
            )
        }
    }

    class Reassembler(private val expectedHash: String, private val totalChunks: Int) {
        private val parts = arrayOfNulls<ByteArray>(totalChunks.coerceAtLeast(0))
        private var received = 0

        fun addChunk(index: Int, dataBase64: String): Boolean {
            if (index !in parts.indices) return false
            val decoded = runCatching { Base64.getDecoder().decode(dataBase64) }.getOrNull() ?: return false
            if (decoded.size > MAX_RAW_CHUNK_BYTES) return false
            if (parts[index] == null) {
                parts[index] = decoded
                received++
            }
            return isComplete()
        }

        fun isComplete(): Boolean = parts.isNotEmpty() && received == parts.size

        fun buildVerifiedOrNull(): ByteArray? {
            if (!isComplete()) return null
            val totalSize = parts.sumOf { it?.size ?: 0 }
            if (totalSize == 0 || totalSize > MAX_AVATAR_TRANSFER_BYTES) return null
            val merged = ByteArray(totalSize)
            var offset = 0
            for (part in parts) {
                if (part == null) return null
                System.arraycopy(part, 0, merged, offset, part.size)
                offset += part.size
            }
            return if (shortSha256(merged).equals(expectedHash, ignoreCase = true)) merged else null
        }
    }
}
