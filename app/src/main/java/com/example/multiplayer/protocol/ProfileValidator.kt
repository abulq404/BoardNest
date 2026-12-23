package com.example.multiplayer.protocol

/**
 * Pure-Kotlin Base64 codec (API 24+ safe, zero android.* or java.util.Base64 imports)
 * plus peer profile sanitization and JPEG header validation.
 */
object ProfileValidator {
    private const val B64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val B64_DECODE = IntArray(128) { -1 }.apply {
        B64_CHARS.forEachIndexed { idx, ch -> this[ch.code] = idx }
        this['='.code] = -2
    }

    fun sanitizeDisplayName(raw: String?, fallback: String = "Guest"): String {
        if (raw.isNullOrBlank()) return fallback
        val cleaned = buildString(raw.length) {
            for (ch in raw) {
                if (ch.code in 0x20..0x7E || ch.isLetterOrDigit() || ch == ' ') {
                    if (!ch.isISOControl()) append(ch)
                }
            }
        }.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return fallback
        return cleaned.take(MAX_DISPLAY_NAME_LENGTH).trim().ifEmpty { fallback }
    }

    fun validateAvatarBytes(base64: String?): ByteArray? {
        if (base64.isNullOrBlank()) return null
        // Quick upper-bound check before allocating: base64 expands by 4/3
        if (base64.length > ((MAX_AVATAR_BYTES + 2) / 3) * 4 + 16) return null
        val decoded = decodeBase64(base64) ?: return null
        if (decoded.size < 4 || decoded.size > MAX_AVATAR_BYTES) return null
        // Strict JPEG SOI header check (0xFF 0xD8)
        val b0 = decoded[0].toInt() and 0xFF
        val b1 = decoded[1].toInt() and 0xFF
        if (b0 != 0xFF || b1 != 0xD8) return null
        return decoded
    }

    fun sanitizeProfile(dto: PeerProfileDto, fallbackName: String = "Guest"): PeerProfileDto {
        val safeName = sanitizeDisplayName(dto.displayName, fallbackName)
        val safeAvatar = if (validateAvatarBytes(dto.avatarBytesBase64) != null) {
            dto.avatarBytesBase64
        } else {
            null
        }
        return dto.copy(
            displayName = safeName,
            avatarStyleIndex = dto.avatarStyleIndex.coerceIn(0, 7),
            preferredColorIndex = dto.preferredColorIndex.coerceIn(0, 3),
            avatarBytesBase64 = safeAvatar
        )
    }

    fun encodeBase64(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val hasB1 = i < input.size
            val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
            val hasB2 = i < input.size
            val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(B64_CHARS[(triple ushr 18) and 0x3F])
            out.append(B64_CHARS[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) B64_CHARS[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) B64_CHARS[triple and 0x3F] else '=')
        }
        return out.toString()
    }

    fun decodeBase64(input: String): ByteArray? {
        val filtered = input.filterNot { it == '\n' || it == '\r' || it == ' ' || it == '\t' }
        if (filtered.isEmpty()) return ByteArray(0)
        if (filtered.length % 4 != 0) return null
        val output = ArrayList<Byte>((filtered.length / 4) * 3)
        var i = 0
        while (i < filtered.length) {
            val c0 = filtered[i++].code
            val c1 = filtered[i++].code
            val c2 = filtered[i++].code
            val c3 = filtered[i++].code
            if (c0 > 127 || c1 > 127 || c2 > 127 || c3 > 127) return null
            val v0 = B64_DECODE[c0]
            val v1 = B64_DECODE[c1]
            val v2 = B64_DECODE[c2]
            val v3 = B64_DECODE[c3]
            if (v0 < 0 || v1 < 0 || v2 == -1 || v3 == -1) return null
            if (v2 == -2 && v3 != -2) return null
            val b0 = (v0 shl 2) or (v1 ushr 4)
            output.add(b0.toByte())
            if (v2 != -2) {
                val b1 = ((v1 and 0x0F) shl 4) or (v2 ushr 2)
                output.add(b1.toByte())
                if (v3 != -2) {
                    val b2 = ((v2 and 0x03) shl 6) or v3
                    output.add(b2.toByte())
                }
            } else if (i != filtered.length) {
                return null
            }
        }
        return output.toByteArray()
    }
}
