package com.example.multiplayer.transport

/**
 * Pure-JVM Crockford Base32 join-code codec & unified smart input parser.
 *
 * Secret Code format (8 chars, displayed as XXXX-XXXX):
 *   - 32-bit IPv4 address (4 bytes, big-endian)
 *   - 8-bit CRC-8 checksum (polynomial 0x07, init 0x00)
 *   - Total = 40 bits = strictly 8 Crockford Base32 characters
 *
 * Crockford Base32 excludes ambiguous I, L, O, U; decoder maps O->0 and I/L->1.
 */
object JoinCodeCodec {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val CHAR_TO_VAL: IntArray = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch ->
            this[ch.code] = idx
            this[ch.lowercaseChar().code] = idx
        }
        // Crockford human-friendly substitutions
        this['O'.code] = 0; this['o'.code] = 0
        this['I'.code] = 1; this['i'.code] = 1
        this['L'.code] = 1; this['l'.code] = 1
    }

    sealed interface JoinInputResult {
        data class RoomCode(val code: String) : JoinInputResult
        data class SecretCode(val ip: String, val formattedCode: String, val rawCode: String) : JoinInputResult
        data class DirectIp(val ip: String) : JoinInputResult
        data class Invalid(val reason: String) : JoinInputResult
    }

    fun encodeIp(ip: String): String? {
        val octets = parseIpv4Octets(ip) ?: return null
        val crc = crc8(octets)
        val packed = ((octets[0].toLong() and 0xFFL) shl 32) or
            ((octets[1].toLong() and 0xFFL) shl 24) or
            ((octets[2].toLong() and 0xFFL) shl 16) or
            ((octets[3].toLong() and 0xFFL) shl 8) or
            (crc.toLong() and 0xFFL)

        val chars = CharArray(8)
        for (i in 7 downTo 0) {
            val shift = (7 - i) * 5
            chars[i] = ALPHABET[((packed ushr shift) and 0x1FL).toInt()]
        }
        return String(chars)
    }

    fun formatCode(rawCode: String): String {
        val clean = normalizeCode(rawCode)
        return if (clean.length == 8) "${clean.substring(0, 4)}-${clean.substring(4, 8)}" else clean
    }

    fun decodeIp(rawCode: String): String? {
        val clean = normalizeCode(rawCode)
        if (clean.length != 8) return null
        var packed = 0L
        for (ch in clean) {
            val c = ch.code
            if (c !in 0..127) return null
            val v = CHAR_TO_VAL[c]
            if (v < 0) return null
            packed = (packed shl 5) or v.toLong()
        }
        val b0 = ((packed ushr 32) and 0xFFL).toInt()
        val b1 = ((packed ushr 24) and 0xFFL).toInt()
        val b2 = ((packed ushr 16) and 0xFFL).toInt()
        val b3 = ((packed ushr 8) and 0xFFL).toInt()
        val gotCrc = (packed and 0xFFL).toInt()
        val expectedCrc = crc8(intArrayOf(b0, b1, b2, b3))
        if (gotCrc != expectedCrc) return null
        val ip = "$b0.$b1.$b2.$b3"
        return if (JoinLinkParser.isValidIpv4(ip)) ip else null
    }

    /**
     * Unified smart parser for the single "Enter code or IP" input box:
     *  - 4 digits          -> RoomCode (matches active UDP/NSD beacon)
     *  - 8 Base32 chars    -> SecretCode (decodes host IPv4 directly w/ CRC8 check)
     *  - Contains '.'      -> DirectIp (plain IPv4 on fixed port 47821)
     */
    fun parseJoinInput(raw: String): JoinInputResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return JoinInputResult.Invalid("Enter a 4-digit room code, secret code, or IP.")

        if (trimmed.contains('.')) {
            return if (JoinLinkParser.isValidIpv4(trimmed)) {
                JoinInputResult.DirectIp(trimmed)
            } else {
                JoinInputResult.Invalid("Invalid IPv4 address.")
            }
        }

        val compact = trimmed.replace("-", "").replace(" ", "").uppercase()
        if (compact.length == 4 && compact.all { it.isDigit() }) {
            return JoinInputResult.RoomCode(compact)
        }
        if (compact.length == 8) {
            val decoded = decodeIp(compact)
            return if (decoded != null) {
                JoinInputResult.SecretCode(
                    ip = decoded,
                    formattedCode = formatCode(compact),
                    rawCode = normalizeCode(compact)
                )
            } else {
                JoinInputResult.Invalid("Check that 8-character secret code and try again.")
            }
        }
        return JoinInputResult.Invalid("Enter a 4-digit room code, 8-character secret code, or IP.")
    }

    fun normalizeCode(raw: String): String {
        val sb = StringBuilder(8)
        for (ch in raw.trim()) {
            if (ch == '-' || ch == ' ') continue
            val mapped = when (ch.uppercaseChar()) {
                'O' -> '0'
                'I', 'L' -> '1'
                else -> ch.uppercaseChar()
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    internal fun crc8(bytes: IntArray): Int {
        var crc = 0x00
        for (b in bytes) {
            crc = crc xor (b and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) {
                    ((crc shl 1) xor 0x07) and 0xFF
                } else {
                    (crc shl 1) and 0xFF
                }
            }
        }
        return crc and 0xFF
    }

    private fun parseIpv4Octets(ip: String): IntArray? {
        val trimmed = ip.trim()
        if (!JoinLinkParser.isValidIpv4(trimmed)) return null
        val parts = trimmed.split(".")
        return IntArray(4) { i -> parts[i].toInt() }
    }
}
